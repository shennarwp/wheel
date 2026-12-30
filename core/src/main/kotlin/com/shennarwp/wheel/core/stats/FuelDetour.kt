package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.FuelOffer

/** What a vehicle usually takes at a station, and what it uses. */
data class FuelUse(val liters: Double, val litersPer100Km: Double)

/** Null if there is too little to go by. */
fun FuelLog.usualUse(): FuelUse? = FuelUse(usualLiters() ?: return null, litersPer100Km ?: return null)

/** Filling up at a station instead of the [nearest] one: what the fuel costs [less], and what the way of [extraKm] there and back costs. */
data class FuelDetour(val nearest: FuelOffer, val less: Double, val extraKm: Double, val driving: Double) {
    /** Negative if the nearest station is the better choice. */
    val saving: Double get() = less - driving
}

/**
 * Null for a closed station and for the [nearest] one itself. [fartherByRoad] is how many metres longer the way to this
 * station is. It can be negative, as the nearest one is only the nearest as the crow flies. Without it, it is estimated.
 */
fun FuelOffer.detourFrom(nearest: FuelOffer, use: FuelUse, fartherByRoad: Double? = null): FuelDetour? {
    if (station.isOpen == false || station.id == nearest.station.id) return null
    val farther = fartherByRoad ?: ((distanceMeters - nearest.distanceMeters).coerceAtLeast(0.0) * ROADS)
    val extraKm = farther / 1_000 * 2
    val less = (nearest.price.perLiter - price.perLiter) * use.liters
    return FuelDetour(nearest, less, extraKm, extraKm * use.litersPer100Km / 100 * price.perLiter)
}

/** Those that save the most first, and closed stations last. The [nearest] one saves nothing. */
fun List<FuelOffer>.bestFirst(nearest: FuelOffer, use: FuelUse): List<FuelOffer> = sortedWith(
    compareBy<FuelOffer> { it.station.isOpen == false }.thenByDescending { it.detourFrom(nearest, use)?.saving ?: 0.0 }.thenBy { it.distanceMeters },
)

/** Roads are about this much longer than the way as the crow flies. */
private const val ROADS = 1.3
