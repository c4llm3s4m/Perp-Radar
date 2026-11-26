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
            debugState = debugState
        )
    }
}
