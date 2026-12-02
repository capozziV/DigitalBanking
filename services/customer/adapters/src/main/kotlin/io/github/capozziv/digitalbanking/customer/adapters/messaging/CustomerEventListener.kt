package io.github.capozziv.digitalbanking.customer.adapters.messaging

import io.awspring.cloud.sqs.annotation.SqsListener
import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.usecase.ConsumeAccountEventUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.ConsumeOutcome
import org.slf4j.LoggerFactory
import org.springframework.messaging.handler.annotation.Payload
import org.springframework.stereotype.Component

/**
 * Consumes the FIFO queue of account events (raw delivery: the body is the outbox envelope; the subscription filters
 * AccountOpened and AccountClosed). The message is acknowledged only when consumption returns, which is after the use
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
) {
    @SqsListener(queueNames = [ACCOUNTS_QUEUE], acknowledgementMode = ON_SUCCESS)
    fun onAccountEvent(
        @Payload body: String,
    ) {
        try {
            val event = reader.read(body)
            val type = (event as? ReceivedEvent.Ignored)?.eventType ?: event.javaClass.simpleName
            when (consumeAccountEvent.execute(event)) {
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
        const val ON_SUCCESS = "ON_SUCCESS"

        val log = LoggerFactory.getLogger(CustomerEventListener::class.java)
    }
}
