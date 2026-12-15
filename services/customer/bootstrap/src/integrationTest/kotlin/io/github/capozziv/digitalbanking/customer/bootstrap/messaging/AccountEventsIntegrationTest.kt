package io.github.capozziv.digitalbanking.customer.bootstrap.messaging

import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcContactRepository
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.testing.localstack.LocalStackTestSupport
import io.micrometer.core.instrument.MeterRegistry
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility
import org.awaitility.core.ConditionTimeoutException
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import org.testcontainers.localstack.LocalStackContainer
import org.testcontainers.utility.MountableFile
import software.amazon.awssdk.services.sns.SnsClient
import software.amazon.awssdk.services.sqs.SqsClient
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName
import software.amazon.awssdk.services.sqs.model.QueueAttributeName
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import software.amazon.awssdk.services.sns.model.MessageAttributeValue as SnsAttribute

/**
 * Consumption of the account events against LocalStack, with the topics of accounts and transfers and the queues of
 * the local init script (06-customer-queues.sh): events are published to `accounts-events.fifo` as the outbox relay
 * does, and the subscription filter lets only AccountOpened and AccountClosed through. The script runs with 2 receives
 * and a visibility timeout of 1 s, so a message that keeps failing reaches the DLQ in seconds.
 *
 * Tracing is on, so the consumer span of a message is read from an in-memory exporter. The queues are shared by the
 * tests of the class, so each test compares the DLQ with its depth when it started.
 */
@TestPropertySource(
    properties = [
        "spring.cloud.aws.sqs.listener.auto-startup=true",
        // The DLQ gauge shows what the last refresh read, so the DLQ test needs frequent refreshes.
        "customer.dlq-metrics.refresh-interval=200ms",
        "management.tracing.sampling.probability=1.0",
        "digitalbanking.observability.otlp-endpoint=http://127.0.0.1:1",
    ],
)
@AutoConfigureTracing
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ExtendWith(OutputCaptureExtension::class)
@Import(AccountEventsIntegrationTest.SpanCapture::class)
class AccountEventsIntegrationTest : CustomerIntegrationTest() {
    @Autowired
    private lateinit var accountOwners: JdbcAccountOwnerRepository

    @Autowired
    private lateinit var contacts: JdbcContactRepository

    @Autowired
    private lateinit var meterRegistry: MeterRegistry

    @Autowired
    private lateinit var spans: InMemorySpanExporter

    private var dlqAtStart = 0

    @BeforeEach
    fun recordDlqDepth() {
        dlqAtStart = visibleMessages(ACCOUNTS_DLQ)
    }

    /**
     * A contact of [owner] (a new customer) for [recipient], written straight to the repository. Its instants are in whole
     * microseconds, as the clock bean ticks: PostgreSQL keeps no more, and on Linux `Instant.now()` carries nanoseconds,
     * so the contact read back would not equal this one.
     */
    private fun contactFor(recipient: UUID): Contact {
        val now = Instant.now().truncatedTo(ChronoUnit.MICROS)
        return Contact(UUID.randomUUID(), insertCustomer(), recipient, ContactName("Contact"), now, now).also(contacts::insert)
    }

    @Test
    fun `an account opened published on the accounts topic records its owner, once however often it arrives`() {
        val ana = insertCustomer()
        val account = UUID.randomUUID()
        val eventId = UUID.randomUUID()
        val body = accountOpened(eventId, account, ana)

        // Each publish has its own deduplication id, so SQS delivers all three: the redelivery after a lost ack.
        repeat(3) { publish(account, "AccountOpened", body) }

        await { accountOwners.ownerOf(account) == ana }
        awaitEmpty(ACCOUNTS_QUEUE)
        assertThat(ownerRows(account)).isEqualTo(1)
        assertThat(accountOwners.hasOpenAccount(ana)).isTrue()
        assertThat(visibleMessages(ACCOUNTS_DLQ)).isEqualTo(dlqAtStart)
    }

    @Test
    fun `an account closed deletes the contacts that point to its owner, who has no other open account`() {
        val ana = insertCustomer()
        val account = UUID.randomUUID()
        publish(account, "AccountOpened", accountOpened(UUID.randomUUID(), account, ana))
        await { accountOwners.hasOpenAccount(ana) }
        val first = contactFor(ana)
        val second = contactFor(ana)
        val other = contactFor(insertCustomer())

        publish(account, "AccountClosed", accountClosed(UUID.randomUUID(), account, ana))

        await { contacts.findById(first.id) == null && contacts.findById(second.id) == null }
        assertThat(accountOwners.hasOpenAccount(ana)).isFalse()
        assertThat(contacts.findById(other.id)).isEqualTo(other)
    }

