package io.github.capozziv.digitalbanking.customer.adapters.persistence

import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcAccountOwnerRepository(
    private val jdbcClient: JdbcClient,
) : AccountOwnerRepository {
    /** ON CONFLICT DO NOTHING: a repeated AccountOpened neither duplicates the row nor reopens a closed account. */
    override fun recordOpened(
        accountId: UUID,
        customerId: UUID,
    ) {
        jdbcClient
            .sql("insert into account_owner (account_id, customer_id) values (:accountId, :customerId) on conflict (account_id) do nothing")
            .param("accountId", accountId)
            .param("customerId", customerId)
            .update()
    }

    /** Keeps the first closing instant when AccountClosed is repeated. */
    override fun recordClosed(
        accountId: UUID,
        at: Instant,
    ): UUID? =
        jdbcClient
            .sql(
                """
                update account_owner set closed_at = coalesce(closed_at, :at)
                where account_id = :accountId
                returning customer_id
                """.trimIndent(),
            ).param("at", at.atOffset(ZoneOffset.UTC))
            .param("accountId", accountId)
            .query(UUID::class.java)
            .optional()
            .orElse(null)

    override fun ownerOf(accountId: UUID): UUID? =
        jdbcClient
            .sql("select customer_id from account_owner where account_id = :accountId")
            .param("accountId", accountId)
            .query(UUID::class.java)
            .optional()
            .orElse(null)

    override fun hasOpenAccount(customerId: UUID): Boolean =
        jdbcClient
            .sql("select exists (select 1 from account_owner where customer_id = :customerId and closed_at is null)")
            .param("customerId", customerId)
            .query(Boolean::class.java)
            .single()

    /** One query on the partial index of the open accounts (account_owner_open_customer_idx). */
    override fun withOpenAccount(customerIds: Collection<UUID>): Set<UUID> {
        if (customerIds.isEmpty()) return emptySet()
        return jdbcClient
            .sql("select distinct customer_id from account_owner where customer_id in (:ids) and closed_at is null")
            .param("ids", customerIds.toList())
            .query(UUID::class.java)
            .list()
            .filterNotNull()
            .toSet()
    }
}
