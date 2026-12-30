package com.shennarwp.wheel.core.model

import com.shennarwp.wheel.core.geo.Geodesic
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** The price of a litre in euros. Not every country says since when it applies. A station can charge less than a [isMaximum] price. */
data class FuelPrice(val perLiter: Double, val sinceUtcMs: Long? = null, val isMaximum: Boolean = false)

/** A petrol station with its current prices. */
data class FuelStation(
    val id: String,
    /** The brand, or else the name. Empty in France, where the service has neither. */
    val name: String,
    val street: String,
    val town: String,
    val point: GeoPoint,
    val prices: Map<FuelGrade, FuelPrice>,
    /** Null if that is not known. */
    val isOpen: Boolean? = null,
)

/** By the price, by the distance, or by what is saved after the detour. */
@Serializable
enum class FuelOrder { CHEAPEST, NEAREST, SAVING }

/** What the user last looked for. Without a [grade], it is the fuel of the default vehicle. */
@Serializable
data class FuelSearch(
    val grade: FuelGrade? = null,
    val radiusKm: Int = 5,
    val openOnly: Boolean = false,
    val order: FuelOrder = FuelOrder.CHEAPEST,
)

/** How a price compares with the others that were found. */
enum class PriceLevel { LOWEST, NORMAL, HIGH }

/** The [price] of a [grade] at a [station]. A closed station has no [level]. */
data class FuelOffer(val station: FuelStation, val grade: FuelGrade, val price: FuelPrice, val distanceMeters: Double, val level: PriceLevel?)

/** The stations around a place that sell the fuel, the cheapest or the nearest first. For [FuelOrder.SAVING], they still have to be sorted. Where there is no Super 95, as at many French stations, Super 98 takes its place. */
fun fuelOffers(stations: List<FuelStation>, from: GeoPoint, grade: FuelGrade, search: FuelSearch, brand: String? = null): List<FuelOffer> {
    val found = stations.mapNotNull { station ->
        val sold = if (grade == FuelGrade.SUPER_95 && grade !in station.prices) FuelGrade.SUPER_98 else grade
        val price = station.prices[sold] ?: return@mapNotNull null
        val distance = Geodesic.distanceMeters(from, station.point)
        val isWanted = distance <= search.radiusKm * 1_000.0 && (!search.openOnly || station.isOpen != false) &&
            (brand == null || station.name.equals(brand, ignoreCase = true))
        if (isWanted) FuelOffer(station, sold, price, distance, null) else null
    }
    // In tenths of a cent, as they are on the signs.
    fun tenths(offer: FuelOffer) = (offer.price.perLiter * 1_000).roundToInt()
    val open = found.filter { it.station.isOpen != false }.map(::tenths).sorted()
    val lowest = open.firstOrNull()
    // Unlike the average, the middle price does not follow a single station on the motorway.
    val middle = open.getOrNull(open.size / 2) ?: 0
    val rated = found.map { offer ->
        val level = when {
            offer.station.isOpen == false -> null
            tenths(offer) == lowest -> PriceLevel.LOWEST
            tenths(offer) >= middle + HIGH_TENTHS -> PriceLevel.HIGH
            else -> PriceLevel.NORMAL
        }
        offer.copy(level = level)
    }
    val byPrice = compareBy(::tenths).thenBy { offer: FuelOffer -> offer.distanceMeters }
    return if (search.order == FuelOrder.NEAREST) rated.sortedBy { it.distanceMeters } else rated.sortedWith(byPrice)
}

/** Three cents above the middle price are a high price. */
private const val HIGH_TENTHS = 30
