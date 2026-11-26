package com.siam.perpradar.data.model

data class FlowSnapshot(
    val timestampMs: Long,
    val price: Double,
    val openInterest: Double,
    val cumulativeVolumeDelta: Double = 0.0
)

data class TradeSnapshot(
    val timestampMs: Long,
    val price: Double,
    val quantity: Double,
    val isBuyerMaker: Boolean
)

data class SmartMoneySnapshot(
    val timestampMs: Long,
    val longPositionPct: Double,
    val shortPositionPct: Double,
    val price: Double,
    val totalNotionalOI: Double
)

data class OrderFlowSnapshot(
    val timestampMs: Long,
    val tf: String,
    val totalVol: Double,
    val buyVol: Double,
    val sellVol: Double,
    val netDelta: Double,
    val deltaPct: Double,
    val priceDeltaPct: Double,
    val effortRatio: Double,
    val flowEfficiency: Double,
    val directionalEfficiency: Double,
    val regimeStr: String,
    val regimeColorHex: String
)

data class ConsensusLogEntry(
    val timestampMs: Long,
    val stateStr: String,
    val colorHex: String
)
