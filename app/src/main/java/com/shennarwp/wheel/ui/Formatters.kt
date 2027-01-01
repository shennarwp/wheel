package com.shennarwp.wheel.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WeatherKind
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

fun formatDistance(meters: Double): String = when {
    meters >= 1_000.0 -> String.format(Locale.ROOT, "%.1f km", meters / 1_000.0)
    else -> String.format(Locale.ROOT, "%.0f m", meters)
}

fun formatConsumption(litersPer100Km: Double): String = String.format(Locale.ROOT, "%.2f l/100 km", litersPer100Km)

fun formatLiters(liters: Double): String = String.format(Locale.ROOT, "%.2f l", liters)

/** "73.72 €", or another currency by its code. Prices of a litre have three [decimals]. */
fun formatMoney(amount: Double, currency: String, decimals: Int = 2): String =
    String.format(Locale.ROOT, "%.${decimals}f %s", amount, if (currency == "EUR") "€" else currency)

/** "Rain, 7 to 9 °C", with the most severe weather of the trip. */
fun formatWeather(weather: TripWeather): String {
    val low = weather.minTemperatureC.roundToInt()
    val high = weather.maxTemperatureC.roundToInt()
    return "${weather.kind.label}, " + if (low == high) "$low °C" else "$low to $high °C"
}

/** Clear skies show the moon at night. */
internal fun weatherIcon(kind: WeatherKind, isNight: Boolean): ImageVector = when (kind) {
    WeatherKind.CLEAR -> if (isNight) WheelIcons.Moon else WheelIcons.Sun
    WeatherKind.PARTLY_CLOUDY -> if (isNight) WheelIcons.MoonCloud else WheelIcons.SunCloud
    WeatherKind.OVERCAST -> WheelIcons.Cloud
    WeatherKind.FOG -> WheelIcons.Fog
    WeatherKind.DRIZZLE -> WheelIcons.Drizzle
    WeatherKind.RAIN -> WheelIcons.Rain
    WeatherKind.FREEZING_RAIN -> WheelIcons.FreezingRain
    WeatherKind.SNOW -> WheelIcons.Snow
    WeatherKind.THUNDERSTORM -> WheelIcons.Thunder
}

fun formatTemperature(celsius: Double): String = "${celsius.roundToInt()} °C"

fun formatShare(part: Double, all: Double): String = String.format(Locale.ROOT, "%.0f%%", if (all > 0.0) part / all * 100 else 0.0)

fun formatSpeed(kmh: Double): String = String.format(Locale.ROOT, "%.0f km/h", kmh)

fun formatDuration(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0L)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val secs = total % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, secs)
    }
}

/** "2 h 5 min", where seconds don't matter. */
fun formatHours(seconds: Double): String {
    val minutes = (seconds / 60).toLong()
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}

private val tripDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

fun formatTripStart(trip: Trip): String {
    val local = Instant.ofEpochMilli(trip.startUtcMs)
        .atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60))
    return tripDateFormatter.format(local)
}

/** The trip's own title, or one based on the time of day it started. */
fun tripTitle(trip: Trip): String = trip.title.ifBlank {
    when (tripStart(trip).hour) {
        in 5..11 -> "Morning drive"
        in 12..17 -> "Afternoon drive"
        in 18..22 -> "Evening drive"
        else -> "Night drive"
    }
}

/** The title with a place to break the line after each hyphen. Android splits long street names anywhere else. */
fun breakableTitle(trip: Trip): String = tripTitle(trip).replace(Regex("(?<=\\w)-(?=\\w)"), "-\u200B")

fun tripStart(trip: Trip): LocalDateTime = Instant.ofEpochMilli(trip.startUtcMs)
    .atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60))
    .toLocalDateTime()

/** "Today, 10:21", then "Mon, 16:00" within the last week when [short], otherwise "Mon 21 Dec, 15:41". */
fun formatTripDate(trip: Trip, short: Boolean = false, today: LocalDate = LocalDate.now()): String {
    val start = tripStart(trip)
    val date = start.toLocalDate()
    val pattern = when {
        date == today -> "'Today', HH:mm"
        short && date.isAfter(today.minusDays(7)) && date.isBefore(today) -> "EEE, HH:mm"
        date.year == today.year -> "EEE d MMM, HH:mm"
        else -> "d MMM yyyy, HH:mm"
    }
    return DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).format(start)
}

/** A moment on the phone's own clock, such as "Today, 10:21". */
fun formatMoment(utcMs: Long, today: LocalDate = LocalDate.now()): String {
    val time = Instant.ofEpochMilli(utcMs).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val pattern = if (time.toLocalDate() == today) "'Today', HH:mm" else "EEE d MMM, HH:mm"
    return DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).format(time)
}

/** "Mon 21 Dec", with the year unless it is this one. */
fun formatDay(date: LocalDate, today: LocalDate = LocalDate.now()): String =
    DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", Locale.ENGLISH).format(date)

/** A day without its weekday, where there is little room. */
fun formatShortDay(date: LocalDate, today: LocalDate = LocalDate.now()): String = formatDay(date, today).substringAfter(' ')

/** "12 min ago", in the largest unit that fits. */
fun formatAgo(utcMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val minutes = (nowMs - utcMs).coerceAtLeast(0L) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${formatCount((minutes / (24 * 60)).toInt(), "day")} ago"
    }
}

/** "14:32" on the phone's own clock. */
fun formatTime(utcMs: Long): String =
    DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH).format(Instant.ofEpochMilli(utcMs).atZone(ZoneId.systemDefault()))

fun tripMonth(trip: Trip): YearMonth = YearMonth.from(tripStart(trip))

fun formatMonth(month: YearMonth, today: LocalDate = LocalDate.now()): String =
    DateTimeFormatter.ofPattern(if (month.year == today.year) "MMMM" else "MMMM yyyy", Locale.ENGLISH).format(month)

fun formatSeconds(seconds: Int): String =
    if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60} min" else "$seconds s"

fun formatCount(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"

/** The English name of a country, such as "Germany" for "DE". */
fun formatCountry(code: String): String = Locale.Builder().runCatching { setRegion(code).build().getDisplayCountry(Locale.ENGLISH) }
    .getOrNull()?.ifBlank { null } ?: code

fun formatVehicleName(vehicle: Vehicle): String =
    vehicle.nickname.ifBlank {
        listOf(vehicle.make, vehicle.model)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { vehicle.id }
    }

fun formatSignedDuration(seconds: Double): String {
    val sign = if (seconds >= 0.0) "+" else "-"
    return sign + formatDuration(kotlin.math.abs(seconds))
}

private val unsafeFileNameChars = Regex("[^A-Za-z0-9._-]+")

fun formatGpxFileName(trip: Trip): String {
    val base = trip.title.trim()
        .replace(unsafeFileNameChars, "-")
        .trim('-', '.')
        .take(40)
        .takeIf { it.isNotEmpty() }
        ?: "wheel-trip"
    val stamp = formatTripStart(trip).replace(':', '-').replace(' ', '_')
    return "$base-$stamp.gpx"
}
