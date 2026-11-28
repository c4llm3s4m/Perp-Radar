package com.siam.perpradar.data.engine

import com.siam.perpradar.data.model.*
import kotlin.math.abs
import kotlin.math.max

data class TimeframeThresholds(
    val absMax: Double,
    val vacMin: Double,
    val trigger: Double,
    val scaleFactor: Double
)

object OrderFlowWyckoffEngine {

    fun getThresholds(tf: String): TimeframeThresholds {
        return when (tf.lowercase()) {
            "1m" -> TimeframeThresholds(absMax = 0.03, vacMin = 0.20, trigger = 15.0, scaleFactor = 1.0)
            "5m" -> TimeframeThresholds(absMax = 0.07, vacMin = 0.45, trigger = 14.0, scaleFactor = 2.2)
            "15m" -> TimeframeThresholds(absMax = 0.12, vacMin = 0.75, trigger = 12.0, scaleFactor = 3.8)
            "1h" -> TimeframeThresholds(absMax = 0.22, vacMin = 1.50, trigger = 10.0, scaleFactor = 7.5)
            else -> TimeframeThresholds(absMax = 0.07, vacMin = 0.45, trigger = 14.0, scaleFactor = 2.2)
        }
    }

    fun computeState(session: SymbolSession, timeframe: String): Card7OrderFlowRegimeState {
        val tfThresholds = getThresholds(timeframe)
        val windowMs = OiFlowRegimeEngine.getTimeframeDurationMs(timeframe)
        val tradeSnapshots = session.getTradeSnapshotsInWindow(windowMs)

        val hasFullCoverage = tradeSnapshots.size >= 2 &&
                (System.currentTimeMillis() - tradeSnapshots.first().timestampMs) >= (windowMs * 0.85).toLong()

        var buyVol = 0.0
        var sellVol = 0.0
        var anchorPrice = 0.0
        var lastPrice = 0.0

        val activeCandle = session.klines.lastOrNull()

        if (hasFullCoverage) {
            tradeSnapshots.forEach { tr ->
                if (tr.isBuyerMaker) {
                    sellVol += tr.quantity
                } else {
                    buyVol += tr.quantity
                }
            }
            anchorPrice = tradeSnapshots.first().price
            lastPrice = tradeSnapshots.last().price
        } else if (activeCandle != null) {
            buyVol = activeCandle.takerBuyBaseVolume
            sellVol = activeCandle.takerSellBaseVolume
            anchorPrice = activeCandle.open
            lastPrice = if (session.livePrice > 0.0) session.livePrice else activeCandle.close
        } else if (tradeSnapshots.isNotEmpty()) {
            tradeSnapshots.forEach { tr ->
                if (tr.isBuyerMaker) {
                    sellVol += tr.quantity
                } else {
                    buyVol += tr.quantity
                }
            }
            anchorPrice = tradeSnapshots.first().price
            lastPrice = tradeSnapshots.last().price
        } else {
            anchorPrice = session.livePrice
            lastPrice = session.livePrice
        }

        val totalVol = buyVol + sellVol
        val netDelta = buyVol - sellVol
        val deltaPct = if (totalVol > 0) (netDelta / totalVol) * 100.0 else 0.0

        val priceDeltaPct = if (anchorPrice > 0) ((lastPrice - anchorPrice) / anchorPrice) * 100.0 else 0.0

        // Rolling 20 window average volume
        val volHist = session.getVolumeHistory()
        val avg20Vol = if (volHist.isNotEmpty()) volHist.average() else max(totalVol, 1.0)
        val effortRatio = if (avg20Vol > 0) totalVol / avg20Vol else 1.0

        val normalizedPriceDelta = abs(priceDeltaPct) / tfThresholds.scaleFactor
        val flowEfficiency = normalizedPriceDelta / max(abs(deltaPct), 1.0)
        val deltaSign = if (netDelta >= 0) 1.0 else -1.0
        val directionalEfficiency = (priceDeltaPct * deltaSign) / (tfThresholds.scaleFactor * max(abs(deltaPct), 1.0))

        // Strict Top-to-Bottom Evaluation Order
        val (regime, color) = when {
            deltaPct >= tfThresholds.trigger && priceDeltaPct <= -tfThresholds.absMax -> "LONG TRAP" to "#FF5252"
            deltaPct <= -tfThresholds.trigger && priceDeltaPct >= tfThresholds.absMax -> "SHORT TRAP" to "#00C853"
            deltaPct >= tfThresholds.trigger && priceDeltaPct <= tfThresholds.absMax -> "ASK ABSORPTION" to "#FF9100"
            deltaPct <= -tfThresholds.trigger && priceDeltaPct >= -tfThresholds.absMax -> "BID ABSORPTION" to "#00E5FF"
            deltaPct >= tfThresholds.trigger && priceDeltaPct > tfThresholds.absMax -> "EXPANSIVE BUYING" to "#00C853"
            deltaPct <= -tfThresholds.trigger && priceDeltaPct < -tfThresholds.absMax -> "EXPANSIVE SELLING" to "#FF5252"
            abs(deltaPct) < tfThresholds.trigger && priceDeltaPct >= tfThresholds.vacMin -> "THIN-ASK DRIFT" to "#66BB6A"
            abs(deltaPct) < tfThresholds.trigger && priceDeltaPct <= -tfThresholds.vacMin -> "THIN-BID DROP" to "#EF5350"
            else -> "BALANCED FLOW" to "#9CA3AF"
        }

        val flowEffLabel = when {
            flowEfficiency < 0.02 -> "ABSORPTION"
            flowEfficiency <= 0.06 -> "NORMAL_AUCTION"
            flowEfficiency <= 0.12 -> "INITIATIVE_MOVE"
            else -> "LIQUIDITY_VACUUM"
        }

        val effortVsResult = when {
            effortRatio >= 1.3 && (flowEffLabel == "INITIATIVE_MOVE" || flowEffLabel == "LIQUIDITY_VACUUM") ->
                "HIGH EFFORT / EXPANSIVE RESULT (Ratio: ${String.format(java.util.Locale.US, "%.2fx", effortRatio)})"
            effortRatio >= 1.3 && flowEffLabel == "ABSORPTION" ->
                "HIGH EFFORT / ABSORPTION RESULT"
            effortRatio >= 1.3 ->
                "HIGH EFFORT / ABSORBED RESULT (Ratio: ${String.format(java.util.Locale.US, "%.2fx", effortRatio)})"
            else -> "NORMAL EFFORT / AUCTION"
        }

        // Buffer lookups
        val tfBuffer = session.getTfWindowSnapshots(timeframe)
        val dirEffHist = session.getDirEffHistory(timeframe)

        val lastNonBal = tfBuffer.findLast { it.regimeStr != "BALANCED FLOW" }?.regimeStr ?: ""

        val (transSig, transDesc) = when {
            lastNonBal == "ASK ABSORPTION" && regime == "THIN-ASK DRIFT" -> "BREAKOUT_RELEASE" to "Passive overhead supply exhausted"
            lastNonBal == "BID ABSORPTION" && regime == "THIN-BID DROP" -> "SUPPORT_FAILURE" to "Passive bid support withdrawn"
            lastNonBal == "SHORT TRAP" && regime == "EXPANSIVE BUYING" -> "SQUEEZE_IGNITION" to "Trapped shorts fueling initiative buying"
            lastNonBal == "LONG TRAP" && regime == "EXPANSIVE SELLING" -> "CASCADE_IGNITION" to "Trapped longs fueling cascading supply"
            else -> "NONE" to "NONE"
        }

        // Slopes
        val effSlope = if (dirEffHist.size >= 4) dirEffHist.last() - dirEffHist[dirEffHist.size - 4] else 0.0
        val volSlope = if (volHist.size >= 4) (volHist.last() - volHist[volHist.size - 4]) / max(volHist.average(), 1.0) else 0.0

        val persistenceCount = (1 + tfBuffer.asReversed().takeWhile { it.regimeStr == regime }.size).coerceAtMost(50)

        val momentumLabel = when {
            persistenceCount >= 6 && effSlope < -0.005 -> "EXHAUSTING ⚠"
            effSlope > 0.005 || (effSlope >= -0.005 && volSlope > 0.10) -> "STRENGTHENING ↑"
            effSlope < -0.005 && volSlope <= 0.0 -> "WEAKENING ↓"
            else -> "STABLE →"
        }

        val last4Regimes = tfBuffer.takeLast(4).map { it.regimeStr }
        val bidDefenseCount = last4Regimes.count { it == "BID ABSORPTION" || it == "SHORT TRAP" }
        val askDefenseCount = last4Regimes.count { it == "ASK ABSORPTION" || it == "LONG TRAP" }

        val defenseState = when {
            bidDefenseCount >= 3 -> "ACTIVE_BID_DEFENSE"
            askDefenseCount >= 3 -> "ACTIVE_ASK_DEFENSE"
            else -> "NONE"
        }

        val debugState = Card7DebugState(
            absMax = tfThresholds.absMax,
            vacMin = tfThresholds.vacMin,
            trigger = tfThresholds.trigger,
            scaleFactor = tfThresholds.scaleFactor,
            effortRatio = effortRatio,
            avg20Vol = avg20Vol,
            flowEfficiency = flowEfficiency,
            directionalEfficiency = directionalEfficiency,
            effSlope = effSlope,
            volSlope = volSlope,
            persistenceCount = persistenceCount,
            tradeBufferSize = tradeSnapshots.size
        )

        val dirEffBias = when {
            directionalEfficiency > 0 && netDelta >= 0 -> "BULLISH ALIGNED"
            directionalEfficiency > 0 && netDelta < 0 -> "BEARISH ALIGNED"
            directionalEfficiency < 0 -> "DIVERGENT / ABSORBED"
            else -> "NEUTRAL"
        }

        val regimeComment = when (regime) {
            "LONG TRAP" -> "Aggressive buying delta trapped at highs with negative price progress; overhead supply absorbing buyers"
            "SHORT TRAP" -> "Aggressive selling delta trapped at lows with positive price progress; bid support absorbing sellers"
            "ASK ABSORPTION" -> "Strong buying delta absorbed by passive sell limit orders capping upward price progress"
            "BID ABSORPTION" -> "Strong selling delta absorbed by passive buy limit orders defending price support"
            "EXPANSIVE BUYING" -> "${if (effortRatio >= 1.3) "High" else "Initiative"} buy effort driving clean upward price expansion through thin ask liquidity"
            "EXPANSIVE SELLING" -> "${if (effortRatio >= 1.3) "High" else "Initiative"} sell effort driving clean downward price breakdown through thin bid liquidity"
            "THIN-ASK DRIFT" -> "Low taker volume delta lifting price through sparse overhead ask liquidity"
            "THIN-BID DROP" -> "Low taker volume delta pressing price down through sparse bid liquidity"
            else -> "Balanced two-way auction with no dominant taker aggression or structural absorption"
        }

        return Card7OrderFlowRegimeState(
            activeRegime = regime,
            regimeColorHex = color,
            regimeComment = regimeComment,
            effortVsResult = effortVsResult,
            flowEfficiencyLabel = flowEffLabel,
            directionalEfficiency = directionalEfficiency,
            directionalEfficiencyBias = dirEffBias,
            persistenceLabel = if (persistenceCount >= 4) "ESTABLISHED (${persistenceCount}w)" else "INITIAL (${persistenceCount}w)",
            momentumLabel = momentumLabel,
            defenseState = defenseState,
            transitionSignal = transSig,
            transitionDesc = transDesc,
            buyVolume = buyVol,
            sellVolume = sellVol,
            netDelta = netDelta,
            deltaPct = deltaPct,
            priceDeltaPct = priceDeltaPct,
            debugState = debugState
        )
    }
}
