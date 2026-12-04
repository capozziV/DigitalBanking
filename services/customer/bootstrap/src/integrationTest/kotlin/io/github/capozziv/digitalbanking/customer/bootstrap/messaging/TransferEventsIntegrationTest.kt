package io.github.capozziv.digitalbanking.customer.bootstrap.messaging

import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.adapters.redis.RedisRecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import io.github.capozziv.digitalbanking.testing.localstack.LocalStackTestSupport
import io.github.capozziv.digitalbanking.testing.redis.RedisTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility
import org.awaitility.core.ConditionTimeoutException
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import org.testcontainers.localstack.LocalStackContainer
import org.testcontainers.utility.MountableFile
import software.amazon.awssdk.services.sns.SnsClient
import software.amazon.awssdk.services.sqs.SqsClient
import software.amazon.awssdk.services.sqs.model.QueueAttributeName
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.UUID
import software.amazon.awssdk.services.sns.model.MessageAttributeValue as SnsAttribute

/**
 * Consumption of TransferCompleted against LocalStack and Redis, end to end: events are published to
 * `transfers-events.fifo` and `accounts-events.fifo` as the outbox relays do, and reach the queues of the local init
 * script (06-customer-queues.sh). The script runs with 30 receives and a visibility timeout of 1 s, so a message that
 * fails comes back every second for half a minute before the DLQ.
 */
@TestPropertySource(properties = ["spring.cloud.aws.sqs.listener.auto-startup=true"])
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ExtendWith(OutputCaptureExtension::class)
class TransferEventsIntegrationTest : CustomerIntegrationTest() {
    @Autowired
    private lateinit var accountOwners: JdbcAccountOwnerRepository

    @Autowired
    private lateinit var store: RedisRecentCounterpartStore

    private var dlqAtStart = 0

    @BeforeEach
    fun recordDlqDepth() {
        dlqAtStart = visibleMessages(TRANSFERS_DLQ)
    }

    /** A customer whose account is known: its AccountOpened published and consumed. */
    private fun customerWithAccount(): Pair<UUID, UUID> {
        val customer = insertCustomer()
        val account = UUID.randomUUID()
        openAccount(account, customer)
        return customer to account
    }

    private fun openAccount(
        account: UUID,
        customer: UUID,
    ) {
        publish(
            ACCOUNTS_TOPIC,
            account,
            "AccountOpened",
            envelope("AccountOpened", Instant.now(), """{"accountId":"$account","customerId":"$customer","type":"FREE"}"""),
        )
        await { accountOwners.ownerOf(account) == customer }
    }

    private fun completeTransfer(
        source: UUID,
        destination: UUID,
        at: Instant,
    ) {
        val transfer = UUID.randomUUID()
        publish(
            TRANSFERS_TOPIC,
            transfer,
            "TransferCompleted",
            envelope(
                "TransferCompleted",
                at,
                """{"transferId":"$transfer","sourceAccountId":"$source","destinationAccountId":"$destination","amountCents":1500}""",
            ),
        )
    }

    @Test
    fun `a transfer completed before the destination account is known comes back and is recorded on both customers once it is`(
        output: CapturedOutput,
    ) {
        val (ana, anaAccount) = customerWithAccount()
        val (caio, caioAccount) = customerWithAccount()
        val bia = insertCustomer()
        val biaAccount = UUID.randomUUID()
        val start = Instant.now()
        completeTransfer(anaAccount, caioAccount, start)
        await { store.recent(ana, 20).map { it.customerId } == listOf(caio) }

        completeTransfer(anaAccount, biaAccount, start.plusSeconds(60))
        await { output.out.contains("the owner of account $biaAccount is not known") }
        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(caio)
        openAccount(biaAccount, bia)

        await { store.recent(ana, 20).map { it.customerId } == listOf(bia, caio) }
        assertThat(store.recent(bia, 20).map { it.customerId }).containsExactly(ana)
        assertThat(store.recent(caio, 20).map { it.customerId }).containsExactly(ana)
        awaitEmpty(TRANSFERS_QUEUE)
        assertThat(visibleMessages(TRANSFERS_DLQ)).isEqualTo(dlqAtStart)
    }

