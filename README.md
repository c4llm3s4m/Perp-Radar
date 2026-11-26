# ⚡ PerpRadar — Real-Time Binance Futures Order Flow & Market Microstructure Analytics Engine

**PerpRadar** is a high-frequency, multi-tiered quantitative market microstructure and order flow analytics application built for Android. It processes real-time tick streams from Binance Futures (`/market/stream`), synthesizes institutional positioning, calculates Wyckoff V3.5 order flow efficiency, evaluates leverage risk environments, and outputs deterministic consensus signals and diagnostic medical-lab-style telemetry reports.

---

## 🏗 System Architecture & Technology Stack

- **Language & Runtime**: Kotlin 2.0+ / JVM 17
- **UI Toolkit**: Jetpack Compose (Material 3, Dark Mode Minimalist Palette)
- **State Management**: `AndroidViewModel` (`MainViewModel`), Thread-Safe `SymbolSession`, `StateFlow`, Atomic `_uiState.update { ... }`
- **Concurrency**: Kotlin Coroutines (`Dispatchers.IO` for REST/WS, `Dispatchers.Default` for calculation engine, `Dispatchers.Main` for UI)
- **Data Ingestion**:
  - **REST API**: Binance Futures API (`https://fapi.binance.com`) for historical klines, open interest history, top-trader ratios, and mark/index basis.
  - **WebSocket API**: Binance Futures Combined Market Stream (`wss://fstream.binance.com/market/stream`) subscribing to `${symbol}@aggTrade` and `${symbol}@kline_${timeframe}`.
- **Thread Safety**: `ConcurrentHashMap` for active symbol sessions, `synchronized(this)` buffers for volume, snapshot, and directional efficiency histories.

---

## 📊 Analytics Engines & Card Inventory

PerpRadar features 9 synchronized real-time cards:

| Card # | Component Name | Description & Calculation Focus | Key Output |
| :---: | :--- | :--- | :--- |
| **1** | **Multi-Tier Positioning** | Fades retail account positioning against top trader (whale) positions; incorporates smart money consistency rationale. | `EXTREMELY_BULLISH`, `BULLISH`, `NEUTRAL`, `BEARISH`, `EXTREMELY_BEARISH` |
| **2** | **Positioning Ratio** | Evaluates real-time Taker Buy/Sell volume ratio vs Global Long/Short account ratio. | Buy/Sell Volume %, L/S Ratio |
| **3** | **SMPE (Smart Money Position Engine)** | Tracks net institutional capital inventory ($ long vs $ short) and inventory momentum ($\Delta\%$). | `ACCUMULATION`, `DISTRIBUTION`, `SPONSORED_RALLY`, `ABANDONMENT` |
| **4** | **Open Interest & Sparkline** | Renders total open interest contracts, USD notional value, and historical sparkline trend. | Total OI Contracts, Notional USD |
| **5** | **Funding Rate & Basis** | Calculates 8-hour funding rate, annualized %, mark/index price basis, and funding countdown timer. | `CROWDED LONGS`, `EXTREME FUNDING`, Basis % |
| **6** | **OI Flow Regime & Leverage Environment** | Measures window OI and price delta; computes composite 0–100 Leverage Score (Funding 45%, OI Elevation 35%, Basis 20%). | `NEW LONGS`, `NEW SHORTS`, `SHORT COVERING`, `LONG LIQUIDATIONS` + `MANIA`, `CROWDED`, `ELEVATED` |
| **7** | **Wyckoff V3.5 Order Flow** | Timeframe-scaled order flow engine evaluating Effort vs Result, Flow Efficiency, Directional Efficiency, and Order Book Defense. | `LONG TRAP`, `SHORT TRAP`, `ASK ABSORPTION`, `BID ABSORPTION`, `EXPANSIVE BUYING/SELLING` |
| **8** | **Flow Consensus Engine** | Unified 100-point scoring model (SMPE 30 + OI 25 + OF 20 + Mom 15 + Persist 10) + Top-Level `MARKET STATE` Synthesis. | Consensus State, Confidence %, Trade Conviction, `MARKET STATE` Summary |
| **9** | **CVD (Cumulative Volume Delta)** | Session cumulative taker volume delta curve and trend slope. | Cumulative Net Taker Volume Delta |

---

## 🚀 How to Build & Run From Scratch

If the environment is ever reset or you need to build the project from clean source, follow these steps:

### Prerequisites
1. **JDK**: Java Development Kit (JDK) 17 or higher.
2. **Android Studio**: Android Studio Koala, Ladybug, or higher.
3. **Android SDK**: API 34 / 35 / 37 (Build Tools `34.0.0` or `35.0.0`).
4. **Gradle**: 8.7+ with Android Gradle Plugin (AGP) 8.5+.

### Build Steps

1. **Clone the Repository**:
   ```bash
   git clone https://github.com/c4llm3s4m/Perp-Radar.git
   cd Perp-Radar
   ```

2. **Verify Gradle & Dependencies**:
   Open the project in Android Studio or verify project files:
   - `build.gradle.kts` (Project root)
   - `app/build.gradle.kts` (App module)

3. **Build the Debug APK**:
   Run the Gradle assemble task from terminal or IDE:
   ```bash
   ./gradlew app:assembleDebug
   ```
   *Windows PowerShell:*
   ```powershell
   .\gradlew.bat app:assembleDebug
   ```

