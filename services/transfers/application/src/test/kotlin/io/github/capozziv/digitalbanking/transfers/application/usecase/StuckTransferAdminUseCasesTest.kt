package io.github.capozziv.digitalbanking.transfers.application.usecase

import io.github.capozziv.digitalbanking.transfers.application.RetryBackoff
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway.Companion.created
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeAccountsGateway.Companion.refused
import io.github.capozziv.digitalbanking.transfers.application.fake.FakeEventOutbox
import io.github.capozziv.digitalbanking.transfers.application.fake.ImmediateTransactionRunner
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryDailyLimitGateway
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryManualResolutionLog
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemorySagaTracing
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryTransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryTransferRepository
import io.github.capozziv.digitalbanking.transfers.application.fake.InMemoryTransferStepLog
import io.github.capozziv.digitalbanking.transfers.application.fake.MutableClock
import io.github.capozziv.digitalbanking.transfers.application.fake.RecordingCorrelationContext
import io.github.capozziv.digitalbanking.transfers.application.port.CorrelationContext
import io.github.capozziv.digitalbanking.transfers.application.port.EventOutbox
import io.github.capozziv.digitalbanking.transfers.application.port.ManualResolution
import io.github.capozziv.digitalbanking.transfers.application.port.StuckTransfer
import io.github.capozziv.digitalbanking.transfers.application.port.StuckTransferFinder
import io.github.capozziv.digitalbanking.transfers.application.port.TransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.application.port.TransferRepository
import io.github.capozziv.digitalbanking.transfers.domain.EntryKind
import io.github.capozziv.digitalbanking.transfers.domain.Money
import io.github.capozziv.digitalbanking.transfers.domain.RecordedEntry
import io.github.capozziv.digitalbanking.transfers.domain.StepCall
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

/** The admin's way out of a compensation `accounts` keeps refusing: list, retry now, or compensate by hand. */
class StuckTransferAdminUseCasesTest {
    private val id = UUID.fromString("00000000-0000-7000-8000-000000000001")
    private val source = UUID.fromString("00000000-0000-7000-8000-0000000000a1")
    private val destination = UUID.fromString("00000000-0000-7000-8000-0000000000b2")
    private val admin = UUID.fromString("00000000-0000-7000-8000-0000000000ad")
    private val start = Instant.parse("2026-10-27T12:00:00Z")
    private val creditKey = "back-office-credit-42"

    private val clock = MutableClock(start)
    private val repository = InMemoryTransferRepository()
    private val stepLog = InMemoryTransferStepLog()
    private val outbox = FakeEventOutbox()
    private val tx = ImmediateTransactionRunner()
    private val accounts = FakeAccountsGateway(tx)
    private val dailyLimits = InMemoryDailyLimitGateway(transactions = tx)
    private val resolutions = InMemoryManualResolutionLog()
    private val correlation = RecordingCorrelationContext()
    private val settings = SagaSettings()
    private var owners = 0
    private val newOwner = { "admin-${++owners}" }
    private val tracing = InMemorySagaTracing()
    private val outcomeMetrics = InMemoryTransferOutcomeMetrics()
    private val runSaga =
        RunTransferSagaUseCase(
            repository,
            stepLog,
            accounts,
            dailyLimits,
            outbox,
            tx,
            RetryBackoff(Duration.ofSeconds(1), Duration.ofSeconds(15)),
            settings,
            clock,
            tracing,
            outcomeMetrics,
        )
    private val retry = RetryTransferUseCase(repository, runSaga, correlation, tracing, newOwner)
    private val compensate =
        CompensateTransferManuallyUseCase(
            repository,
            resolutions,
            accounts,
            outbox,
            dailyLimits,
            tx,
            settings,
            correlation,
            clock,
            outcomeMetrics,
            newOwner,
        )

