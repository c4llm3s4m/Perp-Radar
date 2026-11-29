package com.siam.perpradar.data.engine

import android.content.Context
import com.siam.perpradar.data.model.*
import com.siam.perpradar.data.storage.BotArenaStorage
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max

object PaperBotArenaEngine {

    private var storage: BotArenaStorage? = null
    private val profiles = BotProfileConfig.DEFAULT_PROFILES.associateBy { it.botId }
    private val wallets = ConcurrentHashMap<String, BotWalletState>()
    private val lastCandleProcessed = ConcurrentHashMap<String, Long>()
    private val lastFundingProcessed = ConcurrentHashMap<String, Long>()
    private val lastClosedConsensusBySymbol = ConcurrentHashMap<String, String>()

    @Volatile var isArenaRunning: Boolean = true
        private set

    fun init(context: Context) {
        synchronized(this) {
            val appCtx = context.applicationContext
            val store = BotArenaStorage(appCtx)
            storage = store
            com.siam.perpradar.ml.OnnxMetaFilter.init(appCtx)
            val loaded = store.loadWallets()
            if (loaded != null && loaded.isNotEmpty()) {
                wallets.clear()
                wallets.putAll(loaded)
                // Auto-initialize new default profiles if missing from storage
                BotProfileConfig.DEFAULT_PROFILES.forEach { profile ->
                    if (!wallets.containsKey(profile.botId)) {
                        wallets[profile.botId] = BotWalletState(
                            botId = profile.botId,
                            balance = profile.initialBalance,
                            equity = profile.initialBalance
                        )
                    }
                }
            } else {
                resetWalletsInternal()
            }
        }
    }

    private fun resetWalletsInternal() {
        wallets.clear()
        BotProfileConfig.DEFAULT_PROFILES.forEach { profile ->
            wallets[profile.botId] = BotWalletState(
                botId = profile.botId,
                balance = profile.initialBalance,
                equity = profile.initialBalance
            )
        }
        storage?.saveWallets(wallets)
    }

    fun toggleArena() {
        synchronized(this) {
            isArenaRunning = !isArenaRunning
        }
    }

    fun resetArena() {
        synchronized(this) {
            resetWalletsInternal()
            lastCandleProcessed.clear()
            lastFundingProcessed.clear()
            lastClosedConsensusBySymbol.clear()
        }
    }

    fun toggleBotEnabled(botId: String) {
        synchronized(this) {
            // Re-save or update profile configuration state if needed
            storage?.saveWallets(wallets)
        }
    }

