package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Fueling
import java.time.LocalDate

/** A fill-up with the distance since the one before, and what was used since the last full [tank] if that is known. */
data class FuelEntry(val fueling: Fueling, val km: Double?, val tank: FuelTank?) {
    val litersPer100Km: Double? get() = tank?.litersPer100Km
}

/**
 * The fill-ups of one vehicle. Consumption is worked out from one full tank to the next, over all fill-ups in between.
 * The totals only cover what a consumption is known for.
 */
class FuelLog(fuelings: List<Fueling>) {
    /** From the oldest to the newest. */
    val entries: List<FuelEntry>

    val liters: Double
    val km: Double

    init {
        // Since the last full tank. The distance is null once a part of it is unknown.
        var open = emptyList<Fueling>()
        var openKm: Double? = 0.0
        var openSince = LocalDate.MIN
        var previous: Fueling? = null
        entries = fuelings.sortedWith(Order).map { fueling ->
            val before = previous
            previous = fueling
            val driven = fueling.tripKm ?: before?.odometerKm?.let { from -> fueling.odometerKm?.minus(from) }?.takeIf { it > 0.0 }
            if (before == null || fueling.isStart) {
                openSince = fueling.date
                open = emptyList()
                openKm = 0.0
                return@map FuelEntry(fueling, driven, null)
            }
            open = open + fueling
            openKm = driven?.let { openKm?.plus(it) }
            if (!fueling.isFull) return@map FuelEntry(fueling, driven, null)
            val tank = openKm?.takeIf { it > 0.0 }?.let { FuelTank(open, it, openSince) }
            openSince = fueling.date
            open = emptyList()
            openKm = 0.0
            FuelEntry(fueling, driven, tank)
        }
        liters = entries.sumOf { it.tank?.liters ?: 0.0 }
        km = entries.sumOf { it.tank?.km ?: 0.0 }
    }

    /** All fuel over the whole distance, so that long stretches count for more. */
    val litersPer100Km: Double? = if (km > 0.0) liters / km * 100 else null

    private companion object {
        val Order = compareBy<Fueling>({ it.epochDay }, { it.odometerKm ?: 0.0 })
    }
}
