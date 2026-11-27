package com.siam.perpradar.data.model

class SymbolSession(val symbol: String) {
    val createdAtMs: Long = System.currentTimeMillis()
    val snapshotBuffer = ArrayDeque<FlowSnapshot>()
    val tradeSnapshotBuffer = ArrayDeque<TradeSnapshot>()
    val smartMoneySnapshotBuffer = ArrayDeque<SmartMoneySnapshot>()
    val volumeHistoryBuffer = ArrayDeque<Double>() // rolling 20 total volume
    val tfWindowBuffers = mutableMapOf<String, ArrayDeque<OrderFlowSnapshot>>()
    val dirEffBuffers = mutableMapOf<String, ArrayDeque<Double>>()
    val memoryHistoryList = ArrayDeque<ConsensusLogEntry>() // max 5

    // Cached raw API data
    @Volatile var premiumIndex: PremiumIndexResponse? = null
    @Volatile var openInterestHist: List<OpenInterestHistResponse> = emptyList()
    @Volatile var takerLongShort: List<TakerLongShortRatioResponse> = emptyList()
    @Volatile var globalLongShort: List<GlobalLongShortRatioResponse> = emptyList()
    @Volatile var topTraderAccount: List<TopTraderLongShortRatioResponse> = emptyList()
    @Volatile var topTraderPosition: List<TopTraderLongShortRatioResponse> = emptyList()
    @Volatile var klines: List<KlineCandle> = emptyList()

    // Active live price updated from ws kline or trade
    @Volatile var livePrice: Double = 0.0

    fun addTradeSnapshot(trade: TradeSnapshot) {
        synchronized(this) {
            tradeSnapshotBuffer.addLast(trade)
            livePrice = trade.price
            val cutoff = trade.timestampMs - 3_600_000L // 1 hour retain
            while (tradeSnapshotBuffer.isNotEmpty() && tradeSnapshotBuffer.first().timestampMs < cutoff) {
                tradeSnapshotBuffer.removeFirst()
            }
        }
    }

    fun addFlowSnapshot(snapshot: FlowSnapshot) {
        synchronized(this) {
            snapshotBuffer.addLast(snapshot)
            // Limit to 500 snapshots
            while (snapshotBuffer.size > 500) {
                snapshotBuffer.removeFirst()
            }
        }
    }

    fun addSmartMoneySnapshot(snapshot: SmartMoneySnapshot) {
        synchronized(this) {
            val last = smartMoneySnapshotBuffer.lastOrNull()
            if (last == null ||
                last.longPositionPct != snapshot.longPositionPct ||
                last.shortPositionPct != snapshot.shortPositionPct ||
                last.totalNotionalOI != snapshot.totalNotionalOI ||
                (snapshot.timestampMs - last.timestampMs) >= 60_000L
            ) {
                smartMoneySnapshotBuffer.addLast(snapshot)
                while (smartMoneySnapshotBuffer.size > 200) {
                    smartMoneySnapshotBuffer.removeFirst()
                }
            }
        }
    }

    fun addConsensusLog(entry: ConsensusLogEntry) {
        synchronized(this) {
            if (memoryHistoryList.isEmpty() || memoryHistoryList.last().stateStr != entry.stateStr) {
                memoryHistoryList.addLast(entry)
                while (memoryHistoryList.size > 5) {
                    memoryHistoryList.removeFirst()
                }
            }
        }
    }

    fun addVolumeHistory(vol: Double) {
        synchronized(this) {
            volumeHistoryBuffer.addLast(vol)
            while (volumeHistoryBuffer.size > 20) {
                volumeHistoryBuffer.removeFirst()
            }
        }
    }

    fun getVolumeHistory(): List<Double> {
        return synchronized(this) {
            volumeHistoryBuffer.toList()
        }
    }

    fun addTfWindowSnapshot(tf: String, snapshot: OrderFlowSnapshot) {
        synchronized(this) {
            val buf = tfWindowBuffers.getOrPut(tf) { ArrayDeque() }
            buf.addLast(snapshot)
            while (buf.size > 50) {
                buf.removeFirst()
            }
        }
    }

    fun getTfWindowSnapshots(tf: String): List<OrderFlowSnapshot> {
        return synchronized(this) {
            tfWindowBuffers[tf]?.toList() ?: emptyList()
        }
    }

    fun addDirEff(tf: String, dirEff: Double) {
        synchronized(this) {
            val buf = dirEffBuffers.getOrPut(tf) { ArrayDeque() }
            buf.addLast(dirEff)
            while (buf.size > 50) {
                buf.removeFirst()
            }
        }
    }

    fun getDirEffHistory(tf: String): List<Double> {
        return synchronized(this) {
            dirEffBuffers[tf]?.toList() ?: emptyList()
        }
    }

    fun getTradeSnapshotsInWindow(windowMs: Long, nowMs: Long = System.currentTimeMillis()): List<TradeSnapshot> {
        val cutoff = nowMs - windowMs
        return synchronized(this) {
            tradeSnapshotBuffer.filter { it.timestampMs >= cutoff }
        }
    }

    fun getSnapshotList(): List<FlowSnapshot> {
        return synchronized(this) {
            snapshotBuffer.toList()
        }
    }

    fun getSmartMoneySnapshotList(): List<SmartMoneySnapshot> {
        return synchronized(this) {
            smartMoneySnapshotBuffer.toList()
        }
    }

    fun getConsensusLogList(): List<ConsensusLogEntry> {
        return synchronized(this) {
            memoryHistoryList.toList()
        }
    }
}
