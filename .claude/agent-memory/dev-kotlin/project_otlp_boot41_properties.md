---
name: otlp-boot41-properties
description: Spring Boot 4.1 OTLP property names are split across three namespaces; tests have export off via build-logic system properties
metadata:
  type: project
---

Spring Boot 4.1.1 (checked in the jars' spring-configuration-metadata.json, etapa 10 Task 2):
- traces: `management.opentelemetry.tracing.export.otlp.endpoint`, switch `management.tracing.export.otlp.enabled` (spring-boot-micrometer-tracing-opentelemetry);
- logs: `management.opentelemetry.logging.export.otlp.endpoint`, switch `management.logging.export.otlp.enabled` (spring-boot-opentelemetry); Boot brings no Logback appender, the project adds `opentelemetry-logback-appender-1.0` (alpha, not Boot-managed);
- metrics: `management.otlp.metrics.export.url` / `step` / `enabled` (spring-boot-micrometer-metrics). The old `management.otlp.tracing.*` / `management.otlp.logging.*` still exist as deprecated aliases.
Starter: `spring-boot-starter-opentelemetry`; test: `spring-boot-starter-opentelemetry-test` + `opentelemetry-sdk-testing` (InMemorySpanExporter bean is picked up).

**Why:** names guessed from Boot 3 docs are wrong in 4.1; metrics flavor/temporality/base-time-unit must stay unset in YAML so the AWS helm env vars (MANAGEMENT_OTLP_METRICS_EXPORT_*) win.
**How to apply:** build-logic `kotlin-library` sets the three `enabled=false` system properties on every Test task; a test that checks export must set them back to true in its own properties. e2e processes (`java -jar`) do NOT get those system properties.
