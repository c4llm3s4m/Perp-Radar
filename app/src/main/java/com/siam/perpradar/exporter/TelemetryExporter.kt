package com.siam.perpradar.exporter

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.siam.perpradar.data.model.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object TelemetryExporter {

    fun generateAiTextReport(
        symbol: String,
        interval: String,
        connectionMode: ConnectionMode,
        session: SymbolSession,
        card1: Card1MultiTierState,
        card2: Card2PositioningRatioState,
        card3: Card3SmpeState,
        card4: Card4OpenInterestState,
        card5: Card5FundingState,
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState,
        card9: Card9CvdState = Card9CvdState(),
        card10: Card10BotArenaState = Card10BotArenaState(),
        watchlistMode: String = "Persistent (Manual)"
    ): String {
        val now = Date()
        val utcFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val locFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)

        val latestCandle = session.klines.lastOrNull() ?: KlineCandle(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, 0, 0.0, 0.0)

        val sb = StringBuilder()
        sb.appendLine("================================================================================")
        sb.appendLine("                      PERP RADAR TELEMETRY AI REPORT                          ")
        sb.appendLine("================================================================================")
        sb.appendLine("1. HEADER & CONTEXT")
        sb.appendLine("  Symbol                : ${symbol.uppercase()}")
        sb.appendLine("  Active Timeframe      : $interval")
        sb.appendLine("  Export Timestamp (UTC): ${utcFormat.format(now)}")
        sb.appendLine("  Export Timestamp (Loc): ${locFormat.format(now)}")
        sb.appendLine("  Connection Mode       : ${connectionMode.label}")
        sb.appendLine("  Watchlist Mode        : $watchlistMode")
        sb.appendLine()
        sb.appendLine("2. PRICE & REAL-TIME SUMMARY")
        sb.appendLine("  Real-Time Live Price  : ${formatPriceVal(session.livePrice)}")
        sb.appendLine("  Candle OHLC           : Open ${formatPriceVal(latestCandle.open)} | High ${formatPriceVal(latestCandle.high)} | Low ${formatPriceVal(latestCandle.low)} | Close ${formatPriceVal(latestCandle.close)}")
        sb.appendLine("  Total Candle Volume   : ${String.format(Locale.US, "%.2f", latestCandle.volume)}")
        sb.appendLine("  Taker Buy Volume      : ${String.format(Locale.US, "%.2f", latestCandle.takerBuyBaseVolume)}")
        sb.appendLine("  Taker Sell Volume     : ${String.format(Locale.US, "%.2f", latestCandle.takerSellBaseVolume)}")
        sb.appendLine("  Candle Volume Delta   : ${String.format(Locale.US, "%+.2f", latestCandle.volumeDelta)}")
        sb.appendLine("  Price Change %        : ${String.format(Locale.US, "%+.2f%%", latestCandle.priceChangePct)}")
        sb.appendLine()
        sb.appendLine("3. FLOW CONSENSUS & INTENT ENGINE")
        sb.appendLine("  Market State Headline : ${card8.marketState.headline}")
        sb.appendLine("  Market State Profile  : Trend: ${card8.marketState.trend} | Flow: ${card8.marketState.participation} | Inventory: ${card8.marketState.inventory} | Leverage: ${card8.marketState.crowding} | Risk: ${card8.marketState.riskLevel}")
        sb.appendLine("  Tactical Focus        : ${card8.marketState.expectedBehavior}")
        sb.appendLine("  Consensus State       : ${card8.consensusState}")
        sb.appendLine("  Confidence Score      : ${card8.confidencePct}% (${card8.confidenceLabel})")
        sb.appendLine("  Mechanics Bias        : ${card8.mechanicsBias}")
        sb.appendLine("  Trade Conviction      : ${card8.tradeConviction}")
        sb.appendLine("  Intent State          : ${card8.intentState}")
        sb.appendLine("  Intent Description    : ${card8.intentDescription}")
        sb.appendLine("  Inventory vs Flow     : ${card8.invVsFlowLabel} [${card8.invVsFlowBias}]")
        sb.appendLine("  Narrative             : ${card8.narrative}")
        sb.appendLine("  Last Consensus        : ${card8.lastConsensusText}")
        sb.appendLine("  Consensus History Log :")
        if (card8.consensusHistoryLog.isEmpty()) {
            sb.appendLine("    - None")
        } else {
            card8.consensusHistoryLog.forEach { log ->
                sb.appendLine("    - $log")
            }
        }
        sb.appendLine()
        sb.appendLine("4. SMART MONEY POSITION ENGINE (SMPE)")
        sb.appendLine("  Position Regime       : ${card3.regimeLabel}")
        sb.appendLine("  Dominance Ratio       : ${String.format(Locale.US, "%.2fx", card3.capitalRatio)} [${card3.dominanceLabel}]")
        sb.appendLine("  Long Capital & Delta  : \$${formatMillions(card3.longCapital)} (${String.format(Locale.US, "%+.2f%%", card3.longCapitalDeltaPct)})")
        sb.appendLine("  Short Capital & Delta : \$${formatMillions(card3.shortCapital)} (${String.format(Locale.US, "%+.2f%%", card3.shortCapitalDeltaPct)})")
        sb.appendLine("  Net Inventory         : \$${formatMillions(card3.netInventory)}")
        sb.appendLine("  Inventory Momentum    : ${String.format(Locale.US, "%+.2f%%", card3.inventoryMomentum)}")
        sb.appendLine("  Position Share (L/S)  : ${String.format(Locale.US, "%.2f%% Long / %.2f%% Short", card3.longPositionPct, card3.shortPositionPct)}")
        sb.appendLine()
        sb.appendLine("5. OI FLOW REGIME (LIVE DELTA)")
        sb.appendLine("  Active OI Regime      : ${card6.activeRegime}")
        sb.appendLine("  Mechanics             : ${card6.description}")
        sb.appendLine("  Strength Level        : ${card6.strengthLevel}")
        sb.appendLine("  Leverage Environment  : ${card6.leverageEnvironment} (Score: ${card6.leverageScore}/100 | OI Pctile50: ${String.format(Locale.US, "%.1f%%", card6.oiPercentile50)})")
        if (card6.exitClassification.isApplicable) {
            sb.appendLine("  Exit Classification   : ${card6.exitClassification.classification} (${card6.exitClassification.confidencePct}% | Violence: ${card6.exitClassification.violenceScore}/100)")
            sb.appendLine("  Exit Narrative        : ${card6.exitClassification.narrative}")
            sb.appendLine("  Exit Breakdown        : ${card6.exitClassification.scoreBreakdown.joinToString(" | ")}")
            sb.appendLine("  Exit Evidence         : ${card6.exitClassification.supportingConditions.joinToString(" | ")}")
        }
        sb.appendLine("  CVD Confirmation      : ${card6.cvdConfirmation}")
        sb.appendLine("  Window Price Delta %  : ${String.format(Locale.US, "%+.2f%%", card6.windowPriceDeltaPct)}")
        sb.appendLine("  OI Delta (Contracts)  : ${String.format(Locale.US, "%+.2f", card6.oiDeltaContracts)} (${String.format(Locale.US, "%+.2f%%", card6.oiDeltaPercent)})")
        sb.appendLine()
        sb.appendLine("6. ORDER FLOW REGIME (WYCKOFF V3.5)")
        sb.appendLine("  Active Flow Regime    : ${card7.activeRegime}")
        sb.appendLine("  Comment               : ${card7.regimeComment}")
        sb.appendLine("  Effort vs Result      : ${card7.effortVsResult}")
        sb.appendLine("  Flow Efficiency & St  : ${String.format(Locale.US, "%.4f [%s]", card7.debugState.flowEfficiency, card7.flowEfficiencyLabel)}")
        sb.appendLine("  Dir Efficiency & Bias : ${String.format(Locale.US, "%+.4f [%s]", card7.directionalEfficiency, card7.directionalEfficiencyBias)}")
        sb.appendLine("  Persistence & Momentum: ${card7.persistenceLabel} • ${card7.momentumLabel}")
        sb.appendLine("  Defense State         : ${card7.defenseState}")
        sb.appendLine("  Transition Signal     : ${card7.transitionSignal} (${card7.transitionDesc})")
        sb.appendLine("  Buy Volume            : ${String.format(Locale.US, "%.2f", card7.buyVolume)}")
        sb.appendLine("  Sell Volume           : ${String.format(Locale.US, "%.2f", card7.sellVolume)}")
        sb.appendLine("  Net Delta             : ${String.format(Locale.US, "%+.2f", card7.netDelta)} (${String.format(Locale.US, "%+.2f%%", card7.deltaPct)})")
        sb.appendLine("  Price Delta %         : ${String.format(Locale.US, "%+.2f%%", card7.priceDeltaPct)}")
        sb.appendLine()
        sb.appendLine("7. MULTI-TIER POSITIONING")
        sb.appendLine("  Smart Money Sentiment : ${card1.smartMoneySentiment}")
        if (card1.consistencyNote.isNotEmpty()) {
            sb.appendLine("  Consistency Note      : ${card1.consistencyNote}")
        }
        sb.appendLine("  Retail L/S Ratio      : ${String.format(Locale.US, "%.2f [%s]", card1.retailLsRatio, card1.retailClassification)}")
        sb.appendLine("  Whale Account L/S     : ${String.format(Locale.US, "%.2f [%s]", card1.whaleAccountRatio, card1.whaleAccountClassification)}")
        sb.appendLine("  Whale Position L/S    : ${String.format(Locale.US, "%.2f [%s]", card1.whalePositionRatio, card1.whalePositionClassification)}")
        sb.appendLine()
        sb.appendLine("8. FUNDING RATE & MARK/INDEX BASIS")
        sb.appendLine("  Funding Rate          : ${String.format(Locale.US, "%+.4f%% (Annualized: %+.2f%%)", card5.fundingRatePct, card5.annualizedFundingPct)}")
        sb.appendLine("  Crowding Status       : ${card5.crowdingStatus}")
        sb.appendLine("  Mark Price            : ${formatPriceVal(card5.markPrice)}")
        sb.appendLine("  Index Price           : ${formatPriceVal(card5.indexPrice)}")
        val basisFmt = if (card5.markPrice < 1.0) "%+.5f (%+.4f%%)" else "%+.2f (%+.4f%%)"
        sb.appendLine("  Mark/Index Basis      : ${String.format(Locale.US, basisFmt, card5.markIndexBasis, card5.markIndexBasisPct)}")
        sb.appendLine("  Next Funding Time     : ${card5.countdownText}")
        sb.appendLine()
        sb.appendLine("9. CUMULATIVE VOLUME DELTA (CVD)")
        sb.appendLine("  Latest CVD Delta      : ${String.format(Locale.US, "%+.2f", card9.latestCvd)}")
        sb.appendLine("  CVD Trend             : ${if (card9.isTrendingUp) "BULLISH (UPTREND ↑)" else "BEARISH (DOWNTREND ↓)"}")
        sb.appendLine("  Data Points Count     : ${card9.cvdPoints.size}")
        sb.appendLine()
        sb.appendLine("10. PAPER TRADING BOT ARENA & LEADERBOARD")
        sb.appendLine("  Arena Status          : ${if (card10.isArenaRunning) "RUNNING" else "PAUSED"}")
        sb.appendLine("  Active Bots Count     : ${card10.wallets.size}")
        sb.appendLine("  Active Positions Count: ${card10.wallets.values.sumOf { it.openPositions.size }}")
        card10.wallets.values.sortedByDescending { it.equity }.forEach { w ->
            val roi = ((w.equity - 1000.0) / 1000.0) * 100.0
            sb.appendLine("  - Bot ${w.botId} | Equity: \$${String.format(Locale.US, "%.2f", w.equity)} | ROI: ${String.format(Locale.US, "%+.2f%%", roi)} | Wins: ${w.winCount} | Losses: ${w.lossCount}")
        }
        sb.appendLine()
        sb.appendLine("================================================================================")
        sb.appendLine("                      EMBEDDED TIME-SERIES CSV APPENDIX                         ")
        sb.appendLine("================================================================================")
        sb.appendLine("--- PAPER_BOT_LEADERBOARD_CSV ---")
        sb.appendLine("botId,equity,balance,roiPct,winCount,lossCount,totalFeesPaid")
        card10.wallets.values.sortedByDescending { it.equity }.forEach { w ->
            val roi = ((w.equity - 1000.0) / 1000.0) * 100.0
            sb.appendLine("${w.botId},${w.equity},${w.balance},$roi,${w.winCount},${w.lossCount},${w.totalFeesPaid}")
        }
        sb.appendLine()
        sb.appendLine("--- PAPER_BOT_TRADE_JOURNAL_CSV ---")
        sb.appendLine("id,botId,symbol,timeframe,direction,entryPrice,exitPrice,netPnl,roiPct,feesPaid,exitReason,openedAtMs,closedAtMs")
        card10.recentTrades.forEach { trd ->
            sb.appendLine("${trd.id},${trd.botId},${trd.symbol},${trd.timeframe},${trd.direction},${trd.entryPrice},${trd.exitPrice},${trd.netPnl},${trd.roiPct},${trd.feesPaid},${trd.exitReason},${trd.openedAtMs},${trd.closedAtMs}")
        }
        sb.appendLine()
        sb.appendLine("--- CLOSED_ORDER_FLOW_WINDOWS_CSV ---")
        sb.appendLine("timestampMs,regime,effortRatio,flowEfficiency,directionalEfficiency,deltaPct,priceDeltaPct")
        val tfBuffer = session.getTfWindowSnapshots(interval)
        tfBuffer.forEach { win ->
            sb.appendLine("${win.timestampMs},${win.regimeStr},${win.effortRatio},${win.flowEfficiency},${win.directionalEfficiency},${win.deltaPct},${win.priceDeltaPct}")
        }
        sb.appendLine()
        sb.appendLine("--- OPEN_INTEREST_HISTORY_CSV ---")
        sb.appendLine("timestampMs,sumOpenInterest,sumOpenInterestValue")
        session.openInterestHist.forEach { oi ->
            sb.appendLine("${oi.timestamp},${oi.sumOpenInterest},${oi.sumOpenInterestValue}")
        }
        sb.appendLine()
        sb.appendLine("--- RECENT_CANDLES_CSV ---")
        sb.appendLine("openTime,open,high,low,close,totalVolume,takerBuyVolume,volumeDelta")
        session.klines.forEach { c ->
            sb.appendLine("${c.openTime},${c.open},${c.high},${c.low},${c.close},${c.volume},${c.takerBuyBaseVolume},${c.volumeDelta}")
        }

        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    fun generateCsvExport(
        symbol: String,
        interval: String,
        connectionMode: ConnectionMode,
        session: SymbolSession,
        card1: Card1MultiTierState,
        card2: Card2PositioningRatioState,
        card3: Card3SmpeState,
        card4: Card4OpenInterestState,
        card5: Card5FundingState,
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState,
        card9: Card9CvdState,
        card10: Card10BotArenaState = Card10BotArenaState(),
        watchlistMode: String = "PERSISTENT"
    ): String {
        val sb = StringBuilder()
        sb.appendLine("--- DIAGNOSTIC_FLAG_AUDIT ---")
        sb.appendLine("section,metric_or_flag,resulted_value,triggered_flag,reference_standard,formula_calculation,evaluated_condition,mechanism_rationale")

        fun row(
            section: String,
            metric: String,
            resultedVal: String,
            flag: String,
            standard: String,
            formula: String,
            condition: String,
            rationale: String
        ) {
            sb.append(csvEscape(section)).append(",")
                .append(csvEscape(metric)).append(",")
                .append(csvEscape(resultedVal)).append(",")
                .append(csvEscape(flag)).append(",")
                .append(csvEscape(standard)).append(",")
                .append(csvEscape(formula)).append(",")
                .append(csvEscape(condition)).append(",")
                .append(csvEscape(rationale)).append("\n")
        }

        // 1. HEADER & CONTEXT
        row(
            "HEADER & CONTEXT",
            "Symbol & Timeframe",
            "${symbol.uppercase()} ($interval)",
            "ACTIVE",
            "Supported timeframe (1m, 5m, 15m, 1h)",
            "symbol + interval",
            "TRUE",
            "Active contract telemetry monitoring."
        )
        row(
            "HEADER & CONTEXT",
            "Watchlist Mode",
            watchlistMode,
            "PERSISTENT",
            "Permanent watchlist persistence (Manual removal)",
            "watchlist.contains(symbol)",
            "TRUE",
            "Saved watchlist symbols persist permanently until manually removed by user."
        )
        row(
            "HEADER & CONTEXT",
            "Connection Mode & Throttle Interval",
            connectionMode.label,
            connectionMode.name,
            "AUTO=150ms | BROADBAND=100ms | CELLULAR=1000ms",
            "connectionMode.intervalMs",
            "intervalMs == ${connectionMode.intervalMs}",
            "Network emission throttle configuration."
        )
        row(
            "HEADER & CONTEXT",
            "Live Price vs Candle Close",
            formatPriceVal(session.livePrice),
            "SYNCED",
            "Live Price == Latest Candle Close",
            "session.livePrice",
            "livePrice > 0",
            "Real-time tick price vs latest candle close."
        )

        // 2. CARD 1 — MULTI-TIER POSITIONING & SMART MONEY
        val smRationaleBase = when (card1.smartMoneySentiment) {
            "EXTREMELY_BEARISH" -> "Whales are net-short or aggressively fading crowded retail long positions."
            "EXTREMELY_BULLISH" -> "Whales are net-long or aggressively fading crowded retail short positions."
            "BULLISH" -> "Top traders hold net-long margin position dominance (>= 1.40 ratio)."
            "BEARISH" -> "Top traders hold net-short margin position dominance (<= 0.85 ratio)."
            else -> "Whale and retail position distributions are in neutral alignment."
        }
        val smRationale = if (card1.consistencyNote.isNotEmpty()) "$smRationaleBase Note: ${card1.consistencyNote}" else smRationaleBase
        row(
            "CARD 1 — MULTI-TIER POSITIONING",
            "Smart Money Sentiment",
            card1.smartMoneySentiment,
            card1.smartMoneySentiment,
            "EXTREMELY_BEARISH: retailRatio >= 1.50 && whalePos < retailRatio | EXTREMELY_BULLISH: retailRatio <= 0.75 && whalePos > retailRatio | BULLISH: round2dp(whalePos) >= 1.40 | BEARISH: round2dp(whalePos) <= 0.85 | NEUTRAL: otherwise",
            "retailRatio = globalLs; whalePos = round2dp(topTraderPosition)",
            "globalLs=${String.format(Locale.US, "%.2f", card1.retailLsRatio)}, whalePos=${String.format(Locale.US, "%.2f", card1.whalePositionRatio)}",
            smRationale
        )
        row(
            "CARD 1 — MULTI-TIER POSITIONING",
            "Retail Account L/S Ratio",
            String.format(Locale.US, "%.2f", card1.retailLsRatio),
            card1.retailClassification,
            ">= 2.20 EXTREMELY_BULLISH | >= 1.15 BULLISH | <= 0.65 EXTREMELY_BEARISH | <= 0.90 BEARISH | 0.91..1.14 NEUTRAL",
            "Long Accounts % / Short Accounts %",
            "retailRatio == ${String.format(Locale.US, "%.2f", card1.retailLsRatio)}",
            "Retail trader position bias across global accounts."
        )
        row(
            "CARD 1 — MULTI-TIER POSITIONING",
            "Whale Account L/S Ratio",
            String.format(Locale.US, "%.2f", card1.whaleAccountRatio),
            card1.whaleAccountClassification,
            ">= 2.20 EXTREMELY_BULLISH | >= 1.15 BULLISH | <= 0.65 EXTREMELY_BEARISH | <= 0.90 BEARISH | 0.91..1.14 NEUTRAL",
            "Top Trader Long Accounts % / Short Accounts %",
            "whaleAccRatio == ${String.format(Locale.US, "%.2f", card1.whaleAccountRatio)}",
            "Top trader account distribution ratio."
        )
        row(
            "CARD 1 — MULTI-TIER POSITIONING",
            "Whale Position L/S Ratio",
            String.format(Locale.US, "%.2f", card1.whalePositionRatio),
            card1.whalePositionClassification,
            ">= 2.20 EXTREMELY_BULLISH | >= 1.15 BULLISH | <= 0.65 EXTREMELY_BEARISH | <= 0.90 BEARISH | 0.91..1.14 NEUTRAL",
            "Top Trader Long Margin % / Short Margin %",
            "whalePosRatio == ${String.format(Locale.US, "%.2f", card1.whalePositionRatio)}",
            "Top trader net margin/position concentration ratio."
        )

        // 3. CARD 2 — POSITIONING RATIO
        val takerFlag = if (card2.buySellRatio > 1.0) "NET_BUY_AGGRESSION" else if (card2.buySellRatio < 1.0) "NET_SELL_AGGRESSION" else "BALANCED_VOL"
        row(
            "CARD 2 — POSITIONING RATIO",
            "Taker Buy/Sell Volume Split",
            String.format(Locale.US, "Buy: %.1f%% / Sell: %.1f%% (Ratio: %.2f)", card2.buyPct, card2.sellPct, card2.buySellRatio),
            takerFlag,
            "Ratio > 1.00 = Net Taker Buy Aggression (Bullish) | Ratio < 1.00 = Net Taker Sell Aggression (Bearish) | 1.00 = Balanced",
            "buyPct = (buyVol / totalVol) * 100; buySellRatio = buyVol / sellVol",
            "buyVol=${formatVolVal(card2.buyVol)}, sellVol=${formatVolVal(card2.sellVol)}",
            "Market taker aggression direction indicating immediate execution urgency."
        )
        val globalCrowdFlag = if (card2.retailLongPct > 50.0) "NET_LONG_CROWD" else if (card2.retailShortPct > 50.0) "NET_SHORT_CROWD" else "BALANCED_CROWD"
        row(
            "CARD 2 — POSITIONING RATIO",
            "Global Accounts Long/Short Split",
            String.format(Locale.US, "Long: %.1f%% / Short: %.1f%% (Ratio: %.2f)", card2.retailLongPct, card2.retailShortPct, card2.globalLsRatio),
            globalCrowdFlag,
            "Retail Long % > 50% = Net Long Crowd | Retail Short % > 50% = Net Short Crowd",
            "globalLsRatio = longAccount / shortAccount",
            "longPct=${String.format(Locale.US, "%.1f%%", card2.retailLongPct)}, shortPct=${String.format(Locale.US, "%.1f%%", card2.retailShortPct)}",
            "Global participant account positioning bias."
        )

        // 4. CARD 3 — SMART MONEY POSITION ENGINE (SMPE)
        row(
            "CARD 3 — SMPE",
            "SMPE Dominance Ratio",
            String.format(Locale.US, "%.2fx", card3.capitalRatio),
            card3.dominanceLabel,
            "< 0.70 BEAR DOMINANCE | 0.70..1.30 BALANCED | 1.30..3.00 BULL DOMINANCE | 3.00..5.00 STRONG BULL DOMINANCE | 5.00..10.00 SPONSORED RALLY | > 10.00 EXTREME SPONSORSHIP",
            "longCapital = totalNotionalOI * topLongPosPct; shortCapital = totalNotionalOI * topShortPosPct; capitalRatio = longCapital / shortCapital; netInventory = longCapital - shortCapital",
            "longCap=$${formatMillions(card3.longCapital)}, shortCap=$${formatMillions(card3.shortCapital)}, ratio=${String.format(Locale.US, "%.2f", card3.capitalRatio)}",
            "Institutional capital imbalance determining market trend sponsorship."
        )
        val smpeRationale = when (card3.regimeLabel) {
            "SPONSORED_RALLY" -> "Institutional long capital expanding while short capital contracts alongside price increase, confirming sponsored rally."
            "ACCUMULATION" -> "Institutional long capital expanding while price remains rangebound, indicating stealth accumulation."
            "ABANDONMENT" -> "Institutional long capital contracting sharply while short capital or downward price pressure increases, indicating institutional abandonment."
            "DISTRIBUTION" -> "Institutional long capital contracting while price remains elevated, indicating distribution into strength."
            else -> "Institutional inventory flows show no significant accumulation or distribution bias."
        }
        row(
            "CARD 3 — SMPE",
            "SMPE Position Regime",
            card3.regimeLabel,
            card3.regimeLabel,
            "SPONSORED_RALLY: longCapDelta >= +0.20% && shortCapDelta <= -0.10% && priceDelta > +0.10% | ACCUMULATION: longCapDelta >= +0.20% && priceDelta in -0.25%..+0.75% | ABANDONMENT: longCapDelta <= -0.60% && (shortCapDelta >= +0.20% || priceDelta < -0.20%) | DISTRIBUTION: longCapDelta <= -0.20% && priceDelta in -0.25%..+0.50% | NEUTRAL: otherwise",
            "longCapitalDeltaPct = ((longCap - baseLongCap) / baseLongCap) * 100; inventoryMomentum = longCapDeltaPct - shortCapDeltaPct",
            "longCapDelta=${String.format(Locale.US, "%+.2f%%", card3.longCapitalDeltaPct)}, shortCapDelta=${String.format(Locale.US, "%+.2f%%", card3.shortCapitalDeltaPct)}, priceDelta=${String.format(Locale.US, "%+.2f%%", card3.smpePriceDeltaPct)}",
            smpeRationale
        )

        // 5. CARD 4 — OPEN INTEREST (LIVE)
        row(
            "CARD 4 — OPEN INTEREST",
            "Total OI & Notional Value",
            "${formatVolVal(card4.totalOiContracts)} contracts ($${formatMillions(card4.totalOiNotional)})",
            if (card4.totalOiContracts > 0) "OI_ACTIVE" else "OI_NEUTRAL",
            "Rising OI = Capital Inflow / Leverage Expansion | Falling OI = De-leveraging / Position Closure",
            "Notional Value ($) = sumOpenInterestValue (or totalOiContracts * markPrice)",
            "contracts=${formatVolVal(card4.totalOiContracts)}, notional=$${formatMillions(card4.totalOiNotional)}",
            "Open interest quantifies overall outstanding futures contracts and total capital commitment."
        )

        // 6. CARD 5 — FUNDING RATE & MARK/INDEX BASIS
        val fundingRationale = when {
            card5.fundingRatePct >= 0.20 -> "Extreme positive funding mania: Longs paying shorts heavily; extreme leverage long liquidation risk."
            card5.fundingRatePct >= 0.10 -> "Extreme long crowding: Elevated long carry cost; high risk of long squeeze."
            card5.fundingRatePct >= 0.03 -> "High positive funding: Longs paying shorts heavily; elevated risk of long squeeze."
            card5.fundingRatePct > 0.01 -> "Mild positive funding: Longs paying shorts; mild bullish sentiment."
            card5.fundingRatePct <= -0.20 -> "Extreme negative funding capitulation: Shorts paying longs heavily; extreme short squeeze risk."
            card5.fundingRatePct <= -0.10 -> "Extreme short crowding: Elevated short carry cost; high short squeeze risk."
            card5.fundingRatePct <= -0.03 -> "High negative funding: Shorts paying longs heavily; elevated risk of short squeeze."
            card5.fundingRatePct < -0.01 -> "Mild negative funding: Shorts paying longs; mild bearish sentiment."
            else -> "Neutral funding: Balanced carry cost between longs and shorts."
        }
        row(
            "CARD 5 — FUNDING RATE & BASIS",
            "8h Funding Rate & Crowding Status",
            String.format(Locale.US, "%+.4f%% (Annualized: %+.2f%%)", card5.fundingRatePct, card5.annualizedFundingPct),
            card5.crowdingStatus,
            ">= +0.20% MANIA LONGS | >= +0.10% EXTREME LONG CROWDING | >= +0.03% CROWDED LONGS | > +0.01% MILD LONG BIAS | <= -0.20% CAPITULATION SHORTS | <= -0.10% EXTREME SHORT CROWDING | <= -0.03% CROWDED SHORTS | < -0.01% MILD SHORT BIAS | NEUTRAL FUNDING",
            "fundingRatePct = lastFundingRate * 100; annualizedPct = fundingRatePct * 3 * 365",
            "fundingRatePct=${String.format(Locale.US, "%+.4f%%", card5.fundingRatePct)}",
            fundingRationale
        )
        val basisFlag = if (card5.markIndexBasis > 0) "FUTURES_PREMIUM" else if (card5.markIndexBasis < 0) "FUTURES_DISCOUNT" else "PARITY"
        val basisFmtStr = if (card5.markPrice < 1.0) "%+.5f (%+.4f%%)" else "%+.2f (%+.4f%%)"
        row(
            "CARD 5 — FUNDING RATE & BASIS",
            "Mark / Index Basis",
            String.format(Locale.US, basisFmtStr, card5.markIndexBasis, card5.markIndexBasisPct),
            basisFlag,
            "Basis > 0 = Futures Premium (Leveraged Long Demand) | Basis < 0 = Futures Discount (Spot-Lead / Short Hedging)",
            "basis = markPrice - indexPrice; basisPct = ((markPrice - indexPrice) / indexPrice) * 100",
            "mark=${formatPriceVal(card5.markPrice)}, index=${formatPriceVal(card5.indexPrice)}, basis=${String.format(Locale.US, "%+.4f", card5.markIndexBasis)}",
            "Discrepancy between mark price and underlying index price indicating derivatives demand vs spot."
        )

        // 7. CARD 6 — OI FLOW REGIME (LIVE DELTA)
        val oiRationale = when (card6.activeRegime) {
            "NEW LONGS" -> "Fresh capital entering Longs (Buy-to-Open), expanding Open Interest alongside upward price expansion."
            "NEW SHORTS" -> "Fresh capital entering Shorts (Sell-to-Open), expanding Open Interest alongside downward price expansion."
            "SHORT EXIT" -> "Short positions closing (Buy-to-Close), reducing Open Interest while producing upward price pressure."
            "LONG EXIT" -> "Long positions closing (Sell-to-Close), reducing Open Interest while producing downward price pressure."
            else -> "Open Interest and price changes are below minimum noise filtering thresholds."
        }
        val oiDeltaStr = (if (card6.oiDeltaContracts >= 0) "+" else "-") + formatVolVal(kotlin.math.abs(card6.oiDeltaContracts))
        val pMargin = kotlin.math.abs(card6.windowPriceDeltaPct) - 0.15
        val oiMargin = kotlin.math.abs(card6.oiDeltaPercent) - 0.25
        val card6Cond = "priceDelta=${String.format(Locale.US, "%+.2f%%", card6.windowPriceDeltaPct)} (margin ${String.format(Locale.US, "%+.2f%%", pMargin)} vs 0.15%), oiDelta=${String.format(Locale.US, "%+.2f%%", card6.oiDeltaPercent)} (margin ${String.format(Locale.US, "%+.2f%%", oiMargin)} vs 0.25%), oiDeltaContracts=$oiDeltaStr"
        row(
            "CARD 6 — OI FLOW REGIME",
            "OI Flow Quadrant Regime",
            card6.activeRegime,
            card6.activeRegime,
            "Noise Gate: abs(priceDeltaPct) >= 0.15% && abs(oiDeltaPct) >= 0.25% | NEW LONGS: dOI > 0 && dP > 0 | NEW SHORTS: dOI > 0 && dP < 0 | SHORT EXIT: dOI < 0 && dP > 0 | LONG EXIT: dOI < 0 && dP < 0 | NEUTRAL: below gate",
            "priceDeltaPct = ((currPrice - anchorPrice) / anchorPrice) * 100; oiDeltaPct = ((currOI - anchorOI) / anchorOI) * 100",
            card6Cond,
            oiRationale
        )
        row(
            "CARD 6 — OI FLOW REGIME",
            "OI Strength & CVD Confirmation",
            "Strength: ${card6.strengthLevel} | CVD: ${card6.cvdConfirmation}",
            card6.cvdConfirmation,
            "Strength: < gate LOW | abs(oiDeltaPct) >= 1.0% HIGH | 0.25%..0.99% MEDIUM; CVD Confirm: NEW LONGS + cvdDelta > 0 or NEW SHORTS + cvdDelta < 0 = CVD CONFIRMED | opposite sign = DIVERGENCE",
            "cvdDelta = currentSnap.cvd - anchorSnap.cvd",
            "strength=${card6.strengthLevel}, cvdConfirmation=${card6.cvdConfirmation}",
            "Validates Open Interest regime signals against cumulative spot/futures taker volume delta."
        )
        row(
            "CARD 6 — OI FLOW REGIME",
            "Leverage Environment",
            "${card6.leverageEnvironment} (Score: ${card6.leverageScore}/100)",
            card6.leverageEnvironment,
            "< 20 LOW | 20..39 NORMAL | 40..59 ELEVATED | 60..79 CROWDED | >= 80 MANIA",
            "leverageScore = fundingPts (max 45) + oiPts (max 35) + basisPts (max 20)",
            "fundingRatePct=${String.format(Locale.US, "%+.4f%%", card5.fundingRatePct)}, oiPctile50=${String.format(Locale.US, "%.1f%%", card6.oiPercentile50)}, markIndexBasisPct=${String.format(Locale.US, "%+.4f%%", card5.markIndexBasisPct)}",
            "Multi-variable leverage risk score quantifying systemic long/short crowding and squeeze vulnerability."
        )
        if (card6.exitClassification.isApplicable) {
            val breakdownStr = card6.exitClassification.scoreBreakdown.joinToString("; ")
            val conditionsStr = card6.exitClassification.supportingConditions.joinToString("; ")
            row(
                "CARD 6 — EXIT CLASSIFICATION",
                "Exit Classification & Violence Audit",
                "${card6.exitClassification.classification} (${card6.exitClassification.confidencePct}%)",
                card6.exitClassification.classification,
                "Layer 2 Violence Score (0-100): < 30 PROFIT TAKING | 30..54 DELEVERAGING | >= 55 LIQUIDATION CASCADE / SHORT SQUEEZE | >= 80 && strict gates CAPITULATION",
                "violenceScore = priceSev (max 25) + oiSev (max 25) + effortSev (max 25) + deltaSev (max 15) + levBonus (max 15) + smpeMitigation (-10..+10)",
                "violenceScore=${card6.exitClassification.violenceScore}, breakdown=[$breakdownStr], conditions=[$conditionsStr]",
                card6.exitClassification.narrative
            )
        }

        // 8. CARD 7 — ORDER FLOW REGIME (WYCKOFF V3.5)
        row(
            "CARD 7 — WYCKOFF ORDER FLOW",
            "Active Timeframe Scaling Constants",
            "AbsMax: ${card7.debugState.absMax} | VacMin: ${card7.debugState.vacMin} | Trigger: ${card7.debugState.trigger}% | ScaleFactor: ${card7.debugState.scaleFactor}",
            "TF_CONSTANTS_${interval.uppercase()}",
            "1m: absMax=0.03 vacMin=0.20 trig=15.0 scale=1.0 | 5m: absMax=0.07 vacMin=0.45 trig=14.0 scale=2.2 | 15m: absMax=0.12 vacMin=0.75 trig=12.0 scale=3.8 | 1h: absMax=0.22 vacMin=1.50 trig=10.0 scale=7.5",
            "OrderFlowWyckoffEngine.getThresholds(interval)",
            "interval=$interval",
            "Timeframe-adjusted threshold parameters for Wyckoff order flow classification."
        )
        val wyckoffRationale = card7.regimeComment
        val deltaMargin = kotlin.math.abs(card7.deltaPct) - card7.debugState.trigger
        val priceMargin = kotlin.math.abs(card7.priceDeltaPct) - card7.debugState.absMax
        val card7Cond = "deltaPct=${String.format(Locale.US, "%+.2f%%", card7.deltaPct)} (margin ${String.format(Locale.US, "%+.2f%%", deltaMargin)} vs ${card7.debugState.trigger}% trig), priceDelta=${String.format(Locale.US, "%+.2f%%", card7.priceDeltaPct)} (margin ${String.format(Locale.US, "%+.2f%%", priceMargin)} vs ${card7.debugState.absMax}% absMax)"
        row(
            "CARD 7 — WYCKOFF ORDER FLOW",
            "Order Flow Regime",
            card7.activeRegime,
            card7.activeRegime,
            "Precedence: 1. LONG TRAP (delta >= trig && dP <= -absMax) | 2. SHORT TRAP (delta <= -trig && dP >= absMax) | 3. ASK ABSORPTION (delta >= trig && dP <= absMax) | 4. BID ABSORPTION (delta <= -trig && dP >= -absMax) | 5. EXPANSIVE BUYING (delta >= trig && dP > absMax) | 6. EXPANSIVE SELLING (delta <= -trig && dP < -absMax) | 7. THIN-ASK DRIFT (abs(delta) < trig && dP >= vacMin) | 8. THIN-BID DROP (abs(delta) < trig && dP <= -vacMin) | 9. BALANCED FLOW",
            "deltaPct = ((buyVol - sellVol) / totalVol) * 100; priceDeltaPct = ((last - anchor) / anchor) * 100",
            card7Cond,
            wyckoffRationale
        )
        row(
            "CARD 7 — WYCKOFF ORDER FLOW",
            "Effort vs Result & Flow Efficiency",
            "${card7.effortVsResult} (FlowEff: ${String.format(Locale.US, "%.4f", card7.debugState.flowEfficiency)} [${card7.flowEfficiencyLabel}])",
            card7.flowEfficiencyLabel,
            "EffortRatio = totalVol / avg20Vol (>= 1.30x HIGH EFFORT); FlowEff: < 0.02 ABSORPTION | <= 0.06 NORMAL_AUCTION | <= 0.12 INITIATIVE_MOVE | > 0.12 LIQUIDITY_VACUUM",
            "flowEfficiency = (abs(priceDeltaPct) / scaleFactor) / max(abs(deltaPct), 1.0)",
            "effortRatio=${String.format(Locale.US, "%.2fx", card7.debugState.effortRatio)}, flowEfficiency=${String.format(Locale.US, "%.4f", card7.debugState.flowEfficiency)}",
            "Quantifies price movement yield per unit of net volume effort."
        )
        row(
            "CARD 7 — WYCKOFF ORDER FLOW",
            "Directional Efficiency & Bias",
            String.format(Locale.US, "%+.4f [%s]", card7.directionalEfficiency, card7.directionalEfficiencyBias),
            card7.directionalEfficiencyBias,
            "> 0 & netDelta >= 0 BULLISH ALIGNED | > 0 & netDelta < 0 BEARISH ALIGNED | < 0 DIVERGENT / ABSORBED | 0 NEUTRAL",
            "directionalEfficiency = (priceDeltaPct * sign(netDelta)) / (scaleFactor * max(abs(deltaPct), 1.0))",
            "dirEff=${String.format(Locale.US, "%+.4f", card7.directionalEfficiency)}, netDelta=${String.format(Locale.US, "%+.2f", card7.netDelta)}",
            "Directional alignment score showing whether aggressive flow produces expected price progress."
        )
        row(
            "CARD 7 — WYCKOFF ORDER FLOW",
            "Persistence, Momentum & Defense State",
            "${card7.persistenceLabel} | ${card7.momentumLabel} | Defense: ${card7.defenseState}",
            card7.defenseState,
            "Persistence: >= 4w ESTABLISHED vs < 4w INITIAL; Momentum (3w slopes): persistence >= 6 && effSlope < -0.005 EXHAUSTING | effSlope > 0.005 || (effSlope >= -0.005 && volSlope > 0.10) STRENGTHENING | effSlope < -0.005 && volSlope <= 0 WEAKENING | else STABLE; Defense (last 4w): >= 3 BID ABSORPTION/SHORT TRAP = ACTIVE_BID_DEFENSE | >= 3 ASK ABSORPTION/LONG TRAP = ACTIVE_ASK_DEFENSE",
            "effSlope = dirEffHist.last() - dirEffHist[size-4]; persistenceCount = count(last 6w == regime)",
            "persistence=${card7.persistenceLabel}, momentum=${card7.momentumLabel}, defense=${card7.defenseState}",
            "Multi-window structural persistence, slope momentum, and active order book defense status."
        )

        // 9. CARD 8 — FLOW CONSENSUS ENGINE
        row(
            "CARD 8 — FLOW CONSENSUS",
            "Market State Summary",
            card8.marketState.headline,
            "RISK_${card8.marketState.riskLevel}",
            "Synthesized top-level market profile across trend, flow, inventory, leverage, and risk level.",
            "MarketStateSummary synthesis layer",
            "trend=${card8.marketState.trend}, flow=${card8.marketState.participation}, inventory=${card8.marketState.inventory}, crowding=${card8.marketState.crowding}, risk=${card8.marketState.riskLevel}",
            card8.marketState.expectedBehavior
        )
        row(
            "CARD 8 — FLOW CONSENSUS",
            "Inventory vs Flow Conflict",
            "${card8.invVsFlowLabel} [${card8.invVsFlowBias}]",
            card8.invVsFlowBias,
            "flowBuying (deltaPct >= +3.0%) + invInc = CONFIRMED EXPANSION [STRONG BULLISH] | flowSelling (deltaPct <= -3.0%) + invInc = PROFIT TAKING INSIDE BULLISH CAMPAIGN [BULLISH] | flowBuying + invDec = BUYING INTO DISTRIBUTION [BEARISH] | flowSelling + invDec = CONFIRMED DISTRIBUTION [STRONG BEARISH] | else ALIGNED / BALANCED [NEUTRAL]",
            "flowBuying = deltaPct >= 3.0; flowSelling = deltaPct <= -3.0; invInc = longCapDelta > 0; invDec = longCapDelta < 0",
            "invVsFlow=${card8.invVsFlowLabel}",
            "Cross-analyzes institutional positioning changes against immediate order flow taker volume."
        )
        row(
            "CARD 8 — FLOW CONSENSUS",
            "Market Intent",
            "${card8.intentState}: ${card8.intentDescription}",
            card8.intentState,
            "(THIN-ASK DRIFT || EXPANSIVE BUYING) && SHORT COVERING = SHORT SQUEEZE | (THIN-BID DROP || EXPANSIVE SELLING) && LONG LIQUIDATIONS = LONG LIQUIDATION | (ASK ABSORPTION && NEW LONGS) || LONG TRAP = BULL TRAP FORMING | (BID ABSORPTION && NEW SHORTS) || SHORT TRAP = BEAR TRAP FORMING | EXPANSIVE BUYING && NEW LONGS = INITIATIVE BUYING | EXPANSIVE SELLING && NEW SHORTS = INITIATIVE SHORTING | UNCONFIRMED BUYING/SELLING | else NEUTRAL AUCTION",
            "Intent synthesis from OrderFlow regime + OI flow regime",
            "intentState=${card8.intentState}",
            "Synthesizes order book execution intent and institutional campaign motives."
        )
        row(
            "CARD 8 — FLOW CONSENSUS",
            "Consensus Synthesis & Mechanics Bias",
            "${card8.consensusState} (Bias: ${card8.mechanicsBias})",
            card8.consensusState,
            "Synthesizes SMPE_OVERRIDE, absorption traps, continuation trends, squeezes, and liquidation cascades into unified consensus state and mechanics bias.",
            "isSmpeOverride=${card8.debugState.isSmpeOverride}; consensus=${card8.consensusState}; bias=${card8.mechanicsBias}",
            "consensusState=${card8.consensusState}, mechanicsBias=${card8.mechanicsBias}",
            "Master consensus state combining smart money dominance, order flow efficiency, and OI mechanics."
        )
        val confMarginStr = when {
            card8.confidencePct < 45 -> "${card8.confidencePct - 45} pts vs 45 MEDIUM"
            card8.confidencePct in 45..74 -> "${card8.confidencePct - 75} pts vs 75 HIGH"
            else -> "+${card8.confidencePct - 75} pts vs 75 HIGH"
        }
        val card8Cond = "score=${card8.confidencePct}% (margin $confMarginStr tier), conviction=${card8.tradeConviction}"
        row(
            "CARD 8 — FLOW CONSENSUS",
            "Unified Confidence Score & Trade Conviction",
            "${card8.confidencePct}% (${card8.confidenceLabel}) | Conviction: ${card8.tradeConviction}",
            "${card8.confidenceLabel}_CONFIDENCE",
            "Confidence: >= 75 HIGH | 45..74 MEDIUM | < 45 LOW; Conviction: LOW if BUYING INTO DISTRIBUTION / SELLING INTO ACCUMULATION or conf < 50 | HIGH if conf >= 75 && SMPE aligned && !EXHAUSTING | else MEDIUM",
            "SMPE (${card8.debugState.smpeScore}/30) + OI (${card8.debugState.oiScore}/25) + OrderFlow (${card8.debugState.ofScore}/20) + Momentum (${card8.debugState.momentumScore}/15) + Persistence (${card8.debugState.persistenceScore}/10) = ${card8.confidencePct}%",
            card8Cond,
            "Weighted scoring model measuring convergence of independent telemetry engines."
        )

        // 10. CARD 9 — CUMULATIVE VOLUME DELTA (CVD)
        val cvdFormattedStr = (if (card9.latestCvd >= 0) "+" else "-") + formatVolVal(kotlin.math.abs(card9.latestCvd))
        row(
            "CARD 9 — CVD",
            "Session CVD & Trend",
            cvdFormattedStr,
            if (card9.isTrendingUp) "CVD_UPTREND" else "CVD_DOWNTREND",
            "latestCvd >= firstCvd = BULLISH (UPTREND) | latestCvd < firstCvd = BEARISH (DOWNTREND)",
            "CVD_t = sum(takerBuyBaseVolume - takerSellBaseVolume) across candles",
            "latestCvd=${String.format(Locale.US, "%+.2f", card9.latestCvd)}, isTrendingUp=${card9.isTrendingUp}",
            "Cumulative sum of net taker volume delta across active session timeline."
        )

        // 11. CARD 10 — BOT ARENA
        val topBot = card10.wallets.values.maxByOrNull { it.equity }
        val topBotRoi = if (topBot != null) ((topBot.equity - 1000.0) / 1000.0) * 100.0 else 0.0
        row(
            "CARD 10 — BOT ARENA",
            "Leaderboard Leader",
            topBot?.botId ?: "NONE",
            if (topBotRoi >= 0) "PROFITABLE" else "DRAWDOWN",
            "4 competing bot profiles executing paper orders on live stream",
            "PaperBotArenaEngine.getArenaState()",
            "leader=${topBot?.botId}, equity=\$${String.format(Locale.US, "%.2f", topBot?.equity ?: 1000.0)}, roi=${String.format(Locale.US, "%+.2f%%", topBotRoi)}",
            "Forward-testing multi-strategy execution framework."
        )

        // Leave one blank line after diagnostic audit table
        sb.appendLine()
        sb.appendLine("--- TIME_SERIES_HISTORY ---")
        sb.appendLine("openTime,symbol,interval,open,high,low,close,totalVolume,takerBuyVolume,takerSellVolume,volumeDelta,priceChangePct,openInterest,notionalOi,fundingRatePct,annualizedFunding,markPrice,indexPrice,markIndexBasisPct,fundingCrowding,consensus,intentState,smpeRegime,orderFlowRegime,directionalEfficiency")

        val lastCandle = session.klines.lastOrNull()
        val tfSnaps = session.getTfWindowSnapshots(interval)

        session.klines.forEach { c ->
            val isLatest = (c == lastCandle)

            val matchOi = session.openInterestHist.minByOrNull { kotlin.math.abs(it.timestamp - c.openTime) }
            val oiMatch = matchOi?.takeIf { kotlin.math.abs(it.timestamp - c.openTime) <= 300_000L }
            val oiCount = oiMatch?.sumOpenInterest ?: "N/A"
            val oiNotional = oiMatch?.sumOpenInterestValue ?: "N/A"

            val matchOf = tfSnaps.minByOrNull { kotlin.math.abs(it.timestampMs - c.closeTime) }
            val ofMatch = matchOf?.takeIf { kotlin.math.abs(it.timestampMs - c.closeTime) <= 300_000L }
            val ofRegime = ofMatch?.regimeStr ?: if (isLatest) card7.activeRegime else "N/A"
            val dirEff = if (ofMatch != null) "${ofMatch.directionalEfficiency}" else if (isLatest) "${card7.directionalEfficiency}" else "N/A"

            val fRate = if (isLatest) "${card5.fundingRatePct}" else "N/A"
            val annFund = if (isLatest) "${card5.annualizedFundingPct}" else "N/A"
            val mPrice = if (isLatest) "${card5.markPrice}" else "N/A"
            val iPrice = if (isLatest) "${card5.indexPrice}" else "N/A"
            val mBasisPct = if (isLatest) "${card5.markIndexBasisPct}" else "N/A"
            val fCrowd = if (isLatest) card5.crowdingStatus else "N/A"
            val consState = if (isLatest) card8.consensusState else "N/A"
            val intentState = if (isLatest) card8.intentState else "N/A"
            val smpeRegime = if (isLatest) card3.regimeLabel else "N/A"

            sb.append(c.openTime).append(",")
                .append(csvEscape(symbol.uppercase())).append(",")
                .append(csvEscape(interval)).append(",")
                .append(c.open).append(",")
                .append(c.high).append(",")
                .append(c.low).append(",")
                .append(c.close).append(",")
                .append(c.volume).append(",")
                .append(c.takerBuyBaseVolume).append(",")
                .append(c.takerSellBaseVolume).append(",")
                .append(c.volumeDelta).append(",")
                .append(c.priceChangePct).append(",")
                .append(csvEscape(oiCount)).append(",")
                .append(csvEscape(oiNotional)).append(",")
                .append(csvEscape(fRate)).append(",")
                .append(csvEscape(annFund)).append(",")
                .append(csvEscape(mPrice)).append(",")
                .append(csvEscape(iPrice)).append(",")
                .append(csvEscape(mBasisPct)).append(",")
                .append(csvEscape(fCrowd)).append(",")
                .append(csvEscape(consState)).append(",")
                .append(csvEscape(intentState)).append(",")
                .append(csvEscape(smpeRegime)).append(",")
                .append(csvEscape(ofRegime)).append(",")
                .append(csvEscape(dirEff)).append("\n")
        }

        return sb.toString()
    }

    fun shareFile(context: Context, content: String, fileName: String, mimeType: String) {
        try {
            val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(cacheDir, fileName)
            file.writeText(content)

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Perp Radar Telemetry"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun formatPriceVal(price: Double): String {
        return if (price < 1.0) {
            String.format(Locale.US, "$%.5f", price)
        } else {
            String.format(Locale.US, "$%,.2f", price)
        }
    }

    private fun formatVolVal(vol: Double): String {
        return com.siam.perpradar.ui.utils.FormatUtils.formatVol(vol)
    }

    private fun formatMillions(valAmount: Double): String {
        val m = valAmount / 1_000_000.0
        return String.format(Locale.US, "%.2fM", m)
    }
}
