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
import com.siam.perpradar.data.model.Card7OrderFlowRegimeState
import com.siam.perpradar.ui.components.DebugDrawer
import com.siam.perpradar.ui.components.DebugToggleButton
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.CoralNegative
import com.siam.perpradar.ui.theme.GoldNeutral
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.theme.GreenPositive
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun OrderFlowRegimeCard(
    state: Card7OrderFlowRegimeState,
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
                    text = "7. ORDER FLOW REGIME (WYCKOFF V3.5)",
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

            // Main Regime Badge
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
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${state.persistenceLabel} • ${state.momentumLabel}",
                    fontSize = 10.sp,
                    color = GrayText
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(state.effortVsResult, fontSize = 11.sp, color = Color.LightGray)
            Spacer(modifier = Modifier.height(4.dp))
            Text(state.regimeComment, fontSize = 11.sp, color = Color.LightGray)

            Spacer(modifier = Modifier.height(8.dp))

            // Transition Signal / Defense State
            if (state.transitionSignal != "NONE" || state.defenseState != "NONE") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (state.transitionSignal != "NONE") {
                        Text("⚡ TRANSITION: ${state.transitionSignal}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldNeutral)
                    }
                    if (state.defenseState != "NONE") {
                        Text("🛡 DEFENSE: ${state.defenseState}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldNeutral)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Delta & Volume Split
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val formattedNetDelta = (if (state.netDelta >= 0) "+" else "-") + FormatUtils.formatVol(kotlin.math.abs(state.netDelta))
                Text(
                    text = String.format(java.util.Locale.US, "Net Delta: %s (%+.1f%%)", formattedNetDelta, state.deltaPct),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (state.netDelta >= 0) GreenPositive else CoralNegative
                )
                Text(
                    text = String.format(java.util.Locale.US, "Buy: %s | Sell: %s", FormatUtils.formatVol(state.buyVolume), FormatUtils.formatVol(state.sellVolume)),
                    fontSize = 11.sp,
                    color = GrayText
                )
            }

            // Expandable Debug Drawer
            val deltaMargin = kotlin.math.abs(state.deltaPct) - state.debugState.trigger
            val priceMargin = kotlin.math.abs(state.priceDeltaPct) - state.debugState.absMax
            DebugDrawer(
                isExpanded = isDebugExpanded,
                title = "CARD 7 WYCKOFF DIAGNOSTICS",
                lines = listOf(
                    "TF Scaling Config : AbsMax: ${state.debugState.absMax} | VacMin: ${state.debugState.vacMin} | Trig: ${state.debugState.trigger}% | Scale: ${state.debugState.scaleFactor}",
                    "Delta Trig        : ${state.debugState.trigger}% | Current: ${String.format(java.util.Locale.US, "%.2f%%", kotlin.math.abs(state.deltaPct))} | Distance: ${String.format(java.util.Locale.US, "%+.2f%%", deltaMargin)}",
                    "AbsMax Gate       : ${state.debugState.absMax}% | Current: ${String.format(java.util.Locale.US, "%.2f%%", kotlin.math.abs(state.priceDeltaPct))} | Distance: ${String.format(java.util.Locale.US, "%+.2f%%", priceMargin)}",
                    "Effort vs 20-Avg  : EffortRatio: ${String.format(java.util.Locale.US, "%.2fx", state.debugState.effortRatio)} | Avg20Vol: ${FormatUtils.formatVol(state.debugState.avg20Vol)}",
                    "Flow Efficiency   : ${String.format(java.util.Locale.US, "%.4f", state.debugState.flowEfficiency)} [${state.flowEfficiencyLabel}]",
                    "Dir Efficiency    : ${String.format(java.util.Locale.US, "%+.4f", state.debugState.directionalEfficiency)} [${state.directionalEfficiencyBias}]",
                    "3w Slopes         : EffSlope: ${String.format(java.util.Locale.US, "%+.4f", state.debugState.effSlope)} | VolSlope: ${String.format(java.util.Locale.US, "%+.4f", state.debugState.volSlope)}",
                    "Buffer Telemetry  : Persistence: ${state.debugState.persistenceCount}w | TradeSnapshots: ${state.debugState.tradeBufferSize}"
                )
            )
        }
    }
}
