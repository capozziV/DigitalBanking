package io.github.capozziv.digitalbanking.customer.adapters.web

import io.github.capozziv.digitalbanking.customer.adapters.web.dto.ContactDTO
import io.github.capozziv.digitalbanking.customer.adapters.web.dto.RenameContactDTO
import io.github.capozziv.digitalbanking.customer.adapters.web.dto.SaveContactDTO
import io.github.capozziv.digitalbanking.customer.application.usecase.DeleteContactUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.ListContactsUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.RenameContactUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.SaveContactUseCase
import io.github.capozziv.digitalbanking.customer.domain.ContactName
import io.github.capozziv.digitalbanking.security.currentCaller
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** The contacts of the customer of the token: the owner is always the `sub`, never a parameter. */
@RestController
@RequestMapping("/customers/me/contacts")
class ContactController(
    private val saveContact: SaveContactUseCase,
    private val listContacts: ListContactsUseCase,
    private val renameContact: RenameContactUseCase,
    private val deleteContact: DeleteContactUseCase,
) {
    @Operation(summary = "The contacts of the customer of the token, ordered by name ignoring case")
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "The contacts, with the current full name and phone of each recipient",
            content = [Content(mediaType = "application/json", array = ArraySchema(schema = Schema(implementation = ContactDTO::class)))],
        ),
    )
    @GetMapping
    fun list(): List<ContactDTO> = listContacts.execute(currentCaller()).map(ContactDTO::from)

    @Operation(summary = "Save a customer as a contact; idempotent by the recipient (the name of an existing contact is kept)")
    @ApiResponses(
        ApiResponse(
            responseCode = "201",
            description = "Contact saved",
            content = [Content(mediaType = "application/json", schema = Schema(implementation = ContactDTO::class))],
        ),
        ApiResponse(
            responseCode = "200",
            description = "The recipient was already a contact: the stored contact, unchanged",
            content = [Content(mediaType = "application/json", schema = Schema(implementation = ContactDTO::class))],
        ),
        ApiResponse(responseCode = "400", description = ApiDocs.VALIDATION_ERROR + " (the name has 1 to 40 characters)"),
        ApiResponse(responseCode = "404", description = ApiDocs.NOT_FOUND + ": the user has not registered yet"),
        ApiResponse(
            responseCode = "409",
            description = ApiDocs.CONTACT_CONFLICT,
        ),
        ApiResponse(
            responseCode = "422",
            description = ApiDocs.INVALID_CONTACT_RECIPIENT + "; " + ApiDocs.CONTACT_LIMIT_REACHED,
        ),
    )
    @PostMapping
    fun save(
        @Valid @RequestBody request: SaveContactDTO,
    ): ResponseEntity<ContactDTO> {
        val result = saveContact.execute(currentCaller(), checkNotNull(request.recipientCustomerId), parseName(request.name))
        val body = ContactDTO.from(result.view)
        return if (result.created) ResponseEntity.status(201).body(body) else ResponseEntity.ok(body)
    }

    @Operation(summary = "Rename a contact of the customer of the token")
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "The renamed contact",
            content = [Content(mediaType = "application/json", schema = Schema(implementation = ContactDTO::class))],
        ),
        ApiResponse(responseCode = "400", description = ApiDocs.VALIDATION_ERROR + " (the name has 1 to 40 characters)"),
        ApiResponse(responseCode = "404", description = ApiDocs.CONTACT_NOT_FOUND),
    )
    @PatchMapping("/{id}")
    fun rename(
        @PathVariable id: UUID,
        @Valid @RequestBody request: RenameContactDTO,
    ): ContactDTO = ContactDTO.from(renameContact.execute(currentCaller(), id, parseName(request.name)))

    @Operation(summary = "Delete a contact of the customer of the token")
    @ApiResponses(
        ApiResponse(responseCode = "204", description = "Contact deleted"),
        ApiResponse(responseCode = "404", description = ApiDocs.CONTACT_NOT_FOUND + " (also when it was already deleted)"),
    )
    @DeleteMapping("/{id}")
    fun delete(
        @PathVariable id: UUID,
    ): ResponseEntity<Void> {
        deleteContact.execute(currentCaller(), id)
        return ResponseEntity.noContent().build()
    }

    /** The domain rule (1 to 40 characters after the trim) as a field error of the request, never a 500. */
    private fun parseName(raw: String?): String =
        try {
            ContactName(checkNotNull(raw)).value
        } catch (e: IllegalArgumentException) {
            throw InvalidFieldException("name", "must have 1 to ${ContactName.MAX_LENGTH} characters").also { it.initCause(e) }
        }
}
