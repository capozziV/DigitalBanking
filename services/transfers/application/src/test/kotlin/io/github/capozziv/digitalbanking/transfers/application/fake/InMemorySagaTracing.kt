package io.github.capozziv.digitalbanking.transfers.application.fake

import io.github.capozziv.digitalbanking.transfers.application.port.SagaTracing
import io.github.capozziv.digitalbanking.transfers.application.port.StepSpanOutcome
import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import io.github.capozziv.digitalbanking.transfers.domain.TransferStep
import java.util.UUID

/**
 * Records the spans the saga would open: the step spans in the order they end, and each resume with the trace parent
 * it was given. [traceParent] plays the span current at the request.
 */
class InMemorySagaTracing(
    var traceParent: String? = null,
) : SagaTracing {
    data class StepSpan(
        val step: TransferStep,
        val transferId: UUID,
        val accountId: UUID,
        val outcome: StepSpanOutcome,
        /** The trace parent of the resume this step ran under, or null when it ran outside any. */
        val resumedFrom: String?,
    )

    data class Resume(
        val traceParent: String?,
        val transferId: UUID,
        /** The status the run ended with, or null when it did not say. */
        val status: TransferStatus?,
    )

    val steps = mutableListOf<StepSpan>()
    val resumes = mutableListOf<Resume>()

    /** The transfers whose id was put on the current span. */
    val tagged = mutableListOf<UUID>()
    private var resumedFrom: String? = null

    override fun currentTraceParent(): String? = traceParent

    override fun tagCurrentSpan(transferId: UUID) {
        tagged += transferId
    }

    override fun <T> resume(
        traceParent: String?,
        transferId: UUID,
        statusOf: (T) -> TransferStatus?,
        block: () -> T,
    ): T {
        val previous = resumedFrom
        resumedFrom = traceParent
        try {
            val result = block()
            resumes += Resume(traceParent, transferId, statusOf(result))
            return result
        } finally {
            resumedFrom = previous
        }
    }

    override fun <T> step(
        step: TransferStep,
        transferId: UUID,
        accountId: UUID,
        block: () -> T,
        outcome: (T) -> StepSpanOutcome,
    ): T {
        val result = block()
        steps += StepSpan(step, transferId, accountId, outcome(result), resumedFrom)
        return result
    }
}
