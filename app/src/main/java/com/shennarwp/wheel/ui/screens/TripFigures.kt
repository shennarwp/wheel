package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.at
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.stats.estimate
import com.shennarwp.wheel.ui.components.BarPart
import com.shennarwp.wheel.ui.components.BigFigure
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.OneUiColors
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SegmentBar
import com.shennarwp.wheel.ui.components.TripSpeedDial
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.blackPanel
import com.shennarwp.wheel.ui.components.bucketLabel
import com.shennarwp.wheel.ui.components.card
import com.shennarwp.wheel.ui.components.mutedInk
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.components.wideCard
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatHours
import com.shennarwp.wheel.ui.formatLiters
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatShare
import com.shennarwp.wheel.ui.formatSignedDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.formatWeather
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.weatherIcon
import java.util.Locale

/** The distance and the time, and how much of it was at which speed. */
@Composable
internal fun TripSummary(stats: TripStats) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().wideCard().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            BigFigure("Distance", formatDistance(stats.distanceMeters))
            BigFigure("Time", formatHours(stats.durationSeconds), alignment = Alignment.End)
        }
        val histogram = stats.timeInSpeedBuckets
        val last = histogram.seconds.lastIndex.coerceAtLeast(1)
        val parts = histogram.seconds.mapIndexed { index, seconds ->
            BarPart("${bucketLabel(histogram.thresholdsKmh, index)} km/h", seconds, formatDuration(seconds), OneUiColors.speed(index / last.toFloat()))
        }
        SegmentBar(parts.filter { it.amount > 0.0 }, Modifier.padding(top = 14.dp))
    }
}

/** The speeds of the trip on a dial, which follows a replay, and the most important figures beside it. */
@Composable
internal fun SpeedPanel(stats: TripStats, replayKmh: () -> Double?) {
    val dialPanel = when {
        ClusterStyle.isOneUi -> Modifier.padding(top = 12.dp).wideCard().padding(horizontal = 24.dp, vertical = 14.dp)
        ClusterStyle.isModern -> Modifier.padding(top = 12.dp).card().padding(horizontal = 14.dp, vertical = 10.dp)
        ClusterStyle.isW220 -> Modifier.padding(top = 14.dp).wide().blackPanel().padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
        else -> Modifier.padding(top = 16.dp)
    }
    Row(
        dialPanel,
        horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReplayingDial(stats, replayKmh, Modifier.weight(1f))
        // The colours of the needles. The W201 design shows them on the dial alone.
        val (averageInk, maximumInk) = when (ClusterStyle.design) {
            ClusterDesign.W201 -> null to null
            ClusterDesign.W204, ClusterDesign.W212 -> WheelColors.Ink to WheelColors.Accent
            ClusterDesign.W206 -> WheelColors.Yellow to WheelColors.Green
            ClusterDesign.W220 -> Color(0xFFEDE6DA) to WheelColors.Accent
            ClusterDesign.R50, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> WheelColors.Accent to ModernColors.Second
        }
        // Speeds of three digits stay on one line at a width of 360 dp.
        val figuresWeight = when {
            ClusterStyle.isW201 -> 1f
            ClusterStyle.isW206 -> 1.35f
            ClusterStyle.isModern -> 1.65f
            else -> 1.2f
        }
        Column(Modifier.weight(figuresWeight)) {
            ValueRow("Average", formatSpeed(stats.avgSpeedKmh), marker = averageInk)
            ValueRow("Maximum", formatSpeed(stats.maxSpeedKmh), marker = maximumInk)
            ValueRow("Climb", "${stats.elevationGainMeters.toInt()} m")
            ValueRow("Descent", "${stats.elevationLossMeters.toInt()} m", divider = false)
        }
    }
}

@Composable
private fun ReplayingDial(stats: TripStats, replayKmh: () -> Double?, modifier: Modifier) =
    TripSpeedDial(stats.avgSpeedKmh, stats.maxSpeedKmh, replayKmh(), modifier)

