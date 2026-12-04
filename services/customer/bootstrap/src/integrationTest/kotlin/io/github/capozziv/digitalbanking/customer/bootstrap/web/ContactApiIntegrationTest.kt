package io.github.capozziv.digitalbanking.customer.bootstrap.web

import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcContactRepository
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.testing.security.JwtTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpMethod
import java.time.Instant
import java.util.UUID

class ContactApiIntegrationTest : CustomerIntegrationTest() {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var accountOwners: JdbcAccountOwnerRepository

    @Autowired
    private lateinit var contacts: JdbcContactRepository

    private val api by lazy { ApiClient(port) }

    private val me = insertCustomer("Me")
    private val token = JwtTestSupport.customerToken(me)

    private fun withOpenAccount(
        name: String = "Someone",
        phone: String = nextPhone(),
    ): UUID = insertCustomer(name, phone).also { accountOwners.recordOpened(UUID.randomUUID(), it) }

    private fun saveBody(
        recipient: UUID,
        name: String,
    ) = """{"recipientCustomerId":"$recipient","name":"$name"}"""

    private fun save(
        recipient: UUID,
        name: String,
        bearer: String = token,
    ) = api.post(PATH, saveBody(recipient, name), bearer)

    private fun rename(
        id: String,
        name: String,
        bearer: String = token,
    ) = api.send(HttpMethod.PATCH, "$PATH/$id", """{"name":"$name"}""", bearer)

    private fun delete(
        id: String,
        bearer: String = token,
    ) = api.send(HttpMethod.DELETE, "$PATH/$id", token = bearer)

    @Test
    fun `saving a contact answers 201 with the recipient and saving it again answers 200 with the same contact`() {
        val phone = nextPhone()
        val ana = withOpenAccount("Ana Souza", phone)

        val first = save(ana, "  Aninha ")
        val again = save(ana, "Another name")

        assertThat(first.status).describedAs(first.rawBody).isEqualTo(201)
        assertThat(first.body!!.get("recipientCustomerId").asString()).isEqualTo(ana.toString())
        assertThat(first.body.get("name").asString()).isEqualTo("Aninha")
        assertThat(first.body.get("recipientName").asString()).isEqualTo("Ana Souza")
        assertThat(first.body.get("phone").asString()).isEqualTo(phone)
        assertThat(first.body.propertyNames()).containsExactlyInAnyOrder("id", "recipientCustomerId", "name", "recipientName", "phone")
        assertThat(again.status).describedAs(again.rawBody).isEqualTo(200)
        assertThat(again.body!!.get("id").asString()).isEqualTo(first.body.get("id").asString())
        assertThat(again.body.get("name").asString()).isEqualTo("Aninha")
    }

    @Test
    fun `lists the own contacts ordered by name ignoring case`() {
        save(withOpenAccount("Bia Lima"), "bruno")
        save(withOpenAccount("Ana Souza"), "Zeca")
        save(withOpenAccount(), "Not mine", JwtTestSupport.customerToken(insertCustomer()))

        val response = api.get(PATH, token)

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(200)
        val items = (0 until response.body!!.size()).map { response.body.get(it) }
        assertThat(items.map { it.get("name").asString() }).containsExactly("bruno", "Zeca")
        assertThat(items.map { it.get("recipientName").asString() }).containsExactly("Bia Lima", "Ana Souza")
    }

    @Test
    fun `renames an own contact`() {
        val id = save(withOpenAccount("Ana Souza"), "Ana").body!!.get("id").asString()

        val response = rename(id, " Aninha ")

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(200)
        assertThat(response.body!!.get("name").asString()).isEqualTo("Aninha")
        assertThat(response.body.get("recipientName").asString()).isEqualTo("Ana Souza")
    }

    @Test
    fun `deletes an own contact with 204 and deleting it again is not found`() {
        val id = save(withOpenAccount(), "Ana").body!!.get("id").asString()

        assertThat(delete(id).status).isEqualTo(204)
        assertProblem(delete(id), 404, "contact-not-found")
        assertThat(contacts.findById(UUID.fromString(id))).isNull()
    }

