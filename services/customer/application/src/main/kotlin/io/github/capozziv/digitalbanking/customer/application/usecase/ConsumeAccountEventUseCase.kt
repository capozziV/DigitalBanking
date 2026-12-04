package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.UnknownAccountOwnerException
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.CustomerRepository
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner

enum class ConsumeOutcome {
    PROCESSED,
    IGNORED,
}

/**
 * Keeps the owner of each account from the AccountOpened and AccountClosed events of accounts. Idempotent by the
 * natural keys: an opened account is recorded once and never reopened, a closing keeps its first instant, and
 * deleting the contacts again deletes nothing.
 *
 * Closing deletes the contacts whose recipient is the owner when the owner was left without an open account, in the
 * same transaction. Each event holds the row lock of its customer, so the AccountClosed of an old account and the
 * AccountOpened of a new one (different accounts, so different message groups, consumed in parallel) are serialized:
 * the closing sees the new account if it was recorded first, and keeps the contacts.
 *
 * The events of one account share its message group (the aggregate id of the accounts outbox is the account id), so
 * the AccountOpened of an account is always consumed before its AccountClosed: an AccountClosed of an unknown account
 * is a fault, never an expected order, and fails instead of being dropped.
 */
class ConsumeAccountEventUseCase(
    private val customers: CustomerRepository,
    private val accountOwners: AccountOwnerRepository,
    private val contacts: ContactRepository,
    private val tx: TransactionRunner,
) {
    fun execute(event: ReceivedEvent): ConsumeOutcome =
        when (event) {
            is ReceivedEvent.AccountOpened -> {
                tx.inTransaction {
                    // lockById returns null when the customer row is missing (an account of a customer this service
                    // never registered). Ignored on purpose, as in close: no contact can point to such a customer
                    // (foreign key), so there is nothing to serialize against, and the owner is still recorded.
                    customers.lockById(event.customerId)
                    accountOwners.recordOpened(event.accountId, event.customerId)
                }
                ConsumeOutcome.PROCESSED
            }

            is ReceivedEvent.AccountClosed -> {
                tx.inTransaction { close(event) }
                ConsumeOutcome.PROCESSED
            }

            is ReceivedEvent.TransferCompleted, is ReceivedEvent.Ignored -> {
                ConsumeOutcome.IGNORED
            }
        }

    private fun close(event: ReceivedEvent.AccountClosed) {
        // A customer row may be missing only for an account of a customer this service never registered; no contact can
        // point to such a customer (foreign key), so there is nothing to serialize against.
        customers.lockById(event.customerId)
        val owner = accountOwners.recordClosed(event.accountId, event.occurredAt) ?: throw UnknownAccountOwnerException(event.accountId)
        if (!accountOwners.hasOpenAccount(owner)) contacts.deleteByRecipient(owner)
    }
}