    fun onTick(symbol: String, livePrice: Double, fundingRatePct: Double, nowMs: Long) {
        if (!isArenaRunning || livePrice <= 0.0) return

        synchronized(this) {
            var needSave = false
            wallets.keys.forEach { botId ->
                val profile = profiles[botId] ?: return@forEach
                if (!profile.isEnabled) return@forEach
                val wallet = wallets[botId] ?: return@forEach

                val updatedPositions = mutableListOf<PaperPosition>()
                var totalUnrealizedPnl = 0.0

                wallet.openPositions.forEach { rawPos ->
                    var pos = rawPos
                    if (!pos.symbol.equals(symbol, ignoreCase = true)) {
                        updatedPositions.add(pos)
                        totalUnrealizedPnl += pos.unrealizedPnl
                        return@forEach
                    }

                    // 8h UTC Funding Settlement
                    val epochSlot = nowMs / 28_800_000L
                    val fundingKey = "${botId}_${pos.id}"
                    val lastSlot = lastFundingProcessed.getOrPut(fundingKey) { pos.openedAtMs / 28_800_000L }

                    if (epochSlot > lastSlot) {
                        lastFundingProcessed[fundingKey] = epochSlot
                        val notional = pos.positionSize * livePrice
                        val rawFundingFee = notional * (fundingRatePct / 100.0)
                        val fundingFee = if (pos.direction == "LONG") rawFundingFee else -rawFundingFee
                        val newRealizedFunding = pos.realizedFundingFees + fundingFee
                        val currentW = wallets[botId] ?: wallet
                        wallets[botId] = currentW.copy(balance = currentW.balance - fundingFee)
                        pos = pos.copy(realizedFundingFees = newRealizedFunding)
                        needSave = true
                    }

                    val rawPnl = if (pos.direction == "LONG") {
                        (livePrice - pos.entryPrice) * pos.positionSize
                    } else {
                        (pos.entryPrice - livePrice) * pos.positionSize
                    }
                    val unrealizedRoiPct = if (pos.margin > 0) (rawPnl / pos.margin) * 100.0 else 0.0

                    // Check Liquidation
                    val isLiquidated = if (pos.direction == "LONG") livePrice <= pos.liquidationPrice else livePrice >= pos.liquidationPrice
                    if (isLiquidated) {
                        closePositionInternal(wallets[botId] ?: wallet, pos, pos.liquidationPrice, "LIQUIDATION", nowMs)
                        needSave = true
                        return@forEach
                    }

                    // Check Stop Loss
                    val isSlHit = if (pos.direction == "LONG") livePrice <= pos.stopLossPrice else livePrice >= pos.stopLossPrice
                    if (isSlHit) {
                        closePositionInternal(wallets[botId] ?: wallet, pos, pos.stopLossPrice, "STOP_LOSS", nowMs)
                        needSave = true
                        return@forEach
                    }

                    // Check Take Profit
                    val isTpHit = if (pos.direction == "LONG") livePrice >= pos.takeProfitPrice else livePrice <= pos.takeProfitPrice
                    if (isTpHit) {
                        closePositionInternal(wallets[botId] ?: wallet, pos, pos.takeProfitPrice, "TAKE_PROFIT", nowMs)
                        needSave = true
                        return@forEach
                    }

                    // Check Trailing Stop
                    var newHighWatermark = pos.highWatermarkPrice
                    var isTrailingHit = false
                    val trailActivationPct = if (pos.stopLossPctUsed > 0) pos.stopLossPctUsed else 0.01
                    val trailStopPct = if (pos.trailingStopPctUsed > 0) pos.trailingStopPctUsed else 0.008

                    if (pos.direction == "LONG") {
                        if (livePrice > newHighWatermark) newHighWatermark = livePrice
                        if (newHighWatermark >= pos.entryPrice * (1.0 + trailActivationPct) &&
                            livePrice <= newHighWatermark * (1.0 - trailStopPct)
                        ) {
                            isTrailingHit = true
                        }
                    } else {
                        if (newHighWatermark == 0.0 || livePrice < newHighWatermark) newHighWatermark = livePrice
                        if (newHighWatermark <= pos.entryPrice * (1.0 - trailActivationPct) &&
                            livePrice >= newHighWatermark * (1.0 + trailStopPct)
                        ) {
                            isTrailingHit = true
                        }
                    }

                    if (isTrailingHit) {
                        closePositionInternal(wallets[botId] ?: wallet, pos, livePrice, "TRAILING_STOP", nowMs)
                        needSave = true
                        return@forEach
                    }

                    val movePct = if (pos.direction == "LONG") {
                        ((livePrice - pos.entryPrice) / pos.entryPrice) * 100.0
                    } else {
                        ((pos.entryPrice - livePrice) / pos.entryPrice) * 100.0
                    }
                    val newMfe = maxOf(pos.maxFavorableExcursionPct, movePct)
                    val newMae = minOf(pos.maxAdverseExcursionPct, movePct)

                    val updatedPos = pos.copy(
                        highWatermarkPrice = newHighWatermark,
                        unrealizedPnl = rawPnl,
                        unrealizedRoiPct = unrealizedRoiPct,
                        maxFavorableExcursionPct = newMfe,
                        maxAdverseExcursionPct = newMae
                    )
                    updatedPositions.add(updatedPos)
                    totalUnrealizedPnl += rawPnl
                }

                val curW = wallets[botId] ?: wallet
                val newEquity = curW.balance + totalUnrealizedPnl
                wallets[botId] = curW.copy(
                    equity = newEquity,
                    openPositions = updatedPositions
                )
            }

            if (needSave) {
                storage?.saveWallets(wallets)
            }
        }
    }

