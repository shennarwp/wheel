package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.model.LatLng
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.recording.TripEditor
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CardShape
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.ReplayRuler
import com.shennarwp.wheel.ui.components.RouteMap
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripTitle
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** The trips before and after the shown one, without their routes. */
internal data class Neighbours(val previous: Trip?, val next: Trip?)

/** A change to the route of a trip. */
internal sealed interface TripChange {
    val doneMessage: String

    /** Returns the ids of the trips to replace, and what takes their place, with the trip to show first. */
    suspend fun apply(trip: Trip, thresholds: SpeedThresholds, load: suspend (String) -> Trip?): Pair<List<String>, List<Trip>>

    data class Trim(val fromMs: Long, val toMs: Long) : TripChange {
        override val doneMessage get() = "Trip trimmed"

        override suspend fun apply(trip: Trip, thresholds: SpeedThresholds, load: suspend (String) -> Trip?) =
            listOf(trip.id) to listOf(checkNotNull(TripEditor.trim(trip, fromMs, toMs, thresholds)) { "nothing would be left" })
    }

    data class Split(val atMs: Long) : TripChange {
        override val doneMessage get() = "Trip split. This is the first part."

        override suspend fun apply(trip: Trip, thresholds: SpeedThresholds, load: suspend (String) -> Trip?) =
            listOf(trip.id) to checkNotNull(TripEditor.split(trip, atMs, UUID.randomUUID().toString(), thresholds)) {
                "one part would be empty"
            }.toList()
    }

    data class Join(val otherId: String) : TripChange {
        override val doneMessage get() = "Trips joined"

        override suspend fun apply(trip: Trip, thresholds: SpeedThresholds, load: suspend (String) -> Trip?): Pair<List<String>, List<Trip>> {
            val other = checkNotNull(load(otherId)) { "the other trip is gone" }
            val (first, second) = if (other.startUtcMs < trip.startUtcMs) other to trip else trip to other
            val joined = checkNotNull(TripEditor.join(first, second, thresholds)) { "the trips overlap" }
            return listOf(first.id, second.id) to listOf(joined)
        }
    }
}

private enum class CutMode(val label: String) { Trim("Trim"), Split("Split"), Join("Join") }

