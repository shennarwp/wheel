package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.WeatherReading
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** The service takes no more requests for now. */
class WeatherLimitException : Exception("Too many weather requests")

/**
 * Looks up the weather of trips at Open-Meteo, which needs no key. It only gets to know positions rounded to
 * about 10 km, and dates.
 */
class OpenMeteoProvider(
    private val transport: HttpTransport = UrlConnectionHttpTransport,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    /** Null if the service has no weather for the trip. Fails without a connection. */
    fun weatherOf(trip: Trip): TripWeather? {
        val stops = stopsOf(trip)
        if (stops.isEmpty()) return null
        val places = stops.map { it.place }.distinct()
        val from = stops.minOf { it.hourUtcMs }
        val to = stops.maxOf { it.hourUtcMs }
        if (from < FIRST_UTC_MS || to > nowProvider() + DAY_MS) return null
        val answers = request(places, from, to)
        val readings = stops.mapNotNull { stop ->
            answers.getOrNull(places.indexOf(stop.place))?.hourly?.readingAt(stop.hourUtcMs)
        }
        return if (readings.isEmpty()) null else TripWeather(readings)
    }

    private fun request(places: List<GeoPoint>, fromMs: Long, toMs: Long): List<WeatherResponse> {
        // The archive lags a few days behind, and the forecast only goes back three months.
        val endpoint = if (nowProvider() - fromMs > ARCHIVED_AFTER_MS) ARCHIVE_ENDPOINT else FORECAST_ENDPOINT
        fun list(value: (GeoPoint) -> Double) = places.joinToString(",") { String.format(Locale.ROOT, "%.1f", value(it)) }
        val url = "$endpoint?latitude=${list { it.lat }}&longitude=${list { it.lng }}" +
            "&start_date=${dateOf(fromMs)}&end_date=${dateOf(toMs)}" +
            "&hourly=temperature_2m,precipitation,snowfall,wind_speed_10m,weather_code&timeformat=unixtime"
        val response = transport.execute(HttpRequest(url, "GET", mapOf("Accept" to "application/json"), null))
        if (response.statusCode == 429) throw WeatherLimitException()
        check(response.statusCode in 200..299) { "Open-Meteo HTTP ${response.statusCode}: ${response.body.take(200)}" }
        // One place comes alone, several come in a list.
        val answer = json.parseToJsonElement(response.body)
        return if (answer is JsonArray) answer.map { json.decodeFromJsonElement(it) } else listOf(json.decodeFromJsonElement(answer))
    }

    private data class Stop(val place: GeoPoint, val hourUtcMs: Long)

    private fun stopsOf(trip: Trip): List<Stop> {
        val points = trip.allPoints
        if (points.isEmpty()) return emptyList()
        val middleMs = points.first().timestampMs / 2 + points.last().timestampMs / 2
        val middle = points.minBy { abs(it.timestampMs - middleMs) }
        return listOf(points.first(), middle, points.last()).map {
            Stop(GeoPoint(round(it.lat), round(it.lng)), Math.floorDiv(it.timestampMs + HOUR_MS / 2, HOUR_MS) * HOUR_MS)
        }.distinct()
    }

    // Adding zero turns -0.0 into 0.0.
    private fun round(degrees: Double) = (degrees * 10).roundToLong() / 10.0 + 0.0

    private fun dateOf(utcMs: Long) = Instant.ofEpochMilli(utcMs).atOffset(ZoneOffset.UTC).toLocalDate()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val ARCHIVED_AFTER_MS = 10 * DAY_MS

        /** 1940-01-01, where the archive starts. */
        const val FIRST_UTC_MS = -946_771_200_000L
        const val ARCHIVE_ENDPOINT = "https://archive-api.open-meteo.com/v1/archive"
        const val FORECAST_ENDPOINT = "https://api.open-meteo.com/v1/forecast"
        val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class WeatherResponse(val hourly: HourlyWeather = HourlyWeather())

@Serializable
private data class HourlyWeather(
    val time: List<Long> = emptyList(),
    @SerialName("temperature_2m")
    val temperature: List<Double?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    val snowfall: List<Double?> = emptyList(),
    @SerialName("wind_speed_10m")
    val wind: List<Double?> = emptyList(),
    @SerialName("weather_code")
    val code: List<Int?> = emptyList(),
) {
    fun readingAt(utcMs: Long): WeatherReading? {
        val index = time.indexOf(utcMs / 1_000)
        return WeatherReading(
            atUtcMs = utcMs,
            temperatureC = temperature.getOrNull(index) ?: return null,
            precipitationMm = precipitation.getOrNull(index) ?: return null,
            snowfallCm = snowfall.getOrNull(index) ?: 0.0,
            windKmh = wind.getOrNull(index) ?: return null,
            code = code.getOrNull(index) ?: return null,
        )
    }
}
