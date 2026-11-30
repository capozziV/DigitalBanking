package io.github.capozziv.digitalbanking.transfers.application.usecase

import io.github.capozziv.digitalbanking.transfers.application.RetryBackoff
import io.github.capozziv.digitalbanking.transfers.application.port.AccountsGateway
import io.github.capozziv.digitalbanking.transfers.application.port.CallResult
import io.github.capozziv.digitalbanking.transfers.application.port.DailyLimitGateway
import io.github.capozziv.digitalbanking.transfers.application.port.EventOutbox
import io.github.capozziv.digitalbanking.transfers.application.port.ReservationResult
import io.github.capozziv.digitalbanking.transfers.application.port.SagaTracing
import io.github.capozziv.digitalbanking.transfers.application.port.StepRecord
import io.github.capozziv.digitalbanking.transfers.application.port.StepSpanOutcome
import io.github.capozziv.digitalbanking.transfers.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.transfers.application.port.TransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.application.port.TransferRepository
import io.github.capozziv.digitalbanking.transfers.application.port.TransferStepLog
import io.github.capozziv.digitalbanking.transfers.domain.StepCall
import io.github.capozziv.digitalbanking.transfers.domain.StepOutcome
import io.github.capozziv.digitalbanking.transfers.domain.Transfer
import io.github.capozziv.digitalbanking.transfers.domain.TransferStep
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Runs the transfer saga while [owner] holds the transfer's lease.
 *
 * Each step calls `accounts` (or the daily limit, for `ReserveLimit`) outside any transaction, then records the result
 * in one short transaction (lease-guarded save that also renews the lease, step records, terminal event). A transfer
 * that ends failed or compensated with its daily limit reserved releases it after that transaction (best effort). The loop stops on a terminal step,
 * on a transient failure (the scheduler retries at `next_attempt_at`), when a step does not change after a refusal,
 * when the lease is lost, or when too little of the lease is left to make another call safely.
 *
 * Each step's call (with its immediate repeats) runs under its own span ([SagaTracing.step]), marked as an error with
 * the refusal reason or the transient failure. The run that saves the final status records it once in
 * [TransferOutcomeMetrics]; a run that loses the lease records nothing, since another run then owns the transfer.
 */
