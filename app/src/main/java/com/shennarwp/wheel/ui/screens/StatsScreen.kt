package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.stats.YearReview
import com.shennarwp.wheel.data.DrivenRoads
import com.shennarwp.wheel.data.NewRoadFigures
import com.shennarwp.wheel.data.TripLookup
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.EtaTrendChart
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.LinkLabel
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.PeriodSpeedometer
import com.shennarwp.wheel.ui.components.RowDivider
import com.shennarwp.wheel.ui.components.ScreenSection
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.StartHourDial
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WeekdayChart
import com.shennarwp.wheel.ui.components.WeekdayHourGrid
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WideFigure
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.hasNarrowColumns
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.produceKeptState
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatSignedDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripStart
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private enum class StatsPeriod(val label: String, val days: Long?) {
    Month("30 days", 30),
    Year("1 year", 365),
    All("All time", null),
}

@Composable
fun StatsScreen(repository: WheelRepository, onYearReview: () -> Unit, onOpenTrip: (String) -> Unit) {
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val trips by produceKeptState<List<Trip>?>("trips", null, repository, dataVersion) { repository.listTripSummaries() }
    val vehicles by produceKeptState("vehicles", emptyList<Vehicle>(), repository, dataVersion) { repository.listVehicles() }
    val thresholds by produceState(SpeedThresholds(), repository) {
        value = runCatching { repository.loadSettings().speedThresholds }.getOrDefault(SpeedThresholds())
    }
    val reading by repository.driveFigures.collectAsStateWithLifecycle()
    LaunchedEffect(repository, dataVersion) { repository.workOutFigures() }
    val readingRoads by repository.roadFigures.collectAsStateWithLifecycle()
    val newRoads by produceKeptState("newRoads", NewRoadFigures(), repository, dataVersion) {
        runCatching { repository.newRoads() }.getOrDefault(NewRoadFigures())
    }
    val today = rememberToday()
    val hasReview = remember(trips, today) {
        YearReview.inSeason(today) == null && YearReview.years(trips.orEmpty()).any { it < today.year }
    }
    StatsContent(
        trips,
        vehicles,
        thresholds,
        onYearReview.takeIf { hasReview },
        onOpenTrip,
        repository::drivenRoads,
        repository::loadRoutePreview,
        reading,
        newRoads,
        readingRoads,
    )
}

