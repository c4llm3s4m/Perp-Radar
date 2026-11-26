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
import com.siam.perpradar.data.model.Card1MultiTierState
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun MultiTierPositioningCard(
    state: Card1MultiTierState,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "1. MULTI-TIER POSITIONING",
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

            // Smart Money Sentiment Chip
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(
                            FormatUtils.parseColor(state.smartMoneySentimentColor).copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Smart Money Sentiment: ", fontSize = 11.sp, color = Color.White)
                    Text(
                        text = state.smartMoneySentiment,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = FormatUtils.parseColor(state.smartMoneySentimentColor)
                    )
                }

                if (state.consistencyNote.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(state.consistencyNote, fontSize = 10.sp, color = Color.LightGray)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3 Ratios
            RatioRow("Retail Account L/S", state.retailLsRatio, state.retailClassification)
            RatioRow("Whale Account L/S", state.whaleAccountRatio, state.whaleAccountClassification)
            RatioRow("Whale Position L/S", state.whalePositionRatio, state.whalePositionClassification)
        }
    }
}

@Composable
private fun RatioRow(label: String, ratio: Double, classification: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = GrayText)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(String.format(java.util.Locale.US, "%.2f", ratio), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
            Spacer(modifier = Modifier.width(6.dp))
            Text("[$classification]", fontSize = 10.sp, color = GrayText)
        }
    }
}
