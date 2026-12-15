package io.github.capozziv.digitalbanking.customer.bootstrap.web

import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcContactRepository
import io.github.capozziv.digitalbanking.customer.adapters.redis.RedisRecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.testing.redis.RedisTestSupport
import io.github.capozziv.digitalbanking.testing.security.JwtTestSupport
import io.micrometer.core.instrument.MeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import java.time.Instant
import java.util.UUID

class SuggestionApiIntegrationTest : CustomerIntegrationTest() {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var accountOwners: JdbcAccountOwnerRepository

    @Autowired
    private lateinit var contacts: JdbcContactRepository

    @Autowired
    private lateinit var store: RedisRecentCounterpartStore

    @Autowired
    private lateinit var meterRegistry: MeterRegistry

    private val api by lazy { ApiClient(port) }

    private val me by lazy { insertCustomer("Me") }
    private val token by lazy { JwtTestSupport.customerToken(me) }
    private var at = Instant.parse("2026-12-01T10:00:00Z")

    /** A customer with an account, open unless [closed]. */
    private fun person(
        name: String,
        closed: Boolean = false,
    ): UUID {
        val id = insertCustomer(name)
        val account = UUID.randomUUID()
        accountOwners.recordOpened(account, id)
        if (closed) accountOwners.recordClosed(account, Instant.now())
        return id
    }

    /** Records each one as transacted with [me], later than the previous. */
    private fun transactedWith(vararg people: UUID) =
        people.forEach {
            at = at.plusSeconds(1)
            store.record(me, it, at)
        }

    private fun unavailableCount(): Double = meterRegistry.find("customer.suggestions.unavailable").counter()?.count() ?: 0.0

    @Test
    fun `the suggestions are the five most recent people with an open account, with name and whether each is a contact, never the phone`() {
        val people = (1..6).map { person("Person $it") }
        val gone = person("Gone", closed = true)
        transactedWith(*people.toTypedArray(), gone)
        contacts.insert(Contact(UUID.randomUUID(), me, people[5], ContactName("Friend"), Instant.now(), Instant.now()))

        val response = api.get(PATH, token)

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(200)
        val body = response.body!!
        assertThat(body.size()).isEqualTo(5)
        assertThat((0 until 5).map { body.get(it).get("customerId").asString() })
            .containsExactlyElementsOf(people.drop(1).reversed().map(UUID::toString))
        assertThat(body.get(0).get("name").asString()).isEqualTo("Person 6")
        assertThat(body.get(0).get("isContact").asBoolean()).isTrue()
        assertThat(body.get(1).get("isContact").asBoolean()).isFalse()
        assertThat(body.get(0).propertyNames()).containsExactlyInAnyOrder("customerId", "name", "isContact")
        // The closed one was removed from the store on the read.
        assertThat(store.recent(me, 20).map { it.customerId }).doesNotContain(gone).hasSize(6)
    }

    @Test
    fun `no transfer yet is an empty list`() {
        val response = api.get(PATH, token)

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(200)
        assertThat(response.body!!.size()).isZero()
    }

    @Test
    fun `with Redis frozen the suggestions are an empty list and counted`() {
        transactedWith(person("Ana"))
        val before = unavailableCount()

        RedisTestSupport.pause(redis)
        val response =
            try {
                api.get(PATH, token)
            } finally {
                RedisTestSupport.unpause(redis)
            }

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(200)
        assertThat(response.body!!.size()).isZero()
        assertThat(unavailableCount()).isEqualTo(before + 1)
    }

    @Test
    fun `with Redis frozen the health stays UP`() {
        RedisTestSupport.pause(redis)
        val response =
            try {
                api.get("/actuator/health")
            } finally {
                RedisTestSupport.unpause(redis)
            }

        assertThat(response.status).describedAs(response.rawBody).isEqualTo(200)
        assertThat(response.body!!.get("status").asString()).isEqualTo("UP")
    }

    @Test
    fun `without a token the suggestions answer 401`() {
        assertThat(api.get(PATH).status).isEqualTo(401)
    }

    private companion object {
        const val PATH = "/customers/me/suggestions"
    }
}
