package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** The trips of one calendar year, by the local date on which each trip started. */
data class YearReview(
    val year: Int,
    val trips: List<Trip>,
    val meters: Double,
    val seconds: Double,
    val daysDriven: Int,
    val longest: Trip?,
    val busiestDay: Pair<LocalDate, Double>?,
    val metersByMonth: List<Double>,
    /** Number of trips by country code. A trip through several countries counts for each of them. */
    val countries: List<Pair<String, Int>>,
    /** Distance of the year before, or null if it has no trips. */
    val previousMeters: Double?,
) {
    companion object {
        private val Trip.meters: Double get() = stats?.distanceMeters ?: 0.0

        private fun date(trip: Trip): LocalDate =
            Instant.ofEpochMilli(trip.startUtcMs).atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60)).toLocalDate()

        /**
         * The year whose review is in season on [today]: from 1 December, while its last trips still count, until
         * 10 January of the next year.
         */
        fun inSeason(today: LocalDate): Int? = when {
            today.monthValue == 12 -> today.year
            today.monthValue == 1 && today.dayOfMonth <= 10 -> today.year - 1
            else -> null
        }

        /** Years with at least one trip, newest first. */
        fun years(trips: List<Trip>): List<Int> = trips.map { date(it).year }.distinct().sortedDescending()

        fun of(year: Int, allTrips: List<Trip>): YearReview {
            val trips = allTrips.filter { date(it).year == year }
            val previous = allTrips.filter { date(it).year == year - 1 }
            val byDay = trips.groupBy(::date).mapValues { (_, day) -> day.sumOf { it.meters } }
            return YearReview(
                year = year,
                trips = trips,
                meters = trips.sumOf { it.meters },
                seconds = trips.sumOf { it.stats?.durationSeconds ?: 0.0 },
                daysDriven = byDay.size,
                longest = trips.maxByOrNull { it.meters },
                busiestDay = byDay.maxByOrNull { it.value }?.toPair(),
                metersByMonth = List(12) { month -> trips.filter { date(it).monthValue == month + 1 }.sumOf { it.meters } },
                countries = trips.flatMap { it.countries.distinct() }.groupingBy { it }.eachCount().toList()
                    .sortedByDescending { it.second },
                previousMeters = previous.takeIf { it.isNotEmpty() }?.sumOf { it.meters },
            )
        }
    }
}
