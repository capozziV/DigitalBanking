package io.github.capozziv.digitalbanking.observability

import io.awspring.cloud.sqs.listener.SqsHeaders
import io.awspring.cloud.sqs.support.observation.SqsListenerObservation
import io.micrometer.observation.ObservationRegistry
import io.micrometer.tracing.Tracer
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import io.opentelemetry.sdk.trace.data.SpanData
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Bean
import org.springframework.messaging.Message
import org.springframework.messaging.support.MessageBuilder
import java.time.Duration

/**
 * The consumer span of an SQS message, as the listener container of Spring Cloud AWS starts it: the observation of the
 * container (which reads `traceparent` from the message headers through Spring Boot's propagator) with the convention
 * this library registers. The container starts it exactly like [process] does.
 */
@SpringBootTest(
    classes = [SqsProcessObservationConventionTest.ProbeApplication::class],
    properties = [
        "management.tracing.sampling.probability=1.0",
        // Only the observation is under test: no SQS client nor listener container.
        "spring.cloud.aws.sqs.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
    ],
)
@AutoConfigureTracing
class SqsProcessObservationConventionTest {
    @Autowired
    lateinit var spans: InMemorySpanExporter

    @Autowired
    lateinit var observationRegistry: ObservationRegistry

    @Autowired
    lateinit var convention: SqsListenerObservation.Convention

    @Autowired
    lateinit var tracer: Tracer

    @BeforeEach
    fun clear() {
        spans.reset()
    }

    @Test
    fun `consumer span continues the trace of the traceparent attribute`() {
        val currentTraceId = process(message(traceParent = "00-$PRODUCER_TRACE_ID-$PRODUCER_SPAN_ID-01"))

        val span = awaitConsumerSpan()
        assertThat(span.name).isEqualTo("$QUEUE process")
        assertThat(span.kind).isEqualTo(SpanKind.CONSUMER)
        assertThat(span.traceId).isEqualTo(PRODUCER_TRACE_ID)
        assertThat(span.parentSpanId).isEqualTo(PRODUCER_SPAN_ID)
        assertThat(currentTraceId).`as`("the listener runs inside the consumer span").isEqualTo(PRODUCER_TRACE_ID)
        val attributes = span.attributes.asMap().mapKeys { it.key.key }
        assertThat(attributes).containsEntry("event.id", EVENT_ID).containsEntry("event.type", "TransferCompleted")
    }

    @Test
    fun `missing attribute starts a new trace`() {
        process(message(traceParent = null))

        val span = awaitConsumerSpan()
        assertThat(span.parentSpanContext.isValid).isFalse()
        assertThat(span.spanContext.isValid).isTrue()
        assertThat(span.traceId).isNotEqualTo(PRODUCER_TRACE_ID)
    }

    @Test
    fun `malformed attribute starts a new trace without exception`() {
        process(message(traceParent = "00-not-a-trace-$PRODUCER_SPAN_ID"))

        val span = awaitConsumerSpan()
        assertThat(span.parentSpanContext.isValid).isFalse()
        assertThat(span.spanContext.isValid).isTrue()
        assertThat(span.attributes.asMap().mapKeys { it.key.key }).containsEntry("event.type", "TransferCompleted")
    }

    @Test
    fun `a message without event headers still gets its consumer span`() {
        val bare = MessageBuilder.withPayload("{}").setHeader(SqsHeaders.SQS_QUEUE_NAME_HEADER, QUEUE).build()

        process(bare)

        val attributes = awaitConsumerSpan().attributes.asMap().mapKeys { it.key.key }
        assertThat(attributes).doesNotContainKeys("event.id", "event.type")
    }

    /** Starts, scopes and stops the observation as the container's pipeline does; answers the trace ID seen inside. */
    private fun process(message: Message<*>): String? {
        val specifics = SqsListenerObservation.SqsSpecifics()
        val observation =
            specifics.documentation.start(
                convention,
                specifics.defaultConvention,
                { specifics.createContext(message) },
                observationRegistry,
            )
        try {
            return observation.openScope().use { tracer.currentSpan()?.context()?.traceId() }
        } finally {
            observation.stop()
        }
    }

    private fun message(traceParent: String?): Message<String> {
        val builder =
            MessageBuilder
                .withPayload("{}")
                .setHeader(SqsHeaders.SQS_QUEUE_NAME_HEADER, QUEUE)
                .setHeader(SqsHeaders.MessageSystemAttributes.SQS_MESSAGE_DEDUPLICATION_ID_HEADER, EVENT_ID)
                .setHeader(SqsHeaders.MessageSystemAttributes.SQS_MESSAGE_GROUP_ID_HEADER, "transfer-1")
                .setHeader(SqsProcessObservationConvention.EVENT_TYPE_HEADER, "TransferCompleted")
        traceParent?.let { builder.setHeader(SqsProcessObservationConvention.TRACE_PARENT_HEADER, it) }
        return builder.build()
    }

    private fun awaitConsumerSpan(): SpanData =
        await().atMost(Duration.ofSeconds(10)).until({ spans.finishedSpanItems.firstOrNull { it.kind == SpanKind.CONSUMER } }) {
            it != null
        }!!

    @SpringBootConfiguration
    @EnableAutoConfiguration
    class ProbeApplication {
        @Bean
        fun inMemorySpanExporter(): InMemorySpanExporter = InMemorySpanExporter.create()
    }

    private companion object {
        const val QUEUE = "notification-transfers.fifo"
        const val EVENT_ID = "0193a5f2-7c1e-7b3a-9d42-5e8f6a1b2c3d"
        const val PRODUCER_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736"
        const val PRODUCER_SPAN_ID = "00f067aa0ba902b7"
    }
}
