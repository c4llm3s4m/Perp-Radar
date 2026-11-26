package com.siam.perpradar.data.model

enum class ConnectionMode(val label: String, val intervalMs: Long) {
    AUTO("🌐 AUTO DETECT", 150L),
    BROADBAND("📶 BROADBAND (100ms)", 100L),
    CELLULAR("📱 HOTSPOT / CELLULAR (1000ms)", 1000L);

    companion object {
        fun fromName(name: String?): ConnectionMode {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: AUTO
        }
    }
}
