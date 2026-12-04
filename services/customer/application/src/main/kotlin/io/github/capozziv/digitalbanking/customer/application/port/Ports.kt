package io.github.capozziv.digitalbanking.customer.application.port

import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.PhoneAlreadyInUseException
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.Customer
import io.github.capozziv.digitalbanking.customer.domain.CustomerEvent
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import java.time.Instant
import java.util.UUID

interface CustomerRepository {
    /**
     * Inserts the customer unless one with the same id exists; true when it was inserted. Throws
     * [PhoneAlreadyInUseException] when another customer has the phone.
     */
    fun insertIfAbsent(customer: Customer): Boolean

    fun findById(id: UUID): Customer?

    /** Reads the customer taking a row lock until the end of the transaction. */
    fun lockById(id: UUID): Customer?

    fun findByPhone(phone: PhoneNumber): Customer?

    /** Writes the status, the phone and the update time of an existing customer; throws [PhoneAlreadyInUseException]. */
    fun update(customer: Customer)
}

/** Records the event in the outbox, in the transaction of the caller. */
interface EventOutbox {
    fun append(event: CustomerEvent)
}

interface TransactionRunner {
    fun <T> inTransaction(block: () -> T): T

    fun <T> inReadOnlyTransaction(block: () -> T): T
}

/** A contact with the current name and phone of the recipient, read from the customer. */
data class ContactView(
    val contact: Contact,
    val recipientName: String,
    val recipientPhone: PhoneNumber,
)

interface ContactRepository {
    fun findByOwnerAndRecipient(
        owner: UUID,
        recipient: UUID,
    ): Contact?

    fun findById(id: UUID): Contact?

    fun countByOwner(owner: UUID): Int

    /** Inserts the contact; throws [ContactAlreadyExistsException] when the owner already has one for the recipient. */
    fun insert(contact: Contact)

    /** Writes the name and the update time; throws [ContactNotFoundException] when the contact no longer exists. */
    fun updateName(contact: Contact)

    fun delete(id: UUID)

    /** Deletes every contact whose recipient is the customer; returns how many. */
    fun deleteByRecipient(recipient: UUID): Int

    /** The contact with the current name and phone of its recipient, or null when it does not exist. */
    fun findViewById(id: UUID): ContactView?

    /** The contacts of the owner ordered by name, ignoring case. */
    fun listViewsByOwner(owner: UUID): List<ContactView>
}

/** Which customer owns each account, and whether the customer still has an open one. */
interface AccountOwnerRepository {
    fun recordOpened(
        accountId: UUID,
        customerId: UUID,
    )

    /** Marks the account closed; returns its owner, or null when the account is unknown. */
    fun recordClosed(
        accountId: UUID,
        at: Instant,
    ): UUID?

    fun ownerOf(accountId: UUID): UUID?

    fun hasOpenAccount(customerId: UUID): Boolean

    /** Which of [customerIds] have an open account, in one read. */
    fun withOpenAccount(customerIds: Collection<UUID>): Set<UUID>
}

/** A counterpart as stored: the other customer and the instant of their last completed transfer. */
data class RecentCounterpart(
    val customerId: UUID,
    val at: Instant,
)

/**
 * The people each customer transacted with last, the source of the contact suggestions (not a cache: losing it loses
 * the suggestions until the next transfers). One ordered set per customer: the member is the other customer, the score
 * the instant of their last completed transfer. Every call throws [RecentCounterpartsUnavailableException] when the
 * store does not answer.
 */
interface RecentCounterpartStore {
    /**
     * Records [counterpartId] as transacted with [customerId] at [at], idempotent and order-proof: the instant of a
     * counterpart only moves forward (a repeated or older event changes nothing), and only the [KEPT] most recent
     * counterparts are kept, in one atomic step.
     */
    fun record(
        customerId: UUID,
        counterpartId: UUID,
        at: Instant,
    )

    /** Up to [limit] counterparts of [customerId] with the instant of their last transfer, the most recent first. */
    fun recent(
        customerId: UUID,
        limit: Int,
    ): List<RecentCounterpart>

    /** Up to [limit] counterparts of [customerId], the most recent first. */
    fun latest(
        customerId: UUID,
        limit: Int,
    ): List<UUID> = recent(customerId, limit).map { it.customerId }

    /**
     * Removes each of [counterparts] only if its instant in the store is still no later than the one given, the one
     * that was read: a counterpart that transacted again in the meantime (a new, later instant) stays.
     */
    fun removeIfUnchanged(
        customerId: UUID,
        counterparts: Collection<RecentCounterpart>,
    )

    companion object {
        /** How many counterparts are kept per customer. */
        const val KEPT = 20
    }
}

interface SuggestionMetrics {
    /** The suggestions were answered empty because the store did not answer. */
    fun suggestionsUnavailable()
}
