package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.fake.DirectTransactionRunner
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryContactRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryCustomerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.MutableClock
import io.github.capozziv.digitalbanking.customer.application.fake.RecordingEventOutbox
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import io.github.capozziv.digitalbanking.security.Caller
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ManageContactsUseCaseTest {
    private val customers = InMemoryCustomerRepository()
    private val contacts = InMemoryContactRepository(customers)
    private val owners = InMemoryAccountOwnerRepository()
    private val tx = DirectTransactionRunner()
    private val clock = MutableClock(Instant.parse("2026-12-01T10:00:00Z"))
    private val register = RegisterCustomerUseCase(customers, RecordingEventOutbox(), tx, clock)
    private val save = SaveContactUseCase(customers, contacts, owners, tx, clock)
    private val list = ListContactsUseCase(contacts, tx)
    private val rename = RenameContactUseCase(contacts, tx, clock)
    private val delete = DeleteContactUseCase(contacts, tx)
    private var phoneSeed = 20000000

    private val me = customer("Me")
    private val other = customer("Other")

    private fun customer(name: String): UUID {
        val id = UUID.randomUUID()
        register.execute(RegisterCustomerCommand(name, "$id@example.test", PhoneNumber("+55119${phoneSeed++}")), Caller.Customer(id))
        owners.recordOpened(UUID.randomUUID(), id)
        return id
    }

    @Test
    fun `lists the contacts of the caller ordered by name ignoring case with the current recipient data`() {
        val ana = customer("Ana Souza")
        val bia = customer("Bia Lima")
        save.execute(Caller.Customer(me), bia, "bruno")
        save.execute(Caller.Customer(me), ana, "Zeca")
        save.execute(Caller.Customer(other), ana, "Not mine")
        val newPhone = PhoneNumber("+5521988776655")
        customers.update(customers.findById(ana)!!.copy(phone = newPhone))

        val views = list.execute(Caller.Customer(me))

        assertThat(views.map { it.contact.name.value }).containsExactly("bruno", "Zeca")
        assertThat(views.map { it.recipientName }).containsExactly("Bia Lima", "Ana Souza")
        assertThat(views.last().recipientPhone).isEqualTo(newPhone)
    }

    @Test
    fun `listing needs a customer caller`() {
        assertThatThrownBy { list.execute(Caller.Service) }.isInstanceOf(CallerHasNoCustomerException::class.java)
    }

    @Test
    fun `renames an own contact and keeps the recipient`() {
        val saved = save.execute(Caller.Customer(me), other, "Old").view.contact
        clock.advance(60)

        val view = rename.execute(Caller.Customer(me), saved.id, " New ")
        val renamed = view.contact

        assertThat(view.recipientName).isEqualTo("Other")
        assertThat(renamed.name).isEqualTo(ContactName("New"))
        assertThat(renamed.updatedAt).isEqualTo(clock.instant())
        assertThat(renamed.createdAt).isEqualTo(saved.createdAt)
        assertThat(contacts.findById(saved.id)).isEqualTo(renamed)
    }

    @Test
    fun `renaming a contact of another owner or an unknown one is not found and changes nothing`() {
        val saved = save.execute(Caller.Customer(me), other, "Mine").view.contact

        assertThatThrownBy { rename.execute(Caller.Customer(other), saved.id, "Stolen") }.isInstanceOf(ContactNotFoundException::class.java)
        assertThatThrownBy {
            rename.execute(
                Caller.Customer(me),
                UUID.randomUUID(),
                "x",
            )
        }.isInstanceOf(ContactNotFoundException::class.java)
        assertThat(contacts.findById(saved.id)!!.name).isEqualTo(ContactName("Mine"))
    }

    @Test
    fun `renaming a contact of another owner with an invalid name is not found rather than a bad name`() {
        val saved = save.execute(Caller.Customer(me), other, "Mine").view.contact

        assertThatThrownBy { rename.execute(Caller.Customer(other), saved.id, "   ") }.isInstanceOf(ContactNotFoundException::class.java)
    }

    @Test
    fun `deletes an own contact and deleting again is not found`() {
        val saved = save.execute(Caller.Customer(me), other, "Mine").view.contact

        delete.execute(Caller.Customer(me), saved.id)

        assertThat(contacts.findById(saved.id)).isNull()
        assertThatThrownBy { delete.execute(Caller.Customer(me), saved.id) }.isInstanceOf(ContactNotFoundException::class.java)
    }

    @Test
    fun `deleting a contact of another owner is not found and keeps it`() {
        val saved = save.execute(Caller.Customer(me), other, "Mine").view.contact

        assertThatThrownBy { delete.execute(Caller.Customer(other), saved.id) }.isInstanceOf(ContactNotFoundException::class.java)
        assertThat(contacts.findById(saved.id)).isNotNull()
    }

    @Test
    fun `renaming and deleting need a customer caller`() {
        assertThatThrownBy { rename.execute(Caller.Service, UUID.randomUUID(), "x") }.isInstanceOf(CallerHasNoCustomerException::class.java)
        assertThatThrownBy { delete.execute(Caller.Service, UUID.randomUUID()) }.isInstanceOf(CallerHasNoCustomerException::class.java)
    }
}
