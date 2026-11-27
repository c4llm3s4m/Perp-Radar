package com.siam.perpradar.data.model

import kotlinx.serialization.Serializable

@Serializable
data class WatchlistItem(
    val symbol: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val expiresAtMs: Long = Long.MAX_VALUE
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return false
    }

    fun remainingTimeMs(nowMs: Long = System.currentTimeMillis()): Long {
        return Long.MAX_VALUE
    }

    fun formattedTtl(nowMs: Long = System.currentTimeMillis()): String {
        return "Persistent"
    }
}
