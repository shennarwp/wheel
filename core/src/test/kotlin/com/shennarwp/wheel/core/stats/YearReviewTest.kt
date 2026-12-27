package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.WeatherKind
import com.shennarwp.wheel.core.model.WeatherReading
import java.time.Instant
import java.time.LocalDate
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearReviewTest {
    private fun trip(utc: String, km: Double, vararg countries: String, offset: Int = 60) = Trip(
        id = utc,
        startUtcMs = Instant.parse(utc).toEpochMilli(),
        startUtcOffsetMinutes = offset,
        countries = countries.toList(),
        stats = TripStats(distanceMeters = km * 1_000, durationSeconds = km * 60),
    )

    private val trips = listOf(
        trip("2025-06-01T10:00:00Z", 100.0),
        // Already 2026 on the clock in the car.
        trip("2025-12-31T23:30:00Z", 10.0, "DE"),
        trip("2026-07-04T06:00:00Z", 300.0, "DE", "AT"),
        trip("2026-07-04T18:00:00Z", 40.0, "AT"),
        trip("2026-07-09T18:00:00Z", 320.0, "AT"),
    )

    @Test
    fun summarisesAYearByLocalDate() {
        assertEquals(listOf(2026, 2025), YearReview.years(trips))
        val review = YearReview.of(2026, trips)
        assertEquals(4, review.trips.size)
        assertEquals(670_000.0, review.meters)
        assertEquals(3, review.daysDriven)
        assertEquals("2026-07-09T18:00:00Z", review.longest?.id)
        assertEquals(LocalDate.of(2026, 7, 4) to 340_000.0, review.busiestDay)
        assertEquals(listOf(10_000.0, 660_000.0), listOf(review.metersByMonth[0], review.metersByMonth[6]))
        assertEquals(listOf("AT" to 3, "DE" to 2), review.countries)
        assertEquals(100_000.0, review.previousMeters)
    }

    @Test
    fun countsTripsByWeather() {
        fun weather(celsius: Double, vararg codes: Int) = TripWeather(codes.map { WeatherReading(0, celsius, 0.0, 0.0, 0.0, it) })
        val some = trips.mapIndexed { index, trip ->
            when (index) {
                1 -> trip.copy(weather = weather(-3.0, 73, 61, 61))
                2 -> trip.copy(weather = weather(28.0, 61))
                else -> trip
            }
        }
        val year = YearReview.of(2026, some).weather!!
        assertEquals(2, year.known)
        assertEquals(mapOf(WeatherKind.SNOW to 1, WeatherKind.RAIN to 2), year.tripsByKind)
        assertEquals(some[1] to some[2], year.coldest to year.hottest)
        assertNull(YearReview.of(2025, some).weather)
    }

    @Test
    fun isInSeasonAroundTheTurnOfTheYear() {
        fun on(date: String) = YearReview.inSeason(LocalDate.parse(date))
        assertNull(on("2026-11-30"))
        assertEquals(2026, on("2026-12-01"))
        assertEquals(2026, on("2026-12-31"))
        assertEquals(2026, on("2027-01-01"))
        assertEquals(2026, on("2027-01-10"))
        assertNull(on("2027-01-11"))
    }

    @Test
    fun handlesAnEmptyYear() {
        val review = YearReview.of(2024, trips)
        assertEquals(0.0, review.meters)
        assertNull(review.longest)
        assertNull(review.busiestDay)
        assertNull(review.previousMeters)
    }
}
