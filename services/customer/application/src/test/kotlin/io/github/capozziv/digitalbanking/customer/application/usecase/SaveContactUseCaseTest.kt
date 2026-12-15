package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactLimitReachedException
import io.github.capozziv.digitalbanking.customer.application.InvalidContactRecipientException
import io.github.capozziv.digitalbanking.customer.application.fake.DirectTransactionRunner
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryContactRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryCustomerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.MutableClock
import io.github.capozziv.digitalbanking.customer.application.fake.RecordingEventOutbox
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import io.github.capozziv.digitalbanking.security.Caller
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class SaveContactUseCaseTest {
    private val customers = InMemoryCustomerRepository()
    private val contacts = InMemoryContactRepository(customers)
    private val owners = InMemoryAccountOwnerRepository()
    private val tx = DirectTransactionRunner()
    private val clock = MutableClock(Instant.parse("2026-12-01T10:00:00Z"))
    private val register = RegisterCustomerUseCase(customers, RecordingEventOutbox(), tx, clock)
    private val save = SaveContactUseCase(customers, contacts, owners, tx, clock)
    private var phoneSeed = 10000000

    private val me = customer("Me")

    private fun customer(name: String = "Someone"): UUID {
        val id = UUID.randomUUID()
        register.execute(
            RegisterCustomerCommand(name, "$id@example.test", PhoneNumber("+55119${phoneSeed++}")),
            Caller.Customer(id),
        )
        return id
    }

    private fun withOpenAccount(name: String = "Someone"): UUID = customer(name).also { owners.recordOpened(UUID.randomUUID(), it) }

    @Test
    fun `saves the recipient with the trimmed name`() {
        val ana = withOpenAccount("Ana")

        val result = save.execute(Caller.Customer(me), ana, "  Aninha ")
        val saved = result.view.contact

        assertThat(saved.name).isEqualTo(ContactName("Aninha"))
        assertThat(saved.ownerCustomerId).isEqualTo(me)
        assertThat(saved.recipientCustomerId).isEqualTo(ana)
        assertThat(saved.createdAt).isEqualTo(clock.instant())
        assertThat(contacts.findById(saved.id)).isEqualTo(saved)
        assertThat(result.created).isTrue()
        assertThat(result.view.recipientName).isEqualTo("Ana")
        assertThat(result.view.recipientPhone).isEqualTo(customers.findById(ana)!!.phone)
    }

    @Test
    fun `saving locks the owner and the recipient rows in id order`() {
        val ana = withOpenAccount()
        customers.lockedIds.clear()

        save.execute(Caller.Customer(me), ana, "Ana")

        // The owner lock keeps the limit under concurrent saves; the recipient lock keeps the save apart from the closing
        // of the recipient's last account. Id order avoids a deadlock between A saving B and B saving A.
        assertThat(customers.lockedIds).containsExactly(*listOf(me, ana).sorted().toTypedArray())
    }

    @Test
    fun `saving a recipient that is not a customer is refused as without an open account`() {
        assertThatThrownBy { save.execute(Caller.Customer(me), UUID.randomUUID(), "Nobody") }
            .isInstanceOf(InvalidContactRecipientException::class.java)
            .hasFieldOrPropertyWithValue("reason", "no_open_account")
    }

    @Test
    fun `saving the same recipient twice returns the existing contact without renaming it`() {
        val ana = withOpenAccount()
        val first = save.execute(Caller.Customer(me), ana, "Ana").view.contact

        val result = save.execute(Caller.Customer(me), ana, "Another name")
        val second = result.view.contact

        assertThat(result.created).isFalse()
        assertThat(second.id).isEqualTo(first.id)
        assertThat(second.name).isEqualTo(ContactName("Ana"))
        assertThat(contacts.countByOwner(me)).isEqualTo(1)
    }

    @Test
    fun `losing a race against another save of the same recipient returns the winner`() {
        val ana = withOpenAccount()
        val winner = Contact(UUID.randomUUID(), me, ana, ContactName("Winner"), clock.instant(), clock.instant())
        contacts.raceWith = winner

        val result = save.execute(Caller.Customer(me), ana, "Loser")

        assertThat(result.view.contact).isEqualTo(winner)
        assertThat(result.created).isFalse()
        assertThat(contacts.countByOwner(me)).isEqualTo(1)
    }

    @Test
    fun `saving oneself is refused`() {
        owners.recordOpened(UUID.randomUUID(), me)

        assertThatThrownBy { save.execute(Caller.Customer(me), me, "Me") }
            .isInstanceOf(InvalidContactRecipientException::class.java)
            .hasFieldOrPropertyWithValue("reason", "self")
    }

    @Test
    fun `a recipient without an open account is refused`() {
        val noAccount = customer()
        val closedAccount = UUID.randomUUID()
        val closed = customer().also { owners.recordOpened(closedAccount, it) }
        owners.recordClosed(closedAccount, clock.instant())

        listOf(noAccount, closed).forEach { recipient ->
            assertThatThrownBy { save.execute(Caller.Customer(me), recipient, "Nobody") }
                .isInstanceOf(InvalidContactRecipientException::class.java)
                .hasFieldOrPropertyWithValue("reason", "no_open_account")
        }
    }

    @Test
    fun `the hundred and first contact is refused`() {
        repeat(100) { save.execute(Caller.Customer(me), withOpenAccount(), "Contact $it") }

        assertThatThrownBy { save.execute(Caller.Customer(me), withOpenAccount(), "One too many") }
            .isInstanceOf(ContactLimitReachedException::class.java)
        assertThat(contacts.countByOwner(me)).isEqualTo(100)
    }

    @Test
    fun `an existing recipient is returned even when the owner is at the limit`() {
        val first = withOpenAccount()
        val saved = save.execute(Caller.Customer(me), first, "First").view.contact
        repeat(99) { save.execute(Caller.Customer(me), withOpenAccount(), "Contact $it") }

        assertThat(
            save
                .execute(Caller.Customer(me), first, "Again")
                .view.contact.id,
        ).isEqualTo(saved.id)
    }

    @Test
    fun `an invalid name is refused`() {
        val ana = withOpenAccount()

        assertThatThrownBy { save.execute(Caller.Customer(me), ana, "   ") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `a service caller has no customer`() {
        assertThatThrownBy { save.execute(Caller.Service, withOpenAccount(), "Ana") }.isInstanceOf(CallerHasNoCustomerException::class.java)
    }
}
