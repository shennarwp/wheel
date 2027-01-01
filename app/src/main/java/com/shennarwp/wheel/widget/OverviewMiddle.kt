package com.shennarwp.wheel.widget

import androidx.compose.ui.graphics.vector.ImageVector
import com.shennarwp.wheel.WheelActivity
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.WidgetHighlight
import com.shennarwp.wheel.core.stats.Highlight
import com.shennarwp.wheel.ui.formatConsumption
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatHours
import com.shennarwp.wheel.ui.formatLiters
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatShare
import com.shennarwp.wheel.ui.formatShortDay
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTemperature
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.screens.inTens
import com.shennarwp.wheel.ui.screens.title
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.tripTitle
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

internal val WidgetHighlight.label: String
    get() = when (this) {
        WidgetHighlight.DEFAULT -> "Default"
        WidgetHighlight.LAST_TRIP -> "Last trip"
        WidgetHighlight.LONGEST_TRIP -> "Longest trip"
        WidgetHighlight.LONGEST_DAY -> "Longest day"
        WidgetHighlight.LONGEST_WEEK -> "Longest week"
        WidgetHighlight.LONGEST_DRIVE -> "Longest without a stop"
        WidgetHighlight.MOST_COUNTRIES -> "Most countries in a trip"
        WidgetHighlight.COLDEST_TRIP -> "Coldest trip"
        WidgetHighlight.HOTTEST_TRIP -> "Hottest trip"
        WidgetHighlight.WINDIEST_TRIP -> "Windiest trip"
        WidgetHighlight.MONTH_COMPARISON -> "Compared with last month"
        WidgetHighlight.NEW_ROADS -> "New roads"
        WidgetHighlight.NEXT_MILESTONE -> "Next milestone"
        WidgetHighlight.NIGHT_DRIVING -> "Night driving"
        WidgetHighlight.STANDING_STILL -> "Standing still"
        WidgetHighlight.LAST_TANK -> "Fuel consumption"
        WidgetHighlight.FUEL_COST -> "Fuel cost"
        WidgetHighlight.NEXT_FILL_UP -> "Next fill-up"
        WidgetHighlight.ON_THIS_DAY -> "On this day"
    }

