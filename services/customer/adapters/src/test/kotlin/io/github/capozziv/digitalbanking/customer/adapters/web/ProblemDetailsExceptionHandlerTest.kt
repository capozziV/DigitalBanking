package io.github.capozziv.digitalbanking.customer.adapters.web

import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.net.URI

/** Errors no request can provoke on purpose (they need a race), checked on the handler itself. */
class ProblemDetailsExceptionHandlerTest {
    private val handler = ProblemDetailsExceptionHandler()

    @Test
    fun `a save that lost the race to a contact deleted in the meantime is a conflict, not a 500`() {
        val problem = handler.handle(ContactAlreadyExistsException())

        assertThat(problem.status).isEqualTo(409)
        assertThat(problem.type).isEqualTo(URI.create("/problems/contact-conflict"))
    }
}
