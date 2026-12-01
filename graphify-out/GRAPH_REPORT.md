# Graph Report - DigitalBanking  (2026-11-30)

## Corpus Check
- 1101 files · ~612,754 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 98 file(s) not represented in the graph (top: .bru 59, (none) 20, .tpl 3)

## Summary
- 9551 nodes · 23617 edges · 525 communities (239 shown, 286 thin omitted)
- Extraction: 93% EXTRACTED · 7% INFERRED · 0% AMBIGUOUS · INFERRED: 1576 edges (avg confidence: 0.89)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `1941c3af`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- StatementApiIntegrationTest
- SqsListenerFifoIntegrationTest.kt
- AccountApiIntegrationTest
- SpringTransactionRunner
- TransferApiIntegrationTest
- RedisDailyLimitGateway
- ServiceArchitectureRulesTest
- .transfer
- Account
- check-messaging.py
- CompensateTransferManuallyUseCase
- CloseAccountUseCaseTest
- OutboxRelayIntegrationTest.kt
- Caller
- transfers/adapters/web/ProblemDetailsExceptionHandler.kt
- HttpAccountsGatewayContractIntegrationTest.kt
- OutboxRelayTest
- OverdraftLimit
- Decisões tomadas
- SecurityAutoConfigurationIntegrationTest
- TransferAuthorizationIntegrationTest
- transfers.controller.ts
- TracingAutoConfigurationTest.kt
- coordenador.md
- Terraform
- 0005 — Frontend Angular e BFF em NestJS
- 0006 — Observabilidade só com correlation ID
- TransferSagaEndToEndIntegrationTest
- test-app.ts
- Rodando o projeto localmente (macOS)
- AccountController.kt
- 0008 — Extrato (`statement`) com CQRS no DynamoDB
- TransferAdminApiIntegrationTest
- HttpAccountsGatewayIntegrationTest.kt
- 0013 — Persistência com Spring JDBC (`JdbcClient`)
- 0012 — Saldo no lançamento e trava pessimista por conta
- StatementPage
- SqsProcessObservationConventionTest.kt
- dev-frontend.md
- dev-kotlin.md
- infra.md
- 0003 — Transactional Outbox e mensageria SNS/SQS
- SqsTraceContinuationIntegrationTest.kt
- 0011 — Contratos de API
- Versões novas da etapa 1
- ServiceTokenClient
- documentador.md
- revisor.md
- 01-create-service-databases.sh
- LocalStackInitScripts
- outbox_stuck_idx
- StuckTransferAdminUseCasesTest
- statement/adapters/web/ProblemDetailsExceptionHandler.kt
- account
- .adminToken
- outbox-table.sql
- V4__outbox.sql
- DynamoDbStatementRepository
- AccountClosingConcurrencyIntegrationTest
- aTransfer
- SagaPropertiesTest.kt
- Notification
- Caller
- smoke.sh
- CustomerNameRepository
- statement/bootstrap/AwsCredentialsConfiguration.kt
- JdbcRepositoriesIntegrationTest
- OtlpExportUnavailableIntegrationTest.kt
- 01-accounts-topic.sh
- StatementEntry
- OutboxRelay
- InMemoryTransferRepository
- HttpAccountsGatewayIntegrationTest
- Foco de revisão
- .repeat
- RunTransferSagaUseCase
- OrderResource
- RunTransferSagaUseCaseTest
- LocalStackFifoIntegrationTest.kt
- InMemoryStatementRepository
- AwsClientConfigurationTest.kt
- LedgerEntry
- SpringTransactionRunnerIntegrationTest.kt
- migrate
- AccountAuthorizationIntegrationTest
- TransferEventsIntegrationTest.kt
- Etapa 3 — Mensageria e `notification`: design
- SnsEventPublisher
- EventEnvelopeReaderTest
- AwsProfileConfigAssertions
- OutboxRelayConfigurationSupport.kt
- @angular/core
- customer/bootstrap/contract/MessagingContractBase.kt
- LegacyResource.kt
- PlaceOrderHandler
- LegacyController.kt
- EntryLookupApiIntegrationTest
- JdbcTransferRepository
- ApplicationWithAws.kt
- CallerResolver
- ApplicationWithSql.kt
- OrderRunner
- PlaceOrderHandlerResult
- DomainWithAws.kt
- DomainWithSpring.kt
- DomainWithSql.kt
- JdbcOrderRepository.kt
- OrderLookup
- OrderBody.kt
- OrderDTO.kt
- StuckTransferAdminUseCases.kt
- RequestTransferUseCaseTest
- AccountsProxy.kt
- StringRedisTemplate
- Ligações entre as partes
- DynamoDbStatementRepositoryIntegrationTest
- StatementConsumptionIntegrationTest
- Balance
- aNotification
- TracingAutoConfiguration.kt
- web
- CustomerAdminController.kt
- OpenAccountUseCaseTest.kt
- Order
- web/package.json
- RedisDailyLimitGatewayIntegrationTest
- OutboxAdminControllerIntegrationTest.kt
- bff/package.json
- EndToEndEnvironment
- core/session.service.ts
- NotificationConsumptionIntegrationTest
- .resumeDueOver
- jsonmapper
- LedgerEntryRecorded
- StatementIntegrationTest
- SagaTraceIntegrationTest.kt
- UseCaseConfiguration
- CustomerLookup
- TransferMetricsConfiguration.kt
- .container
- InfrastructureConfiguration
- customer/bootstrap/OutboxRelayIntegrationTest.kt
- ServiceProcess
- .resumeDueOver
- StatementCacheIntegrationTest.kt
- app.routes.spec.ts
- uuid
- EndToEndInputs
- assertOutboxSchemaMatchesModel
- Etapa 10 — observabilidade: design
- OutboxMessageVerifier
- ConsumeEventUseCaseTest
- Transfer
- SagaTimeoutsValidatorTest.kt
- OutboxMessage
- .properties
- MdcCorrelationContextTest.kt
- RouteRulesIntegrationTest.kt
- OutboxStore
- LocalStackInitScripts
- TransferAdminController.kt
- customer/bootstrap/contract/HttpContractBase.kt
- ListNotificationsUseCaseTest
- 02-transfers-topic.sh
- OpenApiIntegrationTest
- accounts/adapters/web/OpenApiConfiguration.kt
- transfer
- Ordem e paralelismo
- GetStatementUseCaseTest
- Etapa 7 — borda e identidade: design
- 03-notification-queues.sh
- V3__outbox.sql
- RedisTestSupportIntegrationTest
- statement/bootstrap/DlqMetricsConfiguration.kt
- retryWhileAccountBusy
- NotificationController.kt
- MarkNotificationsReadUseCaseTest
- 0014 — Tipo de conta e cheque especial
- NotificationText
- TransferController.kt
- 0007 — Conta e ledger no mesmo serviço (`accounts`)
- customer/adapters/web/ProblemDetailsExceptionHandler.kt
- ProblemResponsesOpenApiCustomizerTest.kt
- OpenApiIntegrationTest
- status.md
- CacheConfigurationTest.kt
- NotificationEventListenerTest
- Etapa 0 — Fundação: design
- .decode
- OutboxAdminController.kt
- OutboxRelay
- .render
- project_gate_revisao_task.md
- AccountOpeningCustomerDownIntegrationTest.kt
- NotificationEventListener
- TransferAdminApiIntegrationTest.kt
- ApiClient
- accounts/adapters/persistence/UuidV7IdGenerator.kt
- .brl
- 04-statement.sh
- auth.controller.ts
- app.module.ts
- AccountTypeAdminController.kt
- Etapa 6 — limite diário: design
- CustomerRepository
- SecurityProblems.kt
- EventContractsTest.kt
- EventEnvelopeReader
- notification/bootstrap/DlqMetricsConfiguration.kt
- AccountsApplicationIntegrationTest.kt
- tick
- runapplication
- KeyValueStore
- DailyLimitProperties
- BlockedOrClosedAccountSagaIntegrationTest.kt
- OutboxEventAppenderIntegrationTest.kt
- header
- HttpTransfersGatewayTest
- ReserveLimitStepTest
- TransferSchemaIntegrationTest
- Handler
- MicrometerSagaTracingTest
- TransferMetricsIntegrationTest
- .dailyLimitGateway
- RedisDailyLimitGatewayResilienceIntegrationTest.kt
- backend-client.ts
- V1__notification_schema.sql
- StatementEndToEndIntegrationTest
- send
- migrate_from_localstack.py
- assertProblem
- AccountStatusRulesTest
- 0018 — Extrato ordenado pela sequência do ledger
- ConcurrencyIntegrationTest
- AccountTypeTest.kt
- SchedulingConfiguration.kt
- EntryKindTest.kt
- notification/bootstrap/SchedulingConfiguration.kt
- MicrometerSagaTracing
- CorrelationIdRestClientInterceptorTest.kt
- DailyLimitController.kt
- statement/bootstrap/web/UnexpectedErrorApiIntegrationTest.kt
- DailyLimitEndToEndIntegrationTest.kt
- SecurityTestApplication.kt
- NotificationAccessIntegrationTest
- OutboxMetrics
- ResumeDueTransfersUseCaseTest
- customer/bootstrap/contract/MessagingContractBase.kt
- .transferFailed
- 0002 — Clean Architecture por serviço
- OpenApiIntegrationTest
- StatementCacheProperties
- account.component.ts
- AccountOpeningCustomerIntegrationTest
- SecurityRules
- ProcessLogsOnFailureExtension
- ReceivedEvent
- StepRecord
- JwtTestSupport.kt
- V6BackfillIntegrationTest.kt
- AccountStatusApiIntegrationTest
- .append
- Etapa 8 — acabamento: design
- MockitoAgentArgumentProvider
- LocalStackTestSupport
- ApiDocsAssertions
- notification/bootstrap/web/ApiClient.kt
- support.ts
- ServiceTokenClientIntegrationTest
- AccountsIntegrationTest
- JdbcTransferStepLogIntegrationTest.kt
- frontend/package.json
- app.routes.ts
- CallerResolverTest
- DigitalBankingSecurityAutoConfiguration.kt
- transfers/bootstrap/contract/MessagingContractBase.kt
- ObservabilityAutoConfiguration
- Ordem e paralelismo
- AccountsClientConfiguration.kt
- WebExceptionHandling.kt
- RedisCircuitBreaker
- IdentityEndToEndIntegrationTest.kt
- CallerAuthentication.kt
- OtlpLogAppender
- OutboxMessagingContractConfiguration
- CorrelationIdFilterTest
- TransactionRunner
- CustomerRegisteredBackfillIntegrationTest.kt
- TransfersDatabase
- HttpCustomerGatewayTest.kt
- Pesquisa: observabilidade na AWS (X-Ray, CloudWatch e coletor ADOT)
- accounts/adapters/customer/CustomerClientConfiguration.kt
- OpenApiIntegrationTest
- Ondas de execução (paralelismo)
- TransfersClientConfiguration.kt
- test-app.ts
- NotificationApiIntegrationTest
- AccountsResponseClassifierTest
- Etapa 5 — cache do extrato: design
- OrderController.kt
- UpdateGrantsIntegrationTest.kt
- LocalStackInitScripts
- JdbcKnownAccountRepositoryIntegrationTest.kt
- 05-customer-topic.sh
- CallerTest.kt
- CustomerIntegrationTest
- transfers/bootstrap/contract/HttpContractBase.kt
- 0010 — Limite diário com Redis + Lua
- 0020 — Identidade e autorização
- apiresponse
- SpringSecurityObservationPredicate
- token.sh
- V2__outbox.sql
- seed.sh
- seed-check.sh
- accounts/bootstrap/AwsProfileIntegrationTest.kt
- ApiDocs.kt
- customer
- NotificationIntegrationTest
- customer/bootstrap/AwsProfileIntegrationTest.kt
- notification/bootstrap/web/AwsProfileIntegrationTest.kt
- statement/bootstrap/web/AwsProfileIntegrationTest.kt
- RunTransferSagaUseCase
- transfers/bootstrap/web/AwsProfileIntegrationTest.kt
- JdbcCustomerRepository
- compilerOptions
- EventEnvelopeReaderTest
- Banco digital em microsserviços
- AccountTypeAdminApiIntegrationTest
- 0019 — Runtime na AWS com EKS
- TransferStatus
- transfers/bootstrap/web/UnexpectedErrorApiIntegrationTest.kt
- LedgerEntryRepository
- SessionService
- notification-bell.component.spec.ts
- dependencies
- AccountEventsContractTest.kt
- CreditStepTest
- ResolveCreditStepTest
- SnsEventPublisherIntegrationTest.kt
- ResolveDebitStepTest
- 0001 — Stack: Kotlin + Spring Boot 4 na AWS
- DynamoDbLocalTestSupport.kt
- Frente A — `notification`
- Etapa 9: frontend do cliente (design)
- GetCustomerUseCaseTest
- .entryCreated
- ProblemResponsesOpenApiCustomizer.kt
- AccountOwnLookupApiIntegrationTest
- re
- ConsumeEventUseCase
- .run
- properties
- TransferComponent
- .record
- serviceRef
- WelcomeBonusIntegrationTest
- properties
- AppShellComponent
- TransactionRunner
- check_stack
- accounts/bootstrap/web/UnexpectedErrorApiIntegrationTest.kt
- deploy-services.sh
- Bloqueio e encerramento de conta: design
- CustomerEventsIntegrationTest
- InMemoryKeyValueStore
- Status do projeto
- ManualCompensationTest
- ListenerSender
- matchExpressions
- CompensateStepTest
- ServiceTokenAutoConfiguration.kt
- OutboxEventAppender
- 0004 — API Gateway HTTP API na borda
- networking
- status
- Banco digital em microsserviços
- 0021 — Deploy e ambiente efêmero na AWS
- DlqDepthMonitorTest
- Chart Helm dos serviços
- CorrelationIdFilter
- SchedulerLeaseOwners
- statement.component.spec.ts
- HomeComponent
- TransactionRunner
- Service
- StatementApplication.kt
- DataCentsMigrationIntegrationTest
- GetStatementUseCase
- check-config.sh
- test-local.sh
- DynamoDbStatementRepositoryTest.kt
- Sininho de notificações (design curto)
- scripts
- create-service-databases.sh
- nodeSelector
- spec
- OutboxContractDatabase.kt
- DebitStepTest
- cognito-user.sh
- helm-teardown.test.sh
- reaper-decision.sh
- tsconfig.build.json
- check-alb-routes.py
- Frontend
- AccountsResponseClassifier
- targetGroupARN
- leftovers.sh
- reaper-check.test.sh
- reaper-decision.test.sh
- seed-notifications-test.sh
- JdbcPendingTransferStats.kt
- fetch-secrets.sh
- leftovers.test.sh
- OpenApiIntegrationTest
- helm-teardown.sh
- reaper-check.sh
- bootstrap/validate.sh
- kubernetes-version.sh
- aws/validate.sh
- 0025 — Nome da contraparte nas notificações
- Ondas de execução (paralelismo)
- nest-cli.json
- .entry
- Frente B — débitos técnicos
- PhoneNumberTest.kt
- 0024 — Login e telefone do app
- NotificationsComponent
- DynamoDbConfigurationTest
- seed-sub-test.sh
- V4__customer_names.sql
- DigitalBankingSecurityAutoConfigurationTest
- RetryBackoffTest
- accounts/adapters/customer/CustomerClientConfiguration.kt
- 0016 — Saga de transferência orquestrada por HTTP síncrono
- uri
- OutboxWriterClockIntegrationTest.kt
- QueueProperties
- LocalStackTestSupportIntegrationTest
- 0026 — Bônus de boas-vindas por cliente
- ApplicationWithMicrometerTracing.kt
- ApplicationWithOpenTelemetry.kt
- DomainWithMicrometer.kt
- DynamoDB Local com volume (design curto)
- persistence-check.sh
- SpringTransactionRunner
- DomainWithOpenTelemetry.kt
- RedisDailyLimitGatewayIntegrationTest.kt
- CorrelationIdSpanAttributeTest.kt
- accounts/bootstrap/contract/MessagingContractBase.kt
- 0027 — DynamoDB Local com volume
- run.sh
- JdbcOutboxWriter
- 0009 — Cache do extrato
- TransferEvent
- loggerfactory
- StatementController.kt
- MicrometerTransferOutcomeMetricsTest
- transfers
- Bloco 1 — preparação para o 2º serviço (branch `etapa-2-transfers`, PR 1)
- TransfersIntegrationTest
- TransfersApplication.kt
- ApplicationWithMicrometerMetrics.kt

