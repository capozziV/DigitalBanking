package io.github.capozziv.digitalbanking.outbox

import com.fasterxml.uuid.Generators
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator
import io.opentelemetry.context.Context
import org.slf4j.MDC
import org.springframework.jdbc.core.simple.JdbcClient
import java.time.Clock
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * Records outbox messages through the given [JdbcClient], so the insert joins the caller's
 * connection and transaction. Publishing is the relay's job.
 *
 * Besides the correlation ID of the MDC, each row keeps the W3C `traceparent` of the current span, so the relay's
 * publish span (and the consumers after it) join the trace of the request that wrote the event.
 */
class JdbcOutboxWriter(
    private val jdbcClient: JdbcClient,
    private val clock: Clock,
) {
    private val eventIdGenerator = Generators.timeBasedEpochGenerator()

    fun write(message: OutboxMessage) {
        jdbcClient
            .sql(
                """
                insert into outbox (event_id, aggregate_id, event_type, event_version, payload, correlation_id, trace_parent, occurred_at)
                values (:eventId, :aggregateId, :eventType, :eventVersion, cast(:payload as jsonb), :correlationId, :traceParent, :occurredAt)
                """.trimIndent(),
            ).param("eventId", eventIdGenerator.generate())
            .param("aggregateId", message.aggregateId)
            .param("eventType", message.eventType)
            .param("eventVersion", message.eventVersion)
            .param("payload", message.payloadJson)
            .param("correlationId", MDC.get(OutboxEventEnvelope.CORRELATION_ID_MDC_KEY))
            .param("traceParent", currentTraceParent())
            .param("occurredAt", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))
            .update()
    }

    /** The `traceparent` of the current span, or null without a valid one (no span, or tracing off). */
    private fun currentTraceParent(): String? {
        val carrier = mutableMapOf<String, String>()
        W3CTraceContextPropagator.getInstance().inject(Context.current(), carrier) { map, key, value -> map?.put(key, value) }
        return carrier[TRACE_PARENT]
    }

    private companion object {
        const val TRACE_PARENT = "traceparent"
    }
}
