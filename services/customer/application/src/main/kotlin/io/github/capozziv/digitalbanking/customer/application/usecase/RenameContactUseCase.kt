package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactView
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.security.Caller
import java.time.Clock
import java.util.UUID

/** Renames a contact of the caller and returns it with its recipient; a contact of another owner is reported as not found. */
class RenameContactUseCase(
    private val contacts: ContactRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    fun execute(
        caller: Caller,
        contactId: UUID,
        name: String,
    ): ContactView {
        val owner = caller.ownCustomerId() ?: throw CallerHasNoCustomerException()
        return tx.inTransaction {
            // Ownership first: a contact of another owner is not found, whatever the name, so the answer leaks nothing.
            val contact = contacts.findById(contactId)?.takeIf { it.ownerCustomerId == owner } ?: throw ContactNotFoundException(contactId)
            val renamed = contact.rename(ContactName(name), clock.instant()).also(contacts::updateName)
            contacts.findViewById(renamed.id) ?: throw ContactNotFoundException(contactId)
        }
    }
}
