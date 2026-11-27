package com.siam.perpradar.data.model

data class Card1MultiTierState(
    val smartMoneySentiment: String = "NEUTRAL",
    val smartMoneySentimentColor: String = "#9CA3AF",
    val retailLsRatio: Double = 1.0,
    val retailClassification: String = "NEUTRAL",
    val whaleAccountRatio: Double = 1.0,
    val whaleAccountClassification: String = "NEUTRAL",
    val whalePositionRatio: Double = 1.0,
    val whalePositionClassification: String = "NEUTRAL",
    val consistencyNote: String = ""
)

data class Card2PositioningRatioState(
    val smartMoneySentiment: String = "NEUTRAL",
    val smartMoneySentimentColor: String = "#9CA3AF",
    val buyVol: Double = 0.0,
    val sellVol: Double = 0.0,
    val buyPct: Double = 50.0,
    val sellPct: Double = 50.0,
    val buySellRatio: Double = 1.0,
    val globalLsRatio: Double = 1.0,
    val retailLongPct: Double = 50.0,
    val retailShortPct: Double = 50.0
)

data class Card3SmpeState(
    val dominanceLabel: String = "BALANCED",
    val dominanceColorHex: String = "#9CA3AF",
    val regimeLabel: String = "NEUTRAL",
    val regimeColorHex: String = "#9CA3AF",
    val longCapital: Double = 0.0,
    val shortCapital: Double = 0.0,
    val netInventory: Double = 0.0,
    val capitalRatio: Double = 1.0,
    val longCapitalDeltaPct: Double = 0.0,
    val shortCapitalDeltaPct: Double = 0.0,
    val inventoryMomentum: Double = 0.0,
    val positioningSpread: Double = 0.0,
    val longPositionPct: Double = 50.0,
    val shortPositionPct: Double = 50.0,
    val smpePriceDeltaPct: Double = 0.0
)

data class Card4OpenInterestState(
    val totalOiContracts: Double = 0.0,
    val totalOiNotional: Double = 0.0,
    val oiSparklinePoints: List<Double> = emptyList()
)

data class Card5FundingState(
    val fundingRatePct: Double = 0.0,
    val annualizedFundingPct: Double = 0.0,
    val markPrice: Double = 0.0,
    val indexPrice: Double = 0.0,
    val markIndexBasis: Double = 0.0,
    val markIndexBasisPct: Double = 0.0,
    val crowdingStatus: String = "NEUTRAL FUNDING",
    val nextFundingTimeMs: Long = 0L,
    val countdownText: String = "--h --m --s"
)

data class Card6DebugState(
    val anchorAgeMs: Long = 0L,
    val priceDeltaPct: Double = 0.0,
    val priceThresholdPct: Double = 0.15,
    val oiDeltaPct: Double = 0.0,
    val oiThresholdPct: Double = 0.25,
    val snapshotBufferSize: Int = 0
)

data class ExitClassificationState(
    val isApplicable: Boolean = false,
    val classification: String = "NONE",
    val confidencePct: Int = 0,
    val violenceScore: Int = 0,
    val colorHex: String = "#9CA3AF",
    val narrative: String = "",
    val scoreBreakdown: List<String> = emptyList(),
    val supportingConditions: List<String> = emptyList()
)

data class Card6OiFlowRegimeState(
    val activeRegime: String = "NEUTRAL",
    val regimeColorHex: String = "#9CA3AF",
    val description: String = "Insufficient data or below noise thresholds",
    val strengthLevel: String = "LOW",
    val cvdConfirmation: String = "NEUTRAL",
    val windowPriceDeltaPct: Double = 0.0,
    val oiDeltaContracts: Double = 0.0,
    val oiDeltaPercent: Double = 0.0,
    val leverageEnvironment: String = "NORMAL",
    val leverageScore: Int = 25,
    val oiPercentile50: Double = 50.0,
    val leverageColorHex: String = "#9CA3AF",
    val exitClassification: ExitClassificationState = ExitClassificationState(),
    val debugState: Card6DebugState = Card6DebugState()
)

