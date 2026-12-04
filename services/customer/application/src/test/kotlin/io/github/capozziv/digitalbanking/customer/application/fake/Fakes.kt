package io.github.capozziv.digitalbanking.customer.application.fake

import io.github.capozziv.digitalbanking.customer.application.ContactAlreadyExistsException
import io.github.capozziv.digitalbanking.customer.application.ContactNotFoundException
import io.github.capozziv.digitalbanking.customer.application.PhoneAlreadyInUseException
import io.github.capozziv.digitalbanking.customer.application.RecentCounterpartsUnavailableException
import io.github.capozziv.digitalbanking.customer.application.port.AccountOwnerRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactRepository
import io.github.capozziv.digitalbanking.customer.application.port.ContactView
import io.github.capozziv.digitalbanking.customer.application.port.CustomerRepository
import io.github.capozziv.digitalbanking.customer.application.port.EventOutbox
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpart
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.application.port.SuggestionMetrics
import io.github.capozziv.digitalbanking.customer.application.port.TransactionRunner
import io.github.capozziv.digitalbanking.customer.domain.Contact
import io.github.capozziv.digitalbanking.customer.domain.Customer
import io.github.capozziv.digitalbanking.customer.domain.CustomerEvent
import io.github.capozziv.digitalbanking.customer.domain.PhoneNumber
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class InMemoryCustomerRepository : CustomerRepository {
    private val customers = mutableMapOf<UUID, Customer>()

    var locks = 0
        private set

    /** The ids locked so far, in order. */
    val lockedIds = mutableListOf<UUID>()

    override fun insertIfAbsent(customer: Customer): Boolean {
        if (customer.id in customers) return false
        if (customers.values.any { it.phone == customer.phone }) throw PhoneAlreadyInUseException(customer.phone)
        customers[customer.id] = customer
        return true
    }

    override fun findById(id: UUID): Customer? = customers[id]

    override fun lockById(id: UUID): Customer? {
        locks++
        lockedIds += id
        return customers[id]
    }

    override fun findByPhone(phone: PhoneNumber): Customer? = customers.values.firstOrNull { it.phone == phone }

    override fun update(customer: Customer) {
        check(customer.id in customers) { "customer ${customer.id} does not exist" }
        if (customers.values.any { it.id != customer.id && it.phone == customer.phone }) throw PhoneAlreadyInUseException(customer.phone)
        customers[customer.id] = customer
    }

    fun all(): List<Customer> = customers.values.toList()
}

class RecordingEventOutbox : EventOutbox {
    private val recorded = mutableListOf<CustomerEvent>()

    val events: List<CustomerEvent> get() = recorded.toList()

    override fun append(event: CustomerEvent) {
        recorded += event
    }
}

class DirectTransactionRunner : TransactionRunner {
    var transactions = 0
        private set

    var readOnlyTransactions = 0
        private set

    override fun <T> inTransaction(block: () -> T): T {
        transactions++
        return block()
    }

    override fun <T> inReadOnlyTransaction(block: () -> T): T {
        readOnlyTransactions++
        return block()
    }
}

class MutableClock(
    private var now: Instant,
) : Clock() {
    override fun getZone() = ZoneOffset.UTC

    override fun withZone(zone: java.time.ZoneId?): Clock = this

    override fun instant(): Instant = now

    fun advance(seconds: Long) {
        now = now.plusSeconds(seconds)
    }
}

class InMemoryContactRepository(
    private val customers: InMemoryCustomerRepository,
) : ContactRepository {
    private val contacts = linkedMapOf<UUID, Contact>()

    /** Makes the next [insert] lose a race: the pair is stored by "another request" and the insert throws. */
    var raceWith: Contact? = null

    override fun findByOwnerAndRecipient(
        owner: UUID,
        recipient: UUID,
    ): Contact? = contacts.values.firstOrNull { it.ownerCustomerId == owner && it.recipientCustomerId == recipient }

    override fun findById(id: UUID): Contact? = contacts[id]

    override fun countByOwner(owner: UUID): Int = contacts.values.count { it.ownerCustomerId == owner }

    override fun insert(contact: Contact) {
        raceWith?.let {
            raceWith = null
            contacts[it.id] = it
        }
        if (findByOwnerAndRecipient(contact.ownerCustomerId, contact.recipientCustomerId) != null) throw ContactAlreadyExistsException()
        contacts[contact.id] = contact
    }

    override fun updateName(contact: Contact) {
        if (contact.id !in contacts) throw ContactNotFoundException(contact.id)
        contacts[contact.id] = contact
    }

    override fun delete(id: UUID) {
        contacts.remove(id)
    }

    override fun deleteByRecipient(recipient: UUID): Int {
        val ids = contacts.values.filter { it.recipientCustomerId == recipient }.map { it.id }
        ids.forEach(contacts::remove)
        return ids.size
    }

    override fun findViewById(id: UUID): ContactView? = contacts[id]?.let(::viewOf)

    override fun listViewsByOwner(owner: UUID): List<ContactView> =
        contacts.values
            .filter { it.ownerCustomerId == owner }
            .sortedBy { it.name.value.lowercase() }
            .map(::viewOf)

    private fun viewOf(contact: Contact): ContactView {
        val recipient = customers.findById(contact.recipientCustomerId)!!
        return ContactView(contact, recipient.name, recipient.phone)
    }
}

