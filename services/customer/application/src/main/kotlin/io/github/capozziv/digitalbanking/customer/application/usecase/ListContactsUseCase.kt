package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactView
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.security.Caller

/** Lists the contacts of the caller ordered by name, with the current name and phone of each recipient. */
class ListContactsUseCase(
    private val contacts: ContactRepository,
    private val tx: TransactionRunner,
) {
    fun execute(caller: Caller): List<ContactView> {
        val owner = caller.ownCustomerId() ?: throw CallerHasNoCustomerException()
        return tx.inReadOnlyTransaction { contacts.listViewsByOwner(owner) }
    }
}
