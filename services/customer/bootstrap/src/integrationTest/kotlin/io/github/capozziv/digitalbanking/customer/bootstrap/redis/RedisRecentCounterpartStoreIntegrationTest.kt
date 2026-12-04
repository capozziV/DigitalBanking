package io.github.capozziv.digitalbanking.customer.bootstrap.redis

import io.github.capozziv.digitalbanking.customer.adapters.redis.RedisRecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.application.RecentCounterpartsUnavailableException
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpart
import io.github.capozziv.digitalbanking.customer.bootstrap.CustomerIntegrationTest
import io.github.capozziv.digitalbanking.testing.redis.RedisTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import java.time.Instant
import java.util.UUID
import kotlin.system.measureTimeMillis

class RedisRecentCounterpartStoreIntegrationTest : CustomerIntegrationTest() {
    @Autowired
    private lateinit var store: RedisRecentCounterpartStore

    @Autowired
    private lateinit var redisTemplate: StringRedisTemplate

    private val ana = UUID.randomUUID()
    private val start = Instant.parse("2026-12-01T10:00:00Z")

    private fun at(seconds: Long) = start.plusSeconds(seconds)

    @Test
    fun `the counterparts are read most recent first, under the key of the customer with the instant in epoch milliseconds`() {
        val (bia, caio) = UUID.randomUUID() to UUID.randomUUID()

        store.record(ana, bia, at(1))
        store.record(ana, caio, at(2))

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(caio, bia)
        assertThat(store.recent(ana, 1).map { it.customerId }).containsExactly(caio)
        assertThat(redisTemplate.opsForZSet().score("customer:recent:v1:$ana", bia.toString())).isEqualTo(at(1).toEpochMilli().toDouble())
        assertThat(store.recent(UUID.randomUUID(), 20)).isEmpty()
    }

    @Test
    fun `the same transfer recorded again keeps the order`() {
        val (bia, caio) = UUID.randomUUID() to UUID.randomUUID()
        store.record(ana, bia, at(1))
        store.record(ana, caio, at(2))

        store.record(ana, bia, at(1))

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(caio, bia)
    }

    @Test
    fun `an older transfer with a person does not move the person down`() {
        val (bia, caio) = UUID.randomUUID() to UUID.randomUUID()
        store.record(ana, bia, at(3))
        store.record(ana, caio, at(2))

        store.record(ana, bia, at(1))

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(bia, caio)
        assertThat(redisTemplate.opsForZSet().score("customer:recent:v1:$ana", bia.toString())).isEqualTo(at(3).toEpochMilli().toDouble())
    }

    @Test
    fun `only the twenty most recent counterparts are kept`() {
        val people = (1..21L).map { second -> UUID.randomUUID().also { store.record(ana, it, at(second)) } }

        assertThat(redisTemplate.opsForZSet().size("customer:recent:v1:$ana")).isEqualTo(20)
        assertThat(store.recent(ana, 50).map { it.customerId }).containsExactlyElementsOf(people.drop(1).reversed())

        // Older than the twenty kept: recorded and cut in the same step.
        store.record(ana, UUID.randomUUID(), at(0))
        assertThat(store.recent(ana, 50).map { it.customerId }).containsExactlyElementsOf(people.drop(1).reversed())
    }

    @Test
    fun `removing drops only the given counterparts`() {
        val (bia, caio, davi) = Triple(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())
        store.record(ana, bia, at(1))
        store.record(ana, caio, at(2))
        store.record(ana, davi, at(3))

        store.removeIfUnchanged(ana, listOf(RecentCounterpart(bia, at(1)), RecentCounterpart(davi, at(3))))
        store.removeIfUnchanged(ana, emptyList())

        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(caio)
    }

    @Test
    fun `the instants are read back with the counterparts`() {
        val (bia, caio) = UUID.randomUUID() to UUID.randomUUID()
        store.record(ana, bia, at(1))
        store.record(ana, caio, at(2))

        assertThat(store.recent(ana, 20)).containsExactly(RecentCounterpart(caio, at(2)), RecentCounterpart(bia, at(1)))
    }

    @Test
    fun `a counterpart that transacted again after it was read is not removed`() {
        val (bia, caio) = UUID.randomUUID() to UUID.randomUUID()
        store.record(ana, bia, at(1))
        store.record(ana, caio, at(2))
        val read = store.recent(ana, 20)

        store.record(ana, bia, at(3))
        store.removeIfUnchanged(ana, read)

        assertThat(store.recent(ana, 20)).containsExactly(RecentCounterpart(bia, at(3)))
    }

    @Test
    fun `with Redis frozen every call fails fast as unavailable`() {
        val bia = UUID.randomUUID()
        RedisTestSupport.pause(redis)
        try {
            // The timeout is 100 ms: each call must give up well under 500 ms, so a 700 ms timeout cannot pass.
            listOf<() -> Unit>(
                { store.record(ana, bia, at(1)) },
                { store.recent(ana, 20).map { it.customerId } },
                { store.removeIfUnchanged(ana, listOf(RecentCounterpart(bia, at(1)))) },
            ).forEach { call ->
                val elapsed =
                    measureTimeMillis {
                        assertThatThrownBy { call() }.isInstanceOf(RecentCounterpartsUnavailableException::class.java)
                    }
                assertThat(elapsed).isLessThan(500)
            }
        } finally {
            RedisTestSupport.unpause(redis)
        }

        store.record(ana, bia, at(1))
        assertThat(store.recent(ana, 20).map { it.customerId }).containsExactly(bia)
    }
}
