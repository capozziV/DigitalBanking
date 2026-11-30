package io.github.capozziv.digitalbanking.outbox.relay

import io.github.capozziv.digitalbanking.outbox.OutboxEventEnvelope
import io.github.capozziv.digitalbanking.outbox.PendingEvent
import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.Tracer
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator
import io.opentelemetry.context.Context
import io.opentelemetry.context.propagation.TextMapGetter
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Publishes the outbox in position order. Only the instance holding the relay lock publishes; a failed
 * event blocks the later events of its aggregate until the next cycle, while other aggregates go on.
 * A failed event is retried after an exponential backoff (see [OutboxRelaySettings.retryBackoff]), so a broker
 * outage does not turn every cycle into a retry and a log line. A cycle stops publishing after [OutboxRelaySettings.maxCycleDuration]; the rest waits for the next one.
 *
 * Each publication is a producer span `outbox publish <eventType>`, child of the `traceparent` the writer recorded
 * with the event, so the event joins the trace of the request that wrote it. The message carries the `traceparent` of
 * that span. An event without a valid `traceparent` (written before tracing, or malformed) is published all the same,
 * in a new trace. The default [tracer] is a no-op: the message then carries the recorded `traceparent` unchanged.
 */
class OutboxRelay(
    private val store: OutboxStore,
    private val publisher: EventPublisher,
    private val settings: OutboxRelaySettings,
    private val clock: Clock,
    private val metrics: OutboxMetrics,
    private val tracer: Tracer = OpenTelemetry.noop().getTracer(INSTRUMENTATION_SCOPE),
) {
    /** Instant before which a failed event (by position) is not retried. */
    private val retryNotBefore = mutableMapOf<Long, Instant>()

    fun runCycle() {
        val ranAsLeader = store.asLeader(settings.lockKey) { publishBatch() }
        if (ranAsLeader == null) {
            retryNotBefore.clear()
            log.debug("Outbox relay lock held by another instance; skipping cycle")
        }
        metrics.recordCycle()
        metrics.recordBacklog(store.backlog(clock.instant(), settings.alertAfterAttempts))
    }

    private fun publishBatch() {
        val deadline = clock.instant().plus(settings.maxCycleDuration)
        val blockedAggregates = mutableSetOf<String>()
        for (event in store.fetchPending(settings.batchSize)) {
            if (!clock.instant().isBefore(deadline)) {
                log.warn(
                    "Outbox relay cycle exceeded its maximum duration of {}; remaining events wait for the next cycle",
                    settings.maxCycleDuration,
                )
                return
            }
            if (event.aggregateId in blockedAggregates) continue
            if (isInBackoff(event)) {
                blockedAggregates += event.aggregateId
                continue
            }
            withCorrelationId(event.correlationId) {
                if (!publish(event)) blockedAggregates += event.aggregateId
            }
        }
    }

    /** A broker failure is recorded on the event; a database failure propagates and rolls the cycle back. */
    private fun publish(event: PendingEvent): Boolean {
        val span = startPublishSpan(event)
        try {
            span.makeCurrent().use {
                try {
                    publisher.publish(event.copy(traceParent = traceParentOf(span) ?: event.traceParent))
                } catch (e: Exception) {
                    span.recordException(e)
                    span.setStatus(StatusCode.ERROR)
                    store.markFailed(event.position, describe(e))
                    metrics.recordPublishFailure()
                    logFailure(event, e)
                    retryNotBefore[event.position] = clock.instant().plus(backoff(event.attempts + 1))
                    return false
                }
                store.markPublished(event.position, clock.instant())
                retryNotBefore.remove(event.position)
                return true
            }
        } catch (e: Exception) {
            span.recordException(e)
            span.setStatus(StatusCode.ERROR)
            throw e
        } finally {
            span.end()
        }
    }

    private fun startPublishSpan(event: PendingEvent): Span {
        val builder =
            tracer
                .spanBuilder("outbox publish ${event.eventType}")
                .setParent(parentContextOf(event.traceParent))
                .setSpanKind(SpanKind.PRODUCER)
                .setAttribute(EVENT_ID_ATTRIBUTE, event.eventId.toString())
                .setAttribute(EVENT_TYPE_ATTRIBUTE, event.eventType)
        event.correlationId?.let { builder.setAttribute(CORRELATION_ID_ATTRIBUTE, it) }
        return builder.startSpan()
    }

    /**
     * The context of the recorded `traceparent`, or the root context (a new trace) when it is missing or malformed.
     * Never the current context: a scheduler span around the cycle is not the event's trace.
     */
    private fun parentContextOf(traceParent: String?): Context {
        if (traceParent.isNullOrBlank()) return Context.root()
        return runCatching { propagator.extract(Context.root(), traceParent, TraceParentGetter) }.getOrElse { Context.root() }
    }

    /** The `traceparent` of [span], or null when it has no valid context. */
    private fun traceParentOf(span: Span): String? {
        var traceParent: String? = null
        propagator.inject(Context.root().with(span), null) { _, key, value ->
            if (key == OutboxEventEnvelope.TRACE_PARENT_KEY) traceParent = value
        }
        return traceParent
    }

    /** Reads a single `traceparent` value as the whole carrier. */
    private object TraceParentGetter : TextMapGetter<String> {
        override fun keys(carrier: String): Iterable<String> = listOf(OutboxEventEnvelope.TRACE_PARENT_KEY)

        override fun get(
            carrier: String?,
            key: String,
        ): String? = if (key == OutboxEventEnvelope.TRACE_PARENT_KEY) carrier else null
    }

    private fun isInBackoff(event: PendingEvent): Boolean {
        val notBefore = retryNotBefore[event.position] ?: return false
        return clock.instant().isBefore(notBefore)
    }

    private fun backoff(attempts: Int): Duration {
        val doublings = (attempts - 1).coerceIn(0, MAX_DOUBLINGS)
        return minOf(settings.retryBackoff.multipliedBy(1L shl doublings), settings.maxRetryBackoff)
    }

    private fun logFailure(
        event: PendingEvent,
        error: Exception,
    ) {
        val attempts = event.attempts + 1
        val message =
            "Outbox event publication failed; later events of the aggregate wait for the next cycle " +
                "(position={}, eventId={}, aggregateId={}, eventType={}, attempts={}, error={})"
        val arguments = arrayOf<Any>(event.position, event.eventId, event.aggregateId, event.eventType, attempts, describe(error))
        if (attempts == settings.alertAfterAttempts) {
            log.error(message, *arguments, error)
        } else {
            log.warn(message, *arguments)
        }
    }

    private fun describe(error: Exception): String = "${error.javaClass.name}: ${error.message}".take(MAX_ERROR_LENGTH)

    private inline fun withCorrelationId(
        correlationId: String?,
        block: () -> Unit,
    ) {
        val previous = MDC.get(OutboxEventEnvelope.CORRELATION_ID_MDC_KEY)
        if (correlationId == null) {
            MDC.remove(OutboxEventEnvelope.CORRELATION_ID_MDC_KEY)
        } else {
            MDC.put(OutboxEventEnvelope.CORRELATION_ID_MDC_KEY, correlationId)
        }
        try {
            block()
        } finally {
            if (previous == null) {
                MDC.remove(OutboxEventEnvelope.CORRELATION_ID_MDC_KEY)
            } else {
                MDC.put(OutboxEventEnvelope.CORRELATION_ID_MDC_KEY, previous)
            }
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(OutboxRelay::class.java)
        private val propagator: W3CTraceContextPropagator = W3CTraceContextPropagator.getInstance()

        /** Instrumentation scope of the publish spans. */
        const val INSTRUMENTATION_SCOPE = "io.github.capozziv.digitalbanking.outbox-relay"
        private const val EVENT_ID_ATTRIBUTE = "event.id"
        private const val EVENT_TYPE_ATTRIBUTE = "event.type"
        private const val CORRELATION_ID_ATTRIBUTE = "correlation.id"
        private const val MAX_ERROR_LENGTH = 2000
        private const val MAX_DOUBLINGS = 20
    }
}
