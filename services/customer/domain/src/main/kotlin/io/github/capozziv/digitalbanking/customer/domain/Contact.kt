package io.github.capozziv.digitalbanking.customer.domain

import java.time.Instant
import java.util.UUID

/** A saved recipient of a customer: the owner names another customer to find them quickly. */
data class Contact(
    val id: UUID,
    val ownerCustomerId: UUID,
    val recipientCustomerId: UUID,
    val name: ContactName,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    fun rename(
        name: ContactName,
        at: Instant,
    ): Contact = copy(name = name, updatedAt = at)
}
