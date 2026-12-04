package io.github.capozziv.digitalbanking.customer.adapters.web

import io.github.capozziv.digitalbanking.customer.adapters.web.dto.ContactSuggestionDTO
import io.github.capozziv.digitalbanking.customer.application.usecase.ListContactSuggestionsUseCase
import io.github.capozziv.digitalbanking.security.currentCaller
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** The contact suggestions of the customer of the token: the owner is always the `sub`, never a parameter. */
@RestController
class SuggestionController(
    private val listSuggestions: ListContactSuggestionsUseCase,
) {
    @Operation(
        summary =
            "The people the customer of the token transacted with last, the most recent first: up to five, only with an open " +
                "account, without the phone",
    )
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "The suggestions; an empty list when there are none or when they are unavailable for now",
            content = [
                Content(mediaType = "application/json", array = ArraySchema(schema = Schema(implementation = ContactSuggestionDTO::class))),
            ],
        ),
    )
    @GetMapping("/customers/me/suggestions")
    fun list(): List<ContactSuggestionDTO> = listSuggestions.execute(currentCaller()).map(ContactSuggestionDTO::from)
}
