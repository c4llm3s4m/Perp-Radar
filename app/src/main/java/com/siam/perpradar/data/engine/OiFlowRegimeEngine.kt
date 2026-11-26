package com.siam.perpradar.data.engine

import com.siam.perpradar.data.model.*
import kotlin.math.abs

object OiFlowRegimeEngine {

    fun getTimeframeDurationMs(interval: String): Long {
        return when (interval.lowercase()) {
            "1m" -> 60_000L
            "5m" -> 300_000L
            "15m" -> 900_000L
            "1h" -> 3_600_000L
            else -> 300_000L
        }
    }

    fun computeState(session: SymbolSession, timeframe: String): Card6OiFlowRegimeState {
        val snapshots = session.getSnapshotList()
        val validSnapshots = snapshots.filter { it.openInterest > 0.0 && it.price > 0.0 }
        val nowMs = System.currentTimeMillis()
        val windowMs = getTimeframeDurationMs(timeframe)

        if (validSnapshots.isEmpty()) {
            return Card6OiFlowRegimeState(
                debugState = Card6DebugState(anchorAgeMs = 0L, snapshotBufferSize = 0)
            )
        }

        val currentSnap = validSnapshots.last()
        // Anchor snapshot >= windowMs ago
        val targetTs = nowMs - windowMs
        val anchorSnap = validSnapshots.findLast { it.timestampMs <= targetTs } ?: validSnapshots.first()

        val anchorAgeMs = nowMs - anchorSnap.timestampMs
        val priceDelta = currentSnap.price - anchorSnap.price
        val priceDeltaPct = if (anchorSnap.price > 0) (priceDelta / anchorSnap.price) * 100.0 else 0.0

        val oiDelta = currentSnap.openInterest - anchorSnap.openInterest
        val oiDeltaPct = if (anchorSnap.openInterest > 0) (oiDelta / anchorSnap.openInterest) * 100.0 else 0.0

        val cvdDelta = currentSnap.cumulativeVolumeDelta - anchorSnap.cumulativeVolumeDelta

        val hasSufficientWindow = anchorAgeMs >= (windowMs / 2)
        val passesFilter = hasSufficientWindow && abs(priceDeltaPct) >= 0.15 && abs(oiDeltaPct) >= 0.25

        val (regime, color, desc) = if (!passesFilter) {
            Triple("NEUTRAL", "#9CA3AF", "Insufficient data or below noise thresholds")
        } else if (oiDelta > 0 && priceDelta > 0) {
            Triple("NEW LONGS", "#10B981", "Fresh capital entering Longs (Buy-to-Open)")
        } else if (oiDelta > 0 && priceDelta < 0) {
            Triple("NEW SHORTS", "#EF4444", "Fresh capital entering Shorts (Sell-to-Open)")
        } else if (oiDelta < 0 && priceDelta > 0) {
            Triple("SHORT COVERING", "#EAB308", "Shorts buying back positions (Buy-to-Close)")
        } else if (oiDelta < 0 && priceDelta < 0) {
            Triple("LONG LIQUIDATIONS", "#F97316", "Longs exiting positions (Sell-to-Close)")
        } else {
            Triple("NEUTRAL", "#9CA3AF", "Insufficient data or below noise thresholds")
        }

        val strengthLevel = when {
            !passesFilter -> "LOW"
            abs(oiDeltaPct) >= 1.0 -> "HIGH"
            else -> "MEDIUM"
        }

        val cvdConfirmation = when {
            regime == "NEW LONGS" && cvdDelta > 0 -> "CVD CONFIRMED"
            regime == "NEW SHORTS" && cvdDelta < 0 -> "CVD CONFIRMED"
            (regime == "NEW LONGS" && cvdDelta < 0) || (regime == "NEW SHORTS" && cvdDelta > 0) -> "DIVERGENCE"
            else -> "NEUTRAL"
        }

        // Leverage Environment Calculation
        val oiValues = session.openInterestHist.takeLast(50).map { it.oiContractsDouble }
        val currentOi = currentSnap.openInterest
        val min50 = if (oiValues.isNotEmpty()) oiValues.minOrNull()!! else currentOi
        val max50 = if (oiValues.isNotEmpty()) oiValues.maxOrNull()!! else (currentOi * 1.01)
        val oiPercentile50 = if (max50 > min50) (((currentOi - min50) / (max50 - min50)) * 100.0).coerceIn(0.0, 100.0) else 50.0

        val fundingRatePct = (session.premiumIndex?.fundingRateDouble ?: 0.0) * 100.0
        val fundingPts = when {
            abs(fundingRatePct) >= 0.20 -> 45
            abs(fundingRatePct) >= 0.10 -> 35
            abs(fundingRatePct) >= 0.03 -> 25
            abs(fundingRatePct) > 0.01 -> 12
            else -> 0
        }

        val oiPts = when {
            oiPercentile50 >= 90.0 -> 35
            oiPercentile50 >= 75.0 -> 25
            oiPercentile50 >= 50.0 -> 15
            else -> 5
        }

        val prem = session.premiumIndex
        val mark = prem?.markPriceDouble ?: session.livePrice
        val index = prem?.indexPriceDouble ?: session.livePrice
        val markIndexBasisPct = if (index > 0) ((mark - index) / index) * 100.0 else 0.0
        val basisPts = when {
            abs(markIndexBasisPct) >= 0.30 -> 20
            abs(markIndexBasisPct) >= 0.15 -> 12
            abs(markIndexBasisPct) >= 0.05 -> 6
            else -> 0
        }

        val leverageScore = (fundingPts + oiPts + basisPts).coerceIn(0, 100)
        val (leverageEnv, leverageColor) = when {
            leverageScore < 20 -> "LOW" to "#9CA3AF"
            leverageScore <= 39 -> "NORMAL" to "#3B82F6"
            leverageScore <= 59 -> "ELEVATED" to "#EAB308"
            leverageScore <= 79 -> "CROWDED" to "#F97316"
            else -> "MANIA" to "#EF4444"
        }

        val debugState = Card6DebugState(
            anchorAgeMs = anchorAgeMs,
            priceDeltaPct = priceDeltaPct,
            priceThresholdPct = 0.15,
            oiDeltaPct = oiDeltaPct,
            oiThresholdPct = 0.25,
            snapshotBufferSize = validSnapshots.size
        )

        return Card6OiFlowRegimeState(
            activeRegime = regime,
            regimeColorHex = color,
            description = desc,
            strengthLevel = strengthLevel,
            cvdConfirmation = cvdConfirmation,
            windowPriceDeltaPct = priceDeltaPct,
            oiDeltaContracts = oiDelta,
            oiDeltaPercent = oiDeltaPct,
            leverageEnvironment = leverageEnv,
            leverageScore = leverageScore,
            oiPercentile50 = oiPercentile50,
            leverageColorHex = leverageColor,
            debugState = debugState
        )
    }
}
