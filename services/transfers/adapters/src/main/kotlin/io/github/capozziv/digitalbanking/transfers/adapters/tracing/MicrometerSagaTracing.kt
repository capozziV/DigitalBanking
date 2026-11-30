package io.github.capozziv.digitalbanking.transfers.adapters.tracing

import io.github.capozziv.digitalbanking.observability.CorrelationId
import io.github.capozziv.digitalbanking.transfers.application.port.SagaTracing
import io.github.capozziv.digitalbanking.transfers.application.port.StepSpanOutcome
import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import io.github.capozziv.digitalbanking.transfers.domain.TransferStep
import io.micrometer.tracing.Span
import io.micrometer.tracing.Tracer
import io.micrometer.tracing.propagation.Propagator
import io.opentelemetry.api.trace.StatusCode
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import java.util.UUID

/**
 * [SagaTracing] on Micrometer Tracing (the OpenTelemetry bridge of Spring Boot), with the W3C propagation.
 *
 * Spans carry only `transfer.id`, `account.id` (steps), `transfer.step`, `transfer.status` and `correlation.id` (from the MDC, where the request filter or the
 * scheduler puts it). A span that cannot be opened is logged and the block runs without it: tracing never stops the
 * saga. The export itself is asynchronous and in batches (Spring Boot), so a collector that is down never slows it.
 *
 * Marking a refused step as an error ([markAsError]) goes through `Span.current()` of the OpenTelemetry API, so it works
 * only with the OpenTelemetry bridge of Micrometer Tracing. With another bridge the current span is invalid and a
 * refusal silently stops marking the span as an error.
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

    override fun tagCurrentSpan(transferId: UUID) {
        runCatching { tracer.currentSpan()?.tag(TRANSFER_ID, transferId.toString()) }
            .onFailure { log.warn("could not tag the current span; going on without it", it) }
    }

    override fun <T> resume(
        traceParent: String?,
        transferId: UUID,
        statusOf: (T) -> TransferStatus?,
        block: () -> T,
    ): T {
        val span = open { childOf(traceParent).name(SAGA_SPAN).tagged(transferId).start() } ?: return block()
        return runIn(span, block) { result ->
            statusOf(result)?.let { span.tag(TRANSFER_STATUS, it.name) }
            null
        }
    }

    override fun <T> step(
        step: TransferStep,
        transferId: UUID,
        accountId: UUID,
        block: () -> T,
        outcome: (T) -> StepSpanOutcome,
    ): T {
        val span =
            open {
                tracer
                    .nextSpan()
                    .name(spanName(step))
                    .tag(TRANSFER_STEP, step.name)
                    .tag(ACCOUNT_ID, accountId.toString())
                    .tagged(transferId)
                    .start()
            } ?: return block()
        return runIn(span, block) { result ->
            val ended = outcome(result)
            ended.status?.let { span.tag(TRANSFER_STATUS, it.name) }
            (ended as? StepSpanOutcome.Error)?.reason
        }
    }

    /**
     * The builder of the saga span: a child of [traceParent], or the root of a new trace when it is null or malformed.
     * Extraction runs with no current span, so a malformed value never falls back to the span of the caller (the
     * current span of the thread, such as the HTTP request of an admin's retry).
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

    /** Runs [block] with [span] current, ending it as an error with the reason [errorOf] gives (status only, no exception event), or the exception. */
    private fun <T> runIn(
        span: Span,
        block: () -> T,
        errorOf: (T) -> String?,
    ): T {
        try {
            return tracer.withSpan(span).use {
                val result = block()
                errorOf(result)?.let(::markAsError)
                result
            }
        } catch (error: Throwable) {
            span.error(error)
            throw error
        } finally {
            span.end()
        }
    }

    /**
     * Sets the status of the current span (the one [runIn] made current) to error with [reason]. Span.error of
     * Micrometer would also record an exception event, which a refusal is not.
     */
    private fun markAsError(reason: String) {
        io.opentelemetry.api.trace.Span
            .current()
            .setStatus(StatusCode.ERROR, reason)
    }

    companion object {
        const val SAGA_SPAN = "transfer saga"
        const val TRANSFER_ID = "transfer.id"
        const val TRANSFER_STEP = "transfer.step"
        const val ACCOUNT_ID = "account.id"
        const val TRANSFER_STATUS = "transfer.status"
        const val CORRELATION_ID = "correlation.id"
        private const val TRACE_PARENT = "traceparent"
        private val log = LoggerFactory.getLogger(MicrometerSagaTracing::class.java)

        /** `ReserveLimit`, `Debit`, `Credit`, `ResolveDebit`, `Compensate`...: the name of the step in the code. */
        fun spanName(step: TransferStep): String = step::class.simpleName ?: step.name
    }
}