    private fun givenTransfer(
        step: TransferStep = TransferStep.Compensate,
        limitReserved: Boolean = true,
        failureReason: String? = null,
        traceParent: String? = null,
    ): Transfer {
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
                ).copy(
                    step = step,
                    attempts = 4,
                    limitReserved = limitReserved,
                    failureReason = failureReason,
                    traceParent = traceParent,
                )
        repository.insert(transfer)
        accounts.entries[source to creditKey] = RecordedEntry(source, EntryKind.CREDIT, Money(500))
        if (limitReserved) dailyLimits.reserve(id, source, transfer.limitDay, transfer.amount)
        return transfer
    }

    // --- list ---

    @Test
    fun `lists the stuck transfers as the finder reads them, in one query and without reading each transfer`() {
        val transfer = givenTransfer()
        val stuck = StuckTransfer(transfer, "account-closed", start.plusSeconds(30))
        val limits = mutableListOf<Int>()
        val finder =
            object : StuckTransferFinder {
                override fun findStuckCompensations(limit: Int): List<StuckTransfer> {
                    limits += limit
                    return listOf(stuck)
                }
            }

        val listed = ListStuckTransfersUseCase(finder).execute(limit = 10)

        assertThat(listed).containsExactly(stuck)
        assertThat(limits).containsExactly(10)
    }

    // --- retry now ---

    @Test
    fun `retrying runs the saga under the trace parent stored with the transfer`() {
        val traceParent = "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01"
        givenTransfer(traceParent = traceParent)
        accounts.reply(created)

        retry.execute(id)

        assertThat(tracing.resumes).containsExactly(InMemorySagaTracing.Resume(traceParent, id, TransferStatus.COMPENSATED))
        assertThat(tracing.steps.map { it.resumedFrom }).containsOnly(traceParent)
    }

    @Test
    fun `retrying runs the compensation now under the transfer's correlation id and ends compensated when accepted`() {
        givenTransfer()
        var correlationOfCall: String? = null
        accounts.reply(created)
        val tracking =
            object : CorrelationContext {
                override fun <T> withCorrelationId(
                    correlationId: String?,
                    block: () -> T,
                ): T =
                    correlation.withCorrelationId(correlationId) {
                        correlationOfCall = correlation.current
                        block()
                    }
            }

        val outcome = RetryTransferUseCase(repository, runSaga, tracking, tracing, newOwner).execute(id)

        assertThat(outcome).isInstanceOf(RetryTransferOutcome.Ran::class.java)
        assertThat((outcome as RetryTransferOutcome.Ran).transfer.status).isEqualTo(TransferStatus.COMPENSATED)
        assertThat(accounts.calls.single()).isInstanceOf(StepCall.Credit::class.java)
        assertThat(correlationOfCall).isEqualTo("corr-1")
        assertThat(outbox.events).containsExactly(TransferEvent.TransferCompensated(id, source, destination, Money(500), "rent", null))
    }

    @Test
    fun `retrying a compensation refused again leaves it pending in compensate`() {
        givenTransfer()
        accounts.reply(refused("account-closed"))

        val outcome = retry.execute(id)

        assertThat((outcome as RetryTransferOutcome.Ran).transfer.step).isEqualTo(TransferStep.Compensate)
        assertThat(outbox.events).isEmpty()
    }

    @Test
    fun `retrying an unknown transfer is not found, a finished one is not pending, a leased one is busy`() {
        assertThat(retry.execute(id)).isEqualTo(RetryTransferOutcome.NotFound)

        val done = givenTransfer(TransferStep.Completed, limitReserved = false)
        assertThat(retry.execute(id)).isEqualTo(RetryTransferOutcome.NotPending(done))
        assertThat(accounts.calls).isEmpty()
    }

    @Test
    fun `retrying a transfer whose lease another run holds is busy and calls nobody`() {
        givenTransfer()
        repository.holdLease(id, "scheduler-run", start.plusSeconds(30))

        assertThat(retry.execute(id)).isEqualTo(RetryTransferOutcome.Busy)
        assertThat(accounts.calls).isEmpty()
    }

    // --- compensate by hand ---

    @Test
    fun `compensating by hand ends compensated, records who and why, emits the event and releases the limit`() {
        givenTransfer()
        clock.advance(Duration.ofHours(1))

        val outcome = compensate.execute(id, admin, "credited back by the back office, ticket 42", creditKey)

        val resolution = ManualResolution(id, admin, "credited back by the back office, ticket 42", creditKey, clock.instant())
        val saved = repository.findById(id)!!
        assertThat(outcome).isEqualTo(CompensateManuallyOutcome.Compensated(saved, resolution, repeated = false))
        assertThat(saved.status).isEqualTo(TransferStatus.COMPENSATED)
        assertThat(saved.updatedAt).isEqualTo(clock.instant())
        assertThat(resolutions.find(id)).isEqualTo(resolution)
        assertThat(outbox.events).containsExactly(TransferEvent.TransferCompensated(id, source, destination, Money(500), "rent", null))
        assertThat(repository.nextAttemptAt(id)).isNull()
        assertThat(repository.leaseOwner(id)).isNull()
        assertThat(dailyLimits.releaseCalls).containsExactly(id)
        assertThat(accounts.calls).isEmpty()
        assertThat(accounts.entryLookups).containsExactly(source to creditKey)
    }

    @Test
    fun `compensating by hand keeps the reason of the refused credit in the event`() {
        givenTransfer(failureReason = "account-closed")

        compensate.execute(id, admin, "credited back by the back office, ticket 42", creditKey)

        assertThat(repository.findById(id)!!.failureReason).isEqualTo("account-closed")
        assertThat(outbox.events)
            .containsExactly(TransferEvent.TransferCompensated(id, source, destination, Money(500), "rent", "account-closed"))
    }

    @Test
    fun `the event of a manual compensation carries the transfer's correlation id, not the request's`() {
        givenTransfer()
        val correlationsAtAppend = mutableListOf<String?>()
        val recordingOutbox =
            object : EventOutbox {
                override fun append(event: TransferEvent) {
                    correlationsAtAppend += correlation.current
                }
            }
        val useCase =
            CompensateTransferManuallyUseCase(
                repository,
                resolutions,
                accounts,
                recordingOutbox,
                dailyLimits,
                tx,
                settings,
                correlation,
                clock,
                outcomeMetrics,
                newOwner,
            )

        correlation.withCorrelationId("admin-request") { useCase.execute(id, admin, "why", creditKey) }

        assertThat(correlationsAtAppend).containsExactly("corr-1")
    }

    @Test
    fun `compensating by hand again answers the first resolution and writes nothing more`() {
        givenTransfer()
        val first = compensate.execute(id, admin, "first", creditKey) as CompensateManuallyOutcome.Compensated
        clock.advance(Duration.ofMinutes(5))

        val again = compensate.execute(id, UUID.randomUUID(), "second", creditKey)

        assertThat(again).isEqualTo(first.copy(repeated = true))
        assertThat(outbox.events).hasSize(1)
        assertThat(resolutions.resolutions).hasSize(1)
        assertThat(accounts.entryLookups).hasSize(1)
    }

    @Test
    fun `a credit accounts does not know leaves the transfer stuck and writes nothing`() {
        givenTransfer()
        accounts.entries.clear()

        val outcome = compensate.execute(id, admin, "why", creditKey)

        assertThat(outcome).isEqualTo(CompensateManuallyOutcome.CreditNotFound(creditKey))
        assertNothingWritten()
    }

    @Test
    fun `a credit of another amount leaves the transfer stuck and writes nothing`() {
        givenTransfer()
        accounts.entries[source to creditKey] = RecordedEntry(source, EntryKind.CREDIT, Money(499))

        val outcome = compensate.execute(id, admin, "why", creditKey)

        assertThat(outcome).isInstanceOf(CompensateManuallyOutcome.CreditMismatch::class.java)
        assertThat((outcome as CompensateManuallyOutcome.CreditMismatch).reason).contains("499 cents")
        assertNothingWritten()
    }

    @Test
    fun `a debit under the key is not the compensation credit`() {
        givenTransfer()
        accounts.entries[source to creditKey] = RecordedEntry(source, EntryKind.DEBIT, Money(500))

        assertThat(compensate.execute(id, admin, "why", creditKey)).isInstanceOf(CompensateManuallyOutcome.CreditMismatch::class.java)
        assertNothingWritten()
    }

    @Test
    fun `the saga compensation key of another transfer is not accepted, even when accounts has that credit`() {
        givenTransfer()
        val otherKey = "transfer-${UUID.randomUUID()}-compensation"
        accounts.entries[source to otherKey] = RecordedEntry(source, EntryKind.CREDIT, Money(500))

        val outcome = compensate.execute(id, admin, "why", otherKey)

        assertThat(outcome).isInstanceOf(CompensateManuallyOutcome.CreditMismatch::class.java)
        assertThat((outcome as CompensateManuallyOutcome.CreditMismatch).reason).contains("another transfer")
        assertThat(accounts.entryLookups).isEmpty()
        assertNothingWritten()
    }

    @Test
    fun `the saga compensation key of the transfer itself is accepted, since it is the credit that puts the value back`() {
        givenTransfer()
        val ownKey = "transfer-$id-compensation"
        accounts.entries[source to ownKey] = RecordedEntry(source, EntryKind.CREDIT, Money(500))

        val outcome = compensate.execute(id, admin, "why", ownKey)

        assertThat(outcome).isInstanceOf(CompensateManuallyOutcome.Compensated::class.java)
        assertThat(repository.findById(id)!!.step).isEqualTo(TransferStep.Compensated)
    }

    @Test
    fun `accounts not answering leaves the transfer stuck and writes nothing`() {
        givenTransfer()
        accounts.entriesUnavailable = true

        assertThat(compensate.execute(id, admin, "why", creditKey)).isEqualTo(CompensateManuallyOutcome.AccountsUnavailable)
        assertNothingWritten()
    }

    @Test
    fun `a credit already used to compensate another transfer cannot compensate this one`() {
        givenTransfer()
        resolutions.append(ManualResolution(UUID.randomUUID(), admin, "other", creditKey, start))

        val outcome = compensate.execute(id, admin, "why", creditKey)

        assertThat(outcome).isEqualTo(CompensateManuallyOutcome.CreditAlreadyUsed(creditKey))
        assertThat(repository.findById(id)!!.step).isEqualTo(TransferStep.Compensate)
        assertThat(resolutions.find(id)).isNull()
        assertThat(outbox.events).isEmpty()
        assertThat(dailyLimits.releaseCalls).isEmpty()
        assertThat(repository.leaseOwner(id)).isNull()
    }

    private fun assertNothingWritten() {
        assertThat(repository.findById(id)!!.step).isEqualTo(TransferStep.Compensate)
        assertThat(resolutions.resolutions).isEmpty()
        assertThat(outbox.events).isEmpty()
        assertThat(dailyLimits.releaseCalls).isEmpty()
        assertThat(repository.leaseOwner(id)).isNull()
    }

    @Test
    fun `only a transfer in compensate can be compensated by hand`() {
        val credit = givenTransfer(TransferStep.Credit)

        assertThat(compensate.execute(id, admin, "why", creditKey)).isEqualTo(CompensateManuallyOutcome.NotCompensating(credit))
        assertThat(accounts.entryLookups).isEmpty()
        assertThat(resolutions.resolutions).isEmpty()
        assertThat(outbox.events).isEmpty()
    }

    @Test
    fun `a transfer compensated by the saga is not compensating, not a repeat`() {
        val done = givenTransfer(TransferStep.Compensated)

        assertThat(compensate.execute(id, admin, "why", creditKey)).isEqualTo(CompensateManuallyOutcome.NotCompensating(done))
    }

    @Test
    fun `compensating by hand an unknown transfer is not found`() {
        assertThat(compensate.execute(id, admin, "why", creditKey)).isEqualTo(CompensateManuallyOutcome.NotFound)
    }

    @Test
    fun `compensating by hand while a saga run holds the lease is busy and writes nothing`() {
        givenTransfer()
        repository.holdLease(id, "scheduler-run", start.plusSeconds(30))

        assertThat(compensate.execute(id, admin, "why", creditKey)).isEqualTo(CompensateManuallyOutcome.Busy)
        assertThat(repository.findById(id)!!.step).isEqualTo(TransferStep.Compensate)
        assertThat(resolutions.resolutions).isEmpty()
        assertThat(outbox.events).isEmpty()
        assertThat(repository.leaseOwner(id)).isEqualTo("scheduler-run")
    }

    @Test
    fun `a transfer that never reserved the limit releases nothing`() {
        givenTransfer(limitReserved = false)

        compensate.execute(id, admin, "why", creditKey)

        assertThat(dailyLimits.releaseCalls).isEmpty()
    }

    @Test
    fun `a failing release of the limit does not undo the resolution`() {
        givenTransfer()
        dailyLimits.failOnRelease = true

        val outcome = compensate.execute(id, admin, "why", creditKey)

        assertThat(outcome).isInstanceOf(CompensateManuallyOutcome.Compensated::class.java)
        assertThat(repository.findById(id)!!.status).isEqualTo(TransferStatus.COMPENSATED)
    }

    @Test
    fun `compensating by hand counts one compensated transfer with the manual-compensation reason and its duration`() {
        givenTransfer(failureReason = "account-closed")
        clock.advance(Duration.ofHours(1))

        compensate.execute(id, admin, "why", creditKey)

        assertThat(outcomeMetrics.finished)
            .containsExactly(
                InMemoryTransferOutcomeMetrics.Finished(TransferStatus.COMPENSATED, "manual-compensation", Duration.ofHours(1)),
            )
    }

    @Test
    fun `repeating a manual compensation does not count it again`() {
        givenTransfer()
        compensate.execute(id, admin, "first", creditKey)

        compensate.execute(id, admin, "second", creditKey)

        assertThat(outcomeMetrics.finished).hasSize(1)
    }

    @Test
    fun `a manual compensation is counted after the commit, with no transaction open`() {
        givenTransfer()
        val openAtCall = mutableListOf<Boolean>()
        val watching =
            object : TransferOutcomeMetrics {
                override fun finished(
                    status: TransferStatus,
                    reason: String?,
                    sagaDuration: Duration,
                ) {
                    openAtCall += tx.open
                }
            }
        val useCase =
            CompensateTransferManuallyUseCase(
                repository,
                resolutions,
                accounts,
                outbox,
                dailyLimits,
                tx,
                settings,
                correlation,
                clock,
                watching,
                newOwner,
            )

        useCase.execute(id, admin, "why", creditKey)

        assertThat(openAtCall).containsExactly(false)
    }

    @Test
    fun `a transfer compensated by another admin between the first read and the lease is counted once, by the first`() {
        givenTransfer()
        val racing =
            object : TransferRepository by repository {
                private var raced = false

                override fun tryAcquireLease(
                    id: UUID,
                    owner: String,
                    until: Instant,
                    now: Instant,
                ): Boolean {
                    if (!raced) {
                        raced = true
                        val credit = RecordedEntry(source, EntryKind.CREDIT, Money(500))
                        val other = "other-admin"
                        repository.tryAcquireLease(id, other, until, now)
                        repository.saveIfOwner(repository.findById(id)!!.compensateManually(credit, now), other, null, until, now)
                        resolutions.append(ManualResolution(id, UUID.randomUUID(), "first", creditKey, now))
                        outcomeMetrics.finished(TransferStatus.COMPENSATED, TransferOutcomeMetrics.MANUAL_COMPENSATION, Duration.ZERO)
                        repository.releaseLease(id, other)
                    }
                    return repository.tryAcquireLease(id, owner, until, now)
                }
            }
        val useCase =
            CompensateTransferManuallyUseCase(
                racing,
                resolutions,
                accounts,
                outbox,
                dailyLimits,
                tx,
                settings,
                correlation,
                clock,
                outcomeMetrics,
                newOwner,
            )

        val outcome = useCase.execute(id, admin, "second", creditKey)

        assertThat(outcome).isInstanceOfSatisfying(CompensateManuallyOutcome.Compensated::class.java) { assertThat(it.repeated).isTrue() }
        assertThat(outcomeMetrics.finished).hasSize(1)
    }

    @Test
    fun `a refused manual compensation counts nothing`() {
        givenTransfer(TransferStep.Credit)
        compensate.execute(id, admin, "not compensating", creditKey)
        compensate.execute(id, admin, "unknown credit", "unknown-credit")
        repository.holdLease(id, "scheduler-run", start.plusSeconds(30))
        compensate.execute(id, admin, "busy", creditKey)

        assertThat(outcomeMetrics.finished).isEmpty()
    }

    @Test
    fun `a manual compensation whose transaction fails counts nothing`() {
        givenTransfer()
        val failingOutbox =
            object : EventOutbox {
                override fun append(event: TransferEvent) = error("outbox down")
            }
        val useCase =
            CompensateTransferManuallyUseCase(
                repository,
                resolutions,
                accounts,
                failingOutbox,
                dailyLimits,
                tx,
                settings,
                correlation,
                clock,
                outcomeMetrics,
                newOwner,
            )

        assertThatThrownBy { useCase.execute(id, admin, "why", creditKey) }.hasMessage("outbox down")

        assertThat(outcomeMetrics.finished).isEmpty()
    }

    @Test
    fun `a metric that cannot be recorded does not undo the manual compensation`() {
        givenTransfer()
        val brokenMetrics =
            object : TransferOutcomeMetrics {
                override fun finished(
                    status: TransferStatus,
                    reason: String?,
                    sagaDuration: Duration,
                ) = error("registry down")
            }
        val useCase =
            CompensateTransferManuallyUseCase(
                repository,
                resolutions,
                accounts,
                outbox,
                dailyLimits,
                tx,
                settings,
                correlation,
                clock,
                brokenMetrics,
                newOwner,
            )

        assertThat(useCase.execute(id, admin, "why", creditKey)).isInstanceOf(CompensateManuallyOutcome.Compensated::class.java)
    }
}