/** The texts for the [highlight], and the routes of its trips. */
internal suspend fun overviewMiddle(highlight: Highlight, today: LocalDate, loadRoute: suspend (Trip) -> List<List<GeoPoint>>): Overview.Middle {
    fun title(kind: WidgetHighlight, isNew: Boolean) = if (isNew) "New ${kind.label.replaceFirstChar { it.lowercase() }}" else kind.label
    suspend fun trip(title: String, trip: Trip, figures: List<String> = trip.figures()): Overview.Middle {
        val day = formatShortDay(trip.localDate, today)
        return Overview.Middle(title, listOf("${tripTitle(trip)}, $day", day), figures, loadRoute(trip), WheelActivity.ACTION_TRIP, tripId = trip.id)
    }
    fun stats(icon: ImageVector, title: String, date: String, vararg figures: String) = Overview.Middle(title, listOf(date), figures.toList(), action = WheelActivity.ACTION_STATS, icon = icon)
    fun fuel(title: String, date: String, vehicleId: String, vararg figures: String) =
        Overview.Middle(title, listOf(date), figures.toList(), action = WheelActivity.ACTION_VEHICLE, vehicleId = vehicleId, icon = WheelIcons.Fuel)
    return when (highlight) {
        is Highlight.News -> trip(highlight.milestone.title, highlight.milestone.trip)
        is Highlight.OfTrip -> {
            val trip = highlight.trip
            if (highlight.kind == WidgetHighlight.LAST_TRIP) {
                val date = formatTripDate(trip, today = today)
                trip(tripTitle(trip), trip).copy(date = listOf(date, date.substringBefore(',')))
            } else {
                trip(title(highlight.kind, highlight.isNew), trip, trip.recordFigures(highlight.kind))
            }
        }
        is Highlight.OfPeriod -> {
            val trips = highlight.period.trips.sortedBy { it.startUtcMs }
            val single = trips.singleOrNull()
            val from = highlight.period.from
            Overview.Middle(
                title = title(highlight.kind, highlight.isNew),
                date = if (highlight.kind == WidgetHighlight.LONGEST_WEEK) listOf("From ${formatDay(from, today)}", "From ${formatShortDay(from, today)}") else listOf(formatDay(from, today), formatShortDay(from, today)),
                figures = listOf(formatDistance(highlight.period.meters), formatCount(trips.size, "trip")),
                route = trips.flatMap { loadRoute(it) },
                action = if (single == null) WheelActivity.ACTION_STATS else WheelActivity.ACTION_TRIP,
                tripId = single?.id,
            )
        }
        is Highlight.MonthComparison -> {
            val more = highlight.meters - highlight.previousMeters
            val sign = if (more < 0) "-" else "+"
            stats(
                WheelIcons.Chart,
                title = if (more < 0) "Less than last month" else "More than last month",
                // Without the year, as it is always the month before.
                date = "Up to ${formatShortDay(highlight.until, highlight.until)}",
                "$sign${wholeKm(abs(more))}",
                "$sign${formatShare(abs(more), highlight.previousMeters)}",
            )
        }
        is Highlight.MonthDistance -> stats(if (highlight.kind == WidgetHighlight.NIGHT_DRIVING) WheelIcons.Moon else WheelIcons.Map, highlight.kind.label, "This month", formatDistance(highlight.meters), formatShare(highlight.meters, highlight.ofMeters))
        is Highlight.Standing -> stats(WheelIcons.Clock, WidgetHighlight.STANDING_STILL.label, "This month", formatHours(highlight.seconds), formatShare(highlight.seconds, highlight.ofSeconds))
        is Highlight.NextDistance -> stats(WheelIcons.Star, WidgetHighlight.NEXT_MILESTONE.label, String.format(Locale.US, "%,d km in total", highlight.km), "${wholeKm(highlight.leftMeters)} to go")
        is Highlight.NextTripCount -> stats(WheelIcons.Star, WidgetHighlight.NEXT_MILESTONE.label, String.format(Locale.US, "%,d trips", highlight.count), "${formatCount(highlight.left, "trip")} to go")
        is Highlight.LastTank -> fuel(WidgetHighlight.LAST_TANK.label, "Tank of ${formatShortDay(highlight.date, today)}", highlight.vehicle.id, formatConsumption(highlight.tank.litersPer100Km))
        is Highlight.FuelCost -> fuel(WidgetHighlight.FUEL_COST.label, "This month", highlight.vehicle.id, formatMoney(highlight.price, highlight.currency), formatLiters(highlight.liters))
        is Highlight.NextFillUp -> {
            val km = inTens(highlight.km)
            fuel(WidgetHighlight.NEXT_FILL_UP.label, formatVehicleName(highlight.vehicle), highlight.vehicle.id, if (km == 0) "Due now" else "In $km km")
        }
        is Highlight.OnThisDay -> trip(if (highlight.years == 1) "A year ago today" else "${highlight.years} years ago today", highlight.trip)
    }
}

private fun wholeKm(meters: Double) = String.format(Locale.US, "%,.0f km", meters / 1_000)

private fun Trip.figures() = listOfNotNull(stats?.let { formatDistance(it.distanceMeters) }, stats?.let { formatHours(it.durationSeconds) })

/** What the trip holds the record for, and then its distance. */
private fun Trip.recordFigures(kind: WidgetHighlight): List<String> {
    fun weather(value: (TripWeather) -> String) = weather?.let(value)
    val record = when (kind) {
        WidgetHighlight.LONGEST_DRIVE -> return stats?.drive?.let { listOf(formatHours(it.longestDriveSeconds), formatDistance(it.longestDriveMeters)) }.orEmpty()
        WidgetHighlight.MOST_COUNTRIES -> "${countries.distinct().size} countries"
        WidgetHighlight.COLDEST_TRIP -> weather { formatTemperature(it.minTemperatureC) }
        WidgetHighlight.HOTTEST_TRIP -> weather { formatTemperature(it.maxTemperatureC) }
        WidgetHighlight.WINDIEST_TRIP -> weather { formatSpeed(it.maxWindKmh) }
        else -> return figures()
    }
    return listOfNotNull(record) + figures().take(1)
}
