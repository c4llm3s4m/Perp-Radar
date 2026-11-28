package com.siam.perpradar.data.storage

import android.content.Context
import android.util.Log
import com.siam.perpradar.data.model.BotWalletState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class BotArenaStorage(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val file: File
        get() = File(context.filesDir, "paper_bot_arena.json")

    fun loadWallets(): Map<String, BotWalletState>? {
        return try {
            if (!file.exists()) return null
            val text = file.readText()
            if (text.isBlank()) return null
            val rawMap = json.decodeFromString<Map<String, BotWalletState>>(text)
            val migrated = rawMap.mapNotNull { (botId, wallet) ->
                when (botId) {
                    "TRAP_REVERSAL", "SQUEEZE_HUNTER" -> null // Drop retired bots
                    "SMPE_SPONSORED_LONG" -> {
                        val updatedPositions = wallet.openPositions.map { it.copy(botId = "SMPE_BOT") }
                        val updatedTrades = wallet.closedTrades.map { it.copy(botId = "SMPE_BOT") }
                        "SMPE_BOT" to wallet.copy(
                            botId = "SMPE_BOT",
                            openPositions = updatedPositions,
                            closedTrades = updatedTrades
                        )
                    }
                    else -> botId to wallet
                }
            }.toMap()
            migrated
        } catch (e: Exception) {
            Log.e("BotArenaStorage", "Failed to load paper bot wallets", e)
            null
        }
    }

    fun saveWallets(wallets: Map<String, BotWalletState>) {
        try {
            val text = json.encodeToString(wallets)
            file.writeText(text)
        } catch (e: Exception) {
            Log.e("BotArenaStorage", "Failed to save paper bot wallets", e)
        }
    }

    fun clear() {
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            Log.e("BotArenaStorage", "Failed to clear paper bot arena storage", e)
        }
    }
}
