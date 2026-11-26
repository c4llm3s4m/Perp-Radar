package com.siam.perpradar.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.CoralNegative
import com.siam.perpradar.ui.theme.GrayText

@Composable
fun AddSymbolDialog(
    currentCount: Int,
    onAddSymbol: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var textInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text("➕ ADD PERP WATCHLIST CONTRACT", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
        },
        text = {
            Column {
                Text(
                    text = "Capacity: $currentCount / 5 active contracts (24h TTL)",
                    fontSize = 11.sp,
                    color = GrayText
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = textInput,
                    onValueChange = {
                        textInput = it.uppercase()
                        errorMsg = ""
                    },
                    label = { Text("Symbol (e.g. BTC or BTCUSDT)", fontSize = 11.sp) },
                    placeholder = { Text("e.g. BTC", fontSize = 11.sp, color = GrayText) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(errorMsg, color = CoralNegative, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    var clean = textInput.trim().uppercase()
                    if (clean.isEmpty()) {
                        errorMsg = "Symbol cannot be empty"
                        return@Button
                    }
                    if (!clean.endsWith("USDT")) {
                        clean += "USDT"
                    }
                    if (currentCount >= 5) {
                        errorMsg = "Watchlist capacity hard cap reached (max 5)"
                        return@Button
                    }
                    val success = onAddSymbol(clean)
                    if (success) {
                        onDismiss()
                    } else {
                        errorMsg = "Symbol already added or invalid"
                    }
                }
            ) {
                Text("ADD", fontSize = 11.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = GrayText, fontSize = 11.sp)
            }
        }
    )
}
