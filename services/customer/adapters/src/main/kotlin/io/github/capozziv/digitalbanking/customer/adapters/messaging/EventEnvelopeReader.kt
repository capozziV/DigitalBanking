package io.github.capozziv.digitalbanking.customer.adapters.messaging

import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID

/** The message body is not an event envelope this service can read; the message must not be acknowledged. */
class MalformedEventException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

/**
 * Reads the outbox envelope (eventId, eventType, eventVersion, occurredAt, …, payload) published by accounts and
 * transfers and decodes the payload of the event types this service keeps. Only the JSON is shared: no type of the
 * producers is used. Every version of these events carries the fields read here.
 */
@Component
class EventEnvelopeReader {
    private val jsonMapper = JsonMapper.builder().build()

    fun read(body: String): ReceivedEvent {
        val envelope =
            try {
                jsonMapper.readTree(body)
            } catch (e: JacksonException) {
                throw MalformedEventException("message body is not JSON", e)
            }
        if (envelope == null || !envelope.isObject) throw MalformedEventException("message body is not a JSON object")
        val eventId = envelope.uuid("eventId")
        val eventType = envelope.text("eventType")
        val occurredAt = envelope.instant("occurredAt")
        return when (eventType) {
            "AccountOpened" -> {
                val payload = envelope.payload()
                ReceivedEvent.AccountOpened(eventId, occurredAt, payload.uuid("accountId"), payload.uuid("customerId"))
            }

            "AccountClosed" -> {
                val payload = envelope.payload()
                ReceivedEvent.AccountClosed(eventId, occurredAt, payload.uuid("accountId"), payload.uuid("customerId"))
            }

            "TransferCompleted" -> {
                val payload = envelope.payload()
                ReceivedEvent.TransferCompleted(
                    eventId = eventId,
                    occurredAt = occurredAt,
                    transferId = payload.uuid("transferId"),
                    sourceAccountId = payload.uuid("sourceAccountId"),
                    destinationAccountId = payload.uuid("destinationAccountId"),
                )
            }

            else -> {
                ReceivedEvent.Ignored(eventId, occurredAt, eventType)
            }
        }
    }

    private fun JsonNode.payload(): JsonNode =
        get("payload")?.takeIf { it.isObject } ?: throw MalformedEventException("envelope has no payload object")

    private fun JsonNode.text(field: String): String =
        get(field)?.takeIf { it.isString && it.asString().isNotBlank() }?.asString()
            ?: throw MalformedEventException("field '$field' is missing or not a string")

    private fun JsonNode.uuid(field: String): UUID {
        val value = text(field)
        return try {
            UUID.fromString(value)
        } catch (e: IllegalArgumentException) {
            throw MalformedEventException("field '$field' is not a UUID", e)
        }
    }

    private fun JsonNode.instant(field: String): Instant {
        val value = text(field)
        return try {
            Instant.parse(value)
        } catch (e: DateTimeParseException) {
            throw MalformedEventException("field '$field' is not an ISO-8601 instant", e)
        }
    }
}