## God Nodes (most connected - your core abstractions)
1. `Transfer` - 145 edges
2. `transfers()` - 126 edges
3. `Account` - 105 edges
4. `Money` - 99 edges
5. `assertProblem()` - 90 edges
6. `Caller` - 84 edges
7. `TransferStep` - 83 edges
8. `LedgerEntry` - 78 edges
9. `OverdraftLimit` - 75 edges
10. `TransfersIntegrationTest` - 74 edges

## Surprising Connections (you probably didn't know these)
- `Task 9: Web — Início, Extrato, Transferir, Avisos, Minha conta (Lucas, `dev-frontend`)` --references--> `AppFooterComponent`  [INFERRED]
  docs/superpowers/plans/2026-11-19-etapa-9-frontend.md → frontend/web/src/app/shared/app-footer.component.ts
- `Consequências` --references--> `Caller`  [INFERRED]
  docs/adr/0020-identidade-e-autorizacao.md → libs/security-caller/src/main/kotlin/io/github/capozziv/digitalbanking/security/Caller.kt
- `Task 7: `statement` e `notification` com JWT` --references--> `Caller`  [INFERRED]
  docs/superpowers/plans/2026-11-13-etapa-7-borda-e-identidade.md → libs/security-caller/src/main/kotlin/io/github/capozziv/digitalbanking/security/Caller.kt
- `1. Identidade e o id do cliente` --references--> `Caller`  [INFERRED]
  docs/superpowers/specs/2026-11-13-etapa-7-borda-e-identidade-design.md → libs/security-caller/src/main/kotlin/io/github/capozziv/digitalbanking/security/Caller.kt
- `Restrições` --references--> `Caller`  [INFERRED]
  docs/superpowers/specs/2026-11-13-etapa-7-borda-e-identidade-design.md → libs/security-caller/src/main/kotlin/io/github/capozziv/digitalbanking/security/Caller.kt

## Import Cycles
- None detected.

## Communities (525 total, 286 thin omitted)

### Community 1 - "SqsListenerFifoIntegrationTest.kt"
Cohesion: 0.14
Nodes (3): ListenersConfiguration, SqsListenerFifoIntegrationTest, TestListeners

### Community 6 - "ServiceArchitectureRulesTest"
Cohesion: 0.05
Nodes (7): ServiceArchitectureRules, ServiceArchitectureRulesTest, ArchitectureTest, ArchitectureTest, ArchitectureTest, ArchitectureTest, ArchitectureTest

### Community 7 - ".transfer"
Cohesion: 0.18
Nodes (3): TerminalStepsTest, TransferFixtures, TransferTest

### Community 8 - "Account"
Cohesion: 0.05
Nodes (21): Regras inegociáveis, Clientes e contas, Task 4: Portas e casos de uso de abrir e consultar conta (Marina, `dev-kotlin`), Task 8: Esquema, usuários de banco e repositórios JDBC (Marina, `dev-kotlin`; o script de init do compose segue o padrão do Rafael), Restrições (de `CLAUDE.md` e ADRs), JdbcAccountRepository, AccountBusyException, AccountRepository (+13 more)

### Community 9 - "check-messaging.py"
Cohesion: 0.15
Nodes (10): attributes(), expand(), Local, logical_lines(), one(), options(), parse_local(), ScriptError (+2 more)

### Community 10 - "CompensateTransferManuallyUseCase"
Cohesion: 0.10
Nodes (19): Accepted, AccountsUnavailable, Busy, Compensated, CompensateManuallyOutcome, CompensateTransferManuallyUseCase, CreditAlreadyUsed, CreditCheck (+11 more)

### Community 12 - "OutboxRelayIntegrationTest.kt"
Cohesion: 0.09
Nodes (3): OutboxRelayIntegrationTest, ReceivedEvent, RecordingPublisherConfiguration

### Community 13 - "Caller"
Cohesion: 0.03
Nodes (35): 4. Fluxos, AccountNotFoundException, CallerNotCustomerException, CustomerAlreadyHasAccountException, CustomerBlockedException, CustomerNotFoundException, CustomersUnavailableException, IdempotencyKeyReusedException (+27 more)

