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
import com.siam.perpradar.data.model.Card5FundingState
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.CoralNegative
import com.siam.perpradar.ui.theme.GoldNeutral
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.theme.GreenPositive
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun FundingRateCard(
    state: Card5FundingState,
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
                    text = "5. FUNDING RATE & MARK/INDEX BASIS",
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

            // Funding Chip & Countdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(GoldNeutral.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(state.crowdingStatus, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldNeutral)
                }
                Text("Next Funding: ${state.countdownText}", fontSize = 11.sp, color = GrayText)
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Rates
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Funding Rate (8h)", fontSize = 11.sp, color = GrayText)
                    Text(
                        text = String.format(java.util.Locale.US, "%+.4f%%", state.fundingRatePct),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (state.fundingRatePct >= 0) GreenPositive else CoralNegative
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Annualized Funding", fontSize = 11.sp, color = GrayText)
                    Text(
                        text = String.format(java.util.Locale.US, "%+.2f%%", state.annualizedFundingPct),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (state.annualizedFundingPct >= 0) GreenPositive else CoralNegative
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Prices & Basis
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Mark: ${FormatUtils.formatPrice(state.markPrice)}", fontSize = 11.sp, color = GrayText)
                Text("Index: ${FormatUtils.formatPrice(state.indexPrice)}", fontSize = 11.sp, color = GrayText)
                val basisFmt = if (state.markPrice < 1.0) "Basis: %+.5f (%+.4f%%)" else "Basis: %+.2f (%+.4f%%)"
                Text(
                    text = String.format(java.util.Locale.US, basisFmt, state.markIndexBasis, state.markIndexBasisPct),
                    fontSize = 11.sp,
                    color = if (state.markIndexBasis >= 0) GreenPositive else CoralNegative
                )
            }
        }
    }
}
