package io.github.capozziv.digitalbanking.testing.architecture.samples.bad.application

import io.micrometer.core.instrument.MeterRegistry

class ApplicationWithMicrometerMetrics(
    val registry: MeterRegistry,
)