    fun onClosedCandle(
        symbol: String,
        timeframe: String,
        candleStartTime: Long,
        sessionCreatedAtMs: Long,
        recentCandles: List<KlineCandle>,
        card1: Card1MultiTierState,
        card3: Card3SmpeState,
        card5: Card5FundingState,
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState,
        card9: Card9CvdState,
        livePrice: Double
    ) {
        if (!isArenaRunning || livePrice <= 0.0) return
        val nowMs = System.currentTimeMillis()
        if (nowMs - sessionCreatedAtMs < 30_000L) return // 30-second cold-start guard

        val currConsensusKey = "${card8.consensusState}|${card8.marketState.headline}|${card8.intentState}"
        val prevConsensusKey = lastClosedConsensusBySymbol[symbol]
        val prevParts = prevConsensusKey?.split("|") ?: emptyList()
        val prevConsensus = prevParts.getOrNull(0)
        val prevHeadline = prevParts.getOrNull(1)
        val prevIntent = prevParts.getOrNull(2)

        val closedCandlesOnly = if (recentCandles.size > 1) recentCandles.dropLast(1) else recentCandles

        val adxResult = calculateAdxAnchoredVwap(closedCandlesOnly)
        val adxValue = adxResult.adx
        val adxVwap = adxResult.avwap

        val structEnvelope = com.siam.perpradar.data.structure.MarketStructureAnalyzer.analyze(
            recentCandles = closedCandlesOnly,
            card1 = card1,
            card3 = card3,
            card5 = card5,
            card6 = card6,
            card7 = card7,
            card8 = card8,
            card9 = card9
        )

        synchronized(this) {
            var needSave = false

            wallets.forEach { (botId, wallet) ->
                val profile = profiles[botId] ?: return@forEach
                if (!profile.isEnabled) return@forEach

                val dedupKey = "${botId}_${symbol}_${timeframe}_$candleStartTime"
                if (lastCandleProcessed[dedupKey] == candleStartTime) return@forEach
                lastCandleProcessed[dedupKey] = candleStartTime

                // 1. Process Open Position Bar Counting & Emergency Exits
                val currentW1 = wallets[botId] ?: wallet
                val pos = currentW1.openPositions.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
                if (pos != null) {
                    val updatedBars = pos.entryTimeframeBarCount + 1
                    var exitReason: String? = null

                    if (profile.maxHoldClosedBars != null && updatedBars >= profile.maxHoldClosedBars) {
                        exitReason = "MAX_HOLD_BARS"
                    } else if (pos.botId == "SMPE_BOT") {
                        val isLongFlip = pos.direction == "LONG" && card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT")
                        val isLongRatioDrop = pos.direction == "LONG" && updatedBars >= 2 && card3.capitalRatio < 1.15
                        val isShortFlip = pos.direction == "SHORT" && card3.regimeLabel in setOf("ACCUMULATION", "SPONSORED_RALLY")
                        val isShortRatioRise = pos.direction == "SHORT" && updatedBars >= 2 && card3.capitalRatio > 0.87
                        if (isLongFlip || isLongRatioDrop || isShortFlip || isShortRatioRise) {
                            exitReason = "SIGNAL_EMERGENCY_EXIT"
                        }
                    } else if (pos.botId == "SMPE_CONSENSUS") {
                        if (pos.direction == "LONG") {
                            if (card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT") ||
                                (updatedBars >= 2 && prevConsensusKey != null && currConsensusKey != prevConsensusKey && card8.consensusState in setOf("LONG TRAP", "BEARISH DISTRIBUTION WALL", "STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE"))
                            ) {
                                exitReason = "SIGNAL_EMERGENCY_EXIT"
                            }
                        } else if (pos.direction == "SHORT") {
                            if (card3.regimeLabel in setOf("ACCUMULATION", "SPONSORED_RALLY") ||
                                (updatedBars >= 2 && prevConsensusKey != null && currConsensusKey != prevConsensusKey && card8.consensusState in setOf("SHORT TRAP", "CAPITULATION REVERSAL", "STRONG BULLISH CONTINUATION", "SHORT SQUEEZE"))
                            ) {
                                exitReason = "SIGNAL_EMERGENCY_EXIT"
                            }
                        }
                    } else if (pos.botId == "CONSENSUS_TRANSITION") {
                        if (updatedBars >= 2 && prevConsensusKey != null && currConsensusKey != prevConsensusKey) {
                            if (pos.direction == "LONG") {
                                if (card8.consensusState in setOf("LONG TRAP", "BEARISH DISTRIBUTION WALL", "STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE") ||
                                    (card8.mechanicsBias == "BEARISH" && card8.confidencePct >= 60) ||
                                    card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT")
                                ) {
                                    exitReason = "SIGNAL_EMERGENCY_EXIT"
                                }
                            } else if (pos.direction == "SHORT") {
                                if (card8.consensusState in setOf("SHORT TRAP", "CAPITULATION REVERSAL", "STRONG BULLISH CONTINUATION", "SHORT SQUEEZE") ||
                                    (card8.mechanicsBias == "BULLISH" && card8.confidencePct >= 60)
                                ) {
                                    exitReason = "SIGNAL_EMERGENCY_EXIT"
                                }
                            }
                        }
                    } else if (pos.direction == "LONG") {
                        if (card7.activeRegime in listOf("LONG TRAP", "ASK ABSORPTION") ||
                            (updatedBars >= 2 && card7.momentumLabel.contains("EXHAUSTING")) ||
                            card8.consensusState in listOf("LONG LIQUIDATION CASCADE", "BEARISH DISTRIBUTION WALL")
                        ) {
                            exitReason = "SIGNAL_EMERGENCY_EXIT"
                        }
                    } else if (pos.direction == "SHORT") {
                        if (card7.activeRegime in listOf("SHORT TRAP", "BID ABSORPTION") ||
                            (updatedBars >= 2 && card7.momentumLabel.contains("EXHAUSTING")) ||
                            card8.consensusState in listOf("SHORT SQUEEZE", "BULLISH ABSORPTION TRAP")
                        ) {
                            exitReason = "SIGNAL_EMERGENCY_EXIT"
                        }
                    }

                    // Optional ADX-Anchored VWAP trend-break exit
                    if (exitReason == null && adxVwap > 0.0 && updatedBars >= 2) {
                        if (pos.direction == "LONG" && livePrice < adxVwap * 0.995 && (card7.momentumLabel.contains("EXHAUSTING") || card8.confidencePct < 50)) {
                            exitReason = "AVWAP_BREAK_EXIT"
                        } else if (pos.direction == "SHORT" && livePrice > adxVwap * 1.005 && (card7.momentumLabel.contains("EXHAUSTING") || card8.confidencePct < 50)) {
                            exitReason = "AVWAP_BREAK_EXIT"
                        }
                    }

                    if (exitReason != null) {
                        closePositionInternal(wallets[botId] ?: currentW1, pos, livePrice, exitReason, nowMs)
                        needSave = true
                    } else {
                        val currentW2 = wallets[botId] ?: currentW1
                        val updatedPositions = currentW2.openPositions.map {
                            if (it.id == pos.id) it.copy(entryTimeframeBarCount = updatedBars, adxVwap = adxVwap) else it
                        }
                        wallets[botId] = currentW2.copy(openPositions = updatedPositions)
                        needSave = true
                    }
                }

                // 2. Process Signal Entry (If flat on this symbol)
                val currentW3 = wallets[botId] ?: wallet
                val currentFlat = currentW3.openPositions.none { it.symbol.equals(symbol, ignoreCase = true) }
                if (currentFlat && currentW3.equity > 10.0) {
                    val entryDirection = evaluateSignalEntry(
                        botId = botId,
                        timeframe = timeframe,
                        currConsensusKey = currConsensusKey,
                        prevConsensusKey = prevConsensusKey,
                        prevConsensus = prevConsensus,
                        prevHeadline = prevHeadline,
                        prevIntent = prevIntent,
                        card3 = card3,
                        card6 = card6,
                        card7 = card7,
                        card8 = card8
                    )
                    if (entryDirection != null && structEnvelope.evaluateEntryFilter(entryDirection)) {
                        openPositionInternal(
                            wallet = wallets[botId] ?: currentW3,
                            profile = profile,
                            symbol = symbol,
                            timeframe = timeframe,
                            direction = entryDirection,
                            livePrice = livePrice,
                            nowMs = nowMs,
                            recentCandles = recentCandles,
                            card3 = card3,
                            card5 = card5,
                            card6 = card6,
                            card7 = card7,
                            card8 = card8,
                            card9 = card9,
                            prevConsensus = prevConsensus,
                            adxValue = adxValue,
                            adxVwap = adxVwap,
                            structEnvelope = structEnvelope
                        )
                        needSave = true
                    }
                }
            }

            lastClosedConsensusBySymbol[symbol] = currConsensusKey

            if (needSave) {
                storage?.saveWallets(wallets)
            }
        }
    }

