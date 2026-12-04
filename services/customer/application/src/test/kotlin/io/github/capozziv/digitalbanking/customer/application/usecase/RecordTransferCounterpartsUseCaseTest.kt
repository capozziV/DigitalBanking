package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.ReceivedEvent
import io.github.capozziv.digitalbanking.customer.application.RecentCounterpartsUnavailableException
import io.github.capozziv.digitalbanking.customer.application.UnknownAccountOwnerException
import io.github.capozziv.digitalbanking.customer.application.fake.DirectTransactionRunner
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryRecentCounterpartStore
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class RecordTransferCounterpartsUseCaseTest {
    private val owners = InMemoryAccountOwnerRepository()
    private val store = InMemoryRecentCounterpartStore()
    private val record = RecordTransferCounterpartsUseCase(owners, store, DirectTransactionRunner())
    private val start = Instant.parse("2026-12-01T10:00:00Z")

    /** A customer with an open account; returns the customer and the account. */
    private fun customerWithAccount(): Pair<UUID, UUID> {
        val customer = UUID.randomUUID()
        val account = UUID.randomUUID()
        owners.recordOpened(account, customer)
        return customer to account
    }

    private fun completed(
        source: UUID,
        destination: UUID,
        at: Instant,
    ) = ReceivedEvent.TransferCompleted(UUID.randomUUID(), at, UUID.randomUUID(), source, destination)

    @Test
    fun `a completed transfer records each customer as the most recent counterpart of the other`() {
        val (ana, anaAccount) = customerWithAccount()
        val (bia, biaAccount) = customerWithAccount()

        record.execute(completed(anaAccount, biaAccount, start))

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(bia)
        assertThat(store.recent(bia, 20).map { it.customerId }).containsExactly(ana)
    }

    @Test
    fun `a transfer to an account whose owner is not known yet fails, so the message comes back, and records nothing`() {
        val (ana, anaAccount) = customerWithAccount()
        val unknownAccount = UUID.randomUUID()

        assertThatThrownBy { record.execute(completed(anaAccount, unknownAccount, start)) }
            .isInstanceOf(UnknownAccountOwnerException::class.java)
            .hasMessageContaining(unknownAccount.toString())
        assertThat(store.recent(ana, 20).map { it.customerId }).isEmpty()
    }

    @Test
    fun `a transfer from an account whose owner is not known yet fails and records nothing`() {
        val (bia, biaAccount) = customerWithAccount()

        assertThatThrownBy { record.execute(completed(UUID.randomUUID(), biaAccount, start)) }
            .isInstanceOf(UnknownAccountOwnerException::class.java)
        assertThat(store.recent(bia, 20).map { it.customerId }).isEmpty()
    }

    @Test
    fun `a transfer between two accounts of the same customer records nothing`() {
        val ana = UUID.randomUUID()
        val (first, second) = UUID.randomUUID() to UUID.randomUUID()
        owners.recordOpened(first, ana)
        owners.recordOpened(second, ana)

        record.execute(completed(first, second, start))

        assertThat(store.recent(ana, 20).map { it.customerId }).isEmpty()
    }

    @Test
    fun `the same event delivered again keeps the order`() {
        val (ana, anaAccount) = customerWithAccount()
        val (bia, biaAccount) = customerWithAccount()
        val (caio, caioAccount) = customerWithAccount()
        val toBia = completed(anaAccount, biaAccount, start)
        record.execute(toBia)
        record.execute(completed(anaAccount, caioAccount, start.plusSeconds(60)))

        record.execute(toBia)

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(caio, bia)
    }

    @Test
    fun `an event older than the last one with that person does not move the person down`() {
        val (ana, anaAccount) = customerWithAccount()
        val (bia, biaAccount) = customerWithAccount()
        val (caio, caioAccount) = customerWithAccount()
        record.execute(completed(anaAccount, caioAccount, start.plusSeconds(60)))
        record.execute(completed(biaAccount, anaAccount, start.plusSeconds(120)))

        // An old transfer with Bia, consumed late (another message group).
        record.execute(completed(anaAccount, biaAccount, start))

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(bia, caio)
    }

    @Test
    fun `the instant recorded is the one of the event, not of the consumption`() {
        val (ana, anaAccount) = customerWithAccount()
        val (bia, biaAccount) = customerWithAccount()
        val (caio, caioAccount) = customerWithAccount()
        // Consumed first, but it happened later.
        record.execute(completed(anaAccount, biaAccount, start.plusSeconds(60)))
        record.execute(completed(anaAccount, caioAccount, start))

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(bia, caio)
    }

    @Test
    fun `a failure after the first direction is recorded is safe to retry, both directions end right and the order holds`() {
        val (ana, anaAccount) = customerWithAccount()
        val (bia, biaAccount) = customerWithAccount()
        val (caio, caioAccount) = customerWithAccount()
        record.execute(completed(anaAccount, caioAccount, start))
        val toBia = completed(anaAccount, biaAccount, start.plusSeconds(60))
        // The 3rd and 4th calls of record are the two directions of the transfer with Bia; the 2nd is Caio's other side.
        store.failOnRecordCall = 4

        assertThatThrownBy { record.execute(toBia) }.isInstanceOf(RecentCounterpartsUnavailableException::class.java)
        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(bia, caio)
        assertThat(store.recent(bia, 20).map { it.customerId }).isEmpty()

        record.execute(toBia)

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(bia, caio)
        assertThat(store.recent(ana, 20).map { it.at }).containsExactly(start.plusSeconds(60), start)
        assertThat(store.recent(bia, 20).map { it.customerId }).containsExactly(ana)
        assertThat(store.recent(bia, 20).map { it.at }).containsExactly(start.plusSeconds(60))
    }

    @Test
    fun `the store down fails the consumption, so the message comes back`() {
        val (_, anaAccount) = customerWithAccount()
        val (_, biaAccount) = customerWithAccount()
        store.unavailable = true

        assertThatThrownBy { record.execute(completed(anaAccount, biaAccount, start)) }
            .isInstanceOf(RecentCounterpartsUnavailableException::class.java)
    }
}
