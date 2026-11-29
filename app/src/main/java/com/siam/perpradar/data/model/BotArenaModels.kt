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
    val riskPerTradePct: Double = 0.02,        // 2.0% equity risked per stop-out
    val maxMarginAllocationPct: Double = 0.30, // 30% max margin cap
    val rewardRiskMultiple: Double,            // R:R ratio
    val swingLookbackBars: Int,                // Structure lookback bars
    val takerFeeRate: Double = 0.0005,         // 0.05%
    val slippageBps: Double = 0.0002,           // 2 bps
    val maxHoldClosedBars: Int? = null
) {
    companion object {
        val DEFAULT_PROFILES = listOf(
            BotProfileConfig(
                botId = "ALPHA_MOMENTUM",
                botName = "Alpha Momentum",
                description = "High-confidence consensus continuation trend trader",
                colorHex = "#10B981",
                rewardRiskMultiple = 2.4,
                swingLookbackBars = 5
            ),
            BotProfileConfig(
                botId = "CONSENSUS_TRANSITION",
                botName = "Consensus Bot",
                description = "Trades closed-bar consensus regime switches into high-conviction continuation",
                colorHex = "#26C6DA",
                rewardRiskMultiple = 2.3,
                swingLookbackBars = 5
            ),
            BotProfileConfig(
                botId = "SMPE_BOT",
                botName = "SMPE Bot",
                description = "Bidirectional institutional capital flow & inventory dominance trader",
                colorHex = "#8B5CF6",
                rewardRiskMultiple = 2.6,
                swingLookbackBars = 6
            ),
            BotProfileConfig(
                botId = "SMPE_CONSENSUS",
                botName = "SMPE Consensus",
                description = "Bidirectional hybrid combining institutional SMPE capital flow with consensus transitions",
                colorHex = "#F59E0B",
                rewardRiskMultiple = 2.5,
                swingLookbackBars = 5
            )
        )
    }
}

@Serializable
data class EntryTelemetrySnapshot(
    val smpeRegime: String = "",
    val smpeDominanceRatio: Double = 1.0,
    val smpeLongDeltaPct: Double = 0.0,
    val smpeShortDeltaPct: Double = 0.0,
    val smpeInvMomentumPct: Double = 0.0,
    val prevConsensusState: String = "",
    val consensusState: String = "",
    val marketHeadline: String = "",
    val confidencePct: Int = 0,
    val smpeScore: Int = 0,
    val oiScore: Int = 0,
    val orderFlowScore: Int = 0,
    val momentumScore: Int = 0,
    val persistenceScore: Int = 0,
    val mechanicsBias: String = "",
    val tradeConviction: String = "",
    val intentState: String = "",
    val invVsFlow: String = "",
    val oiRegime: String = "",
    val oiDeltaPct: Double = 0.0,
    val oiPctile50: Double = 0.0,
    val leverageScore: Int = 0,
    val flowRegime: String = "",
    val effortRatio: Double = 0.0,
    val flowEfficiency: Double = 0.0,
    val dirEfficiency: Double = 0.0,
    val netDeltaPct: Double = 0.0,
    val fundingRate: Double = 0.0,
    val markIndexBasisPct: Double = 0.0,
    val cvdTrend: String = "",
    val mlWinProb: Float = -1f,
    val adxValue: Double = 0.0,
    val adxVwap: Double = 0.0,
    val campaignState: String = "",
    val campaignScore: Int = 0,
    val campaignConfidence: Int = 50,
    val crowdingState: String = "",
    val crowdingScore: Int = 0,
    val liquidityState: String = "",
    val trapIntensity: Double = 0.0,
    val absorptionState: String = "",
    val absorptionIntensity: Double = 0.0,
    val structuralScore: Int = 0
)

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
    val stopLossPctUsed: Double = 0.0,
    val takeProfitPctUsed: Double = 0.0,
    val trailingStopPctUsed: Double = 0.0,
    val realizedFundingFees: Double = 0.0,
    val liquidationPrice: Double = 0.0,
    val unrealizedPnl: Double = 0.0,
    val unrealizedRoiPct: Double = 0.0,
    val adxVwap: Double = 0.0,
    val entrySnapshot: EntryTelemetrySnapshot = EntryTelemetrySnapshot(),
    val maxFavorableExcursionPct: Double = 0.0,
    val maxAdverseExcursionPct: Double = 0.0,
    val tp1Hit: Boolean = false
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
    val closedAtMs: Long,
    val adxVwap: Double = 0.0,
    val entrySnapshot: EntryTelemetrySnapshot = EntryTelemetrySnapshot(),
    val maxFavorableExcursionPct: Double = 0.0,
    val maxAdverseExcursionPct: Double = 0.0,
    val tp1Hit: Boolean = false,
    val holdBars: Int = 0,
    val leverage: Double = 4.0,
    val stopLossPctUsed: Double = 0.0,
    val takeProfitPctUsed: Double = 0.0,
    val trailingStopPctUsed: Double = 0.0,
    val realizedFundingFees: Double = 0.0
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
