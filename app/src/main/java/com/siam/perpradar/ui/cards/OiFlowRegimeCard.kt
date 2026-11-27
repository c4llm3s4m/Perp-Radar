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
import com.siam.perpradar.data.model.Card6OiFlowRegimeState
import com.siam.perpradar.ui.components.DebugDrawer
import com.siam.perpradar.ui.components.DebugToggleButton
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun OiFlowRegimeCard(
    state: Card6OiFlowRegimeState,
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
                    text = "6. OI FLOW REGIME (LIVE DELTA)",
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

            // Main Badge & Description
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(FormatUtils.parseColor(state.regimeColorHex).copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = state.activeRegime,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormatUtils.parseColor(state.regimeColorHex)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .background(FormatUtils.parseColor(state.leverageColorHex).copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "LEVERAGE: ${state.leverageEnvironment}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormatUtils.parseColor(state.leverageColorHex)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Strength: ${state.strengthLevel} • ${state.cvdConfirmation}",
                    fontSize = 10.sp,
                    color = GrayText
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(state.description, fontSize = 11.sp, color = Color.LightGray)

            if (state.exitClassification.isApplicable) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            FormatUtils.parseColor(state.exitClassification.colorHex).copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(8.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "EXIT CLASSIFICATION: ${state.exitClassification.classification}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = FormatUtils.parseColor(state.exitClassification.colorHex)
                            )
                            Text(
                                text = "Violence: ${state.exitClassification.violenceScore}/100 | Conf: ${state.exitClassification.confidencePct}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = FormatUtils.parseColor(state.exitClassification.colorHex)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = state.exitClassification.narrative,
                            fontSize = 10.sp,
                            color = Color.LightGray
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(String.format(java.util.Locale.US, "Price Delta: %+.2f%%", state.windowPriceDeltaPct), fontSize = 11.sp, color = GrayText)
                val formattedOiDelta = (if (state.oiDeltaContracts >= 0) "+" else "-") + FormatUtils.formatVol(kotlin.math.abs(state.oiDeltaContracts))
                Text(String.format(java.util.Locale.US, "OI Delta: %s (%+.2f%%)", formattedOiDelta, state.oiDeltaPercent), fontSize = 11.sp, color = GrayText)
            }

            // Expandable Debug Drawer
            val pMargin = kotlin.math.abs(state.debugState.priceDeltaPct) - state.debugState.priceThresholdPct
            val oiMargin = kotlin.math.abs(state.debugState.oiDeltaPct) - state.debugState.oiThresholdPct

            val drawerLines = mutableListOf(
                "Anchor Age        : ${state.debugState.anchorAgeMs} ms",
                "OI Gate           : 0.25% | Current: ${String.format(java.util.Locale.US, "%.4f%%", kotlin.math.abs(state.debugState.oiDeltaPct))} | Distance: ${String.format(java.util.Locale.US, "%+.4f%%", oiMargin)}",
                "Price Gate        : 0.15% | Current: ${String.format(java.util.Locale.US, "%.4f%%", kotlin.math.abs(state.debugState.priceDeltaPct))} | Distance: ${String.format(java.util.Locale.US, "%+.4f%%", pMargin)}",
                "Leverage Env      : ${state.leverageEnvironment} (Score: ${state.leverageScore}/100 | OI Pctile50: ${String.format(java.util.Locale.US, "%.1f%%", state.oiPercentile50)})",
                "Snapshot Buffer Sz: ${state.debugState.snapshotBufferSize}"
            )

            if (state.exitClassification.isApplicable) {
                drawerLines.add("--- LAYER 2 EXIT VIOLENCE DIAGNOSTICS ---")
                drawerLines.add("Classification    : ${state.exitClassification.classification} (Violence: ${state.exitClassification.violenceScore}/100 | Conf: ${state.exitClassification.confidencePct}%)")
                drawerLines.add("Score Breakdown   : ${state.exitClassification.scoreBreakdown.joinToString(" | ")}")
                drawerLines.add("Support Conditions: ${state.exitClassification.supportingConditions.joinToString(" | ")}")
            }

            DebugDrawer(
                isExpanded = isDebugExpanded,
                title = "CARD 6 DIAGNOSTICS",
                lines = drawerLines
            )
        }
    }
}
