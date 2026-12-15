package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.UnknownAccountOwnerException
import io.github.capozziv.digitalbanking.customer.application.fake.DirectTransactionRunner
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryContactRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryCustomerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.MutableClock
import io.github.capozziv.digitalbanking.customer.application.fake.RecordingEventOutbox
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import io.github.capozziv.digitalbanking.security.Caller
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ConsumeAccountEventUseCaseTest {
    private val customers = InMemoryCustomerRepository()
    private val contacts = InMemoryContactRepository(customers)
    private val owners = InMemoryAccountOwnerRepository()
    private val tx = DirectTransactionRunner()
    private val clock = MutableClock(Instant.parse("2026-12-01T10:00:00Z"))
    private val register = RegisterCustomerUseCase(customers, RecordingEventOutbox(), tx, clock)
    private val save = SaveContactUseCase(customers, contacts, owners, tx, clock)
    private val consume = ConsumeAccountEventUseCase(customers, owners, contacts, tx)
    private var phoneSeed = 30000000

    private fun customer(): UUID {
        val id = UUID.randomUUID()
        register.execute(RegisterCustomerCommand("Someone", "$id@example.test", PhoneNumber("+55119${phoneSeed++}")), Caller.Customer(id))
        return id
    }

    private fun opened(
        account: UUID,
        customer: UUID,
    ) = ReceivedEvent.AccountOpened(UUID.randomUUID(), clock.instant(), account, customer)

    private fun closed(
        account: UUID,
        customer: UUID,
    ) = ReceivedEvent.AccountClosed(UUID.randomUUID(), clock.instant(), account, customer)

    /** A customer with an open account, saved as a contact by [savedBy]; returns the customer and the account. */
    private fun contactOf(vararg savedBy: UUID): Pair<UUID, UUID> {
        val customer = customer()
        val account = UUID.randomUUID()
        consume.execute(opened(account, customer))
        savedBy.forEach { save.execute(Caller.Customer(it), customer, "Contact") }
        return customer to account
    }

    @Test
    fun `an opened account records its owner`() {
        val ana = customer()
        val account = UUID.randomUUID()

        assertThat(consume.execute(opened(account, ana))).isEqualTo(ConsumeOutcome.PROCESSED)

        assertThat(owners.ownerOf(account)).isEqualTo(ana)
        assertThat(owners.hasOpenAccount(ana)).isTrue()
    }

    @Test
    fun `the same opened account delivered twice keeps one owner`() {
        val ana = customer()
        val account = UUID.randomUUID()
        val event = opened(account, ana)

        consume.execute(event)
        consume.execute(event)

        assertThat(owners.ownerOf(account)).isEqualTo(ana)
        assertThat(owners.hasOpenAccount(ana)).isTrue()
    }

    @Test
    fun `closing the only open account deletes the contacts that point to its owner and keeps the others`() {
        val (me, other) = customer() to customer()
        val (ana, anaAccount) = contactOf(me, other)
        val (bia, _) = contactOf(me)

        consume.execute(closed(anaAccount, ana))

        assertThat(owners.hasOpenAccount(ana)).isFalse()
        assertThat(contacts.listViewsByOwner(me).map { it.contact.recipientCustomerId }).containsExactly(bia)
        assertThat(contacts.countByOwner(other)).isZero()
    }

    @Test
    fun `closing an account keeps the contacts when the owner already opened another one`() {
        val me = customer()
        val (ana, oldAccount) = contactOf(me)
        consume.execute(opened(UUID.randomUUID(), ana))

        consume.execute(closed(oldAccount, ana))

        assertThat(owners.hasOpenAccount(ana)).isTrue()
        assertThat(contacts.countByOwner(me)).isEqualTo(1)
    }

    @Test
    fun `the same closed account delivered twice deletes once and changes nothing more`() {
        val me = customer()
        val (ana, account) = contactOf(me)
        val event = closed(account, ana)

        consume.execute(event)
        consume.execute(event)

        assertThat(owners.hasOpenAccount(ana)).isFalse()
        assertThat(contacts.countByOwner(me)).isZero()
    }

    @Test
    fun `closing an unknown account fails so the message comes back, and deletes nothing`() {
        val me = customer()
        val (ana, _) = contactOf(me)
        val unknown = UUID.randomUUID()

        assertThatThrownBy { consume.execute(closed(unknown, ana)) }
            .isInstanceOf(UnknownAccountOwnerException::class.java)
            .hasMessageContaining(unknown.toString())
        assertThat(contacts.countByOwner(me)).isEqualTo(1)
    }

    @Test
    fun `each account event runs in one transaction holding the lock of its customer`() {
        val ana = customer()
        val account = UUID.randomUUID()
        val (transactions, locks) = tx.transactions to customers.locks

        consume.execute(opened(account, ana))
        consume.execute(closed(account, ana))

        assertThat(tx.transactions - transactions).isEqualTo(2)
        assertThat(customers.locks - locks).isEqualTo(2)
    }

    @Test
    fun `other events are ignored`() {
        val ignored = ReceivedEvent.Ignored(UUID.randomUUID(), clock.instant(), "LedgerEntryRecorded")
        val transfer =
            ReceivedEvent.TransferCompleted(
                UUID.randomUUID(),
                clock.instant(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
            )
        val transactions = tx.transactions

        assertThat(consume.execute(ignored)).isEqualTo(ConsumeOutcome.IGNORED)
        assertThat(consume.execute(transfer)).isEqualTo(ConsumeOutcome.IGNORED)
        assertThat(tx.transactions).isEqualTo(transactions)
    }
}
