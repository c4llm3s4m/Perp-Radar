package com.siam.perpradar.data.structure

import com.siam.perpradar.data.model.*
import kotlin.math.abs

object MarketStructureAnalyzer {

    fun analyze(
        recentCandles: List<KlineCandle>,
        card1: Card1MultiTierState,
        card3: Card3SmpeState,
        card5: Card5FundingState,
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState,
        card9: Card9CvdState
    ): StructuralContextEnvelope {
        val campaign = analyzeCampaign(recentCandles, card3, card8)
        val crowding = analyzeCrowding(card1, card5, card6)
        val liquidity = analyzeLiquidity(card6, card7, card8)
        val absorption = analyzeAbsorption(recentCandles, card7, card9)

        // Composite structural score (-100 to +100)
        val campaignScoreWeighted = (campaign.campaignScore * 0.40).toInt()
        val crowdingScoreWeighted = (-crowding.crowdingScore * 0.30).toInt() // Reverse crowding risk
        val liquidityScoreWeighted = when (liquidity.state) {
            LiquidityState.SHORT_TRAP, LiquidityState.SWEEP_AND_RECLAIM, LiquidityState.SQUEEZE_SETUP -> 20
            LiquidityState.LONG_TRAP, LiquidityState.LIQUIDATION_CASCADE_RISK -> -20
            else -> 0
        }
        val absorptionScoreWeighted = when (absorption.state) {
            AbsorptionState.ABSORPTION_SUPPORT, AbsorptionState.SELLERS_ABSORBED -> 20
            AbsorptionState.ABSORPTION_RESISTANCE, AbsorptionState.BUYERS_ABSORBED -> -20
            else -> 0
        }

        val totalStructuralScore = (campaignScoreWeighted + crowdingScoreWeighted + liquidityScoreWeighted + absorptionScoreWeighted).coerceIn(-100, 100)

        // Size Multiplier (0.50 to 1.00)
        var sizeMult = 1.0
        if (absorption.state in setOf(AbsorptionState.BUYERS_ABSORBED, AbsorptionState.SELLERS_ABSORBED, AbsorptionState.EFFORT_RESULT_DIVERGENCE)) {
            sizeMult *= 0.80
        }
        if (campaign.campaignConfidence < 45) {
            sizeMult *= 0.85
        }
        if ((crowding.state in setOf(CrowdingState.LONG_CROWDING, CrowdingState.EXTREME_LONG_CROWDING) && campaign.state in setOf(CampaignState.DISTRIBUTION_CAMPAIGN, CampaignState.SMART_MONEY_SHORT_CAMPAIGN)) ||
            (crowding.state in setOf(CrowdingState.SHORT_CROWDING, CrowdingState.EXTREME_SHORT_CROWDING) && campaign.state in setOf(CampaignState.ACCUMULATION_CAMPAIGN, CampaignState.SMART_MONEY_LONG_CAMPAIGN))
        ) {
            sizeMult *= 0.75
        }

        val clampedSizeMult = sizeMult.coerceIn(0.50, 1.00)

        return StructuralContextEnvelope(
            campaign = campaign,
            crowding = crowding,
            liquidity = liquidity,
            absorption = absorption,
            structuralScore = totalStructuralScore,
            sizeMultiplier = clampedSizeMult
        )
    }

    private fun analyzeCampaign(
        candles: List<KlineCandle>,
        card3: Card3SmpeState,
        card8: Card8FlowConsensusState
    ): CampaignSnapshot {
        if (candles.isEmpty()) return CampaignSnapshot()

        val lastCandle = candles.last()
        val slope10 = if (candles.size >= 10) (lastCandle.close - candles[candles.size - 10].close) / candles[candles.size - 10].close * 100.0 else 0.0
        val slope20 = if (candles.size >= 20) (lastCandle.close - candles[candles.size - 20].close) / candles[candles.size - 20].close * 100.0 else 0.0
        val slope50 = if (candles.size >= 50) (lastCandle.close - candles[candles.size - 50].close) / candles[candles.size - 50].close * 100.0 else 0.0

        val blendedSlope = 0.25 * slope10 + 0.45 * slope20 + 0.30 * slope50
        val range20 = candles.takeLast(20).map { if (it.close > 0) (it.high - it.low) / it.close else 0.01 }.average()

        val (state, score) = when {
            card3.capitalRatio >= 1.60 && card3.regimeLabel == "SPONSORED_RALLY" ->
                CampaignState.SMART_MONEY_LONG_CAMPAIGN to 100
            card3.capitalRatio <= 0.60 && card3.regimeLabel in setOf("DISTRIBUTION", "ABANDONMENT") ->
                CampaignState.SMART_MONEY_SHORT_CAMPAIGN to -100
            card3.capitalRatio >= 1.35 && range20 < 0.012 && abs(slope50) < 1.5 ->
                CampaignState.ACCUMULATION_CAMPAIGN to 70
            card3.capitalRatio <= 0.74 && range20 < 0.012 && abs(slope50) < 1.5 ->
                CampaignState.DISTRIBUTION_CAMPAIGN to -70
            blendedSlope > 0.8 && card8.mechanicsBias == "BULLISH" ->
                CampaignState.MARKUP_EXPANSION to 60
            blendedSlope < -0.8 && card8.mechanicsBias == "BEARISH" ->
                CampaignState.MARKDOWN_EXPANSION to -60
            else ->
                CampaignState.NEUTRAL_AUCTION to 0
        }

        val conf = when {
            abs(score) >= 90 -> 90
            abs(score) >= 60 -> 75
            abs(score) >= 30 -> 60
            else -> 45
        }

        return CampaignSnapshot(
            state = state,
            campaignScore = score,
            campaignConfidence = conf
        )
    }