    @Test
    fun `an account closed after the owner opened another one keeps the contacts`() {
        val ana = insertCustomer()
        val (oldAccount, newAccount) = UUID.randomUUID() to UUID.randomUUID()
        publish(oldAccount, "AccountOpened", accountOpened(UUID.randomUUID(), oldAccount, ana))
        await { accountOwners.ownerOf(oldAccount) == ana }
        val contact = contactFor(ana)
        // The new account arrives before the closing of the old one: different accounts, so different message groups.
        publish(newAccount, "AccountOpened", accountOpened(UUID.randomUUID(), newAccount, ana))
        await { accountOwners.ownerOf(newAccount) == ana }

        publish(oldAccount, "AccountClosed", accountClosed(UUID.randomUUID(), oldAccount, ana))

        await { closedRows(oldAccount) == 1 }
        awaitEmpty(ACCOUNTS_QUEUE)
        assertThat(accountOwners.hasOpenAccount(ana)).isTrue()
        assertThat(contacts.findById(contact.id)).isEqualTo(contact)
    }

    @Test
    fun `an account closed of an unknown account comes back until the DLQ and deletes nothing`(output: CapturedOutput) {
        val ana = insertCustomer()
        val contact = contactFor(ana)
        val account = UUID.randomUUID()

        publish(account, "AccountClosed", accountClosed(UUID.randomUUID(), account, ana))

        await { output.out.contains("the owner of account $account is not known") }
        await(Duration.ofSeconds(60)) { visibleMessages(ACCOUNTS_DLQ) == dlqAtStart + 1 }
        awaitEmpty(ACCOUNTS_QUEUE)
        assertThat(contacts.findById(contact.id)).isEqualTo(contact)
        assertThat(ownerRows(account)).isZero()
    }

    @Test
    fun `other account events are filtered out by the subscription and never reach the queue`() {
        val group = UUID.randomUUID()
        val ana = insertCustomer()
        // Unreadable on purpose: had it reached the queue, it would fail until the DLQ, ahead of the next one of its group.
        publish(group, "LedgerEntryRecorded", "not an envelope")
        publish(group, "AccountOpened", accountOpened(UUID.randomUUID(), group, ana))

        await { accountOwners.ownerOf(group) == ana }
        assertThat(visibleMessages(ACCOUNTS_DLQ)).isEqualTo(dlqAtStart)
        // It was published: the inspection queue of the topic, which has no filter, got it.
        assertThat(inspectionGroupsWith("not an envelope")).contains(group.toString())
    }

    @Test
    fun `a malformed envelope goes to the DLQ and the DLQ gauge rises`() {
        sqs.sendMessage {
            it
                .queueUrl(queueUrl(ACCOUNTS_QUEUE))
                .messageGroupId("broken-${UUID.randomUUID()}")
                .messageDeduplicationId(UUID.randomUUID().toString())
                .messageBody("""{"eventId":"not-a-uuid","eventType":"AccountOpened"}""")
        }

        await(Duration.ofSeconds(60)) { visibleMessages(ACCOUNTS_DLQ) == dlqAtStart + 1 }
        await { dlqGauge(ACCOUNTS_DLQ) == (dlqAtStart + 1).toDouble() }
        assertThat(dlqGauge(TRANSFERS_DLQ)).isNotNaN()
    }

    @Test
    fun `an event is consumed in a span of the trace of its traceparent, with its correlation id in the log`(output: CapturedOutput) {
        val ana = insertCustomer()
        val account = UUID.randomUUID()
        val eventId = UUID.randomUUID()

        publish(
            account,
            "AccountOpened",
            accountOpened(eventId, account, ana),
            traceParent = "00-$PRODUCER_TRACE_ID-$PRODUCER_SPAN_ID-01",
            deduplicationId = eventId,
        )

        await { accountOwners.ownerOf(account) == ana }
        val span =
            Awaitility.await().atMost(Duration.ofSeconds(30)).until({
                spans.finishedSpanItems.firstOrNull { span ->
                    span.kind == SpanKind.CONSUMER &&
                        span.attributes.asMap().any { it.key.key == "event.id" && it.value == eventId.toString() }
                }
            }) { it != null }!!
        assertThat(span.name).isEqualTo("$ACCOUNTS_QUEUE process")
        assertThat(span.traceId).isEqualTo(PRODUCER_TRACE_ID)
        assertThat(span.parentSpanId).isEqualTo(PRODUCER_SPAN_ID)
        assertThat(span.attributes.asMap().mapKeys { it.key.key }).containsEntry("correlation.id", CORRELATION_ID)
        await { output.out.lines().any { it.contains("$eventId processed") } }
        val line = output.out.lines().first { it.contains("$eventId processed") }
        // The envelope carries another id, so only the message attribute can put this one in the log.
        assertThat(line).contains("\"correlationId\":\"$CORRELATION_ID\"").doesNotContain(ENVELOPE_CORRELATION_ID)
    }

