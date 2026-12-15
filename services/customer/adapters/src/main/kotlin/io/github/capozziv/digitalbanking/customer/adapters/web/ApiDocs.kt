package io.github.capozziv.digitalbanking.customer.adapters.web

/** Texts shared by the OpenAPI annotations of the controllers. */
internal object ApiDocs {
    const val NOT_FOUND = "/problems/customer-not-found"
    const val CONTACT_NOT_FOUND = "/problems/contact-not-found: no contact of the caller has this id"
    const val CONTACT_CONFLICT = "/problems/contact-conflict: a concurrent change of the same contact; repeat the request"
    const val INVALID_CONTACT_RECIPIENT =
        "/problems/invalid-contact-recipient: the recipient is the caller (`reason` self) or has no open account (`reason` no_open_account)"
    const val CONTACT_LIMIT_REACHED = "/problems/contact-limit-reached: the caller already has 100 contacts"
    const val VALIDATION_ERROR = "/problems/validation-error: invalid path or body fields, listed in `errors`"
}
