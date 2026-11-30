package io.github.capozziv.digitalbanking.transfers.adapters.metrics

import io.github.capozziv.digitalbanking.transfers.application.port.TransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.domain.StepOutcome
import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import java.time.Duration

/**
 * [FINISHED], a counter tagged `status` and `reason`, and [SAGA_DURATION], a timer from the request to the final status
 * tagged `status`, with its histogram published (`transfers_saga_duration_seconds_bucket` in Prometheus, for p50/p95).
 *
 * `reason` is a closed set, so a new refusal of `accounts` (whose raw problem type or `http-<status>` becomes the
 * failure reason) never creates a new series: [KNOWN_REASONS] as is, [OTHER] for anything else, [NONE] when there is no
 * reason (completed, or compensated after a debit confirmed past the deadline). No ID is ever a tag.
 */
class MicrometerTransferOutcomeMetrics(
    private val registry: MeterRegistry,
) : TransferOutcomeMetrics {
    override fun finished(
        status: TransferStatus,
        reason: String?,
        sagaDuration: Duration,
    ) {
        Counter
            .builder(FINISHED)
            .description("Transfers that reached a final status")
            .tag("status", status.name)
            .tag("reason", reasonTag(status, reason))
            .register(registry)
            .increment()
        Timer
            .builder(SAGA_DURATION)
            .description("Time from the transfer request to its final status")
            .tag("status", status.name)
            .publishPercentileHistogram()
            .register(registry)
            .record(sagaDuration)
    }

    private fun reasonTag(
        status: TransferStatus,
        reason: String?,
    ): String =
        when {
            status == TransferStatus.COMPLETED || reason == null -> NONE
            reason in KNOWN_REASONS -> reason
            else -> OTHER
        }

    companion object {
        const val FINISHED = "transfers.finished"
        const val SAGA_DURATION = "transfers.saga.duration"
        const val NONE = "none"
        const val OTHER = "other"

        /**
         * Every failure reason the saga gives on purpose: the reasons of [StepOutcome] (with the public ones the
         * transfer keeps instead of `entry-not-found`), the refusals `accounts` answers for a debit or a credit and the
         * admin's compensation by hand.
         */
        val KNOWN_REASONS: Set<String> =
            setOf(
                StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE,
                StepOutcome.ENTRY_NOT_FOUND,
                StepOutcome.DEBIT_NOT_CONFIRMED,
                StepOutcome.CREDIT_NOT_CONFIRMED,
                StepOutcome.DAILY_LIMIT_EXCEEDED,
                StepOutcome.DAILY_LIMIT_UNAVAILABLE,
                "account-blocked",
                "account-closed",
                "account-not-found",
                TransferOutcomeMetrics.MANUAL_COMPENSATION,
            )
    }
}
