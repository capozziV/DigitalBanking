package io.github.capozziv.digitalbanking.customer.adapters.messaging

import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.CustomerRepository
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.customer.application.usecase.ConsumeAccountEventUseCase
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import sh.stubborn.contract.stubrunner.StubsMode
import sh.stubborn.contract.stubrunner.junit.StubRunnerExtension
import sh.stubborn.contract.verifier.converter.YamlContract
import sh.stubborn.contract.verifier.messaging.MessageVerifierSender
import java.time.Instant
import java.util.UUID

/**
 * Consumer side of the message contracts of accounts and transfers: the Stub Runner triggers each contract, and its
 * message (the outbox envelope, as the relay publishes it) goes straight to the handler of CustomerEventListener for
 * the topic it was sent to, with no SQS. TransferCompleted goes to the reader (its consumption is in the suggestions).
 */
class EventContractsTest {
    private val opened = mutableMapOf<UUID, UUID>()
    private val closed = mutableMapOf<UUID, Instant>()
    private val deletedRecipients = mutableListOf<UUID>()

    private val useCase =
        ConsumeAccountEventUseCase(
            object : CustomerRepository by unused() {
                override fun lockById(id: UUID) = null
            },
            object : AccountOwnerRepository {
                override fun recordOpened(
                    accountId: UUID,
                    customerId: UUID,
                ) {
                    opened.putIfAbsent(accountId, customerId)
                }

                override fun recordClosed(
                    accountId: UUID,
                    at: Instant,
                ): UUID? = opened[accountId]?.also { closed.putIfAbsent(accountId, at) }

                override fun ownerOf(accountId: UUID) = opened[accountId]

                override fun hasOpenAccount(customerId: UUID) = opened.any { (account, owner) -> owner == customerId && account !in closed }
            },
            object : ContactRepository by unused() {
                override fun deleteByRecipient(recipient: UUID): Int {
                    deletedRecipients += recipient
                    return 0
                }
            },
            object : TransactionRunner {
                override fun <T> inTransaction(block: () -> T): T = block()

                override fun <T> inReadOnlyTransaction(block: () -> T): T = block()
            },
        )

    private val reader = EventEnvelopeReader()
    private val listener = CustomerEventListener(reader, useCase)

    @BeforeEach
    fun routeMessagesToTheListener() {
        sender.listener = listener
        sender.reader = reader
        sender.read.clear()
    }

    @AfterEach
    fun stopRouting() {
        sender.listener = null
        sender.reader = null
    }

    @Test
    fun `account opened records the owner of the account`() {
        assertThat(stubs.trigger("accountOpened")).isTrue()

        assertThat(opened).isEqualTo(mapOf(ACCOUNT to OWNER))
    }

    @Test
    fun `account closed marks the account with the instant of the envelope and deletes the contacts of its owner`() {
        opened[ACCOUNT] = OWNER

        assertThat(stubs.trigger("accountClosed")).isTrue()

        assertThat(closed).isEqualTo(mapOf(ACCOUNT to Instant.parse("2026-11-18T12:20:00.000001Z")))
        assertThat(deletedRecipients).containsExactly(OWNER)
    }

    @Test
    fun `transfer completed is read with both accounts and the instant of the envelope`() {
        assertThat(stubs.trigger("transferCompleted")).isTrue()

        assertThat(sender.read).containsExactly(
            ReceivedEvent.TransferCompleted(
                eventId = UUID.fromString("0198a1b2-0000-7000-8000-0000000e2001"),
                occurredAt = Instant.parse("2026-11-18T12:00:00.000001Z"),
                transferId = UUID.fromString("0198a1b2-0000-7000-8000-00000000f001"),
                sourceAccountId = ACCOUNT,
                destinationAccountId = UUID.fromString("0198a1b2-0000-7000-8000-000000000002"),
            ),
        )
    }

    /** Delivers each message to the handler of the queue subscribed to the topic it was sent to. */
    class ListenerSender : MessageVerifierSender<Any> {
        @Volatile
        var listener: CustomerEventListener? = null

        @Volatile
        var reader: EventEnvelopeReader? = null

        val read = mutableListOf<ReceivedEvent>()

        override fun send(
            message: Any,
            destination: String,
            contract: YamlContract?,
        ) = deliver(message, destination)

        override fun <T : Any?> send(
            payload: T,
            headers: Map<String, Any>?,
            destination: String,
            contract: YamlContract?,
        ) = deliver(payload, destination)

        private fun deliver(
            payload: Any?,
            destination: String,
        ) {
            when (destination) {
                ACCOUNTS_TOPIC -> checkNotNull(listener) { "no listener to deliver to" }.onAccountEvent(payload as String)
                TRANSFERS_TOPIC -> read += checkNotNull(reader) { "no reader to deliver to" }.read(payload as String)
                else -> error("customer does not subscribe to $destination")
            }
        }
    }

    companion object {
        private const val ACCOUNTS_TOPIC = "accounts-events.fifo"
        private const val TRANSFERS_TOPIC = "transfers-events.fifo"
        private val ACCOUNT: UUID = UUID.fromString("0198a1b2-0000-7000-8000-000000000001")
        private val OWNER: UUID = UUID.fromString("0198a1b2-0000-7000-8000-0000000000c1")

        private val sender = ListenerSender()

        /** A port no test of this class reaches: any call fails. */
        private inline fun <reified T : Any> unused(): T =
            java.lang.reflect.Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
                error("${T::class.simpleName}.${method.name} is not used")
            } as T

        @JvmField
        @RegisterExtension
        val stubs: StubRunnerExtension =
            StubRunnerExtension()
                .stubsMode(StubsMode.CLASSPATH)
                .messageVerifierSender(sender)
                .downloadStubs(
                    "io.github.capozziv.digitalbanking.accounts:bootstrap",
                    "io.github.capozziv.digitalbanking.transfers:bootstrap",
                )
    }
}
