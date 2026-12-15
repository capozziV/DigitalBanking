package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.UnknownAccountOwnerException
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import java.util.UUID

/**
 * Records the two customers of a completed transfer as recent counterparts of each other, at the instant of the event
 * (never the time of the consumption), so the contact suggestions follow the order in which the transfers happened.
 *
 * Idempotent and order-proof by the store: a repeated event, or an old one consumed after a newer one (the transfers
 * of different accounts are different message groups), changes nothing.
 *
 * The TransferCompleted and the AccountOpened of its accounts come through different queues, so the owner of an
 * account may not be known yet: the consumption then fails with [UnknownAccountOwnerException] and the message comes
 * back through the retries of the queue until the AccountOpened is consumed. A store that does not answer fails it
 * too: the store is the source of the suggestions, so the event is not dropped.
 */
class RecordTransferCounterpartsUseCase(
    private val accountOwners: AccountOwnerRepository,
    private val store: RecentCounterpartStore,
    private val tx: TransactionRunner,
) {
    fun execute(event: ReceivedEvent.TransferCompleted) {
        val (source, destination) =
            tx.inReadOnlyTransaction {
                ownerOf(event.sourceAccountId) to ownerOf(event.destinationAccountId)
            }
        if (source == destination) return
        store.record(source, destination, event.occurredAt)
        store.record(destination, source, event.occurredAt)
    }

    private fun ownerOf(accountId: UUID) = accountOwners.ownerOf(accountId) ?: throw UnknownAccountOwnerException(accountId)
}
