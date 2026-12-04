package io.github.capozziv.digitalbanking.customer.adapters.persistence

import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactView
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import org.postgresql.util.PSQLException
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcContactRepository(
    private val jdbcClient: JdbcClient,
) : ContactRepository {
    override fun findByOwnerAndRecipient(
        owner: UUID,
        recipient: UUID,
    ): Contact? =
        jdbcClient
            .sql("select $COLUMNS from contact where owner_customer_id = :owner and recipient_customer_id = :recipient")
            .param("owner", owner)
            .param("recipient", recipient)
            .query(CONTACT_ROW_MAPPER)
            .optional()
            .orElse(null)

    override fun findById(id: UUID): Contact? =
        jdbcClient
            .sql("select $COLUMNS from contact where id = :id")
            .param("id", id)
            .query(CONTACT_ROW_MAPPER)
            .optional()
            .orElse(null)

    override fun countByOwner(owner: UUID): Int =
        jdbcClient
            .sql("select count(*) from contact where owner_customer_id = :owner")
            .param("owner", owner)
            .query(Int::class.java)
            .single()

    /**
     * Only the unique pair becomes [ContactAlreadyExistsException] (two saves of the same recipient that raced); any
     * other violation, such as a repeated id, propagates as it is. The failed statement aborts the caller's transaction,
     * so the caller reads the winner in a new one.
     */
    override fun insert(contact: Contact) {
        try {
            jdbcClient
                .sql(
                    """
                    insert into contact (id, owner_customer_id, recipient_customer_id, name, created_at, updated_at)
                    values (:id, :owner, :recipient, :name, :createdAt, :updatedAt)
                    """.trimIndent(),
                ).param("id", contact.id)
                .param("owner", contact.ownerCustomerId)
                .param("recipient", contact.recipientCustomerId)
                .param("name", contact.name.value)
                .param("createdAt", contact.createdAt.atOffset(ZoneOffset.UTC))
                .param("updatedAt", contact.updatedAt.atOffset(ZoneOffset.UTC))
                .update()
        } catch (e: DuplicateKeyException) {
            if (violatedConstraint(e) == OWNER_RECIPIENT_KEY) throw ContactAlreadyExistsException().also { it.initCause(e) }
            throw e
        }
    }

    override fun updateName(contact: Contact) {
        val updated =
            jdbcClient
                .sql("update contact set name = :name, updated_at = :updatedAt where id = :id")
                .param("name", contact.name.value)
                .param("updatedAt", contact.updatedAt.atOffset(ZoneOffset.UTC))
                .param("id", contact.id)
                .update()
        // Deleted between the read of the use case and this update (no row lock): the contact is gone, a 404.
        if (updated == 0) throw ContactNotFoundException(contact.id)
    }

    override fun delete(id: UUID) {
        jdbcClient.sql("delete from contact where id = :id").param("id", id).update()
    }

    override fun deleteByRecipient(recipient: UUID): Int =
        jdbcClient
            .sql("delete from contact where recipient_customer_id = :recipient")
            .param("recipient", recipient)
            .update()

    override fun findViewById(id: UUID): ContactView? =
        jdbcClient
            .sql("$VIEW_SELECT where c.id = :id")
            .param("id", id)
            .query(VIEW_ROW_MAPPER)
            .optional()
            .orElse(null)

    override fun listViewsByOwner(owner: UUID): List<ContactView> =
        jdbcClient
            .sql("$VIEW_SELECT where c.owner_customer_id = :owner order by lower(c.name), c.id")
            .param("owner", owner)
            .query(VIEW_ROW_MAPPER)
            .list()

    private fun violatedConstraint(e: DuplicateKeyException): String? =
        generateSequence<Throwable>(e) { it.cause }
            .filterIsInstance<PSQLException>()
            .firstOrNull()
            ?.serverErrorMessage
            ?.constraint

    private companion object {
        const val COLUMNS = "id, owner_customer_id, recipient_customer_id, name, created_at, updated_at"
        const val OWNER_RECIPIENT_KEY = "contact_owner_recipient_key"

        fun contactOf(rs: ResultSet) =
            Contact(
                id = rs.getObject("id", UUID::class.java),
                ownerCustomerId = rs.getObject("owner_customer_id", UUID::class.java),
                recipientCustomerId = rs.getObject("recipient_customer_id", UUID::class.java),
                name = ContactName(rs.getString("name")),
                createdAt = rs.getObject("created_at", OffsetDateTime::class.java).toInstant(),
                updatedAt = rs.getObject("updated_at", OffsetDateTime::class.java).toInstant(),
            )

        val CONTACT_ROW_MAPPER = RowMapper { rs, _ -> contactOf(rs) }

        /** The contact with the current name and phone of the recipient, read from the customer table. */
        val VIEW_SELECT =
            """
            select ${COLUMNS.split(", ").joinToString { "c.$it" }}, r.name as recipient_name, r.phone as recipient_phone
            from contact c
            join customer r on r.id = c.recipient_customer_id
            """.trimIndent()

        val VIEW_ROW_MAPPER =
            RowMapper { rs, _ -> ContactView(contactOf(rs), rs.getString("recipient_name"), PhoneNumber(rs.getString("recipient_phone"))) }
    }
}