    /**
     * As the outbox relay publishes: the account is the message group, the type and the ids go as attributes, and the
     * event id is the deduplication id (a new one by default, so a repeated body is delivered again).
     */
    private fun publish(
        group: UUID,
        eventType: String,
        body: String,
        traceParent: String? = null,
        deduplicationId: UUID = UUID.randomUUID(),
    ) {
        val attributes =
            mapOf("eventType" to eventType, "correlationId" to CORRELATION_ID)
                .plus(listOfNotNull(traceParent?.let { "traceparent" to it }))
                .mapValues { (_, value) ->
                    SnsAttribute
                        .builder()
                        .dataType("String")
                        .stringValue(value)
                        .build()
                }
        sns.publish {
            it
                .topicArn(topicArn)
                .messageGroupId(group.toString())
                .messageDeduplicationId(deduplicationId.toString())
                .message(body)
                .messageAttributes(attributes)
        }
    }

    private fun accountOpened(
        eventId: UUID,
        account: UUID,
        customer: UUID,
    ) = envelope(eventId, "AccountOpened", account, """{"accountId":"$account","customerId":"$customer","type":"FREE"}""")

    private fun accountClosed(
        eventId: UUID,
        account: UUID,
        customer: UUID,
    ) = envelope(
        eventId,
        "AccountClosed",
        account,
        """{"accountId":"$account","customerId":"$customer","occurredAt":"${Instant.now()}"}""",
    )

    private fun envelope(
        eventId: UUID,
        eventType: String,
        aggregate: UUID,
        payload: String,
    ) = """{"eventId":"$eventId","eventType":"$eventType","eventVersion":1,"occurredAt":"${Instant.now()}",""" +
        """"aggregateId":"$aggregate","correlationId":"$ENVELOPE_CORRELATION_ID","payload":$payload}"""

    private fun ownerRows(account: UUID): Int =
        ownerJdbc
            .sql("select count(*) from account_owner where account_id = :id")
            .param("id", account)
            .query(Int::class.java)
            .single()

    private fun closedRows(account: UUID): Int =
        ownerJdbc
            .sql("select count(*) from account_owner where account_id = :id and closed_at is not null")
            .param("id", account)
            .query(Int::class.java)
            .single()

    /** Message groups of the inspection queue whose body contains [text] (received and left visible). */
    private fun inspectionGroupsWith(text: String): List<String> {
        val found = mutableListOf<String>()
        await {
            sqs
                .receiveMessage {
                    it
                        .queueUrl(queueUrl(INSPECTION_QUEUE))
                        .maxNumberOfMessages(10)
                        .visibilityTimeout(0)
                        .messageSystemAttributeNames(MessageSystemAttributeName.MESSAGE_GROUP_ID)
                }.messages()
                .filter { it.body().contains(text) }
                .forEach { found += it.attributes().getValue(MessageSystemAttributeName.MESSAGE_GROUP_ID) }
            found.isNotEmpty()
        }
        return found
    }

    private fun dlqGauge(queue: String): Double =
        meterRegistry
            .get("customer.dlq.messages")
            .tag("queue", queue)
            .gauge()
            .value()

    private fun visibleMessages(queue: String): Int = attribute(queue, QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES)

    private fun notVisibleMessages(queue: String): Int = attribute(queue, QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES_NOT_VISIBLE)

    private fun attribute(
        queue: String,
        name: QueueAttributeName,
    ): Int =
        sqs
            .getQueueAttributes { it.queueUrl(queueUrl(queue)).attributeNames(name) }
            .attributes()
            .getValue(name)
            .toInt()

    private fun awaitEmpty(queue: String) = await { visibleMessages(queue) == 0 && notVisibleMessages(queue) == 0 }

