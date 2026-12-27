package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.DriveFigures
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.WeatherReading
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class TripRecordsTest {
    private fun trip(id: String, utc: String, km: Double, countries: List<String> = listOf("DE"), driveSeconds: Double? = null) = Trip(
        id = id,
        startUtcMs = Instant.parse(utc).toEpochMilli(),
        startUtcOffsetMinutes = 60,
        countries = countries,
        stats = TripStats(distanceMeters = km * 1_000, drive = driveSeconds?.let { DriveFigures(longestDriveSeconds = it) }),
    )

    @Test
    fun findsTheBestDayWeekDriveAndTrip() {
        val records = TripRecords.of(
            listOf(
                // Sunday, 6 December by local time.
                trip("a", "2026-12-06T10:00:00Z", 90.0, driveSeconds = 4_000.0),
                // Already Monday, 7 December by local time.
                trip("b", "2026-12-06T23:30:00Z", 50.0, listOf("DE", "AT", "IT", "AT"), 3_000.0),
                trip("c", "2026-12-07T18:00:00Z", 45.0, listOf("DE", "AT")),
                trip("d", "2026-12-13T18:00:00Z", 10.0),
            ),
        )
        assertEquals(LocalDate.of(2026, 12, 7), records.longestDay!!.from)
        assertEquals(listOf("b", "c"), records.longestDay.trips.map { it.id })
        assertEquals(95_000.0, records.longestDay.meters, 1e-6)
        assertEquals(LocalDate.of(2026, 12, 7), records.longestWeek!!.from)
        assertEquals(listOf("b", "c", "d"), records.longestWeek.trips.map { it.id })
        assertEquals("a", records.longestDrive?.id)
        assertEquals("b", records.mostCountries?.id)
    }

    @Test
    fun findsTheMostExtremeWeather() {
        fun weather(vararg readings: Pair<Double, Double>) = TripWeather(readings.map { (celsius, wind) -> WeatherReading(0, celsius, 0.0, 0.0, wind, 0) })
        val a = trip("a", "2026-01-06T10:00:00Z", 9.0).copy(weather = weather(3.0 to 50.0, -7.0 to 5.0))
        val b = trip("b", "2026-07-06T10:00:00Z", 9.0).copy(weather = weather(31.0 to 10.0))
        val c = trip("c", "2026-07-07T10:00:00Z", 9.0)
        val records = TripRecords.of(listOf(a, b, c))
        assertEquals(listOf("a", "b", "a"), listOf(records.coldest, records.hottest, records.windiest).map { it?.id })
        // Nothing to compare it with.
        assertNull(TripRecords.of(listOf(a, c)).coldest)
    }

    @Test
    fun leavesOutWhatIsUnknown() {
        assertEquals(TripRecords(null, null, null, null), TripRecords.of(emptyList()))
        val records = TripRecords.of(listOf(trip("a", "2026-12-06T10:00:00Z", 0.0)))
        assertNull(records.longestDay)
        assertNull(records.longestDrive)
        assertNull(records.mostCountries)
    }
}
