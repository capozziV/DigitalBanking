package io.github.capozziv.digitalbanking.transfers.bootstrap.saga

import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import io.github.capozziv.digitalbanking.transfers.bootstrap.TransfersIntegrationTest
import io.github.capozziv.digitalbanking.transfers.bootstrap.saga.AccountsStubs.Companion.entryCreated
import io.github.capozziv.digitalbanking.transfers.bootstrap.web.ApiClient
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.trace.SpanId
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import io.opentelemetry.sdk.trace.data.SpanData
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.TestPropertySource
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * The saga stays in the trace of the request that created the transfer, even when the scheduler finishes it later: the
 * request stores its `traceparent` with the transfer, and each resumed run continues it. A transfer without one (made
 * before the column existed) resumes in a new trace, without error. Spans go to an in-memory exporter, next to the
 * batch export of Spring Boot; one call per step in the request (`busy-attempts=1`), so one `503` leaves it pending.
 */
@TestPropertySource(
    properties = [
        "transfers.saga.scheduler-enabled=true",
        "transfers.saga.poll-interval=100ms",
        "transfers.saga.busy-attempts=1",
        "transfers.saga.retry-initial=100ms",
        "transfers.saga.retry-max=300ms",
    ],
)
@Import(SagaTraceIntegrationTest.InMemorySpans::class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SagaTraceIntegrationTest : TransfersIntegrationTest() {
    @TestConfiguration(proxyBeanMethods = false)
    class InMemorySpans {
        @Bean
        fun inMemorySpanExporter(): InMemorySpanExporter = InMemorySpanExporter.create()
    }

    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var spans: InMemorySpanExporter

    private val api by lazy { ApiClient(port) }
    private val stubs = AccountsStubs(accountsServer)
    private val source = UUID.randomUUID()
    private val destination = UUID.randomUUID()

    @BeforeEach
    fun reset() {
        accountsServer.resetAll()
        ownerDataSource.deleteTransfers()
        spans.reset()
        stubs.accountExists(source)
        stubs.accountExists(destination)
        accountsServer.stubFor(post(urlEqualTo("/accounts/$source/debits")).willReturn(entryCreated()))
    }

    @Test
    fun `saga resumed by the scheduler stays in the request trace`() {
        stubs.sequence({ post(urlEqualTo("/accounts/$destination/credits")) }, aResponse().withStatus(503), entryCreated())

        val response =
            api.post(
                "/transfers",
                """{"sourceAccountId":"$source","destinationAccountId":"$destination","amount":100}""",
                mapOf("Idempotency-Key" to UUID.randomUUID().toString(), "traceparent" to "00-$REQUEST_TRACE_ID-$REQUEST_SPAN_ID-01"),
            )

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(202)
        val id = UUID.fromString(response.body!!.get("id").asString())
        assertThat(traceParentOf(id)).startsWith("00-$REQUEST_TRACE_ID-")
        ownerJdbc.awaitStatus(id, "COMPLETED")

        // ReserveLimit, Debit and the refused Credit in the request; the Credit that completes it, by the scheduler.
        val steps = awaitStepSpans(id, "ReserveLimit", "Debit", "Credit", "Credit")
        assertThat(steps).allSatisfy {
            assertThat(it.traceId).describedAs("${it.name} of the transfer").isEqualTo(REQUEST_TRACE_ID)
        }
        val credits = steps.filter { it.name == "Credit" }
        // The saga span of the scheduler run that completed it ends after that Credit.
        val resumed = awaitSagaSpans(id) { sagas -> credits.last().parentSpanId in sagas.map { it.spanId } }
        assertThat(resumed).allSatisfy { assertThat(it.traceId).isEqualTo(REQUEST_TRACE_ID) }
        assertThat(credits.map { it.attributes.get(STEP) }).containsOnly("CREDIT")
        val (refused, completed) = credits.map { it.status.statusCode.name }
        assertThat(refused).isEqualTo("ERROR")
        assertThat(completed).isNotEqualTo("ERROR")
    }

    @Test
    fun `an authenticated request exports its server span and no Spring Security span`() {
        accountsServer.stubFor(post(urlEqualTo("/accounts/$destination/credits")).willReturn(entryCreated()))

        val response =
            api.post(
                "/transfers",
                """{"sourceAccountId":"$source","destinationAccountId":"$destination","amount":100}""",
                mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            )

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(201)
        val id = UUID.fromString(response.body!!.get("id").asString())
        ownerJdbc.awaitStatus(id, "COMPLETED")
        awaitStepSpans(id, "ReserveLimit", "Debit", "Credit")
        await().atMost(Duration.ofSeconds(10)).until { spans.finishedSpanItems.any { it.kind == SpanKind.SERVER } }

        val names = spans.finishedSpanItems.map { it.name }
        assertThat(names).describedAs("exported spans").doesNotContainAnyElementsOf(SECURITY_SPANS)
        assertThat(spans.finishedSpanItems.filter { it.kind == SpanKind.SERVER }.map { it.name }).anyMatch { it.contains("/transfers") }
    }

    @Test
    fun `transfer without trace_parent resumes in a new trace`() {
        accountsServer.stubFor(post(urlEqualTo("/accounts/$destination/credits")).willReturn(entryCreated()))
        val id = insertPendingWithoutTraceParent()

        ownerJdbc.awaitStatus(id, "COMPLETED")

        val steps = awaitStepSpans(id, "ReserveLimit", "Debit", "Credit")
        val saga = awaitSagaSpans(id) { it.isNotEmpty() }.single()
        assertThat(saga.parentSpanId).isEqualTo(SpanId.getInvalid())
        assertThat(steps).allSatisfy {
            assertThat(it.traceId).isEqualTo(saga.traceId)
            assertThat(it.parentSpanId).isEqualTo(saga.spanId)
        }
    }

    private fun spansOf(id: UUID): List<SpanData> = spans.finishedSpanItems.filter { it.attributes.get(TRANSFER_ID) == id.toString() }

    /**
     * The saga spans of the scheduler runs of the transfer, once [done] holds for them. A saga span ends after its
     * steps, so it may leave in a later export batch than they do.
     */
    private fun awaitSagaSpans(
        id: UUID,
        done: (List<SpanData>) -> Boolean,
    ): List<SpanData> {
        var sagas = emptyList<SpanData>()
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(100)).until {
            sagas = spansOf(id).filter { it.name == "transfer saga" }
            done(sagas)
        }
        return sagas
    }

    /** The step spans of the transfer, once they are all exported, in the order they started. */
    private fun awaitStepSpans(
        id: UUID,
        vararg names: String,
    ): List<SpanData> {
        var steps = emptyList<SpanData>()
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(100)).untilAsserted {
            steps = spansOf(id).filter { it.attributes.get(STEP) != null }.sortedBy { it.startEpochNanos }
            assertThat(steps.map { it.name }).containsExactly(*names)
        }
        return steps
    }

    private fun traceParentOf(id: UUID): String? =
        ownerJdbc
            .sql("select trace_parent from transfer where id = :id")
            .param("id", id)
            .query(String::class.java)
            .optional()
            .orElse(null)

    /** A pending transfer as the rows made before the trace was stored: `trace_parent` null, due now. */
    private fun insertPendingWithoutTraceParent(): UUID {
        val id = UUID.randomUUID()
        val now = OffsetDateTime.ofInstant(Instant.now().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC)
        ownerJdbc
            .sql(
                """
                insert into transfer (id, source_account_id, destination_account_id, amount, description, idempotency_key,
                                      status, step, deadline_at, next_attempt_at, attempts, correlation_id, created_at,
                                      updated_at, limit_day, limit_reserved, source_customer_id, trace_parent)
                values (:id, :source, :destination, 100, null, :key, 'PENDING', 'RESERVE_LIMIT', :deadline, :now, 0,
                        'corr-old-row', :now, :now, (:now at time zone 'America/Sao_Paulo')::date, false, :customer, null)
                """.trimIndent(),
            ).param("id", id)
            .param("source", source)
            .param("destination", destination)
            .param("key", "key-$id")
            .param("deadline", now.plusMinutes(2))
            .param("now", now)
            .param("customer", CUSTOMER_ID)
            .update()
        return id
    }

    private companion object {
        const val REQUEST_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736"
        const val REQUEST_SPAN_ID = "00f067aa0ba902b7"
        val SECURITY_SPANS =
            listOf(
                "authenticate bearertoken",
                "authorize request",
                "security filterchain before",
                "security filterchain after",
                "secured request",
            )
        val TRANSFER_ID: AttributeKey<String> = AttributeKey.stringKey("transfer.id")
        val STEP: AttributeKey<String> = AttributeKey.stringKey("transfer.step")
    }
}
