package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.stats.TripPeriod
import com.shennarwp.wheel.core.stats.TripRecords
import com.shennarwp.wheel.data.TripLookup
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.LinkLabel
import com.shennarwp.wheel.ui.components.OnScreen
import com.shennarwp.wheel.ui.components.OneUiColors
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPopup
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.bottomDivider
import com.shennarwp.wheel.ui.components.card
import com.shennarwp.wheel.ui.components.mutedInk
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.screenGlass
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatShare
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTemperature
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripTitle

/** What was driven between sunset and sunrise. [reading] is the progress while older trips are being worked out. */
@Composable
internal fun NightDriving(trips: List<Trip>, reading: TripLookup?) {
    val known = trips.mapNotNull { it.stats }.filter { it.drive != null }
    if (known.isEmpty() && reading == null) return
    Section("Night driving", Modifier.padding(top = 18.dp), titleOnCard = true) {
        if (reading != null) {
            Reading(reading)
            return@Section
        }
        val meters = known.sumOf { it.drive?.nightMeters ?: 0.0 }
        val all = known.sumOf { it.distanceMeters }
        ValueRow("Share of all km", formatShare(meters, all))
        ValueRow("After sunset", formatDistance(meters))
        ValueRow("Time", formatDuration(known.sumOf { it.drive?.nightSeconds ?: 0.0 }), divider = false)
    }
}

/** How long the car stood at lights, in queues and on breaks during trips. */
@Composable
internal fun StandingStill(trips: List<Trip>, reading: TripLookup?) {
    val known = trips.mapNotNull { it.stats }.filter { it.drive?.standingSeconds != null }
    if (known.isEmpty() && reading == null) return
    Section("Standing still", Modifier.padding(top = 18.dp), titleOnCard = true) {
        if (reading != null) {
            Reading(reading)
            return@Section
        }
        val standing = known.sumOf { it.drive?.standingSeconds ?: 0.0 }
        val all = known.sumOf { it.durationSeconds }
        ValueRow("Share of trip time", formatShare(standing, all))
        ValueRow("Standing", formatDuration(standing))
        ValueRow("Moving", formatDuration(all - standing), divider = false)
    }
}

@Composable
internal fun Reading(progress: TripLookup) =
    Caption("Reading trip ${minOf(progress.done + 1, progress.total)} of ${progress.total}", Modifier.padding(vertical = 8.dp))

private enum class Record { Day, Week }

/** The best of [trips]. Each one opens its trip, or a list of them if there are several. */
@Composable
internal fun Records(trips: List<Trip>, loadRoute: suspend (String) -> List<TrackSegment>, onOpenTrip: (String) -> Unit) {
    val records = remember(trips) { TripRecords.of(trips) }
    // Still open after coming back from one of its trips.
    var opened by rememberSaveable { mutableStateOf<Record?>(null) }
    val rows = buildList {
        fun period(record: Record, label: String, period: TripPeriod, date: String) = add(
            RecordFigure(label, "$date, ${formatCount(period.trips.size, "trip")}", formatDistance(period.meters)) {
                period.trips.singleOrNull()?.let { onOpenTrip(it.id) } ?: run { opened = record }
            },
        )
        records.longestDay?.let { period(Record.Day, "Longest day", it, formatDay(it.from)) }
        records.longestWeek?.let { period(Record.Week, "Longest week", it, "From ${formatDay(it.from)}") }
        records.longestDrive?.let { trip ->
            val drive = trip.stats?.drive ?: return@let
            val detail = "${formatDistance(drive.longestDriveMeters)}, ${formatDay(trip.localDate)}"
            add(RecordFigure("Longest without a stop", detail, formatDuration(drive.longestDriveSeconds)) { onOpenTrip(trip.id) })
        }
        records.mostCountries?.let { trip ->
            val countries = trip.countries.distinct()
            add(RecordFigure("Most countries in a trip", countries.joinToString { formatCountry(it) }, countries.size.toString()) { onOpenTrip(trip.id) })
        }
        fun weather(label: String, trip: Trip?, value: (TripWeather) -> String) {
            val found = trip?.weather ?: return
            add(RecordFigure(label, "${tripTitle(trip)}, ${formatDay(trip.localDate)}", value(found)) { onOpenTrip(trip.id) })
        }
        weather("Coldest trip", records.coldest) { formatTemperature(it.minTemperatureC) }
        weather("Hottest trip", records.hottest) { formatTemperature(it.maxTemperatureC) }
        weather("Windiest trip", records.windiest) { formatSpeed(it.maxWindKmh) }
    }
    if (rows.isEmpty()) return
    Section("Records", Modifier.padding(top = 18.dp), titleOnCard = true) {
        rows.forEachIndexed { index, row -> RecordRow(row, divider = index < rows.lastIndex) }
    }
    val shown = when (opened) {
        Record.Day -> records.longestDay?.let { "Longest day" to it }
        Record.Week -> records.longestWeek?.let { "Longest week" to it }
        null -> null
    }
    shown?.let { (title, period) -> PeriodSheet(title, period, loadRoute, onOpenTrip, onDismiss = { opened = null }) }
}

internal class RecordFigure(val label: String, val detail: String, val value: String, val onClick: () -> Unit)

@Composable
internal fun RecordRow(record: RecordFigure, divider: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .bottomDivider(divider)
            .clickable(role = Role.Button, onClick = record.onClick)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 7.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            LinkLabel { Text(record.label, style = WheelType.Row.onSurface(), color = mutedInk()) }
            Caption(record.detail)
        }
        Text(record.value, style = WheelType.RowBold.onSurface(), maxLines = 1)
    }
}

@Composable
private fun PeriodSheet(
    title: String,
    period: TripPeriod,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onOpenTrip: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    WheelPopup(title, onDismiss) {
        Caption("${formatCount(period.trips.size, "trip")}, ${formatDistance(period.meters)}", Modifier.padding(bottom = 10.dp))
        val list = @Composable {
            val shared = ClusterStyle.sharesCards
            Column(
                if (ClusterStyle.hasRaisedKeys) Modifier.card() else if (shared) Modifier.clip(RoundedCornerShape(24.dp)).background(OneUiColors.Inner) else Modifier,
                Arrangement.spacedBy(if (ClusterStyle.isModern && !shared) 8.dp else 0.dp),
            ) {
                period.trips.forEachIndexed { index, trip ->
                    TripRow(
                        trip,
                        formatTripDate(trip),
                        loadRoute,
                        onClick = { onOpenTrip(trip.id) },
                        divider = index < period.trips.lastIndex,
                        background = Color.Transparent,
                        isFirst = index == 0,
                    )
                }
            }
        }
        if (ClusterStyle.isW220) Column(Modifier.bezel().screenGlass()) { OnScreen(list) } else list()
    }
}
