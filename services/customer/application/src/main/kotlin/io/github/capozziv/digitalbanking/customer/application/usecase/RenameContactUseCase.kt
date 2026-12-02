package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.security.Caller
import java.time.Clock
import java.util.UUID

/** Renames a contact of the caller; a contact of another owner is reported as not found. */
class RenameContactUseCase(
    private val contacts: ContactRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    fun execute(
        caller: Caller,
        contactId: UUID,
        name: String,
    ): Contact {
        val owner = caller.ownCustomerId() ?: throw CallerHasNoCustomerException()
        return tx.inTransaction {
            // Ownership first: a contact of another owner is not found, whatever the name, so the answer leaks nothing.
            val contact = contacts.findById(contactId)?.takeIf { it.ownerCustomerId == owner } ?: throw ContactNotFoundException(contactId)
            contact.rename(ContactName(name), clock.instant()).also(contacts::updateName)
        }
    }
}
