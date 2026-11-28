package com.siam.perpradar.data.engine

import android.content.Context
import com.siam.perpradar.data.model.*
import com.siam.perpradar.data.storage.BotArenaStorage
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
            val store = BotArenaStorage(context.applicationContext)
            storage = store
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

                    val updatedPos = pos.copy(
                        highWatermarkPrice = newHighWatermark,
                        unrealizedPnl = rawPnl,
                        unrealizedRoiPct = unrealizedRoiPct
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
        card3: Card3SmpeState,
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState,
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
                        val isLongRatioDrop = pos.direction == "LONG" && pos.entryTimeframeBarCount >= 2 && card3.capitalRatio < 1.15
                        val isShortFlip = pos.direction == "SHORT" && card3.regimeLabel in setOf("ACCUMULATION", "SPONSORED_RALLY")
                        val isShortRatioRise = pos.direction == "SHORT" && pos.entryTimeframeBarCount >= 2 && card3.capitalRatio > 0.87
                        if (isLongFlip || isLongRatioDrop || isShortFlip || isShortRatioRise) {
                            exitReason = "SIGNAL_EMERGENCY_EXIT"
                        }
                    } else if (pos.botId == "SMPE_CONSENSUS") {
                        if (pos.direction == "LONG") {
                            if (card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT") ||
                                (prevConsensusKey != null && currConsensusKey != prevConsensusKey && card8.consensusState in setOf("LONG TRAP", "BEARISH DISTRIBUTION WALL", "STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE"))
                            ) {
                                exitReason = "SIGNAL_EMERGENCY_EXIT"
                            }
                        } else if (pos.direction == "SHORT") {
                            if (card3.regimeLabel in setOf("ACCUMULATION", "SPONSORED_RALLY") ||
                                (prevConsensusKey != null && currConsensusKey != prevConsensusKey && card8.consensusState in setOf("SHORT TRAP", "CAPITULATION REVERSAL", "STRONG BULLISH CONTINUATION", "SHORT SQUEEZE"))
                            ) {
                                exitReason = "SIGNAL_EMERGENCY_EXIT"
                            }
                        }
                    } else if (pos.botId == "CONSENSUS_TRANSITION") {
                        if (prevConsensusKey != null && currConsensusKey != prevConsensusKey) {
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
                            card7.momentumLabel.contains("EXHAUSTING") ||
                            card8.consensusState in listOf("LONG LIQUIDATION CASCADE", "BEARISH DISTRIBUTION WALL")
                        ) {
                            exitReason = "SIGNAL_EMERGENCY_EXIT"
                        }
                    } else if (pos.direction == "SHORT") {
                        if (card7.activeRegime in listOf("SHORT TRAP", "BID ABSORPTION") ||
                            card7.momentumLabel.contains("EXHAUSTING") ||
                            card8.consensusState in listOf("SHORT SQUEEZE", "BULLISH ABSORPTION TRAP")
                        ) {
                            exitReason = "SIGNAL_EMERGENCY_EXIT"
                        }
                    }

                    if (exitReason != null) {
                        closePositionInternal(wallets[botId] ?: currentW1, pos, livePrice, exitReason, nowMs)
                        needSave = true
                    } else {
                        val currentW2 = wallets[botId] ?: currentW1
                        val updatedPositions = currentW2.openPositions.map {
                            if (it.id == pos.id) it.copy(entryTimeframeBarCount = updatedBars) else it
                        }
                        wallets[botId] = currentW2.copy(openPositions = updatedPositions)
                        needSave = true
                    }
                }

                // 2. Process Signal Entry (If flat on this symbol)
                val currentW3 = wallets[botId] ?: wallet
                val currentFlat = currentW3.openPositions.none { it.symbol.equals(symbol, ignoreCase = true) }
                if (currentFlat && currentW3.equity > 10.0) {
                    val entryDirection = evaluateSignalEntry(botId, currConsensusKey, prevConsensusKey, prevConsensus, prevHeadline, prevIntent, card3, card6, card7, card8)
                    if (entryDirection != null) {
                        openPositionInternal(wallets[botId] ?: currentW3, profile, symbol, timeframe, entryDirection, livePrice, nowMs, recentCandles)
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
        return when (botId) {
            "ALPHA_MOMENTUM" -> {
                when {
                    (card8.consensusState == "STRONG BULLISH CONTINUATION" ||
                     (card8.intentState == "INITIATIVE BUYING (UNCONFIRMED)" && card8.invVsFlowLabel == "CONFIRMED EXPANSION")) &&
                    card8.confidencePct >= 75 && card8.tradeConviction == "HIGH" && card8.marketState.riskLevel != "EXTREME" -> "LONG"

                    (card8.consensusState == "STRONG BEARISH CONTINUATION" ||
                     (card8.intentState == "INITIATIVE SHORTING (UNCONFIRMED)" && card8.invVsFlowLabel == "CONFIRMED DISTRIBUTION")) &&
                    card8.confidencePct >= 75 && card8.tradeConviction == "HIGH" && card8.marketState.riskLevel != "EXTREME" -> "SHORT"

                    else -> null
                }
            }
            "SMPE_BOT" -> {
                val isLong = card3.capitalRatio >= 1.50 &&
                        card3.regimeLabel in setOf("ACCUMULATION", "SPONSORED_RALLY", "NEUTRAL") &&
                        card8.mechanicsBias == "BULLISH" &&
                        !card8.invVsFlowLabel.contains("DISTRIBUTION")

                val isShort = (card3.capitalRatio <= 0.67 || card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT")) &&
                        card8.mechanicsBias == "BEARISH" &&
                        !card8.invVsFlowLabel.contains("ACCUMULATION")

                when {
                    isLong -> "LONG"
                    isShort -> "SHORT"
                    else -> null
                }
            }
            "SMPE_CONSENSUS" -> {
                if (prevConsensusKey != null && currConsensusKey != prevConsensusKey && card8.confidencePct >= 60) {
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
                if (prevConsensusKey != null && currConsensusKey != prevConsensusKey) {
                    val isLong = card8.mechanicsBias == "BULLISH" && card8.confidencePct >= 55 &&
                            (prevConsensus !in setOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE") && prevIntent != "INITIATIVE BUYING") &&
                            (card8.consensusState in setOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE", "CAPITULATION REVERSAL") ||
                             card8.marketState.headline in setOf("ACCUMULATION BREAKOUT", "HIGH-CONVICTION BULLISH EXPANSION") ||
                             card8.intentState == "INITIATIVE BUYING")

                    val isShort = card8.mechanicsBias == "BEARISH" && card8.confidencePct >= 55 &&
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
    }

    private fun openPositionInternal(
        wallet: BotWalletState,
        profile: BotProfileConfig,
        symbol: String,
        timeframe: String,
        direction: String,
        livePrice: Double,
        nowMs: Long,
        recentCandles: List<KlineCandle>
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

        // Risk-normalized position sizing
        val roundTripFeeRate = profile.takerFeeRate * 2.0
        val targetRiskUsd = wallet.equity * profile.riskPerTradePct
        val rawNotional = targetRiskUsd / (stopLossPct + roundTripFeeRate)
        val margin = (rawNotional / profile.leverage).coerceAtMost(wallet.equity * profile.maxMarginAllocationPct)

        val notionalValue = margin * profile.leverage
        val positionSize = notionalValue / entryPrice
        val fee = notionalValue * profile.takerFeeRate

        val stopLossPrice = if (direction == "LONG") entryPrice * (1.0 - stopLossPct) else entryPrice * (1.0 + stopLossPct)
        val takeProfitPrice = if (direction == "LONG") entryPrice * (1.0 + takeProfitPct) else entryPrice * (1.0 - takeProfitPct)
        val liqPrice = if (direction == "LONG") entryPrice * (1.0 - (1.0 / profile.leverage) + 0.005) else entryPrice * (1.0 + (1.0 / profile.leverage) - 0.005)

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
            liquidationPrice = liqPrice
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
            closedAtMs = nowMs
        )

        val isWin = netPnl > 0
        val balanceDelta = grossPnl - exitFee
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
