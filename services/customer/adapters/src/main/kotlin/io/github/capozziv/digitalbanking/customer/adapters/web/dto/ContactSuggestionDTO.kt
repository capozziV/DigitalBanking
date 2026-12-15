package io.github.capozziv.digitalbanking.customer.adapters.web.dto

import com.fasterxml.jackson.annotation.JsonProperty
import io.github.capozziv.digitalbanking.customer.application.usecase.ContactSuggestion
import io.swagger.v3.oas.annotations.media.Schema
import java.util.UUID

/** A person the customer transacted with recently. Never the phone: someone who only sent you money keeps it private. */
data class ContactSuggestionDTO(
    val customerId: UUID,
    @field:Schema(description = "The registered full name of the person")
    val name: String,
    @get:JsonProperty("isContact")
    @field:Schema(name = "isContact", description = "Whether the customer already saved this person as a contact")
    val isContact: Boolean,
) {
    companion object {
        fun from(suggestion: ContactSuggestion) = ContactSuggestionDTO(suggestion.customerId, suggestion.name, suggestion.isContact)
    }
}
