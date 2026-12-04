package io.github.capozziv.digitalbanking.customer.domain

/** The name a customer gives to a contact: 1 to 40 characters after the trim. */
@JvmInline
value class ContactName private constructor(
    val value: String,
) {
    companion object {
        const val MAX_LENGTH = 40

        operator fun invoke(raw: String): ContactName {
            val trimmed = raw.trim()
            require(trimmed.length in 1..MAX_LENGTH) { "contact name must have 1 to $MAX_LENGTH characters" }
            return ContactName(trimmed)
        }
    }

    override fun toString(): String = value
}
