package io.github.capozziv.digitalbanking.customer.bootstrap.persistence

import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcContactRepository
import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

class JdbcContactRepositoryIntegrationTest : CustomerIntegrationTest() {
    @Autowired
    private lateinit var contacts: JdbcContactRepository

    private val createdAt = Instant.parse("2026-12-01T10:00:00Z")

    private fun contact(
        owner: UUID,
        recipient: UUID,
        name: String = "Ana",
    ) = Contact(UUID.randomUUID(), owner, recipient, ContactName(name), createdAt, createdAt)

    @Test
    fun `inserts and reads a contact by id and by the owner and recipient pair`() {
        val saved = contact(insertCustomer(), insertCustomer()).also(contacts::insert)

        assertThat(contacts.findById(saved.id)).isEqualTo(saved)
        assertThat(contacts.findByOwnerAndRecipient(saved.ownerCustomerId, saved.recipientCustomerId)).isEqualTo(saved)
        assertThat(contacts.findByOwnerAndRecipient(saved.recipientCustomerId, saved.ownerCustomerId)).isNull()
        assertThat(contacts.findById(UUID.randomUUID())).isNull()
    }

    @Test
    fun `inserting the same owner and recipient again is refused as an existing contact`() {
        val owner = insertCustomer()
        val recipient = insertCustomer()
        contacts.insert(contact(owner, recipient, "First"))

        assertThatThrownBy { contacts.insert(contact(owner, recipient, "Second")) }
            .isInstanceOf(ContactAlreadyExistsException::class.java)
        assertThat(contacts.countByOwner(owner)).isEqualTo(1)
    }

    @Test
    fun `other integrity violations are not reported as an existing contact`() {
        val saved = contact(insertCustomer(), insertCustomer()).also(contacts::insert)

        assertThatThrownBy { contacts.insert(saved.copy(recipientCustomerId = insertCustomer())) }
            .describedAs("same id")
            .isInstanceOf(DataIntegrityViolationException::class.java)
            .isNotInstanceOf(ContactAlreadyExistsException::class.java)
        assertThatThrownBy { contacts.insert(contact(saved.ownerCustomerId, UUID.randomUUID())) }
            .describedAs("unknown recipient")
            .isInstanceOf(DataIntegrityViolationException::class.java)
            .isNotInstanceOf(ContactAlreadyExistsException::class.java)
    }

    @Test
    fun `counts the contacts of the owner only`() {
        val owner = insertCustomer()
        repeat(3) { contacts.insert(contact(owner, insertCustomer())) }
        contacts.insert(contact(insertCustomer(), insertCustomer()))

        assertThat(contacts.countByOwner(owner)).isEqualTo(3)
        assertThat(contacts.countByOwner(UUID.randomUUID())).isZero()
    }

    @Test
    fun `updates the name and the update time but not the creation time`() {
        val saved = contact(insertCustomer(), insertCustomer()).also(contacts::insert)
        val renamed = saved.rename(ContactName("Aninha"), createdAt.plus(1, ChronoUnit.HOURS))

        contacts.updateName(renamed)

        assertThat(contacts.findById(saved.id)).isEqualTo(renamed)
        assertThat(contacts.findById(saved.id)!!.createdAt).isEqualTo(createdAt)
    }

    @Test
    fun `updating the name of a contact deleted in the meantime is not found`() {
        val saved = contact(insertCustomer(), insertCustomer()).also(contacts::insert)
        contacts.delete(saved.id)

        assertThatThrownBy { contacts.updateName(saved.rename(ContactName("Late"), createdAt)) }
            .isInstanceOf(ContactNotFoundException::class.java)
    }

    @Test
    fun `reads one contact with the current name and phone of the recipient`() {
        val ana = insertCustomer("Ana Souza")
        val saved = contact(insertCustomer(), ana, "Aninha").also(contacts::insert)
        val phone = nextPhone()
        ownerJdbc
            .sql("update customer set phone = :phone, name = 'Ana Lima' where id = :id")
            .param("phone", phone)
            .param("id", ana)
            .update()

        val view = contacts.findViewById(saved.id)!!

        assertThat(view.contact).isEqualTo(saved)
        assertThat(view.recipientName).isEqualTo("Ana Lima")
        assertThat(view.recipientPhone).isEqualTo(PhoneNumber(phone))
        assertThat(contacts.findViewById(UUID.randomUUID())).isNull()
    }

    @Test
    fun `deletes one contact`() {
        val owner = insertCustomer()
        val kept = contact(owner, insertCustomer()).also(contacts::insert)
        val deleted = contact(owner, insertCustomer()).also(contacts::insert)

        contacts.delete(deleted.id)

        assertThat(contacts.findById(deleted.id)).isNull()
        assertThat(contacts.findById(kept.id)).isEqualTo(kept)
    }

    @Test
    fun `deleting by recipient removes only the contacts of that recipient`() {
        val recipient = insertCustomer()
        val other = insertCustomer()
        val first = contact(insertCustomer(), recipient).also(contacts::insert)
        val second = contact(insertCustomer(), recipient).also(contacts::insert)
        val kept = contact(first.ownerCustomerId, other).also(contacts::insert)

        assertThat(contacts.deleteByRecipient(recipient)).isEqualTo(2)

        assertThat(contacts.findById(first.id)).isNull()
        assertThat(contacts.findById(second.id)).isNull()
        assertThat(contacts.findById(kept.id)).isEqualTo(kept)
        assertThat(contacts.deleteByRecipient(recipient)).isZero()
    }

    @Test
    fun `lists the contacts of the owner by name ignoring case with the current name and phone of the recipient`() {
        val owner = insertCustomer()
        val ana = insertCustomer("Ana Souza")
        val bia = insertCustomer("Bia Lima")
        contacts.insert(contact(owner, ana, "Zeca"))
        contacts.insert(contact(owner, bia, "bruno"))
        contacts.insert(contact(insertCustomer(), ana, "Not mine"))
        val newPhone = nextPhone()
        ownerJdbc
            .sql("update customer set phone = :phone, name = 'Ana Lima' where id = :id")
            .param("phone", newPhone)
            .param("id", ana)
            .update()

        val views = contacts.listViewsByOwner(owner)

        assertThat(views.map { it.contact.name.value }).containsExactly("bruno", "Zeca")
        assertThat(views.map { it.contact.recipientCustomerId }).containsExactly(bia, ana)
        assertThat(views.map { it.recipientName }).containsExactly("Bia Lima", "Ana Lima")
        assertThat(views.last().recipientPhone).isEqualTo(PhoneNumber(newPhone))
        assertThat(contacts.listViewsByOwner(UUID.randomUUID())).isEmpty()
    }
}
