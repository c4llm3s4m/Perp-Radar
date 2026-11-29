package com.siam.perpradar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.ui.cards.*
import com.siam.perpradar.ui.components.DebugDrawer
import com.siam.perpradar.ui.components.DebugToggleButton
import com.siam.perpradar.ui.dialogs.*
import com.siam.perpradar.ui.theme.*
import com.siam.perpradar.ui.utils.FormatUtils
import com.siam.perpradar.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PerpRadarTheme {
                PerpRadarAppScreen(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerpRadarAppScreen(viewModel: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCardsDialog by remember { mutableStateOf(false) }
    var showAddSymbolDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val activeSymbol = uiState.activeSymbol
    val activeTf = uiState.activeTimeframe

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PERP RADAR", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(uiState.wsConnectionStatus, fontSize = 10.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { showExportDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Export Telemetry",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.refreshAllData() }) {
                        Text("↻", fontSize = 14.sp)
                    }
                    IconButton(onClick = { showCardsDialog = true }) {
                        Text("👁", fontSize = 14.sp)
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Text("⚙", fontSize = 14.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppBackground)
            )
        },
        containerColor = AppBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp)
        ) {
            // Watchlist Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                uiState.watchlist.forEach { item ->
                    val isSelected = item.symbol.equals(activeSymbol, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setActiveSymbol(item.symbol) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.symbol, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                if (uiState.watchlist.size > 1) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "✕",
                                        fontSize = 11.sp,
                                        color = CoralNegative,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(start = 2.dp)
                                            .clickable { viewModel.removeSymbolFromWatchlist(item.symbol) }
                                    )
                                }
                            }
                        }
                    )
                }

                if (uiState.watchlist.size < 5) {
                    IconButton(
                        onClick = { showAddSymbolDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text("➕", fontSize = 12.sp)
                    }
                }
            }

            // Live Price & Timeframe Selector Bar
            var isWsDebugExpanded by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(activeSymbol, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                    Text(
                        text = FormatUtils.formatPrice(uiState.livePrice),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AccentBlue
                    )
                    val wsStatusIcon = if (uiState.wsConnectionStatus.contains("LIVE")) "🟢" else "🔴"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "WS: $wsStatusIcon | aggTrades: ${uiState.aggTradeCount} (${uiState.lastTickAgeMs}ms ago) | klines: ${uiState.klineCount} | Throttle: ${uiState.connectionMode.intervalMs}ms",
                            fontSize = 9.sp,
                            color = GrayText
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        DebugToggleButton(
                            isExpanded = isWsDebugExpanded,
                            onToggle = { isWsDebugExpanded = !isWsDebugExpanded }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("1m", "5m", "15m", "1h").forEach { tf ->
                        val isTfSelected = tf.equals(activeTf, ignoreCase = true)
                        FilterChip(
                            selected = isTfSelected,
                            onClick = { viewModel.setActiveTimeframe(tf) },
                            label = { Text(tf, fontSize = 10.sp) }
                        )
                    }
                }
            }

            if (isWsDebugExpanded) {
                val wsTelem = uiState.wsDebugTelemetry
                val nowMs = System.currentTimeMillis()
                val durationMs = if (wsTelem.lastConnectedAtMs > 0) (nowMs - wsTelem.lastConnectedAtMs) else if (wsTelem.connectStartedAtMs > 0) (nowMs - wsTelem.connectStartedAtMs) else 0L
                val durationSec = durationMs / 1000L
                val ackStr = if (wsTelem.lastAckId != null) "CONFIRMED (ACK #${wsTelem.lastAckId})" else "AWAITING ACK"
                val errStr = if (wsTelem.lastFailureReason != "NONE") wsTelem.lastFailureReason else if (wsTelem.lastCloseReason != "NONE") "${wsTelem.lastCloseCode}: ${wsTelem.lastCloseReason}" else "NONE"

                val wsLines = mutableListOf(
                    "Lifecycle State   : ${wsTelem.lifecycleState} (Elapsed: ${durationSec}s | Attempt #${wsTelem.attemptCount})",
                    "Network Transport : ${wsTelem.activeNetworkTransport} | Endpoint: ${wsTelem.endpointUrl}",
                    "Subscription ACK  : $ackStr | Active Streams: ${wsTelem.subscribedStreams.size}",
                    "Last Error / Close: $errStr (HTTP ${wsTelem.lastHttpCode ?: "-"})"
                )
                if (wsTelem.recentEvents.isNotEmpty()) {
                    wsLines.add("--- RECENT WS LIFECYCLE EVENTS ---")
                    wsTelem.recentEvents.takeLast(6).forEach { ev ->
                        wsLines.add(ev)
                    }
                }

                DebugDrawer(
                    isExpanded = true,
                    title = "WEBSOCKET CONNECTION DIAGNOSTICS",
                    lines = wsLines
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Ordered Cards Stream
            val visibleCards = uiState.cardOrder.filter { !uiState.hiddenCards.contains(it) }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(visibleCards, key = { it }) { cardId ->
                    when (cardId) {
                        1 -> MultiTierPositioningCard(
                            state = uiState.card1State,
                            onMoveUp = { viewModel.reorderCard(1, true) },
                            onMoveDown = { viewModel.reorderCard(1, false) }
                        )
                        2 -> PositioningRatioCard(
                            state = uiState.card2State,
                            onMoveUp = { viewModel.reorderCard(2, true) },
                            onMoveDown = { viewModel.reorderCard(2, false) }
                        )
                        3 -> SmpeCard(
                            state = uiState.card3State,
                            onMoveUp = { viewModel.reorderCard(3, true) },
                            onMoveDown = { viewModel.reorderCard(3, false) }
                        )
                        4 -> OpenInterestCard(
                            state = uiState.card4State,
                            onMoveUp = { viewModel.reorderCard(4, true) },
                            onMoveDown = { viewModel.reorderCard(4, false) }
                        )
                        5 -> FundingRateCard(
                            state = uiState.card5State,
                            onMoveUp = { viewModel.reorderCard(5, true) },
                            onMoveDown = { viewModel.reorderCard(5, false) }
                        )
                        6 -> OiFlowRegimeCard(
                            state = uiState.card6State,
                            onMoveUp = { viewModel.reorderCard(6, true) },
                            onMoveDown = { viewModel.reorderCard(6, false) }
                        )
                        7 -> OrderFlowRegimeCard(
                            state = uiState.card7State,
                            onMoveUp = { viewModel.reorderCard(7, true) },
                            onMoveDown = { viewModel.reorderCard(7, false) }
                        )
                        8 -> FlowConsensusCard(
                            state = uiState.card8State,
                            onMoveUp = { viewModel.reorderCard(8, true) },
                            onMoveDown = { viewModel.reorderCard(8, false) }
                        )
                        9 -> CvdCard(
                            state = uiState.card9State,
                            onMoveUp = { viewModel.reorderCard(9, true) },
                            onMoveDown = { viewModel.reorderCard(9, false) }
                        )
                        10 -> BotArenaCard(
                            state = uiState.card10State,
                            onToggleArena = { viewModel.toggleBotArena() },
                            onResetArena = { viewModel.resetBotArena() },
                            onExportMlCsv = { viewModel.exportBotArenaMlCsv(context) },
                            onMoveUp = { viewModel.reorderCard(10, true) },
                            onMoveDown = { viewModel.reorderCard(10, false) }
                        )
                    }
                }
            }
        }
    }

    // Dialog Modals
    if (showSettingsDialog) {
        SettingsDialog(
            currentMode = uiState.connectionMode,
            isBatteryExempt = uiState.isBatteryExempt,
            onModeSelected = { viewModel.setConnectionMode(it) },
            onRequestBatteryExemption = { viewModel.requestBatteryOptimizationExemption() },
            onOpenHyperOsSettings = { viewModel.openHyperOsAutostartSettings() },
            onExportData = { showExportDialog = true },
            onResetLayout = { viewModel.resetCardLayout() },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showCardsDialog) {
        CardVisibilityDialog(
            cardOrder = uiState.cardOrder,
            hiddenCards = uiState.hiddenCards,
            onToggleVisibility = { viewModel.toggleCardVisibility(it) },
            onMoveCard = { cardId, moveUp -> viewModel.reorderCard(cardId, moveUp) },
            onReset = { viewModel.resetCardLayout() },
            onDismiss = { showCardsDialog = false }
        )
    }

    if (showAddSymbolDialog) {
        AddSymbolDialog(
            currentCount = uiState.watchlist.size,
            onAddSymbol = { viewModel.addSymbolToWatchlist(it) },
            onDismiss = { showAddSymbolDialog = false }
        )
    }

    if (showExportDialog) {
        ExportDialog(
            symbol = activeSymbol,
            onGetAiReport = { viewModel.exportAiReport() },
            onGetCsvData = { viewModel.exportCsvData() },
            onDismiss = { showExportDialog = false }
        )
    }
}
