package io.github.capozziv.digitalbanking.customer.adapters.messaging

import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Instant
import java.util.UUID

class EventEnvelopeReaderTest {
    private val reader = EventEnvelopeReader()

    private val eventId = UUID.randomUUID()
    private val occurredAt = Instant.parse("2026-12-01T10:15:30.123456Z")
    private val accountId = UUID.randomUUID()
    private val customerId = UUID.randomUUID()
    private val transferId = UUID.randomUUID()
    private val source = UUID.randomUUID()
    private val destination = UUID.randomUUID()

    @Test
    fun `AccountOpened is read with the instant of the envelope`() {
        val body = envelope("AccountOpened", """{"accountId":"$accountId","customerId":"$customerId","type":"GOLD"}""")

        assertThat(reader.read(body)).isEqualTo(ReceivedEvent.AccountOpened(eventId, occurredAt, accountId, customerId))
    }

    @Test
    fun `AccountClosed is read from the accounts payload`() {
        val body =
            envelope("AccountClosed", """{"accountId":"$accountId","customerId":"$customerId","occurredAt":"2026-12-01T10:15:30Z"}""")

        assertThat(reader.read(body)).isEqualTo(ReceivedEvent.AccountClosed(eventId, occurredAt, accountId, customerId))
    }

    @Test
    fun `TransferCompleted is read with both accounts`() {
        val body =
            envelope(
                "TransferCompleted",
                """{"transferId":"$transferId","sourceAccountId":"$source","destinationAccountId":"$destination",""" +
                    """"amount":2500,"description":null}""",
            )

        assertThat(reader.read(body)).isEqualTo(ReceivedEvent.TransferCompleted(eventId, occurredAt, transferId, source, destination))
    }

    @Test
    fun `any other type is ignored without reading its payload`() {
        val body = envelope("LedgerEntryRecorded", """"not an object"""")

        assertThat(reader.read(body)).isEqualTo(ReceivedEvent.Ignored(eventId, occurredAt, "LedgerEntryRecorded"))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "not json",
            "[]",
            """{"eventType":"AccountOpened","occurredAt":"2026-12-01T10:00:00Z","payload":{}}""",
            """{"eventId":"not-a-uuid","eventType":"AccountOpened","occurredAt":"2026-12-01T10:00:00Z","payload":{}}""",
            """{"eventId":"0198a1b2-0000-7000-8000-0000000e0001","occurredAt":"2026-12-01T10:00:00Z","payload":{}}""",
            """{"eventId":"0198a1b2-0000-7000-8000-0000000e0001","eventType":"AccountOpened","payload":{}}""",
            """{"eventId":"0198a1b2-0000-7000-8000-0000000e0001","eventType":"AccountOpened","occurredAt":"yesterday","payload":{}}""",
            """{"eventId":"0198a1b2-0000-7000-8000-0000000e0001","eventType":"AccountOpened","occurredAt":"2026-12-01T10:00:00Z"}""",
            """{"eventId":"0198a1b2-0000-7000-8000-0000000e0001","eventType":"AccountClosed","occurredAt":"2026-12-01T10:00:00Z",""" +
                """"payload":{"accountId":"0198a1b2-0000-7000-8000-000000000001"}}""",
            """{"eventId":"0198a1b2-0000-7000-8000-0000000e0001","eventType":"TransferCompleted","occurredAt":"2026-12-01T10:00:00Z",""" +
                """"payload":{"transferId":"0198a1b2-0000-7000-8000-00000000f001","sourceAccountId":"x","destinationAccountId":"y"}}""",
        ],
    )
    fun `an envelope that cannot be read is malformed`(body: String) {
        assertThatThrownBy { reader.read(body) }.isInstanceOf(MalformedEventException::class.java)
    }

    private fun envelope(
        eventType: String,
        payload: String,
    ) = """{"eventId":"$eventId","eventType":"$eventType","eventVersion":1,"occurredAt":"$occurredAt",""" +
        """"aggregateId":"agg","correlationId":"corr","payload":$payload}"""
}
