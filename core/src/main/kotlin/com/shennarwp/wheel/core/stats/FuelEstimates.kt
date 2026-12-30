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

/** The share of the tank at which it is time for a fill-up. */
const val LOW_TANK = 0.25

/**
 * About how far it is to the next fill-up from [odometerKm]: until a tank of [tankLiters] is low, or without its size, until
 * it is as empty as usual. Zero once it is time, and null if there is too little to go by.
 */
fun FuelLog.kmToNextFillUp(odometerKm: Double?, tankLiters: Double? = null): Double? {
    val consumption = litersPer100Km ?: return null
    val toFill = tankLiters?.times(1 - LOW_TANK) ?: usualLiters() ?: return null
    return ((toFill - (litersMissing(odometerKm) ?: return null)) / consumption * 100).coerceAtLeast(0.0)
}

/**
 * About how much of the tank is left at [odometerKm], from 0 to 1. Without [tankLiters], the largest fill-up stands for the
 * size of the tank, which is a bit larger in fact. Null if there is too little to go by.
 */
fun FuelLog.tankLeft(odometerKm: Double?, tankLiters: Double? = null): Double? {
    if (tankLiters == null && usualLiters() == null) return null
    val size = tankLiters ?: entries.filter { it.fueling.isFull }.maxOf { it.fueling.liters }
    return (1 - (litersMissing(odometerKm) ?: return null) / size).coerceIn(0.0, 1.0)
}

/** Without a fill-up for long, nothing can be said about the tank. */
fun FuelLog.isUpToDate(today: LocalDate): Boolean = entries.lastOrNull()?.fueling?.date?.let { it > today.minusDays(300) } == true

/** What was used since the last full tank and not filled up again. */
private fun FuelLog.litersMissing(odometerKm: Double?): Double? {
    val consumption = litersPer100Km ?: return null
    val lastFull = entries.indexOfLast { it.fueling.isFull }
    val since = entries.drop(lastFull + 1).map { it.fueling }
    if (odometerKm == null || since.any { it.isStart }) return null
    val driven = odometerKm - (entries.getOrNull(lastFull)?.fueling?.odometerKm ?: return null)
    return if (driven < 0.0) null else driven * consumption / 100 - since.sumOf { it.liters }
}

/** How much the last full tanks usually took, so what was missing from them. Null if there is too little to go by. */
fun FuelLog.usualLiters(): Double? {
    val liters = entries.filter { it.tank != null }.takeLast(RECENT).map { it.fueling.liters }.sorted()
    if (liters.size < 2) return null
    return (liters[(liters.size - 1) / 2] + liters[liters.size / 2]) / 2
}

private const val RECENT = 10
