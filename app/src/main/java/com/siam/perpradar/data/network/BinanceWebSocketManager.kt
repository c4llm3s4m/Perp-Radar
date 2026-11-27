package com.siam.perpradar.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.siam.perpradar.data.model.WsDebugTelemetry
import com.siam.perpradar.data.model.WsKlineEvent
import com.siam.perpradar.data.model.WsTradeEvent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

sealed class WsEvent {
    data class Trade(val symbol: String, val trade: WsTradeEvent) : WsEvent()
    data class Kline(val symbol: String, val interval: String, val kline: WsKlineEvent) : WsEvent()
    data class ConnectionStatus(val isConnected: Boolean, val text: String) : WsEvent()
}

class BinanceWebSocketManager(
    private val client: OkHttpClient = defaultClient
) {
    companion object {
        val defaultClient = OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS) // infinite timeout for ws
            .pingInterval(15, TimeUnit.SECONDS)
            .build()

        private const val WS_URL = "wss://fstream.binance.com/market/stream"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }

    private var webSocket: WebSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val reqIdCounter = AtomicInteger(1)
    private var reconnectJob: Job? = null

    private val activeStreams = ConcurrentHashMap.newKeySet<String>()
    private var currentSymbols = listOf<String>()
    private var currentTimeframe = "5m"

    val totalAggTradesReceived = AtomicLong(0L)
    val totalKlinesReceived = AtomicLong(0L)
    val droppedFrameCount = AtomicLong(0L)
    @Volatile var lastTickMs: Long = 0L

    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 4096)
    val events: SharedFlow<WsEvent> = _events.asSharedFlow()

    private val _telemetry = MutableStateFlow(WsDebugTelemetry())
    val telemetry: StateFlow<WsDebugTelemetry> = _telemetry.asStateFlow()

    @Volatile var isConnected: Boolean = false
        private set

    fun getActiveStreams(): List<String> = activeStreams.toList()

    private fun logEvent(eventMsg: String) {
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = "[$timeStr] $eventMsg"
        _telemetry.update { current ->
            val updated = (current.recentEvents + line).takeLast(6)
            current.copy(recentEvents = updated)
        }
    }

    fun updateNetworkTransport(context: Context) {
        val transport = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val activeNet = cm?.activeNetwork
            val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
            when {
                caps == null -> "NONE / NO_INTERNET"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
                else -> "OTHER"
            }
        }.getOrElse { "UNKNOWN" }
        _telemetry.update { it.copy(activeNetworkTransport = transport) }
    }

    fun connect(context: Context? = null) {
        reconnectJob?.cancel()
        if (webSocket != null) return

        val nowMs = System.currentTimeMillis()
        var transport = _telemetry.value.activeNetworkTransport
        if (context != null) {
            transport = runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val activeNet = cm?.activeNetwork
                val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
                when {
                    caps == null -> "NONE / NO_INTERNET"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
                    else -> "OTHER"
                }
            }.getOrElse { "UNKNOWN" }
        }

        val newAttempt = _telemetry.value.attemptCount + 1
        _telemetry.update {
            it.copy(
                lifecycleState = "CONNECTING",
                attemptCount = newAttempt,
                connectStartedAtMs = nowMs,
                activeNetworkTransport = transport
            )
        }
        logEvent("CONNECTING (attempt #$newAttempt, $transport)")

        val request = Request.Builder().url(WS_URL).build()
        webSocket = client.newWebSocket(request, createWebSocketListener())
    }

    fun updateSubscriptions(symbols: List<String>, timeframe: String) {
        val normalizedSymbols = symbols.map { it.lowercase() }
        currentSymbols = normalizedSymbols
        currentTimeframe = timeframe.lowercase()

        val desiredStreams = mutableSetOf<String>()
        normalizedSymbols.forEach { sym ->
            desiredStreams.add("${sym}@kline_${currentTimeframe}")
            desiredStreams.add("${sym}@aggTrade")
        }

        val toUnsubscribe = activeStreams.filter { it !in desiredStreams }
        val toSubscribe = desiredStreams.filter { it !in activeStreams }

        if (toUnsubscribe.isNotEmpty()) {
            sendPayload("UNSUBSCRIBE", toUnsubscribe)
            activeStreams.removeAll(toUnsubscribe.toSet())
        }

        if (toSubscribe.isNotEmpty()) {
            sendPayload("SUBSCRIBE", toSubscribe)
            activeStreams.addAll(toSubscribe)
        }

        _telemetry.update { it.copy(subscribedStreams = activeStreams.toList()) }
    }

    private fun sendPayload(method: String, streams: List<String>) {
        if (webSocket == null || streams.isEmpty()) return
        val id = reqIdCounter.getAndIncrement()
        val streamsJson = streams.joinToString(",") { "\"$it\"" }
        val payload = "{\"method\":\"$method\",\"params\":[$streamsJson],\"id\":$id}"
        webSocket?.send(payload)
    }

    private fun createWebSocketListener(): WebSocketListener {
        return object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                val nowMs = System.currentTimeMillis()
                _events.tryEmit(WsEvent.ConnectionStatus(true, "🟢 LIVE (Futures WS)"))

                val desiredStreams = mutableSetOf<String>()
                currentSymbols.forEach { sym ->
                    desiredStreams.add("${sym}@kline_${currentTimeframe}")
                    desiredStreams.add("${sym}@aggTrade")
                }

                _telemetry.update {
                    it.copy(
                        lifecycleState = if (desiredStreams.isNotEmpty()) "SUBSCRIBING" else "CONNECTED",
                        lastHttpCode = response.code,
                        lastConnectedAtMs = nowMs,
                        attemptCount = 0,
                        subscribedStreams = desiredStreams.toList()
                    )
                }
                logEvent("OPEN_HANDSHAKE (HTTP ${response.code}) -> ${desiredStreams.size} streams")

                if (desiredStreams.isNotEmpty()) {
                    activeStreams.clear()
                    activeStreams.addAll(desiredStreams)
                    sendPayload("SUBSCRIBE", activeStreams.toList())
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch {
                    parseAndDispatchMessage(text)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                _telemetry.update {
                    it.copy(
                        lifecycleState = "CLOSING",
                        lastCloseCode = code,
                        lastCloseReason = reason
                    )
                }
                logEvent("CLOSING ($code: $reason)")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                _events.tryEmit(WsEvent.ConnectionStatus(false, "🔴 CLOSED"))
                _telemetry.update {
                    it.copy(
                        lifecycleState = "RECONNECT_BACKOFF",
                        lastCloseCode = code,
                        lastCloseReason = reason
                    )
                }
                logEvent("CLOSED ($code: $reason) -> retry in 3s")
                reconnectLater()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                val reasonStr = "${t.javaClass.simpleName}: ${t.message ?: ""}"
                Log.e("PR_INGEST", "WS failure: ${t.message}", t)
                _events.tryEmit(WsEvent.ConnectionStatus(false, "🔴 WS ERR: ${t.javaClass.simpleName}"))

                _telemetry.update {
                    it.copy(
                        lifecycleState = "RECONNECT_BACKOFF",
                        lastFailureReason = reasonStr,
                        lastHttpCode = response?.code
                    )
                }
                logEvent("FAILURE ($reasonStr) -> retry in 3s")
                reconnectLater()
            }
        }
    }

    private fun parseAndDispatchMessage(text: String) {
        if (text.contains("\"result\":null") || (text.contains("\"result\":") && text.contains("\"id\":"))) {
            try {
                val root = json.parseToJsonElement(text).jsonObject
                val ackId = root["id"]?.jsonPrimitive?.content?.toLongOrNull()
                if (ackId != null) {
                    _telemetry.update {
                        it.copy(
                            lifecycleState = "CONNECTED",
                            lastAckId = ackId
                        )
                    }
                    logEvent("CONNECTED (Binance ACK ID #$ackId)")
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return
        }
        try {
            val root = json.parseToJsonElement(text).jsonObject
            val streamName = root["stream"]?.jsonPrimitive?.content ?: ""
            val dataObj = root["data"]?.jsonObject ?: root

            val eventType = dataObj["e"]?.jsonPrimitive?.content ?: ""

            if (streamName.contains("@aggTrade") || streamName.contains("@trade") || eventType == "aggTrade" || eventType == "trade") {
                val tradeEvent = json.decodeFromJsonElement(WsTradeEvent.serializer(), dataObj)
                val sym = tradeEvent.symbol.uppercase()
                totalAggTradesReceived.incrementAndGet()
                lastTickMs = System.currentTimeMillis()
                _events.tryEmit(WsEvent.Trade(sym, tradeEvent))
            } else if (streamName.contains("@kline_") || eventType == "kline") {
                val klineEvent = json.decodeFromJsonElement(WsKlineEvent.serializer(), dataObj)
                val sym = klineEvent.symbol.uppercase()
                val interval = klineEvent.kline?.interval ?: currentTimeframe
                totalKlinesReceived.incrementAndGet()
                lastTickMs = System.currentTimeMillis()
                _events.tryEmit(WsEvent.Kline(sym, interval, klineEvent))
            } else {
                Log.w("PR_INGEST", "Unhandled WS frame: $text")
            }
        } catch (e: Exception) {
            droppedFrameCount.incrementAndGet()
            Log.w("PR_INGEST", "Failed to parse WS frame: ${e.message} | Payload: $text", e)
        }
    }

    private fun reconnectLater() {
        val oldWs = this.webSocket
        this.webSocket = null
        runCatching { oldWs?.close(1000, "Reconnecting") }

        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(3000)
            if (webSocket == null) {
                connect()
            }
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        webSocket?.close(1000, "App closed")
        webSocket = null
        isConnected = false
        activeStreams.clear()
        _telemetry.update { it.copy(lifecycleState = "IDLE") }
        logEvent("DISCONNECTED")
    }
}
