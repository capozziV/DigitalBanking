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
}
