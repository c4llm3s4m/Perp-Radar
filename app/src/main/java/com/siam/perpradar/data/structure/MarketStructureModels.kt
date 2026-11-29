package com.siam.perpradar.data.structure

import kotlinx.serialization.Serializable

enum class CampaignState {
    SMART_MONEY_LONG_CAMPAIGN,
    ACCUMULATION_CAMPAIGN,
    MARKUP_EXPANSION,
    NEUTRAL_AUCTION,
    DISTRIBUTION_CAMPAIGN,
    MARKDOWN_EXPANSION,
    SMART_MONEY_SHORT_CAMPAIGN
}

enum class CrowdingState {
    EXTREME_LONG_CROWDING,
    LONG_CROWDING,
    NEUTRAL,
    SHORT_CROWDING,
    EXTREME_SHORT_CROWDING
}

enum class LiquidityState {
    LONG_TRAP,
    SHORT_TRAP,
    STOP_HUNT,
    SWEEP_AND_RECLAIM,
    SQUEEZE_SETUP,
    LIQUIDATION_CASCADE_RISK,
    NORMAL_AUCTION
}

enum class AbsorptionState {
    ABSORPTION_SUPPORT,
    ABSORPTION_RESISTANCE,
    BUYERS_ABSORBED,
    SELLERS_ABSORBED,
    EFFORT_RESULT_DIVERGENCE,
    NO_ABSORPTION
}

data class CampaignSnapshot(
    val state: CampaignState = CampaignState.NEUTRAL_AUCTION,
    val campaignScore: Int = 0,
    val campaignConfidence: Int = 50
)

data class CrowdingSnapshot(
    val state: CrowdingState = CrowdingState.NEUTRAL,
    val crowdingScore: Int = 0 // -100 to +100
)

data class LiquiditySnapshot(
    val state: LiquidityState = LiquidityState.NORMAL_AUCTION,
    val trapIntensity: Double = 0.0
)

data class AbsorptionSnapshot(
    val state: AbsorptionState = AbsorptionState.NO_ABSORPTION,
    val absorptionIntensity: Double = 0.0
)

data class StructuralContextEnvelope(
    val campaign: CampaignSnapshot = CampaignSnapshot(),
    val crowding: CrowdingSnapshot = CrowdingSnapshot(),
    val liquidity: LiquiditySnapshot = LiquiditySnapshot(),
    val absorption: AbsorptionSnapshot = AbsorptionSnapshot(),
    val structuralScore: Int = 0, // -100 to +100
    val sizeMultiplier: Double = 1.0 // 0.5 to 1.0
) {
    fun evaluateEntryFilter(direction: String): Boolean {
        if (direction == "LONG") {
            if (crowding.state == CrowdingState.EXTREME_LONG_CROWDING ||
                campaign.state in setOf(CampaignState.SMART_MONEY_SHORT_CAMPAIGN, CampaignState.DISTRIBUTION_CAMPAIGN)
            ) return false
        } else if (direction == "SHORT") {
            if (crowding.state == CrowdingState.EXTREME_SHORT_CROWDING ||
                campaign.state in setOf(CampaignState.SMART_MONEY_LONG_CAMPAIGN, CampaignState.ACCUMULATION_CAMPAIGN)
            ) return false
        }
        return true
    }
}
