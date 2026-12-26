package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The [trips] of a day or a week that begins on [from]. */
data class TripPeriod(val from: LocalDate, val trips: List<Trip>) {
    val meters: Double get() = trips.sumOf { it.stats?.distanceMeters ?: 0.0 }
}

/** The best of a list of trips. A trip belongs to the local date on which it started, and weeks begin on Monday. */
data class TripRecords(
    val longestDay: TripPeriod?,
    val longestWeek: TripPeriod?,
    /** The trip with the longest time at the wheel between two stops. */
    val longestDrive: Trip?,
    /** The trip through the most countries, or null if none left its country. */
    val mostCountries: Trip?,
) {
    companion object {
        fun of(trips: List<Trip>): TripRecords = TripRecords(
            longestDay = longest(trips) { it.localDate },
            longestWeek = longest(trips) { it.localDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) },
            longestDrive = trips.filter { driveSeconds(it) > 0.0 }.maxByOrNull(::driveSeconds),
            mostCountries = trips.filter { it.countries.distinct().size > 1 }.maxByOrNull { it.countries.distinct().size },
        )

        private fun longest(trips: List<Trip>, startOf: (Trip) -> LocalDate): TripPeriod? =
            trips.groupBy(startOf).map { (from, some) -> TripPeriod(from, some) }.filter { it.meters > 0.0 }.maxByOrNull { it.meters }

        private fun driveSeconds(trip: Trip): Double = trip.stats?.drive?.longestDriveSeconds ?: 0.0
    }
}
