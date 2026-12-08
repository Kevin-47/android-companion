package com.kevingeorge.androidcompanion

import kotlin.math.min
import kotlin.random.Random

/**
 * Pure-JVM exponential backoff with jitter for WebSocket reconnection.
 * Author: kevingeorge
 */
class ReconnectPolicy(
    private val baseDelayMs: Long = 1_000L,
    private val maxDelayMs: Long = 30_000L,
    private val jitterFactor: Double = 0.25,
    private val random: Random = Random.Default
) {
    private var attempt: Int = 0

    fun nextDelayMs(): Long {
        val exp = (baseDelayMs * (1L shl attempt.coerceAtMost(10))).coerceAtMost(maxDelayMs)
        attempt++
        val jitterRange = (exp * jitterFactor).toLong().coerceAtLeast(0L)
        val jitter = if (jitterRange > 0L) random.nextLong(-jitterRange, jitterRange + 1) else 0L
        return min(maxDelayMs, (exp + jitter).coerceAtLeast(baseDelayMs / 2))
    }

    fun reset() {
        attempt = 0
    }

    fun currentAttempt(): Int = attempt
}