@Composable
internal fun StatsContent(
    allTrips: List<Trip>?,
    vehicles: List<Vehicle>,
    thresholds: SpeedThresholds = SpeedThresholds(),
    onYearReview: (() -> Unit)? = null,
    onOpenTrip: (String) -> Unit = {},
    loadRoads: (List<Trip>) -> Flow<DrivenRoads> = { emptyFlow() },
    loadRoute: suspend (String) -> List<TrackSegment> = { emptyList() },
    reading: TripLookup? = null,
    newRoads: NewRoadFigures = NewRoadFigures(),
    readingRoads: TripLookup? = null,
) {
    var period by rememberSaveable { mutableStateOf(StatsPeriod.All) }
    val trips = remember(allTrips, period) {
        val cutoff = period.days?.let { System.currentTimeMillis() - it * 24 * 60 * 60 * 1000 } ?: Long.MIN_VALUE
        allTrips.orEmpty().filter { it.startUtcMs >= cutoff }
    }

    val byWeekdayAndHour = remember(trips) {
        val grid = List(7) { IntArray(24) }
        trips.forEach { trip -> tripStart(trip).let { grid[it.dayOfWeek.value - 1][it.hour]++ } }
        grid.map { it.toList() }
    }

    WheelPage(
        scrollsApart = true,
        second = {
            if (trips.isNotEmpty()) {
                DrivenRoadsSection(trips, newRoads.recent, loadRoads)
                NewRoads(allTrips.orEmpty(), trips, newRoads.metersByTrip, readingRoads)
                Section("Weekday", Modifier.padding(top = 18.dp, bottom = 8.dp), titleOnCard = true) {
                    WeekdayChart(byWeekdayAndHour.map { it.sum() })
                }
                Section("Weekday and hour", Modifier.padding(top = 18.dp, bottom = 10.dp), titleOnCard = true) {
                    WeekdayHourGrid(byWeekdayAndHour)
                }
                StandingStill(trips, reading)
                NightDriving(trips, reading)
                Records(trips, loadRoute, onOpenTrip)
                VehicleTotals(trips, vehicles)
                Comparisons(trips)
            }
            // Out of season. Until then, it is on the All trips page.
            if (onYearReview != null) {
                Spacer(Modifier.height(18.dp))
                Group {
                    LinkRow("Year in review", "View your previous years", onYearReview, divider = false, icon = WheelIcons.Calendar, boldTitle = true)
                }
            }
        },
        header = {
            val periods = @Composable { modifier: Modifier ->
                SelectorKeys(StatsPeriod.entries.map { it to it.label }, period, { period = it }, modifier, height = 48.dp)
            }
            TitleAndChoice({ PageTitle("Stats") }) { periods(if (it) Modifier.fillMaxWidth() else Modifier.edgeToEdge().fillMaxWidth().padding(top = 4.dp)) }
        },
    ) {
        val dial = when {
            !ClusterStyle.isW220 -> Modifier.padding(top = 16.dp)
            isLandscape() -> Modifier.padding(top = 14.dp)
            else -> Modifier.padding(top = 10.dp).overMargins()
        }
        PeriodSpeeds(trips, period, thresholds, dial)
        if (allTrips != null && trips.isEmpty()) {
            Caption(
                if (allTrips.isEmpty()) "Your statistics appear here after the first trip." else "No trips in this period.",
                Modifier.padding(top = 20.dp),
            )
        }
        if (trips.isNotEmpty()) {
            StartTimes(trips, byWeekdayAndHour, onOpenTrip)
        }
    }
}

