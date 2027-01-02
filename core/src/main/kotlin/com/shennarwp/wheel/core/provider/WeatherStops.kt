package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.WeatherReading
import kotlin.math.abs
import kotlin.math.roundToLong

/** Where and when the weather of a trip is looked up: the rounded [place] and hour of a [point] of its route. */
internal class WeatherStop(val point: TrackPoint) {
    val place = GeoPoint(round(point.lat), round(point.lng))
    val hourUtcMs = Math.floorDiv(point.timestampMs + HOUR_MS / 2, HOUR_MS) * HOUR_MS

    // Adding zero turns -0.0 into 0.0.
    private fun round(degrees: Double) = (degrees * 10).roundToLong() / 10.0 + 0.0

    companion object {
        const val HOUR_MS = 3_600_000L

        /** The start, the middle and the end, or less of them if they are in the same place and hour. */
        fun of(trip: Trip): List<WeatherStop> {
            val points = trip.allPoints
            if (points.isEmpty()) return emptyList()
            val middleMs = points.first().timestampMs / 2 + points.last().timestampMs / 2
            val middle = points.minBy { abs(it.timestampMs - middleMs) }
            return listOf(points.first(), middle, points.last()).map(::WeatherStop).distinctBy { it.place to it.hourUtcMs }
        }
    }
}

/** The points of the route that the weather of this trip is from. A reading is left out if its point is unclear. */
fun Trip.weatherAlongRoute(): List<Pair<TrackPoint, WeatherReading>> {
    val readings = weather?.readings.orEmpty()
    val stops = WeatherStop.of(this)
    if (readings.size == stops.size) return stops.map { it.point }.zip(readings)
    // The service had no weather for some of them.
    return readings.mapNotNull { reading -> stops.singleOrNull { it.hourUtcMs == reading.atUtcMs }?.let { it.point to reading } }
}

/** The weather at the start of the route, and where another kind of weather follows. */
fun Trip.weatherChanges(): List<Pair<TrackPoint, WeatherReading>> {
    val all = weatherAlongRoute()
    return all.filterIndexed { index, (_, reading) -> index == 0 || reading.kind != all[index - 1].second.kind }
}