    private fun evaluateSignalEntry(
        botId: String,
        timeframe: String,
        currConsensusKey: String,
        prevConsensusKey: String?,
        prevConsensus: String?,
        prevHeadline: String?,
        prevIntent: String?,
        card3: Card3SmpeState,
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState
    ): String? {
        val is1m = timeframe.equals("1m", ignoreCase = true)
        val confBoost = if (is1m) 5 else 0
        val minEffort = if (is1m) 0.50 else 0.00

        val rawDirection = when (botId) {
            "ALPHA_MOMENTUM" -> {
                when {
                    (card8.consensusState == "STRONG BULLISH CONTINUATION" ||
                     (card8.intentState == "INITIATIVE BUYING (UNCONFIRMED)" && card8.invVsFlowLabel == "CONFIRMED EXPANSION")) &&
                    card8.confidencePct >= (75 + confBoost) && card8.tradeConviction == "HIGH" &&
                    card8.marketState.riskLevel != "EXTREME" && card7.debugState.effortRatio >= minEffort -> "LONG"

                    (card8.consensusState == "STRONG BEARISH CONTINUATION" ||
                     (card8.intentState == "INITIATIVE SHORTING (UNCONFIRMED)" && card8.invVsFlowLabel == "CONFIRMED DISTRIBUTION")) &&
                    card8.confidencePct >= (75 + confBoost) && card8.tradeConviction == "HIGH" &&
                    card8.marketState.riskLevel != "EXTREME" && card7.debugState.effortRatio >= minEffort -> "SHORT"

                    else -> null
                }
            }
            "SMPE_BOT" -> {
                val isLong = card3.capitalRatio >= 1.50 &&
                        card3.regimeLabel in setOf("ACCUMULATION", "SPONSORED_RALLY", "NEUTRAL") &&
                        card8.mechanicsBias == "BULLISH" &&
                        !card8.invVsFlowLabel.contains("DISTRIBUTION") &&
                        card8.confidencePct >= (50 + confBoost) && card7.debugState.effortRatio >= minEffort

                val isShort = (card3.capitalRatio <= 0.67 || card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT")) &&
                        card8.mechanicsBias == "BEARISH" &&
                        !card8.invVsFlowLabel.contains("ACCUMULATION") &&
                        card8.confidencePct >= (50 + confBoost) && card7.debugState.effortRatio >= minEffort

                when {
                    isLong -> "LONG"
                    isShort -> "SHORT"
                    else -> null
                }
            }
            "SMPE_CONSENSUS" -> {
                if (prevConsensusKey != null && currConsensusKey != prevConsensusKey && card8.confidencePct >= (60 + confBoost) && card7.debugState.effortRatio >= minEffort) {
                    val isLong = card3.capitalRatio >= 1.35 &&
                            card3.regimeLabel !in setOf("DISTRIBUTION", "ABANDONMENT") &&
                            !card8.invVsFlowLabel.contains("DISTRIBUTION") &&
                            (prevConsensus !in setOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE") && prevIntent != "INITIATIVE BUYING") &&
                            (card8.consensusState in setOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE", "CAPITULATION REVERSAL") ||
                             card8.marketState.headline in setOf("ACCUMULATION BREAKOUT", "HIGH-CONVICTION BULLISH EXPANSION") ||
                             card8.intentState == "INITIATIVE BUYING") &&
                            card8.mechanicsBias == "BULLISH"

                    val isShort = (card3.capitalRatio <= 0.74 || card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT")) &&
                            card3.regimeLabel !in setOf("ACCUMULATION", "SPONSORED_RALLY") &&
                            !card8.invVsFlowLabel.contains("ACCUMULATION") &&
                            (prevConsensus !in setOf("STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE") && prevIntent != "INITIATIVE SHORTING") &&
                            (card8.consensusState in setOf("STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE", "BEARISH DISTRIBUTION WALL") ||
                             card8.marketState.headline in setOf("DISTRIBUTIVE BREAKOUT", "HIGH-CONVICTION BEARISH EXPANSION") ||
                             card8.intentState == "INITIATIVE SHORTING") &&
                            card8.mechanicsBias == "BEARISH"

                    when {
                        isLong -> "LONG"
                        isShort -> "SHORT"
                        else -> null
                    }
                } else null
            }
            "CONSENSUS_TRANSITION" -> {
                if (prevConsensusKey != null && currConsensusKey != prevConsensusKey && card8.confidencePct >= (55 + confBoost) && card7.debugState.effortRatio >= minEffort) {
                    val isLong = card8.mechanicsBias == "BULLISH" &&
                            (prevConsensus !in setOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE") && prevIntent != "INITIATIVE BUYING") &&
                            (card8.consensusState in setOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE", "CAPITULATION REVERSAL") ||
                             card8.marketState.headline in setOf("ACCUMULATION BREAKOUT", "HIGH-CONVICTION BULLISH EXPANSION") ||
                             card8.intentState == "INITIATIVE BUYING")

                    val isShort = card8.mechanicsBias == "BEARISH" &&
                            (prevConsensus !in setOf("STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE") && prevIntent != "INITIATIVE SHORTING") &&
                            (card8.consensusState in setOf("STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE", "BEARISH DISTRIBUTION WALL") ||
                             card8.marketState.headline in setOf("DISTRIBUTIVE BREAKOUT", "HIGH-CONVICTION BEARISH EXPANSION") ||
                             card8.intentState == "INITIATIVE SHORTING")

                    when {
                        isLong -> "LONG"
                        isShort -> "SHORT"
                        else -> null
                    }
                } else null
            }
            else -> null
        }

        if (rawDirection == "LONG") {
            // 1. Block "BUYING INTO DISTRIBUTION" Longs across all bots
            if (card8.invVsFlowLabel.contains("DISTRIBUTION", ignoreCase = true)) {
                return null
            }
            // 2. Require Effort Confirmation on "ACCUMULATION BREAKOUT" Longs
            if (card8.marketState.headline.equals("ACCUMULATION BREAKOUT", ignoreCase = true)) {
                val requiredEffort = if (is1m) 0.50 else 0.45
                if (card7.debugState.effortRatio < requiredEffort) {
                    return null
                }
            }
        }

        return rawDirection
    }

    private fun openPositionInternal(
        wallet: BotWalletState,
        profile: BotProfileConfig,
        symbol: String,
        timeframe: String,
        direction: String,
        livePrice: Double,
        nowMs: Long,
        recentCandles: List<KlineCandle>,
        card3: Card3SmpeState,
        card5: Card5FundingState,
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState,
        card9: Card9CvdState,
        prevConsensus: String?,
        adxValue: Double = 0.0,
        adxVwap: Double = 0.0,
        structEnvelope: com.siam.perpradar.data.structure.StructuralContextEnvelope = com.siam.perpradar.data.structure.StructuralContextEnvelope()
    ) {
        val slippageFactor = 1.0 + (if (direction == "LONG") profile.slippageBps else -profile.slippageBps)
        val entryPrice = livePrice * slippageFactor

        // Compute medianRangePct from last 14 closed candles
        val closedCandles = recentCandles.dropLast(1).takeLast(14)
        val ranges = closedCandles.map { c ->
            if (c.close > 0) (c.high - c.low) / c.close else 0.008
        }.sorted()
        val medianRangePct = if (ranges.isNotEmpty()) ranges[ranges.size / 2].coerceIn(0.003, 0.025) else 0.008

        // Compute dynamic stopLossPct from swing structure
        val stopLossPct = if (direction == "LONG") {
            val swingLow = recentCandles.takeLast(profile.swingLookbackBars).minOfOrNull { it.low } ?: livePrice
            val rawSl = swingLow * (1.0 - 0.5 * medianRangePct)
            ((entryPrice - rawSl) / entryPrice).coerceIn(0.0045, 0.0220)
        } else {
            val swingHigh = recentCandles.takeLast(profile.swingLookbackBars).maxOfOrNull { it.high } ?: livePrice
            val rawSl = swingHigh * (1.0 + 0.5 * medianRangePct)
            ((rawSl - entryPrice) / entryPrice).coerceIn(0.0045, 0.0220)
        }

        val takeProfitPct = stopLossPct * profile.rewardRiskMultiple
        val trailingActivationPct = stopLossPct
        val trailingStopPct = (0.75 * medianRangePct).coerceIn(0.0040, 0.0150)

        // Risk-normalized position sizing with Market Structure sizeMultiplier
        val roundTripFeeRate = profile.takerFeeRate * 2.0
        val targetRiskUsd = wallet.equity * profile.riskPerTradePct
        val rawNotional = targetRiskUsd / (stopLossPct + roundTripFeeRate)
        val margin = (rawNotional / profile.leverage * structEnvelope.sizeMultiplier).coerceAtMost(wallet.equity * profile.maxMarginAllocationPct)

        val notionalValue = margin * profile.leverage
        val positionSize = notionalValue / entryPrice
        val fee = notionalValue * profile.takerFeeRate

        val stopLossPrice = if (direction == "LONG") entryPrice * (1.0 - stopLossPct) else entryPrice * (1.0 + stopLossPct)
        val takeProfitPrice = if (direction == "LONG") entryPrice * (1.0 + takeProfitPct) else entryPrice * (1.0 - takeProfitPct)
        val liqPrice = if (direction == "LONG") entryPrice * (1.0 - (1.0 / profile.leverage) + 0.005) else entryPrice * (1.0 + (1.0 / profile.leverage) - 0.005)

        var entrySnap = EntryTelemetrySnapshot(
            smpeRegime = card3.regimeLabel,
            smpeDominanceRatio = card3.capitalRatio,
            smpeLongDeltaPct = card3.longCapitalDeltaPct,
            smpeShortDeltaPct = card3.shortCapitalDeltaPct,
            smpeInvMomentumPct = card3.inventoryMomentum,
            prevConsensusState = prevConsensus ?: "NONE",
            consensusState = card8.consensusState,
            marketHeadline = card8.marketState.headline,
            confidencePct = card8.confidencePct,
            smpeScore = card8.debugState.smpeScore,
            oiScore = card8.debugState.oiScore,
            orderFlowScore = card8.debugState.ofScore,
            momentumScore = card8.debugState.momentumScore,
            persistenceScore = card8.debugState.persistenceScore,
            mechanicsBias = card8.mechanicsBias,
            tradeConviction = card8.tradeConviction,
            intentState = card8.intentState,
            invVsFlow = card8.invVsFlowLabel,
            oiRegime = card6.activeRegime,
            oiDeltaPct = card6.oiDeltaPercent,
            oiPctile50 = card6.oiPercentile50,
            leverageScore = card6.leverageScore,
            flowRegime = card7.activeRegime,
            effortRatio = card7.debugState.effortRatio,
            flowEfficiency = card7.debugState.flowEfficiency,
            dirEfficiency = card7.directionalEfficiency,
            netDeltaPct = card7.deltaPct,
            fundingRate = card5.fundingRatePct,
            markIndexBasisPct = card5.markIndexBasisPct,
            cvdTrend = if (card9.isTrendingUp) "UPTREND" else "DOWNTREND",
            adxValue = adxValue,
            adxVwap = adxVwap,
            campaignState = structEnvelope.campaign.state.name,
            campaignScore = structEnvelope.campaign.campaignScore,
            campaignConfidence = structEnvelope.campaign.campaignConfidence,
            crowdingState = structEnvelope.crowding.state.name,
            crowdingScore = structEnvelope.crowding.crowdingScore,
            liquidityState = structEnvelope.liquidity.state.name,
            trapIntensity = structEnvelope.liquidity.trapIntensity,
            absorptionState = structEnvelope.absorption.state.name,
            absorptionIntensity = structEnvelope.absorption.absorptionIntensity,
            structuralScore = structEnvelope.structuralScore
        )

        val mlScore = com.siam.perpradar.ml.OnnxMetaFilter.score(
            botId = profile.botId,
            direction = direction,
            timeframe = timeframe,
            entryPrice = entryPrice,
            leverage = profile.leverage,
            stopLossPctUsed = stopLossPct,
            takeProfitPctUsed = takeProfitPct,
            trailingStopPctUsed = trailingStopPct,
            snapshot = entrySnap
        )
        if (mlScore != null) {
            entrySnap = entrySnap.copy(mlWinProb = mlScore)
        }

        val newPos = PaperPosition(
            id = "POS_${nowMs}_${(1000..9999).random()}",
            botId = profile.botId,
            symbol = symbol,
            timeframe = timeframe,
            direction = direction,
            entryPrice = entryPrice,
            positionSize = positionSize,
            margin = margin,
            leverage = profile.leverage,
            stopLossPrice = stopLossPrice,
            takeProfitPrice = takeProfitPrice,
            highWatermarkPrice = entryPrice,
            openedAtMs = nowMs,
            entryFeePaid = fee,
            stopLossPctUsed = stopLossPct,
            takeProfitPctUsed = takeProfitPct,
            trailingStopPctUsed = trailingStopPct,
            liquidationPrice = liqPrice,
            adxVwap = adxVwap,
            entrySnapshot = entrySnap
        )

        val newBalance = wallet.balance - fee
        val updatedOpen = wallet.openPositions + newPos
        wallets[profile.botId] = wallet.copy(
            balance = newBalance,
            equity = newBalance,
            openPositions = updatedOpen,
            totalFeesPaid = wallet.totalFeesPaid + fee
        )
    }

    private fun closePositionInternal(
        wallet: BotWalletState,
        pos: PaperPosition,
        exitPrice: Double,
        exitReason: String,
        nowMs: Long
    ) {
        val profile = profiles[pos.botId] ?: return
        val exitSlippage = 1.0 + (if (pos.direction == "LONG") -profile.slippageBps else profile.slippageBps)
        val cleanExitPrice = exitPrice * exitSlippage
        val notionalValue = pos.positionSize * cleanExitPrice
        val exitFee = notionalValue * profile.takerFeeRate

        val grossPnl = if (pos.direction == "LONG") {
            (cleanExitPrice - pos.entryPrice) * pos.positionSize
        } else {
            (pos.entryPrice - cleanExitPrice) * pos.positionSize
        }

        val roundTripFees = pos.entryFeePaid + exitFee + pos.realizedFundingFees
        val netPnl = grossPnl - roundTripFees
        val roiPct = (netPnl / pos.margin) * 100.0

        val closedTrade = ClosedPaperTrade(
            id = "TRD_${nowMs}_${(1000..9999).random()}",
            botId = pos.botId,
            symbol = pos.symbol,
            timeframe = pos.timeframe,
            direction = pos.direction,
            entryPrice = pos.entryPrice,
            exitPrice = cleanExitPrice,
            positionSize = pos.positionSize,
            margin = pos.margin,
            grossPnl = grossPnl,
            netPnl = netPnl,
            roiPct = roiPct,
            feesPaid = roundTripFees,
            exitReason = exitReason,
            openedAtMs = pos.openedAtMs,
            closedAtMs = nowMs,
            adxVwap = pos.adxVwap,
            entrySnapshot = pos.entrySnapshot,
            maxFavorableExcursionPct = pos.maxFavorableExcursionPct,
            maxAdverseExcursionPct = pos.maxAdverseExcursionPct,
            tp1Hit = pos.tp1Hit,
            holdBars = pos.entryTimeframeBarCount,
            leverage = pos.leverage,
            stopLossPctUsed = pos.stopLossPctUsed,
            takeProfitPctUsed = pos.takeProfitPctUsed,
            trailingStopPctUsed = pos.trailingStopPctUsed,
            realizedFundingFees = pos.realizedFundingFees
        )

        val isWin = netPnl > 0
        val balanceDelta = grossPnl - exitFee - pos.realizedFundingFees
        val newBalance = wallet.balance + balanceDelta
        val updatedOpen = wallet.openPositions.filter { it.id != pos.id }
        val updatedClosed = (listOf(closedTrade) + wallet.closedTrades).take(50)

        wallets[pos.botId] = wallet.copy(
            balance = newBalance,
            equity = newBalance,
            openPositions = updatedOpen,
            closedTrades = updatedClosed,
            winCount = if (isWin) wallet.winCount + 1 else wallet.winCount,
            lossCount = if (!isWin) wallet.lossCount + 1 else wallet.lossCount,
            totalFeesPaid = wallet.totalFeesPaid + exitFee
        )
    }

    private data class AdxVwapResult(
        val adx: Double = 0.0,
        val avwap: Double = 0.0,
        val isAnchored: Boolean = false
    )

    private fun calculateAdxAnchoredVwap(candles: List<KlineCandle>, period: Int = 14): AdxVwapResult {
        if (candles.size < period * 2) return AdxVwapResult()

        var prevHigh = candles[0].high
        var prevLow = candles[0].low
        var prevClose = candles[0].close

        val trList = mutableListOf<Double>()
        val plusDmList = mutableListOf<Double>()
        val minusDmList = mutableListOf<Double>()

        for (i in 1 until candles.size) {
            val c = candles[i]
            val tr = maxOf(c.high - c.low, abs(c.high - prevClose), abs(c.low - prevClose))
            val upMove = c.high - prevHigh
            val downMove = prevLow - c.low

            val plusDm = if (upMove > downMove && upMove > 0) upMove else 0.0
            val minusDm = if (downMove > upMove && downMove > 0) downMove else 0.0

            trList.add(tr)
            plusDmList.add(plusDm)
            minusDmList.add(minusDm)

            prevHigh = c.high
            prevLow = c.low
            prevClose = c.close
        }

        if (trList.size < period) return AdxVwapResult()

        var smoothedTr = trList.take(period).sum()
        var smoothedPlusDm = plusDmList.take(period).sum()
        var smoothedMinusDm = minusDmList.take(period).sum()

        val dxList = mutableListOf<Double>()

        for (i in period until trList.size) {
            smoothedTr = smoothedTr - (smoothedTr / period) + trList[i]
            smoothedPlusDm = smoothedPlusDm - (smoothedPlusDm / period) + plusDmList[i]
            smoothedMinusDm = smoothedMinusDm - (smoothedMinusDm / period) + minusDmList[i]

            val plusDi = if (smoothedTr > 0) (smoothedPlusDm / smoothedTr) * 100.0 else 0.0
            val minusDi = if (smoothedTr > 0) (smoothedMinusDm / smoothedTr) * 100.0 else 0.0
            val diSum = plusDi + minusDi
            val dx = if (diSum > 0) (abs(plusDi - minusDi) / diSum) * 100.0 else 0.0
            dxList.add(dx)
        }

        if (dxList.size < period) return AdxVwapResult()

        var adx = dxList.take(period).average()
        for (i in period until dxList.size) {
            adx = ((adx * (period - 1)) + dxList[i]) / period
        }

        var anchorIndex = -1
        var isAnchored = false

        if (adx >= 25.0) {
            isAnchored = true
            anchorIndex = (candles.size - dxList.size).coerceAtLeast(0)
        }

        if (!isAnchored || anchorIndex < 0 || anchorIndex >= candles.size) {
            return AdxVwapResult(adx = adx, avwap = 0.0, isAnchored = false)
        }

        var cumTpVol = 0.0
        var cumVol = 0.0

        for (i in anchorIndex until candles.size) {
            val c = candles[i]
            val tp = (c.high + c.low + c.close) / 3.0
            cumTpVol += tp * c.volume
            cumVol += c.volume
        }

        val avwap = if (cumVol > 0) cumTpVol / cumVol else 0.0
        return AdxVwapResult(adx = adx, avwap = avwap, isAnchored = isAnchored)
    }

    fun exportBotArenaDetailedCsv(): String {
        return synchronized(this) {
            val sb = StringBuilder()
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

            sb.appendLine("--- PAPER_BOT_DETAILED_EXECUTION_AND_ML_JOURNAL ---")
            sb.appendLine("tradeId,botId,symbol,timeframe,direction,openedAtUtc,closedAtUtc,entryPrice,exitPrice,positionSize,margin,leverage,grossPnl,netPnl,roiPct,feesPaid,realizedFunding,exitReason,holdBars,mfePct,maePct,stopLossPctUsed,takeProfitPctUsed,trailingStopPctUsed,smpeRegime,smpeDominanceRatio,smpeLongDeltaPct,smpeShortDeltaPct,smpeInvMomentum,prevConsensusState,consensusState,marketHeadline,confidencePct,smpeScore,oiScore,orderFlowScore,momentumScore,persistenceScore,mechanicsBias,tradeConviction,intentState,invVsFlow,oiRegime,oiDeltaPct,oiPctile50,leverageScore,flowRegime,effortRatio,flowEfficiency,dirEfficiency,netDeltaPct,fundingRatePct,markIndexBasisPct,cvdTrend,mlWinProb,adxValue,adxVwap,campaignState,campaignScore,campaignConfidence,crowdingState,crowdingScore,liquidityState,trapIntensity,absorptionState,absorptionIntensity,structuralScore,isWin")

            wallets.values.flatMap { it.closedTrades }.sortedByDescending { it.closedAtMs }.forEach { trd ->
                val openUtc = dateFormat.format(Date(trd.openedAtMs))
                val closeUtc = dateFormat.format(Date(trd.closedAtMs))
                val s = trd.entrySnapshot
                val isWin = if (trd.netPnl > 0) "WIN" else "LOSS"

                val row = listOf(
                    trd.id, trd.botId, trd.symbol, trd.timeframe, trd.direction,
                    openUtc, closeUtc,
                    String.format(Locale.US, "%.5f", trd.entryPrice),
                    String.format(Locale.US, "%.5f", trd.exitPrice),
                    String.format(Locale.US, "%.4f", trd.positionSize),
                    String.format(Locale.US, "%.2f", trd.margin),
                    String.format(Locale.US, "%.1f", trd.leverage),
                    String.format(Locale.US, "%+.2f", trd.grossPnl),
                    String.format(Locale.US, "%+.2f", trd.netPnl),
                    String.format(Locale.US, "%+.2f", trd.roiPct),
                    String.format(Locale.US, "%.4f", trd.feesPaid),
                    String.format(Locale.US, "%+.4f", trd.realizedFundingFees),
                    trd.exitReason, trd.holdBars,
                    String.format(Locale.US, "%+.2f", trd.maxFavorableExcursionPct),
                    String.format(Locale.US, "%+.2f", trd.maxAdverseExcursionPct),
                    String.format(Locale.US, "%.4f", trd.stopLossPctUsed),
                    String.format(Locale.US, "%.4f", trd.takeProfitPctUsed),
                    String.format(Locale.US, "%.4f", trd.trailingStopPctUsed),
                    s.smpeRegime, String.format(Locale.US, "%.2f", s.smpeDominanceRatio),
                    String.format(Locale.US, "%+.2f", s.smpeLongDeltaPct),
                    String.format(Locale.US, "%+.2f", s.smpeShortDeltaPct),
                    String.format(Locale.US, "%+.2f", s.smpeInvMomentumPct),
                    s.prevConsensusState, s.consensusState, s.marketHeadline,
                    s.confidencePct, s.smpeScore, s.oiScore, s.orderFlowScore, s.momentumScore, s.persistenceScore,
                    s.mechanicsBias, s.tradeConviction, s.intentState, s.invVsFlow,
                    s.oiRegime, String.format(Locale.US, "%+.2f", s.oiDeltaPct),
                    String.format(Locale.US, "%.1f", s.oiPctile50), s.leverageScore,
                    s.flowRegime, String.format(Locale.US, "%.2f", s.effortRatio),
                    String.format(Locale.US, "%.4f", s.flowEfficiency),
                    String.format(Locale.US, "%+.4f", s.dirEfficiency),
                    String.format(Locale.US, "%+.2f", s.netDeltaPct),
                    String.format(Locale.US, "%+.4f", s.fundingRate),
                    String.format(Locale.US, "%+.4f", s.markIndexBasisPct),
                    s.cvdTrend,
                    if (s.mlWinProb >= 0f) String.format(Locale.US, "%.4f", s.mlWinProb) else "N/A",
                    String.format(Locale.US, "%.1f", s.adxValue),
                    String.format(Locale.US, "%.5f", s.adxVwap),
                    s.campaignState,
                    s.campaignScore,
                    s.campaignConfidence,
                    s.crowdingState,
                    s.crowdingScore,
                    s.liquidityState,
                    String.format(Locale.US, "%.2f", s.trapIntensity),
                    s.absorptionState,
                    String.format(Locale.US, "%.2f", s.absorptionIntensity),
                    s.structuralScore,
                    isWin
                )
                sb.appendLine(row.joinToString(","))
            }
            sb.toString()
        }
    }

    fun getArenaState(): Card10BotArenaState {
        return synchronized(this) {
            val allClosed = wallets.values.flatMap { it.closedTrades }.sortedByDescending { it.closedAtMs }.take(20)
            Card10BotArenaState(
                isArenaRunning = isArenaRunning,
                wallets = wallets.toMap(),
                recentTrades = allClosed
            )
        }
    }
}