    private fun await(
        timeout: Duration = Duration.ofSeconds(30),
        condition: () -> Boolean,
    ) {
        Awaitility
            .await()
            .atMost(timeout)
            .pollInterval(Duration.ofMillis(100))
            .until(condition)
    }

    @TestConfiguration(proxyBeanMethods = false)
    class SpanCapture {
        @Bean
        fun inMemorySpanExporter(): InMemorySpanExporter = InMemorySpanExporter.create()
    }

    companion object {
        private const val ACCOUNTS_QUEUE = "customer-accounts.fifo"
        private const val ACCOUNTS_DLQ = "customer-accounts-dlq.fifo"
        private const val TRANSFERS_DLQ = "customer-transfers-dlq.fifo"
        private const val INSPECTION_QUEUE = "accounts-events-inspection.fifo"
        private const val CORRELATION_ID = "customer-consumption"
        private const val ENVELOPE_CORRELATION_ID = "envelope-correlation"
        private const val PRODUCER_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736"
        private const val PRODUCER_SPAN_ID = "00f067aa0ba902b7"

        /** The local scripts this test needs: the two topics and the queues of this service. */
        private val SCRIPTS = listOf("01-accounts-topic.sh", "02-transfers-topic.sh", "06-customer-queues.sh")
        private val mapper = JsonMapper.builder().build()

        private lateinit var localStack: LocalStackContainer
        private lateinit var sqs: SqsClient
        private lateinit var sns: SnsClient
        private lateinit var topicArn: String

        private fun queueUrl(queue: String): String = sqs.getQueueUrl { it.queueName(queue) }.queueUrl()

        /** Started here, not in a static initializer, so a missing token skips the class (or fails it on CI). */
        @JvmStatic
        @BeforeAll
        fun startLocalStack() {
            val initDir = Path.of(System.getProperty("customer.localstack.init-dir"))
            localStack =
                LocalStackTestSupport
                    .container(listOf("sns", "sqs"))
                    .withEnv("CUSTOMER_MAX_RECEIVE_COUNT", "2")
                    .withEnv("CUSTOMER_VISIBILITY_TIMEOUT_SECONDS", "1")
            // Only these scripts: mounting the whole folder breaks whenever another service adds one that needs a
            // LocalStack service or resource this test does not start.
            SCRIPTS.map(initDir::resolve).forEach { script ->
                localStack.withCopyFileToContainer(
                    MountableFile.forHostPath(script, 0b111_101_101),
                    "/etc/localstack/init/ready.d/${script.fileName}",
                )
            }
            localStack.start()
            awaitInitScripts()
            sqs = LocalStackTestSupport.sqsClient(localStack)
            sns = LocalStackTestSupport.snsClient(localStack)
            topicArn = "arn:aws:sns:${localStack.region}:000000000000:accounts-events.fifo"
        }

        @JvmStatic
        @AfterAll
        fun stopLocalStack() {
            if (::sqs.isInitialized) sqs.close()
            if (::sns.isInitialized) sns.close()
            if (::localStack.isInitialized) localStack.stop()
        }

        /** The listener resolves the queue URLs on startup, so the scripts have run before the context starts. */
        @JvmStatic
        @DynamicPropertySource
        fun awsProperties(registry: DynamicPropertyRegistry) {
            registry.add("customer.aws.endpoint") { localStack.endpoint.toString() }
            registry.add("customer.aws.region") { localStack.region }
            registry.add("spring.cloud.aws.sqs.endpoint") { localStack.endpoint.toString() }
        }

        /** Waits for the ready.d scripts and fails if any did not succeed. */
        private fun awaitInitScripts() {
            val http = HttpClient.newHttpClient()
            val request = HttpRequest.newBuilder(URI.create("${localStack.endpoint}/_localstack/init/ready")).build()

            fun status() = mapper.readTree(http.send(request, HttpResponse.BodyHandlers.ofString()).body())
            try {
                Awaitility.await().atMost(Duration.ofSeconds(180)).pollInterval(Duration.ofMillis(250)).until {
                    status().get("completed").asBoolean()
                }
            } catch (e: ConditionTimeoutException) {
                error("LocalStack init scripts did not complete:\n${localStack.logs}")
            }
            val status = status()
            val scripts = status.get("scripts")
            val states = (0 until scripts.size()).map { scripts.get(it).get("state").asString() }
            check(states.size == SCRIPTS.size && states.all { it == "SUCCESSFUL" }) {
                "LocalStack init scripts did not succeed: $status\n${localStack.logs}"
            }
        }
    }
}
