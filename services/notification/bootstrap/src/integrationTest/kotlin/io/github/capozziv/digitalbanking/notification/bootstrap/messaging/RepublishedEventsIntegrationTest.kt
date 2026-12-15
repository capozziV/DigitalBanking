package io.github.capozziv.digitalbanking.notification.bootstrap.messaging

import io.github.capozziv.digitalbanking.notification.application.ReceivedEvent
import io.github.capozziv.digitalbanking.notification.application.usecase.ConsumeEventUseCase
import io.github.capozziv.digitalbanking.notification.application.usecase.ConsumeOutcome
import io.github.capozziv.digitalbanking.notification.bootstrap.NotificationIntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

/**
 * The accounts outbox republishes every AccountOpened and AccountClosed (V12, issue 274) with the original event ids, so the
 * customer service can learn the owner of each account. The notification service receives them again: it must not notify twice.
 */
class RepublishedEventsIntegrationTest : NotificationIntegrationTest() {
    @Autowired
    private lateinit var consumeEvent: ConsumeEventUseCase

    private fun notificationsOf(customerId: UUID): List<String> =
        ownerJdbc
            .sql("select kind from notifications where customer_id = :id order by kind")
            .param("id", customerId)
            .query(String::class.java)
            .list()
            .filterNotNull()

    private fun processedRows(eventId: UUID): Long =
        ownerJdbc
            .sql("select count(*) from processed_events where event_id = :id")
            .param("id", eventId)
            .query(Long::class.java)
            .single()

    @Test
    fun `the same AccountOpened delivered again does not create a second welcome notification`() {
        val customerId = UUID.randomUUID()
        val event = ReceivedEvent.AccountOpened(UUID.randomUUID(), UUID.randomUUID(), customerId, "STANDARD")

        assertThat(consumeEvent.execute(event)).isEqualTo(ConsumeOutcome.PROCESSED)
        assertThat(consumeEvent.execute(event)).isEqualTo(ConsumeOutcome.DUPLICATE)

        assertThat(notificationsOf(customerId)).containsExactly("WELCOME")
        assertThat(processedRows(event.eventId)).isEqualTo(1)
    }

    @Test
    fun `the same AccountClosed delivered again does not create a second closing notification`() {
        val customerId = UUID.randomUUID()
        val event = ReceivedEvent.AccountClosed(UUID.randomUUID(), UUID.randomUUID(), customerId)

        assertThat(consumeEvent.execute(event)).isEqualTo(ConsumeOutcome.PROCESSED)
        assertThat(consumeEvent.execute(event)).isEqualTo(ConsumeOutcome.DUPLICATE)

        assertThat(notificationsOf(customerId)).containsExactly("ACCOUNT_CLOSED")
        assertThat(processedRows(event.eventId)).isEqualTo(1)
    }
}
