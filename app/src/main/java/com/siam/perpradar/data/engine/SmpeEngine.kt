package com.siam.perpradar.data.engine

import com.siam.perpradar.data.model.Card3SmpeState
import com.siam.perpradar.data.model.SmartMoneySnapshot
import com.siam.perpradar.data.model.SymbolSession

object SmpeEngine {

    fun computeState(session: SymbolSession): Card3SmpeState {
        val topPosList = session.topTraderPosition
        val latestOI = session.openInterestHist.lastOrNull()
        val currentPrice = session.livePrice

        val topPos = topPosList.lastOrNull() ?: return Card3SmpeState()
        val longAccountPct = topPos.effectiveLong
        val shortAccountPct = topPos.effectiveShort

        val totalNotionalOI = if ((latestOI?.oiNotionalDouble ?: 0.0) > 0) {
            latestOI!!.oiNotionalDouble
        } else {
            (latestOI?.oiContractsDouble ?: 0.0) * currentPrice
        }

        val longCapital = totalNotionalOI * longAccountPct
        val shortCapital = totalNotionalOI * shortAccountPct
        val capitalRatio = if (shortCapital > 0) longCapital / shortCapital else 0.0
        val netInventory = longCapital - shortCapital

        // Seed buffer if empty from topTraderPosition paired with openInterestHist
        var snapshots = session.getSmartMoneySnapshotList()
        if (snapshots.isEmpty() && topPosList.isNotEmpty()) {
            topPosList.forEach { tp ->
                val matchingOi = session.openInterestHist.minByOrNull { kotlin.math.abs(it.timestamp - tp.timestamp) }
                val notionalOI = if ((matchingOi?.oiNotionalDouble ?: 0.0) > 0) {
                    matchingOi!!.oiNotionalDouble
                } else {
                    (matchingOi?.oiContractsDouble ?: 0.0) * currentPrice
                }
                session.addSmartMoneySnapshot(
                    SmartMoneySnapshot(
                        timestampMs = tp.timestamp,
                        longPositionPct = tp.effectiveLong,
                        shortPositionPct = tp.effectiveShort,
                        price = currentPrice,
                        totalNotionalOI = notionalOI
                    )
                )
            }
            snapshots = session.getSmartMoneySnapshotList()
        }

        // Baseline lookback: find previous distinct snapshot
        val baseline = snapshots.findLast { snap ->
            snap.longPositionPct != longAccountPct || snap.shortPositionPct != shortAccountPct
        } ?: snapshots.firstOrNull() ?: SmartMoneySnapshot(
            timestampMs = System.currentTimeMillis(),
            longPositionPct = longAccountPct,
            shortPositionPct = shortAccountPct,
            price = currentPrice,
            totalNotionalOI = totalNotionalOI
        )

        val baselineLongCapital = baseline.totalNotionalOI * baseline.longPositionPct
        val baselineShortCapital = baseline.totalNotionalOI * baseline.shortPositionPct
        val baselinePrice = baseline.price

        val longCapitalDeltaPct = if (baselineLongCapital > 0) ((longCapital - baselineLongCapital) / baselineLongCapital) * 100.0 else 0.0
        val shortCapitalDeltaPct = if (baselineShortCapital > 0) ((shortCapital - baselineShortCapital) / baselineShortCapital) * 100.0 else 0.0
        val inventoryMomentum = longCapitalDeltaPct - shortCapitalDeltaPct
        val positioningSpread = (longAccountPct * 100.0) - (shortAccountPct * 100.0)
        val smpePriceDeltaPct = if (baselinePrice > 0) ((currentPrice - baselinePrice) / baselinePrice) * 100.0 else 0.0

        // Dominance
        val (domLabel, domColor) = when {
            capitalRatio < 0.70 -> "BEAR DOMINANCE" to "#EF4444"
            capitalRatio <= 1.30 -> "BALANCED" to "#9CA3AF"
            capitalRatio <= 3.00 -> "BULL DOMINANCE" to "#10B981"
            capitalRatio <= 5.00 -> "STRONG BULL DOMINANCE" to "#00C853"
            capitalRatio <= 10.00 -> "SPONSORED RALLY" to "#22C55E"
            else -> "EXTREME SPONSORSHIP" to "#00E676"
        }

        // Regime
        val (regLabel, regColor) = when {
            longCapitalDeltaPct >= 0.20 && shortCapitalDeltaPct <= -0.10 && smpePriceDeltaPct > 0.10 ->
                "SPONSORED_RALLY" to "#10B981"
            longCapitalDeltaPct >= 0.20 && smpePriceDeltaPct in -0.25..0.75 ->
                "ACCUMULATION" to "#3B82F6"
            longCapitalDeltaPct <= -0.60 && (shortCapitalDeltaPct >= 0.20 || smpePriceDeltaPct < -0.20) ->
                "ABANDONMENT" to "#EF4444"
            longCapitalDeltaPct <= -0.20 && smpePriceDeltaPct in -0.25..0.50 ->
                "DISTRIBUTION" to "#F97316"
            else ->
                "NEUTRAL" to "#9CA3AF"
        }

        // Record current snapshot ONLY if empty or values changed
        val lastSnap = snapshots.lastOrNull()
        if (lastSnap == null || lastSnap.longPositionPct != longAccountPct || lastSnap.shortPositionPct != shortAccountPct) {
            session.addSmartMoneySnapshot(
                SmartMoneySnapshot(
                    timestampMs = System.currentTimeMillis(),
                    longPositionPct = longAccountPct,
                    shortPositionPct = shortAccountPct,
                    price = currentPrice,
                    totalNotionalOI = totalNotionalOI
                )
            )
        }

        return Card3SmpeState(
            dominanceLabel = domLabel,
            dominanceColorHex = domColor,
            regimeLabel = regLabel,
            regimeColorHex = regColor,
            longCapital = longCapital,
            shortCapital = shortCapital,
            netInventory = netInventory,
            capitalRatio = capitalRatio,
            longCapitalDeltaPct = longCapitalDeltaPct,
            shortCapitalDeltaPct = shortCapitalDeltaPct,
            inventoryMomentum = inventoryMomentum,
            positioningSpread = positioningSpread,
            longPositionPct = longAccountPct * 100.0,
            shortPositionPct = shortAccountPct * 100.0,
            smpePriceDeltaPct = smpePriceDeltaPct
        )
    }
}
