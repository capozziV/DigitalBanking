package io.github.capozziv.digitalbanking.transfers.bootstrap

import io.github.capozziv.digitalbanking.transfers.adapters.metrics.MicrometerTransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.adapters.tracing.MicrometerSagaTracing
import io.github.capozziv.digitalbanking.transfers.application.RetryBackoff
import io.github.capozziv.digitalbanking.transfers.application.port.AccountsGateway
import io.github.capozziv.digitalbanking.transfers.application.port.CorrelationContext
import io.github.capozziv.digitalbanking.transfers.application.port.CustomerGateway
import io.github.capozziv.digitalbanking.transfers.application.port.DailyLimitGateway
import io.github.capozziv.digitalbanking.transfers.application.port.EventOutbox
import io.github.capozziv.digitalbanking.transfers.application.port.IdGenerator
import io.github.capozziv.digitalbanking.transfers.application.port.ManualResolutionLog
import io.github.capozziv.digitalbanking.transfers.application.port.SagaTracing
import io.github.capozziv.digitalbanking.transfers.application.port.StuckTransferFinder
import io.github.capozziv.digitalbanking.transfers.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.transfers.application.port.TransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.application.port.TransferRepository
import io.github.capozziv.digitalbanking.transfers.application.port.TransferStepLog
import io.github.capozziv.digitalbanking.transfers.application.usecase.CompensateTransferManuallyUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.CountPendingTransfersUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.GetDailyLimitUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.GetTransferUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.ListStuckTransfersUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.RequestTransferUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.ResumeDueTransfersUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.RetryTransferUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.RunTransferSagaUseCase
import io.github.capozziv.digitalbanking.transfers.application.usecase.SagaSettings
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.tracing.Tracer
import io.micrometer.tracing.propagation.Propagator
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.Duration
import java.util.UUID

/** Wires the use cases (plain Kotlin, no Spring) to the adapters. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SagaProperties::class)
class UseCaseConfiguration {
    /**
     * The single clock of the service, used by the use cases and by the outbox writer. It ticks in
     * microseconds, the precision of timestamptz, so an instant written and read back is unchanged.
     */
    @Bean
    fun clock(): Clock = Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000))

    @Bean
    fun sagaSettings(properties: SagaProperties): SagaSettings = properties.toSettings()

    @Bean
    fun retryBackoff(properties: SagaProperties): RetryBackoff = properties.toBackoff()

    /** Spans of the saga; without a tracer (tracing turned off) the no-op one, so the saga runs the same. */
    @Bean
    fun sagaTracing(
        tracer: ObjectProvider<Tracer>,
        propagator: ObjectProvider<Propagator>,
    ): SagaTracing = MicrometerSagaTracing(tracer.getIfAvailable { Tracer.NOOP }, propagator.getIfAvailable { Propagator.NOOP })

    @Bean
    fun transferOutcomeMetrics(registry: MeterRegistry): TransferOutcomeMetrics = MicrometerTransferOutcomeMetrics(registry)

    @Bean
    fun runTransferSagaUseCase(
        transfers: TransferRepository,
        stepLog: TransferStepLog,
        accounts: AccountsGateway,
        dailyLimits: DailyLimitGateway,
        outbox: EventOutbox,
        tx: TransactionRunner,
        backoff: RetryBackoff,
        settings: SagaSettings,
        clock: Clock,
        tracing: SagaTracing,
        metrics: TransferOutcomeMetrics,
    ) = RunTransferSagaUseCase(transfers, stepLog, accounts, dailyLimits, outbox, tx, backoff, settings, clock, tracing, metrics)

    @Bean
    fun requestTransferUseCase(
        transfers: TransferRepository,
        accounts: AccountsGateway,
        customers: CustomerGateway,
        runSaga: RunTransferSagaUseCase,
        ids: IdGenerator,
        settings: SagaSettings,
        clock: Clock,
        tracing: SagaTracing,
    ) = RequestTransferUseCase(transfers, accounts, customers, runSaga, ids, settings, clock, tracing)

    @Bean
    fun getTransferUseCase(transfers: TransferRepository) = GetTransferUseCase(transfers)

    @Bean
    fun countPendingTransfersUseCase(transfers: TransferRepository) = CountPendingTransfersUseCase(transfers)

    @Bean
    fun getDailyLimitUseCase(
        dailyLimits: DailyLimitGateway,
        accounts: AccountsGateway,
        clock: Clock,
    ) = GetDailyLimitUseCase(dailyLimits, accounts, clock)

    @Bean
    fun listStuckTransfersUseCase(finder: StuckTransferFinder) = ListStuckTransfersUseCase(finder)

    /** Each admin retry runs the saga under a new lease owner, like the scheduler's runs. */
    @Bean
    fun retryTransferUseCase(
        transfers: TransferRepository,
        runSaga: RunTransferSagaUseCase,
        correlation: CorrelationContext,
        tracing: SagaTracing,
    ) = RetryTransferUseCase(transfers, runSaga, correlation, tracing) { "admin-retry-${UUID.randomUUID()}" }

    @Bean
    fun compensateTransferManuallyUseCase(
        transfers: TransferRepository,
        resolutions: ManualResolutionLog,
        accounts: AccountsGateway,
        outbox: EventOutbox,
        dailyLimits: DailyLimitGateway,
        tx: TransactionRunner,
        settings: SagaSettings,
        correlation: CorrelationContext,
        clock: Clock,
        metrics: TransferOutcomeMetrics,
    ) = CompensateTransferManuallyUseCase(
        transfers,
        resolutions,
        accounts,
        outbox,
        dailyLimits,
        tx,
        settings,
        correlation,
        clock,
        metrics,
    ) {
        "admin-compensation-${UUID.randomUUID()}"
    }

    /** Every saga run of the scheduler takes the lease under a new owner (see [SchedulerLeaseOwners]). */
    @Bean
    fun resumeDueTransfersUseCase(
        transfers: TransferRepository,
        runSaga: RunTransferSagaUseCase,
        settings: SagaSettings,
        clock: Clock,
        correlation: CorrelationContext,
        tracing: SagaTracing,
    ): ResumeDueTransfersUseCase {
        val owners = SchedulerLeaseOwners()
        return ResumeDueTransfersUseCase(transfers, runSaga, settings, clock, correlation, tracing, owners::next)
    }
}