4. **Deploy to Device / Emulator**:
   Ensure a device or emulator is connected via ADB (`adb devices`), then run:
   ```bash
   ./gradlew app:installDebug
   ```
   Or launch directly via ADB:
   ```bash
   adb shell am start -n com.siam.perpradar/.MainActivity
   ```

---

## 🛠 Project Structure & Key Files

```
app/src/main/java/com/siam/perpradar/
├── MainActivity.kt                      # Main UI host, top bar, live telemetry ticker & card list
├── data/
│   ├── engine/
│   │   ├── FlowConsensusEngine.kt       # Master consensus scoring & MARKET STATE synthesis layer
│   │   ├── OiFlowRegimeEngine.kt        # OI & Price delta regime + Leverage Environment risk scoring
│   │   ├── OrderFlowWyckoffEngine.kt    # Wyckoff V3.5 timeframe-scaled order flow engine
│   │   └── SmpeEngine.kt                # Institutional Smart Money Position Engine (SMPE)
│   ├── model/
│   │   ├── BinanceApiModels.kt          # REST & WebSocket DTOs for Binance Futures
│   │   ├── CardStateModels.kt           # Immutable UI state models for all 9 cards & MarketStateSummary
│   │   ├── ConnectionMode.kt            # AUTO (150ms), BROADBAND (100ms), CELLULAR (1000ms) modes
│   │   ├── SymbolSession.kt             # Thread-safe symbol session state, buffers, & synchronized locks
│   │   ├── TelemetrySnapshots.kt        # Trade, Kline, Flow, and OrderFlow snapshot definitions
│   │   └── WatchlistItem.kt             # Symbol watchlist items with dynamic 24h TTL
│   ├── network/
│   │   ├── BinanceDataFetcher.kt        # OkHttp REST client for fapi.binance.com
│   │   └── BinanceWebSocketManager.kt   # OkHttp WebSocket manager for fstream.binance.com/market/stream
│   └── pref/
│       └── CardOrderPreferences.kt      # SharedPreferences for card layout order & visibility
├── exporter/
│   └── TelemetryExporter.kt             # CSV Medical Lab Report & AI Forensic Diagnostic exporter
├── service/
│   └── TelemetryForegroundService.kt    # Android Foreground Service for uninterrupted background websocket ingestion
├── ui/
│   ├── cards/                           # Jetpack Compose UI cards for all 9 telemetry components
│   ├── components/                      # SparklineChart, DebugDrawer, DebugToggleButton
│   ├── dialogs/                         # AddSymbol, CardVisibility, Settings, and Export dialogs
│   ├── theme/                           # Dark mode trading theme colors (Green, Coral, Gold, Blue)
│   ├── utils/                           # FormatUtils (compact numbers, basis, price, ratio formatting)
│   └── viewmodel/
│       └── MainViewModel.kt             # Reactive ViewModel with fast 100ms price emitter & 150ms card throttler
```

---

## ⚙️ Key Engine Logic & Mathematical Rules

### 1. Wyckoff V3.5 Timeframe Scaling Constants
| Timeframe | `absMax` | `vacMin` | `trigger` | `scaleFactor` |
| :---: | :---: | :---: | :---: | :---: |
| **1m** | 0.03% | 0.20% | 15.0% | 1.0 |
| **5m** | 0.07% | 0.45% | 14.0% | 2.2 |
| **15m** | 0.12% | 0.75% | 12.0% | 3.8 |
| **1h** | 0.22% | 1.50% | 10.0% | 7.5 |

### 2. Leverage Environment Scoring (Card 6)
Composite Score (0–100 pts):
- **Funding Rate Component** (Up to 45 pts): >= 0.20% -> 45, >= 0.10% -> 35, >= 0.03% -> 25, > 0.01% -> 12.
- **OI Elevation Percentile** (Up to 35 pts): >= 90th -> 35, >= 75th -> 25, >= 50th -> 15.
- **Mark/Index Basis Component** (Up to 20 pts): >= 0.30% -> 20, >= 0.15% -> 12, >= 0.05% -> 6.
- **Tiers**: `< 20` LOW, `20..39` NORMAL, `40..59` ELEVATED, `60..79` CROWDED, `>= 80` MANIA.

### 3. Flow Consensus Weighted Scoring (Card 8)
Score = SMPE (30) + OI Regime (25) + Order Flow (20) + Momentum (15) + Persistence (10)
- **High Tier**: >= 75%
- **Medium Tier**: 45% - 74%
- **Low Tier**: < 45%

---

## 🔬 Telemetry & Export Formats

### 1. Medical Lab Audit Report (`CSV`)
Generates a structured medical-lab audit table (`--- DIAGNOSTIC_FLAG_AUDIT ---`) with CSV escaping (`"..."`), containing exact distance-to-threshold margins, followed by point-in-time active-candle historical snapshots (`--- TIME_SERIES_HISTORY ---`) to eliminate lookahead leakage.

### 2. AI Forensic Report (`TXT`)
Emits a human-readable text document containing top-level `MARKET STATE` summary, detailed card breakdown, Wyckoff V3.5 efficiency metrics, and raw time-series CSV appendices ready to be pasted directly into LLMs for quantitative market analysis.

---

## 📜 License & Author

- **Author**: Siam ([c4ll.m3.s4m@gmail.com](mailto:c4ll.m3.s4m@gmail.com))
- **Repository**: [github.com/c4llm3s4m/Perp-Radar](https://github.com/c4llm3s4m/Perp-Radar)
- **License**: MIT
