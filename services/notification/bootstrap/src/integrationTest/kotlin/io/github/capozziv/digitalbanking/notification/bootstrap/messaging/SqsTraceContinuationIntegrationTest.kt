package io.github.capozziv.digitalbanking.notification.bootstrap.messaging

import io.github.capozziv.digitalbanking.notification.bootstrap.NotificationApplication
import io.github.capozziv.digitalbanking.notification.bootstrap.NotificationIntegrationTest
import io.github.capozziv.digitalbanking.notification.bootstrap.NotificationTestPropertiesSupport
import io.github.capozziv.digitalbanking.testing.localstack.LocalStackTestSupport
import io.github.capozziv.digitalbanking.testing.security.JwtTestSupport
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import io.opentelemetry.sdk.trace.data.SpanData
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.localstack.LocalStackContainer
import software.amazon.awssdk.services.sqs.SqsClient
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue
import software.amazon.awssdk.services.sqs.model.QueueAttributeName
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * The trace of an event goes on in the consumer: a message with the `traceparent` attribute that the outbox relay
 * sends (raw message delivery, as from the SNS subscription) is processed by the notification service in a consumer
 * span of the same trace, child of the producer span. The spans are read from an in-memory exporter, next to the OTLP
 * one, which points where nothing listens.
 */
@SpringBootTest(
    classes = [NotificationApplication::class],
    properties = [
        "management.tracing.sampling.probability=1.0",
        "digitalbanking.observability.otlp-endpoint=http://127.0.0.1:1",
    ],
)
@AutoConfigureTracing
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import(JwtTestSupport.DecoderConfiguration::class, SqsTraceContinuationIntegrationTest.SpanCapture::class)
class SqsTraceContinuationIntegrationTest {
    @Autowired
    private lateinit var spans: InMemorySpanExporter

    private val jdbc: JdbcClient by lazy {
        val postgres = NotificationIntegrationTest.postgres
        JdbcClient.create(DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password))
    }

    @Test
    fun `a message with traceparent is consumed in a span of the same trace`() {
        val customerId = UUID.randomUUID()
        val eventId = UUID.randomUUID()

        send(CUSTOMER_QUEUE, customerId, eventId, customerRegistered(eventId, customerId))

        await().atMost(Duration.ofSeconds(30)).until { processedRows(eventId) == 1 }
        val span = awaitConsumerSpan(eventId)
        assertThat(span.name).isEqualTo("$CUSTOMER_QUEUE process")
        assertThat(span.traceId).isEqualTo(PRODUCER_TRACE_ID)
        assertThat(span.parentSpanId).isEqualTo(PRODUCER_SPAN_ID)
        val attributes = span.attributes.asMap().mapKeys { it.key.key }
        assertThat(attributes).containsEntry("event.type", "CustomerRegistered").containsEntry("correlation.id", CORRELATION_ID)
        assertThat(attributes.keys.filter { it.startsWith("messaging.message.") }).isEmpty()
    }

    private fun awaitConsumerSpan(eventId: UUID): SpanData =
        await().atMost(Duration.ofSeconds(30)).until({
            spans.finishedSpanItems.firstOrNull { span ->
                span.kind == SpanKind.CONSUMER && span.attributes.asMap().any { it.key.key == "event.id" && it.value == eventId.toString() }
            }
        }) { it != null }!!

    private fun processedRows(eventId: UUID): Int =
        jdbc
            .sql("select count(*) from processed_events where event_id = ?")
            .param(eventId)
            .query(Int::class.java)
            .single()

    /** As the outbox relay publishes: the event ID is the deduplication ID, the attributes go with the message. */
    private fun send(
        queue: String,
        group: UUID,
        eventId: UUID,
        body: String,
    ) {
        sqs.sendMessage {
            it
                .queueUrl(sqs.getQueueUrl { request -> request.queueName(queue) }.queueUrl())
                .messageGroupId(group.toString())
                .messageDeduplicationId(eventId.toString())
                .messageBody(body)
                .messageAttributes(
                    mapOf(
                        "eventType" to stringAttribute("CustomerRegistered"),
                        "traceparent" to stringAttribute("00-$PRODUCER_TRACE_ID-$PRODUCER_SPAN_ID-01"),
                        "correlationId" to stringAttribute(CORRELATION_ID),
                    ),
                )
        }
    }

    private fun stringAttribute(value: String) =
        MessageAttributeValue
            .builder()
            .dataType("String")
            .stringValue(value)
            .build()

    private fun customerRegistered(
        eventId: UUID,
        customerId: UUID,
    ) = """{"eventId":"$eventId","eventType":"CustomerRegistered","eventVersion":1,"occurredAt":"${Instant.now()}",""" +
        """"aggregateId":"$customerId","correlationId":null,""" +
        """"payload":{"customerId":"$customerId","name":"Ana Souza","email":"cliente@example.test","phone":"+5511987654321"}}"""

    @TestConfiguration(proxyBeanMethods = false)
    class SpanCapture {
        @Bean
        fun inMemorySpanExporter(): InMemorySpanExporter = InMemorySpanExporter.create()
    }

    companion object {
        private const val ACCOUNTS_QUEUE = "trace-notification-accounts.fifo"
        private const val TRANSFERS_QUEUE = "trace-notification-transfers.fifo"
        private const val CUSTOMER_QUEUE = "trace-notification-customer.fifo"
        private const val CORRELATION_ID = "corr-trace-1"
        private const val PRODUCER_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736"
        private const val PRODUCER_SPAN_ID = "00f067aa0ba902b7"

        private val localStack: LocalStackContainer by lazy {
            LocalStackTestSupport.container(listOf("sqs")).also { it.start() }
        }

        private val sqs: SqsClient by lazy { LocalStackTestSupport.sqsClient(localStack) }

        private fun createQueue(name: String) {
            sqs.createQueue { it.queueName(name).attributes(mapOf(QueueAttributeName.FIFO_QUEUE to "true")) }
        }

        /** Queues exist before the context starts, since the listener containers resolve their URLs on startup. */
        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            listOf(ACCOUNTS_QUEUE, TRANSFERS_QUEUE, CUSTOMER_QUEUE).forEach { createQueue(it) }
            listOf("accounts", "transfers", "customer").forEach { createQueue("trace-notification-$it-dlq.fifo") }
            NotificationIntegrationTest.databaseProperties(registry)
            registry.add("notification.queues.accounts") { ACCOUNTS_QUEUE }
            registry.add("notification.queues.transfers") { TRANSFERS_QUEUE }
            registry.add("notification.queues.customer") { CUSTOMER_QUEUE }
            registry.add("notification.queues.accounts-dlq") { "trace-notification-accounts-dlq.fifo" }
            registry.add("notification.queues.transfers-dlq") { "trace-notification-transfers-dlq.fifo" }
            registry.add("notification.queues.customer-dlq") { "trace-notification-customer-dlq.fifo" }
            NotificationTestPropertiesSupport.localStack(registry, localStack)
            registry.add("notification.dlq-metrics.refresh-interval") { "1h" }
        }
    }
}
