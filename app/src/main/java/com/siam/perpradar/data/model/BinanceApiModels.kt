package com.siam.perpradar.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PremiumIndexResponse(
    val symbol: String = "",
    val markPrice: String = "0",
    val indexPrice: String = "0",
    val lastFundingRate: String = "0",
    val nextFundingTime: Long = 0L
) {
    val markPriceDouble: Double get() = markPrice.toDoubleOrNull() ?: 0.0
    val indexPriceDouble: Double get() = indexPrice.toDoubleOrNull() ?: 0.0
    val fundingRateDouble: Double get() = lastFundingRate.toDoubleOrNull() ?: 0.0
}

@Serializable
data class OpenInterestHistResponse(
    val symbol: String = "",
    val sumOpenInterest: String = "0",
    val sumOpenInterestValue: String = "0",
    val timestamp: Long = 0L
) {
    val oiContractsDouble: Double get() = sumOpenInterest.toDoubleOrNull() ?: 0.0
    val oiNotionalDouble: Double get() = sumOpenInterestValue.toDoubleOrNull() ?: 0.0
}

@Serializable
data class TakerLongShortRatioResponse(
    val buySellRatio: String = "1.0",
    val buyVol: String = "0",
    val sellVol: String = "0",
    val timestamp: Long = 0L
) {
    val buySellRatioDouble: Double get() = buySellRatio.toDoubleOrNull() ?: 1.0
    val buyVolDouble: Double get() = buyVol.toDoubleOrNull() ?: 0.0
    val sellVolDouble: Double get() = sellVol.toDoubleOrNull() ?: 0.0
}

@Serializable
data class GlobalLongShortRatioResponse(
    val longAccount: String = "0.5",
    val shortAccount: String = "0.5",
    val longShortRatio: String = "1.0",
    val timestamp: Long = 0L
) {
    val longAccountDouble: Double get() = longAccount.toDoubleOrNull() ?: 0.5
    val shortAccountDouble: Double get() = shortAccount.toDoubleOrNull() ?: 0.5
    val ratioDouble: Double get() = longShortRatio.toDoubleOrNull() ?: 1.0
}

@Serializable
data class TopTraderLongShortRatioResponse(
    val longAccount: String? = null,
    val shortAccount: String? = null,
    val longPosition: String? = null,
    val shortPosition: String? = null,
    val longShortRatio: String = "1.0",
    val timestamp: Long = 0L
) {
    val effectiveLong: Double
        get() = (longAccount ?: longPosition ?: "0.5").toDoubleOrNull() ?: 0.5
    val effectiveShort: Double
        get() = (shortAccount ?: shortPosition ?: "0.5").toDoubleOrNull() ?: 0.5
    val ratioDouble: Double
        get() = longShortRatio.toDoubleOrNull() ?: 1.0
}

data class KlineCandle(
    val openTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val closeTime: Long,
    val quoteVolume: Double,
    val trades: Long,
    val takerBuyBaseVolume: Double,
    val takerBuyQuoteVolume: Double
) {
    val takerSellBaseVolume: Double get() = (volume - takerBuyBaseVolume).coerceAtLeast(0.0)
    val volumeDelta: Double get() = takerBuyBaseVolume - takerSellBaseVolume
    val priceChangePct: Double get() = if (open > 0) ((close - open) / open) * 100.0 else 0.0
}

@Serializable
data class WsStreamEnvelope(
    val stream: String = "",
    val data: kotlinx.serialization.json.JsonObject? = null
)

@Serializable
data class WsKlineEvent(
    @SerialName("e") val eventType: String = "",
    @SerialName("E") val eventTime: Long = 0L,
    @SerialName("s") val symbol: String = "",
    @SerialName("k") val kline: WsKlineData? = null
)

@Serializable
data class WsKlineData(
    @SerialName("t") val startTime: Long = 0L,
    @SerialName("T") val endTime: Long = 0L,
    @SerialName("s") val symbol: String = "",
    @SerialName("i") val interval: String = "",
    @SerialName("o") val open: String = "0",
    @SerialName("c") val close: String = "0",
    @SerialName("h") val high: String = "0",
    @SerialName("l") val low: String = "0",
    @SerialName("v") val volume: String = "0",
    @SerialName("n") val trades: Long = 0L,
    @SerialName("x") val isClosed: Boolean = false,
    @SerialName("q") val quoteVolume: String = "0",
    @SerialName("V") val takerBuyBaseVolume: String = "0",
    @SerialName("Q") val takerBuyQuoteVolume: String = "0"
) {
    fun toKlineCandle(): KlineCandle {
        val openD = open.toDoubleOrNull() ?: 0.0
        val highD = high.toDoubleOrNull() ?: 0.0
        val lowD = low.toDoubleOrNull() ?: 0.0
        val closeD = close.toDoubleOrNull() ?: 0.0
        val volD = volume.toDoubleOrNull() ?: 0.0
        val quoteVolD = quoteVolume.toDoubleOrNull() ?: 0.0
        val takerBuyD = takerBuyBaseVolume.toDoubleOrNull() ?: 0.0
        val takerBuyQuoteD = takerBuyQuoteVolume.toDoubleOrNull() ?: 0.0
        return KlineCandle(
            openTime = startTime,
            open = openD,
            high = highD,
            low = lowD,
            close = closeD,
            volume = volD,
            closeTime = endTime,
            quoteVolume = quoteVolD,
            trades = trades,
            takerBuyBaseVolume = takerBuyD,
            takerBuyQuoteVolume = takerBuyQuoteD
        )
    }
}

@Serializable
data class WsTradeEvent(
    @SerialName("e") val eventType: String = "",
    @SerialName("E") val eventTime: Long = 0L,
    @SerialName("s") val symbol: String = "",
    @SerialName("a") val aggTradeId: Long = 0L,
    @SerialName("t") val tradeId: Long = 0L,
    @SerialName("p") val price: String = "0",
    @SerialName("q") val quantity: String = "0",
    @SerialName("b") val buyerOrderId: Long = 0L,
    @SerialName("T") val tradeTime: Long = 0L,
    @SerialName("m") val isBuyerMaker: Boolean = false
) {
    val priceDouble: Double get() = price.toDoubleOrNull() ?: 0.0
    val quantityDouble: Double get() = quantity.toDoubleOrNull() ?: 0.0
}
