package com.siam.perpradar.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.data.model.Card10BotArenaState
import com.siam.perpradar.data.model.ClosedPaperTrade
import com.siam.perpradar.data.model.PaperPosition
import com.siam.perpradar.ui.components.DebugDrawer
import com.siam.perpradar.ui.components.DebugToggleButton
import com.siam.perpradar.ui.theme.*
import com.siam.perpradar.ui.utils.FormatUtils
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun BotArenaCard(
    state: Card10BotArenaState,
    onToggleArena: () -> Unit,
    onResetArena: () -> Unit,
    onExportMlCsv: () -> Unit = {},
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    var isJournalExpanded by remember { mutableStateOf(false) }

    val sortedWallets = state.wallets.values.sortedByDescending { it.equity }

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "10. BOT ARENA & LEADERBOARD",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color.White
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    DebugToggleButton(
                        isExpanded = isJournalExpanded,
                        onToggle = { isJournalExpanded = !isJournalExpanded }
                    )
                    IconButton(onClick = onMoveUp, modifier = Modifier.size(24.dp)) { Text("▲", fontSize = 11.sp, color = GrayText) }
                    IconButton(onClick = onMoveDown, modifier = Modifier.size(24.dp)) { Text("▼", fontSize = 11.sp, color = GrayText) }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Action Row: Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleArena,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isArenaRunning) GreenPositive.copy(alpha = 0.2f) else GoldNeutral.copy(alpha = 0.2f),
                        contentColor = if (state.isArenaRunning) GreenPositive else GoldNeutral
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text(
                        text = if (state.isArenaRunning) "▶ RUNNING" else "⏸ PAUSED",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Button(
                    onClick = onResetArena,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("🔄 RESET", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.width(4.dp))

                Button(
                    onClick = onExportMlCsv,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue.copy(alpha = 0.2f),
                        contentColor = AccentBlue
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("📊 EXPORT ML CSV", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Leaderboard Table
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.25f), shape = RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Rank / Bot", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GrayText, modifier = Modifier.weight(1.8f))
                    Text("Equity", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GrayText, modifier = Modifier.weight(1.2f))
                    Text("ROI %", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GrayText, modifier = Modifier.weight(1.0f))
                    Text("Win %", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GrayText, modifier = Modifier.weight(0.9f))
                }

                HorizontalDivider(color = Color.Gray.copy(alpha = 0.2f), thickness = 1.dp)

                sortedWallets.forEachIndexed { idx, wallet ->
                    val botName = when (wallet.botId) {
                        "ALPHA_MOMENTUM" -> "Alpha Momentum"
                        "CONSENSUS_TRANSITION" -> "Consensus Bot"
                        "SMPE_BOT" -> "SMPE Bot"
                        "SMPE_CONSENSUS" -> "SMPE Consensus"
                        else -> wallet.botId
                    }
                    val botColor = when (wallet.botId) {
                        "ALPHA_MOMENTUM" -> GreenPositive
                        "CONSENSUS_TRANSITION" -> Color(0xFF26C6DA)
                        "SMPE_BOT" -> Color(0xFF8B5CF6)
                        "SMPE_CONSENSUS" -> GoldNeutral
                        else -> GrayText
                    }

                    val totalTrades = wallet.winCount + wallet.lossCount
                    val winRatePct = if (totalTrades > 0) (wallet.winCount.toDouble() / totalTrades) * 100.0 else 0.0
                    val roiPct = ((wallet.equity - 1000.0) / 1000.0) * 100.0

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1.8f), verticalAlignment = Alignment.CenterVertically) {
                            Text("#${idx + 1}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldNeutral)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(botName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = botColor)
                        }

                        Text(
                            text = String.format(Locale.US, "$%,.2f", wallet.equity),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1.2f)
                        )

                        Text(
                            text = String.format(Locale.US, "%+.1f%%", roiPct),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (roiPct >= 0) GreenPositive else CoralNegative,
                            modifier = Modifier.weight(1.0f)
                        )

                        Text(
                            text = String.format(Locale.US, "%.0f%% (%d)", winRatePct, totalTrades),
                            fontSize = 10.sp,
                            color = GrayText,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }
            }

            // Active Positions
            val allOpenPositions = state.wallets.values.flatMap { it.openPositions }
            if (allOpenPositions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("ACTIVE ARENA POSITIONS (${allOpenPositions.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GrayText)
                Spacer(modifier = Modifier.height(4.dp))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    allOpenPositions.forEach { pos ->
                        PositionRow(pos)
                    }
                }
            }

            // Trade Journal Debug Drawer
            val journalLines = mutableListOf<String>()
            if (state.recentTrades.isEmpty()) {
                journalLines.add("No closed paper trades recorded yet.")
            } else {
                journalLines.add("Recent Closed Trades (${state.recentTrades.size} total):")
                state.recentTrades.take(15).forEach { trd ->
                    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(trd.closedAtMs))
                    val pnlSign = if (trd.netPnl >= 0) "+" else "-"
                    val pnlFmt = String.format(Locale.US, "%s$%.2f (%+.1f%%)", pnlSign, kotlin.math.abs(trd.netPnl), trd.roiPct)
                    journalLines.add("[$timeStr] ${trd.botId} ${trd.direction} ${trd.symbol} @ ${FormatUtils.formatPrice(trd.entryPrice)} -> ${FormatUtils.formatPrice(trd.exitPrice)} | PnL: $pnlFmt | Fee: $${String.format(Locale.US, "%.3f", trd.feesPaid)} | Exit: ${trd.exitReason}")
                }
            }

            DebugDrawer(
                isExpanded = isJournalExpanded,
                title = "ARENA TRADE JOURNAL & AUDIT",
                lines = journalLines
            )
        }
    }
}

