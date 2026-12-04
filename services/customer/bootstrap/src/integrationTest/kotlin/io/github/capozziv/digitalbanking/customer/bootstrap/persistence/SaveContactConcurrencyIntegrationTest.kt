package io.github.capozziv.digitalbanking.customer.bootstrap.persistence

import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcContactRepository
import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcCustomerRepository
import io.github.capozziv.digitalbanking.customer.adapters.persistence.SpringTransactionRunner
import io.github.capozziv.digitalbanking.customer.application.ContactLimitReachedException
import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.usecase.ConsumeAccountEventUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.SaveContactUseCase
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.security.Caller
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Clock
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Concurrent saves of contacts on the real database: the owner lock keeps the limit, the unique pair keeps one contact,
 * and the recipient lock keeps a save and the closing of the recipient's last account apart.
 */
class SaveContactConcurrencyIntegrationTest : CustomerIntegrationTest() {
    @Autowired
    private lateinit var customers: JdbcCustomerRepository

    @Autowired
    private lateinit var contacts: JdbcContactRepository

    @Autowired
    private lateinit var accountOwners: JdbcAccountOwnerRepository

    @Autowired
    private lateinit var tx: SpringTransactionRunner

    private val save by lazy { SaveContactUseCase(customers, contacts, accountOwners, tx, Clock.systemUTC()) }

    private fun withOpenAccount(): UUID = insertCustomer().also { accountOwners.recordOpened(UUID.randomUUID(), it) }

    /** Runs both saves at the same time, released together by a latch. */
    private fun concurrently(vararg saves: () -> Contact): List<Result<Contact>> {
        val start = CountDownLatch(1)
        return Executors.newFixedThreadPool(saves.size).use { executor ->
            val futures = saves.map { saveIt -> executor.submit<Result<Contact>> { start.await().let { runCatching(saveIt) } } }
            start.countDown()
            futures.map { it.get(30, TimeUnit.SECONDS) }
        }
    }

    @Test
    fun `two saves of different recipients for an owner at 99 contacts let exactly one in`() {
        val existingRecipients = List(SaveContactUseCase.MAX_CONTACTS - 1) { insertCustomer() }
        repeat(ROUNDS) { round ->
            val owner = insertCustomer()
            existingRecipients.forEach {
                contacts.insert(Contact(UUID.randomUUID(), owner, it, ContactName("Old"), Instant.now(), Instant.now()))
            }
            val first = withOpenAccount()
            val second = withOpenAccount()

            val results =
                concurrently(
                    { save.execute(Caller.Customer(owner), first, "First").view.contact },
                    { save.execute(Caller.Customer(owner), second, "Second").view.contact },
                )

            assertThat(results.count { it.isSuccess }).describedAs("round $round: $results").isEqualTo(1)
            assertThat(results.mapNotNull { it.exceptionOrNull() })
                .describedAs("round $round")
                .singleElement()
                .isInstanceOf(ContactLimitReachedException::class.java)
            assertThat(contacts.countByOwner(owner)).describedAs("round $round").isEqualTo(SaveContactUseCase.MAX_CONTACTS)
        }
    }

    @Test
    fun `two saves of the same recipient keep one contact and both return its id`() {
        repeat(ROUNDS) { round ->
            val owner = insertCustomer()
            val recipient = withOpenAccount()

            val results =
                concurrently(
                    { save.execute(Caller.Customer(owner), recipient, "First").view.contact },
                    { save.execute(Caller.Customer(owner), recipient, "Second").view.contact },
                )

            val ids = results.map { it.getOrThrow().id }
            assertThat(ids.toSet()).describedAs("round $round").hasSize(1)
            assertThat(contacts.countByOwner(owner)).describedAs("round $round").isEqualTo(1)
            assertThat(contacts.findByOwnerAndRecipient(owner, recipient)!!.id).isEqualTo(ids.first())
        }
    }

    @Test
    fun `closing the last account of the recipient while the contact is saved never leaves the contact behind`() {
        val owner = insertCustomer()
        val recipient = insertCustomer()
        val account = UUID.randomUUID()
        accountOwners.recordOpened(account, recipient)
        val checked = CountDownLatch(1)
        val closed = CountDownLatch(1)
        // Pauses the save right after it saw the recipient with an open account, until the closing commits. Without the
        // recipient lock the closing runs in that window, finds no contact to delete, and the save then inserts one;
        // with the lock the closing waits for the save, so the pause ends by its timeout and the closing sees the contact.
        val pausingOwners =
            object : AccountOwnerRepository by accountOwners {
                override fun hasOpenAccount(customerId: UUID): Boolean =
                    accountOwners.hasOpenAccount(customerId).also {
                        checked.countDown()
                        closed.await(PAUSE_SECONDS, TimeUnit.SECONDS)
                    }
            }
        val racingSave = SaveContactUseCase(customers, contacts, pausingOwners, tx, Clock.systemUTC())
        val consume = ConsumeAccountEventUseCase(customers, accountOwners, contacts, tx)

        val outcomes =
            Executors.newFixedThreadPool(2).use { executor ->
                val saving =
                    executor.submit<Result<Contact>> {
                        runCatching { racingSave.execute(Caller.Customer(owner), recipient, "Ana").view.contact }
                    }
                val closing =
                    executor.submit<Result<Unit>> {
                        checked.await(30, TimeUnit.SECONDS)
                        runCatching {
                            consume.execute(ReceivedEvent.AccountClosed(UUID.randomUUID(), Instant.now(), account, recipient))
                            closed.countDown()
                        }
                    }
                saving.get(30, TimeUnit.SECONDS) to closing.get(30, TimeUnit.SECONDS)
            }

        assertThat(outcomes.second.isSuccess).describedAs("closing: ${outcomes.second}").isTrue()
        assertThat(accountOwners.hasOpenAccount(recipient)).isFalse()
        assertThat(contacts.findByOwnerAndRecipient(owner, recipient)).describedAs("save: ${outcomes.first}").isNull()
    }

    private companion object {
        const val ROUNDS = 5
        const val PAUSE_SECONDS = 2L
    }
}
