package io.github.capozziv.digitalbanking.transfers.adapters.tracing

import io.github.capozziv.digitalbanking.observability.CorrelationId
import io.github.capozziv.digitalbanking.transfers.application.port.SagaTracing
import io.github.capozziv.digitalbanking.transfers.application.port.StepSpanOutcome
import io.github.capozziv.digitalbanking.transfers.domain.TransferStep
import io.micrometer.tracing.Span
import io.micrometer.tracing.Tracer
import io.micrometer.tracing.propagation.Propagator
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import java.util.UUID

/**
 * [SagaTracing] on Micrometer Tracing (the OpenTelemetry bridge of Spring Boot), with the W3C propagation.
 *
 * Spans carry only `transfer.id`, `transfer.step` and `correlation.id` (from the MDC, where the request filter or the
 * scheduler puts it). A span that cannot be opened is logged and the block runs without it: tracing never stops the
 * saga. The export itself is asynchronous and in batches (Spring Boot), so a collector that is down never slows it.
 */
class MicrometerSagaTracing(
    private val tracer: Tracer,
    private val propagator: Propagator,
) : SagaTracing {
    override fun currentTraceParent(): String? {
        val span = tracer.currentSpan() ?: return null
        val carrier = mutableMapOf<String, String>()
        propagator.inject(span.context(), carrier) { map, key, value -> map?.set(key, value) }
        return carrier[TRACE_PARENT]
    }

    override fun <T> resume(
        traceParent: String?,
        transferId: UUID,
        block: () -> T,
    ): T {
        val span = open { childOf(traceParent).name(SAGA_SPAN).tagged(transferId).start() } ?: return block()
        return runIn(span, block) { null }
    }

    override fun <T> step(
        step: TransferStep,
        transferId: UUID,
        block: () -> T,
        outcome: (T) -> StepSpanOutcome,
    ): T {
        val span =
            open {
                tracer
                    .nextSpan()
                    .name(spanName(step))
                    .tag(TRANSFER_STEP, step.name)
                    .tagged(transferId)
                    .start()
            } ?: return block()
        return runIn(span, block) { (outcome(it) as? StepSpanOutcome.Error)?.reason }
    }

    /**
     * The builder of the saga span: a child of [traceParent], or the root of a new trace when it is null or malformed.
     * Extraction runs with no current span, so a malformed value never falls back to the span of the caller (the
     * scheduler tick).
     */
    private fun childOf(traceParent: String?): Span.Builder =
        tracer.withSpan(null).use {
            if (traceParent.isNullOrBlank()) {
                tracer.spanBuilder().setNoParent()
            } else {
                propagator.extract(mapOf(TRACE_PARENT to traceParent)) { carrier, key -> carrier[key] }
            }
        }

    private fun Span.Builder.tagged(transferId: UUID): Span.Builder =
        tag(TRANSFER_ID, transferId.toString()).also { builder ->
            MDC.get(CorrelationId.MDC_KEY)?.takeIf { it.isNotBlank() }?.let { builder.tag(CORRELATION_ID, it) }
        }

    private fun Span.tagged(transferId: UUID): Span =
        tag(TRANSFER_ID, transferId.toString()).also { span ->
            MDC.get(CorrelationId.MDC_KEY)?.takeIf { it.isNotBlank() }?.let { span.tag(CORRELATION_ID, it) }
        }

    private fun open(start: () -> Span): Span? =
        runCatching(start)
            .onFailure { log.warn("could not open a saga span; running without it", it) }
            .getOrNull()

    /** Runs [block] with [span] current, ending it as an error with the reason [errorOf] gives, or the exception. */
    private fun <T> runIn(
        span: Span,
        block: () -> T,
        errorOf: (T) -> String?,
    ): T {
        try {
            val result = tracer.withSpan(span).use { block() }
            errorOf(result)?.let { span.error(StepFailure(it)) }
            return result
        } catch (error: Throwable) {
            span.error(error)
            throw error
        } finally {
            span.end()
        }
    }

    /** The reason a step span ends as an error, as its status description (no stack: it is not a failure of the code). */
    private class StepFailure(
        reason: String,
    ) : RuntimeException(reason, null, false, false)

    companion object {
        const val SAGA_SPAN = "transfer saga"
        const val TRANSFER_ID = "transfer.id"
        const val TRANSFER_STEP = "transfer.step"
        const val CORRELATION_ID = "correlation.id"
        private const val TRACE_PARENT = "traceparent"
        private val log = LoggerFactory.getLogger(MicrometerSagaTracing::class.java)

        /** `ReserveLimit`, `Debit`, `Credit`, `ResolveDebit`, `Compensate`...: the name of the step in the code. */
        fun spanName(step: TransferStep): String = step::class.simpleName ?: step.name
    }
}
