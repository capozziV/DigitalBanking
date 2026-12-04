package io.github.capozziv.digitalbanking.customer.adapters.web

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import io.github.capozziv.digitalbanking.customer.application.ContactLimitReachedException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.CustomerNotFoundByPhoneException
import io.github.capozziv.digitalbanking.customer.application.CustomerNotFoundException
import io.github.capozziv.digitalbanking.customer.application.InvalidContactRecipientException
import io.github.capozziv.digitalbanking.customer.application.PhoneAlreadyInUseException
import org.slf4j.LoggerFactory
import org.springframework.beans.TypeMismatchException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import tools.jackson.core.JacksonException
import java.net.URI

/** A query parameter that is not a valid phone, found in the web layer (the body is validated by bean validation). */
class InvalidPhoneException(
    val field: String,
) : RuntimeException("$field is not a valid phone")

/** A body field that bean validation cannot check, such as a contact name (checked by the domain after the trim). */
class InvalidFieldException(
    val field: String,
    val reason: String,
) : RuntimeException("$field $reason")

/** A field that failed validation, as listed in `errors` of the validation-error problem. */
data class InvalidField(
    val field: String,
    val message: String,
)

/**
 * Maps the errors of the customer API to Problem Details (RFC 9457) with `type` = `/problems/<slug>`.
 * Extends ResponseEntityExceptionHandler, so the other framework errors (405, 415, ...) are Problem Details
 * too, and Spring Boot backs off its own handler. The 401 and 403 of the security library run ahead of this advice.
 */
@RestControllerAdvice
class ProblemDetailsExceptionHandler : ResponseEntityExceptionHandler() {
    @ExceptionHandler
    fun handle(e: CustomerNotFoundException) = problem(HttpStatus.NOT_FOUND, "customer-not-found", "Customer not found", e.message)

    @ExceptionHandler
    fun handle(e: CustomerNotFoundByPhoneException) =
        problem(HttpStatus.NOT_FOUND, "customer-not-found", "Customer not found", "No customer has this phone")

    @ExceptionHandler
    fun handle(e: PhoneAlreadyInUseException) =
        problem(HttpStatus.CONFLICT, "phone-already-in-use", "Phone already in use", "Another customer already has this phone")

    @ExceptionHandler
    fun handle(e: InvalidPhoneException) =
        badRequest(listOf(InvalidField(e.field, "must be a Brazilian mobile number in E.164, such as +5511987654321")))

    @ExceptionHandler
    fun handle(e: InvalidFieldException) = badRequest(listOf(InvalidField(e.field, e.reason)))

    @ExceptionHandler
    fun handle(e: ContactNotFoundException) =
        problem(HttpStatus.NOT_FOUND, "contact-not-found", "Contact not found", "No contact of the caller has this id")

    @ExceptionHandler
    fun handle(e: InvalidContactRecipientException) =
        problem(
            HttpStatus.UNPROCESSABLE_CONTENT,
            "invalid-contact-recipient",
            "Invalid contact recipient",
            "The recipient cannot be a contact",
        ).also { it.setProperty("reason", e.reason) }

    @ExceptionHandler
    fun handle(e: ContactLimitReachedException) =
        problem(HttpStatus.UNPROCESSABLE_CONTENT, "contact-limit-reached", "Contact limit reached", "The customer already has 100 contacts")

    /**
     * A save lost the race to another save of the same recipient, and the winner was deleted before it could be read:
     * rare, and a repeat settles it.
     */
    @ExceptionHandler
    fun handle(e: ContactAlreadyExistsException) =
        problem(HttpStatus.CONFLICT, "contact-conflict", "Contact conflict", "The contact changed concurrently; repeat the request")

    /** Only a service token has no customer; the route rules already keep it away, so this is a second fence. */
    @ExceptionHandler
    fun handle(e: CallerHasNoCustomerException) =
        problem(HttpStatus.FORBIDDEN, "forbidden", "Forbidden", "The caller is not allowed to perform this operation")

    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> = badRequest(ex.bindingResult.fieldErrors.map { InvalidField(it.field, it.defaultMessage ?: "is invalid") })

    override fun handleMissingServletRequestParameter(
        ex: MissingServletRequestParameterException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> = badRequest(listOf(InvalidField(ex.parameterName, "is required")))

    /** A path variable that does not convert, such as a customer id that is not a UUID. */
    override fun handleTypeMismatch(
        ex: TypeMismatchException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> = badRequest(listOf(InvalidField(ex.propertyName ?: "path", "is invalid")))

    /** Malformed JSON, or a value of the wrong type such as an unknown status. */
    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> {
        val field = ex.jsonPath()
        return badRequest(listOf(if (field != null) InvalidField(field, "is invalid") else InvalidField("body", "is not valid JSON")))
    }

    /**
     * Anything not mapped above is a bug: logged here as ERROR, while the MDC still holds the correlation id,
     * and answered with a generic detail that does not leak the internal message.
     */
    @ExceptionHandler
    fun handle(e: Exception): ProblemDetail {
        log.error("unexpected error", e)
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal error", "An unexpected error occurred")
    }

    private fun badRequest(errors: List<InvalidField>): ResponseEntity<Any> =
        ResponseEntity
            .badRequest()
            .body(
                problem(HttpStatus.BAD_REQUEST, "validation-error", "Validation error", "The request has invalid fields")
                    .also { it.setProperty("errors", errors.map { error -> mapOf("field" to error.field, "message" to error.message) }) },
            )

    private fun problem(
        status: HttpStatus,
        slug: String,
        title: String,
        detail: String?,
    ): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).apply {
            type = URI.create("/problems/$slug")
            this.title = title
        }

    /** Dotted path of the JSON property that failed to bind, or null for malformed JSON. */
    private fun HttpMessageNotReadableException.jsonPath(): String? =
        generateSequence<Throwable>(this) { it.cause }
            .filterIsInstance<JacksonException>()
            .firstOrNull()
            ?.path
            ?.mapNotNull { it.propertyName ?: it.index.takeIf { index -> index >= 0 }?.toString() }
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString(".")

    private companion object {
        val log = LoggerFactory.getLogger(ProblemDetailsExceptionHandler::class.java)
    }
}
