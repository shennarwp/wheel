package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

/** The trips of one calendar month, by the local date on which each trip started. */
data class MonthSummary(
    val month: YearMonth,
    val tripCount: Int,
    val meters: Double,
    val seconds: Double,
    /** Distance of the month before, or null if it has no trips. */
    val previousMeters: Double?,
) {
    companion object {
        private const val HOUR = 9

        private fun month(trip: Trip): YearMonth =
            YearMonth.from(Instant.ofEpochMilli(trip.startUtcMs).atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60)))

        /** Null if there are no trips in the [month]. */
        fun of(month: YearMonth, allTrips: List<Trip>): MonthSummary? {
            val trips = allTrips.filter { month(it) == month }
            if (trips.isEmpty()) return null
            val previous = allTrips.filter { month(it) == month.minusMonths(1) }
            return MonthSummary(
                month = month,
                tripCount = trips.size,
                meters = trips.sumOf { it.stats?.distanceMeters ?: 0.0 },
                seconds = trips.sumOf { it.stats?.durationSeconds ?: 0.0 },
                previousMeters = previous.takeIf { it.isNotEmpty() }?.sumOf { it.stats?.distanceMeters ?: 0.0 },
            )
        }

        /** The next first of a month in the morning, when the month before can be summed up. */
        fun nextTime(now: LocalDateTime): LocalDateTime {
            val thisMonth = now.toLocalDate().withDayOfMonth(1).atTime(HOUR, 0)
            return if (now.isBefore(thisMonth)) thisMonth else thisMonth.plusMonths(1)
        }
    }
}
