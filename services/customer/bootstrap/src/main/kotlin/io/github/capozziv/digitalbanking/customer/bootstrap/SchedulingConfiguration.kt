package io.github.capozziv.digitalbanking.customer.bootstrap

import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling

/** Turns on `@Scheduled` for the service (the outbox relay turns it on too; the DLQ depth refresh needs it without the relay). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfiguration
