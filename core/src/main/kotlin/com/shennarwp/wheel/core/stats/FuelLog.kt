package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Fueling

/** A fill-up with the distance since the one before, and the consumption since the last full tank if it is known. */
data class FuelEntry(val fueling: Fueling, val km: Double?, val litersPer100Km: Double?)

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
        var totalLiters = 0.0
        var totalKm = 0.0
        // Since the last full tank. The distance is null once a part of it is unknown.
        var openLiters = 0.0
        var openKm: Double? = 0.0
        var previous: Fueling? = null
        entries = fuelings.sortedWith(Order).map { fueling ->
            val before = previous
            previous = fueling
            val driven = fueling.tripKm ?: before?.odometerKm?.let { from -> fueling.odometerKm?.minus(from) }?.takeIf { it > 0.0 }
            if (before == null || fueling.isStart) {
                openLiters = 0.0
                openKm = 0.0
                return@map FuelEntry(fueling, driven, null)
            }
            openLiters += fueling.liters
            openKm = driven?.let { openKm?.plus(it) }
            if (!fueling.isFull) return@map FuelEntry(fueling, driven, null)
            val since = openKm?.takeIf { it > 0.0 }
            val consumption = since?.let { openLiters / it * 100 }
            if (since != null) {
                totalLiters += openLiters
                totalKm += since
            }
            openLiters = 0.0
            openKm = 0.0
            FuelEntry(fueling, driven, consumption)
        }
        liters = totalLiters
        km = totalKm
    }

    /** All fuel over the whole distance, so that long stretches count for more. */
    val litersPer100Km: Double? = if (km > 0.0) liters / km * 100 else null

    private companion object {
        val Order = compareBy<Fueling>({ it.epochDay }, { it.odometerKm ?: 0.0 })
    }
}
