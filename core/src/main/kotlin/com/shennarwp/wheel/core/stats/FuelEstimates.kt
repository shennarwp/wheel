package com.shennarwp.wheel.core.stats

import java.time.LocalDate

/** The fuel for a distance, and what it cost if a price is known. */
data class FuelEstimate(val liters: Double, val price: Double?, val currency: String)

/**
 * The fuel for [km] on [date]: with the consumption of the tank that was driven on then, or else the average, and at the
 * last price before. Null without a consumption.
 */
fun FuelLog.estimate(km: Double, date: LocalDate): FuelEstimate? {
    val tank = entries.withIndex().firstOrNull { (index, entry) ->
        // The full tank before it is as many fill-ups back as it has itself.
        entry.tank != null && date <= entry.fueling.date && date > entries[index - entry.tank.fuelings.size].fueling.date
    }?.value?.tank
    val consumption = tank?.litersPer100Km ?: litersPer100Km ?: return null
    val priced = entries.map { it.fueling }.filter { it.pricePerLiter != null }
    val paid = priced.lastOrNull { it.date <= date } ?: priced.firstOrNull()
    val liters = km * consumption / 100
    return FuelEstimate(liters, paid?.pricePerLiter?.times(liters), paid?.currency ?: "EUR")
}

/**
 * About how far it is to the next fill-up from [odometerKm], if the tank gets as empty as usual. Zero once it is time, and
 * null if there is too little to go by.
 */
fun FuelLog.kmToNextFillUp(odometerKm: Double?): Double? {
    val consumption = litersPer100Km ?: return null
    val lastFull = entries.indexOfLast { it.fueling.isFull }
    val since = entries.drop(lastFull + 1).map { it.fueling }
    if (odometerKm == null || since.any { it.isStart }) return null
    val driven = odometerKm - (entries.getOrNull(lastFull)?.fueling?.odometerKm ?: return null)
    if (driven < 0.0) return null
    val usual = usualLiters() ?: return null
    return ((usual + since.sumOf { it.liters }) / consumption * 100 - driven).coerceAtLeast(0.0)
}

/** How much the last full tanks usually took, so what was missing from them. Null if there is too little to go by. */
fun FuelLog.usualLiters(): Double? {
    val liters = entries.filter { it.tank != null }.takeLast(RECENT).map { it.fueling.liters }.sorted()
    if (liters.size < 2) return null
    return (liters[(liters.size - 1) / 2] + liters[liters.size / 2]) / 2
}

private const val RECENT = 10