### Community 15 - "HttpAccountsGatewayContractIntegrationTest.kt"
Cohesion: 0.14
Nodes (3): HttpAccountsGatewayContractIntegrationTest, Money, MoneyTest

### Community 16 - "OutboxRelayTest"
Cohesion: 0.15
Nodes (3): FakeEventPublisher, MutableClock, OutboxRelayTest

### Community 17 - "OverdraftLimit"
Cohesion: 0.04
Nodes (30): Global Constraints, 1. Módulos e camadas, 2. Modelo de domínio, JdbcAccountTypeRepository, AccountDTO, AccountTypeRepository, ChangeOverdraftLimitUseCase, ListAccountTypesUseCase (+22 more)

### Community 18 - "Decisões tomadas"
Cohesion: 0.12
Nodes (17): Arquitetura, Borda e segurança, Cache, Componentes do app do cliente (etapa 9), Contratos, Dados e consistência, Decisões tomadas, Deploy na AWS (+9 more)

### Community 19 - "SecurityAutoConfigurationIntegrationTest"
Cohesion: 0.15
Nodes (3): SecurityAutoConfigurationIntegrationTest, assertProblem(), JwtTestSupportTest

### Community 21 - "transfers.controller.ts"
Cohesion: 0.05
Nodes (33): annotateTransfer(), DailyLimitDTO, EMPTY_STATEMENT, HomeController, NotificationDTO, NotificationPageDTO, NotificationsController, invalidPhone() (+25 more)

### Community 22 - "TracingAutoConfigurationTest.kt"
Cohesion: 0.06
Nodes (7): ProbeApplication, ProbeTask, ScheduledTaskTracingTest, ProbeApplication, ProbeController, TracingAutoConfigurationTest, OutboxRelayUnreachableBrokerIntegrationTest

### Community 23 - "coordenador.md"
Cohesion: 0.29
Nodes (6): Ao começar uma sessão, Board, Para cada etapa do roadmap, Para cada tarefa, Paralelismo, Quando faltar algo

### Community 24 - "Terraform"
Cohesion: 0.12
Nodes (17): ALB do Terraform, nunca do controller, Bancos e usuários por serviço, Borda: limites e log de acesso, Cognito: domínio e PKCE, Decisões do ambiente efêmero, Estrutura, Etiquetas e `created_at`, Mensageria igual ao LocalStack (+9 more)

### Community 25 - "0005 — Frontend Angular e BFF em NestJS"
Cohesion: 0.33
Nodes (6): 0005 — Frontend Angular e BFF em NestJS, Alternativas consideradas, Consequências, Contexto, Decisão, Emenda de 2026-11-22

### Community 26 - "0006 — Observabilidade só com correlation ID"
Cohesion: 0.40
Nodes (5): 0006 — Observabilidade só com correlation ID, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 28 - "test-app.ts"
Cohesion: 0.11
Nodes (16): CognitoIdentityProvider, ERROR_CODES, REFRESH_REFUSED, providerFailingWith(), translate(), httpFetch(), IdentityError, IdentityErrorCode (+8 more)

### Community 29 - "Rodando o projeto localmente (macOS)"
Cohesion: 0.11
Nodes (19): 1. Configurar o ambiente, 2. Subir a infraestrutura (PostgreSQL, Redis, nginx, LocalStack, DynamoDB Local, mock-oauth2-server, web, BFF), 3. Build e testes, 6. Ver os eventos na fila de inspeção, 7. Coleção Bruno, 8. Derrubar tudo, Cache do extrato, Coleção do `accounts` (+11 more)

### Community 30 - "AccountController.kt"
Cohesion: 0.11
Nodes (8): currentCaller(), AccountController, ChangeAccountStatusDTO, ChangeAccountTypeDTO, ChangeOverdraftLimitDTO, RecordEntryDTO, LedgerEntryDTO, RecipientAccountDTO

### Community 31 - "0008 — Extrato (`statement`) com CQRS no DynamoDB"
Cohesion: 0.50
Nodes (4): 0008 — Extrato (`statement`) com CQRS no DynamoDB, Consequências, Contexto, Decisão

### Community 33 - "HttpAccountsGatewayIntegrationTest.kt"
Cohesion: 0.05
Nodes (6): Task 12: Cliente HTTP do `accounts` (Marina, `dev-kotlin`), AccountsClientProperties, CustomerClientProperties, HttpCustomerGatewayIntegrationTest, RequireServiceToken, ServiceTokenServers

### Community 34 - "0013 — Persistência com Spring JDBC (`JdbcClient`)"
Cohesion: 0.40
Nodes (5): 0013 — Persistência com Spring JDBC (`JdbcClient`), Alternativas consideradas, Consequências, Contexto, Decisão

### Community 35 - "0012 — Saldo no lançamento e trava pessimista por conta"
Cohesion: 0.40
Nodes (5): 0012 — Saldo no lançamento e trava pessimista por conta, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 36 - "StatementPage"
Cohesion: 0.10
Nodes (8): NoOpStatementFirstPageCache, FirstPageLookup, Hit, Miss, Unavailable, InMemoryStatementFirstPageCache, RedisStatementFirstPageCacheIntegrationTest, StatementPage

### Community 37 - "SqsProcessObservationConventionTest.kt"
Cohesion: 0.07
Nodes (5): CorrelationIdSqsMessageInterceptor, SqsCorrelationIdAutoConfiguration, CorrelationIdSqsMessageInterceptorTest, ProbeApplication, SqsProcessObservationConventionTest

### Community 38 - "dev-frontend.md"
Cohesion: 0.50
Nodes (3): Antes de devolver, Como trabalhar, Regras

### Community 39 - "dev-kotlin.md"
Cohesion: 0.50
Nodes (3): Antes de devolver, Como trabalhar, Regras

### Community 40 - "infra.md"
Cohesion: 0.50
Nodes (3): Antes de devolver, Escopo, Regras

### Community 41 - "0003 — Transactional Outbox e mensageria SNS/SQS"
Cohesion: 0.50
Nodes (4): 0003 — Transactional Outbox e mensageria SNS/SQS, Consequências, Contexto, Decisão

### Community 42 - "SqsTraceContinuationIntegrationTest.kt"
Cohesion: 0.11
Nodes (3): SpanCapture, SqsTraceContinuationIntegrationTest, NotificationApplication

### Community 43 - "0011 — Contratos de API"
Cohesion: 0.50
Nodes (4): 0011 — Contratos de API, Consequências, Contexto, Decisão

### Community 44 - "Versões novas da etapa 1"
Cohesion: 0.50
Nodes (3): Observações, springdoc e Spring Boot 4.1.x, Versões novas da etapa 1

### Community 46 - "ServiceTokenClient"
Cohesion: 0.11
Nodes (9): Task 1: `libs/security` e `libs/observabilidade`, Configuração, libs/security, Módulos, Uso, CachedToken, RecentFailure, ServiceTokenClient (+1 more)

### Community 61 - "StuckTransferAdminUseCasesTest"
Cohesion: 0.08
Nodes (11): StuckTransferAdminUseCasesTest, TransferOutcomeMetrics, EventOutbox, TransferOutcomeMetrics, TransferRepository, CorrelationContext, EventOutbox, EntryKind (+3 more)

### Community 63 - "account"
Cohesion: 0.20
Nodes (5): account_customer_id_idx, account_type, account, ledger_entry, account_customer_id_not_closed_key

### Community 65 - "outbox-table.sql"
Cohesion: 0.83
Nodes (3): outbox, outbox_stuck_idx, outbox_unpublished_idx

### Community 71 - "aTransfer"
Cohesion: 0.17
Nodes (3): JdbcTransferRepositoryIntegrationTest, aTransfer(), microsNow()

### Community 73 - "Notification"
Cohesion: 0.03
Nodes (30): Task A3: Casos de uso e portas (Marina, `dev-kotlin`), 2. Módulos e camadas, JdbcKnownAccountRepository, JdbcNotificationRepository, NotificationDTO, NotificationPageDTO, NotificationCursorCodec, ForeignCustomerException (+22 more)

### Community 74 - "Caller"
Cohesion: 0.05
Nodes (23): Caller, Customer, CallerHasNoCustomerException, CustomerNotFoundByPhoneException, CustomerNotFoundException, PhoneAlreadyInUseException, EventOutbox, TransactionRunner (+15 more)

### Community 75 - "smoke.sh"
Cohesion: 0.29
Nodes (12): observability-check.sh script, trace_has_all_services(), aws_local(), bff_call(), call(), check_events(), check_notification(), new_customer() (+4 more)

### Community 76 - "CustomerNameRepository"
Cohesion: 0.12
Nodes (4): JdbcCustomerNameRepository, CustomerNameRepository, InMemoryCustomerNameRepository, JdbcCustomerNameRepositoryIntegrationTest

### Community 77 - "statement/bootstrap/AwsCredentialsConfiguration.kt"
Cohesion: 0.22
Nodes (3): AwsCredentialsConfiguration, credentialsFor(), DynamoDbConfiguration

### Community 79 - "OtlpExportUnavailableIntegrationTest.kt"
Cohesion: 0.21
Nodes (8): assertUnderTheCeiling(), exporterComplaints(), json(), p95(), stubAccounts(), WithAReceiver, WithAStuckCollector, WithTheCollectorDown

### Community 80 - "01-accounts-topic.sh"
Cohesion: 0.40
Nodes (5): AWS_ACCESS_KEY_ID, AWS_DEFAULT_REGION, aws_local(), AWS_SECRET_ACCESS_KEY, 01-accounts-topic.sh script

### Community 81 - "StatementEntry"
Cohesion: 0.05
Nodes (34): Etapa 4 — `statement`: plano de implementação, Global Constraints, Ordem e paralelismo, Review Focus, Task 1: Esqueleto Gradle e cliente DynamoDB no apoio de testes (Rafael, `infra`), Task 2: LocalStack, compose, nginx e CI (Rafael, `infra`), Task 4: Repositório DynamoDB e bootstrap (Marina, `dev-kotlin`), Task 5: Consumo SQS e métrica da DLQ (Marina, `dev-kotlin`; paralela à Task 6) (+26 more)