    private fun analyzeCrowding(
        card1: Card1MultiTierState,
        card5: Card5FundingState,
        card6: Card6OiFlowRegimeState
    ): CrowdingSnapshot {
        var score = 0

        if (card5.fundingRatePct >= 0.08) score += 30
        if (card5.markIndexBasisPct >= 0.10) score += 20
        if (card6.oiPercentile50 >= 80) score += 25
        if (card1.retailLsRatio >= 2.0) score += 25

        if (card5.fundingRatePct <= -0.08) score -= 30
        if (card5.markIndexBasisPct <= -0.10) score -= 20
        if (card6.oiPercentile50 <= 20) score -= 25
        if (card1.retailLsRatio <= 0.5) score -= 25

        val clampedScore = score.coerceIn(-100, 100)

        val state = when {
            clampedScore >= 60 -> CrowdingState.EXTREME_LONG_CROWDING
            clampedScore >= 25 -> CrowdingState.LONG_CROWDING
            clampedScore <= -60 -> CrowdingState.EXTREME_SHORT_CROWDING
            clampedScore <= -25 -> CrowdingState.SHORT_CROWDING
            else -> CrowdingState.NEUTRAL
        }

        return CrowdingSnapshot(
            state = state,
            crowdingScore = clampedScore
        )
    }

    private fun analyzeLiquidity(
        card6: Card6OiFlowRegimeState,
        card7: Card7OrderFlowRegimeState,
        card8: Card8FlowConsensusState
    ): LiquiditySnapshot {
        val state = when {
            card7.activeRegime == "SHORT TRAP" -> LiquidityState.SHORT_TRAP
            card7.activeRegime == "LONG TRAP" -> LiquidityState.LONG_TRAP
            card7.transitionSignal in setOf("SQUEEZE_IGNITION", "CASCADE_IGNITION") -> LiquidityState.STOP_HUNT
            card7.transitionSignal == "BREAKOUT_RELEASE" -> LiquidityState.SWEEP_AND_RECLAIM
            card6.activeRegime == "SHORT COVERING" || card8.intentState == "SHORT SQUEEZE" -> LiquidityState.SQUEEZE_SETUP
            card6.activeRegime == "LONG LIQUIDATIONS" || card8.intentState == "LONG LIQUIDATION" -> LiquidityState.LIQUIDATION_CASCADE_RISK
            else -> LiquidityState.NORMAL_AUCTION
        }

        val intensity = when (state) {
            LiquidityState.SHORT_TRAP, LiquidityState.LONG_TRAP -> 0.85
            LiquidityState.STOP_HUNT, LiquidityState.SWEEP_AND_RECLAIM -> 0.75
            LiquidityState.SQUEEZE_SETUP, LiquidityState.LIQUIDATION_CASCADE_RISK -> 0.65
            else -> 0.0
        }

        return LiquiditySnapshot(
            state = state,
            trapIntensity = intensity
        )
    }

    private fun analyzeAbsorption(
        candles: List<KlineCandle>,
        card7: Card7OrderFlowRegimeState,
        card9: Card9CvdState
    ): AbsorptionSnapshot {
        val lastCandle = candles.lastOrNull()
        val priceChangePct = lastCandle?.priceChangePct ?: 0.0

        val (state, intensity) = when {
            card9.isTrendingUp && card7.deltaPct > 0 && abs(priceChangePct) <= 0.08 ->
                AbsorptionState.BUYERS_ABSORBED to 0.80
            !card9.isTrendingUp && card7.deltaPct < 0 && abs(priceChangePct) <= 0.08 ->
                AbsorptionState.SELLERS_ABSORBED to 0.80
            card7.debugState.effortRatio >= 1.4 && abs(priceChangePct) < 0.10 ->
                AbsorptionState.EFFORT_RESULT_DIVERGENCE to 0.70
            card7.activeRegime == "ASK ABSORPTION" ->
                AbsorptionState.ABSORPTION_RESISTANCE to 0.75
            card7.activeRegime == "BID ABSORPTION" ->
                AbsorptionState.ABSORPTION_SUPPORT to 0.75
            else ->
                AbsorptionState.NO_ABSORPTION to 0.0
        }

        return AbsorptionSnapshot(
            state = state,
            absorptionIntensity = intensity
        )
    }
}
