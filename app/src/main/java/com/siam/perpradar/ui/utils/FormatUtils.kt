package com.siam.perpradar.ui.utils

import androidx.compose.ui.graphics.Color
import java.util.Locale

object FormatUtils {

    fun formatPrice(price: Double): String {
        return if (price < 1.0) {
            String.format(Locale.US, "$%.5f", price)
        } else {
            String.format(Locale.US, "$%,.2f", price)
        }
    }

    fun formatPct(pct: Double): String {
        return String.format(Locale.US, "%+.2f%%", pct)
    }

    fun formatVol(vol: Double): String {
        return when {
            vol >= 1_000_000_000 -> String.format(Locale.US, "%.2fB", vol / 1_000_000_000.0)
            vol >= 1_000_000 -> String.format(Locale.US, "%.2fM", vol / 1_000_000.0)
            vol >= 1_000 -> String.format(Locale.US, "%.2fK", vol / 1_000.0)
            else -> String.format(Locale.US, "%.2f", vol)
        }
    }

    fun parseColor(hex: String, fallback: Color = Color.Gray): Color {
        return try {
            val clean = if (hex.startsWith("#")) hex else "#$hex"
            val parsedInt = android.graphics.Color.parseColor(clean)
            Color(parsedInt)
        } catch (e: Exception) {
            fallback
        }
    }
}