### Community 82 - "OutboxRelay"
Cohesion: 0.14
Nodes (7): 0015 — Relay do outbox com líder único e SNS FIFO, Alternativas consideradas, Consequências, Contexto, Decisão, OutboxRelayScheduler, OutboxRelaySchedulerTest

### Community 83 - "InMemoryTransferRepository"
Cohesion: 0.11
Nodes (4): InMemoryTransferRepository, Lease, InMemoryTransferRepositoryTest, CountPendingTransfersUseCaseTest

### Community 85 - "Foco de revisão"
Cohesion: 0.14
Nodes (13): Ambiente de execução, Etapa 0 — Fundação: plano de implementação, Foco de revisão, Restrições globais, Task 1: Esqueleto do build (wrapper, catálogo, `build-logic`, módulos vazios, ktlint), Task 2: Regras de arquitetura (ArchUnit), Task 4: Ambiente local (docker-compose), Task 5: CI no GitHub Actions (+5 more)

### Community 87 - ".repeat"
Cohesion: 0.05
Nodes (17): JdbcOutboxStoreIntegrationTest, RedisCircuitBreakerTest, AccountNotFound, AccountsUnavailable, Created, CustomerBlocked, CustomerNotFound, CustomersUnavailable (+9 more)

### Community 88 - "RunTransferSagaUseCase"
Cohesion: 0.10
Nodes (3): SagaSettings, SagaProperties, UseCaseConfiguration

### Community 89 - "OrderResource"
Cohesion: 0.27
Nodes (5): PersistenceUsesWeb, OrderResource, WebUsesPersistence, ApplicationUsesAdapters, DomainUsesAdapters

### Community 92 - "InMemoryStatementRepository"
Cohesion: 0.14
Nodes (5): Task 3: Domínio e casos de uso (Marina, `dev-kotlin`), 8. Testes, InMemoryStatementRepository, RegisterAccountUseCaseTest, StatementEntryTest

### Community 94 - "LedgerEntry"
Cohesion: 0.07
Nodes (13): Task 1: `accounts`: status, bloqueio, encerramento e conta nova, JdbcLedgerEntryRepository, LedgerEntryRepository, FindEntryByIdempotencyKeyUseCase, IdempotentEntryLookup, AccountBlockedException, AccountClosedException, BalanceNotZeroException (+5 more)

### Community 96 - "migrate"
Cohesion: 0.15
Nodes (6): migrate(), account(), entry(), FakeDynamoDb, MigrateTest, write_to_source()

### Community 98 - "TransferEventsIntegrationTest.kt"
Cohesion: 0.12
Nodes (3): ReceivedEvent, SentTransfer, TransferEventsIntegrationTest

### Community 99 - "Etapa 3 — Mensageria e `notification`: design"
Cohesion: 0.12
Nodes (16): 10. Ambiente local e CI, 11. Documentação que acompanha, 1. Frentes de trabalho, 3. Modelo de domínio, 4. Fluxo de consumo, 5. Esquema do banco (`notification`), 7. API, nginx e Bruno, 8. Operação (+8 more)

### Community 100 - "SnsEventPublisher"
Cohesion: 0.10
Nodes (16): Task 3: Contexto do trace no outbox, no SNS e no consumo SQS (Marina, `dev-kotlin`; depois da Task 2), 10. Documentação que acompanha, 3. Esquema do banco, 5. Outbox e relay (`libs/outbox`), 6. API, 7. Testes, 8. Ambiente local e CI, 9. Entrega em dois blocos (+8 more)

### Community 102 - "AwsProfileConfigAssertions"
Cohesion: 0.13
Nodes (6): AwsProfileConfigAssertions, AwsProfileConfigIntegrationTest, AwsProfileConfigIntegrationTest, AwsProfileConfigIntegrationTest, AwsProfileConfigIntegrationTest, AwsProfileConfigIntegrationTest

### Community 103 - "OutboxRelayConfigurationSupport.kt"
Cohesion: 0.08
Nodes (10): Bloco 2 — relay e SNS FIFO, Task 16: Relay no `accounts`, LocalStack no compose e CI (Rafael, `infra`, com a configuração Spring feita pela Marina na mesma task se o diff de Kotlin for a maior parte — decidir pelo diff), OutboxRelaySettings, AwsProperties, OutboxRelayConfigurationSupport, OutboxRelayProperties, OutboxRelaySettingsTest, OutboxRelayConfiguration (+2 more)

### Community 105 - "@angular/core"
Cohesion: 0.11
Nodes (17): Task 8: Web — casca, Entrar, Criar conta, Completar cadastro (Lucas, `dev-frontend`), HomeDTO, NO_ACCOUNT, account, flushHome(), StatementPageDTO, AccountSummary, accountTypeLabel() (+9 more)

### Community 106 - "customer/bootstrap/contract/MessagingContractBase.kt"
Cohesion: 0.11
Nodes (14): 4. Subir os serviços `customer`, `accounts`, `transfers`, `notification` e `statement`, Alternativa: os cinco serviços pelas imagens Docker (perfil `apps`), Migrar o extrato de uma stack anterior ao DynamoDB Local, Etapa 9: frontend do cliente — plano de implementação, Global Constraints, Mapa de arquivos, Review Focus, OutboxEventAppender (+6 more)

### Community 127 - "StuckTransferAdminUseCases.kt"
Cohesion: 0.10
Nodes (9): JdbcManualResolutionLog, JdbcStuckTransferFinder, ManualResolution, ManualResolutionLog, StuckTransfer, StuckTransferFinder, ListStuckTransfersUseCase, InMemoryManualResolutionLog (+1 more)

### Community 128 - "RequestTransferUseCaseTest"
Cohesion: 0.09
Nodes (5): RequestTransferUseCase, InMemoryDailyLimitGateway, Reservation, RequestTransferUseCaseTest, TransferRepository

### Community 129 - "AccountsProxy.kt"
Cohesion: 0.14
Nodes (3): AccountsProxy, HeldRequest, Hold

### Community 130 - "StringRedisTemplate"
Cohesion: 0.12
Nodes (3): RedisStatementFirstPageCache, RedisStatementFirstPageCacheTest, StringRedisTemplate

### Community 131 - "Ligações entre as partes"
Cohesion: 0.08
Nodes (23): Legenda do Reels e do TikTok, Montagem, Post do LinkedIn, Roteiro corrido, Se passar de 3 minutos, Vídeo 2: a arquitetura do capzzPay, 1. Serviços → Clean Architecture, 2. Clean Architecture → Ledger (+15 more)

### Community 134 - "Balance"
Cohesion: 0.06
Nodes (15): Ledger, OpenAccountCommand, OpenAccountResult, CallLog, SequentialIdGenerator, StubCustomerGateway, OpenAccountUseCaseTest, AccountOpened (+7 more)

### Community 135 - "aNotification"
Cohesion: 0.14
Nodes (4): JdbcNotificationRepositoryIntegrationTest, JdbcProcessedEventRepositoryIntegrationTest, aNotification(), microsNow()

### Community 137 - "web"
Cohesion: 0.05
Nodes (40): build, serve, test, builder, configurations, defaultConfiguration, options, cli (+32 more)

### Community 138 - "CustomerAdminController.kt"
Cohesion: 0.10
Nodes (8): CustomerAdminController, CustomerController, ChangeCustomerStatusDTO, ChangePhoneDTO, CustomerDTO, CustomerLookupByPhoneDTO, CustomerLookupDTO, RegisterCustomerDTO

### Community 139 - "OpenAccountUseCaseTest.kt"
Cohesion: 0.08
Nodes (8): IdempotencyKeyHeader, ProblemDetailsExceptionHandler, AccountTypeNotFoundException, EntryNotFoundException, InsufficientAvailableBalanceException, InvalidField, InvalidRequestException, BalanceOverflowException

### Community 141 - "web/package.json"
Cohesion: 0.05
Nodes (39): dependencies, @angular/cdk, @angular/common, @angular/compiler, @angular/core, @angular/forms, @angular/material, @angular/platform-browser (+31 more)

### Community 143 - "OutboxAdminControllerIntegrationTest.kt"
Cohesion: 0.11
Nodes (3): DemoRelayConfiguration, OutboxAdminControllerIntegrationTest, TestApplication

### Community 144 - "bff/package.json"
Cohesion: 0.04
Nodes (47): author, description, prettier, rxjs, typescript, vitest, license, name (+39 more)

### Community 146 - "core/session.service.ts"
Cohesion: 0.15
Nodes (13): Customer, Me, SessionDTO, NotificationDTO, NotificationListComponent, NotificationPageDTO, BlankComponent, BlankComponent (+5 more)

### Community 148 - ".resumeDueOver"
Cohesion: 0.07
Nodes (9): Outcome, INTERRUPTED, SKIPPED, TAKEN, ResumeDueTransfersUseCase, TransferSagaScheduler, TransferSagaSchedulerConfiguration, BlockingRepository (+1 more)

### Community 150 - "LedgerEntryRecorded"
Cohesion: 0.13
Nodes (7): Task 1: bônus de boas-vindas no `accounts` (Marina, `dev-kotlin`), RecordCreditUseCase, RecordEntryCommand, RecordEntryResult, RecordCreditUseCaseTest, RecordDebitUseCaseTest, LedgerEntryRecorded

### Community 151 - "StatementIntegrationTest"
Cohesion: 0.10
Nodes (3): DynamoDbLocalTestSupportIntegrationTest, StatementIntegrationTest, StatementWebIntegrationTest

### Community 153 - "UseCaseConfiguration"
Cohesion: 0.20
Nodes (3): UseCaseConfiguration, welcomeBonusOf(), WelcomeBonusSettingTest

### Community 154 - "CustomerLookup"
Cohesion: 0.11
Nodes (9): HttpCustomerGateway, IdempotencyKeyReusedException, CustomerGateway, CustomerLookup, ACTIVE, BLOCKED, NOT_FOUND, UNAVAILABLE (+1 more)

### Community 155 - "TransferMetricsConfiguration.kt"
Cohesion: 0.33
Nodes (3): TransferMetrics, TransferMetricsConfiguration, TransferMetricsProperties

### Community 157 - "InfrastructureConfiguration"
Cohesion: 0.15
Nodes (3): DemoRelayConfiguration, InfrastructureConfiguration, OutboxRelayConfigurationSupportTest

