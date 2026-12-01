package io.github.capozziv.digitalbanking.observability

import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Bean
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/** A `@Scheduled` task is not a trace of its own (the relay alone runs twice a second), but spans opened inside it are. */
@SpringBootTest(
    classes = [ScheduledTaskTracingTest.ProbeApplication::class],
    properties = [
        "management.tracing.sampling.probability=1.0",
        "spring.cloud.aws.sqs.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
    ],
)
@AutoConfigureTracing
class ScheduledTaskTracingTest {
    @Autowired
    lateinit var spans: InMemorySpanExporter

    @Autowired
    lateinit var task: ProbeTask

    @Test
    fun `a scheduled task gets no span, and a span opened inside it is still exported as a root`() {
        await().atMost(Duration.ofSeconds(10)).until { task.runs.get() >= 3 }
        // Exported in batches: wait for the spans of the runs before judging what else was exported with them.
        await().atMost(Duration.ofSeconds(10)).until { spans.finishedSpanItems.size >= 3 }

        val exported = spans.finishedSpanItems
        assertThat(exported.map { it.name }).containsOnly(INNER_SPAN)
        assertThat(exported).allSatisfy { assertThat(it.parentSpanContext.isValid).isFalse() }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableScheduling
    class ProbeApplication {
        @Bean
        fun inMemorySpanExporter(): InMemorySpanExporter = InMemorySpanExporter.create()

        @Bean
        fun probeTask(openTelemetry: OpenTelemetry) = ProbeTask(openTelemetry)
    }

    class ProbeTask(
        private val openTelemetry: OpenTelemetry,
    ) {
        val runs = AtomicInteger()

        @Scheduled(fixedDelay = 50)
        fun run() {
            openTelemetry
                .getTracer("probe")
                .spanBuilder(INNER_SPAN)
                .startSpan()
                .end()
            runs.incrementAndGet()
        }
    }

    private companion object {
        const val INNER_SPAN = "inner span"
    }
}
