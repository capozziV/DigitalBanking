---
name: micrometer-tracing-pitfalls
description: Micrometer Tracing (OTel bridge 1.7) traps in tests and adapters — extract falls back to the current span, traceparent flags 03, span status OK, SimpleMeterRegistry hides histograms
metadata:
  type: project
---

Found in etapa 10 Task 4 (saga spans, 2026-11-29):

- `OtelPropagator.extract` extracts into `Context.current()`: a null/malformed `traceparent` silently makes the span a child of whatever is current (e.g. the scheduler tick). Wrap the extraction in `tracer.withSpan(null).use { ... }`, and use `tracer.spanBuilder().setNoParent()` for "new trace". A mutant without the cleared scope turned the malformed-traceparent test red.
- The bridge injects `traceparent` with flags `03` (sampled + W3C level-2 random trace ID), not `01`: match `0[13]` in assertions.
- A step span ended without error has status `OK`, not `UNSET`: assert `isNotEqualTo(ERROR)`.
- Micrometer `Span` has no `setStatus`; `span.error(Throwable)` sets ERROR with the message as description (and records an exception event). A stackless private exception carries a business reason.
- `SimpleMeterRegistry` never exposes percentile-histogram buckets (no aggregable percentiles); check `publishPercentileHistogram` with a `MeterFilter.configure` that reads `isPercentileHistogram`.
- The OTel bridge is runtime-only via `spring-boot-starter-opentelemetry`; a unit test building `OtelTracer`/`OtelPropagator` needs `testImplementation("io.micrometer:micrometer-tracing-bridge-otel")` plus `opentelemetry-sdk-testing`. In a SpringBootTest, an `InMemorySpanExporter` `@Bean` is picked up by the batch processor even with OTLP export off.

**Why:** each of these cost a red run; the extract fallback would have silently merged unrelated sagas into the scheduler trace.
**How to apply:** any adapter that resumes a stored trace context (saga, outbox relay, SQS consumer) and its tests.
