package io.github.capozziv.digitalbanking.observability

import io.micrometer.observation.Observation
import io.micrometer.observation.ObservationPredicate

/**
 * Keeps the Spring Security observations (`spring.security.filterchains`, `...http.secured.requests`,
 * `...authentications`, `...authorizations`) out of the traces: each authenticated request would add around ten spans
 * (one per filter chain step, authentication and authorization), about three times the spans of all the work of a
 * transfer. The `http.server.requests` span, which carries the status and the route, stays.
 */
class SpringSecurityObservationPredicate : ObservationPredicate {
    override fun test(
        name: String,
        context: Observation.Context,
    ): Boolean = !name.startsWith(SPRING_SECURITY_PREFIX)

    private companion object {
        const val SPRING_SECURITY_PREFIX = "spring.security."
    }
}
