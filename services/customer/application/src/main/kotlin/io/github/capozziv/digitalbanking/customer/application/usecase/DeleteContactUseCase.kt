package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.security.Caller
import java.util.UUID

/** Deletes a contact of the caller; a contact of another owner, or one already deleted, is reported as not found. */
class DeleteContactUseCase(
    private val contacts: ContactRepository,
    private val tx: TransactionRunner,
) {
    fun execute(
        caller: Caller,
        contactId: UUID,
    ) {
        val owner = caller.ownCustomerId() ?: throw CallerHasNoCustomerException()
        tx.inTransaction {
            contacts.findById(contactId)?.takeIf { it.ownerCustomerId == owner } ?: throw ContactNotFoundException(contactId)
            contacts.delete(contactId)
        }
    }
}
