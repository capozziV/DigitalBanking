package io.github.capozziv.digitalbanking.customer.adapters.metrics

import io.github.capozziv.digitalbanking.customer.application.port.SuggestionMetrics
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component

/**
 * `customer.suggestions.unavailable`: suggestions answered empty because Redis did not answer.
 * `customer.suggestions.cleanup.failures`: counterparts without an open account left in Redis because the removal failed.
 */
@Component
class MicrometerSuggestionMetrics(
    meterRegistry: MeterRegistry,
) : SuggestionMetrics {
    private val unavailable =
        meterRegistry.counter("customer.suggestions.unavailable")

    private val cleanupFailures =
        meterRegistry.counter("customer.suggestions.cleanup.failures")

    override fun suggestionsUnavailable() = unavailable.increment()

    override fun suggestionsCleanupFailed() = cleanupFailures.increment()
}
