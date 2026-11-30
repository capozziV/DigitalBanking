package io.github.capozziv.digitalbanking.transfers.application.port

import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import io.github.capozziv.digitalbanking.transfers.domain.TransferStep
import java.util.UUID

/**
 * Spans of the transfer saga. The request stores [currentTraceParent] with the transfer; the scheduler runs each
 * resumed saga under [resume], so its steps join the trace of the request that created the transfer, however much
 * later they run. Each step runs under [step]. Tracing never changes the saga: a span that cannot be opened or exported
 * leaves [step] and [resume] running their block as is.
 */
interface SagaTracing {
    /** W3C `traceparent` of the current span, or null when none. */
    fun currentTraceParent(): String?

    /** Adds `transfer.id` to the span current, the server span of the `POST /transfers` that created the transfer. */
    fun tagCurrentSpan(transferId: UUID)

    /**
     * Runs [block] under a span named "transfer saga" that is a child of [traceParent]: a new trace when it is null or
     * malformed (transfers requested before the trace was stored), never the span current on the calling thread.
     * [statusOf] gives the `transfer.status` the span ends with, from the result (null: not set).
     */
    fun <T> resume(
        traceParent: String?,
        transferId: UUID,
        statusOf: (T) -> TransferStatus? = { null },
        block: () -> T,
    ): T

    /**
     * Runs one step under a span named after [step], with `transfer.step`, `transfer.id` and `account.id` ([accountId]
     * is the account the step acts on); [outcome] tells from the result whether the span ends as an error and why, and
     * the `transfer.status` the transfer has after the step.
     */
    fun <T> step(
        step: TransferStep,
        transferId: UUID,
        accountId: UUID,
        block: () -> T,
        outcome: (T) -> StepSpanOutcome,
    ): T
}

/**
 * How a step span ends: [Ok], or [Error] with the reason (a refusal reason or a transient failure). [status] is the
 * status of the transfer after the step, or null when the step did not finish (the lease ran short).
 */
sealed interface StepSpanOutcome {
    val status: TransferStatus?

    data class Ok(
        override val status: TransferStatus?,
    ) : StepSpanOutcome

    data class Error(
        val reason: String,
        override val status: TransferStatus? = null,
    ) : StepSpanOutcome
}
