package io.github.capozziv.digitalbanking.customer.bootstrap.redis

import io.github.capozziv.digitalbanking.customer.adapters.redis.RedisRecentCounterpartStore
import io.github.capozziv.digitalbanking.customer.application.RecentCounterpartsUnavailableException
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

        assertThat(store.latest(ana, 20)).containsExactly(caio, bia)
        assertThat(store.latest(ana, 1)).containsExactly(caio)
        assertThat(redisTemplate.opsForZSet().score("customer:recent:v1:$ana", bia.toString())).isEqualTo(at(1).toEpochMilli().toDouble())
        assertThat(store.latest(UUID.randomUUID(), 20)).isEmpty()
    }

    @Test
    fun `the same transfer recorded again keeps the order`() {
        val (bia, caio) = UUID.randomUUID() to UUID.randomUUID()
        store.record(ana, bia, at(1))
        store.record(ana, caio, at(2))

        store.record(ana, bia, at(1))

        assertThat(store.latest(ana, 20)).containsExactly(caio, bia)
    }

    @Test
    fun `an older transfer with a person does not move the person down`() {
        val (bia, caio) = UUID.randomUUID() to UUID.randomUUID()
        store.record(ana, bia, at(3))
        store.record(ana, caio, at(2))

        store.record(ana, bia, at(1))

        assertThat(store.latest(ana, 20)).containsExactly(bia, caio)
        assertThat(redisTemplate.opsForZSet().score("customer:recent:v1:$ana", bia.toString())).isEqualTo(at(3).toEpochMilli().toDouble())
    }

    @Test
    fun `only the twenty most recent counterparts are kept`() {
        val people = (1..21L).map { second -> UUID.randomUUID().also { store.record(ana, it, at(second)) } }

        assertThat(redisTemplate.opsForZSet().size("customer:recent:v1:$ana")).isEqualTo(20)
        assertThat(store.latest(ana, 50)).containsExactlyElementsOf(people.drop(1).reversed())

        // Older than the twenty kept: recorded and cut in the same step.
        store.record(ana, UUID.randomUUID(), at(0))
        assertThat(store.latest(ana, 50)).containsExactlyElementsOf(people.drop(1).reversed())
    }

    @Test
    fun `removing drops only the given counterparts`() {
        val (bia, caio, davi) = Triple(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())
        store.record(ana, bia, at(1))
        store.record(ana, caio, at(2))
        store.record(ana, davi, at(3))

        store.remove(ana, listOf(bia, davi))
        store.remove(ana, emptyList())

        assertThat(store.latest(ana, 20)).containsExactly(caio)
    }

    @Test
    fun `with Redis frozen every call fails fast as unavailable`() {
        val bia = UUID.randomUUID()
        RedisTestSupport.pause(redis)
        try {
            val elapsed =
                measureTimeMillis {
                    assertThatThrownBy { store.record(ana, bia, at(1)) }.isInstanceOf(RecentCounterpartsUnavailableException::class.java)
                    assertThatThrownBy { store.latest(ana, 20) }.isInstanceOf(RecentCounterpartsUnavailableException::class.java)
                    assertThatThrownBy { store.remove(ana, listOf(bia)) }.isInstanceOf(RecentCounterpartsUnavailableException::class.java)
                }
            assertThat(elapsed).isLessThan(3_000)
        } finally {
            RedisTestSupport.unpause(redis)
        }

        store.record(ana, bia, at(1))
        assertThat(store.latest(ana, 20)).containsExactly(bia)
    }
}
