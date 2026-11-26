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
        val inventoryIncreasing = smpeState.longCapitalDeltaPct > 0
        val inventoryDecreasing = smpeState.longCapitalDeltaPct < 0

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

        val (intentKey, intentHex, intentDesc) = when {
            (ofRegime == "THIN-ASK DRIFT" || ofRegime == "EXPANSIVE BUYING") && oiRegime == "SHORT COVERING" ->
                Triple("SHORT SQUEEZE", "#22C55E", "Shorts covering into low overhead resistance")
            (ofRegime == "THIN-BID DROP" || ofRegime == "EXPANSIVE SELLING") && oiRegime == "LONG LIQUIDATIONS" ->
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

        // 3. Consensus Synthesis
        val isSmpeOverride = smpeState.regimeLabel == "SPONSORED_RALLY" &&
                (oiRegime == "NEW LONGS" || oiRegime == "SHORT COVERING") &&
                (ofRegime == "EXPANSIVE SELLING" || flowSelling) &&
                abs(ofState.deltaPct) < 25.0

        val (consensus, consensusColor) = when {
            isSmpeOverride -> "SMART MONEY DOMINANCE" to "#10B981"
            ofRegime == "BID ABSORPTION" && oiRegime == "NEW SHORTS" -> "BULLISH ABSORPTION TRAP" to "#00C853"
            ofRegime == "ASK ABSORPTION" && (oiRegime == "NEW LONGS" || smpeState.regimeLabel == "DISTRIBUTION") -> "BEARISH DISTRIBUTION WALL" to "#FF9100"
            oiRegime == "NEW LONGS" && flowBuying -> "STRONG BULLISH CONTINUATION" to "#10B981"
            oiRegime == "NEW SHORTS" && flowSelling -> "STRONG BEARISH CONTINUATION" to "#EF4444"
            oiRegime == "NEW SHORTS" && flowBuying -> "SHORT TRAP" to "#F59E0B"
            oiRegime == "NEW LONGS" && flowSelling -> "LONG TRAP" to "#F97316"
            oiRegime == "LONG LIQUIDATIONS" && flowSelling -> "LONG LIQUIDATION CASCADE" to "#EF4444"
            oiRegime == "LONG LIQUIDATIONS" && flowBuying -> "CAPITULATION REVERSAL" to "#EAB308"
            oiRegime == "SHORT COVERING" && flowBuying -> "SHORT SQUEEZE" to "#22C55E"
            oiRegime == "NEW LONGS" && ofRegime == "BALANCED FLOW" && ofState.priceDeltaPct < 0 -> "DISTRIBUTION" to "#F97316"
            oiRegime == "NEW SHORTS" && ofRegime == "BALANCED FLOW" && ofState.priceDeltaPct > 0 -> "ACCUMULATION" to "#3B82F6"
            else -> "NEUTRAL" to "#9CA3AF"
        }

        // 4. Mechanics Bias Mapping
        val mechanicsBias = when {
            intentKey in listOf("SHORT SQUEEZE", "BEAR TRAP FORMING", "INITIATIVE BUYING") ||
                    consensus in listOf("STRONG BULLISH CONTINUATION", "SHORT SQUEEZE", "CAPITULATION REVERSAL", "SHORT TRAP", "BULLISH ABSORPTION TRAP", "ACCUMULATION", "SMART MONEY DOMINANCE") ||
                    flowBuying -> "BULLISH"
            intentKey in listOf("LONG LIQUIDATION", "BULL TRAP FORMING", "INITIATIVE SHORTING") ||
                    consensus in listOf("STRONG BEARISH CONTINUATION", "LONG LIQUIDATION CASCADE", "LONG TRAP", "BEARISH DISTRIBUTION WALL", "DISTRIBUTION") ||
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
            oiRegime in listOf("SHORT COVERING", "LONG LIQUIDATIONS") -> 12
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

        val narrative = "System synthesis indicates $consensus with $mechanicsBias mechanics bias ($totalConfidence% $confidenceLabel confidence)."

        // Record non-neutral consensus transitions to memory history list
        if (consensus != "NEUTRAL") {
            session.addConsensusLog(
                ConsensusLogEntry(
                    timestampMs = System.currentTimeMillis(),
                    stateStr = consensus,
                    colorHex = consensusColor
                )
            )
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
            debugState = debugState
        )
    }
}
