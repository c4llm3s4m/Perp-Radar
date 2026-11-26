package com.siam.perpradar.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.GrayText

val CARD_NAMES = mapOf(
    1 to "1. Multi-Tier Positioning",
    2 to "2. Positioning Ratio",
    3 to "3. Smart Money Position Engine",
    4 to "4. Open Interest (Live)",
    5 to "5. Funding Rate & Basis",
    6 to "6. OI Flow Regime (Live Delta)",
    7 to "7. Order Flow Regime (Wyckoff V3.5)",
    8 to "8. Flow Consensus Engine",
    9 to "9. Cumulative Volume Delta (CVD)"
)

@Composable
fun CardVisibilityDialog(
    cardOrder: List<Int>,
    hiddenCards: Set<Int>,
    onToggleVisibility: (Int) -> Unit,
    onMoveCard: (Int, Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text("👁 MANAGE CARDS & ORDER", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
        },
        text = {
            Column(modifier = Modifier.heightIn(max = 350.dp)) {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(cardOrder) { cardId ->
                        val isVisible = !hiddenCards.contains(cardId)
                        val name = CARD_NAMES[cardId] ?: "Card $cardId"

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Checkbox(
                                    checked = isVisible,
                                    onCheckedChange = { onToggleVisibility(cardId) }
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(name, fontSize = 11.sp, color = if (isVisible) Color.White else GrayText)
                            }
                            Row {
                                IconButton(onClick = { onMoveCard(cardId, true) }, modifier = Modifier.size(24.dp)) { Text("▲", fontSize = 11.sp, color = GrayText) }
                                IconButton(onClick = { onMoveCard(cardId, false) }, modifier = Modifier.size(24.dp)) { Text("▼", fontSize = 11.sp, color = GrayText) }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.fillMaxWidth().height(34.dp)
                ) {
                    Text("⚙ RESET TO DEFAULT LAYOUT", fontSize = 10.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("DONE", color = Color.White)
            }
        }
    )
}
