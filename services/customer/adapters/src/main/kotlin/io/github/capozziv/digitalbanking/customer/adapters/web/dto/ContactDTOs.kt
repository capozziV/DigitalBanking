package io.github.capozziv.digitalbanking.customer.adapters.web.dto

import io.github.capozziv.digitalbanking.customer.application.port.ContactView
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotNull
import java.util.UUID

// Request fields are nullable so that a missing value reaches bean validation and becomes a field error. The name is
// checked by the domain after the trim (ContactName), so the length is only documented here.

data class SaveContactDTO(
    @field:NotNull val recipientCustomerId: UUID?,
    @field:NotNull
    @field:Schema(description = NAME_DESCRIPTION, minLength = 1, maxLength = ContactName.MAX_LENGTH)
    val name: String?,
) {
    companion object {
        const val NAME_DESCRIPTION = "1 to 40 characters after removing the spaces at both ends"
    }
}

data class RenameContactDTO(
    @field:NotNull
    @field:Schema(description = SaveContactDTO.NAME_DESCRIPTION, minLength = 1, maxLength = ContactName.MAX_LENGTH)
    val name: String?,
)

/** A contact of the caller with the current full name and phone of the recipient (both read from the customer). */
data class ContactDTO(
    val id: UUID,
    val recipientCustomerId: UUID,
    val name: String,
    val recipientName: String,
    val phone: String,
) {
    companion object {
        fun from(view: ContactView) =
            ContactDTO(
                id = view.contact.id,
                recipientCustomerId = view.contact.recipientCustomerId,
                name = view.contact.name.value,
                recipientName = view.recipientName,
                phone = view.recipientPhone.value,
            )
    }
}
