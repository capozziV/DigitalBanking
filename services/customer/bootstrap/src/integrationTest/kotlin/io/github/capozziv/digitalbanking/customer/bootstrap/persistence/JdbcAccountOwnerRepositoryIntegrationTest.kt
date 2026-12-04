package io.github.capozziv.digitalbanking.customer.bootstrap.persistence

import io.github.capozziv.digitalbanking.customer.adapters.persistence.JdbcAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

class JdbcAccountOwnerRepositoryIntegrationTest : CustomerIntegrationTest() {
    @Autowired
    private lateinit var owners: JdbcAccountOwnerRepository

    private val closedAt = Instant.parse("2026-12-01T10:00:00Z")

    private fun closedAtOf(accountId: UUID): Instant? =
        ownerJdbc
            .sql("select closed_at from account_owner where account_id = :id")
            .param("id", accountId)
            .query { rs, _ -> rs.getObject(1, java.time.OffsetDateTime::class.java)?.toInstant() }
            .single()

    @Test
    fun `recording an opened account twice keeps one row with its owner`() {
        val customer = UUID.randomUUID()
        val account = UUID.randomUUID()

        owners.recordOpened(account, customer)
        owners.recordOpened(account, customer)

        assertThat(owners.ownerOf(account)).isEqualTo(customer)
        assertThat(
            ownerJdbc
                .sql("select count(*) from account_owner where account_id = :id")
                .param("id", account)
                .query(Long::class.java)
                .single(),
        ).isEqualTo(1L)
        assertThat(owners.hasOpenAccount(customer)).isTrue()
    }

    @Test
    fun `recording an opened account again does not reopen it once closed`() {
        val customer = UUID.randomUUID()
        val account = UUID.randomUUID()
        owners.recordOpened(account, customer)
        owners.recordClosed(account, closedAt)

        owners.recordOpened(account, customer)

        assertThat(closedAtOf(account)).isEqualTo(closedAt)
        assertThat(owners.hasOpenAccount(customer)).isFalse()
    }

    @Test
    fun `closing returns the owner and closing again keeps the first instant`() {
        val customer = UUID.randomUUID()
        val account = UUID.randomUUID()
        owners.recordOpened(account, customer)

        assertThat(owners.recordClosed(account, closedAt)).isEqualTo(customer)
        assertThat(owners.recordClosed(account, closedAt.plus(1, ChronoUnit.HOURS))).isEqualTo(customer)

        assertThat(closedAtOf(account)).isEqualTo(closedAt)
    }

    @Test
    fun `closing an unknown account returns null and records nothing`() {
        val account = UUID.randomUUID()

        assertThat(owners.recordClosed(account, closedAt)).isNull()
        assertThat(owners.ownerOf(account)).isNull()
    }

    @Test
    fun `a customer that closed an account and opened another has an open account in either order of the events`() {
        val closedFirst = UUID.randomUUID()
        val old = UUID.randomUUID()
        owners.recordOpened(old, closedFirst)
        owners.recordClosed(old, closedAt)
        owners.recordOpened(UUID.randomUUID(), closedFirst)

        val openedFirst = UUID.randomUUID()
        val older = UUID.randomUUID()
        owners.recordOpened(older, openedFirst)
        owners.recordOpened(UUID.randomUUID(), openedFirst)
        owners.recordClosed(older, closedAt)

        assertThat(owners.hasOpenAccount(closedFirst)).isTrue()
        assertThat(owners.hasOpenAccount(openedFirst)).isTrue()
    }

    @Test
    fun `a customer without accounts or with only closed ones has no open account`() {
        val onlyClosed = UUID.randomUUID()
        val account = UUID.randomUUID()
        owners.recordOpened(account, onlyClosed)
        owners.recordClosed(account, closedAt)

        assertThat(owners.hasOpenAccount(onlyClosed)).isFalse()
        assertThat(owners.hasOpenAccount(UUID.randomUUID())).isFalse()
    }

    @Test
    fun `of a list of customers, only those with an open account are answered, in one read`() {
        val open = UUID.randomUUID()
        owners.recordOpened(UUID.randomUUID(), open)
        val reopened = UUID.randomUUID()
        val old = UUID.randomUUID()
        owners.recordOpened(old, reopened)
        owners.recordClosed(old, closedAt)
        owners.recordOpened(UUID.randomUUID(), reopened)
        owners.recordOpened(UUID.randomUUID(), reopened)
        val closed = UUID.randomUUID()
        val account = UUID.randomUUID()
        owners.recordOpened(account, closed)
        owners.recordClosed(account, closedAt)
        val unknown = UUID.randomUUID()

        assertThat(owners.withOpenAccount(listOf(open, reopened, closed, unknown))).containsExactlyInAnyOrder(open, reopened)
        assertThat(owners.withOpenAccount(emptyList())).isEmpty()
    }
}
