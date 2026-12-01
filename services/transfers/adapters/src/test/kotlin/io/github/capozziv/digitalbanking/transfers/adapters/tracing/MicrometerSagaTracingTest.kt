package io.github.capozziv.digitalbanking.transfers.adapters.tracing

import io.github.capozziv.digitalbanking.observability.CorrelationId
import io.github.capozziv.digitalbanking.transfers.application.port.StepSpanOutcome
import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import io.github.capozziv.digitalbanking.transfers.domain.TransferStep
import io.micrometer.tracing.otel.bridge.OtelCurrentTraceContext
import io.micrometer.tracing.otel.bridge.OtelPropagator
import io.micrometer.tracing.otel.bridge.OtelTracer
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.SpanId
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator
import io.opentelemetry.context.propagation.ContextPropagators
import io.opentelemetry.sdk.OpenTelemetrySdk
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.data.SpanData
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.slf4j.MDC
import java.util.UUID

class MicrometerSagaTracingTest {
    private val transferId = UUID.fromString("00000000-0000-7000-8000-000000000001")
    private val accountId = UUID.fromString("00000000-0000-7000-8000-0000000000a1")
    private val exporter = InMemorySpanExporter.create()
    private val openTelemetry =
        OpenTelemetrySdk
            .builder()
            .setTracerProvider(SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(exporter)).build())
            .setPropagators(ContextPropagators.create(W3CTraceContextPropagator.getInstance()))
            .build()
    private val otelTracer = openTelemetry.getTracer("test")
    private val tracer = OtelTracer(otelTracer, OtelCurrentTraceContext()) {}
    private val tracing = MicrometerSagaTracing(tracer, OtelPropagator(openTelemetry.propagators, otelTracer))

    @AfterEach
    fun clearMdc() = MDC.clear()

    private fun spans(): List<SpanData> = exporter.finishedSpanItems

    private fun span(name: String): SpanData = spans().single { it.name == name }

    /** Runs [block] under a span of its own, like the request or the scheduler tick that calls the saga. */
    private fun <T> underSpan(
        name: String,
        block: () -> T,
    ): T {
        val span = tracer.nextSpan().name(name).start()
        try {
            return tracer.withSpan(span).use { block() }
        } finally {
            span.end()
        }
    }

    @Test
    fun `current trace parent is the traceparent of the current span`() {
        val traceParent = underSpan("POST /transfers") { tracing.currentTraceParent() }

        val request = span("POST /transfers")
        // Version 00, then trace and parent IDs; the flags say sampled (and, with W3C level 2, a random trace ID).
        assertThat(traceParent).matches("00-${request.traceId}-${request.spanId}-0[13]")
    }

    @Test
    fun `without a current span there is no trace parent`() {
        assertThat(tracing.currentTraceParent()).isNull()
    }

    @Test
    fun `resume continues the stored trace under a span of its own`() {
        val traceParent = underSpan("POST /transfers") { tracing.currentTraceParent() }

        underSpan("scheduler tick") { tracing.resume(traceParent, transferId) { "done" } }

        val request = span("POST /transfers")
        val saga = span(MicrometerSagaTracing.SAGA_SPAN)
        assertThat(saga.traceId).isEqualTo(request.traceId)
        assertThat(saga.parentSpanId).isEqualTo(request.spanId)
        assertThat(saga.attributes.get(AttributeKey.stringKey("transfer.id"))).isEqualTo(transferId.toString())
    }

    @Test
    fun `resume without a trace parent starts a new trace, not the one of the caller`() {
        underSpan("scheduler tick") { tracing.resume(null, transferId) { "done" } }

        assertNewTrace(span(MicrometerSagaTracing.SAGA_SPAN), span("scheduler tick"))
    }

    @Test
    fun `resume with a malformed trace parent starts a new trace, without exception`() {
        val result = underSpan("scheduler tick") { tracing.resume("not-a-traceparent", transferId) { "done" } }

        assertThat(result).isEqualTo("done")
        assertNewTrace(span(MicrometerSagaTracing.SAGA_SPAN), span("scheduler tick"))
    }

    private fun assertNewTrace(
        saga: SpanData,
        caller: SpanData,
    ) {
        assertThat(saga.traceId).isNotEqualTo(caller.traceId)
        assertThat(saga.parentSpanId).isEqualTo(SpanId.getInvalid())
    }

    @Test
    fun `steps run under the resume span, named after the step, with the step and the transfer`() {
        MDC.put(CorrelationId.MDC_KEY, "corr-1")

        tracing.resume(null, transferId) {
            tracing.step(TransferStep.Debit, transferId, accountId, { "debited" }) { StepSpanOutcome.Ok(TransferStatus.PENDING) }
        }

        val saga = span(MicrometerSagaTracing.SAGA_SPAN)
        val debit = span("Debit")
        assertThat(debit.parentSpanId).isEqualTo(saga.spanId)
        assertThat(debit.status.statusCode).isNotEqualTo(StatusCode.ERROR)
        assertThat(debit.attributes.get(AttributeKey.stringKey("transfer.step"))).isEqualTo("DEBIT")
        assertThat(debit.attributes.get(AttributeKey.stringKey("transfer.id"))).isEqualTo(transferId.toString())
        assertThat(debit.attributes.get(AttributeKey.stringKey("correlation.id"))).isEqualTo("corr-1")
        assertThat(saga.attributes.get(AttributeKey.stringKey("correlation.id"))).isEqualTo("corr-1")
        assertThat(debit.attributes.get(AttributeKey.stringKey("account.id"))).isEqualTo(accountId.toString())
        assertThat(debit.attributes.get(AttributeKey.stringKey("transfer.status"))).isEqualTo("PENDING")
    }

    @Test
    fun `the step span carries the status the transfer has after the step`() {
        tracing.step(TransferStep.Credit, transferId, accountId, { "credited" }) {
            StepSpanOutcome.Ok(TransferStatus.COMPLETED)
        }

        assertThat(span("Credit").attributes.get(AttributeKey.stringKey("transfer.status"))).isEqualTo("COMPLETED")
    }

    @Test
    fun `a step that did not finish has no transfer status`() {
        tracing.step(TransferStep.Credit, transferId, accountId, { "stopped" }) { StepSpanOutcome.Error("lease-too-short") }

        assertThat(span("Credit").attributes.get(AttributeKey.stringKey("transfer.status"))).isNull()
    }

    @Test
    fun `the saga span carries the status the run ends with`() {
        tracing.resume(null, transferId, { it }) { TransferStatus.COMPENSATED }

        assertThat(span(MicrometerSagaTracing.SAGA_SPAN).attributes.get(AttributeKey.stringKey("transfer.status")))
            .isEqualTo("COMPENSATED")
    }

    @Test
    fun `an error outcome records no exception event on the span`() {
        tracing.step(TransferStep.Debit, transferId, accountId, { "refused" }) {
            StepSpanOutcome.Error("insufficient-available-balance", TransferStatus.FAILED)
        }

        val debit = span("Debit")
        assertThat(debit.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(debit.events).isEmpty()
        assertThat(debit.attributes.get(AttributeKey.stringKey("transfer.status"))).isEqualTo("FAILED")
    }

    @Test
    fun `the id of the transfer goes on the current span`() {
        underSpan("POST /transfers") { tracing.tagCurrentSpan(transferId) }

        assertThat(span("POST /transfers").attributes.get(AttributeKey.stringKey("transfer.id"))).isEqualTo(transferId.toString())
    }

    @Test
    fun `tagging with no current span does nothing`() {
        tracing.tagCurrentSpan(transferId)

        assertThat(exporter.finishedSpanItems).isEmpty()
    }

    @Test
    fun `a step in the request is a child of the request span`() {
        underSpan("POST /transfers") {
            tracing.step(TransferStep.ReserveLimit, transferId, accountId, { Unit }) { StepSpanOutcome.Ok(TransferStatus.PENDING) }
        }

        assertThat(span("ReserveLimit").parentSpanId).isEqualTo(span("POST /transfers").spanId)
    }

    @Test
    fun `an error outcome marks the step span as error with the reason`() {
        val result =
            tracing.step(TransferStep.Debit, transferId, accountId, { "refused" }) {
                StepSpanOutcome.Error("insufficient-available-balance")
            }

        assertThat(result).isEqualTo("refused")
        val debit = span("Debit")
        assertThat(debit.status.statusCode).isEqualTo(StatusCode.ERROR)
        assertThat(debit.status.description).isEqualTo("insufficient-available-balance")
    }

    @Test
    fun `an exception in the step ends its span as error and goes on`() {
        assertThatThrownBy {
            tracing.step(TransferStep.Credit, transferId, accountId, { error("boom") }) { StepSpanOutcome.Ok(TransferStatus.PENDING) }
        }.hasMessage("boom")

        assertThat(span("Credit").status.statusCode).isEqualTo(StatusCode.ERROR)
    }
}
