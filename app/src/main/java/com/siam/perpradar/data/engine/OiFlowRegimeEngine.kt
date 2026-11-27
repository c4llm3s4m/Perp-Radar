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
        val isAnchorFresh = anchorAgeMs <= (windowMs * 2.5).toLong()
        val passesFilter = hasSufficientWindow && isAnchorFresh && abs(priceDeltaPct) >= 0.15 && abs(oiDeltaPct) >= 0.25

        val (regime, color, desc) = if (!passesFilter) {
            Triple("NEUTRAL", "#9CA3AF", "Insufficient data or below noise thresholds")
        } else if (oiDelta > 0 && priceDelta > 0) {
            Triple("NEW LONGS", "#10B981", "Fresh capital entering Longs (Buy-to-Open)")
        } else if (oiDelta > 0 && priceDelta < 0) {
            Triple("NEW SHORTS", "#EF4444", "Fresh capital entering Shorts (Sell-to-Open)")
        } else if (oiDelta < 0 && priceDelta > 0) {
            Triple("SHORT EXIT", "#38BDF8", "Short positions closing (Buy-to-Close)")
        } else if (oiDelta < 0 && priceDelta < 0) {
            Triple("LONG EXIT", "#F59E0B", "Long positions closing (Sell-to-Close)")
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

        // Layer 2 Violence-Scored Exit Classification Engine
        val exitClassification = if (regime in listOf("LONG EXIT", "SHORT EXIT")) {
            val tfMult = maxOf(OrderFlowWyckoffEngine.getThresholds(timeframe).scaleFactor / 2.2, 0.75)
            val absP = abs(priceDeltaPct) / tfMult
            val absOi = abs(oiDeltaPct) / tfMult

            val volHist = session.getVolumeHistory()
            val lastCandle = session.klines.lastOrNull()
            val lastCandleVol = lastCandle?.volume ?: 0.0
            val avgVol = if (volHist.isNotEmpty()) volHist.average() else maxOf(lastCandleVol, 1.0)
            val effortRatio = if (avgVol > 0) lastCandleVol / avgVol else 1.0
            val deltaPct = if (lastCandle != null && lastCandle.volume > 0) (lastCandle.volumeDelta / lastCandle.volume) * 100.0 else 0.0

            val smpeState = SmpeEngine.computeState(session)

            val priceSeverity = when {
                absP >= 4.5 -> 25
                absP >= 2.0 -> 18
                absP >= 0.8 -> 10
                else -> 3
            }

            val oiSeverity = when {
                absOi >= 5.0 -> 25
                absOi >= 2.5 -> 18
                absOi >= 1.2 -> 10
                else -> 4
            }

            val effortSeverity = when {
                effortRatio >= 3.0 -> 25
                effortRatio >= 1.8 -> 18
                effortRatio >= 1.3 -> 10
                else -> 0
            }

            val deltaSeverity = if (regime == "LONG EXIT") {
                when {
                    deltaPct <= -14.0 -> 15
                    abs(deltaPct) >= 7.0 -> 8
                    else -> 0
                }
            } else {
                when {
                    deltaPct >= 14.0 -> 15
                    abs(deltaPct) >= 7.0 -> 8
                    else -> 0
                }
            }

            val leverageBonus = when (leverageEnv) {
                "MANIA" -> 15
                "CROWDED" -> 10
                "ELEVATED" -> 5
                else -> 0
            }

            val smpeMitigation = if (regime == "LONG EXIT") {
                when {
                    smpeState.longCapitalDeltaPct > 0.05 -> -10
                    smpeState.longCapitalDeltaPct >= -0.05 -> -5
                    smpeState.longCapitalDeltaPct <= -0.25 -> 10
                    else -> 0
                }
            } else {
                when {
                    smpeState.shortCapitalDeltaPct > 0.05 -> -10
                    smpeState.shortCapitalDeltaPct >= -0.05 -> -5
                    smpeState.shortCapitalDeltaPct <= -0.25 -> 10
                    else -> 0
                }
            }

            val violenceScore = (priceSeverity + oiSeverity + effortSeverity + deltaSeverity + leverageBonus + smpeMitigation).coerceIn(0, 100)

            val (classLabel, classHex) = when {
                absP >= 4.5 && absOi >= 5.0 && effortRatio >= 3.0 && leverageEnv in listOf("CROWDED", "MANIA") && violenceScore >= 80 ->
                    "CAPITULATION" to (if (regime == "LONG EXIT") "#DC2626" else "#10B981")
                violenceScore >= 55 && effortRatio >= 1.5 ->
                    (if (regime == "LONG EXIT") "LIQUIDATION CASCADE" else "SHORT SQUEEZE") to (if (regime == "LONG EXIT") "#EF4444" else "#22C55E")
                violenceScore >= 30 ->
                    "DELEVERAGING" to (if (regime == "LONG EXIT") "#F97316" else "#EAB308")
                else ->
                    "PROFIT TAKING" to (if (regime == "LONG EXIT") "#22C55E" else "#38BDF8")
            }

            val confidencePct = when (classLabel) {
                "CAPITULATION" -> (80 + ((violenceScore - 80) * 0.8)).toInt().coerceIn(80, 98)
                "LIQUIDATION CASCADE", "SHORT SQUEEZE" -> (62 + ((violenceScore - 55) * 0.75)).toInt().coerceIn(60, 95)
                "DELEVERAGING" -> {
                    val distFromMid = abs(violenceScore - 42)
                    (86 - (distFromMid * 1.8)).toInt().coerceIn(55, 90)
                }
                else -> (92 - (violenceScore * 1.1)).toInt().coerceIn(58, 95)
            }

            val breakdown = listOf(
                "+$priceSeverity Price Severity (${String.format(java.util.Locale.US, "%+.2f%%", priceDeltaPct)})",
                "+$oiSeverity OI Severity (${String.format(java.util.Locale.US, "%+.2f%%", oiDeltaPct)})",
                if (effortSeverity > 0) "+$effortSeverity Effort Ratio (${String.format(java.util.Locale.US, "%.1fx", effortRatio)})" else "+0 Normal Effort",
                if (deltaSeverity > 0) "+$deltaSeverity Directional Delta (${String.format(java.util.Locale.US, "%+.1f%%", deltaPct)})" else "+0 Neutral Delta",
                if (leverageBonus > 0) "+$leverageBonus Leverage Crowding ($leverageEnv)" else "+0 Normal Leverage",
                if (smpeMitigation != 0) "${String.format(java.util.Locale.US, "%+d", smpeMitigation)} SMPE Inventory Skew" else "+0 Neutral SMPE"
            )

            val conditions = listOf(
                if (absP >= 2.0) "✓ Price Collapse/Expansion" else "✗ Mild Price Move",
                if (absOi >= 2.5) "✓ OI Collapse/Flush" else "✗ Gradual OI Unwind",
                if (effortRatio >= 1.5) "✓ Volume Spike" else "✗ Normal Volume",
                if (leverageEnv in listOf("ELEVATED", "CROWDED", "MANIA")) "✓ Crowded Leverage" else "✗ Balanced Leverage",
                if (regime == "LONG EXIT") {
                    if (smpeState.longCapitalDeltaPct <= -0.10) "✓ Institutional Distribution" else if (smpeState.longCapitalDeltaPct > 0) "✗ Inventory Still Growing" else "✗ Neutral Inventory"
                } else {
                    if (smpeState.shortCapitalDeltaPct <= -0.10) "✓ Institutional Abandonment" else if (smpeState.shortCapitalDeltaPct > 0) "✗ Short Inventory Growing" else "✗ Neutral Inventory"
                }
            )

            val narrativeText = when (classLabel) {
                "CAPITULATION" -> if (regime == "LONG EXIT") "High-violence panic capitulation driven by total OI collapse and extreme leverage liquidation." else "Violent short capitulation driven by extreme price expansion and forced short covers."
                "LIQUIDATION CASCADE", "SHORT SQUEEZE" -> if (regime == "LONG EXIT") "Accelerating long liquidation cascade with heavy volume effort and crowded leverage unwind." else "Forced short squeeze with volume spike pressing price through resistance."
                "DELEVERAGING" -> if (regime == "LONG EXIT") "Orderly long position deleveraging with moderate price and OI contraction." else "Orderly short position deleveraging with moderate price and OI contraction."
                else -> if (regime == "LONG EXIT") "Routine profit-taking by long position holders under controlled market conditions." else "Routine profit-taking by short position holders under controlled market conditions."
            }

            ExitClassificationState(
                isApplicable = true,
                classification = classLabel,
                confidencePct = confidencePct,
                violenceScore = violenceScore,
                colorHex = classHex,
                narrative = narrativeText,
                scoreBreakdown = breakdown,
                supportingConditions = conditions
            )
        } else {
            ExitClassificationState()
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
            exitClassification = exitClassification,
            debugState = debugState
        )
    }
}