### Community 160 - ".resumeDueOver"
Cohesion: 0.09
Nodes (6): CorrelationContext, EventOutbox, SagaTracing, TransactionRunner, TransferOutcomeMetrics, TransferStepLog

### Community 162 - "app.routes.spec.ts"
Cohesion: 0.16
Nodes (11): App, appConfig, routes, BlankComponent, fail(), open(), retry(), settle() (+3 more)

### Community 163 - "uuid"
Cohesion: 0.03
Nodes (21): CorrelationId, JdbcProcessedEventRepository, IdGenerator, ProcessedEventRepository, TransactionRunner, InMemoryProcessedEventRepository, EntryKind, CREDIT (+13 more)

### Community 169 - "assertOutboxSchemaMatchesModel"
Cohesion: 0.12
Nodes (7): OutboxSchemaAssertionsIntegrationTest, assertOutboxSchemaMatchesModel(), createModelSchema(), currentSchema(), OutboxSchemaSnapshot, OutboxSchemaIntegrationTest, OutboxSchemaIntegrationTest

### Community 170 - "Etapa 10 — observabilidade: design"
Cohesion: 0.07
Nodes (27): 0028 — Tracing distribuído com OpenTelemetry, Alternativas consideradas, Consequências, Contexto, Decisão, Observabilidade, 10. Pontos fechados na revisão do builder (decisões da coordenadora, ajustáveis pelo usuário), 11. Desvios decididos na execução (+19 more)

### Community 171 - "OutboxMessageVerifier"
Cohesion: 0.15
Nodes (3): JdbcOutboxStore, EnvelopeMessage, OutboxMessageVerifier

### Community 173 - "Transfer"
Cohesion: 0.06
Nodes (24): Etapa 2 — `transfers` + saga Implementation Plan, Global Constraints, Review Focus, Task 8: Domínio da transferência e passos da saga (Marina, `dev-kotlin`), Etapa 10 — observabilidade: plano de implementação, Global Constraints, Review Focus, 3. Modelo de domínio (+16 more)

### Community 175 - "OutboxMessage"
Cohesion: 0.11
Nodes (3): JdbcOutboxWriterIntegrationTest, OutboxMessage, OutboxMessageVerifierIntegrationTest

### Community 179 - "OutboxStore"
Cohesion: 0.07
Nodes (12): DiscardOutcome, ALREADY_DISCARDED, ALREADY_PUBLISHED, DISCARDED, NOT_FAILED, NOT_FOUND, RELAY_BUSY, OutboxStore (+4 more)

### Community 181 - "TransferAdminController.kt"
Cohesion: 0.11
Nodes (11): CompensateManuallyDTO, ManualCompensationDTO, StuckTransferDTO, TransferAdminController, CompensationCreditAlreadyUsedException, CompensationCreditMismatchException, CompensationCreditNotFoundException, TransferAdminExceptionHandler (+3 more)

### Community 184 - "02-transfers-topic.sh"
Cohesion: 0.40
Nodes (5): AWS_ACCESS_KEY_ID, AWS_DEFAULT_REGION, aws_local(), AWS_SECRET_ACCESS_KEY, 02-transfers-topic.sh script

### Community 185 - "OpenApiIntegrationTest"
Cohesion: 0.11
Nodes (3): OpenApiIntegrationTest, ApiClient, ApiResponse

### Community 186 - "accounts/adapters/web/OpenApiConfiguration.kt"
Cohesion: 0.10
Nodes (7): ApiDocs, OpenApiConfiguration, OpenApiConfiguration, OpenApiConfiguration, OpenApiConfiguration, ApiDocs, OpenApiConfiguration

### Community 187 - "transfer"
Cohesion: 0.22
Nodes (7): transfer, transfer_due_idx, transfer_step, transfer_step_transfer_idx, daily_limit_epoch, transfer_source_limit_day_idx, transfer_manual_resolution

### Community 188 - "Ordem e paralelismo"
Cohesion: 0.13
Nodes (15): Etapa 8 — acabamento: plano de implementação, Global Constraints, Ordem e paralelismo, Review Focus, Revisão final da branch (Beatriz), Task 10: subida real (pendente do usuário), Task 1: Dockerfile em camadas e smoke contra as imagens, Task 2: chart Helm (+7 more)

### Community 189 - "GetStatementUseCaseTest"
Cohesion: 0.12
Nodes (5): statementEntry(), GetStatementUseCaseTest, StatementRepository, RecordStatementEntryUseCaseTest, StatementCursor

### Community 190 - "Etapa 7 — borda e identidade: design"
Cohesion: 0.10
Nodes (17): 10. Documentação, 1. Identidade e o id do cliente, 2. Serviço `customer`, 3. Autorização nos serviços, 4. Consulta ao `customer` no pedido, 6. Segurança transversal, 7. Ambiente local, 8. Terraform (sem aplicar) (+9 more)

### Community 191 - "03-notification-queues.sh"
Cohesion: 0.39
Nodes (7): AWS_ACCESS_KEY_ID, AWS_DEFAULT_REGION, aws_local(), AWS_SECRET_ACCESS_KEY, create_consumer_queue(), queue_arn(), 03-notification-queues.sh script

### Community 192 - "V3__outbox.sql"
Cohesion: 0.83
Nodes (3): outbox, outbox_stuck_idx, outbox_unpublished_idx

### Community 198 - "statement/bootstrap/DlqMetricsConfiguration.kt"
Cohesion: 0.20
Nodes (3): QueueProperties, DlqDepthRefresher, DlqMetricsConfiguration

### Community 199 - "retryWhileAccountBusy"
Cohesion: 0.21
Nodes (3): isAccountBusy(), retryWhileAccountBusy(), RetryWhileAccountBusyTest

### Community 200 - "NotificationController.kt"
Cohesion: 0.17
Nodes (6): MarkedNotificationsDTO, MarkNotificationsReadDTO, NotificationController, InvalidField, InvalidRequestException, MarkNotificationsReadUseCase

### Community 202 - "0014 — Tipo de conta e cheque especial"
Cohesion: 0.40
Nodes (5): 0014 — Tipo de conta e cheque especial, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 204 - "TransferController.kt"
Cohesion: 0.10
Nodes (15): RequestTransferDTO, TransferDTO, IdempotencyKeyHeader, TransferController, AccountsUnavailableException, CustomerBlockedException, CustomerNotFoundException, CustomersUnavailableException (+7 more)

### Community 205 - "0007 — Conta e ledger no mesmo serviço (`accounts`)"
Cohesion: 0.50
Nodes (4): 0007 — Conta e ledger no mesmo serviço (`accounts`), Consequências, Contexto, Decisão

### Community 206 - "customer/adapters/web/ProblemDetailsExceptionHandler.kt"
Cohesion: 0.18
Nodes (3): InvalidField, InvalidPhoneException, ProblemDetailsExceptionHandler

### Community 207 - "ProblemResponsesOpenApiCustomizerTest.kt"
Cohesion: 0.10
Nodes (3): ObservabilityAutoConfigurationTest, SqsCorrelationIdAutoConfigurationTest, ProblemResponsesOpenApiCustomizerTest

### Community 213 - "Etapa 0 — Fundação: design"
Cohesion: 0.18
Nodes (11): 2. Build e convenções, 3. Esqueleto do `accounts`, 4. Ambiente local, 5. CI (GitHub Actions), Critério de pronto, Etapa 0 — Fundação: design, Fora de escopo (e onde foi registrado), Objetivo (+3 more)

### Community 214 - ".decode"
Cohesion: 0.27
Nodes (4): Task 6: API do extrato (Marina, `dev-kotlin`; paralela à Task 5), InvalidCursorException, StatementCursorCodec, StatementCursorCodecTest

### Community 216 - "OutboxRelay"
Cohesion: 0.08
Nodes (11): Task 7: `libs/outbox` — envelope e writer (Marie, `dev-kotlin`; em paralelo às Tasks 2–6), Task 2: Relay em módulo próprio e teste de esquema (Marina, `dev-kotlin`) — cartões #25 e #30, 6. Eventos consumidos e mudança no `accounts`, EventPublisher, OutboxRelay, TraceParentGetter, NoOpPublisher, OutboxEventEnvelope (+3 more)

### Community 218 - "project_gate_revisao_task.md"
Cohesion: 0.19
Nodes (5): Behavior, Pending, ServerError, Slow, TransfersServiceStub

### Community 222 - "NotificationEventListener"
Cohesion: 0.24
Nodes (5): NotificationEventListener, ConsumeOutcome, DUPLICATE, IGNORED, PROCESSED

### Community 224 - "ApiClient"
Cohesion: 0.13
Nodes (3): HttpTracePropagationIntegrationTest, TransferLeaseContentionIntegrationTest, ApiClient

### Community 225 - "accounts/adapters/persistence/UuidV7IdGenerator.kt"
Cohesion: 0.10
Nodes (4): UuidV7IdGenerator, UuidV7IdGenerator, UuidV7IdGenerator, IdGenerator

### Community 227 - "04-statement.sh"
Cohesion: 0.43
Nodes (6): AWS_ACCESS_KEY_ID, AWS_DEFAULT_REGION, aws_local(), AWS_SECRET_ACCESS_KEY, queue_arn(), 04-statement.sh script

### Community 228 - "auth.controller.ts"
Cohesion: 0.06
Nodes (27): ADR-0024, AuthController, Credentials, readCredentials(), readEmail(), isValidPassword(), APP_CONFIG, AppConfig (+19 more)

### Community 229 - "app.module.ts"
Cohesion: 0.08
Nodes (32): AppModule, TEST_ENV, FETCH, configureApp(), GLOBAL_PREFIX, ErrorFilter, problemBody(), statusOf() (+24 more)

### Community 231 - "Etapa 6 — limite diário: design"
Cohesion: 0.12
Nodes (15): 1. Fonte da verdade no PostgreSQL, 2. Contador no Redis (script Lua), 3. Passo `ReserveLimit` da saga, 4. Trava única e fallback no PostgreSQL, 5. Endpoint de consulta, 6. Observabilidade, 7. Testes, 8. Ambiente local, CI e documentação (+7 more)

### Community 232 - "CustomerRepository"
Cohesion: 0.11
Nodes (8): CustomerRepository, ChangeCustomerStatusUseCase, ChangePhoneUseCase, FindCustomerByPhoneUseCase, GetCustomerUseCase, GetOwnCustomerUseCase, RegisterCustomerUseCase, UseCaseConfiguration

