package io.github.capozziv.digitalbanking.outbox.relay

import io.github.capozziv.digitalbanking.outbox.PendingEvent
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import software.amazon.awssdk.services.sns.SnsClient
import software.amazon.awssdk.services.sns.model.PublishRequest
import software.amazon.awssdk.services.sns.model.PublishResponse
import java.time.Duration
import java.time.Instant
import java.util.UUID

class SnsEventPublisherTest {
    @Test
    fun `every publish request carries the api call timeout`() {
        val sns = CapturingSnsClient()

        SnsEventPublisher(sns, "arn:aws:sns:us-east-1:000000000000:t.fifo", Duration.ofMillis(1500)).publish(event())

        assertThat(
            sns.requests
                .single()
                .overrideConfiguration()
                .flatMap { it.apiCallTimeout() },
        ).hasValue(Duration.ofMillis(1500))
    }

    @Test
    fun `publish sends traceparent attribute when present`() {
        val sns = CapturingSnsClient()
        val traceParent = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"

        SnsEventPublisher(sns, TOPIC_ARN, Duration.ofSeconds(1)).publish(event(traceParent = traceParent))

        val attribute = sns.requests.single().messageAttributes()[SnsEventPublisher.TRACE_PARENT_ATTRIBUTE]
        assertThat(SnsEventPublisher.TRACE_PARENT_ATTRIBUTE).isEqualTo("traceparent")
        assertThat(attribute?.dataType()).isEqualTo("String")
        assertThat(attribute?.stringValue()).isEqualTo(traceParent)
    }

    @Test
    fun `publish omits traceparent when null`() {
        val sns = CapturingSnsClient()

        SnsEventPublisher(sns, TOPIC_ARN, Duration.ofSeconds(1)).publish(event(traceParent = null))

        assertThat(sns.requests.single().messageAttributes())
            .containsOnlyKeys(SnsEventPublisher.EVENT_TYPE_ATTRIBUTE)
    }

    private fun event(traceParent: String? = null) =
        PendingEvent(
            position = 1,
            eventId = UUID(0, 1),
            aggregateId = "acc-1",
            eventType = "LedgerEntryRecorded",
            eventVersion = 1,
            payloadJson = "{}",
            correlationId = null,
            occurredAt = Instant.parse("2026-10-22T14:31:00Z"),
            attempts = 0,
            traceParent = traceParent,
        )

    private companion object {
        const val TOPIC_ARN = "arn:aws:sns:us-east-1:000000000000:t.fifo"
    }

    private class CapturingSnsClient : SnsClient {
        val requests = mutableListOf<PublishRequest>()

        override fun publish(publishRequest: PublishRequest): PublishResponse {
            requests += publishRequest
            return PublishResponse.builder().messageId("m-1").build()
        }

        override fun serviceName(): String = SnsClient.SERVICE_NAME

        override fun close() = Unit
    }
}
