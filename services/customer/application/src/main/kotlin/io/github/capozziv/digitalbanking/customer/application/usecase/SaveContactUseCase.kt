package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import io.github.capozziv.digitalbanking.customer.application.ContactLimitReachedException
import io.github.capozziv.digitalbanking.customer.application.CustomerNotFoundException
import io.github.capozziv.digitalbanking.customer.application.InvalidContactRecipientException
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.CustomerRepository
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.security.Caller
import java.time.Clock
import java.util.UUID

/**
 * Saves the recipient as a contact of the caller. Idempotent by recipient: an existing contact is returned as is
 * (the name does not change). The owner row is locked, so the limit of [MAX_CONTACTS] holds under concurrent saves;
 * two saves of the same recipient that still race end on the unique pair, and the loser returns the winner.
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
    ): Contact {
        val owner = caller.ownCustomerId() ?: throw CallerHasNoCustomerException()
        val contactName = ContactName(name)
        return try {
            tx.inTransaction { save(owner, recipientCustomerId, contactName) }
        } catch (_: ContactAlreadyExistsException) {
            tx.inReadOnlyTransaction { contacts.findByOwnerAndRecipient(owner, recipientCustomerId) }
                ?: throw ContactAlreadyExistsException()
        }
    }

    private fun save(
        owner: UUID,
        recipient: UUID,
        name: ContactName,
    ): Contact {
        customers.lockById(owner) ?: throw CustomerNotFoundException(owner)
        contacts.findByOwnerAndRecipient(owner, recipient)?.let { return it }
        if (recipient == owner) throw InvalidContactRecipientException("self")
        if (!accountOwners.hasOpenAccount(recipient)) throw InvalidContactRecipientException("no_open_account")
        if (contacts.countByOwner(owner) >= MAX_CONTACTS) throw ContactLimitReachedException()
        val now = clock.instant()
        return Contact(UUID.randomUUID(), owner, recipient, name, now, now).also(contacts::insert)
    }

    companion object {
        const val MAX_CONTACTS = 100
    }
}