/** A page's [title] with a [choice] below it, or beside it when held sideways, over the second column on a tablet. The choice is told which of them. */
@Composable
internal fun TitleAndChoice(title: @Composable () -> Unit, choice: (@Composable (beside: Boolean) -> Unit)?) {
    if (choice != null && isLandscape()) {
        val isLarge = isLargeScreen()
        Row(horizontalArrangement = Arrangement.spacedBy(if (isLarge) 24.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(if (isLarge) Modifier.weight(1f) else Modifier.width(IntrinsicSize.Max)) { title() }
            Box(Modifier.weight(1f)) { choice(true) }
        }
        return
    }
    Column {
        title()
        choice?.invoke(false)
    }
}

/** Whether the figures next to the dial need more than their usual share of the width. */
@Composable
internal fun isNarrow() = hasNarrowColumns() || LocalConfiguration.current.screenWidthDp < 350

/** All trips together, as in the year in review. */
private fun drivingTime(trips: List<Trip>) = formatDuration(trips.sumOf { it.stats?.durationSeconds ?: 0.0 })

private val Trip.meters: Double get() = stats?.distanceMeters ?: 0.0

@Composable
private fun PeriodSpeeds(trips: List<Trip>, period: StatsPeriod, thresholds: SpeedThresholds, modifier: Modifier = Modifier) {
    val stats = trips.mapNotNull { it.stats }
    // Total distance over total time, so that long trips count for more.
    val timed = stats.filter { it.durationSeconds > 0.0 }
    val seconds = timed.sumOf { it.durationSeconds }
    PeriodSpeedometer(
        averageKmh = if (seconds > 0.0) timed.sumOf { it.distanceMeters } / seconds * 3.6 else 0.0,
        maximumKmh = stats.maxOfOrNull { it.maxSpeedKmh } ?: 0.0,
        totalMeters = trips.sumOf { it.meters },
        trips = trips.size,
        period = period.label,
        thresholdsKmh = thresholds.thresholdsKmh,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun StartTimes(trips: List<Trip>, byWeekdayAndHour: List<List<Int>>, onOpenTrip: (String) -> Unit) {
    val longest = trips.maxBy { it.meters }
    val openLongest = { onOpenTrip(longest.id) }
    if (ClusterStyle.isModern) {
        ModernStartTimes(trips, byWeekdayAndHour, longest, openLongest)
        return
    }
    if (ClusterStyle.isW220) {
        ScreenSection("Start time", Modifier.padding(top = 14.dp)) {
            StartHourDial(List(24) { hour -> byWeekdayAndHour.sumOf { it[hour] } }, Modifier.padding(top = 5.dp))
            RowDivider(Modifier.padding(vertical = 5.dp))
            val stats = trips.mapNotNull { it.stats }
            Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), Arrangement.spacedBy(10.dp)) {
                LabeledFigure("Driving time", drivingTime(trips), Modifier.weight(1f))
                LabeledFigure("Longest", formatDistance(longest.meters), Modifier.weight(1f), openLongest)
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), Arrangement.spacedBy(10.dp)) {
                LabeledFigure("Median trip", formatDistance(median(stats.map { it.distanceMeters })), Modifier.weight(1f))
                LabeledFigure("Median time", formatDuration(median(stats.map { it.durationSeconds })), Modifier.weight(1f))
            }
        }
        return
    }
    SectionTitle("Start time", Modifier.padding(top = 18.dp, bottom = 8.dp))
    if (ClusterStyle.isW206) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            StartHourDial(List(24) { hour -> byWeekdayAndHour.sumOf { it[hour] } }, Modifier.weight(1f))
            Column(Modifier.weight(if (isNarrow()) 3.2f else 1.5f)) {
                val stats = trips.mapNotNull { it.stats }
                FigureRow("Driving time", drivingTime(trips))
                FigureRow("Median trip", formatDistance(median(stats.map { it.distanceMeters })))
                FigureRow("Median time", formatDuration(median(stats.map { it.durationSeconds })))
                FigureRow("Longest", formatDistance(longest.meters), openLongest)
            }
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        StartHourDial(List(24) { hour -> byWeekdayAndHour.sumOf { it[hour] } }, Modifier.weight(if (isNarrow()) 1.1f else 1.75f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val stats = trips.mapNotNull { it.stats }
            LabeledFigure("Driving time", drivingTime(trips))
            LabeledFigure("Median trip", formatDistance(median(stats.map { it.distanceMeters })))
            LabeledFigure("Median time", formatDuration(median(stats.map { it.durationSeconds })))
            LabeledFigure("Longest", formatDistance(longest.meters), onClick = openLongest)
        }
    }
}

@Composable
private fun ModernStartTimes(trips: List<Trip>, byWeekdayAndHour: List<List<Int>>, longest: Trip, onOpenLongest: () -> Unit) {
    Group(Modifier.padding(top = 12.dp), PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            StartHourDial(List(24) { hour -> byWeekdayAndHour.sumOf { it[hour] } }, Modifier.weight(1f))
            Column(Modifier.weight(if (isNarrow()) 3.6f else 1.6f)) {
                val stats = trips.mapNotNull { it.stats }
                Text("Start time", Modifier.padding(bottom = 4.dp).semantics { heading() }, style = WheelType.BodyBold)
                ValueRow("Driving time", drivingTime(trips))
                ValueRow("Median trip", formatDistance(median(stats.map { it.distanceMeters })))
                ValueRow("Median time", formatDuration(median(stats.map { it.durationSeconds })))
                ValueRow("Longest", formatDistance(longest.meters), divider = false, onClick = onOpenLongest)
            }
        }
    }
}

@Composable
private fun FigureRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val clickable = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Row(
        Modifier.fillMaxWidth().then(clickable).padding(vertical = 7.dp).semantics(mergeDescendants = true) {},
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        val name = @Composable { Text(label, color = WheelColors.Muted, maxLines = 1) }
        if (onClick == null) name() else LinkLabel(name)
        WideFigure(value, 17f)
    }
}

