package com.siam.perpradar.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.data.model.Card3SmpeState
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.CoralNegative
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.theme.GreenPositive
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun SmpeCard(
    state: Card3SmpeState,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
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
                    text = "3. SMART MONEY POSITION ENGINE",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color.White
                )
                Row {
                    IconButton(onClick = onMoveUp, modifier = Modifier.size(24.dp)) { Text("▲", fontSize = 11.sp, color = GrayText) }
                    IconButton(onClick = onMoveDown, modifier = Modifier.size(24.dp)) { Text("▼", fontSize = 11.sp, color = GrayText) }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Badges row: Dominance & Regime
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .background(FormatUtils.parseColor(state.dominanceColorHex).copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = state.dominanceLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormatUtils.parseColor(state.dominanceColorHex)
                    )
                }

                Box(
                    modifier = Modifier
                        .background(FormatUtils.parseColor(state.regimeColorHex).copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "REGIME: ${state.regimeLabel}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = FormatUtils.parseColor(state.regimeColorHex)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Capital values & deltas
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Long Capital", fontSize = 11.sp, color = GrayText)
                    Text("\$" + FormatUtils.formatVol(state.longCapital), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = GreenPositive)
                    Text(FormatUtils.formatPct(state.longCapitalDeltaPct), fontSize = 10.sp, color = if (state.longCapitalDeltaPct >= 0) GreenPositive else CoralNegative)
                }
                Column {
                    Text("Short Capital", fontSize = 11.sp, color = GrayText)
                    Text("\$" + FormatUtils.formatVol(state.shortCapital), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = CoralNegative)
                    Text(FormatUtils.formatPct(state.shortCapitalDeltaPct), fontSize = 10.sp, color = if (state.shortCapitalDeltaPct >= 0) GreenPositive else CoralNegative)
                }
                Column {
                    Text("Net Inventory", fontSize = 11.sp, color = GrayText)
                    Text("\$" + FormatUtils.formatVol(state.netInventory), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (state.netInventory >= 0) GreenPositive else CoralNegative)
                    Text("Capital Ratio: " + String.format(java.util.Locale.US, "%.2fx", state.capitalRatio), fontSize = 10.sp, color = GrayText)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(String.format(java.util.Locale.US, "Inv Momentum: %+.2f%%", state.inventoryMomentum), fontSize = 10.sp, color = GrayText)
                Text(String.format(java.util.Locale.US, "Position Spread: %+.1f%%", state.positioningSpread), fontSize = 10.sp, color = GrayText)
            }
        }
    }
}