class InMemoryAccountOwnerRepository : AccountOwnerRepository {
    private data class Row(
        val customerId: UUID,
        var closedAt: Instant?,
    )

    private val rows = mutableMapOf<UUID, Row>()

    override fun recordOpened(
        accountId: UUID,
        customerId: UUID,
    ) {
        rows.putIfAbsent(accountId, Row(customerId, null))
    }

    override fun recordClosed(
        accountId: UUID,
        at: Instant,
    ): UUID? = rows[accountId]?.also { it.closedAt = it.closedAt ?: at }?.customerId

    override fun ownerOf(accountId: UUID): UUID? = rows[accountId]?.customerId

    override fun hasOpenAccount(customerId: UUID): Boolean = rows.values.any { it.customerId == customerId && it.closedAt == null }

    override fun withOpenAccount(customerIds: Collection<UUID>): Set<UUID> = customerIds.filter(::hasOpenAccount).toSet()
}

/**
 * The sorted sets of the recent counterparts in memory, with the semantics the Redis store promises: a score only
 * grows (`ZADD GT`), the [RecentCounterpartStore.KEPT] highest scores are kept, the highest score comes first.
 */
class InMemoryRecentCounterpartStore : RecentCounterpartStore {
    private val sets = mutableMapOf<UUID, MutableMap<UUID, Instant>>()

    /** While true, every call throws [RecentCounterpartsUnavailableException], as the store does with Redis down. */
    var unavailable = false

    /** While true, only [remove] throws. */
    var removeUnavailable = false

    val removed = mutableListOf<Pair<UUID, Set<UUID>>>()

    /** Runs right before [removeIfUnchanged] looks at the store: a transfer that lands between the read and the removal. */
    var beforeRemove: () -> Unit = {}

    /** The 1-based call of [record] that throws, once, as a store that fails halfway through a pair of recordings. */
    var failOnRecordCall: Int? = null
    private var recordCalls = 0

    override fun record(
        customerId: UUID,
        counterpartId: UUID,
        at: Instant,
    ) {
        checkAvailable()
        if (++recordCalls == failOnRecordCall) throw RecentCounterpartsUnavailableException(IllegalStateException("redis blinked"))
        val set = sets.getOrPut(customerId) { mutableMapOf() }
        set.merge(counterpartId, at) { old, new -> maxOf(old, new) }
        set.entries
            .sortedByDescending { it.value }
            .drop(RecentCounterpartStore.KEPT)
            .forEach { set.remove(it.key) }
    }

    override fun recent(
        customerId: UUID,
        limit: Int,
    ): List<RecentCounterpart> {
        checkAvailable()
        return sets[customerId]
            .orEmpty()
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { RecentCounterpart(it.key, it.value) }
    }

    override fun removeIfUnchanged(
        customerId: UUID,
        counterparts: Collection<RecentCounterpart>,
    ) {
        checkAvailable()
        if (removeUnavailable) throw RecentCounterpartsUnavailableException(IllegalStateException("redis is down"))
        beforeRemove()
        removed += customerId to counterparts.map { it.customerId }.toSet()
        counterparts.forEach { read ->
            val current = sets[customerId]?.get(read.customerId)
            if (current != null && current <= read.at) sets[customerId]?.remove(read.customerId)
        }
    }

    private fun checkAvailable() {
        if (unavailable) throw RecentCounterpartsUnavailableException(IllegalStateException("redis is down"))
    }
}

class CountingSuggestionMetrics : SuggestionMetrics {
    var unavailable = 0
        private set

    var cleanupFailures = 0
        private set

    override fun suggestionsUnavailable() {
        unavailable++
    }

    override fun suggestionsCleanupFailed() {
        cleanupFailures++
    }
}
