package io.github.capozziv.digitalbanking.customer.adapters.redis

import io.github.capozziv.digitalbanking.customer.application.RecentCounterpartsUnavailableException
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpart
import io.github.capozziv.digitalbanking.customer.application.port.RecentCounterpartStore
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

/**
 * The recent counterparts of each customer in a Redis sorted set, `customer:recent:v1:{customerId}`: the member is the
 * id of the other customer and the score the instant of their last completed transfer, in epoch milliseconds.
 *
 * Recording is one Lua script, so the add and the cut are atomic: `ZADD GT` only moves a score forward (a repeated or
 * older transfer changes nothing, so the consumption is idempotent and order-proof), then `ZREMRANGEBYRANK` keeps the
 * [RecentCounterpartStore.KEPT] highest scores. Any Redis failure, a timeout included, is rethrown as
 * [RecentCounterpartsUnavailableException]: Redis is the source of the suggestions, not a cache, and the callers decide
 * (the consumption fails and the message comes back; the read answers an empty list).
 */
@Component
class RedisRecentCounterpartStore(
    private val redis: StringRedisTemplate,
) : RecentCounterpartStore {
    override fun record(
        customerId: UUID,
        counterpartId: UUID,
        at: Instant,
    ) {
        redisCall {
            redis.execute(
                RECORD,
                listOf(key(customerId)),
                at.toEpochMilli().toString(),
                counterpartId.toString(),
                RecentCounterpartStore.KEPT.toString(),
            )
        }
    }

    override fun recent(
        customerId: UUID,
        limit: Int,
    ): List<RecentCounterpart> =
        redisCall {
            redis
                .opsForZSet()
                .reverseRangeWithScores(key(customerId), 0, limit - 1L)
                .orEmpty()
                .map { RecentCounterpart(UUID.fromString(it.value!!), Instant.ofEpochMilli(it.score!!.toLong())) }
        }

    override fun removeIfUnchanged(
        customerId: UUID,
        counterparts: Collection<RecentCounterpart>,
    ) {
        if (counterparts.isEmpty()) return
        redisCall {
            counterparts.forEach {
                redis.execute(REMOVE_IF_UNCHANGED, listOf(key(customerId)), it.customerId.toString(), it.at.toEpochMilli().toString())
            }
        }
    }

    private fun <T> redisCall(block: () -> T): T =
        try {
            block()
        } catch (e: RuntimeException) {
            throw RecentCounterpartsUnavailableException(e)
        }

    private fun key(customerId: UUID) = "$KEY_PREFIX$customerId"

    private companion object {
        const val KEY_PREFIX = "customer:recent:v1:"

        /**
         * KEYS: the set. ARGV: score (epoch ms), member, how many to keep. GT needs Redis 6.2. Ranks go from the lowest
         * score, so removing ranks 0 to -(kept + 1) keeps the highest ones.
         */
        val RECORD: RedisScript<Long> =
            RedisScript.of(
                """
                redis.call('ZADD', KEYS[1], 'GT', ARGV[1], ARGV[2])
                redis.call('ZREMRANGEBYRANK', KEYS[1], 0, -(tonumber(ARGV[3]) + 1))
                return 1
                """.trimIndent(),
                Long::class.javaObjectType,
            )

        /** KEYS: the set. ARGV: member, score read (epoch ms). Removes only a score that did not move past the one read. */
        val REMOVE_IF_UNCHANGED: RedisScript<Long> =
            RedisScript.of(
                """
                local score = redis.call('ZSCORE', KEYS[1], ARGV[1])
                if score and tonumber(score) <= tonumber(ARGV[2]) then
                    return redis.call('ZREM', KEYS[1], ARGV[1])
                end
                return 0
                """.trimIndent(),
                Long::class.javaObjectType,
            )
    }
}
