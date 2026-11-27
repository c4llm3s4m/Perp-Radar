package com.siam.perpradar.data.model

import kotlinx.serialization.Serializable

@Serializable
data class BotProfileConfig(
    val botId: String,
    val botName: String,
    val description: String,
    val colorHex: String,
    val isEnabled: Boolean = true,
    val initialBalance: Double = 1000.0,
    val leverage: Double = 4.0,
    val equityAllocationPct: Double = 0.25,
    val takerFeeRate: Double = 0.0005, // 0.05%
    val slippageBps: Double = 0.0002,   // 2 bps
    val stopLossPct: Double,
    val takeProfitPct: Double,
    val trailingStopPct: Double,
    val trailingActivationPct: Double,
    val maxHoldClosedBars: Int? = null
) {
    companion object {
        val DEFAULT_PROFILES = listOf(
            BotProfileConfig(
                botId = "ALPHA_MOMENTUM",
                botName = "Alpha Momentum",
                description = "High-confidence consensus continuation trend trader",
                colorHex = "#10B981",
                stopLossPct = 0.012,        // 1.2%
                takeProfitPct = 0.025,      // 2.5%
                trailingStopPct = 0.010,    // 1.0%
                trailingActivationPct = 0.010 // 1.0%
            ),
            BotProfileConfig(
                botId = "TRAP_REVERSAL",
                botName = "Trap Reversal",
                description = "Order flow trap & active defense mean-reversion trader",
                colorHex = "#3B82F6",
                stopLossPct = 0.008,        // 0.8%
                takeProfitPct = 0.018,      // 1.8%
                trailingStopPct = 0.007,    // 0.7%
                trailingActivationPct = 0.007 // 0.7%
            ),
            BotProfileConfig(
                botId = "SQUEEZE_HUNTER",
                botName = "Squeeze Hunter",
                description = "High-volume squeeze & liquidation cascade momentum scalper",
                colorHex = "#F59E0B",
                stopLossPct = 0.010,        // 1.0%
                takeProfitPct = 0.022,      // 2.2%
                trailingStopPct = 0.008,    // 0.8%
                trailingActivationPct = 0.008, // 0.8%
                maxHoldClosedBars = 6
            ),
            BotProfileConfig(
                botId = "SMPE_SPONSORED_LONG",
                botName = "SMPE Long",
                description = "Long-Only institutional capital & sponsored rally buyer",
                colorHex = "#8B5CF6",
                stopLossPct = 0.015,        // 1.5%
                takeProfitPct = 0.030,      // 3.0%
                trailingStopPct = 0.011,    // 1.1%
                trailingActivationPct = 0.012 // 1.2%
            )
        )
    }
}

@Serializable
data class PaperPosition(
    val id: String,
    val botId: String,
    val symbol: String,
    val timeframe: String,
    val direction: String, // "LONG" or "SHORT"
    val entryPrice: Double,
    val positionSize: Double,
    val margin: Double,
    val leverage: Double,
    val stopLossPrice: Double,
    val takeProfitPrice: Double,
    val highWatermarkPrice: Double,
    val openedAtMs: Long,
    val entryTimeframeBarCount: Int = 0,
    val entryFeePaid: Double = 0.0,
    val realizedFundingFees: Double = 0.0,
    val liquidationPrice: Double = 0.0,
    val unrealizedPnl: Double = 0.0,
    val unrealizedRoiPct: Double = 0.0
)

@Serializable
data class ClosedPaperTrade(
    val id: String,
    val botId: String,
    val symbol: String,
    val timeframe: String,
    val direction: String,
    val entryPrice: Double,
    val exitPrice: Double,
    val positionSize: Double,
    val margin: Double,
    val grossPnl: Double,
    val netPnl: Double,
    val roiPct: Double,
    val feesPaid: Double,
    val exitReason: String, // STOP_LOSS, TAKE_PROFIT, TRAILING_STOP, SIGNAL_EMERGENCY_EXIT, MAX_HOLD_BARS, LIQUIDATION
    val openedAtMs: Long,
    val closedAtMs: Long
)

@Serializable
data class BotWalletState(
    val botId: String,
    val balance: Double = 1000.0,
    val equity: Double = 1000.0,
    val openPositions: List<PaperPosition> = emptyList(),
    val closedTrades: List<ClosedPaperTrade> = emptyList(),
    val winCount: Int = 0,
    val lossCount: Int = 0,
    val totalFeesPaid: Double = 0.0
)

data class Card10BotArenaState(
    val isArenaRunning: Boolean = true,
    val wallets: Map<String, BotWalletState> = emptyMap(),
    val recentTrades: List<ClosedPaperTrade> = emptyList()
)