@Composable
internal fun TripDetails(
    trip: Trip,
    stats: TripStats,
    vehicles: List<Vehicle>,
    startPlace: NamedPlace?,
    endPlace: NamedPlace?,
    isLookingUp: Boolean,
    newRoadMeters: Double?,
    fuelLog: FuelLog?,
    onEditPlace: (NamedPlace) -> Unit,
) {
    val isViewer = LocalIsViewer.current
    // Tapping an end of the trip names the place, or changes the one that is there.
    @Composable
    fun EndRow(label: String, address: String?, place: NamedPlace?, point: GeoPoint?) = ValueRow(
        label,
        listOfNotNull(place?.name, address).joinToString("\n").ifEmpty { if (isLookingUp) "Looking up…" else "Not looked up" },
        onClick = point?.takeIf { !isViewer }?.let { { onEditPlace(place ?: newPlace(it)) } },
    )
    Section("Details", Modifier.padding(top = 16.dp), titleOnCard = true) {
        EndRow("From", trip.startAddress, startPlace, trip.startPoint?.geoPoint)
        EndRow("To", trip.endAddress, endPlace, trip.endPoint?.geoPoint)
        if (trip.countries.isNotEmpty()) ValueRow("Countries", trip.countries.joinToString(", ", transform = ::formatCountry))
        if (newRoadMeters != null) {
            // Less than this is a parking space or the other side of a road.
            val isAny = newRoadMeters >= 100.0
            ValueRow("New roads", if (isAny) "${formatDistance(newRoadMeters)} (${formatShare(newRoadMeters, stats.distanceMeters)})" else "None")
        }
        trip.weather?.let { weather ->
            val isNight = trip.startPoint?.let { Sun.isDown(trip.startUtcMs, it.geoPoint) } == true
            ValueRow("Weather") {
                Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp, Alignment.End), Alignment.CenterVertically) {
                    Icon(weatherIcon(weather.kind, isNight), contentDescription = null, Modifier.size(28.dp), mutedInk())
                    Text(
                        "${formatWeather(weather)}\nWind ${formatSpeed(weather.maxWindKmh)}",
                        style = WheelType.RowBold.onSurface(),
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        val vehicle = when (val id = trip.vehicleId) {
            null -> "None"
            else -> vehicles.firstOrNull { it.id == id }?.let(::formatVehicleName) ?: "Deleted vehicle"
        }
        ValueRow("Vehicle", vehicle)
        fuelLog?.estimate(stats.distanceMeters / 1_000, trip.localDate)?.let { fuel ->
            ValueRow("Fuel, estimated", listOfNotNull(formatLiters(fuel.liters), fuel.price?.let { formatMoney(it, fuel.currency) }).joinToString(", "))
        }
        val eta = trip.etaSeconds
        if (eta == null) {
            ValueRow("ETA", "Not computed", divider = false)
        } else {
            ValueRow("ETA", formatDuration(eta.toDouble()))
            val difference = stats.durationSeconds - eta
            val percent = if (eta > 0) String.format(Locale.ROOT, " (%+.0f%%)", difference / eta * 100.0) else ""
            ValueRow("Against the ETA", formatSignedDuration(difference) + percent, divider = false)
        }
    }
}

@Composable
internal fun OverspeedDetails(trip: Trip) {
    val overspeed = trip.overspeed ?: return
    Section("Over the speed limit", Modifier.padding(top = 16.dp), titleOnCard = true) {
        if (overspeed.analyzedSeconds <= 0.0) {
            Caption("No roads on this trip have a speed limit in the data.", Modifier.padding(top = 4.dp))
            return@Section
        }
        ValueRow("Time", formatDuration(overspeed.overLimitSeconds))
        ValueRow("Distance", formatDistance(overspeed.overLimitDistanceMeters))
        ValueRow("Most over the limit", formatSpeed(overspeed.maxOverageKmh))
        ValueRow(
            "Checked",
            "${formatDistance(overspeed.analyzedDistanceMeters)}, ${formatDuration(overspeed.analyzedSeconds)}",
            divider = false,
        )
    }
}
