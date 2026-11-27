package com.siam.perpradar.data.network

import android.util.Log
import com.siam.perpradar.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class BinanceDataFetcher(private val client: OkHttpClient = defaultClient) {

    companion object {
        val defaultClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()

        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        private const val FAPI_BASE = "https://fapi.binance.com"
        private const val SPOT_BASE = "https://api.binance.com"
    }

    suspend fun fetchPremiumIndex(symbol: String): PremiumIndexResponse? = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        try {
            val url = "$FAPI_BASE/fapi/v1/premiumIndex?symbol=$cleanSym"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return@withContext null
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $cleanSym at $url: $bodyStr")
                    return@withContext null
                }
                json.decodeFromString<PremiumIndexResponse>(bodyStr)
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching premium index for $cleanSym", e)
            null
        }
    }

    suspend fun fetchLiveOpenInterest(symbol: String): Double? = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        try {
            val url = "$FAPI_BASE/fapi/v1/openInterest?symbol=$cleanSym"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return@withContext null
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $cleanSym at $url: $bodyStr")
                    return@withContext null
                }
                val rootObj = json.parseToJsonElement(bodyStr).jsonObject
                rootObj["openInterest"]?.jsonPrimitive?.content?.toDoubleOrNull()
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching live open interest for $cleanSym", e)
            null
        }
    }

    suspend fun fetchOpenInterestHist(symbol: String, period: String = "5m", limit: Int = 50): List<OpenInterestHistResponse> = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        try {
            val url = "$FAPI_BASE/futures/data/openInterestHist?symbol=$cleanSym&period=$period&limit=$limit"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return@withContext emptyList()
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $cleanSym at $url: $bodyStr")
                    return@withContext emptyList()
                }
                json.decodeFromString<List<OpenInterestHistResponse>>(bodyStr)
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching open interest hist for $cleanSym", e)
            emptyList()
        }
    }

    suspend fun fetchTakerLongShortRatio(symbol: String, period: String = "5m", limit: Int = 50): List<TakerLongShortRatioResponse> = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        try {
            val url = "$FAPI_BASE/futures/data/takerlongshortRatio?symbol=$cleanSym&period=$period&limit=$limit"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return@withContext emptyList()
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $cleanSym at $url: $bodyStr")
                    return@withContext emptyList()
                }
                json.decodeFromString<List<TakerLongShortRatioResponse>>(bodyStr)
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching taker long short ratio for $cleanSym", e)
            emptyList()
        }
    }

    suspend fun fetchGlobalLongShortAccountRatio(symbol: String, period: String = "5m", limit: Int = 50): List<GlobalLongShortRatioResponse> = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        try {
            val url = "$FAPI_BASE/futures/data/globalLongShortAccountRatio?symbol=$cleanSym&period=$period&limit=$limit"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return@withContext emptyList()
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $cleanSym at $url: $bodyStr")
                    return@withContext emptyList()
                }
                json.decodeFromString<List<GlobalLongShortRatioResponse>>(bodyStr)
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching global long short account ratio for $cleanSym", e)
            emptyList()
        }
    }

    suspend fun fetchTopTraderAccountRatio(symbol: String, period: String = "5m", limit: Int = 50): List<TopTraderLongShortRatioResponse> = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        try {
            val url = "$FAPI_BASE/futures/data/topLongShortAccountRatio?symbol=$cleanSym&period=$period&limit=$limit"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return@withContext emptyList()
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $cleanSym at $url: $bodyStr")
                    return@withContext emptyList()
                }
                json.decodeFromString<List<TopTraderLongShortRatioResponse>>(bodyStr)
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching top trader account ratio for $cleanSym", e)
            emptyList()
        }
    }

    suspend fun fetchTopTraderPositionRatio(symbol: String, period: String = "5m", limit: Int = 50): List<TopTraderLongShortRatioResponse> = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        try {
            val url = "$FAPI_BASE/futures/data/topLongShortPositionRatio?symbol=$cleanSym&period=$period&limit=$limit"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return@withContext emptyList()
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $cleanSym at $url: $bodyStr")
                    return@withContext emptyList()
                }
                json.decodeFromString<List<TopTraderLongShortRatioResponse>>(bodyStr)
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching top trader position ratio for $cleanSym", e)
            emptyList()
        }
    }

    suspend fun fetchKlines(symbol: String, interval: String = "5m", limit: Int = 50): List<KlineCandle> = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        val futuresResult = fetchKlinesFromUrl("$FAPI_BASE/fapi/v1/klines?symbol=$cleanSym&interval=$interval&limit=$limit", cleanSym)
        if (futuresResult.isNotEmpty()) {
            futuresResult
        } else {
            // Spot Fallback
            fetchKlinesFromUrl("$SPOT_BASE/api/v3/klines?symbol=$cleanSym&interval=$interval&limit=$limit", cleanSym)
        }
    }

    private fun fetchKlinesFromUrl(url: String, symbol: String): List<KlineCandle> {
        try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: return emptyList()
                if (!resp.isSuccessful) {
                    Log.e("BinanceDataFetcher", "REST HTTP ${resp.code} for $symbol at $url: $bodyStr")
                    return emptyList()
                }
                val rootArray = json.parseToJsonElement(bodyStr).jsonArray
                return rootArray.mapNotNull { elem ->
                    try {
                        val arr = elem.jsonArray
                        KlineCandle(
                            openTime = arr[0].jsonPrimitive.content.toLong(),
                            open = arr[1].jsonPrimitive.content.toDouble(),
                            high = arr[2].jsonPrimitive.content.toDouble(),
                            low = arr[3].jsonPrimitive.content.toDouble(),
                            close = arr[4].jsonPrimitive.content.toDouble(),
                            volume = arr[5].jsonPrimitive.content.toDouble(),
                            closeTime = arr[6].jsonPrimitive.content.toLong(),
                            quoteVolume = arr[7].jsonPrimitive.content.toDouble(),
                            trades = arr[8].jsonPrimitive.content.toLong(),
                            takerBuyBaseVolume = arr[9].jsonPrimitive.content.toDouble(),
                            takerBuyQuoteVolume = arr[10].jsonPrimitive.content.toDouble()
                        )
                    } catch (e: Exception) {
                        null
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("BinanceDataFetcher", "Exception fetching klines for $symbol at $url", e)
            return emptyList()
        }
    }
}
