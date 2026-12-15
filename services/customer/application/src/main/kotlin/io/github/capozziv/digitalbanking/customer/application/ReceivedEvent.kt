package io.github.capozziv.digitalbanking.customer.application

import java.time.Instant
import java.util.UUID

/**
 * An event read from a queue, already decoded from its outbox envelope. [occurredAt] is the instant of the envelope,
 * when the producer recorded the event, never the time of the consumption.
 */
sealed interface ReceivedEvent {
    val eventId: UUID
    val occurredAt: Instant

    /** From accounts: the account now belongs to the customer. */
    data class AccountOpened(
        override val eventId: UUID,
        override val occurredAt: Instant,
        val accountId: UUID,
        val customerId: UUID,
    ) : ReceivedEvent

    /** From accounts: the account is closed for good. */
    data class AccountClosed(
        override val eventId: UUID,
        override val occurredAt: Instant,
        val accountId: UUID,
        val customerId: UUID,
    ) : ReceivedEvent

    /** From transfers: the amount left the source account and reached the destination account. */
    data class TransferCompleted(
        override val eventId: UUID,
        override val occurredAt: Instant,
        val transferId: UUID,
        val sourceAccountId: UUID,
        val destinationAccountId: UUID,
    ) : ReceivedEvent

    /** Any other event type: acknowledged and dropped. */
    data class Ignored(
        override val eventId: UUID,
        override val occurredAt: Instant,
        val eventType: String,
    ) : ReceivedEvent
}
