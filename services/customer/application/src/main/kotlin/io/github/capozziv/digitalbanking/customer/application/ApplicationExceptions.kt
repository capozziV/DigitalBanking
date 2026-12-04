package io.github.capozziv.digitalbanking.customer.application

import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import java.util.UUID

class CustomerNotFoundException(
    val customerId: UUID,
) : RuntimeException("customer $customerId not found")

class CustomerNotFoundByPhoneException(
    val phone: PhoneNumber,
) : RuntimeException("no customer has the phone $phone")

/** Another customer already has the phone: it is unique among customers. */
class PhoneAlreadyInUseException(
    val phone: PhoneNumber,
) : RuntimeException("the phone $phone is already in use")

/** A service caller (machine token) has no customer of its own: it cannot register one or read "me". */
class CallerHasNoCustomerException : RuntimeException("the caller is not a customer")

/** The contact does not exist or belongs to another customer (the same answer, so ids do not leak). */
class ContactNotFoundException(
    val contactId: UUID,
) : RuntimeException("contact $contactId not found")

/** The recipient cannot be saved as a contact; [reason] is `self` or `no_open_account`. */
class InvalidContactRecipientException(
    val reason: String,
) : RuntimeException("the recipient cannot be a contact: $reason")

/** The customer already has the maximum number of contacts. */
class ContactLimitReachedException : RuntimeException("the contact limit was reached")

/** Thrown by the repository when the owner already has a contact for the recipient (a race between two saves). */
class ContactAlreadyExistsException : RuntimeException("the contact already exists")

/**
 * An event names an account whose owner is not known yet (its AccountOpened has not been consumed). The consumption
 * fails, so the message comes back through the retries of the queue and, if it insists, goes to the DLQ.
 */
class UnknownAccountOwnerException(
    val accountId: UUID,
) : RuntimeException("the owner of account $accountId is not known")

/** The store of the recent counterparts (Redis) did not answer. */
class RecentCounterpartsUnavailableException(
    cause: Throwable,
) : RuntimeException("the recent counterparts are unavailable: ${cause.message}", cause)
