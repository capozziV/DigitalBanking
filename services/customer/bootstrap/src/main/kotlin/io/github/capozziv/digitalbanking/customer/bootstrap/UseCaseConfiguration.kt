package io.github.capozziv.digitalbanking.customer.bootstrap

import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.CustomerRepository
import io.github.capozziv.digitalbanking.customer.application.port.EventOutbox
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.application.port.SuggestionMetrics
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.customer.application.usecase.ChangeCustomerStatusUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.ChangePhoneUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.ConsumeAccountEventUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.DeleteContactUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.FindCustomerByPhoneUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.GetCustomerUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.GetOwnCustomerUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.ListContactSuggestionsUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.ListContactsUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.RecordTransferCounterpartsUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.RegisterCustomerUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.RenameContactUseCase
import io.github.capozziv.digitalbanking.customer.application.usecase.SaveContactUseCase
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.Duration

/** Wires the use cases (plain Kotlin, no Spring) to the adapters. */
@Configuration(proxyBeanMethods = false)
class UseCaseConfiguration {
    /**
     * The single clock of the service, used by the use cases and by the outbox writer. It ticks in
     * microseconds, the precision of timestamptz, so an instant written and read back is unchanged.
     */
    @Bean
    fun clock(): Clock = Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000))

    @Bean
    fun registerCustomerUseCase(
        customers: CustomerRepository,
        outbox: EventOutbox,
        tx: TransactionRunner,
        clock: Clock,
    ) = RegisterCustomerUseCase(customers, outbox, tx, clock)

    @Bean
    fun changePhoneUseCase(
        customers: CustomerRepository,
        outbox: EventOutbox,
        tx: TransactionRunner,
        clock: Clock,
    ) = ChangePhoneUseCase(customers, outbox, tx, clock)

    @Bean
    fun findCustomerByPhoneUseCase(
        customers: CustomerRepository,
        tx: TransactionRunner,
    ) = FindCustomerByPhoneUseCase(customers, tx)

    @Bean
    fun getCustomerUseCase(
        customers: CustomerRepository,
        tx: TransactionRunner,
    ) = GetCustomerUseCase(customers, tx)

    @Bean
    fun getOwnCustomerUseCase(getCustomer: GetCustomerUseCase) = GetOwnCustomerUseCase(getCustomer)

    @Bean
    fun changeCustomerStatusUseCase(
        customers: CustomerRepository,
        outbox: EventOutbox,
        tx: TransactionRunner,
        clock: Clock,
    ) = ChangeCustomerStatusUseCase(customers, outbox, tx, clock)

    @Bean
    fun saveContactUseCase(
        customers: CustomerRepository,
        contacts: ContactRepository,
        accountOwners: AccountOwnerRepository,
        tx: TransactionRunner,
        clock: Clock,
    ) = SaveContactUseCase(customers, contacts, accountOwners, tx, clock)

    @Bean
    fun listContactsUseCase(
        contacts: ContactRepository,
        tx: TransactionRunner,
    ) = ListContactsUseCase(contacts, tx)

    @Bean
    fun renameContactUseCase(
        contacts: ContactRepository,
        tx: TransactionRunner,
        clock: Clock,
    ) = RenameContactUseCase(contacts, tx, clock)

    @Bean
    fun deleteContactUseCase(
        contacts: ContactRepository,
        tx: TransactionRunner,
    ) = DeleteContactUseCase(contacts, tx)

    @Bean
    fun consumeAccountEventUseCase(
        customers: CustomerRepository,
        accountOwners: AccountOwnerRepository,
        contacts: ContactRepository,
        tx: TransactionRunner,
    ) = ConsumeAccountEventUseCase(customers, accountOwners, contacts, tx)

    @Bean
    fun recordTransferCounterpartsUseCase(
        accountOwners: AccountOwnerRepository,
        store: RecentCounterpartStore,
        tx: TransactionRunner,
    ) = RecordTransferCounterpartsUseCase(accountOwners, store, tx)

    @Bean
    fun listContactSuggestionsUseCase(
        customers: CustomerRepository,
        accountOwners: AccountOwnerRepository,
        contacts: ContactRepository,
        store: RecentCounterpartStore,
        metrics: SuggestionMetrics,
        tx: TransactionRunner,
    ) = ListContactSuggestionsUseCase(customers, accountOwners, contacts, store, metrics, tx)
}
