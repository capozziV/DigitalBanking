---
name: sqs-observation-tracing
description: Spring Cloud AWS 4.2.1 SQS listener spans need spring.cloud.aws.sqs.observation-enabled=true; the observation already reads traceparent from message headers
metadata:
  type: project
---

Spring Cloud AWS 4.2.1 creates a consumer observation per SQS message (`SqsListenerObservation`, a `ReceiverContext`
whose carrier is the message headers, so Boot's W3C propagator continues `traceparent` from the message attribute), but
`SqsAutoConfiguration` passes the `ObservationRegistry` to the default container factory only with
`spring.cloud.aws.sqs.observation-enabled: true` (default false). Without it there is no SQS span and no traceId in the
listener's log lines, while `@Scheduled` tasks are still traced (misleading).

A `SqsListenerObservation.Convention` bean is picked up by the factory (custom convention replaces the default, so
extend `SqsListenerObservation.DefaultConvention`). Default span name is `<queue> receive`. FIFO messages carry the
deduplication id as header `Sqs_Msa_MessageDeduplicationId` (the relay sets it to the event id).

**Why:** found in etapa 10 Task 3 (2026-11-29); the notification IT saw the event processed but no consumer span.

**How to apply:** a new SQS consumer service needs the property in its `application.yml`; to unit-test the span, start
the observation as the pipeline does: `SqsSpecifics().documentation.start(convention, specifics.defaultConvention, { specifics.createContext(msg) }, registry)`.
See [[sqs-listener-tests]].
