package io.github.capozziv.digitalbanking.observability

import io.micrometer.observation.Observation
import io.micrometer.observation.ObservationPredicate

/**
 * Keeps `@Scheduled` executions out of the observations: each one would be a trace of its own, and the outbox relay
 * alone runs twice a second in each service, far more traces than the X-Ray free tier and the cost ceiling allow.
 * Only the observation of the task is dropped, which also drops its `tasks.scheduled.execution` timer (nothing uses
 * it). Spans opened inside the task (the outbox publication, the resumed saga) are created apart from this observation
 * and are exported as before, each in its own trace.
 */
class ScheduledTaskObservationPredicate : ObservationPredicate {
    override fun test(
        name: String,
        context: Observation.Context,
    ): Boolean = name != SCHEDULED_TASK_OBSERVATION

    companion object {
        const val SCHEDULED_TASK_OBSERVATION = "tasks.scheduled.execution"
    }
}
