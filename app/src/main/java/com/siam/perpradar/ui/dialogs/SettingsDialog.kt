package com.siam.perpradar.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.data.model.ConnectionMode
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.GoldNeutral
import com.siam.perpradar.ui.theme.GrayText

@Composable
fun SettingsDialog(
    currentMode: ConnectionMode,
    isBatteryExempt: Boolean,
    onModeSelected: (ConnectionMode) -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenHyperOsSettings: () -> Unit,
    onExportData: () -> Unit,
    onResetLayout: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text("⚙ SETTINGS & ADVANCED CONTROLS", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
        },
        text = {
            Column {
                Text("Network Connection Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GoldNeutral)
                Spacer(modifier = Modifier.height(4.dp))

                ConnectionMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = (mode == currentMode),
                                onClick = { onModeSelected(mode) }
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (mode == currentMode),
                            onClick = { onModeSelected(mode) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(mode.label, fontSize = 11.sp, color = Color.White)
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 10.dp), color = GrayText.copy(alpha = 0.3f))

                Text("HyperOS & Background Protection", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GoldNeutral)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isBatteryExempt) "Status: EXEMPT 🟢" else "Status: NOT EXEMPT 🔴",
                        fontSize = 11.sp,
                        color = Color.White
                    )
                    Button(
                        onClick = onRequestBatteryExemption,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("EXEMPT", fontSize = 10.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenHyperOsSettings,
                    modifier = Modifier.fillMaxWidth().height(34.dp)
                ) {
                    Text("⚡ HYPEROS AUTOSTART & PERMISSIONS", fontSize = 10.sp)
                }

                Divider(modifier = Modifier.padding(vertical = 10.dp), color = GrayText.copy(alpha = 0.3f))

                Text("Quick Actions", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GoldNeutral)
                Spacer(modifier = Modifier.height(6.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onExportData(); onDismiss() },
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("📤 EXPORT", fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = { onResetLayout(); onDismiss() },
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("⚙ RESET LAYOUT", fontSize = 10.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", color = Color.White)
            }
        }
    )
}
