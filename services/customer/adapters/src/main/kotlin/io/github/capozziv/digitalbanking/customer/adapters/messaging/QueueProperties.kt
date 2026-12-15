package io.github.capozziv.digitalbanking.customer.adapters.messaging

import org.springframework.boot.context.properties.ConfigurationProperties

/** Names of the queues this service consumes and of their DLQs (`customer.queues.*`). */
@ConfigurationProperties("customer.queues")
data class QueueProperties(
    val accounts: String,
    val transfers: String,
    val accountsDlq: String,
    val transfersDlq: String,
) {
    val deadLetterQueues: List<String> get() = listOf(accountsDlq, transfersDlq)
}
