package com.shennarwp.wheel.ui

import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatDistance(meters: Double): String = when {
    meters >= 1_000.0 -> String.format(Locale.ROOT, "%.1f km", meters / 1_000.0)
    else -> String.format(Locale.ROOT, "%.0f m", meters)
}

fun formatSpeed(kmh: Double): String = String.format(Locale.ROOT, "%.0f km/h", kmh)

fun formatDuration(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0L)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val secs = total % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, secs)
    }
}

private val tripDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
private val monthNames = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

fun formatTripStart(trip: Trip): String {
    val local = Instant.ofEpochMilli(trip.startUtcMs)
        .atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60))
    return tripDateFormatter.format(local)
}

data class TripMonthGroup(
    val key: String,
    val label: String,
    val trips: List<Trip>,
)

private fun tripYearMonth(trip: Trip): YearMonth {
    val local = Instant.ofEpochMilli(trip.startUtcMs)
        .atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60))
    return YearMonth.from(local)
}

fun groupTripsByMonth(trips: List<Trip>): List<TripMonthGroup> {
    val grouped = linkedMapOf<YearMonth, MutableList<Trip>>()
    for (trip in trips.sortedByDescending { it.startUtcMs }) {
        grouped.getOrPut(tripYearMonth(trip)) { mutableListOf() }.add(trip)
    }
    val entries = grouped.entries.toList()
    val spansMultipleYears = entries.map { it.key.year }.distinct().size > 1
    var previousYear: Int? = null
    return entries.mapIndexed { index, (month, monthTrips) ->
        val showYear = (index == 0 && spansMultipleYears) ||
            (previousYear != null && previousYear != month.year)
        previousYear = month.year
        val monthName = monthNames[month.monthValue - 1]
        TripMonthGroup(
            key = month.toString(),
            label = if (showYear) "$monthName ${month.year}" else monthName,
            trips = monthTrips,
        )
    }
}

fun formatVehicleName(vehicle: Vehicle): String =
    vehicle.nickname.ifBlank {
        listOf(vehicle.make, vehicle.model)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { vehicle.id }
    }

fun formatOdometerKm(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else String.format(Locale.ROOT, "%.1f", value)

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
