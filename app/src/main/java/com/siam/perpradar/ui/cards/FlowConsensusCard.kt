package com.siam.perpradar.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.data.model.Card8FlowConsensusState
import com.siam.perpradar.ui.components.DebugDrawer
import com.siam.perpradar.ui.components.DebugToggleButton
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.CoralNegative
import com.siam.perpradar.ui.theme.GoldNeutral
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.theme.GreenPositive
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun FlowConsensusCard(
    state: Card8FlowConsensusState,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    var isDebugExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "8. FLOW CONSENSUS ENGINE",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color.White
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DebugToggleButton(
                        isExpanded = isDebugExpanded,
                        onToggle = { isDebugExpanded = !isDebugExpanded }
                    )
                    IconButton(onClick = onMoveUp, modifier = Modifier.size(24.dp)) { Text("▲", fontSize = 11.sp, color = GrayText) }
                    IconButton(onClick = onMoveDown, modifier = Modifier.size(24.dp)) { Text("▼", fontSize = 11.sp, color = GrayText) }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Market State Summary Block
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.05f), shape = RoundedCornerShape(6.dp))
                    .padding(10.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MARKET STATE: ${state.marketState.headline}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (state.marketState.trend) {
                                "Bullish" -> GreenPositive
                                "Bearish" -> CoralNegative
                                else -> GoldNeutral
                            }
                        )
                        Box(
                            modifier = Modifier
                                .background(
                                    when (state.marketState.riskLevel) {
                                        "EXTREME" -> CoralNegative.copy(alpha = 0.2f)
                                        "HIGH" -> CoralNegative.copy(alpha = 0.15f)
                                        "ELEVATED" -> GoldNeutral.copy(alpha = 0.2f)
                                        else -> GrayText.copy(alpha = 0.2f)
                                    },
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "RISK: ${state.marketState.riskLevel}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = when (state.marketState.riskLevel) {
                                    "EXTREME" -> CoralNegative
                                    "HIGH" -> CoralNegative
                                    "ELEVATED" -> GoldNeutral
                                    else -> GrayText
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Trend: ${state.marketState.trend} • Flow: ${state.marketState.participation} • Inventory: ${state.marketState.inventory} • Leverage: ${state.marketState.crowding}",
                        fontSize = 10.sp,
                        color = GrayText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tactical Focus: ${state.marketState.expectedBehavior}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.LightGray
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Synthesis Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(FormatUtils.parseColor(state.consensusColorHex).copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    val consensusDisplayText = if (state.consensusState == "NEUTRAL" && state.confidencePct >= 65) {
                        "NEUTRAL (${state.mechanicsBias} LEAN)"
                    } else {
                        state.consensusState
                    }
                    Text(
                        text = consensusDisplayText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormatUtils.parseColor(state.consensusColorHex)
                    )
                }

                Text(
                    text = "${state.confidencePct}% Confidence (${state.confidenceLabel})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (state.confidenceLabel) {
                        "HIGH" -> GreenPositive
                        "MEDIUM" -> GoldNeutral
                        else -> GrayText
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Mechanics Bias & Conviction
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "Mechanics Bias: ${state.mechanicsBias}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (state.mechanicsBias) {
                        "BULLISH" -> GreenPositive
                        "BEARISH" -> CoralNegative
                        else -> GrayText
                    }
                )
                Text(
                    text = "Trade Conviction: ${state.tradeConviction}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (state.tradeConviction) {
                        "HIGH" -> GreenPositive
                        "MEDIUM" -> GoldNeutral
                        else -> GrayText
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Intent & Inv vs Flow
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Intent: ", fontSize = 11.sp, color = GrayText)
                Text(state.intentState, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FormatUtils.parseColor(state.intentColorHex))
            }
            Text(state.intentDescription, fontSize = 10.sp, color = Color.LightGray)

            Spacer(modifier = Modifier.height(6.dp))

            Text("Inv vs Flow: ${state.invVsFlowLabel} [${state.invVsFlowBias}]", fontSize = 10.sp, color = GrayText)

            Spacer(modifier = Modifier.height(8.dp))

            // Narrative box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.3f), shape = RoundedCornerShape(4.dp))
                    .padding(8.dp)
            ) {
                Text(state.narrative, fontSize = 10.sp, color = Color.LightGray)
            }

            // Expandable Debug Drawer
            val drawerLines = mutableListOf(
                "Score Breakdown   : SMPE: ${state.debugState.smpeScore}/30 | OI: ${state.debugState.oiScore}/25 | OF: ${state.debugState.ofScore}/20 | MOM: ${state.debugState.momentumScore}/15 | PERS: ${state.debugState.persistenceScore}/10",
                "High Conf Tier: 75 | Current Score: ${state.confidencePct} | Distance: ${String.format(java.util.Locale.US, "%+d", state.confidencePct - 75)}",
                "Med Conf Tier : 45 | Current Score: ${state.confidencePct} | Distance: ${String.format(java.util.Locale.US, "%+d", state.confidencePct - 45)}",
                "SMPE Override     : ${state.debugState.isSmpeOverride}",
                "Consensus History : Size: ${state.debugState.memoryHistorySize} events",
                "Last Consensus    : ${state.lastConsensusText}"
            )

            if (state.consensusHistoryLog.isNotEmpty()) {
                drawerLines.add("--- CONSENSUS TRANSITION HISTORY LOG ---")
                state.consensusHistoryLog.take(5).forEachIndexed { idx, entry ->
                    drawerLines.add("#${idx + 1} $entry")
                }
            }

            DebugDrawer(
                isExpanded = isDebugExpanded,
                title = "CARD 8 CONSENSUS SCORE DIAGNOSTICS",
                lines = drawerLines
            )
        }
    }
}
