package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import io.github.capozziv.digitalbanking.customer.application.ContactLimitReachedException
import io.github.capozziv.digitalbanking.customer.application.CustomerNotFoundException
import io.github.capozziv.digitalbanking.customer.application.InvalidContactRecipientException
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactView
import io.github.capozziv.digitalbanking.customer.application.port.CustomerRepository
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.security.Caller
import java.time.Clock
import java.util.UUID

/** The saved contact with its recipient; [created] is false when the owner already had the recipient as a contact. */
data class SaveContactResult(
    val view: ContactView,
    val created: Boolean,
)

/**
 * Saves the recipient as a contact of the caller. Idempotent by recipient: an existing contact is returned as is
 * (the name does not change). The owner row is locked, so the limit of [MAX_CONTACTS] holds under concurrent saves;
 * two saves of the same recipient that still race end on the unique pair, and the loser returns the winner.
 *
 * The recipient row is locked too, before the open account is checked: the closing of the recipient's last account
 * holds the same lock, so either it commits first and the save is refused, or it waits and deletes the new contact.
 * Both rows are locked in id order, so A saving B and B saving A never deadlock.
 */
class SaveContactUseCase(
    private val customers: CustomerRepository,
    private val contacts: ContactRepository,
    private val accountOwners: AccountOwnerRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    fun execute(
        caller: Caller,
        recipientCustomerId: UUID,
        name: String,
    ): SaveContactResult {
        val owner = caller.ownCustomerId() ?: throw CallerHasNoCustomerException()
        val contactName = ContactName(name)
        return try {
            tx.inTransaction { save(owner, recipientCustomerId, contactName) }
        } catch (_: ContactAlreadyExistsException) {
            // The winner of the race; it can only be missing if it was deleted in between, which the caller may retry.
            tx
                .inReadOnlyTransaction { contacts.findByOwnerAndRecipient(owner, recipientCustomerId)?.let { viewOf(it) } }
                ?.let { SaveContactResult(it, created = false) }
                ?: throw ContactAlreadyExistsException()
        }
    }

    private fun save(
        owner: UUID,
        recipient: UUID,
        name: ContactName,
    ): SaveContactResult {
        // A recipient that is not a customer has no row to lock and no open account; it is refused below.
        val locked = listOf(owner, recipient).distinct().sorted().associateWith { customers.lockById(it) }
        locked[owner] ?: throw CustomerNotFoundException(owner)
        contacts.findByOwnerAndRecipient(owner, recipient)?.let { return SaveContactResult(viewOf(it), created = false) }
        if (recipient == owner) throw InvalidContactRecipientException("self")
        if (!accountOwners.hasOpenAccount(recipient)) throw InvalidContactRecipientException("no_open_account")
        if (contacts.countByOwner(owner) >= MAX_CONTACTS) throw ContactLimitReachedException()
        val now = clock.instant()
        val contact = Contact(UUID.randomUUID(), owner, recipient, name, now, now).also(contacts::insert)
        return SaveContactResult(viewOf(contact), created = true)
    }

    /** Read in the transaction that wrote or found the contact, which still exists there. */
    private fun viewOf(contact: Contact): ContactView = checkNotNull(contacts.findViewById(contact.id)) { "contact ${contact.id} vanished" }

    companion object {
        const val MAX_CONTACTS = 100
    }
}