### Community 233 - "SecurityProblems.kt"
Cohesion: 0.21
Nodes (3): ProblemDetailsAccessDeniedHandler, ProblemDetailsAuthenticationEntryPoint, SecurityProblems

### Community 236 - "notification/bootstrap/DlqMetricsConfiguration.kt"
Cohesion: 0.23
Nodes (3): DlqDepthMonitor, DlqDepthProbe, DlqMetricsConfiguration

### Community 237 - "AccountsApplicationIntegrationTest.kt"
Cohesion: 0.11
Nodes (7): Task 1: Source set `integrationTest` e versões novas (Rafael, `infra`), AccountsApplicationIntegrationTest, ParameterizedTypeReference, RequestThreadProbe, RequestThreadProbeConfiguration, TransfersApplicationIntegrationTest, ParameterizedTypeReference

### Community 238 - "tick"
Cohesion: 0.14
Nodes (21): account, settle(), settle(), fill(), finishSignIn(), backToPhone(), confirmAndLoseTheAnswer(), confirmAndStartPolling() (+13 more)

### Community 239 - "runapplication"
Cohesion: 0.24
Nodes (3): Task 3: Aplicação `accounts` com health do banco (Testcontainers), AccountsApplication, CustomerApplication

### Community 240 - "KeyValueStore"
Cohesion: 0.12
Nodes (3): KeyValueStore, RedisKeyValueStore, ioredis

### Community 241 - "DailyLimitProperties"
Cohesion: 0.11
Nodes (5): TransfersTimeoutDefaultTest, CircuitBreaker, DailyLimitProperties, DailyLimitScripts, DailyLimitPropertiesBindingTest

### Community 256 - "backend-client.ts"
Cohesion: 0.11
Nodes (14): BackendClient, BackendProblemError, BackendUnavailableError, CallOptions, ProblemDetails, config, BackendService, loadConfig() (+6 more)

### Community 257 - "V1__notification_schema.sql"
Cohesion: 0.50
Nodes (4): known_accounts, notifications, notifications_customer_page_idx, processed_events

### Community 259 - "send"
Cohesion: 0.12
Nodes (7): AccountsApiClient, CustomerApiClient, HttpResult, NotificationApiClient, send(), StatementApiClient, TransfersApiClient

### Community 260 - "migrate_from_localstack.py"
Cohesion: 0.15
Nodes (6): DynamoDbHttpClient, main(), MigrationError, read_items(), run_docker(), schema()

### Community 261 - "assertProblem"
Cohesion: 0.18
Nodes (4): ApiClient, ApiResponse, assertProblem(), StatementOwnershipIntegrationTest

### Community 263 - "0018 — Extrato ordenado pela sequência do ledger"
Cohesion: 0.40
Nodes (5): 0018 — Extrato ordenado pela sequência do ledger, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 272 - "DailyLimitController.kt"
Cohesion: 0.08
Nodes (10): DailyLimitController, DailyLimitDTO, DailyLimitUsage, AccountNotFound, AccountsUnavailable, DailyLimitOutcome, Found, GetDailyLimitUseCase (+2 more)

### Community 275 - "SecurityTestApplication.kt"
Cohesion: 0.09
Nodes (8): ApiDocsIntegrationTest, Disabled, Enabled, GroupsClaimIntegrationTest, CatchAllExceptionHandler, SecurityTestApplication, SecurityTestController, TestHttp

### Community 277 - "OutboxMetrics"
Cohesion: 0.18
Nodes (3): OutboxMetrics, OutboxBacklog, OutboxMetricsTest

### Community 281 - "0002 — Clean Architecture por serviço"
Cohesion: 0.40
Nodes (5): 0002 — Clean Architecture por serviço, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 283 - "StatementCacheProperties"
Cohesion: 0.19
Nodes (3): StatementCacheProperties, StatementCachePropertiesTest, CacheConfiguration

### Community 284 - "account.component.ts"
Cohesion: 0.12
Nodes (13): AccountComponent, CompleteProfileComponent, SignInComponent, AppFooterComponent, passwordsMatch(), sixDigitPassword(), displayPhone(), formatPhone() (+5 more)

### Community 287 - "SecurityRules"
Cohesion: 0.10
Nodes (7): Task 2: `GET /accounts/me` e `GET /accounts/recipient` (Marina, `dev-kotlin`), SecurityRules, AccountsSecurityConfiguration, CustomerSecurityConfiguration, NotificationSecurityConfiguration, StatementSecurityConfiguration, TransfersSecurityConfiguration

### Community 289 - "ReceivedEvent"
Cohesion: 0.17
Nodes (11): AccountBlocked, AccountClosed, AccountOpened, AccountTypeChanged, AccountUnblocked, CustomerRegistered, ReceivedEvent, TransferCompensated (+3 more)

### Community 290 - "StepRecord"
Cohesion: 0.21
Nodes (5): Task 9: Portas e execução da saga (Marina, `dev-kotlin`), JdbcTransferStepLog, StepRecord, TransferStepLog, InMemoryTransferStepLog

### Community 297 - "Etapa 8 — acabamento: design"
Cohesion: 0.13
Nodes (15): 1. Imagens, 2. Chart Helm, 3. Terraform, 4. Workflows, 5. Testes de contrato, 6. README e diagrama, 7. Revisão dos ADRs, Abordagens consideradas (+7 more)

### Community 303 - "support.ts"
Cohesion: 0.16
Nodes (20): devDependencies, @playwright/test, name, private, scripts, e2e, version, completeProfile() (+12 more)

### Community 304 - "ServiceTokenClientIntegrationTest"
Cohesion: 0.06
Nodes (12): MutableClock, ServiceTokenClientIntegrationTest, TokenRequest, Active, Behavior, Blocked, CustomerServiceStub, Lookup (+4 more)

### Community 305 - "AccountsIntegrationTest"
Cohesion: 0.08
Nodes (6): AccountCustomerIndexIntegrationTest, AccountsIntegrationTest, ClockWiringIntegrationTest, UseCaseConfigurationIntegrationTest, HttpTracePropagationIntegrationTest, WelcomeBonusDefaultIntegrationTest

### Community 307 - "frontend/package.json"
Cohesion: 0.08
Nodes (25): devDependencies, angular-eslint, eslint, eslint-config-prettier, @eslint/js, prettier, typescript-eslint, engines (+17 more)

### Community 308 - "app.routes.ts"
Cohesion: 0.20
Nodes (7): authGuard, guestGuard, onLoadedSession(), profileGuard, unregisteredGuard, SignUpComponent, UnavailableComponent

### Community 318 - "Ordem e paralelismo"
Cohesion: 0.13
Nodes (14): Etapa 7 — borda e identidade: plano de implementação, Global Constraints, Ordem e paralelismo, Review Focus, Revisão final da branch (Beatriz), Rulings deste plano, Task 2: ambiente local de identidade, Task 3: Terraform do Cognito e do API Gateway (sem aplicar) (+6 more)

### Community 321 - "RedisCircuitBreaker"
Cohesion: 0.23
Nodes (5): RedisCircuitBreaker, State, CLOSED, HALF_OPEN, OPEN

### Community 331 - "Pesquisa: observabilidade na AWS (X-Ray, CloudWatch e coletor ADOT)"
Cohesion: 0.22
Nodes (9): 1. IDs W3C no X-Ray, 2. Exportador de traces: OTLP do X-Ray, não `awsxray`, 3. Métricas: `awsemf` e o limite do p50/p95, 4. Logs, 5. Como pesquisar o `transfer.id`, 6. ADOT: add-on do EKS ou chart, 7. Custo por subida de 8 h (substitui a seção 7 da spec), Pesquisa: observabilidade na AWS (X-Ray, CloudWatch e coletor ADOT) (+1 more)

### Community 336 - "test-app.ts"
Cohesion: 0.09
Nodes (16): Case, Failure, Route, ROUTES, accountDto, customerDto, IDS, serviceProblem() (+8 more)

### Community 339 - "Etapa 5 — cache do extrato: design"
Cohesion: 0.14
Nodes (14): 2. Adapter Redis, 3. Consistência, 4. Observabilidade, 5. Configuração, 6. Testes, 7. Ambiente local e CI, 8. Documentação que acompanha, Critério de pronto (+6 more)

### Community 340 - "OrderController.kt"
Cohesion: 0.25
Nodes (4): OrderController, PlaceOrderCommand, PlaceOrderResult, PlaceOrderUseCase

### Community 344 - "05-customer-topic.sh"
Cohesion: 0.40
Nodes (5): AWS_ACCESS_KEY_ID, AWS_DEFAULT_REGION, aws_local(), AWS_SECRET_ACCESS_KEY, 05-customer-topic.sh script

### Community 347 - "transfers/bootstrap/contract/HttpContractBase.kt"
Cohesion: 0.12
Nodes (4): PendingTransfersDTO, PendingTransfersController, CountPendingTransfersUseCase, HttpContractBase

### Community 348 - "0010 — Limite diário com Redis + Lua"
Cohesion: 0.40
Nodes (5): 0010 — Limite diário com Redis + Lua, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 349 - "0020 — Identidade e autorização"
Cohesion: 0.40
Nodes (5): 0020 — Identidade e autorização, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 350 - "apiresponse"
Cohesion: 0.11
Nodes (3): AccountClosingController, AccountStatusAdminController, InternalCustomerController

### Community 352 - "token.sh"
Cohesion: 0.83
Nodes (3): request(), token.sh script, usage()

### Community 353 - "V2__outbox.sql"
Cohesion: 0.83
Nodes (3): outbox, outbox_stuck_idx, outbox_unpublished_idx

### Community 354 - "seed.sh"
Cohesion: 0.47
Nodes (8): bff_post(), call(), fetch_notifications(), local_sub_for(), notification_found_kinds(), notification_names_ok(), seed.sh script, transfer_status()

### Community 355 - "seed-check.sh"
Cohesion: 0.83
Nodes (3): demo_lines(), owner_lines(), seed-check.sh script

### Community 373 - "RunTransferSagaUseCase"
Cohesion: 0.07
Nodes (23): AccountsAccountResponseDTO, AccountsEntryRequestDTO, AccountsEntryResponseDTO, AccountsLedgerEntryResponseDTO, AccountsProblemDTO, HttpAccountsGateway, RawResponse, AccountLookup (+15 more)

