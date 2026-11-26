package com.siam.perpradar.data.model

import kotlinx.serialization.Serializable

@Serializable
data class WatchlistItem(
    val symbol: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val expiresAtMs: Long = createdAtMs + 86_400_000L // 24 hours TTL
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return nowMs >= expiresAtMs
    }

    fun remainingTimeMs(nowMs: Long = System.currentTimeMillis()): Long {
        return (expiresAtMs - nowMs).coerceAtLeast(0L)
    }

    fun formattedTtl(nowMs: Long = System.currentTimeMillis()): String {
        val rem = remainingTimeMs(nowMs)
        val hours = rem / 3_600_000L
        val mins = (rem % 3_600_000L) / 60_000L
        return "${hours}h ${mins}m"
    }
}
