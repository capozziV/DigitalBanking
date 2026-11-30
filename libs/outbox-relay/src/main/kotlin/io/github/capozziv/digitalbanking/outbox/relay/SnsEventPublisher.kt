package io.github.capozziv.digitalbanking.outbox.relay

import io.github.capozziv.digitalbanking.outbox.OutboxEventEnvelope
import io.github.capozziv.digitalbanking.outbox.PendingEvent
import software.amazon.awssdk.services.sns.SnsClient
import software.amazon.awssdk.services.sns.model.MessageAttributeValue
import java.time.Duration

/**
 * Publishes to an SNS FIFO topic: the body is the [OutboxEventEnvelope], the message group is the aggregate
 * (order per aggregate) and the deduplication id is the event id. `eventType` and `correlationId` also
 * go as message attributes, as does the W3C `traceparent` of the publish span, so subscriptions with raw message delivery can read them without the body.
 * Each call is limited to [publishTimeout] (use [OutboxRelaySettings.publishTimeout]).
 */
class SnsEventPublisher(
    private val snsClient: SnsClient,
    private val topicArn: String,
    private val publishTimeout: Duration,
) : EventPublisher {
    override fun publish(event: PendingEvent) {
        val attributes =
            buildMap {
                put(EVENT_TYPE_ATTRIBUTE, stringAttribute(event.eventType))
                event.correlationId?.let { put(CORRELATION_ID_ATTRIBUTE, stringAttribute(it)) }
                event.traceParent?.let { put(TRACE_PARENT_ATTRIBUTE, stringAttribute(it)) }
            }
        snsClient.publish {
            it
                .topicArn(topicArn)
                .message(OutboxEventEnvelope.toJson(event))
                .messageGroupId(event.aggregateId)
                .messageDeduplicationId(event.eventId.toString())
                .messageAttributes(attributes)
                .overrideConfiguration { config -> config.apiCallTimeout(publishTimeout) }
        }
    }

    private fun stringAttribute(value: String) =
        MessageAttributeValue
            .builder()
            .dataType("String")
            .stringValue(value)
            .build()

    companion object {
        const val EVENT_TYPE_ATTRIBUTE = "eventType"
        const val CORRELATION_ID_ATTRIBUTE = "correlationId"

        /** W3C Trace Context, read by the consumer's SQS observation (raw message delivery: attributes become headers). */
        const val TRACE_PARENT_ATTRIBUTE = "traceparent"
    }
}