data class Card7DebugState(
    val absMax: Double = 0.07,
    val vacMin: Double = 0.45,
    val trigger: Double = 14.0,
    val scaleFactor: Double = 2.2,
    val effortRatio: Double = 1.0,
    val avg20Vol: Double = 0.0,
    val flowEfficiency: Double = 0.0,
    val directionalEfficiency: Double = 0.0,
    val effSlope: Double = 0.0,
    val volSlope: Double = 0.0,
    val persistenceCount: Int = 1,
    val tradeBufferSize: Int = 0
)

data class Card7OrderFlowRegimeState(
    val activeRegime: String = "BALANCED FLOW",
    val regimeColorHex: String = "#9CA3AF",
    val regimeComment: String = "Balanced two-way auction with no dominant taker aggression or structural absorption",
    val effortVsResult: String = "NORMAL EFFORT / AUCTION",
    val flowEfficiencyLabel: String = "NORMAL_AUCTION",
    val directionalEfficiency: Double = 0.0,
    val directionalEfficiencyBias: String = "NEUTRAL",
    val persistenceLabel: String = "INITIAL (1w)",
    val momentumLabel: String = "STABLE →",
    val defenseState: String = "NONE",
    val transitionSignal: String = "NONE",
    val transitionDesc: String = "NONE",
    val buyVolume: Double = 0.0,
    val sellVolume: Double = 0.0,
    val netDelta: Double = 0.0,
    val deltaPct: Double = 0.0,
    val priceDeltaPct: Double = 0.0,
    val debugState: Card7DebugState = Card7DebugState()
)

data class Card8DebugState(
    val smpeScore: Int = 15,
    val oiScore: Int = 10,
    val ofScore: Int = 10,
    val momentumScore: Int = 8,
    val persistenceScore: Int = 2,
    val isSmpeOverride: Boolean = false,
    val memoryHistorySize: Int = 0
)

data class MarketStateSummary(
    val headline: String = "BALANCED AUCTION",
    val trend: String = "Rangebound",
    val participation: String = "Steady",
    val inventory: String = "Steady",
    val crowding: String = "Balanced",
    val riskLevel: String = "MODERATE",
    val expectedBehavior: String = "Order flow and positioning indicators are in neutral alignment."
)

data class Card8FlowConsensusState(
    val consensusState: String = "NEUTRAL",
    val consensusColorHex: String = "#9CA3AF",
    val confidencePct: Int = 50,
    val confidenceLabel: String = "MEDIUM",
    val mechanicsBias: String = "NEUTRAL",
    val tradeConviction: String = "MEDIUM",
    val intentState: String = "NEUTRAL AUCTION",
    val intentColorHex: String = "#9CA3AF",
    val intentDescription: String = "Balanced order flow without institutional commitment.",
    val invVsFlowLabel: String = "ALIGNED / BALANCED",
    val invVsFlowBias: String = "NEUTRAL",
    val narrative: String = "Order flow and positioning indicators are in neutral alignment.",
    val lastConsensusText: String = "NONE",
    val consensusHistoryLog: List<String> = emptyList(),
    val marketState: MarketStateSummary = MarketStateSummary(),
    val debugState: Card8DebugState = Card8DebugState()
)

data class Card9CvdState(
    val cvdPoints: List<Double> = emptyList(),
    val latestCvd: Double = 0.0,
    val isTrendingUp: Boolean = true
)

data class WsDebugTelemetry(
    val lifecycleState: String = "IDLE", // IDLE, CONNECTING, OPEN_HANDSHAKE, SUBSCRIBING, CONNECTED, CLOSING, RECONNECT_BACKOFF, FAILED
    val endpointUrl: String = "wss://fstream.binance.com/market/stream",
    val activeNetworkTransport: String = "NONE / NO_INTERNET", // WIFI, CELLULAR, VPN, ETHERNET, NONE / NO_INTERNET
    val attemptCount: Int = 0,
    val connectStartedAtMs: Long = 0L,
    val lastConnectedAtMs: Long = 0L,
    val lastFailureReason: String = "NONE",
    val lastHttpCode: Int? = null,
    val lastCloseCode: Int? = null,
    val lastCloseReason: String = "NONE",
    val subscribedStreams: List<String> = emptyList(),
    val lastAckId: Long? = null,
    val recentEvents: List<String> = emptyList()
)
