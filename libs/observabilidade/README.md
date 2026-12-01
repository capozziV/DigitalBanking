# libs/observabilidade

Correlation ID e a configuração comum do tracing dos serviços ([ADR 0028](../../docs/adr/0028-tracing-distribuido-com-opentelemetry.md)). O `traceparent` no outbox e no relay fica em `libs/outbox` e `libs/outbox-relay`.

## Correlation ID
- `CorrelationIdFilter`, registrado por autoconfiguração antes de todos os filtros (inclusive o do Spring Security):
  - reaproveita o `X-Correlation-Id` recebido quando é um token seguro: letras, dígitos e `. _ - = + /`, até 128 caracteres;
  - fora disso, gera um UUID e registra a troca em DEBUG, sem o valor descartado;
  - põe o id no MDC (chave `correlationId`, a mesma de `OutboxEventEnvelope.CORRELATION_ID_MDC_KEY`) e o devolve no cabeçalho da resposta.
- `CorrelationIdRestClientInterceptor`: copia o id do MDC para o `X-Correlation-Id` da chamada de saída.
- `CorrelationIdSqsMessageInterceptor`: põe no MDC o `correlationId` do atributo da mensagem SQS até o fim do processamento.

## Tracing
O SDK OpenTelemetry, a propagação W3C, os exportadores OTLP (em lote, com fila limitada) e os spans de servidor HTTP vêm do Spring Boot (`spring-boot-starter-opentelemetry`, configurado no `application.yml` de cada serviço, com o endpoint em `OTEL_EXPORTER_OTLP_ENDPOINT`). A biblioteca acrescenta, por autoconfiguração:
- `CorrelationIdSpanAttribute`: o correlation ID do MDC como atributo de span `correlation.id` (nunca como rótulo de métrica).
- `ScheduledTaskObservationPredicate`: descarta a observação `tasks.scheduled.execution`. Cada execução de `@Scheduled` seria um trace próprio, e só o relay roda duas vezes por segundo. A métrica de mesmo nome some junto. Spans abertos dentro da tarefa (publicação do outbox, saga retomada) continuam.
- `OtlpLogAppender`: manda também por OTLP cada linha de log, com o contexto do trace e o `correlationId`; o JSON no stdout não muda.
- `SqsProcessObservationConvention`, nos serviços que consomem SQS: nome `<queue> process` e atributos `event.id`, `event.type` e `correlation.id` no span de consumo, sem os `messaging.message.*`. O span e a continuação do trace vêm da observação do Spring Cloud AWS, ligada com `spring.cloud.aws.sqs.observation-enabled: true` no `application.yml` do consumidor, que já lê o `traceparent` dos headers. Por isso não há interceptor de tracing: ele criaria um segundo span. Sem `traceparent`, ou com valor malformado, começa um trace novo e a mensagem é processada.

## Para usar
O serviço depende de `:libs:observabilidade` no `adapters` e apaga o próprio `CorrelationIdFilter`. Cada `RestClient` que chama outro serviço é montado assim:

```kotlin
RestClient.builder().traced(observationRegistry).requestInterceptor(CorrelationIdRestClientInterceptor())
```

O `traced` (em `TracedRestClient.kt`) faz um span de cliente por chamada, põe o `traceparent` no pedido e grava a URL sem a query string. É necessário porque o `RestClient.builder()` estático não é instrumentado pelo Spring Boot.
