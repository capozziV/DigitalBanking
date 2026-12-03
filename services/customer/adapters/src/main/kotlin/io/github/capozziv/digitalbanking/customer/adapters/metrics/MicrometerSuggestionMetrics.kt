package io.github.capozziv.digitalbanking.customer.adapters.metrics

import io.github.capozziv.digitalbanking.customer.application.port.SuggestionMetrics
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component

/** `customer.suggestions.unavailable`: suggestions answered empty (or a removal skipped) because Redis did not answer. */
@Component
class MicrometerSuggestionMetrics(
    meterRegistry: MeterRegistry,
) : SuggestionMetrics {
    private val unavailable =
        meterRegistry.counter("customer.suggestions.unavailable")

    override fun suggestionsUnavailable() = unavailable.increment()
}
