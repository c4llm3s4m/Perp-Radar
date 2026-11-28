package com.siam.perpradar.data.engine

import com.siam.perpradar.data.model.*
import kotlin.math.abs

object FlowConsensusEngine {

    fun computeState(
        session: SymbolSession,
        smpeState: Card3SmpeState,
        oiState: Card6OiFlowRegimeState,
        ofState: Card7OrderFlowRegimeState
    ): Card8FlowConsensusState {
        val flowBuying = ofState.deltaPct >= 3.0
        val flowSelling = ofState.deltaPct <= -3.0
        val inventoryIncreasing = smpeState.longCapitalDeltaPct >= 0.15
        val inventoryDecreasing = smpeState.longCapitalDeltaPct <= -0.15

        // 1. Inventory vs Flow Conflict
        val (invVsFlowLabel, invVsFlowBias) = when {
            flowSelling && inventoryIncreasing -> "PROFIT TAKING INSIDE BULLISH CAMPAIGN" to "BULLISH"
            flowBuying && inventoryDecreasing -> "BUYING INTO DISTRIBUTION" to "BEARISH"
            flowBuying && inventoryIncreasing -> "CONFIRMED EXPANSION" to "STRONG BULLISH"
            flowSelling && inventoryDecreasing -> "CONFIRMED DISTRIBUTION" to "STRONG BEARISH"
            else -> "ALIGNED / BALANCED" to "NEUTRAL"
        }

        // 2. Intent Engine
        val ofRegime = ofState.activeRegime
        val oiRegime = oiState.activeRegime
        val exitClass = oiState.exitClassification

        val (initIntentKey, initIntentHex, initIntentDesc) = when {
            (ofRegime == "THIN-ASK DRIFT" || ofRegime == "EXPANSIVE BUYING") && (oiRegime == "SHORT COVERING" || (oiRegime == "SHORT EXIT" && exitClass.classification in listOf("SHORT SQUEEZE", "CAPITULATION") && exitClass.confidencePct >= 60)) ->
                Triple("SHORT SQUEEZE", "#22C55E", "Shorts covering into low overhead resistance")
            (ofRegime == "THIN-BID DROP" || ofRegime == "EXPANSIVE SELLING") && (oiRegime == "LONG LIQUIDATIONS" || (oiRegime == "LONG EXIT" && exitClass.classification in listOf("LIQUIDATION CASCADE", "CAPITULATION") && exitClass.confidencePct >= 60)) ->
                Triple("LONG LIQUIDATION", "#EF4444", "Cascading long liquidations breaking bid support")
            (ofRegime == "ASK ABSORPTION" && oiRegime == "NEW LONGS") || ofRegime == "LONG TRAP" ->
                Triple("BULL TRAP FORMING", "#FF9100", "Heavy selling absorbing buyers into resistance")
            (ofRegime == "BID ABSORPTION" && oiRegime == "NEW SHORTS") || ofRegime == "SHORT TRAP" ->
                Triple("BEAR TRAP FORMING", "#00E5FF", "Heavy buying absorbing sellers into support")
            ofRegime == "EXPANSIVE BUYING" && oiRegime == "NEW LONGS" ->
                Triple("INITIATIVE BUYING", "#00C853", "New longs driving directional expansion")
            ofRegime == "EXPANSIVE SELLING" && oiRegime == "NEW SHORTS" ->
                Triple("INITIATIVE SHORTING", "#FF5252", "New shorts driving directional expansion")
            else ->
                Triple("NEUTRAL AUCTION", "#9CA3AF", "Balanced order flow without institutional commitment")
        }

        val (intentKey, intentHex, intentDesc) = if (initIntentKey == "NEUTRAL AUCTION" || oiRegime == "NEUTRAL") {
            when {
                ofRegime in listOf("EXPANSIVE BUYING", "THIN-ASK DRIFT") && ofState.deltaPct >= 3.0 ->
                    Triple("INITIATIVE BUYING (UNCONFIRMED)", "#66BB6A", "Directional taker buying expanding price without OI confirmation")
                ofRegime in listOf("EXPANSIVE SELLING", "THIN-BID DROP") && ofState.deltaPct <= -3.0 ->
                    Triple("INITIATIVE SHORTING (UNCONFIRMED)", "#EF5350", "Directional taker selling pressing price without OI confirmation")
                else -> Triple(initIntentKey, initIntentHex, initIntentDesc)
            }
        } else {
            Triple(initIntentKey, initIntentHex, initIntentDesc)
        }

        // 3. Consensus Synthesis
        val isSmpeOverride = smpeState.regimeLabel == "SPONSORED_RALLY" &&
                (oiRegime == "NEW LONGS" || oiRegime == "SHORT COVERING" || oiRegime == "SHORT EXIT") &&
                (ofRegime == "EXPANSIVE SELLING" || flowSelling) &&
                abs(ofState.deltaPct) < 25.0

        val (consensus, consensusColor) = when {
            isSmpeOverride -> "SMART MONEY DOMINANCE" to "#10B981"
            ofRegime == "LONG TRAP" -> "LONG TRAP" to "#F97316"
            ofRegime == "SHORT TRAP" -> "SHORT TRAP" to "#F59E0B"
            ofRegime == "BID ABSORPTION" && oiRegime == "NEW SHORTS" -> "BULLISH ABSORPTION TRAP" to "#00C853"
            ofRegime == "ASK ABSORPTION" && (oiRegime == "NEW LONGS" || smpeState.regimeLabel == "DISTRIBUTION") -> "BEARISH DISTRIBUTION WALL" to "#FF9100"
            oiRegime == "NEW LONGS" && flowBuying -> "STRONG BULLISH CONTINUATION" to "#10B981"
            oiRegime == "NEW SHORTS" && flowSelling -> "STRONG BEARISH CONTINUATION" to "#EF4444"
            oiRegime == "NEW SHORTS" && flowBuying -> "SHORT TRAP" to "#F59E0B"
            oiRegime == "NEW LONGS" && flowSelling -> "LONG TRAP" to "#F97316"
            (oiRegime == "LONG LIQUIDATIONS" || (oiRegime == "LONG EXIT" && exitClass.classification in listOf("LIQUIDATION CASCADE", "CAPITULATION") && exitClass.confidencePct >= 60)) && flowSelling -> "LONG LIQUIDATION CASCADE" to "#EF4444"
            (oiRegime == "LONG LIQUIDATIONS" || oiRegime == "LONG EXIT") && flowBuying -> "CAPITULATION REVERSAL" to "#EAB308"
            (oiRegime == "SHORT COVERING" || (oiRegime == "SHORT EXIT" && exitClass.classification in listOf("SHORT SQUEEZE", "CAPITULATION") && exitClass.confidencePct >= 60)) && flowBuying -> "SHORT SQUEEZE" to "#22C55E"
            oiRegime == "NEW LONGS" && ofRegime == "BALANCED FLOW" && ofState.priceDeltaPct < 0 -> "DISTRIBUTION" to "#F97316"
            oiRegime == "NEW SHORTS" && ofRegime == "BALANCED FLOW" && ofState.priceDeltaPct > 0 -> "ACCUMULATION" to "#3B82F6"
            else -> "NEUTRAL" to "#9CA3AF"
        }

        // 4. Mechanics Bias Mapping (Structural Priority First)
        val bullIntents = setOf("SHORT SQUEEZE", "BEAR TRAP FORMING", "INITIATIVE BUYING", "INITIATIVE BUYING (UNCONFIRMED)")
        val bullConsensus = setOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE", "CAPITULATION REVERSAL", "SHORT TRAP", "BULLISH ABSORPTION TRAP", "ACCUMULATION", "SMART MONEY DOMINANCE")

        val bearIntents = setOf("LONG LIQUIDATION", "BULL TRAP FORMING", "INITIATIVE SHORTING", "INITIATIVE SHORTING (UNCONFIRMED)")
        val bearConsensus = setOf("STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE", "LONG TRAP", "BEARISH DISTRIBUTION WALL", "DISTRIBUTION")

        val bullStructural = intentKey in bullIntents || consensus in bullConsensus
        val bearStructural = intentKey in bearIntents || consensus in bearConsensus

        val mechanicsBias = when {
            bullStructural && !bearStructural -> "BULLISH"
            bearStructural && !bullStructural -> "BEARISH"
            bullStructural && bearStructural -> "NEUTRAL"
            flowBuying -> "BULLISH"
            flowSelling -> "BEARISH"
            else -> "NEUTRAL"
        }

        // 5. Scoring
        val smpeScore = when {
            (mechanicsBias == "BULLISH" && smpeState.regimeLabel in listOf("SPONSORED_RALLY", "ACCUMULATION")) ||
                    (mechanicsBias == "BEARISH" && smpeState.regimeLabel in listOf("DISTRIBUTION", "ABANDONMENT")) -> 30
            smpeState.regimeLabel == "NEUTRAL" -> 15
            else -> 5
        }

        val oiScore = when {
            oiRegime in listOf("NEW LONGS", "NEW SHORTS") -> 25
            oiRegime in listOf("SHORT COVERING", "LONG LIQUIDATIONS", "SHORT EXIT", "LONG EXIT") -> {
                if (exitClass.classification in listOf("LIQUIDATION CASCADE", "SHORT SQUEEZE", "CAPITULATION") && exitClass.confidencePct >= 60) 16 else 12
            }
            else -> 10
        }

        val ofScore = when {
            ofRegime in listOf("EXPANSIVE BUYING", "EXPANSIVE SELLING", "LONG TRAP", "SHORT TRAP") -> 20
            ofRegime in listOf("ASK ABSORPTION", "BID ABSORPTION") || ofState.defenseState != "NONE" -> 18
            ofRegime in listOf("THIN-ASK DRIFT", "THIN-BID DROP") -> 14
            else -> 10
        }

        val momentumScore = when {
            ofState.momentumLabel.contains("STRENGTHENING") -> 15
            ofState.momentumLabel.contains("STABLE") -> 8
            ofState.momentumLabel.contains("WEAKENING") -> 3
            else -> 0
        }

        val pCount = ofState.debugState.persistenceCount
        val persistenceScore = when {
            pCount >= 6 -> 10
            pCount >= 4 -> 8
            pCount >= 2 -> 5
            else -> 2
        }

        val totalConfidence = (smpeScore + oiScore + ofScore + momentumScore + persistenceScore).coerceIn(0, 100)
        val confidenceLabel = when {
            totalConfidence >= 75 -> "HIGH"
            totalConfidence >= 45 -> "MEDIUM"
            else -> "LOW"
        }

        // 6. Trade Conviction
        val tradeConviction = when {
            invVsFlowLabel in listOf("BUYING INTO DISTRIBUTION", "PROFIT TAKING INSIDE BULLISH CAMPAIGN") || totalConfidence < 50 -> "LOW"
            totalConfidence >= 75 &&
                    ((mechanicsBias == "BULLISH" && smpeState.regimeLabel in listOf("SPONSORED_RALLY", "ACCUMULATION", "NEUTRAL")) ||
                            (mechanicsBias == "BEARISH" && smpeState.regimeLabel in listOf("DISTRIBUTION", "ABANDONMENT", "NEUTRAL"))) &&
                    !ofState.momentumLabel.contains("EXHAUSTING") -> "HIGH"
            else -> "MEDIUM"
        }

        var narrative = "System synthesis indicates $consensus with $mechanicsBias mechanics bias ($totalConfidence% $confidenceLabel confidence)."
        if (invVsFlowLabel == "BUYING INTO DISTRIBUTION" && mechanicsBias == "BULLISH") {
            narrative += " Bullish execution strength, but declining institutional inventory reduces conviction."
        } else if (invVsFlowLabel in listOf("SELLING INTO ACCUMULATION", "PROFIT TAKING INSIDE BULLISH CAMPAIGN") && mechanicsBias == "BEARISH") {
            narrative += " Bearish execution pressure, but rising institutional inventory reduces conviction."
        }

        // Market State Summary Layer
        val headline = when {
            ofState.deltaPct >= 3.0 && smpeState.regimeLabel == "DISTRIBUTION" -> "DISTRIBUTIVE BREAKOUT"
            mechanicsBias == "BULLISH" && oiState.leverageEnvironment in listOf("CROWDED", "MANIA") -> "CROWDED BULLISH TREND"
            mechanicsBias == "BEARISH" && oiState.leverageEnvironment in listOf("CROWDED", "MANIA") -> "CROWDED BEARISH TREND"
            smpeState.regimeLabel == "ACCUMULATION" && (ofRegime in listOf("EXPANSIVE BUYING", "THIN-ASK DRIFT") || ofState.deltaPct >= 3.0) -> "ACCUMULATION BREAKOUT"
            smpeState.regimeLabel == "ACCUMULATION" -> "INSTITUTIONAL ACCUMULATION RANGE"
            oiState.leverageEnvironment in listOf("ELEVATED", "CROWDED", "MANIA") && ofRegime == "BALANCED FLOW" -> "SQUEEZE-PRONE CONSOLIDATION"
            totalConfidence >= 75 -> if (mechanicsBias == "BULLISH") "HIGH-CONVICTION BULLISH EXPANSION" else if (mechanicsBias == "BEARISH") "HIGH-CONVICTION BEARISH EXPANSION" else "BALANCED AUCTION"
            else -> "LOW-CONVICTION AUCTION"
        }

        val trend = if (mechanicsBias == "BULLISH") "Bullish" else if (mechanicsBias == "BEARISH") "Bearish" else "Rangebound"

        val participation = when {
            ofState.momentumLabel.contains("EXHAUSTING") -> "Exhausting"
            ofState.momentumLabel.contains("STRENGTHENING") || ofState.debugState.effortRatio >= 1.3 -> "Expanding"
            ofState.momentumLabel.contains("WEAKENING") -> "Weakening"
            else -> "Steady"
        }

        val inventory = when {
            smpeState.regimeLabel == "ACCUMULATION" || smpeState.longCapitalDeltaPct >= 0.15 -> "Accumulating"
            smpeState.regimeLabel in listOf("DISTRIBUTION", "ABANDONMENT") || smpeState.longCapitalDeltaPct <= -0.15 -> "Distributing"
            abs(smpeState.longCapitalDeltaPct) < 0.10 -> "Steady"
            smpeState.longCapitalDeltaPct < 0 -> "Weakening"
            else -> "Steady"
        }

        val crowding = when (oiState.leverageEnvironment) {
            "MANIA" -> "Mania"
            "CROWDED" -> "Crowded"
            "ELEVATED" -> "Elevated"
            "LOW" -> "Mild"
            else -> "Balanced"
        }

        val riskLevel = when {
            oiState.leverageEnvironment == "MANIA" || (oiState.exitClassification.classification in listOf("LIQUIDATION CASCADE", "CAPITULATION", "SHORT SQUEEZE") && oiState.exitClassification.confidencePct >= 60) -> "EXTREME"
            oiState.leverageEnvironment == "CROWDED" || ofState.activeRegime in listOf("LONG TRAP", "SHORT TRAP") -> "HIGH"
            oiState.leverageEnvironment == "ELEVATED" || tradeConviction == "LOW" || totalConfidence < 45 -> "ELEVATED"
            else -> "MODERATE"
        }

        val expectedBehavior = when {
            headline == "DISTRIBUTIVE BREAKOUT" -> "Upward price push facing overhead institutional supply"
            headline == "CROWDED BULLISH TREND" -> "Volatile continuation with elevated long-squeeze risk"
            headline == "CROWDED BEARISH TREND" -> "Volatile continuation with elevated short-squeeze risk"
            headline == "ACCUMULATION BREAKOUT" -> "Institutional accumulation driving upward price expansion"
            headline == "INSTITUTIONAL ACCUMULATION RANGE" -> "Stealth long capital positioning within rangebound auction"
            headline == "SQUEEZE-PRONE CONSOLIDATION" -> "Tight range consolidation with elevated leverage buildup"
            mechanicsBias == "BULLISH" -> "Constructive order flow favoring long expansion"
            mechanicsBias == "BEARISH" -> "Heavy selling pressure favoring downward continuation"
            else -> "Balanced order flow and positioning without clear directional edge"
        }

        val marketState = MarketStateSummary(
            headline = headline,
            trend = trend,
            participation = participation,
            inventory = inventory,
            crowding = crowding,
            riskLevel = riskLevel,
            expectedBehavior = expectedBehavior
        )

        // Record non-neutral consensus transitions to memory history list (deduplicated)
        if (consensus != "NEUTRAL") {
            val nowMs = System.currentTimeMillis()
            val latest = session.getConsensusLogList().lastOrNull()
            if (latest == null || latest.stateStr != consensus || (nowMs - latest.timestampMs) >= 60_000L) {
                session.addConsensusLog(
                    ConsensusLogEntry(
                        timestampMs = nowMs,
                        stateStr = consensus,
                        colorHex = consensusColor
                    )
                )
            }
        }

        val historyLogs = session.getConsensusLogList().reversed().map { entry ->
            val dateStr = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date(entry.timestampMs))
            "[$dateStr] ${entry.stateStr}"
        }

        val lastConsensusText = historyLogs.firstOrNull() ?: "NONE"

        val debugState = Card8DebugState(
            smpeScore = smpeScore,
            oiScore = oiScore,
            ofScore = ofScore,
            momentumScore = momentumScore,
            persistenceScore = persistenceScore,
            isSmpeOverride = isSmpeOverride,
            memoryHistorySize = session.getConsensusLogList().size
        )

        return Card8FlowConsensusState(
            consensusState = consensus,
            consensusColorHex = consensusColor,
            confidencePct = totalConfidence,
            confidenceLabel = confidenceLabel,
            mechanicsBias = mechanicsBias,
            tradeConviction = tradeConviction,
            intentState = intentKey,
            intentColorHex = intentHex,
            intentDescription = intentDesc,
            invVsFlowLabel = invVsFlowLabel,
            invVsFlowBias = invVsFlowBias,
            narrative = narrative,
            lastConsensusText = lastConsensusText,
            consensusHistoryLog = historyLogs,
            marketState = marketState,
            debugState = debugState
        )
    }
}
