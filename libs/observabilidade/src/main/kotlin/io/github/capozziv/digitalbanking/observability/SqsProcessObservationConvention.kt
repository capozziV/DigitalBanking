package io.github.capozziv.digitalbanking.observability

import io.awspring.cloud.sqs.support.observation.SqsListenerObservation
import io.micrometer.common.KeyValue
import io.micrometer.common.KeyValues

/**
 * Names and tags the consumer span of each SQS message. The span itself, and the continuation of the producer's trace,
 * come from the listener container of Spring Cloud AWS: with `spring.cloud.aws.sqs.observation-enabled: true` (off by
 * default; set in the `application.yml` of each consumer) and Spring Boot's `ObservationRegistry`, it observes each
 * message as a `ReceiverContext` whose carrier is the message headers, so Spring Boot's W3C propagator reads the
 * `traceparent` message attribute the outbox relay sends. A missing or malformed `traceparent` starts a new trace,
 * without an exception, and the message is processed all the same.
 *
 * This convention only adds what is ours: the name `<queue> process` and the `event.id` (the deduplication ID of the
 * FIFO message, which the relay sets to the event ID), `event.type` (the `eventType` message attribute) and
 * `correlation.id` (the `correlationId` message attribute) span attributes. All are high cardinality, so they go on
 * the span and never on the `spring.aws.sqs` metrics.
 */
class SqsProcessObservationConvention : SqsListenerObservation.DefaultConvention() {
    override fun getContextualName(context: SqsListenerObservation.Context): String = "${context.sourceName} process"

    override fun getCustomHighCardinalityKeyValues(context: SqsListenerObservation.Context): KeyValues {
        val eventId = context.messageDeduplicationId.takeUnless { it.isNullOrBlank() }
        val eventType =
            context.message.headers[EVENT_TYPE_HEADER]
                ?.toString()
                ?.takeUnless { it.isBlank() }
        // The MDC is no source here: the container stops this observation after the correlation ID interceptor
        // has cleaned it, so the ID is read from the message, as the interceptor does.
        val correlationId =
            context.message.headers[CorrelationIdSqsMessageInterceptor.MESSAGE_ATTRIBUTE]
                ?.toString()
                ?.takeUnless { it.isBlank() }
        return KeyValues.of(
            listOfNotNull(
                eventId?.let { KeyValue.of(EVENT_ID_ATTRIBUTE, it) },
                eventType?.let { KeyValue.of(EVENT_TYPE_ATTRIBUTE, it) },
                correlationId?.let { KeyValue.of(CorrelationIdSpanAttribute.ATTRIBUTE, it) },
            ),
        )
    }

    /**
     * Only our span attributes: drops the `messaging.message.*` ones of Spring Cloud AWS (the message, group and
     * deduplication IDs), which repeat `event.id` or add nothing.
     */
    override fun getHighCardinalityKeyValues(context: SqsListenerObservation.Context): KeyValues =
        getCustomHighCardinalityKeyValues(context)

    companion object {
        /** SQS message attribute (raw message delivery) where the outbox relay puts the event type. */
        const val EVENT_TYPE_HEADER = "eventType"

        private const val EVENT_ID_ATTRIBUTE = "event.id"
        private const val EVENT_TYPE_ATTRIBUTE = "event.type"
    }
}