@Composable
private fun PositionRow(pos: PaperPosition) {
    val dirColor = if (pos.direction == "LONG") GreenPositive else CoralNegative
    val pnlColor = if (pos.unrealizedPnl >= 0) GreenPositive else CoralNegative

    val (botBadge, botColor) = when (pos.botId) {
        "ALPHA_MOMENTUM" -> "[ALPHA]" to GreenPositive
        "CONSENSUS_TRANSITION" -> "[CONS]" to Color(0xFF26C6DA)
        "SMPE_BOT" -> "[SMPE]" to Color(0xFF8B5CF6)
        "SMPE_CONSENSUS" -> "[SMPE+]" to GoldNeutral
        else -> "[${pos.botId}]" to GrayText
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.04f), shape = RoundedCornerShape(4.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(botBadge, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = botColor)
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .background(dirColor.copy(alpha = 0.2f), shape = RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(pos.direction, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = dirColor)
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(pos.symbol, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.width(4.dp))
            Text("${pos.leverage.toInt()}x", fontSize = 9.sp, color = GrayText)

            if (pos.entrySnapshot.mlWinProb >= 0f) {
                Spacer(modifier = Modifier.width(4.dp))
                val probPct = (pos.entrySnapshot.mlWinProb * 100f).toInt()
                val mlColor = when {
                    pos.entrySnapshot.mlWinProb >= 0.55f -> GreenPositive
                    pos.entrySnapshot.mlWinProb >= 0.40f -> GoldNeutral
                    else -> GrayText
                }
                Box(
                    modifier = Modifier
                        .background(mlColor.copy(alpha = 0.15f), shape = RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text("ML $probPct%", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = mlColor)
                }
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            val pnlSign = if (pos.unrealizedPnl >= 0) "+" else "-"
            val pnlText = String.format(Locale.US, "%s$%.2f (%+.1f%%)", pnlSign, kotlin.math.abs(pos.unrealizedPnl), pos.unrealizedRoiPct)
            Text(
                text = pnlText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = pnlColor
            )
            Text(
                text = "Entry: ${FormatUtils.formatPrice(pos.entryPrice)} | SL: ${FormatUtils.formatPrice(pos.stopLossPrice)} | TP: ${FormatUtils.formatPrice(pos.takeProfitPrice)}",
                fontSize = 9.sp,
                color = GrayText
            )
        }
    }
}
