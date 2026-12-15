package io.github.capozziv.digitalbanking.customer.adapters.messaging

import io.awspring.cloud.sqs.annotation.SqsListener
import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.usecase.ConsumeAccountEventUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.ConsumeOutcome
import io.github.capozziv.digitalbanking.customer.application.usecase.RecordTransferCounterpartsUseCase
import org.slf4j.LoggerFactory
import org.springframework.messaging.handler.annotation.Payload
import org.springframework.stereotype.Component

/**
 * Consumes the FIFO queues of account events and of transfer events (raw delivery: the body is the outbox envelope;
 * the subscriptions filter AccountOpened and AccountClosed, and TransferCompleted). The message is acknowledged only when consumption returns, which is after the use
 * case's transaction committed; any exception leaves it in the queue, and the redrive policy sends it to the DLQ after
 * the last receive.
 *
 * The correlation ID (`correlationId` message attribute) is put in the MDC by `CorrelationIdSqsMessageInterceptor`
 * (`libs/observabilidade`), which keeps it after a failure for the container's error line: this listener must not
 * clear it.
 */
@Component
class CustomerEventListener(
    private val reader: EventEnvelopeReader,
    private val consumeAccountEvent: ConsumeAccountEventUseCase,
    private val recordTransferCounterparts: RecordTransferCounterpartsUseCase,
) {
    @SqsListener(queueNames = [ACCOUNTS_QUEUE], acknowledgementMode = ON_SUCCESS)
    fun onAccountEvent(
        @Payload body: String,
    ) = consume(body) { event -> consumeAccountEvent.execute(event) }

    /**
     * The transfers queue (the subscription filters TransferCompleted). The owner of an account not known yet, or Redis
     * not answering, fails the consumption: the message comes back until it can be recorded.
     */
    @SqsListener(queueNames = [TRANSFERS_QUEUE], acknowledgementMode = ON_SUCCESS)
    fun onTransferEvent(
        @Payload body: String,
    ) = consume(body) { event ->
        if (event is ReceivedEvent.TransferCompleted) {
            recordTransferCounterparts.execute(event)
            ConsumeOutcome.PROCESSED
        } else {
            ConsumeOutcome.IGNORED
        }
    }

    private fun consume(
        body: String,
        handle: (ReceivedEvent) -> ConsumeOutcome,
    ) {
        try {
            val event = reader.read(body)
            val type = (event as? ReceivedEvent.Ignored)?.eventType ?: event.javaClass.simpleName
            when (handle(event)) {
                ConsumeOutcome.PROCESSED -> log.info("event {} {} processed", type, event.eventId)
                ConsumeOutcome.IGNORED -> log.info("event {} {} ignored: type not kept", type, event.eventId)
            }
        } catch (e: Exception) {
            // Only the message: the container's ERROR line that follows carries the stack trace.
            log.warn("failed to consume message; it returns to the queue: {}", e.toString())
            throw e
        }
    }

    private companion object {
        const val ACCOUNTS_QUEUE = "\${customer.queues.accounts}"
        const val TRANSFERS_QUEUE = "\${customer.queues.transfers}"
        const val ON_SUCCESS = "ON_SUCCESS"

        val log = LoggerFactory.getLogger(CustomerEventListener::class.java)
    }
}
