package io.github.capozziv.digitalbanking.observability

import io.micrometer.observation.Observation
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SpringSecurityObservationPredicateTest {
    private val predicate = SpringSecurityObservationPredicate()

    @Test
    fun `the Spring Security observations are dropped`() {
        listOf(
            "spring.security.filterchains",
            "spring.security.http.secured.requests",
            "spring.security.authentications",
            "spring.security.authorizations",
        ).forEach { assertThat(predicate.test(it, Observation.Context())).describedAs(it).isFalse() }
    }

    @Test
    fun `the other observations are kept`() {
        listOf("http.server.requests", "http.client.requests", "spring.security", "jdbc.query")
            .forEach { assertThat(predicate.test(it, Observation.Context())).describedAs(it).isTrue() }
    }
}
