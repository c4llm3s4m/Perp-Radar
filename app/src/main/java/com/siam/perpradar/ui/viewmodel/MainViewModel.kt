package com.siam.perpradar.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import java.text.SimpleDateFormat
import java.util.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.siam.perpradar.data.engine.*
import com.siam.perpradar.data.model.*
import com.siam.perpradar.data.network.BinanceDataFetcher
import com.siam.perpradar.data.network.BinanceWebSocketManager
import com.siam.perpradar.data.network.WsEvent
import com.siam.perpradar.data.pref.CardOrderPreferences
import com.siam.perpradar.exporter.TelemetryExporter
import com.siam.perpradar.service.TelemetryForegroundService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max

data class MainUiState(
    val watchlist: List<WatchlistItem> = emptyList(),
    val activeSymbol: String = "BTCUSDT",
    val activeTimeframe: String = "5m",
    val connectionMode: ConnectionMode = ConnectionMode.AUTO,
    val wsConnectionStatus: String = "🟡 CONNECTING...",
    val cardOrder: List<Int> = CardOrderPreferences.DEFAULT_CARD_ORDER,
    val hiddenCards: Set<Int> = emptySet(),
    val livePrice: Double = 0.0,
    val isBatteryExempt: Boolean = false,
    val card1State: Card1MultiTierState = Card1MultiTierState(),
    val card2State: Card2PositioningRatioState = Card2PositioningRatioState(),
    val card3State: Card3SmpeState = Card3SmpeState(),
    val card4State: Card4OpenInterestState = Card4OpenInterestState(),
    val card5State: Card5FundingState = Card5FundingState(),
    val card6State: Card6OiFlowRegimeState = Card6OiFlowRegimeState(),
    val card7State: Card7OrderFlowRegimeState = Card7OrderFlowRegimeState(),
    val card8State: Card8FlowConsensusState = Card8FlowConsensusState(),
    val card9State: Card9CvdState = Card9CvdState(),
    val card10State: Card10BotArenaState = Card10BotArenaState(),
    val aggTradeCount: Long = 0L,
    val klineCount: Long = 0L,
    val lastTickAgeMs: Long = 0L,
    val wsDebugTelemetry: WsDebugTelemetry = WsDebugTelemetry()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = CardOrderPreferences(application)
    private val fetcher = BinanceDataFetcher()
    private val wsManager = BinanceWebSocketManager()

    private val sessions = ConcurrentHashMap<String, SymbolSession>()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var throttledJob: Job? = null
    private var restPollingJob: Job? = null

    init {
        // Start Foreground Service
        try {
            TelemetryForegroundService.startService(application)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Load saved prefs
        val loadedWatchlist = prefs.getWatchlist()
        val loadedOrder = prefs.getCardOrder()
        val loadedHidden = prefs.getHiddenCards()
        val loadedMode = prefs.getConnectionMode()
        val initialSymbol = loadedWatchlist.firstOrNull()?.symbol ?: "BTCUSDT"

        _uiState.update {
            it.copy(
                watchlist = loadedWatchlist,
                activeSymbol = initialSymbol,
                cardOrder = loadedOrder,
                hiddenCards = loadedHidden,
                connectionMode = loadedMode,
                isBatteryExempt = checkBatteryExemption()
            )
        }

        // Initialize SymbolSessions for all watchlisted symbols
        loadedWatchlist.forEach { item ->
            sessions.getOrPut(item.symbol.uppercase()) { SymbolSession(item.symbol.uppercase()) }
        }

        // Initialize Paper Bot Arena Engine
        PaperBotArenaEngine.init(application)

        // Connect WebSocket and listen for events
        wsManager.connect(getApplication())
        wsManager.updateSubscriptions(loadedWatchlist.map { it.symbol }, _uiState.value.activeTimeframe)

        viewModelScope.launch {
            wsManager.telemetry.collect { wsTelem ->
                _uiState.update { it.copy(wsDebugTelemetry = wsTelem) }
            }
        }

        observeWebSocketEvents()
        startRestPollingLoop()
        startCountdownTimer()
        startDiagnosticLogger()
    }

    private val lastCommittedStartTime = ConcurrentHashMap<String, Long>()

    @Volatile private var pendingEmission = false
    @Volatile private var pendingPriceEmission = false
    private var fastPriceJob: Job? = null

    private fun scheduleFastPriceEmission(price: Double, aggCount: Long, klineCount: Long, lastTickAgeMs: Long) {
        pendingPriceEmission = true
        if (fastPriceJob?.isActive == true) return
        fastPriceJob = viewModelScope.launch(Dispatchers.Default) {
            while (pendingPriceEmission) {
                pendingPriceEmission = false
                _uiState.update {
                    it.copy(
                        livePrice = price,
                        aggTradeCount = aggCount,
                        klineCount = klineCount,
                        lastTickAgeMs = lastTickAgeMs
                    )
                }
                delay(100L)
            }
        }
    }

    private fun startDiagnosticLogger() {
        viewModelScope.launch(Dispatchers.IO) {
            var lastAggCount = 0L
            var lastKlineCount = 0L
            while (isActive) {
                delay(5000L)
                val currentAgg = wsManager.totalAggTradesReceived.get()
                val currentKline = wsManager.totalKlinesReceived.get()
                val aggRate = (currentAgg - lastAggCount) / 5.0
                val klineRate = (currentKline - lastKlineCount) / 5.0
                lastAggCount = currentAgg
                lastKlineCount = currentKline

                val activeSym = _uiState.value.activeSymbol.uppercase()
                val activeSession = sessions[activeSym]
                val lastTickAge = if (wsManager.lastTickMs > 0) (System.currentTimeMillis() - wsManager.lastTickMs).coerceAtLeast(0L) else 0L

                Log.d(
                    "PR_INGEST",
                    "WS Connected: ${wsManager.isConnected} | " +
                    "Streams: ${wsManager.getActiveStreams()} | " +
                    "aggTrades/sec: ${String.format(java.util.Locale.US, "%.1f", aggRate)} | " +
                    "klines/sec: ${String.format(java.util.Locale.US, "%.1f", klineRate)} | " +
                    "lastTickAgeMs: ${lastTickAge}ms | " +
                    "tradeSnapshotBuffer.size: ${activeSession?.getTradeSnapshotsInWindow(3600000L)?.size ?: 0} | " +
                    "livePrice: ${activeSession?.livePrice ?: 0.0}"
                )
            }
        }
    }

    private fun observeWebSocketEvents() {
        viewModelScope.launch(Dispatchers.IO) {
            wsManager.events.collect { event ->
                when (event) {
                    is WsEvent.ConnectionStatus -> {
                        _uiState.update { it.copy(wsConnectionStatus = event.text) }
                    }
                    is WsEvent.Trade -> {
                        val session = sessions.getOrPut(event.symbol.uppercase()) { SymbolSession(event.symbol.uppercase()) }
                        val trSnap = TradeSnapshot(
                            timestampMs = event.trade.tradeTime,
                            price = event.trade.priceDouble,
                            quantity = event.trade.quantityDouble,
                            isBuyerMaker = event.trade.isBuyerMaker
                        )
                        session.addTradeSnapshot(trSnap)
                        if (event.symbol.equals(_uiState.value.activeSymbol, ignoreCase = true)) {
                            val now = System.currentTimeMillis()
                            val age = if (wsManager.lastTickMs > 0) (now - wsManager.lastTickMs).coerceAtLeast(0L) else 0L
                            scheduleFastPriceEmission(session.livePrice, wsManager.totalAggTradesReceived.get(), wsManager.totalKlinesReceived.get(), age)
                        }
                        PaperBotArenaEngine.onTick(
                            symbol = event.symbol,
                            livePrice = session.livePrice,
                            fundingRatePct = (session.premiumIndex?.fundingRateDouble ?: 0.0) * 100.0,
                            nowMs = System.currentTimeMillis()
                        )
                        scheduleThrottledEmission()
                    }
                    is WsEvent.Kline -> {
                        val session = sessions.getOrPut(event.symbol.uppercase()) { SymbolSession(event.symbol.uppercase()) }
                        event.kline.kline?.let { kData ->
                            val candle = kData.toKlineCandle()
                            session.livePrice = candle.close
                            if (event.symbol.equals(_uiState.value.activeSymbol, ignoreCase = true)) {
                                val now = System.currentTimeMillis()
                                val age = if (wsManager.lastTickMs > 0) (now - wsManager.lastTickMs).coerceAtLeast(0L) else 0L
                                scheduleFastPriceEmission(session.livePrice, wsManager.totalAggTradesReceived.get(), wsManager.totalKlinesReceived.get(), age)
                            }

                            // Synchronize matching candle in session.klines
                            val currentKlines = session.klines.toMutableList()
                            if (currentKlines.isNotEmpty()) {
                                val idx = currentKlines.indexOfFirst { it.openTime == candle.openTime }
                                if (idx != -1) {
                                    currentKlines[idx] = candle
                                } else {
                                    currentKlines.add(candle)
                                    if (currentKlines.size > 50) {
                                        currentKlines.removeAt(0)
                                    }
                                }
                                session.klines = currentKlines
                            }

                            // Accumulate candle snapshot if valid OI is available
                            val oiVal = session.openInterestHist.lastOrNull()?.oiContractsDouble ?: 0.0
                            if (oiVal > 0.0) {
                                val currentCvd = (session.getSnapshotList().lastOrNull()?.cumulativeVolumeDelta ?: 0.0) + candle.volumeDelta
                                val flowSnap = FlowSnapshot(
                                    timestampMs = System.currentTimeMillis(),
                                    price = candle.close,
                                    openInterest = oiVal,
                                    cumulativeVolumeDelta = currentCvd
                                )
                                session.addFlowSnapshot(flowSnap)
                            }

                            PaperBotArenaEngine.onTick(
                                symbol = event.symbol,
                                livePrice = session.livePrice,
                                fundingRatePct = (session.premiumIndex?.fundingRateDouble ?: 0.0) * 100.0,
                                nowMs = System.currentTimeMillis()
                            )

                            // Deduplicated Closed Wyckoff Window Commit
                            if (kData.isClosed) {
                                val key = "${event.symbol.uppercase()}_${event.interval.lowercase()}"
                                if (lastCommittedStartTime[key] != kData.startTime) {
                                    lastCommittedStartTime[key] = kData.startTime

                                    val tfThresholds = OrderFlowWyckoffEngine.getThresholds(event.interval)
                                    val buyVol = candle.takerBuyBaseVolume
                                    val sellVol = candle.takerSellBaseVolume
                                    val totalVol = candle.volume
                                    val netDelta = candle.volumeDelta
                                    val deltaPct = if (totalVol > 0) (netDelta / totalVol) * 100.0 else 0.0
                                    val priceDeltaPct = candle.priceChangePct
                                    val normalizedPriceDelta = abs(priceDeltaPct) / tfThresholds.scaleFactor
                                    val flowEfficiency = normalizedPriceDelta / max(abs(deltaPct), 1.0)
                                    val deltaSign = if (netDelta >= 0) 1.0 else -1.0
                                    val directionalEfficiency = (priceDeltaPct * deltaSign) / (tfThresholds.scaleFactor * max(abs(deltaPct), 1.0))

                                    val (regime, color) = when {
                                        deltaPct >= tfThresholds.trigger && priceDeltaPct <= -tfThresholds.absMax -> "LONG TRAP" to "#FF5252"
                                        deltaPct <= -tfThresholds.trigger && priceDeltaPct >= tfThresholds.absMax -> "SHORT TRAP" to "#00C853"
                                        deltaPct >= tfThresholds.trigger && priceDeltaPct <= tfThresholds.absMax -> "ASK ABSORPTION" to "#FF9100"
                                        deltaPct <= -tfThresholds.trigger && priceDeltaPct >= -tfThresholds.absMax -> "BID ABSORPTION" to "#00E5FF"
                                        deltaPct >= tfThresholds.trigger && priceDeltaPct > tfThresholds.absMax -> "EXPANSIVE BUYING" to "#00C853"
                                        deltaPct <= -tfThresholds.trigger && priceDeltaPct < -tfThresholds.absMax -> "EXPANSIVE SELLING" to "#FF5252"
                                        abs(deltaPct) < tfThresholds.trigger && priceDeltaPct >= tfThresholds.vacMin -> "THIN-ASK DRIFT" to "#66BB6A"
                                        abs(deltaPct) < tfThresholds.trigger && priceDeltaPct <= -tfThresholds.vacMin -> "THIN-BID DROP" to "#EF5350"
                                        else -> "BALANCED FLOW" to "#9CA3AF"
                                    }

                                    val volHist = session.getVolumeHistory()
                                    val avg20Vol = if (volHist.isNotEmpty()) volHist.average() else max(totalVol, 1.0)
                                    val effortRatio = if (avg20Vol > 0) totalVol / avg20Vol else 1.0

                                    val ofSnap = OrderFlowSnapshot(
                                        timestampMs = System.currentTimeMillis(),
                                        tf = event.interval,
                                        totalVol = totalVol,
                                        buyVol = buyVol,
                                        sellVol = sellVol,
                                        netDelta = netDelta,
                                        deltaPct = deltaPct,
                                        priceDeltaPct = priceDeltaPct,
                                        effortRatio = effortRatio,
                                        flowEfficiency = flowEfficiency,
                                        directionalEfficiency = directionalEfficiency,
                                        regimeStr = regime,
                                        regimeColorHex = color
                                    )

                                    session.addTfWindowSnapshot(event.interval, ofSnap)
                                    session.addDirEff(event.interval, directionalEfficiency)
                                    if (totalVol > 0) {
                                        session.addVolumeHistory(totalVol)
                                    }

                                    // Bot Arena closed candle signal evaluation
                                    val c1 = computeCard1State(session)
                                    val c3 = SmpeEngine.computeState(session)
                                    val c5 = computeCard5State(session)
                                    val c6 = OiFlowRegimeEngine.computeState(session, event.interval)
                                    val c7 = OrderFlowWyckoffEngine.computeState(session, event.interval)
                                    val c8 = FlowConsensusEngine.computeState(session, c3, c6, c7)
                                    val c9 = computeCard9State(session)

                                    PaperBotArenaEngine.onClosedCandle(
                                        symbol = event.symbol,
                                        timeframe = event.interval,
                                        candleStartTime = kData.startTime,
                                        sessionCreatedAtMs = session.createdAtMs,
                                        recentCandles = session.klines,
                                        card1 = c1,
                                        card3 = c3,
                                        card5 = c5,
                                        card6 = c6,
                                        card7 = c7,
                                        card8 = c8,
                                        card9 = c9,
                                        livePrice = session.livePrice
                                    )
                                }
                            }
                        }
                        scheduleThrottledEmission()
                    }
                }
            }
        }
    }

    private fun scheduleThrottledEmission() {
        pendingEmission = true
        if (throttledJob?.isActive == true) return
        val interval = _uiState.value.connectionMode.intervalMs

        throttledJob = viewModelScope.launch(Dispatchers.Default) {
            while (pendingEmission) {
                pendingEmission = false
                delay(interval)
                recalculateActiveSymbolState()
            }
        }
    }

    private fun recalculateActiveSymbolState() {
        val currentSym = _uiState.value.activeSymbol.uppercase()
        val currentTf = _uiState.value.activeTimeframe
        val session = sessions[currentSym] ?: return

        // Compute Cards
        val card1Raw = computeCard1State(session)
        val card2 = computeCard2State(session)
        val card3 = SmpeEngine.computeState(session)
        val card4 = computeCard4State(session)
        val card5 = computeCard5State(session)
        val card6 = OiFlowRegimeEngine.computeState(session, currentTf)
        val card7 = OrderFlowWyckoffEngine.computeState(session, currentTf)
        val card8 = FlowConsensusEngine.computeState(session, card3, card6, card7)
        val card9 = computeCard9State(session)

        val consistencyNote = if (card1Raw.smartMoneySentiment == "NEUTRAL") {
            when {
                card1Raw.whaleAccountRatio <= 0.90 && card1Raw.whalePositionRatio >= 1.15 ->
                    "Whales remain net long (${String.format(java.util.Locale.US, "%.2f", card1Raw.whalePositionRatio)}x), but bearish account count (${String.format(java.util.Locale.US, "%.2f", card1Raw.whaleAccountRatio)}x) prevents a bullish designation."
                card3.regimeLabel == "ACCUMULATION" ->
                    "SMPE detects marginal long capital buildup (${String.format(java.util.Locale.US, "%+.2f%%", card3.longCapitalDeltaPct)}) ahead of the static 1.40x whale ratio threshold."
                card3.regimeLabel in listOf("DISTRIBUTION", "ABANDONMENT") ->
                    "SMPE detects institutional inventory contraction (${String.format(java.util.Locale.US, "%+.2f%%", card3.longCapitalDeltaPct)}) despite neutral static ratios."
                else -> ""
            }
        } else {
            ""
        }
        val card1 = card1Raw.copy(consistencyNote = consistencyNote)

        val now = System.currentTimeMillis()
        val age = if (wsManager.lastTickMs > 0) (now - wsManager.lastTickMs).coerceAtLeast(0L) else 0L
        val card10 = PaperBotArenaEngine.getArenaState()

        _uiState.update {
            it.copy(
                livePrice = session.livePrice,
                card1State = card1,
                card2State = card2,
                card3State = card3,
                card4State = card4,
                card5State = card5,
                card6State = card6,
                card7State = card7,
                card8State = card8,
                card9State = card9,
                card10State = card10,
                aggTradeCount = wsManager.totalAggTradesReceived.get(),
                klineCount = wsManager.totalKlinesReceived.get(),
                lastTickAgeMs = age
            )
        }
    }

    private fun startRestPollingLoop() {
        restPollingJob?.cancel()
        restPollingJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val activeSym = _uiState.value.activeSymbol.trim().uppercase()
                fetchSymbolRestData(activeSym, _uiState.value.activeTimeframe)
                recalculateActiveSymbolState()

                val allSymbols = (_uiState.value.watchlist.map { it.symbol.trim().uppercase() } + sessions.keys.map { it.trim().uppercase() }).distinct()
                allSymbols.filter { it != activeSym }.forEach { sym ->
                    fetchSymbolRestData(sym, _uiState.value.activeTimeframe)
                    delay(250L) // Stagger background symbol requests
                }
                delay(30_000L) // 30 second background loop
            }
        }
    }

    private suspend fun fetchSymbolRestData(symbol: String, timeframe: String) {
        val sym = symbol.trim().uppercase()
        val session = sessions.getOrPut(sym) { SymbolSession(sym) }

        // Binance /futures/data/* analytics endpoints require minimum period "5m"
        val dataPeriod = if (timeframe.equals("1m", ignoreCase = true)) "5m" else timeframe

        val prem = runCatching { fetcher.fetchPremiumIndex(sym) }.getOrNull()
        val oiHist = runCatching { fetcher.fetchOpenInterestHist(sym, dataPeriod) }.getOrNull() ?: emptyList()
        val takerLs = runCatching { fetcher.fetchTakerLongShortRatio(sym, dataPeriod) }.getOrNull() ?: emptyList()
        val globalLs = runCatching { fetcher.fetchGlobalLongShortAccountRatio(sym, dataPeriod) }.getOrNull() ?: emptyList()
        val topAcc = runCatching { fetcher.fetchTopTraderAccountRatio(sym, dataPeriod) }.getOrNull() ?: emptyList()
        val topPos = runCatching { fetcher.fetchTopTraderPositionRatio(sym, dataPeriod) }.getOrNull() ?: emptyList()
        val klines = runCatching { fetcher.fetchKlines(sym, timeframe) }.getOrNull() ?: emptyList()

        if (prem != null) session.premiumIndex = prem
        if (oiHist.isNotEmpty()) session.openInterestHist = oiHist
        if (takerLs.isNotEmpty()) session.takerLongShort = takerLs
        if (globalLs.isNotEmpty()) session.globalLongShort = globalLs
        if (topAcc.isNotEmpty()) session.topTraderAccount = topAcc
        if (topPos.isNotEmpty()) session.topTraderPosition = topPos
        if (klines.isNotEmpty()) session.klines = klines

        if (session.livePrice == 0.0 && klines.isNotEmpty()) {
            session.livePrice = klines.last().close
        }

        // Seed 20-bar volume baseline if volumeHistoryBuffer is empty
        if (session.getVolumeHistory().isEmpty() && klines.size > 1) {
            klines.dropLast(1).takeLast(20).forEach { candle ->
                session.addVolumeHistory(candle.volume)
            }
        }

        // Seed tfWindowBuffers & dirEffBuffers from historical closed klines if empty
        if (session.getTfWindowSnapshots(timeframe).isEmpty() && klines.size > 1) {
            val closedKlines = klines.dropLast(1)
            val tfThresholds = OrderFlowWyckoffEngine.getThresholds(timeframe)
            closedKlines.forEach { candle ->
                val buyVol = candle.takerBuyBaseVolume
                val sellVol = candle.takerSellBaseVolume
                val totalVol = candle.volume
                val netDelta = candle.volumeDelta
                val deltaPct = if (totalVol > 0) (netDelta / totalVol) * 100.0 else 0.0
                val priceDeltaPct = candle.priceChangePct
                val normalizedPriceDelta = abs(priceDeltaPct) / tfThresholds.scaleFactor
                val flowEfficiency = normalizedPriceDelta / max(abs(deltaPct), 1.0)
                val deltaSign = if (netDelta >= 0) 1.0 else -1.0
                val directionalEfficiency = (priceDeltaPct * deltaSign) / (tfThresholds.scaleFactor * max(abs(deltaPct), 1.0))

                val (regime, color) = when {
                    deltaPct >= tfThresholds.trigger && priceDeltaPct <= -tfThresholds.absMax -> "LONG TRAP" to "#FF5252"
                    deltaPct <= -tfThresholds.trigger && priceDeltaPct >= tfThresholds.absMax -> "SHORT TRAP" to "#00C853"
                    deltaPct >= tfThresholds.trigger && priceDeltaPct <= tfThresholds.absMax -> "ASK ABSORPTION" to "#FF9100"
                    deltaPct <= -tfThresholds.trigger && priceDeltaPct >= -tfThresholds.absMax -> "BID ABSORPTION" to "#00E5FF"
                    deltaPct >= tfThresholds.trigger && priceDeltaPct > tfThresholds.absMax -> "EXPANSIVE BUYING" to "#00C853"
                    deltaPct <= -tfThresholds.trigger && priceDeltaPct < -tfThresholds.absMax -> "EXPANSIVE SELLING" to "#FF5252"
                    abs(deltaPct) < tfThresholds.trigger && priceDeltaPct >= tfThresholds.vacMin -> "THIN-ASK DRIFT" to "#66BB6A"
                    abs(deltaPct) < tfThresholds.trigger && priceDeltaPct <= -tfThresholds.vacMin -> "THIN-BID DROP" to "#EF5350"
                    else -> "BALANCED FLOW" to "#9CA3AF"
                }

                val volHist = session.getVolumeHistory()
                val avg20Vol = if (volHist.isNotEmpty()) volHist.average() else max(totalVol, 1.0)
                val effortRatio = if (avg20Vol > 0) totalVol / avg20Vol else 1.0

                val snapshot = OrderFlowSnapshot(
                    timestampMs = candle.closeTime,
                    tf = timeframe,
                    totalVol = totalVol,
                    buyVol = buyVol,
                    sellVol = sellVol,
                    netDelta = netDelta,
                    deltaPct = deltaPct,
                    priceDeltaPct = priceDeltaPct,
                    effortRatio = effortRatio,
                    flowEfficiency = flowEfficiency,
                    directionalEfficiency = directionalEfficiency,
                    regimeStr = regime,
                    regimeColorHex = color
                )
                session.addTfWindowSnapshot(timeframe, snapshot)
                session.addDirEff(timeframe, directionalEfficiency)
            }
        }

        // Seed snapshotBuffer from openInterestHist matched to nearest klines if no valid OI snapshot exists
        val currentSnaps = session.getSnapshotList()
        if (currentSnaps.none { it.openInterest > 0.0 } && oiHist.isNotEmpty() && klines.isNotEmpty()) {
            synchronized(session) {
                session.snapshotBuffer.removeAll { it.openInterest <= 0.0 }
            }
            var runningCvd = 0.0
            oiHist.sortedBy { it.timestamp }.forEach { oi ->
                if (oi.oiContractsDouble > 0.0) {
                    val matchK = klines.minByOrNull { abs(it.closeTime - oi.timestamp) } ?: klines.last()
                    runningCvd += matchK.volumeDelta
                    session.addFlowSnapshot(
                        FlowSnapshot(
                            timestampMs = oi.timestamp,
                            price = matchK.close,
                            openInterest = oi.oiContractsDouble,
                            cumulativeVolumeDelta = runningCvd
                        )
                    )
                }
            }
        }

        // Poll Live Open Interest and append live FlowSnapshot
        val liveOi = fetcher.fetchLiveOpenInterest(sym)
        if (liveOi != null && liveOi > 0) {
            val currentCvd = session.getSnapshotList().lastOrNull()?.cumulativeVolumeDelta ?: 0.0
            session.addFlowSnapshot(
                FlowSnapshot(
                    timestampMs = System.currentTimeMillis(),
                    price = session.livePrice,
                    openInterest = liveOi,
                    cumulativeVolumeDelta = currentCvd
                )
            )
        }

        // Fast recovery retry if missing REST data
        if (oiHist.isEmpty() || klines.isEmpty()) {
            repeat(6) {
                delay(4000L)
                val retryOi = if (oiHist.isEmpty()) fetcher.fetchOpenInterestHist(sym, timeframe) else oiHist
                val retryKlines = if (klines.isEmpty()) fetcher.fetchKlines(sym, timeframe) else klines
                if (retryOi.isNotEmpty()) session.openInterestHist = retryOi
                if (retryKlines.isNotEmpty()) session.klines = retryKlines
                if (retryOi.isNotEmpty() && retryKlines.isNotEmpty()) return@repeat
            }
        }

        scheduleThrottledEmission()
    }

    private fun startCountdownTimer() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val currentCard5 = _uiState.value.card5State
                val now = System.currentTimeMillis()
                val age = if (wsManager.lastTickMs > 0) (now - wsManager.lastTickMs).coerceAtLeast(0L) else 0L
                val countdownStr = if (currentCard5.nextFundingTimeMs > 0) {
                    val rem = (currentCard5.nextFundingTimeMs - now).coerceAtLeast(0L)
                    val hrs = rem / 3_600_000L
                    val mins = (rem % 3_600_000L) / 60_000L
                    val secs = (rem % 60_000L) / 1000L
                    String.format(java.util.Locale.US, "%02dh %02dm %02ds", hrs, mins, secs)
                } else {
                    "--h --m --s"
                }
                _uiState.update {
                    it.copy(
                        card5State = currentCard5.copy(countdownText = countdownStr),
                        aggTradeCount = wsManager.totalAggTradesReceived.get(),
                        klineCount = wsManager.totalKlinesReceived.get(),
                        lastTickAgeMs = age
                    )
                }
            }
        }
    }

    // Card 1 calculation
    private fun computeCard1State(session: SymbolSession): Card1MultiTierState {
        val globalLs = session.globalLongShort.lastOrNull()?.ratioDouble ?: 1.0
        val whaleAcc = session.topTraderAccount.lastOrNull()?.ratioDouble ?: 1.0
        val rawWhalePos = session.topTraderPosition.lastOrNull()?.ratioDouble ?: 1.0
        val whalePos = kotlin.math.round(rawWhalePos * 100.0) / 100.0

        fun classifyRatio(r: Double): String = when {
            r >= 2.20 -> "EXTREMELY_BULLISH"
            r >= 1.15 -> "BULLISH"
            r <= 0.65 -> "EXTREMELY_BEARISH"
            r <= 0.90 -> "BEARISH"
            else -> "NEUTRAL"
        }

        val (sentiment, color) = when {
            globalLs >= 1.50 && whalePos < globalLs -> "EXTREMELY_BEARISH" to "#EF4444"
            globalLs <= 0.75 && whalePos > globalLs -> "EXTREMELY_BULLISH" to "#00C853"
            whalePos >= 1.40 -> "BULLISH" to "#10B981"
            whalePos <= 0.85 -> "BEARISH" to "#FF5252"
            else -> "NEUTRAL" to "#9CA3AF"
        }

        return Card1MultiTierState(
            smartMoneySentiment = sentiment,
            smartMoneySentimentColor = color,
            retailLsRatio = globalLs,
            retailClassification = classifyRatio(globalLs),
            whaleAccountRatio = whaleAcc,
            whaleAccountClassification = classifyRatio(whaleAcc),
            whalePositionRatio = whalePos,
            whalePositionClassification = classifyRatio(whalePos)
        )
    }

    // Card 2 calculation
    private fun computeCard2State(session: SymbolSession): Card2PositioningRatioState {
        val takerLs = session.takerLongShort.lastOrNull()
        val globalLs = session.globalLongShort.lastOrNull()

        val buyVol = takerLs?.buyVolDouble ?: 0.0
        val sellVol = takerLs?.sellVolDouble ?: 0.0
        val totalVol = buyVol + sellVol
        val buyPct = if (totalVol > 0) (buyVol / totalVol) * 100.0 else 50.0
        val sellPct = if (totalVol > 0) (sellVol / totalVol) * 100.0 else 50.0
        val buySellRatio = takerLs?.buySellRatioDouble ?: 1.0

        val gLs = globalLs?.ratioDouble ?: 1.0
        val retailLong = (globalLs?.longAccountDouble ?: 0.5) * 100.0
        val retailShort = (globalLs?.shortAccountDouble ?: 0.5) * 100.0

        val card1 = computeCard1State(session)

        return Card2PositioningRatioState(
            smartMoneySentiment = card1.smartMoneySentiment,
            smartMoneySentimentColor = card1.smartMoneySentimentColor,
            buyVol = buyVol,
            sellVol = sellVol,
            buyPct = buyPct,
            sellPct = sellPct,
            buySellRatio = buySellRatio,
            globalLsRatio = gLs,
            retailLongPct = retailLong,
            retailShortPct = retailShort
        )
    }

    // Card 4 calculation
    private fun computeCard4State(session: SymbolSession): Card4OpenInterestState {
        val oiList = session.openInterestHist
        val latestHist = oiList.lastOrNull()
        val latestSnapOi = session.getSnapshotList().lastOrNull()?.openInterest ?: 0.0

        val totalContracts = if ((latestHist?.oiContractsDouble ?: 0.0) > 0) {
            latestHist!!.oiContractsDouble
        } else {
            latestSnapOi
        }

        val totalNotional = if ((latestHist?.oiNotionalDouble ?: 0.0) > 0) {
            latestHist!!.oiNotionalDouble
        } else {
            totalContracts * session.livePrice
        }

        val points = if (oiList.isNotEmpty()) {
            oiList.takeLast(50).map { it.oiContractsDouble }
        } else {
            session.getSnapshotList().takeLast(50).map { it.openInterest }
        }

        return Card4OpenInterestState(
            totalOiContracts = totalContracts,
            totalOiNotional = totalNotional,
            oiSparklinePoints = points
        )
    }

    // Card 5 calculation
    private fun computeCard5State(session: SymbolSession): Card5FundingState {
        val prem = session.premiumIndex
        val fundingRatePct = (prem?.fundingRateDouble ?: 0.0) * 100.0
        val annualized = fundingRatePct * 3.0 * 365.0

        val mark = prem?.markPriceDouble ?: session.livePrice
        val index = prem?.indexPriceDouble ?: session.livePrice
        val basis = mark - index
        val basisPct = if (index > 0) ((mark - index) / index) * 100.0 else 0.0

        val crowding = when {
            fundingRatePct >= 0.20 -> "MANIA LONGS (EXTREME +FUNDING)"
            fundingRatePct >= 0.10 -> "EXTREME LONG CROWDING"
            fundingRatePct >= 0.03 -> "CROWDED LONGS (ELEVATED +FUNDING)"
            fundingRatePct > 0.01 -> "MILD LONG BIAS"
            fundingRatePct <= -0.20 -> "CAPITULATION SHORTS (EXTREME -FUNDING)"
            fundingRatePct <= -0.10 -> "EXTREME SHORT CROWDING"
            fundingRatePct <= -0.03 -> "CROWDED SHORTS (ELEVATED -FUNDING)"
            fundingRatePct < -0.01 -> "MILD SHORT BIAS"
            else -> "NEUTRAL FUNDING"
        }

        val nextFundingMs = prem?.nextFundingTime ?: 0L
        val countdownStr = if (nextFundingMs > 0) {
            val rem = (nextFundingMs - System.currentTimeMillis()).coerceAtLeast(0L)
            val hrs = rem / 3_600_000L
            val mins = (rem % 3_600_000L) / 60_000L
            val secs = (rem % 60_000L) / 1000L
            String.format(java.util.Locale.US, "%02dh %02dm %02ds", hrs, mins, secs)
        } else {
            "--h --m --s"
        }

        return Card5FundingState(
            fundingRatePct = fundingRatePct,
            annualizedFundingPct = annualized,
            markPrice = mark,
            indexPrice = index,
            markIndexBasis = basis,
            markIndexBasisPct = basisPct,
            crowdingStatus = crowding,
            nextFundingTimeMs = nextFundingMs,
            countdownText = countdownStr
        )
    }

    // Card 9 calculation
    private fun computeCard9State(session: SymbolSession): Card9CvdState {
        val klines = session.klines
        var runningCvd = 0.0
        val points = mutableListOf<Double>()
        klines.forEach { c ->
            runningCvd += c.volumeDelta
            points.add(runningCvd)
        }
        val latest = points.lastOrNull() ?: 0.0
        val first = points.firstOrNull() ?: 0.0
        val isTrendingUp = latest >= first

        return Card9CvdState(
            cvdPoints = points,
            latestCvd = latest,
            isTrendingUp = isTrendingUp
        )
    }

    // Public Actions
    fun setActiveSymbol(symbol: String) {
        var sym = symbol.trim().uppercase()
        if (!sym.endsWith("USDT") && sym.isNotEmpty()) {
            sym += "USDT"
        }
        _uiState.update { it.copy(activeSymbol = sym) }
        val session = sessions.getOrPut(sym) { SymbolSession(sym) }
        recalculateActiveSymbolState()

        if (session.klines.isEmpty() || session.openInterestHist.isEmpty() || (session.openInterestHist.lastOrNull()?.oiContractsDouble ?: 0.0) <= 0.0) {
            viewModelScope.launch(Dispatchers.IO) {
                fetchSymbolRestData(sym, _uiState.value.activeTimeframe)
                recalculateActiveSymbolState()
            }
        }
    }

    fun setActiveTimeframe(tf: String) {
        _uiState.update { it.copy(activeTimeframe = tf) }
        wsManager.updateSubscriptions(_uiState.value.watchlist.map { it.symbol }, tf)
        viewModelScope.launch(Dispatchers.IO) {
            fetchSymbolRestData(_uiState.value.activeSymbol, tf)
            recalculateActiveSymbolState()
        }
    }

    fun setConnectionMode(mode: ConnectionMode) {
        _uiState.update { it.copy(connectionMode = mode) }
        prefs.saveConnectionMode(mode)
    }

    fun addSymbolToWatchlist(symbol: String): Boolean {
        var cleanSym = symbol.trim().uppercase()
        if (!cleanSym.endsWith("USDT") && cleanSym.isNotEmpty()) {
            cleanSym += "USDT"
        }
        val currentList = _uiState.value.watchlist
        if (cleanSym.isEmpty() || currentList.size >= 5 || currentList.any { it.symbol == cleanSym }) {
            return false
        }
        val newItem = WatchlistItem(cleanSym)
        val updated = currentList + newItem
        _uiState.update { it.copy(watchlist = updated, activeSymbol = cleanSym) }
        prefs.saveWatchlist(updated)

        sessions.getOrPut(cleanSym) { SymbolSession(cleanSym) }
        wsManager.updateSubscriptions(updated.map { it.symbol }, _uiState.value.activeTimeframe)
        viewModelScope.launch(Dispatchers.IO) {
            fetchSymbolRestData(cleanSym, _uiState.value.activeTimeframe)
            recalculateActiveSymbolState()
        }
        return true
    }

    fun removeSymbolFromWatchlist(symbol: String) {
        var cleanSym = symbol.trim().uppercase()
        if (!cleanSym.endsWith("USDT") && cleanSym.isNotEmpty()) {
            cleanSym += "USDT"
        }
        val currentList = _uiState.value.watchlist
        val updated = currentList.filter { it.symbol != cleanSym }
        if (updated.isEmpty()) return

        val newActive = if (_uiState.value.activeSymbol == cleanSym) updated.first().symbol else _uiState.value.activeSymbol
        _uiState.update { it.copy(watchlist = updated, activeSymbol = newActive) }
        prefs.saveWatchlist(updated)

        wsManager.updateSubscriptions(updated.map { it.symbol }, _uiState.value.activeTimeframe)
        recalculateActiveSymbolState()
    }

    fun reorderCard(cardId: Int, moveUp: Boolean) {
        val currentOrder = _uiState.value.cardOrder.toMutableList()
        val index = currentOrder.indexOf(cardId)
        if (index == -1) return

        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex in 0 until currentOrder.size) {
            val temp = currentOrder[index]
            currentOrder[index] = currentOrder[targetIndex]
            currentOrder[targetIndex] = temp
            _uiState.update { it.copy(cardOrder = currentOrder) }
            prefs.saveCardOrder(currentOrder)
        }
    }

    fun toggleCardVisibility(cardId: Int) {
        val currentHidden = _uiState.value.hiddenCards.toMutableSet()
        if (currentHidden.contains(cardId)) {
            currentHidden.remove(cardId)
        } else {
            currentHidden.add(cardId)
        }
        _uiState.update { it.copy(hiddenCards = currentHidden) }
        prefs.saveHiddenCards(currentHidden)
    }

    fun resetCardLayout() {
        prefs.resetLayoutToDefault()
        _uiState.update {
            it.copy(
                cardOrder = CardOrderPreferences.DEFAULT_CARD_ORDER,
                hiddenCards = emptySet()
            )
        }
    }

    fun refreshAllData() {
        wsManager.disconnect()
        wsManager.connect()
        wsManager.updateSubscriptions(_uiState.value.watchlist.map { it.symbol }, _uiState.value.activeTimeframe)
        startRestPollingLoop()
    }

    fun toggleBotArena() {
        PaperBotArenaEngine.toggleArena()
        recalculateActiveSymbolState()
    }

    fun resetBotArena() {
        PaperBotArenaEngine.resetArena()
        recalculateActiveSymbolState()
    }

    fun exportBotArenaMlCsv(context: Context) {
        val csvText = PaperBotArenaEngine.exportBotArenaDetailedCsv()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "perp_radar_bot_arena_ml_$timestamp.csv"
        TelemetryExporter.shareFile(context, csvText, fileName, "text/csv")
    }

    fun exportAiReport(): String {
        val activeSym = _uiState.value.activeSymbol
        val session = sessions[activeSym] ?: SymbolSession(activeSym)
        return TelemetryExporter.generateAiTextReport(
            symbol = activeSym,
            interval = _uiState.value.activeTimeframe,
            connectionMode = _uiState.value.connectionMode,
            session = session,
            card1 = _uiState.value.card1State,
            card2 = _uiState.value.card2State,
            card3 = _uiState.value.card3State,
            card4 = _uiState.value.card4State,
            card5 = _uiState.value.card5State,
            card6 = _uiState.value.card6State,
            card7 = _uiState.value.card7State,
            card8 = _uiState.value.card8State,
            card9 = _uiState.value.card9State,
            card10 = _uiState.value.card10State,
            watchlistMode = "Persistent (Manual)"
        )
    }

    fun exportCsvData(): String {
        val activeSym = _uiState.value.activeSymbol
        val session = sessions[activeSym] ?: SymbolSession(activeSym)
        return TelemetryExporter.generateCsvExport(
            symbol = activeSym,
            interval = _uiState.value.activeTimeframe,
            connectionMode = _uiState.value.connectionMode,
            session = session,
            card1 = _uiState.value.card1State,
            card2 = _uiState.value.card2State,
            card3 = _uiState.value.card3State,
            card4 = _uiState.value.card4State,
            card5 = _uiState.value.card5State,
            card6 = _uiState.value.card6State,
            card7 = _uiState.value.card7State,
            card8 = _uiState.value.card8State,
            card9 = _uiState.value.card9State,
            card10 = _uiState.value.card10State,
            watchlistMode = "PERSISTENT"
        )
    }

    private fun checkBatteryExemption(): Boolean {
        val pm = getApplication<Application>().getSystemService(PowerManager::class.java)
        return pm?.isIgnoringBatteryOptimizations(getApplication<Application>().packageName) ?: false
    }

    fun requestBatteryOptimizationExemption() {
        val context = getApplication<Application>()
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun openHyperOsAutostartSettings() {
        val context = getApplication<Application>()
        try {
            val intent = Intent().apply {
                setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback to app settings
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }
    }
}