### Community 376 - "compilerOptions"
Cohesion: 0.10
Nodes (20): compilerOptions, allowSyntheticDefaultImports, declaration, emitDecoratorMetadata, esModuleInterop, experimentalDecorators, incremental, isolatedModules (+12 more)

### Community 377 - "EventEnvelopeReaderTest"
Cohesion: 0.08
Nodes (8): ProblemDetailsExceptionHandler, AccountOpened, EventEnvelopeReader, Ignored, LedgerEntryRecorded, MalformedEventException, ReceivedEvent, EventEnvelopeReaderTest

### Community 378 - "Banco digital em microsserviços"
Cohesion: 0.25
Nodes (8): Agentes do projeto, Ao terminar uma tarefa, Autonomia, Banco digital em microsserviços, Contexto, Fluxo de trabalho (skills), Git, Grafo do código (graphify)

### Community 380 - "0019 — Runtime na AWS com EKS"
Cohesion: 0.33
Nodes (6): 0019 — Runtime na AWS com EKS, Alternativas consideradas, Consequências, Contexto, Decisão, Papel do GitHub Actions

### Community 381 - "TransferStatus"
Cohesion: 0.06
Nodes (25): capzzPay, Consulta e avisos, Transferências, Task 2: domínio, saga e migração, Task 4: Spans da saga e métricas das transferências (Marina, `dev-kotlin`; depois da Task 2, em paralelo com a 3), MicrometerTransferOutcomeMetrics, Error, Ok (+17 more)

### Community 382 - "transfers/bootstrap/web/UnexpectedErrorApiIntegrationTest.kt"
Cohesion: 0.15
Nodes (3): GetTransferUseCase, GetTransferUseCaseTest, UnexpectedErrorApiIntegrationTest

### Community 387 - "dependencies"
Cohesion: 0.06
Nodes (35): dependencies, @aws-sdk/client-cognito-identity-provider, ioredis, @nestjs/common, @nestjs/core, @nestjs/platform-express, @opentelemetry/api, @opentelemetry/exporter-logs-otlp-http (+27 more)

### Community 393 - "0001 — Stack: Kotlin + Spring Boot 4 na AWS"
Cohesion: 0.40
Nodes (5): 0001 — Stack: Kotlin + Spring Boot 4 na AWS, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 395 - "Frente A — `notification`"
Cohesion: 0.20
Nodes (10): Frente A — `notification`, Task A10: Documentação (Clara, `documentador`) — paralela desde o início, Task A1: Esqueleto do `notification` e prova do `@SqsListener` (Marina, `dev-kotlin`), Task A2: Domínio das notificações (Marina, `dev-kotlin`), Task A4: Persistência (Marina, `dev-kotlin`), Task A5: Consumo das filas (Marina, `dev-kotlin`) — paralela à A6, Task A6: API das notificações (Marina, `dev-kotlin`) — paralela à A5, Task A7: `AccountTypeChanged` versão 2 no `accounts` (Marina, `dev-kotlin`) — paralela desde o início (+2 more)

### Community 396 - "Etapa 9: frontend do cliente (design)"
Cohesion: 0.13
Nodes (15): 1. Intenção, 2. Objetivos, 3. Fora do escopo, 4. Decisões do usuário, 5. Abordagens, 6.1 Estrutura, 6.2 Telas, 6.3 BFF (+7 more)

### Community 398 - ".entryCreated"
Cohesion: 0.10
Nodes (3): DailyLimitSagaIntegrationTest, AccountsStubs, DailyLimitApiIntegrationTest

### Community 401 - "re"
Cohesion: 0.16
Nodes (8): Task 15: Relay e publicador SNS (Marina, `dev-kotlin`), default_of(), default_of(), scalar(), access_services(), block(), chart_values(), variable_default()

### Community 402 - "ConsumeEventUseCase"
Cohesion: 0.26
Nodes (5): Etapa 3 — Mensageria e `notification` Implementation Plan, Frentes e ordem, Review Focus, ConsumeEventUseCase, Draft

### Community 404 - "properties"
Cohesion: 0.14
Nodes (13): additionalProperties, description, type, description, description, type, type, properties (+5 more)

### Community 405 - "TransferComponent"
Cohesion: 0.10
Nodes (11): sha256(), TransferAttempt, TransferAttemptStore, TransferIntent, FINAL_STATUSES, RecipientDTO, STATUS_TITLES, Step (+3 more)

### Community 407 - "serviceRef"
Cohesion: 0.15
Nodes (13): description, type, anyOf, description, x-kubernetes-int-or-string, name, port, serviceRef (+5 more)

### Community 409 - "properties"
Cohesion: 0.17
Nodes (12): description, enum, type, ipAddressType, targetType, vpcID, properties, description (+4 more)

### Community 412 - "check_stack"
Cohesion: 0.32
Nodes (3): check_stack(), CheckStackTest, FakeDocker

### Community 415 - "deploy-services.sh"
Cohesion: 0.38
Nodes (9): env_value(), load_service_args(), out(), out_map(), required_env(), deploy-services.sh script, fail(), has() (+1 more)

### Community 416 - "Bloqueio e encerramento de conta: design"
Cohesion: 0.22
Nodes (7): Abordagens consideradas, Bloqueio e encerramento de conta: design, Decisões (usuário, 2026-11-16), Desenho, Fora de escopo, Objetivo, Onde mexe

### Community 417 - "CustomerEventsIntegrationTest"
Cohesion: 0.15
Nodes (4): CustomerEventsIntegrationTest, OutboxRow, ApiClient, ApiResponse

### Community 419 - "Status do projeto"
Cohesion: 0.17
Nodes (12): Ambiente do Claude, Ambiente que ficou de pé, Como rodar localmente, Como usar o board, Concluído, Convenções que já custaram caro, Decisões do usuário em 2026-11-22, Depois do merge (+4 more)

### Community 422 - "matchExpressions"
Cohesion: 0.20
Nodes (10): description, items, type, x-kubernetes-list-type, additionalProperties, description, type, properties (+2 more)

### Community 427 - "0004 — API Gateway HTTP API na borda"
Cohesion: 0.40
Nodes (5): 0004 — API Gateway HTTP API na borda, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 428 - "networking"
Cohesion: 0.22
Nodes (9): description, items, type, additionalProperties, description, properties, type, ingress (+1 more)

### Community 429 - "status"
Cohesion: 0.22
Nodes (9): description, format, type, observedGeneration, status, additionalProperties, description, properties (+1 more)

### Community 430 - "Banco digital em microsserviços"
Cohesion: 0.20
Nodes (10): App do cliente, Arquitetura, capzzPay, Como rodar localmente, Como subir na AWS, Custo por subida, Decisões principais, Pontos fortes (+2 more)

### Community 431 - "0021 — Deploy e ambiente efêmero na AWS"
Cohesion: 0.40
Nodes (5): 0021 — Deploy e ambiente efêmero na AWS, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 433 - "Chart Helm dos serviços"
Cohesion: 0.22
Nodes (9): App do cliente (web e bff), Chart Helm dos serviços, Coletor ADOT (etapa 10), Instalação na AWS, Job `db-init`, Propriedades sem placeholder, Região, ServiceAccount e Pod Identity (+1 more)

### Community 434 - "CorrelationIdFilter"
Cohesion: 0.11
Nodes (16): Bloco 1 — `accounts` gravando no outbox, Task 10: OpenAPI, concorrência e idempotência ponta a ponta (Marina, `dev-kotlin`), Task 11: Regras ArchUnit e melhorias da etapa 0 (Marina, `dev-kotlin`), Task 12: nginx, coleção Bruno e smoke (Rafael, `infra`), Task 13: Documentação do bloco 1 e das decisões da etapa (Clara, `documentador`; em paralelo às Tasks 8–12), Task 2: Valores monetários e tipos (Marina, `dev-kotlin`), Task 3: Conta, lançamento e eventos de domínio (Marina, `dev-kotlin`), Task 5: Casos de uso de crédito e débito (Marina, `dev-kotlin`) (+8 more)

### Community 439 - "Service"
Cohesion: 0.29
Nodes (4): Service, O que a lib faz sozinha, CallerRoles, ApplicationWithSpring

### Community 442 - "GetStatementUseCase"
Cohesion: 0.06
Nodes (21): Etapa 5 — cache do extrato: plano de implementação, Global Constraints, Ordem e paralelismo, Review Focus, Revisão final da branch (Beatriz), Rulings deste plano, Task 1: porta do cache e casos de uso, Task 2: adapter Redis (+13 more)

### Community 443 - "check-config.sh"
Cohesion: 0.23
Nodes (6): check-env-vars.sh script, fail(), has(), post(), check-config.sh script, validate.sh script

### Community 444 - "test-local.sh"
Cohesion: 0.53
Nodes (4): as(), run_job(), test-local.sh script, write_secret()

### Community 446 - "Sininho de notificações (design curto)"
Cohesion: 0.22
Nodes (8): Abordagens, Consequência aceita, Decisões do usuário, Desenho (escolhas da coordenadora, reversíveis), Fora do escopo, Intenção, Sininho de notificações (design curto), Testes

### Community 447 - "scripts"
Cohesion: 0.29
Nodes (7): scripts, build, start, start:dev, start:prod, test, test:integration

### Community 448 - "create-service-databases.sh"
Cohesion: 0.70
Nodes (4): create_service_db(), json_field(), PGDATABASE, create-service-databases.sh script

### Community 449 - "nodeSelector"
Cohesion: 0.40
Nodes (5): additionalProperties, description, type, x-kubernetes-map-type, nodeSelector

### Community 450 - "spec"
Cohesion: 0.40
Nodes (5): spec, additionalProperties, description, required, type

### Community 453 - "cognito-user.sh"
Cohesion: 0.70
Nodes (4): idp(), random_password(), cognito-user.sh script, usage()

### Community 454 - "helm-teardown.test.sh"
Cohesion: 0.70
Nodes (4): check_count(), expect(), helm-teardown.test.sh script, uninstalls()

### Community 456 - "tsconfig.build.json"
Cohesion: 0.29
Nodes (6): compilerOptions, rootDir, exclude, extends, include, ./tsconfig.json