    @Test
    fun `the contact of another customer is not found for renaming and deleting, and stays as it was`() {
        val id = save(withOpenAccount(), "Mine").body!!.get("id").asString()
        val stranger = JwtTestSupport.customerToken(insertCustomer())

        assertProblem(rename(id, "Stolen", stranger), 404, "contact-not-found")
        assertProblem(delete(id, stranger), 404, "contact-not-found")
        assertThat(contacts.findById(UUID.fromString(id))!!.name).isEqualTo(ContactName("Mine"))
    }

    @Test
    fun `an invalid name is a validation error on saving and on renaming`() {
        val ana = withOpenAccount()
        val id = save(ana, "Ana").body!!.get("id").asString()

        for (name in listOf("x".repeat(41), "   ")) {
            val saved = save(withOpenAccount(), name)
            assertProblem(saved, 400, "validation-error")
            assertThat(saved.errorFields()).describedAs(name).containsExactly("name")
            val renamed = rename(id, name)
            assertProblem(renamed, 400, "validation-error")
            assertThat(renamed.errorFields()).describedAs(name).containsExactly("name")
        }
        assertThat(save(withOpenAccount(), "x".repeat(40)).status).isEqualTo(201)
    }

    @Test
    fun `a missing field or a recipient that is not a UUID is a validation error`() {
        assertProblem(api.post(PATH, """{"name":"Ana"}""", token), 400, "validation-error")
        assertProblem(api.post(PATH, """{"recipientCustomerId":"${withOpenAccount()}"}""", token), 400, "validation-error")
        val notUuid = api.post(PATH, """{"recipientCustomerId":"abc","name":"Ana"}""", token)
        assertProblem(notUuid, 400, "validation-error")
        assertThat(notUuid.errorFields()).containsExactly("recipientCustomerId")
        assertProblem(api.send(HttpMethod.PATCH, "$PATH/not-a-uuid", """{"name":"Ana"}""", token), 400, "validation-error")
    }

    @Test
    fun `saving oneself or a customer without an open account is an invalid recipient with the reason`() {
        accountOwners.recordOpened(UUID.randomUUID(), me)
        val closedAccount = UUID.randomUUID()
        val closed = insertCustomer().also { accountOwners.recordOpened(closedAccount, it) }
        accountOwners.recordClosed(closedAccount, Instant.now())

        val self = save(me, "Me")
        assertProblem(self, 422, "invalid-contact-recipient")
        assertThat(self.body!!.get("reason").asString()).isEqualTo("self")
        for (recipient in listOf(insertCustomer(), closed)) {
            val response = save(recipient, "Nobody")
            assertProblem(response, 422, "invalid-contact-recipient")
            assertThat(response.body!!.get("reason").asString()).isEqualTo("no_open_account")
        }
    }

    @Test
    fun `the hundred and first contact is refused`() {
        repeat(100) {
            contacts.insert(Contact(UUID.randomUUID(), me, insertCustomer(), ContactName("Old $it"), Instant.now(), Instant.now()))
        }

        assertProblem(save(withOpenAccount(), "One too many"), 422, "contact-limit-reached")
    }

    @Test
    fun `a caller that has not registered cannot save contacts`() {
        assertProblem(save(withOpenAccount(), "Ana", JwtTestSupport.customerToken(UUID.randomUUID())), 404, "customer-not-found")
    }

    @Test
    fun `every contact route needs a token`() {
        val id = UUID.randomUUID()
        assertThat(api.get(PATH).status).isEqualTo(401)
        assertThat(api.post(PATH, saveBody(id, "Ana")).status).isEqualTo(401)
        assertThat(api.send(HttpMethod.PATCH, "$PATH/$id", """{"name":"Ana"}""").status).isEqualTo(401)
        assertThat(api.send(HttpMethod.DELETE, "$PATH/$id").status).isEqualTo(401)
    }

    @Test
    fun `a service token has no customer and is forbidden`() {
        assertThat(api.get(PATH, JwtTestSupport.serviceToken()).status).isEqualTo(403)
    }

    private companion object {
        const val PATH = "/customers/me/contacts"
    }
}
