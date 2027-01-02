package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.WeatherKind
import com.shennarwp.wheel.core.model.WeatherReading
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenMeteoProviderTest {
    private val requests = mutableListOf<String>()

    private fun ms(time: String) = Instant.parse(time).toEpochMilli()

    private fun provider(now: String, status: Int = 200, body: String = "{}") = OpenMeteoProvider(
        transport = {
            requests += it.url
            HttpResponse(status, body)
        },
        nowProvider = { ms(now) },
    )

    private fun trip(vararg points: Triple<String, Double, Double>) = Trip(
        id = "a",
        startUtcMs = ms(points.first().first),
        segments = listOf(TrackSegment(points.map { (time, lat, lng) -> TrackPoint(ms(time), lat, lng) })),
    )

    private fun hours(from: String, temperatures: String, codes: String): String {
        val count = codes.split(",").size
        val times = List(count) { ms(from) / 1_000 + it * 3_600 }.joinToString(",")
        val zeros = List(count) { "0.0" }.joinToString(",")
        return """{"latitude":1.0,"hourly":{"time":[$times],"temperature_2m":[$temperatures],"precipitation":[$zeros],
            "snowfall":[$zeros],"wind_speed_10m":[$zeros],"weather_code":[$codes]}}"""
    }

    @Test
    fun asksOnceForARoundedPlaceAndTakesTheNearestHour() {
        val short = trip(Triple("2024-01-15T08:20:00Z", 52.5163, 13.3777), Triple("2024-01-15T08:28:00Z", 52.5201, 13.4049))
        val weather = provider("2024-06-01T00:00:00Z", body = hours("2024-01-15T07:00:00Z", "1.0,2.5,3.0", "0,61,0")).weatherOf(short)!!
        assertEquals(2.5, weather.readings.single().temperatureC)
        assertEquals(WeatherKind.RAIN, weather.kind)
        val url = requests.single()
        assertTrue(url.startsWith("https://archive-api.open-meteo.com/v1/archive?latitude=52.5&longitude=13.4&start_date=2024-01-15&end_date=2024-01-15&"), url)
    }

    @Test
    fun followsALongTripPastMidnight() {
        val long = trip(
            Triple("2024-01-15T22:00:00Z", 52.5, 13.4),
            Triple("2024-01-15T23:00:00Z", 51.3, 12.4),
            Triple("2024-01-15T23:50:00Z", 50.1, -0.01),
        )
        val body = listOf("5.0,4.0,3.0", "2.0,1.0,0.0", "-1.0,-2.0,-3.0")
            .joinToString(",", "[", "]") { hours("2024-01-15T22:00:00Z", it, "0,3,73") }
        val weather = provider("2024-01-16T08:00:00Z", body = body).weatherOf(long)!!
        assertEquals(listOf(5.0, 1.0, -3.0), weather.readings.map { it.temperatureC })
        assertEquals(-3.0 to 5.0, weather.minTemperatureC to weather.maxTemperatureC)
        assertEquals(WeatherKind.SNOW, weather.kind)
        val url = requests.single()
        assertTrue(url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=52.5,51.3,50.1&longitude=13.4,12.4,0.0&"), url)
        assertTrue("start_date=2024-01-15&end_date=2024-01-16" in url, url)
    }

    @Test
    fun knowsWhereOnTheRouteTheWeatherIsFrom() {
        fun reading(time: String, code: Int) = WeatherReading(ms(time), 1.0, 0.0, 0.0, 0.0, code)
        fun found(trip: Trip) = trip.weatherAlongRoute().map { (point, reading) -> point.lat to reading.code }
        val long = trip(
            Triple("2024-01-15T08:00:00Z", 52.51, 13.4),
            Triple("2024-01-15T08:40:00Z", 52.0, 13.0),
            Triple("2024-01-15T09:00:00Z", 51.33, 12.4),
            Triple("2024-01-15T10:00:00Z", 50.12, 11.0),
        )
        val all = listOf(reading("2024-01-15T08:00:00Z", 0), reading("2024-01-15T09:00:00Z", 61), reading("2024-01-15T10:00:00Z", 73))
        assertEquals(listOf(52.51 to 0, 51.33 to 61, 50.12 to 73), found(long.copy(weather = TripWeather(all))))
        assertEquals(listOf(52.51 to 0, 50.12 to 73), found(long.copy(weather = TripWeather(all - all[1]))))
        fun changes(vararg codes: Int) = long.copy(weather = TripWeather(all.zip(codes.toList()) { reading, code -> reading.copy(code = code) })).weatherChanges().map { it.first.lat }
        assertEquals(listOf(52.51, 51.33, 50.12), changes(0, 61, 73))
        assertEquals(listOf(52.51, 50.12), changes(61, 63, 3))
        assertEquals(listOf(52.51), changes(3, 3, 3))
        // The middle and the end are one place, so one reading stands for both.
        val short = trip(Triple("2024-01-15T08:00:00Z", 52.51, 13.4), Triple("2024-01-15T08:10:00Z", 52.41, 13.4), Triple("2024-01-15T08:20:00Z", 52.42, 13.4))
        assertEquals(listOf(52.51 to 0, 52.41 to 61), found(short.copy(weather = TripWeather(listOf(all[0], all[0].copy(code = 61))))))
        // Two places in the same hour, but the weather of only one of them.
        assertEquals(emptyList(), found(short.copy(weather = TripWeather(all.take(1)))))
        assertEquals(emptyList(), found(long))
    }

    @Test
    fun tellsMissingWeatherFromFailures() {
        val drive = trip(Triple("2024-01-15T08:00:00Z", 52.5, 13.4), Triple("2024-01-15T08:10:00Z", 52.5, 13.4))
        val now = "2024-06-01T00:00:00Z"
        assertNull(provider(now, body = hours("2024-01-15T08:00:00Z", "null", "null")).weatherOf(drive))
        assertFailsWith<WeatherLimitException> { provider(now, status = 429).weatherOf(drive) }
        assertFailsWith<IllegalStateException> { provider(now, status = 500).weatherOf(drive) }
        requests.clear()
        assertNull(provider(now).weatherOf(trip(Triple("1900-01-01T00:00:00Z", 52.5, 13.4))))
        assertNull(provider(now).weatherOf(drive.copy(segments = emptyList())))
        assertEquals(emptyList(), requests)
    }
}
