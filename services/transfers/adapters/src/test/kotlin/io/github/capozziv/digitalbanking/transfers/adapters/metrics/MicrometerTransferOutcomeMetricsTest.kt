package io.github.capozziv.digitalbanking.transfers.adapters.metrics

import io.github.capozziv.digitalbanking.transfers.domain.StepOutcome
import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import io.micrometer.core.instrument.Meter
import io.micrometer.core.instrument.config.MeterFilter
import io.micrometer.core.instrument.distribution.DistributionStatisticConfig
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration

class MicrometerTransferOutcomeMetricsTest {
    /** Whether each meter publishes its histogram, as the registry sees its configuration. */
    private val publishesHistogram = mutableMapOf<String, Boolean>()
    private val registry =
        SimpleMeterRegistry().apply {
            config().meterFilter(
                object : MeterFilter {
                    override fun configure(
                        id: Meter.Id,
                        config: DistributionStatisticConfig,
                    ): DistributionStatisticConfig {
                        publishesHistogram[id.name] = config.isPercentileHistogram == true
                        return config
                    }
                },
            )
        }
    private val metrics = MicrometerTransferOutcomeMetrics(registry)

    private fun finishedCount(
        status: String,
        reason: String,
    ): Double =
        registry
            .find(MicrometerTransferOutcomeMetrics.FINISHED)
            .tags("status", status, "reason", reason)
            .counter()
            ?.count() ?: 0.0

    @Test
    fun `completed has reason none`() {
        metrics.finished(TransferStatus.COMPLETED, null, Duration.ofSeconds(2))

        assertThat(finishedCount("COMPLETED", "none")).isEqualTo(1.0)
    }

    @Test
    fun `failed counts the known reason`() {
        metrics.finished(TransferStatus.FAILED, StepOutcome.DAILY_LIMIT_EXCEEDED, Duration.ofSeconds(1))
        metrics.finished(TransferStatus.FAILED, StepOutcome.DAILY_LIMIT_EXCEEDED, Duration.ofSeconds(1))

        assertThat(finishedCount("FAILED", "daily-limit-exceeded")).isEqualTo(2.0)
    }

    @Test
    fun `compensated counts the refusal of the credit`() {
        metrics.finished(TransferStatus.COMPENSATED, "account-closed", Duration.ofSeconds(1))

        assertThat(finishedCount("COMPENSATED", "account-closed")).isEqualTo(1.0)
    }

    @Test
    fun `compensated by an admin counts its own reason, not other`() {
        metrics.finished(TransferStatus.COMPENSATED, "manual-compensation", Duration.ofSeconds(1))

        assertThat(finishedCount("COMPENSATED", "manual-compensation")).isEqualTo(1.0)
    }

    @Test
    fun `unknown reason becomes other`() {
        metrics.finished(TransferStatus.FAILED, "http-418", Duration.ofSeconds(1))
        metrics.finished(TransferStatus.COMPENSATED, "some-new-problem", Duration.ofSeconds(1))

        assertThat(finishedCount("FAILED", "other")).isEqualTo(1.0)
        assertThat(finishedCount("COMPENSATED", "other")).isEqualTo(1.0)
        assertThat(registry.find(MicrometerTransferOutcomeMetrics.FINISHED).counters().map { it.id.getTag("reason") })
            .containsOnly("other")
    }

    @Test
    fun `compensated without a reason has reason none`() {
        // A debit confirmed after the deadline is put back without a recorded reason.
        metrics.finished(TransferStatus.COMPENSATED, null, Duration.ofSeconds(1))

        assertThat(finishedCount("COMPENSATED", "none")).isEqualTo(1.0)
    }

    @Test
    fun `saga duration is timed by status with a published histogram`() {
        metrics.finished(TransferStatus.COMPLETED, null, Duration.ofMillis(1_500))
        metrics.finished(TransferStatus.FAILED, StepOutcome.INSUFFICIENT_AVAILABLE_BALANCE, Duration.ofMillis(300))

        val completed = registry.find(MicrometerTransferOutcomeMetrics.SAGA_DURATION).tags("status", "COMPLETED").timer()!!
        assertThat(completed.count()).isEqualTo(1)
        assertThat(completed.totalTime(java.util.concurrent.TimeUnit.MILLISECONDS)).isEqualTo(1_500.0)
        assertThat(completed.id.tags.map { it.key }).containsExactly("status")
        assertThat(publishesHistogram[MicrometerTransferOutcomeMetrics.SAGA_DURATION]).isTrue()
        assertThat(
            registry
                .find(MicrometerTransferOutcomeMetrics.SAGA_DURATION)
                .tags("status", "FAILED")
                .timer()!!
                .count(),
        ).isEqualTo(1)
    }
}
