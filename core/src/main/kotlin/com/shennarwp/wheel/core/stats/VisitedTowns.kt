package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.recording.AddressParts
import java.time.LocalDate

/** A town in which trips started or ended. The [point] is in the middle of where they did. */
data class Town(val name: String, val countryCode: String?, val point: GeoPoint, val tripCount: Int, val first: LocalDate, val last: LocalDate)

object VisitedTowns {
    /** Places with the same name that are further apart are different towns. */
    private const val SAME_TOWN_METERS = 30_000.0

    /** What follows the name of a town in that of a district: "-Innenstadt II" or " West". */
    private val district = Regex("""-.+|[ -](?:Nord|Ost|Süd|West|Mitte)\b.*""")

    private class Visits(val name: String, var countryCode: String?) {
        val points = mutableListOf<GeoPoint>()
        val trips = mutableMapOf<String, LocalDate>()
        val middle get() = GeoPoint(points.map { it.lat }.average(), points.map { it.lng }.average())
    }

    /** The towns in the addresses of [trips], those of the most trips first. The [ends] are the first and the last point of each trip by its id. */
    fun of(trips: List<Trip>, ends: Map<String, Pair<GeoPoint, GeoPoint>>): List<Town> {
        val byName = mutableMapOf<String, MutableList<Visits>>()
        fun visit(trip: Trip, address: String?, point: GeoPoint) {
            if (address == null || AddressParts.isOnlyAName(address)) return
            val parts = AddressParts.of(address)
            val name = parts.city?.ifBlank { null } ?: return
            val known = byName.getOrPut(name.lowercase()) { mutableListOf() }
            val town = known.firstOrNull { Geodesic.distanceMeters(it.points.first(), point) < SAME_TOWN_METERS }
                ?: Visits(name, parts.countryCode).also { known += it }
            town.countryCode = town.countryCode ?: parts.countryCode
            town.points += point
            town.trips[trip.id] = trip.localDate
        }
        trips.forEach { trip ->
            val (start, end) = ends[trip.id] ?: return@forEach
            visit(trip, trip.startAddress, start)
            visit(trip, trip.endAddress, end)
        }
        return withoutDistricts(byName.values.flatten())
            .map { Town(it.name, it.countryCode, it.middle, it.trips.size, it.trips.values.min(), it.trips.values.max()) }
            .sortedWith(compareByDescending<Town> { it.tripCount }.thenBy { it.name })
    }

    /** Counts the visits to a district as visits to its town, if that is known too. */
    private fun withoutDistricts(all: List<Visits>): List<Visits> {
        val towns = mutableListOf<Visits>()
        all.sortedBy { it.name.length }.forEach { visits ->
            val town = towns.firstOrNull {
                visits.name.startsWith(it.name, ignoreCase = true) &&
                    district.matches(visits.name.drop(it.name.length)) &&
                    Geodesic.distanceMeters(it.points.first(), visits.points.first()) < SAME_TOWN_METERS
            }
            if (town == null) {
                towns += visits
            } else {
                town.points += visits.points
                town.trips += visits.trips
            }
        }
        return towns
    }
}
