package com.shennarwp.wheel.core.model

import kotlinx.serialization.Serializable

/** From harmless to severe. */
enum class WeatherKind(val label: String) {
    CLEAR("Clear"),
    PARTLY_CLOUDY("Partly cloudy"),
    OVERCAST("Overcast"),
    FOG("Fog"),
    DRIZZLE("Drizzle"),
    RAIN("Rain"),
    FREEZING_RAIN("Freezing rain"),
    SNOW("Snow"),
    THUNDERSTORM("Thunderstorm"),
}

/** The weather around the car in the hour of [atUtcMs]. The [code] is one of the WMO. */
@Serializable
data class WeatherReading(
    val atUtcMs: Long,
    val temperatureC: Double,
    val precipitationMm: Double,
    val snowfallCm: Double,
    val windKmh: Double,
    val code: Int,
) {
    val kind: WeatherKind
        get() = when (code) {
            0, 1 -> WeatherKind.CLEAR
            2 -> WeatherKind.PARTLY_CLOUDY
            45, 48 -> WeatherKind.FOG
            51, 53, 55 -> WeatherKind.DRIZZLE
            56, 57, 66, 67 -> WeatherKind.FREEZING_RAIN
            61, 63, 65, 80, 81, 82 -> WeatherKind.RAIN
            71, 73, 75, 77, 85, 86 -> WeatherKind.SNOW
            95, 96, 99 -> WeatherKind.THUNDERSTORM
            else -> WeatherKind.OVERCAST
        }
}

/** The weather at the start, in the middle and at the end of a trip, or less for a short one. Never without a reading. */
@Serializable
data class TripWeather(val readings: List<WeatherReading>) {
    val minTemperatureC: Double get() = readings.minOf { it.temperatureC }
    val maxTemperatureC: Double get() = readings.maxOf { it.temperatureC }
    val averageTemperatureC: Double get() = readings.map { it.temperatureC }.average()
    val maxWindKmh: Double get() = readings.maxOf { it.windKmh }

    /** The most severe weather on the way. */
    val kind: WeatherKind get() = readings.maxOf { it.kind }

    /** All kinds of weather on the way, the most severe first. */
    val kinds: List<WeatherKind> get() = readings.map { it.kind }.distinct().sortedDescending()
}
