package io.github.capozziv.digitalbanking.accounts.bootstrap

import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.flywaydb.core.api.MigrationVersion
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.util.UUID

/**
 * V12 republishes AccountOpened and AccountClosed already in the outbox, so the customer service, whose queues did not
 * exist when they were first published, learns the owner of every account through the normal relay (issue 274).
 * Each test builds its own database at V11 so the migration runs over rows that look like the ones of a real upgrade.
 */
class AccountLifecycleBackfillIntegrationTest : AccountsIntegrationTest() {
    private data class OutboxRow(
        val position: Long,
        val eventId: UUID,
        val eventType: String,
        val publishedAt: String?,
        val attempts: Int,
        val lastError: String?,
        val payload: String,
    )

    private fun JdbcClient.outbox(): List<OutboxRow> =
        sql("select position, event_id, event_type, published_at::text, attempts, last_error, payload::text from outbox order by position")
            .query { rs, _ ->
                OutboxRow(
                    rs.getLong(1),
                    rs.getObject(2, UUID::class.java),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getInt(5),
                    rs.getString(6),
                    rs.getString(7),
                )
            }.list()

    private fun newDatabase(name: String): Pair<String, JdbcClient> {
        ownerJdbc.sql("create database $name").update()
        val url = postgres.jdbcUrl.replace(Regex("/[^/?]+(\\?|$)"), "/$name$1")
        return url to JdbcClient.create(DriverManagerDataSource(url, postgres.username, postgres.password))
    }

    private fun migrate(
        url: String,
        target: String?,
    ) = Flyway
        .configure()
        .dataSource(url, postgres.username, postgres.password)
        .placeholders(mapOf("appUser" to APP_USER))
        .apply { if (target != null) target(MigrationVersion.fromVersion(target)) }
        .load()
        .migrate()

    private fun JdbcClient.insertPublished(
        eventType: String,
        aggregateId: UUID,
        attempts: Int,
        lastError: String?,
        payload: String = """{"marker":"$eventType"}""",
    ) {
        sql(
            "insert into outbox (event_id, aggregate_id, event_type, event_version, payload, occurred_at, " +
                "published_at, attempts, last_error) " +
                "values (gen_random_uuid(), :aggregate, :type, 1, :payload::jsonb, now(), now(), :attempts, :lastError)",
        ).param("aggregate", aggregateId.toString())
            .param("type", eventType)
            .param("payload", payload)
            .param("attempts", attempts)
            .param("lastError", lastError)
            .update()
    }

    @Test
    fun `upgrading makes published AccountOpened and AccountClosed pending again, with the same event ids and order`() {
        val (url, jdbc) = newDatabase("lifecycle_backfill")
        migrate(url, "11")
        val openedAndClosed = UUID.randomUUID()
        val stillOpen = UUID.randomUUID()
        // Account 1 was opened and later closed; account 2 is still open: three lifecycle rows, as in a real outbox.
        jdbc.insertPublished("AccountOpened", openedAndClosed, attempts = 1, lastError = "queue missing")
        jdbc.insertPublished("AccountOpened", stillOpen, attempts = 0, lastError = null)
        jdbc.insertPublished("AccountClosed", openedAndClosed, attempts = 2, lastError = null)
        // Other events, published and pending, must not change.
        jdbc.insertPublished("AccountTypeChanged", stillOpen, attempts = 3, lastError = "old failure")
        jdbc.insertPublished("LedgerEntryRecorded", stillOpen, attempts = 0, lastError = null)
        jdbc
            .sql(
                "insert into outbox (event_id, aggregate_id, event_type, event_version, payload, occurred_at) " +
                    "values (gen_random_uuid(), :id, 'AccountOpened', 1, '{}'::jsonb, now())",
            ).param("id", UUID.randomUUID().toString())
            .update()
        val before = jdbc.outbox()

        migrate(url, null)

        val after = jdbc.outbox()
        assertThat(after.map { it.position }).isEqualTo(before.map { it.position })
        assertThat(after.map { it.eventId }).isEqualTo(before.map { it.eventId })
        val lifecycle = after.filter { it.eventType in setOf("AccountOpened", "AccountClosed") }
        assertThat(lifecycle).hasSize(4)
        assertThat(lifecycle).allSatisfy {
            assertThat(it.publishedAt).isNull()
            assertThat(it.attempts).isZero()
            assertThat(it.lastError).isNull()
        }
        assertThat(lifecycle.map { it.payload }).isEqualTo(
            before.filter { it.eventType in setOf("AccountOpened", "AccountClosed") }.map { it.payload },
        )
        val others = after.filter { it.eventType !in setOf("AccountOpened", "AccountClosed") }
        assertThat(others).isEqualTo(before.filter { it.eventType !in setOf("AccountOpened", "AccountClosed") })
        assertThat(others).allSatisfy { assertThat(it.publishedAt).isNotNull() }
    }

    @Test
    fun `upgrading an empty outbox changes nothing`() {
        val (url, jdbc) = newDatabase("lifecycle_backfill_empty")

        migrate(url, null)

        assertThat(jdbc.outbox()).isEmpty()
    }
}