/** Cuts off the ends of a trip, splits it in two, or joins it with the one before or after. */
@Composable
internal fun CutTripSheet(trip: Trip, neighbours: Neighbours, onChange: (TripChange) -> Unit, onDismiss: () -> Unit) {
    val points = remember(trip) { trip.allPoints }
    val canCut = points.size >= 3
    var mode by rememberSaveable { mutableStateOf(if (canCut) CutMode.Trim else CutMode.Join) }
    WheelSheet("Trim, split or join", onDismiss) {
        if (canCut) {
            SelectorKeys(CutMode.entries.map { it to it.label }, mode, { mode = it }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
        }
        when (mode) {
            CutMode.Trim -> TrimPage(trip, onChange, onDismiss)
            CutMode.Split -> SplitPage(trip, onChange, onDismiss)
            CutMode.Join -> JoinPage(neighbours, onChange, onDismiss)
        }
    }
}

@Composable
private fun TrimPage(trip: Trip, onChange: (TripChange) -> Unit, onDismiss: () -> Unit) {
    val startMs = trip.allPoints.first().timestampMs
    val total = (trip.allPoints.last().timestampMs - startMs) / 1_000.0
    var from by rememberSaveable { mutableStateOf(0.0) }
    var to by rememberSaveable { mutableStateOf(total) }
    val change = TripChange.Trim(startMs + (from * 1_000).toLong(), startMs + (to * 1_000).toLong())
    val kept = remember(trip, change) { TripEditor.trim(trip, change.fromMs, change.toMs, SpeedThresholds()) }

    CutMap(trip.segments, kept = kept?.segments.orEmpty())
    CutRuler("Start", trip, startMs, from, total) { from = it.coerceIn(0.0, to) }
    CutRuler("End", trip, startMs, to, total) { to = it.coerceIn(from, total) }
    ValueRow("Stays", kept?.let(::lengthOf) ?: "Nothing", divider = false)
    CutKeys("Trim trip", enabled = kept != null && (from > 0.0 || to < total), onDismiss) { onChange(change) }
}

@Composable
private fun SplitPage(trip: Trip, onChange: (TripChange) -> Unit, onDismiss: () -> Unit) {
    val startMs = trip.allPoints.first().timestampMs
    val total = (trip.allPoints.last().timestampMs - startMs) / 1_000.0
    val stop = remember(trip) { TripEditor.longestStop(trip)?.let { (it - startMs) / 1_000.0 } }
    var at by rememberSaveable { mutableStateOf(stop ?: (total / 2)) }
    val change = TripChange.Split(startMs + (at * 1_000).toLong())
    val parts = remember(trip, change) { TripEditor.split(trip, change.atMs, "", SpeedThresholds()) }

    CutMap(trip.segments, position = trip.allPoints.lastOrNull { it.timestampMs <= change.atMs }?.let { LatLng(it.lat, it.lng) })
    CutRuler("Split", trip, startMs, at, total) { at = it.coerceIn(0.0, total) }
    if (stop != null) Caption("Starts at the longest stop on the way.", Modifier.padding(top = 4.dp))
    ValueRow("First part", parts?.first?.let(::lengthOf) ?: "Nothing")
    ValueRow("Second part", parts?.second?.let(::lengthOf) ?: "Nothing", divider = false)
    CutKeys("Split trip", enabled = parts != null, onDismiss) { onChange(change) }
}

@Composable
private fun JoinPage(neighbours: Neighbours, onChange: (TripChange) -> Unit, onDismiss: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val options = listOfNotNull(
        neighbours.previous?.let { "Trip before" to it },
        neighbours.next?.let { "Trip after" to it },
    )
    if (options.isEmpty()) {
        Caption("There is no other trip to join with.")
    } else {
        SelectorKeys(options.map { (label, other) -> other.id to label }, selected.orEmpty(), { selected = it }, Modifier.fillMaxWidth())
        Column(Modifier.padding(top = 10.dp)) {
            options.forEach { (label, other) ->
                ValueRow("$label, ${formatTripDate(other, short = true)}", "${tripTitle(other)}, ${lengthOf(other)}")
            }
        }
        Caption("The way between the two trips is not counted.", Modifier.padding(top = 10.dp))
    }
    CutKeys("Join trips", enabled = options.any { it.second.id == selected }, onDismiss) {
        selected?.let { onChange(TripChange.Join(it)) }
    }
}

private fun lengthOf(trip: Trip) =
    "${formatDistance(trip.stats?.distanceMeters ?: 0.0)}, ${formatDuration(trip.stats?.durationSeconds ?: 0.0)}"

@Composable
private fun CutMap(segments: List<TrackSegment>, position: LatLng? = null, kept: List<TrackSegment>? = null) {
    val shape = if (ClusterStyle.isModern) CardShape else RoundedCornerShape(10.dp)
    RouteMap(
        segments = segments,
        startLabel = null,
        endLabel = null,
        replayPosition = { position },
        kept = kept,
        modifier = Modifier.fillMaxWidth().height(180.dp).clip(shape).border(1.dp, WheelColors.Divider, shape),
    )
}

/** A ruler over the trip, with keys to move by ten seconds. */
@Composable
private fun CutRuler(label: String, trip: Trip, startMs: Long, seconds: Double, total: Double, onSeek: (Double) -> Unit) {
    val time = Instant.ofEpochMilli(startMs + (seconds * 1_000).toLong())
        .atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60))
        .format(DateTimeFormatter.ofPattern("HH:mm:ss"))
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(label, style = WheelType.RowBold)
                Text(time, style = WheelType.Row, color = WheelColors.Muted)
            }
            ReplayRuler({ seconds }, total, onSeek, description = "$label at $time")
        }
        IconKeyTray {
            IconKey(WheelIcons.Minus, "$label 10 seconds earlier", { onSeek(seconds - 10) }, width = 44.dp)
            IconKey(WheelIcons.Plus, "$label 10 seconds later", { onSeek(seconds + 10) }, width = 44.dp)
        }
    }
}

@Composable
private fun CutKeys(label: String, enabled: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Caption("You can undo this for 30 days.", Modifier.padding(top = 10.dp, bottom = 16.dp))
    CancelAndSaveKeys(label, onCancel, onConfirm, enabled)
}
