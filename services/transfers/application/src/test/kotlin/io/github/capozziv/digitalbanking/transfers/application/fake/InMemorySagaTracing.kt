package io.github.capozziv.digitalbanking.transfers.application.fake

import io.github.capozziv.digitalbanking.transfers.application.port.SagaTracing
import io.github.capozziv.digitalbanking.transfers.application.port.StepSpanOutcome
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
        val outcome: StepSpanOutcome,
        /** The trace parent of the resume this step ran under, or null when it ran outside any. */
        val resumedFrom: String?,
    )

    data class Resume(
        val traceParent: String?,
        val transferId: UUID,
    )

    val steps = mutableListOf<StepSpan>()
    val resumes = mutableListOf<Resume>()
    private var resumedFrom: String? = null

    override fun currentTraceParent(): String? = traceParent

    override fun <T> resume(
        traceParent: String?,
        transferId: UUID,
        block: () -> T,
    ): T {
        resumes += Resume(traceParent, transferId)
        val previous = resumedFrom
        resumedFrom = traceParent
        try {
            return block()
        } finally {
            resumedFrom = previous
        }
    }

    override fun <T> step(
        step: TransferStep,
        transferId: UUID,
        block: () -> T,
        outcome: (T) -> StepSpanOutcome,
    ): T {
        val result = block()
        steps += StepSpan(step, transferId, outcome(result), resumedFrom)
        return result
    }
}
