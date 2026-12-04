package io.github.capozziv.digitalbanking.customer.application.usecase

import io.github.capozziv.digitalbanking.customer.application.CallerHasNoCustomerException
import io.github.capozziv.digitalbanking.customer.application.fake.CountingSuggestionMetrics
import io.github.capozziv.digitalbanking.customer.application.fake.DirectTransactionRunner
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryAccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryContactRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryCustomerRepository
import io.github.capozziv.digitalbanking.customer.application.fake.InMemoryRecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.application.fake.MutableClock
import io.github.capozziv.digitalbanking.customer.application.fake.RecordingEventOutbox
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import io.github.capozziv.digitalbanking.security.Caller
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ListContactSuggestionsUseCaseTest {
    private val customers = InMemoryCustomerRepository()
    private val contacts = InMemoryContactRepository(customers)
    private val owners = InMemoryAccountOwnerRepository()
    private val store = InMemoryRecentCounterpartStore()
    private val metrics = CountingSuggestionMetrics()
    private val tx = DirectTransactionRunner()
    private val clock = MutableClock(Instant.parse("2026-12-01T10:00:00Z"))
    private val register = RegisterCustomerUseCase(customers, RecordingEventOutbox(), tx, clock)
    private val save = SaveContactUseCase(customers, contacts, owners, tx, clock)
    private val list = ListContactSuggestionsUseCase(customers, owners, contacts, store, metrics, tx)
    private var phoneSeed = 40000000

    private val me = customer("Me")
    private var at = Instant.parse("2026-12-01T09:00:00Z")

    private fun customer(
        name: String,
        openAccount: Boolean = true,
    ): UUID {
        val id = UUID.randomUUID()
        register.execute(RegisterCustomerCommand(name, "$id@example.test", PhoneNumber("+55119${phoneSeed++}")), Caller.Customer(id))
        val account = UUID.randomUUID()
        owners.recordOpened(account, id)
        if (!openAccount) owners.recordClosed(account, clock.instant())
        return id
    }

    /** Records [counterparts] as transacted with [me], the first one the most recent. */
    private fun transactedWith(vararg counterparts: UUID) {
        counterparts.reversed().forEach {
            at = at.plusSeconds(1)
            store.record(me, it, at)
        }
    }

    @Test
    fun `the suggestions are the five most recent counterparts, most recent first, with name and whether each is a contact`() {
        val people = (1..7).map { customer("Person $it") }
        transactedWith(*people.toTypedArray())
        save.execute(Caller.Customer(me), people[1], "Friend")

        val suggestions = list.execute(Caller.Customer(me))

        assertThat(suggestions).containsExactly(
            ContactSuggestion(people[0], "Person 1", false),
            ContactSuggestion(people[1], "Person 2", true),
            ContactSuggestion(people[2], "Person 3", false),
            ContactSuggestion(people[3], "Person 4", false),
            ContactSuggestion(people[4], "Person 5", false),
        )
    }

    @Test
    fun `counterparts without an open account are left out and removed from the store`() {
        val people = (1..7).map { customer("Person $it", openAccount = it != 2 && it != 4) }
        transactedWith(*people.toTypedArray())

        val suggestions = list.execute(Caller.Customer(me))

        assertThat(suggestions.map { it.customerId }).containsExactly(people[0], people[2], people[4], people[5], people[6])
        assertThat(store.removed).containsExactly(me to setOf(people[1], people[3]))
        assertThat(store.recent(me, 20).map { it.customerId }).doesNotContain(people[1], people[3])
    }

    @Test
    fun `nothing is removed when every counterpart has an open account`() {
        transactedWith(customer("Ana"), customer("Bia"))

        assertThat(list.execute(Caller.Customer(me))).hasSize(2)
        assertThat(store.removed).isEmpty()
    }

    @Test
    fun `a counterpart that transacted again between the read and the removal is not removed`() {
        val reopened = customer("Reopened", openAccount = false)
        val ana = customer("Ana")
        transactedWith(reopened, ana)
        store.beforeRemove = { store.record(me, reopened, at.plusSeconds(60)) }

        val suggestions = list.execute(Caller.Customer(me))

        assertThat(suggestions.map { it.customerId }).containsExactly(ana)
        assertThat(store.recent(me, 20).map { it.customerId }).containsExactly(reopened, ana)
    }

    @Test
    fun `no counterpart yet is an empty list`() {
        assertThat(list.execute(Caller.Customer(me))).isEmpty()
        assertThat(metrics.unavailable).isZero()
    }

    @Test
    fun `the store down is an empty list, counted, so the home still opens`() {
        transactedWith(customer("Ana"))
        store.unavailable = true

        assertThat(list.execute(Caller.Customer(me))).isEmpty()
        assertThat(metrics.unavailable).isEqualTo(1)
    }

    @Test
    fun `the store down on the removal still answers the suggestions`() {
        val ana = customer("Ana")
        val closed = customer("Gone", openAccount = false)
        transactedWith(closed, ana)
        store.removeUnavailable = true

        assertThat(list.execute(Caller.Customer(me)).map { it.customerId }).containsExactly(ana)
        assertThat(metrics.cleanupFailures).isEqualTo(1)
        assertThat(metrics.unavailable).describedAs("the suggestions were answered").isZero()
    }

    @Test
    fun `a service caller has no suggestions of its own`() {
        assertThatThrownBy { list.execute(Caller.Service) }.isInstanceOf(CallerHasNoCustomerException::class.java)
    }
}
