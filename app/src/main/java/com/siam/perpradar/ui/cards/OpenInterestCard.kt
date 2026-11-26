package com.siam.perpradar.ui.cards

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
import com.siam.perpradar.data.model.Card4OpenInterestState
import com.siam.perpradar.ui.components.SparklineChart
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun OpenInterestCard(
    state: Card4OpenInterestState,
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
                    text = "4. OPEN INTEREST (LIVE)",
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Total OI (Contracts)", fontSize = 11.sp, color = GrayText)
                    Text(FormatUtils.formatVol(state.totalOiContracts), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Notional Value ($)", fontSize = 11.sp, color = GrayText)
                    Text("\$" + FormatUtils.formatVol(state.totalOiNotional), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            SparklineChart(points = state.oiSparklinePoints)
        }
    }
}
