package com.siam.perpradar.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.exporter.TelemetryExporter
import com.siam.perpradar.ui.theme.CardBackground
import com.siam.perpradar.ui.theme.GoldNeutral
import com.siam.perpradar.ui.theme.GrayText

@Composable
fun ExportDialog(
    symbol: String,
    onGetAiReport: () -> String,
    onGetCsvData: () -> String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isCsvMode by remember { mutableStateOf(false) }

    val reportText = remember(isCsvMode) {
        if (isCsvMode) onGetCsvData() else onGetAiReport()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📤 EXPORT ${symbol.uppercase()} TELEMETRY", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
            }
        },
        text = {
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isCsvMode,
                        onClick = { isCsvMode = false },
                        label = { Text("AI TEXT REPORT (.TXT)", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isCsvMode,
                        onClick = { isCsvMode = true },
                        label = { Text("TIME-SERIES CSV", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(Color(0xFF181A1F))
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = reportText,
                        color = Color(0xFFE2E8F0),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val fileName = if (isCsvMode) "perp_radar_${symbol.lowercase()}_telemetry.csv" else "perp_radar_${symbol.lowercase()}_report.txt"
                        val mime = if (isCsvMode) "text/csv" else "text/plain"
                        TelemetryExporter.shareFile(context, reportText, fileName, mime)
                    }
                ) {
                    Text("SHARE 📤", fontSize = 10.sp)
                }
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Perp Radar Export", reportText)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied to clipboard!", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("COPY 📋", fontSize = 10.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", color = GrayText, fontSize = 11.sp)
            }
        }
    )
}
