package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MonthSummaryTest {
    private fun trip(start: String, km: Double) = Trip(
        id = start,
        startUtcMs = Instant.parse(start).toEpochMilli(),
        startUtcOffsetMinutes = 60,
        stats = TripStats(distanceMeters = km * 1_000, durationSeconds = 600.0),
    )

    private val trips = listOf(
        trip("2026-10-10T08:00:00Z", 50.0),
        // Already November on the clock of the trip.
        trip("2026-10-31T23:30:00Z", 10.0),
        trip("2026-11-20T08:00:00Z", 30.0),
        trip("2026-12-01T08:00:00Z", 99.0),
    )

    @Test
    fun sumsUpAMonthByLocalDate() {
        assertEquals(MonthSummary(YearMonth.of(2026, 11), 2, 40_000.0, 1_200.0, 50_000.0), MonthSummary.of(YearMonth.of(2026, 11), trips))
        assertNull(MonthSummary.of(YearMonth.of(2026, 10), trips)?.previousMeters)
        assertNull(MonthSummary.of(YearMonth.of(2026, 9), trips))
    }

    @Test
    fun comesOnTheMorningOfTheFirst() {
        fun after(now: String) = MonthSummary.nextTime(LocalDateTime.parse(now)).toString()
        assertEquals("2027-01-01T09:00", after("2026-12-25T18:00:00"))
        assertEquals("2027-01-01T09:00", after("2027-01-01T08:59:00"))
        assertEquals("2027-02-01T09:00", after("2027-01-01T09:00:00"))
        assertEquals("2027-03-01T09:00", after("2027-02-28T23:59:00"))
    }
}