### Community 457 - "check-alb-routes.py"
Cohesion: 0.29
Nodes (5): alb_matcher(), alb_routes(), main(), nginx_routes(), main()

### Community 458 - "Frontend"
Cohesion: 0.29
Nodes (6): Comandos (na pasta `frontend/`), Ferramentas, Frontend, Tema, Variáveis do BFF, Versões (conferidas em 2026-11-19 nas fontes primárias)

### Community 460 - "targetGroupARN"
Cohesion: 0.50
Nodes (4): targetGroupARN, description, minLength, type

### Community 461 - "leftovers.sh"
Cohesion: 0.83
Nodes (3): leftovers.sh script, tagged(), vpc_leftovers()

### Community 462 - "reaper-check.test.sh"
Cohesion: 0.83
Nodes (3): expect(), resource(), reaper-check.test.sh script

### Community 463 - "reaper-decision.test.sh"
Cohesion: 0.83
Nodes (3): expect(), expect_error(), reaper-decision.test.sh script

### Community 464 - "seed-notifications-test.sh"
Cohesion: 0.48
Nodes (5): expect(), expect_kinds(), fake_seed(), item(), seed-notifications-test.sh script

### Community 474 - "0025 — Nome da contraparte nas notificações"
Cohesion: 0.33
Nodes (6): 0025 — Nome da contraparte nas notificações, Alternativas consideradas, Consequências, Contexto, Decisão, Emenda de 2026-11-22

### Community 476 - "Ondas de execução (paralelismo)"
Cohesion: 0.18
Nodes (11): Ondas de execução (paralelismo), Task 10: imagens, compose, nginx e charts (Rafael, `infra`), Task 11: usuário de demonstração no seed (Rafael, `infra`), Task 12: ADR, `CONTEXT.md` e README (Clara, `documentador`), Task 13: Playwright no CI (Lucas, `dev-frontend`; job do CI com Rafael), Task 4: Cognito, borda e rotas na AWS (Rafael, `infra`), Task 5: esqueleto do `frontend/` (Lucas, `dev-frontend`), Task 6: BFF — identidade e sessão (Lucas, `dev-frontend`) (+3 more)

### Community 477 - "nest-cli.json"
Cohesion: 0.33
Nodes (5): collection, compilerOptions, deleteOutDir, $schema, sourceRoot

### Community 479 - "Frente B — débitos técnicos"
Cohesion: 0.33
Nodes (6): Frente B — débitos técnicos, Task B1: Configuração do relay em `libs/outbox-relay` (Marina, `dev-kotlin`) — cartão #92, Task B2: Backoff do relay e testes (Marina, `dev-kotlin`) — cartões #24 e #26, depois da B1, Task B3: Domínio e persistência do `transfers` (Marina, `dev-kotlin`) — cartões #95 e #93, Task B4: Aplicação e adapters do `transfers` (Marina, `dev-kotlin`) — cartão #94, depois da B3, Task B5: Endurecer os testes ponta a ponta (Marina, `dev-kotlin`) — cartão #96, antes da A9

### Community 481 - "0024 — Login e telefone do app"
Cohesion: 0.40
Nodes (5): 0024 — Login e telefone do app, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 491 - "0016 — Saga de transferência orquestrada por HTTP síncrono"
Cohesion: 0.40
Nodes (5): 0016 — Saga de transferência orquestrada por HTTP síncrono, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 497 - "0026 — Bônus de boas-vindas por cliente"
Cohesion: 0.40
Nodes (5): 0026 — Bônus de boas-vindas por cliente, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 501 - "DynamoDB Local com volume (design curto)"
Cohesion: 0.33
Nodes (5): Abordagens, Desenho, DynamoDB Local com volume (design curto), Fora do escopo, Intenção

### Community 502 - "persistence-check.sh"
Cohesion: 0.60
Nodes (5): post(), read_statement(), persistence-check.sh script, token(), uuid()

### Community 505 - "RedisDailyLimitGatewayIntegrationTest.kt"
Cohesion: 0.09
Nodes (9): Outcome, EXCEEDED, FALLBACK_RESERVED, RESERVED, ReservationResult, EXCEEDED, RESERVED, UNAVAILABLE (+1 more)

### Community 506 - "CorrelationIdSpanAttributeTest.kt"
Cohesion: 0.13
Nodes (5): Task 2: Base de tracing, métricas e logs nos serviços Kotlin (Marina, `dev-kotlin`), CorrelationIdSpanAttribute, QueryFreeClientRequestObservationConvention, traced(), CorrelationIdSpanAttributeTest

### Community 507 - "accounts/bootstrap/contract/MessagingContractBase.kt"
Cohesion: 0.09
Nodes (9): EventOutbox, RecordingEventOutbox, ChangeAccountTypeUseCaseTest, MessagingContractBase, AccountBlocked, AccountClosed, AccountEvent, AccountTypeChanged (+1 more)

### Community 508 - "0027 — DynamoDB Local com volume"
Cohesion: 0.40
Nodes (5): 0027 — DynamoDB Local com volume, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 509 - "run.sh"
Cohesion: 0.80
Nodes (4): call(), run.sh script, stop(), table_exists()

### Community 510 - "JdbcOutboxWriter"
Cohesion: 0.16
Nodes (4): JdbcOutboxWriter, OutboxWriterConfiguration, OutboxWriterConfiguration, OutboxWriterConfiguration

### Community 511 - "0009 — Cache do extrato"
Cohesion: 0.40
Nodes (5): 0009 — Cache do extrato, Alternativas consideradas, Consequências, Contexto, Decisão

### Community 513 - "TransferEvent"
Cohesion: 0.13
Nodes (7): OutboxEventAppender, EventOutbox, FakeEventOutbox, TransferCompensated, TransferCompleted, TransferEvent, TransferFailed

### Community 514 - "loggerfactory"
Cohesion: 0.11
Nodes (6): CustomerStatusResponseDTO, HttpCustomerGateway, PendingTransfersResponseDTO, HttpTransfersGateway, CustomerProblemDTO, CustomerStatusResponseDTO

### Community 515 - "StatementController.kt"
Cohesion: 0.15
Nodes (4): StatementDTO, StatementController, InvalidField, InvalidRequestException

### Community 519 - "transfers"
Cohesion: 0.04
Nodes (68): 0017 — `notification` com banco próprio e consumo SQS com Spring Cloud AWS, Alternativas consideradas, Consequências, Contexto, Decisão, 0022 — Testes de contrato com Stubborn Contract, Alternativas consideradas, Consequências (+60 more)

### Community 527 - "Bloco 1 — preparação para o 2º serviço (branch `etapa-2-transfers`, PR 1)"
Cohesion: 0.29
Nodes (6): Bloco 1 — preparação para o 2º serviço (branch `etapa-2-transfers`, PR 1), Task 1: Gradle para vários serviços (Rafael, `infra`) — cartão #37, Task 3: Regras ArchUnit compartilhadas (Marina, `dev-kotlin`) — cartão #32, Task 4: Consulta de lançamento pela chave no `accounts` (Marina, `dev-kotlin`), Task 5: PostgreSQL com um banco por serviço (Rafael, `infra`) — cartão #38, Task 6: Build seletivo no CI (Rafael, `infra`)

### Community 534 - "TransfersIntegrationTest"
Cohesion: 0.09
Nodes (4): ClockWiringIntegrationTest, DeleteTransfersIntegrationTest, TransfersIntegrationTest, PendingTransfersApiIntegrationTest

## Knowledge Gaps
- **122 isolated node(s):** `PGDATABASE`, `@nestjs/platform-express`, `reflect-metadata`, `rxjs`, `@nestjs/cli` (+117 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1846 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **286 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `transfers()` connect `transfers` to `Ligações entre as partes`, `Frente A — `notification``, `RedisDailyLimitGatewayIntegrationTest`, `Bloco 1 — preparação para o 2º serviço (branch `etapa-2-transfers`, PR 1)`, `OverdraftLimit`, `Decisões tomadas`, `ConsumeEventUseCase`, `Terraform`, `Rodando o projeto localmente (macOS)`, `SecurityRules`, `Bloqueio e encerramento de conta: design`, `Status do projeto`, `Etapa 8 — acabamento: design`, `Etapa 10 — observabilidade: design`, `Transfer`, `ServiceTokenClient`, `Banco digital em microsserviços`, `Ordem e paralelismo`, `Ordem e paralelismo`, `Etapa 7 — borda e identidade: design`, `Frontend`, `OtlpExportUnavailableIntegrationTest.kt`, `StatementEntry`, `OutboxRelay`, `project_gate_revisao_task.md`, `0010 — Limite diário com Redis + Lua`, `0020 — Identidade e autorização`, `LedgerEntry`, `Frente B — débitos técnicos`, `ApiClient`, `Etapa 3 — Mensageria e `notification`: design`, `Etapa 6 — limite diário: design`, `customer/bootstrap/contract/MessagingContractBase.kt`, `0016 — Saga de transferência orquestrada por HTTP síncrono`, `CorrelationIdSpanAttributeTest.kt`?**
  _High betweenness centrality (0.093) - this node is a cross-community bridge._
- **Are the 9 inferred relationships involving `Transfer` (e.g. with `Transferências` and `Global Constraints`) actually correct?**
  _`Transfer` has 9 INFERRED edges - model-reasoned connections that need verification._
- **What connects `PGDATABASE`, `@nestjs/platform-express`, `reflect-metadata` to the rest of the system?**
  _122 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `SqsListenerFifoIntegrationTest.kt` be split into smaller, more focused modules?**
  _Cohesion score 0.14039408866995073 - nodes in this community are weakly interconnected._
- **Why does `Ondas de execução (paralelismo)` connect `Ondas de execução (paralelismo)` to `PhoneNumberTest.kt`, `@angular/core`, `customer/bootstrap/contract/MessagingContractBase.kt`, `LedgerEntryRecorded`, `SecurityRules`?**
  _High betweenness centrality (0.071) - this node is a cross-community bridge._
- **Are the 120 inferred relationships involving `transfers()` (e.g. with `project_gate_revisao_task.md` and `project_revisao_final_bloco.md`) actually correct?**
  _`transfers()` has 120 INFERRED edges - model-reasoned connections that need verification._
- **Should `AccountApiIntegrationTest` be split into smaller, more focused modules?**
  _Cohesion score 0.11153846153846154 - nodes in this community are weakly interconnected._