@Composable
private fun VehicleTotals(trips: List<Trip>, vehicles: List<Vehicle>) {
    Section("Vehicles", Modifier.padding(top = 18.dp), titleOnCard = true) {
        val knownIds = vehicles.map { it.id }.toSet()
        val rows = vehicles.map { vehicle -> formatVehicleName(vehicle) to trips.filter { it.vehicleId == vehicle.id } } +
            ("No vehicle" to trips.filter { it.vehicleId !in knownIds })
        val used = rows.filter { it.second.isNotEmpty() }
        used.forEachIndexed { index, (name, vehicleTrips) ->
            ValueRow(
                "$name, ${formatCount(vehicleTrips.size, "trip")}",
                formatDistance(vehicleTrips.sumOf { it.meters }),
                divider = index < used.lastIndex,
            )
        }
    }
}

/** Figures that need speed limits, routing or address data. Those still empty are listed together at the end. */
@Composable
private fun Comparisons(trips: List<Trip>) {
    val waiting = mutableListOf<Pair<String, String>>()

    val checked = trips.mapNotNull { it.overspeed }.filter { it.analyzedSeconds > 0.0 }
    if (checked.isEmpty()) {
        waiting += "Time over the limit" to "No trips checked against speed limits yet."
    } else {
        Section("Time over the limit", Modifier.padding(top = 18.dp), titleOnCard = true) {
            ValueRow("Trips checked", checked.size.toString())
            ValueRow("Time", formatDuration(checked.sumOf { it.overLimitSeconds }))
            ValueRow("Distance", formatDistance(checked.sumOf { it.overLimitDistanceMeters }))
            ValueRow("Most over the limit", formatSpeed(checked.maxOf { it.maxOverageKmh }), divider = false)
        }
    }

    val differences = trips.sortedBy { it.startUtcMs }.mapNotNull { trip ->
        val eta = trip.etaSeconds?.takeIf { it > 0 } ?: return@mapNotNull null
        val duration = trip.stats?.durationSeconds ?: return@mapNotNull null
        (duration - eta) to eta
    }
    if (differences.isEmpty()) {
        waiting += "You against the ETA" to "No trips with an ETA yet."
    } else {
        Section("You against the ETA", Modifier.padding(top = 18.dp), titleOnCard = true) {
            ValueRow("Trips with an ETA", differences.size.toString())
            // From the totals, so that long trips count for more and the sign always matches the average time.
            val share = differences.sumOf { it.first } / differences.sumOf { it.second } * 100.0
            val percent = String.format(Locale.ROOT, "%+.0f%%", share)
            ValueRow(
                "Average difference",
                "${formatSignedDuration(differences.map { it.first }.average())} ($percent)",
                divider = false,
            )
            if (differences.size >= 2) {
                Caption("Minutes against the ETA, oldest trip first", Modifier.padding(top = 10.dp, bottom = 4.dp))
                EtaTrendChart(differences.map { it.first / 60.0 })
            }
        }
    }

    val countries = trips.flatMap { trip -> trip.countries.distinct().map { it to trip.meters } }
        .groupBy({ it.first }, { it.second })
        .toList()
        .sortedByDescending { it.second.size }
    if (countries.isEmpty()) {
        waiting += "Countries" to "Appears once a trip’s countries are detected."
    } else {
        Section("Countries", Modifier.padding(top = 18.dp), titleOnCard = true) {
            countries.forEachIndexed { index, (country, distances) ->
                ValueRow(
                    "${formatCountry(country)}, ${formatCount(distances.size, "trip")}",
                    formatDistance(distances.sum()),
                    divider = index < countries.lastIndex,
                )
            }
        }
    }

    if (waiting.isNotEmpty()) {
        Section("Waiting for data", Modifier.padding(top = 18.dp), titleOnCard = true) {
            waiting.forEach { (title, text) ->
                Column(Modifier.padding(top = 8.dp)) {
                    Text(title)
                    Caption(text)
                }
            }
        }
    }
}

private fun median(values: List<Double>): Double {
    if (values.isEmpty()) return 0.0
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2.0
}