    @Test
    fun `a transfer completed while Redis is frozen comes back and is recorded once Redis answers`(output: CapturedOutput) {
        val (ana, anaAccount) = customerWithAccount()
        val (bia, biaAccount) = customerWithAccount()

        RedisTestSupport.pause(redis)
        try {
            completeTransfer(anaAccount, biaAccount, Instant.now())
            await { output.out.contains("the recent counterparts are unavailable") }
        } finally {
            RedisTestSupport.unpause(redis)
        }

        await { store.recent(ana, 20).map { it.customerId } == listOf(bia) }
        assertThat(store.recent(bia, 20).map { it.customerId }).containsExactly(ana)
        awaitEmpty(TRANSFERS_QUEUE)
        assertThat(visibleMessages(TRANSFERS_DLQ)).isEqualTo(dlqAtStart)
    }

    /** As the outbox relays publish: the aggregate is the message group and the event type goes as an attribute. */
    private fun publish(
        topic: String,
        group: UUID,
        eventType: String,
        body: String,
    ) {
        val attributes =
            mapOf("eventType" to eventType, "correlationId" to "customer-transfers").mapValues { (_, value) ->
                SnsAttribute
                    .builder()
                    .dataType("String")
                    .stringValue(value)
                    .build()
            }
        sns.publish {
            it
                .topicArn("arn:aws:sns:${localStack.region}:000000000000:$topic")
                .messageGroupId(group.toString())
                .messageDeduplicationId(UUID.randomUUID().toString())
                .message(body)
                .messageAttributes(attributes)
        }
    }

    private fun envelope(
        eventType: String,
        occurredAt: Instant,
        payload: String,
    ) = """{"eventId":"${UUID.randomUUID()}","eventType":"$eventType","eventVersion":1,"occurredAt":"$occurredAt",""" +
        """"aggregateId":"${UUID.randomUUID()}","correlationId":"customer-transfers","payload":$payload}"""

    private fun visibleMessages(queue: String): Int = attribute(queue, QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES)

    private fun attribute(
        queue: String,
        name: QueueAttributeName,
    ): Int =
        sqs
            .getQueueAttributes { it.queueUrl(sqs.getQueueUrl { q -> q.queueName(queue) }.queueUrl()).attributeNames(name) }
            .attributes()
            .getValue(name)
            .toInt()

    private fun awaitEmpty(queue: String) =
        await {
            visibleMessages(queue) == 0 && attribute(queue, QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES_NOT_VISIBLE) == 0
        }

    private fun await(condition: () -> Boolean) {
        Awaitility
            .await()
            .atMost(Duration.ofSeconds(30))
            .pollInterval(Duration.ofMillis(100))
            .until(condition)
    }

    companion object {
        private const val ACCOUNTS_TOPIC = "accounts-events.fifo"
        private const val TRANSFERS_TOPIC = "transfers-events.fifo"
        private const val TRANSFERS_QUEUE = "customer-transfers.fifo"
        private const val TRANSFERS_DLQ = "customer-transfers-dlq.fifo"

        /** The local scripts this test needs: the two topics and the queues of this service. */
        private val SCRIPTS = listOf("01-accounts-topic.sh", "02-transfers-topic.sh", "06-customer-queues.sh")

        private lateinit var localStack: LocalStackContainer
        private lateinit var sqs: SqsClient
        private lateinit var sns: SnsClient

        /** Started here, not in a static initializer, so a missing token skips the class (or fails it on CI). */
        @JvmStatic
        @BeforeAll
        fun startLocalStack() {
            val initDir = Path.of(System.getProperty("customer.localstack.init-dir"))
            localStack =
                LocalStackTestSupport
                    .container(listOf("sns", "sqs"))
                    .withEnv("CUSTOMER_MAX_RECEIVE_COUNT", "30")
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
            val mapper = JsonMapper.builder().build()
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
