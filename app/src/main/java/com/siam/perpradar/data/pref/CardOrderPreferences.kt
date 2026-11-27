package com.siam.perpradar.data.pref

import android.content.Context
import android.content.SharedPreferences
import com.siam.perpradar.data.model.ConnectionMode
import com.siam.perpradar.data.model.WatchlistItem

class CardOrderPreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("perp_radar_card_prefs", Context.MODE_PRIVATE)

    companion object {
        const val KEY_CARD_ORDER = "card_order_v1"
        const val KEY_HIDDEN_CARDS = "hidden_cards_v1"
        const val KEY_CONNECTION_MODE = "connection_mode_v1"
        const val KEY_WATCHLIST = "watchlist_v1"

        val DEFAULT_CARD_ORDER = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
    }

    fun getCardOrder(): List<Int> {
        val str = prefs.getString(KEY_CARD_ORDER, null) ?: return DEFAULT_CARD_ORDER
        val parsed = str.split(",").mapNotNull { it.trim().toIntOrNull() }.toMutableList()
        if (parsed.isEmpty()) return DEFAULT_CARD_ORDER
        if (!parsed.contains(10)) parsed.add(10)
        return parsed
    }

    fun saveCardOrder(order: List<Int>) {
        prefs.edit().putString(KEY_CARD_ORDER, order.joinToString(",")).apply()
    }

    fun getHiddenCards(): Set<Int> {
        val str = prefs.getString(KEY_HIDDEN_CARDS, null) ?: return emptySet()
        return str.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }

    fun saveHiddenCards(hidden: Set<Int>) {
        prefs.edit().putString(KEY_HIDDEN_CARDS, hidden.joinToString(",")).apply()
    }

    fun getConnectionMode(): ConnectionMode {
        val modeStr = prefs.getString(KEY_CONNECTION_MODE, ConnectionMode.AUTO.name)
        return ConnectionMode.fromName(modeStr)
    }

    fun saveConnectionMode(mode: ConnectionMode) {
        prefs.edit().putString(KEY_CONNECTION_MODE, mode.name).apply()
    }

    fun getWatchlist(): List<WatchlistItem> {
        val raw = prefs.getString(KEY_WATCHLIST, null)
        val now = System.currentTimeMillis()
        if (raw.isNullOrBlank()) {
            // Default watchlist with 3 symbols
            val defaultList = listOf(
                WatchlistItem("BTCUSDT", now, now + 86_400_000L),
                WatchlistItem("ETHUSDT", now, now + 86_400_000L),
                WatchlistItem("SOLUSDT", now, now + 86_400_000L)
            )
            saveWatchlist(defaultList)
            return defaultList
        }

        val items = raw.split(";").mapNotNull { chunk ->
            val parts = chunk.split("|")
            if (parts.size >= 3) {
                val sym = parts[0].uppercase()
                val created = parts[1].toLongOrNull() ?: now
                val expires = parts[2].toLongOrNull() ?: (created + 86_400_000L)
                WatchlistItem(sym, created, expires)
            } else null
        }

        // Filter out expired items
        val validItems = items.filter { !it.isExpired(now) }
        return if (validItems.isNotEmpty()) {
            validItems
        } else {
            val defaultList = listOf(WatchlistItem("BTCUSDT", now, now + 86_400_000L))
            saveWatchlist(defaultList)
            defaultList
        }
    }

    fun saveWatchlist(list: List<WatchlistItem>) {
        val serialized = list.take(5).joinToString(";") { "${it.symbol.uppercase()}|${it.createdAtMs}|${it.expiresAtMs}" }
        prefs.edit().putString(KEY_WATCHLIST, serialized).apply()
    }

    fun resetLayoutToDefault() {
        prefs.edit()
            .remove(KEY_CARD_ORDER)
            .remove(KEY_HIDDEN_CARDS)
            .apply()
    }
}
