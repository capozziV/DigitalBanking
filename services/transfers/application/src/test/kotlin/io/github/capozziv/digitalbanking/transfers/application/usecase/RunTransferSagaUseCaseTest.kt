package io.github.capozziv.digitalbanking.transfers.application.usecase

import io.github.capozziv.digitalbanking.transfers.application.RetryBackoff
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway.Companion.busy
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway.Companion.created
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway.Companion.refused
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway.Companion.timeout
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeEventOutbox
import io.github.capozziv.digitalbanking.transfers.application.fake.ImmediateTransactionRunner
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryDailyLimitGateway
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemorySagaTracing
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryTransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryTransferRepository
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryTransferStepLog
import io.github.capozziv.digitalbanking.transfers.application.fake.MutableClock
import io.github.capozziv.digitalbanking.transfers.application.port.StepSpanOutcome
import io.github.capozziv.digitalbanking.transfers.domain.Money
import io.github.capozziv.digitalbanking.transfers.domain.StepCall
import io.github.capozziv.digitalbanking.transfers.domain.StepOutcome
import io.github.capozziv.digitalbanking.transfers.domain.Transfer
import io.github.capozziv.digitalbanking.transfers.domain.TransferEvent
import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import io.github.capozziv.digitalbanking.transfers.domain.TransferStep
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class RunTransferSagaUseCaseTest {
    private val id = UUID.fromString("00000000-0000-7000-8000-000000000001")
    private val source = UUID.fromString("00000000-0000-7000-8000-0000000000a1")
    private val destination = UUID.fromString("00000000-0000-7000-8000-0000000000b2")
    private val start = Instant.parse("2026-10-27T12:00:00Z")

    private val clock = MutableClock(start)
    private val repository = InMemoryTransferRepository()
    private val stepLog = InMemoryTransferStepLog()
    private val outbox = FakeEventOutbox()
    private val tx = ImmediateTransactionRunner()
    private val accounts = FakeAccountsGateway(tx)
    private val dailyLimits = InMemoryDailyLimitGateway(transactions = tx)
    private val tracing = InMemorySagaTracing()
    private val metrics = InMemoryTransferOutcomeMetrics()
    private val useCase =
        RunTransferSagaUseCase(
            transfers = repository,
            stepLog = stepLog,
            accounts = accounts,
            dailyLimits = dailyLimits,
            outbox = outbox,
            tx = tx,
            backoff = RetryBackoff(Duration.ofSeconds(1), Duration.ofSeconds(15)),
            settings = SagaSettings(),
            clock = clock,
            tracing = tracing,
            metrics = metrics,
        )

    private fun givenTransfer(step: TransferStep = TransferStep.Debit): Transfer {
        val transfer =
            Transfer
                .request(
                    id = id,
                    sourceAccountId = source,
                    sourceCustomerId = FakeAccountsGateway.OWNER,
                    destinationAccountId = destination,
                    amount = Money(500),
                    description = "rent",
                    idempotencyKey = "key-1",
                    correlationId = "corr-1",
                    now = start,
                    deadlineAfter = Duration.ofMinutes(2),
                ).copy(step = step)
        repository.insert(transfer)
        return transfer
    }

    @Test
    fun `happy path completes with two step records and one completed event`() {
        givenTransfer()
        accounts.reply(created, created)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPLETED)
        assertThat(stepLog.records.map { it.step }).containsExactly("DEBIT", "CREDIT")
        assertThat(stepLog.records.map { it.outcome }).containsExactly("SUCCESS", "SUCCESS")
        assertThat(stepLog.records.map { it.httpStatus }).containsExactly(201, 201)
        assertThat(outbox.events).containsExactly(TransferEvent.TransferCompleted(id, source, destination, Money(500), "rent"))
        assertThat(repository.findById(id)!!.status).isEqualTo(TransferStatus.COMPLETED)
        assertThat(repository.nextAttemptAt(id)).isNull()
        assertThat(repository.leaseOwner(id)).isNull()
    }

    @Test
    fun `sends the exact keys and descriptions to accounts`() {
        givenTransfer()
        accounts.reply(created, created)

        useCase.execute(id, "owner-a")

        assertThat(accounts.calls)
            .containsExactly(
                StepCall.Debit(source, Money(500), "transfer-$id-debit", "Transfer to $destination"),
                StepCall.Credit(destination, Money(500), "transfer-$id-credit", "Transfer from $source"),
            )
    }

    @Test
    fun `sends the compensation key and description`() {
        givenTransfer()
        accounts.reply(created, refused("account-not-found"), created)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPENSATED)
        assertThat(accounts.calls.last())
            .isEqualTo(StepCall.Credit(source, Money(500), "transfer-$id-compensation", "Transfer $id compensation"))
        assertThat(result.failureReason).isEqualTo("account-not-found")
        assertThat(outbox.events)
            .containsExactly(TransferEvent.TransferCompensated(id, source, destination, Money(500), "rent", "account-not-found"))
    }

    @Test
    fun `refused debit fails the transfer with the reason`() {
        givenTransfer()
        accounts.reply(refused(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE))

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.FAILED)
        assertThat(accounts.calls).hasSize(1)
        assertThat(outbox.events)
            .containsExactly(
                TransferEvent.TransferFailed(id, source, destination, Money(500), "rent", StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE),
            )
    }

    @Test
    fun `entry not found while resolving the debit fails with debit-not-confirmed`() {
        givenTransfer(TransferStep.ResolveDebit)
        accounts.reply(refused(StepOutcome.ENTRY_NOT_FOUND))

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.FAILED)
        assertThat(result.failureReason).isEqualTo("debit-not-confirmed")
        assertThat((outbox.events.single() as TransferEvent.TransferFailed).reason).isEqualTo("debit-not-confirmed")
    }

    @Test
    fun `busy twice then created completes without scheduling a retry`() {
        givenTransfer()
        accounts.reply(busy, busy, created, created)

        val result = useCase.execute(id, "owner-a", busyAttempts = 3)

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPLETED)
        assertThat(repository.nextAttemptAt(id)).isNull()
        assertThat(accounts.calls).hasSize(4)
        assertThat(stepLog.records.map { it.httpStatus }).containsExactly(503, 503, 201, 201)
        assertThat(result.attempts).isZero()
    }

    @Test
    fun `three busy attempts in total count one attempt and schedule a retry`() {
        givenTransfer()
        accounts.reply(busy, busy, busy)

        val result = useCase.execute(id, "owner-a", busyAttempts = 3)

        assertThat(result!!.step).isEqualTo(TransferStep.Debit)
        assertThat(result.attempts).isEqualTo(1)
        assertThat(accounts.calls).hasSize(3)
        assertThat(stepLog.records.map { it.httpStatus }).containsExactly(503, 503, 503)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(1))
    }

    @Test
    fun `busy step records are not written when the lease is lost`() {
        givenTransfer()
        accounts.reply(busy, created)
        repository.loseLeaseOnSave(1)

        val result = useCase.execute(id, "owner-a", busyAttempts = 3)

        assertThat(result).isNull()
        assertThat(accounts.calls).hasSize(2)
        assertThat(stepLog.records).isEmpty()
    }

    @Test
    fun `a step that continues right away keeps the transfer due so it resumes after a crash`() {
        givenTransfer()
        accounts.reply(created)
        repository.failOnRelease = true

        assertThatThrownBy { useCase.execute(id, "owner-a") }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("no scripted reply")

        assertThat(repository.findById(id)!!.step).isEqualTo(TransferStep.Credit)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start)
        assertThat(repository.findDue(start.plusSeconds(10), 50)).isEmpty()
        assertThat(repository.findDue(start.plus(SagaSettings().lease).plusSeconds(1), 50)).containsExactly(id)
    }

    @Test
    fun `each saved step renews the lease`() {
        givenTransfer()
        accounts.reply(created, created)
        accounts.onCall = { clock.advance(Duration.ofSeconds(5)) }

        useCase.execute(id, "owner-a")

        assertThat(repository.renewedLeases).containsExactly(start.plusSeconds(35), start.plusSeconds(40))
    }

    @Test
    fun `stops before a call that could outlive the lease and writes nothing`() {
        givenTransfer()
        accounts.reply(busy, busy, busy)
        accounts.onCall = { clock.advance(Duration.ofSeconds(13)) }

        val result = useCase.execute(id, "owner-a", busyAttempts = 3)

        assertThat(accounts.calls).hasSize(2)
        assertThat(result!!.step).isEqualTo(TransferStep.Debit)
        assertThat(result.attempts).isZero()
        assertThat(repository.saveCount).isZero()
        assertThat(stepLog.records).isEmpty()
        assertThat(repository.leaseOwner(id)).isNull()
    }

    @Test
    fun `renewed lease lets the next step run`() {
        givenTransfer()
        accounts.reply(created, created)
        // 27 s: past the first lease's call budget (30 s - 4 s), so the credit only runs if the debit save renewed it.
        accounts.onCall = { clock.advance(Duration.ofSeconds(27)) }

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPLETED)
        assertThat(accounts.calls).hasSize(2)
    }

    @Test
    fun `busy is not retried immediately by default`() {
        givenTransfer()
        accounts.reply(busy)

        val result = useCase.execute(id, "owner-a")

        assertThat(accounts.calls).hasSize(1)
        assertThat(result!!.attempts).isEqualTo(1)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(1))
    }

    @Test
    fun `timeout on credit stays pending, schedules one second later and releases the lease`() {
        givenTransfer()
        accounts.reply(created, timeout)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.PENDING)
        assertThat(result.step).isEqualTo(TransferStep.Credit)
        assertThat(result.attempts).isEqualTo(1)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(1))
        assertThat(repository.leaseOwner(id)).isNull()
        assertThat(outbox.events).isEmpty()
        assertThat(stepLog.records.last().httpStatus).isNull()
        assertThat(stepLog.records.last().outcome).isEqualTo("TRANSIENT_FAILURE")
    }

    @Test
    fun `backoff grows with consecutive failures of the same step`() {
        givenTransfer()
        accounts.reply(timeout, timeout, timeout)

        useCase.execute(id, "owner-a")
        useCase.execute(id, "owner-a")
        useCase.execute(id, "owner-a")

        assertThat(repository.findById(id)!!.attempts).isEqualTo(3)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(4))
    }

    @Test
    fun `timeout past the deadline moves to resolve and stops until the next attempt`() {
        givenTransfer()
        clock.advance(Duration.ofMinutes(3))
        accounts.reply(timeout)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.step).isEqualTo(TransferStep.ResolveDebit)
        assertThat(accounts.calls).hasSize(1)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(clock.instant().plusSeconds(1))
    }

    @Test
    fun `resolve step refused for another reason stays in the step and does not spin`() {
        givenTransfer(TransferStep.ResolveDebit)
        accounts.reply(refused("something-else"))

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.step).isEqualTo(TransferStep.ResolveDebit)
        assertThat(accounts.calls).hasSize(1)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(1))
        assertThat(outbox.events).isEmpty()
    }

    @Test
    fun `refused compensation stays in compensate and is scheduled after the maximum wait`() {
        givenTransfer(TransferStep.Compensate)
        accounts.reply(refused("account-not-found"))

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.step).isEqualTo(TransferStep.Compensate)
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(15))
    }

    @Test
    fun `transient failure in compensation keeps the normal backoff`() {
        givenTransfer(TransferStep.Compensate)
        accounts.reply(timeout)

        useCase.execute(id, "owner-a")

        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(1))
    }

    @Test
    fun `busy lease returns null and calls nothing`() {
        givenTransfer()
        repository.holdLease(id, "owner-b", start.plusSeconds(30))

        val result = useCase.execute(id, "owner-a")

        assertThat(result).isNull()
        assertThat(accounts.calls).isEmpty()
        assertThat(stepLog.records).isEmpty()
        assertThat(repository.leaseOwner(id)).isEqualTo("owner-b")
    }

    @Test
    fun `expired lease of another owner can be taken over`() {
        givenTransfer()
        repository.holdLease(id, "owner-b", start.minusSeconds(1))
        accounts.reply(created, created)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPLETED)
    }

    @Test
    fun `lost lease stops the loop and writes no event`() {
        givenTransfer()
        accounts.reply(created, created)
        repository.loseLeaseOnSave(2)

        val result = useCase.execute(id, "owner-a")

        assertThat(result).isNull()
        assertThat(accounts.calls).hasSize(2)
        assertThat(outbox.events).isEmpty()
        assertThat(repository.findById(id)!!.step).isEqualTo(TransferStep.Credit)
        assertThat(stepLog.records.map { it.step }).containsExactly("DEBIT")
        assertThat(repository.leaseOwner(id)).isEqualTo("someone-else")
    }

    @Test
    fun `lease is released when the gateway throws`() {
        givenTransfer()

        assertThatThrownBy { useCase.execute(id, "owner-a") }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("no scripted reply")

        assertThat(repository.leaseOwner(id)).isNull()
    }

    @Test
    fun `a failing lease release does not hide the original exception`() {
        givenTransfer()
        repository.failOnRelease = true

        assertThatThrownBy { useCase.execute(id, "owner-a") }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("no scripted reply")
            .hasNoSuppressedExceptions()
    }

    @Test
    fun `a failing lease release is logged as a warning with the correlation id`() {
        givenTransfer()
        accounts.reply(created, created)
        repository.failOnRelease = true
        val records = mutableListOf<java.util.logging.LogRecord>()
        val handler =
            object : java.util.logging.Handler() {
                override fun publish(record: java.util.logging.LogRecord) {
                    records += record
                }

                override fun flush() = Unit

                override fun close() = Unit
            }
        val logger =
            java.util.logging.Logger
                .getLogger(RunTransferSagaUseCase::class.java.name)
        logger.addHandler(handler)
        try {
            useCase.execute(id, "owner-a")
        } finally {
            logger.removeHandler(handler)
        }

        val warning = records.single { it.message.contains("could not release the lease") }
        assertThat(warning.level).isEqualTo(java.util.logging.Level.WARNING)
        assertThat(warning.message).contains(id.toString()).contains("corr-1")
    }

    @Test
    fun `a reserved limit goes on to debit and records the reservation`() {
        givenTransfer(TransferStep.ReserveLimit)
        accounts.reply(created, created)

        useCase.execute(id, "owner-a")

        assertThat(dailyLimits.reserveCalls).containsExactly(id)
        assertThat(stepLog.records.map { it.step }).containsExactly("RESERVE_LIMIT", "DEBIT", "CREDIT")
        assertThat(stepLog.records.first().outcome).isEqualTo("SUCCESS")
        assertThat(stepLog.records.first().httpStatus).isNull()
    }

    @Test
    fun `an exceeded limit fails the transfer without calling accounts`() {
        val transfer = givenTransfer(TransferStep.ReserveLimit)
        dailyLimits.reserve(UUID.randomUUID(), source, transfer.limitDay, Money(499_600))

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.FAILED)
        assertThat(result.failureReason).isEqualTo(StepOutcome.DAILY_LIMIT_EXCEEDED)
        assertThat(result.limitReserved).isFalse()
        assertThat(accounts.calls).isEmpty()
        assertThat(dailyLimits.releaseCalls).isEmpty()
        assertThat(outbox.events)
            .containsExactly(
                TransferEvent.TransferFailed(id, source, destination, Money(500), "rent", StepOutcome.DAILY_LIMIT_EXCEEDED),
            )
        assertThat(stepLog.records.single().outcome).isEqualTo("REFUSED")
        assertThat(stepLog.records.single().detail).isEqualTo(StepOutcome.DAILY_LIMIT_EXCEEDED)
    }

    @Test
    fun `an unavailable limit stays reserving and schedules a retry without calling accounts`() {
        givenTransfer(TransferStep.ReserveLimit)
        dailyLimits.unavailable = true

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.step).isEqualTo(TransferStep.ReserveLimit)
        assertThat(result.attempts).isEqualTo(1)
        assertThat(accounts.calls).isEmpty()
        assertThat(repository.nextAttemptAt(id)).isEqualTo(start.plusSeconds(1))
        assertThat(stepLog.records.single().outcome).isEqualTo("TRANSIENT_FAILURE")
    }

    @Test
    fun `an unavailable limit past the deadline fails the transfer with daily-limit-unavailable`() {
        givenTransfer(TransferStep.ReserveLimit)
        dailyLimits.unavailable = true
        clock.advance(Duration.ofMinutes(3))

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.FAILED)
        assertThat(result.failureReason).isEqualTo(StepOutcome.DAILY_LIMIT_UNAVAILABLE)
        assertThat(accounts.calls).isEmpty()
        assertThat(dailyLimits.releaseCalls).isEmpty()
    }

    @Test
    fun `a failed debit after a reservation releases the limit`() {
        givenTransfer(TransferStep.ReserveLimit)
        accounts.reply(refused(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE))

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.FAILED)
        assertThat(result.failureReason).isEqualTo(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE)
        assertThat(repository.findById(id)!!.limitReserved).isTrue()
        assertThat(dailyLimits.releaseCalls).containsExactly(id)
        assertThat(dailyLimits.isReserved(id)).isFalse()
    }

    @Test
    fun `the limit is released only after the terminal state is saved`() {
        givenTransfer(TransferStep.ReserveLimit)
        accounts.reply(refused(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE))
        val savedStepAtRelease = mutableListOf<TransferStep>()
        dailyLimits.onRelease = { savedStepAtRelease += repository.findById(it)!!.step }

        useCase.execute(id, "owner-a")

        assertThat(savedStepAtRelease).containsExactly(TransferStep.Failed)
    }

    @Test
    fun `a compensated transfer releases the limit`() {
        givenTransfer(TransferStep.ReserveLimit)
        accounts.reply(created, refused("account-not-found"), created)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPENSATED)
        assertThat(dailyLimits.releaseCalls).containsExactly(id)
        assertThat(dailyLimits.isReserved(id)).isFalse()
    }

    @Test
    fun `a completed transfer keeps the reservation`() {
        givenTransfer(TransferStep.ReserveLimit)
        accounts.reply(created, created)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPLETED)
        assertThat(repository.findById(id)!!.limitReserved).isTrue()
        assertThat(dailyLimits.releaseCalls).isEmpty()
        assertThat(dailyLimits.isReserved(id)).isTrue()
    }

    @Test
    fun `a failed transfer that never reserved does not release`() {
        givenTransfer(TransferStep.Debit)
        accounts.reply(refused(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE))

        useCase.execute(id, "owner-a")

        assertThat(dailyLimits.reserveCalls).isEmpty()
        assertThat(dailyLimits.releaseCalls).isEmpty()
    }

    @Test
    fun `a release failure does not change the terminal transfer`() {
        givenTransfer(TransferStep.ReserveLimit)
        accounts.reply(refused(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE))
        dailyLimits.failOnRelease = true
        val records = mutableListOf<java.util.logging.LogRecord>()
        val handler =
            object : java.util.logging.Handler() {
                override fun publish(record: java.util.logging.LogRecord) {
                    records += record
                }

                override fun flush() = Unit

                override fun close() = Unit
            }
        val logger =
            java.util.logging.Logger
                .getLogger(RunTransferSagaUseCase::class.java.name)
        logger.addHandler(handler)
        val result =
            try {
                useCase.execute(id, "owner-a")
            } finally {
                logger.removeHandler(handler)
            }

        assertThat(result!!.status).isEqualTo(TransferStatus.FAILED)
        assertThat(repository.findById(id)!!.status).isEqualTo(TransferStatus.FAILED)
        assertThat(repository.nextAttemptAt(id)).isNull()
        assertThat(repository.leaseOwner(id)).isNull()
        assertThat(outbox.events).hasSize(1)
        assertThat(dailyLimits.releaseCalls).containsExactly(id)
        val warning = records.single { it.message.contains("could not release the daily limit") }
        assertThat(warning.level).isEqualTo(java.util.logging.Level.WARNING)
        assertThat(warning.message).contains(id.toString()).contains("corr-1")
    }

    @Test
    fun `unknown transfer returns null`() {
        assertThat(useCase.execute(UUID.randomUUID(), "owner-a")).isNull()
    }

    @Test
    fun `terminal transfer makes no call`() {
        givenTransfer(TransferStep.Completed)

        val result = useCase.execute(id, "owner-a")

        assertThat(result!!.status).isEqualTo(TransferStatus.COMPLETED)
        assertThat(accounts.calls).isEmpty()
    }

    @Test
    fun `each step runs under its own span`() {
        givenTransfer(TransferStep.ReserveLimit)
        accounts.reply(created, created)

        useCase.execute(id, "owner-a")

        assertThat(tracing.steps.map { it.step })
            .containsExactly(TransferStep.ReserveLimit, TransferStep.Debit, TransferStep.Credit)
        assertThat(tracing.steps).allSatisfy { assertThat(it.transferId).isEqualTo(id) }
        // The status is the one after the step: the credit that finishes the transfer ends its span as COMPLETED.
        assertThat(tracing.steps.map { it.outcome })
            .containsExactly(
                StepSpanOutcome.Ok(TransferStatus.PENDING),
                StepSpanOutcome.Ok(TransferStatus.PENDING),
                StepSpanOutcome.Ok(TransferStatus.COMPLETED),
            )
        assertThat(tracing.steps.map { it.accountId })
            .containsExactly(source, source, destination)
    }

    @Test
    fun `refused step marks its span as error with the reason`() {
        givenTransfer()
        accounts.reply(refused(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE))

        useCase.execute(id, "owner-a")

        assertThat(tracing.steps.single().step).isEqualTo(TransferStep.Debit)
        assertThat(tracing.steps.single().outcome)
            .isEqualTo(StepSpanOutcome.Error(StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE, TransferStatus.FAILED))
    }

    @Test
    fun `transient failure marks its span as error with a fixed reason, never the detail of the call`() {
        givenTransfer()
        accounts.reply(timeout)

        useCase.execute(id, "owner-a")

        assertThat(tracing.steps.single().outcome)
            .isEqualTo(StepSpanOutcome.Error("transient-failure", TransferStatus.PENDING))
    }

    @Test
    fun `terminal transfer records outcome metric once`() {
        givenTransfer()
        clock.advance(Duration.ofSeconds(3))
        accounts.reply(created, created)

        val result = useCase.execute(id, "owner-a")

        val sagaDuration = Duration.between(result!!.createdAt, result.updatedAt)
        assertThat(sagaDuration).isEqualTo(Duration.ofSeconds(3))
        assertThat(metrics.finished)
            .containsExactly(InMemoryTransferOutcomeMetrics.Finished(TransferStatus.COMPLETED, null, sagaDuration))
    }

    @Test
    fun `failed transfer records reason`() {
        val transfer = givenTransfer(TransferStep.ReserveLimit)
        dailyLimits.reserve(UUID.randomUUID(), source, transfer.limitDay, Money(499_600))

        useCase.execute(id, "owner-a")

        assertThat(metrics.finished.map { it.status to it.reason })
            .containsExactly(TransferStatus.FAILED to StepOutcome.DAILY_LIMIT_EXCEEDED)
    }

    @Test
    fun `compensated transfer records the compensation reason`() {
        givenTransfer()
        accounts.reply(created, refused("account-not-found"), created)

        useCase.execute(id, "owner-a")

        assertThat(metrics.finished.map { it.status to it.reason })
            .containsExactly(TransferStatus.COMPENSATED to "account-not-found")
    }

    @Test
    fun `retry after transient failure does not record the metric again`() {
        givenTransfer()
        accounts.reply(created, timeout)

        useCase.execute(id, "owner-a")
        assertThat(metrics.finished).isEmpty()

        clock.advance(Duration.ofSeconds(2))
        accounts.reply(created)
        useCase.execute(id, "owner-a")
        useCase.execute(id, "owner-a")

        assertThat(metrics.finished.map { it.status }).containsExactly(TransferStatus.COMPLETED)
    }

    @Test
    fun `a lost lease records no metric`() {
        givenTransfer()
        accounts.reply(created, created)
        repository.loseLeaseOnSave(2)

        useCase.execute(id, "owner-a")

        assertThat(metrics.finished).isEmpty()
    }
}
