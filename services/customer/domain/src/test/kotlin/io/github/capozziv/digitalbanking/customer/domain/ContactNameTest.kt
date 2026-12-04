package io.github.capozziv.digitalbanking.customer.domain

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ContactNameTest {
    @Test
    fun `surrounding whitespace is trimmed`() {
        assertThat(ContactName("  Ana  ").value).isEqualTo("Ana")
    }

    @Test
    fun `empty and blank names are rejected`() {
        assertThatThrownBy { ContactName("") }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { ContactName("   ") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `forty characters pass and forty one are rejected`() {
        assertThat(ContactName("a".repeat(40)).value).hasSize(40)
        assertThatThrownBy { ContactName("a".repeat(41)) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `the length is counted after the trim`() {
        assertThat(ContactName(" " + "a".repeat(40) + " ").value).hasSize(40)
    }

    @Test
    fun `rename changes the name and the update time only`() {
        val created = Instant.parse("2026-12-01T10:00:00Z")
        val contact = Contact(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), ContactName("Ana"), created, created)
        val later = created.plusSeconds(60)

        val renamed = contact.rename(ContactName("Ana Souza"), later)

        assertThat(renamed).isEqualTo(contact.copy(name = ContactName("Ana Souza"), updatedAt = later))
    }
}