class RunTransferSagaUseCase(
    private val transfers: TransferRepository,
    private val stepLog: TransferStepLog,
    private val accounts: AccountsGateway,
    private val dailyLimits: DailyLimitGateway,
    private val outbox: EventOutbox,
    private val tx: TransactionRunner,
    private val backoff: RetryBackoff,
    private val settings: SagaSettings,
    private val clock: Clock,
    private val tracing: SagaTracing,
    private val metrics: TransferOutcomeMetrics,
) {
    /**
     * Returns the transfer as persisted by the last step, or `null` when the lease could not be taken,
     * the transfer does not exist, or the lease was lost mid-run (another instance now owns it; nothing more is written).
     * A non-null return is also the persisted state when the run stops for lack of lease margin before a call
     * (nothing is written then; the scheduler resumes the transfer once the lease expires).
     *
     * [busyAttempts] is the total number of calls (the first included) a step makes in a row on `503` transient
     * failures; the default `1` means no immediate repeat. Every call is logged in the step log, but only the final
     * result advances the transfer's `attempts`.
     */
    fun execute(
        transferId: UUID,
        owner: String,
        busyAttempts: Int = 1,
    ): Transfer? {
        val now = clock.instant()
        val leaseUntil = now.plus(settings.lease)
        val acquired = tx.inTransaction { transfers.tryAcquireLease(transferId, owner, leaseUntil, now) }
        if (!acquired) return null
        val run = Run(transferId, owner, busyAttempts, leaseUntil)
        try {
            return run.steps()
        } finally {
            runCatching { tx.inTransaction { transfers.releaseLease(transferId, owner) } }
                .onFailure {
                    LOG.log(
                        System.Logger.Level.WARNING,
                        "could not release the lease of transfer $transferId (correlation ${run.correlationId})",
                        it,
                    )
                }
        }
    }

    private inner class Run(
        private val transferId: UUID,
        private val owner: String,
        private val busyAttempts: Int,
        private var leaseUntil: Instant,
    ) {
        /** Set once the transfer is loaded, so the lease release can log it even when the run fails. */
        var correlationId: String? = null
            private set

        fun steps(): Transfer? {
            var transfer = tx.inTransaction { transfers.findById(transferId) } ?: return null
            correlationId = transfer.correlationId
            while (true) {
                val call = transfer.step.call(transfer) ?: return transfer
                val pending = mutableListOf<StepRecord>()
                val run =
                    tracing.step(
                        transfer.step,
                        transfer.id,
                        call.accountId,
                        { callAndAdvance(transfer, call, pending) },
                        ::spanOutcome,
                    )
                val result = run.result ?: return transfer
                val at = run.at
                val next = run.next
                val terminal = next.step is TransferStep.Terminal
                val retryLater = !terminal && (result.outcome is StepOutcome.TransientFailure || next.step == transfer.step)
                // A step that goes on right away is saved as due now, so the scheduler resumes it if this process dies.
                val nextAttemptAt =
                    when {
                        terminal -> null
                        retryLater -> at.plus(retryDelay(transfer, next, result))
                        else -> at
                    }
                val renewedUntil = at.plus(settings.lease)
                val event = next.terminalEvent()
                pending += record(transfer, result, at)

                val saved =
                    tx.inTransaction {
                        val owned = transfers.saveIfOwner(next, owner, nextAttemptAt, renewedUntil, at)
                        if (owned) {
                            pending.forEach(stepLog::append)
                            if (event != null) outbox.append(event)
                        }
                        owned
                    }
                if (!saved) {
                    LOG.log(
                        System.Logger.Level.WARNING,
                        "lease lost while running transfer {0} (correlation {1}); stopping without effect",
                        transferId,
                        transfer.correlationId,
                    )
                    return null
                }
                leaseUntil = renewedUntil
                logUnexpected(transfer, result)
                if (terminal) {
                    releaseLimitIfReserved(next)
                    recordFinished(next)
                }

                transfer = next
                if (terminal || retryLater) return transfer
            }
        }

        /** The call and the transfer after it, together, so the step span can end with the status the transfer has then. */
        private fun callAndAdvance(
            transfer: Transfer,
            call: StepCall,
            pending: MutableList<StepRecord>,
        ): StepRun {
            val result = callStep(transfer, call, pending) ?: return StepRun(null, transfer, clock.instant())
            val at = clock.instant()
            return StepRun(result, transfer.advance(result.outcome, at), at)
        }

        /**
         * Makes the step's call, repeated right away on `503` up to [busyAttempts] calls in all; each repeated result is
         * added to [pending]. Null means stop without writing (too little lease left).
         */
        private fun callStep(
            transfer: Transfer,
            call: StepCall,
            pending: MutableList<StepRecord>,
        ): CallResult? {
            var result = callIfLeaseAllows(transfer, call) ?: return null
            var attempts = 1
            while (isBusy(result) && attempts < busyAttempts) {
                pending += record(transfer, result, clock.instant())
                result = callIfLeaseAllows(transfer, call) ?: return null
                attempts++
            }
            return result
        }

        /**
         * Makes the step's call (`accounts` or the daily limit) only while the worst-case call still ends inside the
         * lease; null means stop without writing.
         */
        private fun callIfLeaseAllows(
            transfer: Transfer,
            call: StepCall,
        ): CallResult? {
            if (!clock.instant().isBefore(leaseUntil.minus(settings.callBudget))) {
                LOG.log(
                    System.Logger.Level.WARNING,
                    "lease of transfer {0} (correlation {1}) ends too soon for another call; stopping without effect",
                    transfer.id,
                    transfer.correlationId,
                )
                return null
            }
            return when (call) {
                is StepCall.Accounts -> accounts.perform(call)
                is StepCall.ReserveLimit -> reserveLimit(call)
            }
        }
    }

    /** [result] is null when the lease was too short for the call: nothing happened, [next] is the transfer as it was. */
    private class StepRun(
        val result: CallResult?,
        val next: Transfer,
        val at: Instant,
    )

    private fun spanOutcome(run: StepRun): StepSpanOutcome {
        val result = run.result ?: return StepSpanOutcome.Error(LEASE_TOO_SHORT)
        // A transient failure ends with a fixed reason, never the detail of the call: it can carry text from the HTTP client.
        return when (val outcome = result.outcome) {
            StepOutcome.Success -> StepSpanOutcome.Ok(run.next.status)
            is StepOutcome.Refused -> StepSpanOutcome.Error(outcome.reason, run.next.status)
            StepOutcome.TransientFailure -> StepSpanOutcome.Error(TRANSIENT_FAILURE, run.next.status)
        }
    }

    /** Best effort, like the release of the limit: a metric that cannot be recorded never undoes a saved final status. */
    private fun recordFinished(transfer: Transfer) {
        runCatching { metrics.finished(transfer.status, transfer.failureReason, Duration.between(transfer.createdAt, transfer.updatedAt)) }
            .onFailure {
                LOG.log(
                    System.Logger.Level.WARNING,
                    "could not record the outcome of transfer ${transfer.id} (correlation ${transfer.correlationId})",
                    it,
                )
            }
    }

    /** The daily limit answers inside `transfers`, so there is no HTTP status; the result maps onto a step outcome. */
    private fun reserveLimit(call: StepCall.ReserveLimit): CallResult =
        when (dailyLimits.reserve(call.transferId, call.accountId, call.day, call.amount)) {
            ReservationResult.RESERVED -> CallResult(StepOutcome.Success, null, null)
            ReservationResult.EXCEEDED -> CallResult(StepOutcome.Refused(StepOutcome.DAILY_LIMIT_EXCEEDED), null, null)
            ReservationResult.UNAVAILABLE -> CallResult(StepOutcome.TransientFailure, null, "daily limit unavailable")
        }

    /**
     * A failed or compensated transfer gives its reservation back, after the terminal state is saved. Best effort: the
     * source of truth already stopped counting the transfer, and the Redis counter is rebuilt when its TTL ends.
     */
    private fun releaseLimitIfReserved(transfer: Transfer) {
        val releases = transfer.limitReserved && (transfer.step == TransferStep.Failed || transfer.step == TransferStep.Compensated)
        if (!releases) return
        runCatching { dailyLimits.release(transfer.id, transfer.sourceAccountId, transfer.limitDay) }
            .onFailure {
                LOG.log(
                    System.Logger.Level.WARNING,
                    "could not release the daily limit of transfer ${transfer.id} (correlation ${transfer.correlationId})",
                    it,
                )
            }
    }

    private fun retryDelay(
        transfer: Transfer,
        next: Transfer,
        result: CallResult,
    ) = if (transfer.step == TransferStep.Compensate && result.outcome is StepOutcome.Refused) {
        backoff.max
    } else {
        // Known gap (M2, deferred): right after a step change attempts restarts, so the initial delay can repeat twice.
        backoff.delayBeforeRetry(next.attempts.coerceAtLeast(1))
    }

    private fun isBusy(result: CallResult) = result.outcome is StepOutcome.TransientFailure && result.httpStatus == HTTP_SERVICE_UNAVAILABLE

    private fun logUnexpected(
        transfer: Transfer,
        result: CallResult,
    ) {
        val outcome = result.outcome
        val unexpected =
            outcome is StepOutcome.Refused &&
                (
                    transfer.step == TransferStep.Compensate ||
                        (
                            (transfer.step == TransferStep.ResolveDebit || transfer.step == TransferStep.ResolveCredit) &&
                                outcome.reason != StepOutcome.ENTRY_NOT_FOUND
                        )
                )
        if (unexpected) {
            LOG.log(
                System.Logger.Level.ERROR,
                "unexpected refusal in step {0} of transfer {1} (correlation {2}): {3}",
                transfer.step.name,
                transfer.id,
                transfer.correlationId,
                outcome.reason,
            )
        }
    }

    private fun record(
        transfer: Transfer,
        result: CallResult,
        at: Instant,
    ): StepRecord {
        val (name, reason) =
            when (val outcome = result.outcome) {
                StepOutcome.Success -> "SUCCESS" to null
                is StepOutcome.Refused -> "REFUSED" to outcome.reason
                StepOutcome.TransientFailure -> "TRANSIENT_FAILURE" to null
            }
        return StepRecord(transfer.id, transfer.step.name, name, result.httpStatus, result.detail ?: reason, at)
    }

    private companion object {
        const val HTTP_SERVICE_UNAVAILABLE = 503
        const val LEASE_TOO_SHORT = "lease-too-short"
        const val TRANSIENT_FAILURE = "transient-failure"
        val LOG: System.Logger = System.getLogger(RunTransferSagaUseCase::class.java.name)
    }
}
