package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.RecentCounterpartsUnavailableException
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.CustomerRepository
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.application.port.SuggestionMetrics
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.security.Caller
import java.util.UUID

/** A person the customer transacted with recently: the registered name, never the phone, and whether it is a contact. */
data class ContactSuggestion(
    val customerId: UUID,
    val name: String,
    val isContact: Boolean,
)

/**
 * The [SHOWN] most recent counterparts of the caller that still have an open account, the most recent first.
 *
 * A closed account is left out on the read: finding every ordered set a customer appears in would need a reverse
 * index, so the [RecentCounterpartStore.KEPT] counterparts are read, those without an open account are removed from
 * the store and the rest are answered. A store that does not answer gives an empty list, counted, so the home still
 * opens; a failed removal only leaves the removal for the next read.
 */
class ListContactSuggestionsUseCase(
    private val customers: CustomerRepository,
    private val accountOwners: AccountOwnerRepository,
    private val contacts: ContactRepository,
    private val store: RecentCounterpartStore,
    private val metrics: SuggestionMetrics,
    private val tx: TransactionRunner,
) {
    fun execute(caller: Caller): List<ContactSuggestion> {
        val owner = caller.ownCustomerId() ?: throw CallerHasNoCustomerException()
        val recent =
            try {
                store.latest(owner, RecentCounterpartStore.KEPT)
            } catch (e: RecentCounterpartsUnavailableException) {
                metrics.suggestionsUnavailable()
                return emptyList()
            }
        if (recent.isEmpty()) return emptyList()
        val open = tx.inReadOnlyTransaction { accountOwners.withOpenAccount(recent) }
        val gone = recent.filterNot(open::contains)
        if (gone.isNotEmpty()) removeGone(owner, gone)
        return tx.inReadOnlyTransaction {
            recent
                .filter(open::contains)
                .take(SHOWN)
                .mapNotNull { id ->
                    customers.findById(id)?.let { ContactSuggestion(id, it.name, contacts.findByOwnerAndRecipient(owner, id) != null) }
                }
        }
    }

    private fun removeGone(
        owner: UUID,
        gone: List<UUID>,
    ) {
        try {
            store.remove(owner, gone)
        } catch (e: RecentCounterpartsUnavailableException) {
            metrics.suggestionsUnavailable()
        }
    }

    companion object {
        /** How many suggestions are answered. */
        const val SHOWN = 5
    }
}
