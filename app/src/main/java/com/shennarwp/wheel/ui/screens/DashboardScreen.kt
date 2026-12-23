package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DistanceDial
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.Key
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LargeKeyText
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

private const val RECENT_TRIPS = 4

@Composable
fun DashboardScreen(
    repository: WheelRepository,
    onStartTrip: () -> Unit,
    onOpenRecording: () -> Unit,
    onAllTrips: () -> Unit,
    onOpenTrip: (String) -> Unit,
) {
    val status by RecordingController.status.collectAsStateWithLifecycle()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val trips by produceState<List<Trip>?>(initialValue = null, repository, dataVersion) {
        value = repository.listTripSummaries()
    }
    DashboardContent(trips, status, repository::loadRoutePreview, onStartTrip, onOpenRecording, onAllTrips, onOpenTrip)
}

@Composable
internal fun DashboardContent(
    trips: List<Trip>?,
    status: RecordingStatus,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onStartTrip: () -> Unit,
    onOpenRecording: () -> Unit,
    onAllTrips: () -> Unit,
    onOpenTrip: (String) -> Unit,
) {
    val context = LocalContext.current
    val allTrips = trips.orEmpty()
    val last30Threshold = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
    val last30 = allTrips.filter { it.startUtcMs >= last30Threshold }

    WheelPage(
        header = { PageTitle("Wheel") },
        footer = {
            KeyTray(Modifier.fillMaxWidth()) {
                if (status.isRecording) {
                    OpenRecordingKey(status, onOpenRecording, Modifier.weight(1f))
                    IconKey(
                        WheelIcons.Stop,
                        "Stop trip",
                        { RecordingController.stop(context) },
                        width = 66.dp,
                        height = 54.dp,
                        tone = KeyTone.Danger,
                        enabled = !status.isFinalizing,
                    )
                } else {
                    LabelKey(
                        "Start trip",
                        onStartTrip,
                        Modifier.weight(1f),
                        WheelIcons.Play,
                        KeyTone.Primary,
                        height = 54.dp,
                        textStyle = LargeKeyText,
                    )
                }
            }
        },
    ) {
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DistanceDial(last30.sumOf { it.stats?.distanceMeters ?: 0.0 }, Modifier.weight(2f))
            Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Caption("Last 30 days")
                    TripCount(last30.size)
                }
                Column {
                    Caption("All time, km", Modifier.padding(bottom = 6.dp))
                    DistanceDrums(allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 }, digits = 5, size = DrumSize.Small)
                }
                TripCount(allTrips.size)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle("Recent trips")
            if (allTrips.isNotEmpty()) {
                KeyTray {
                    Key(onAllTrips, Modifier.height(36.dp)) {
                        Spacer(Modifier.width(12.dp))
                        Text("All trips", style = WheelType.RowBold.copy(fontSize = 14.sp))
                        Spacer(Modifier.width(6.dp))
                        Icon(WheelIcons.Chevron, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                }
            }
        }
        if (trips != null && trips.isEmpty()) {
            Caption("Your trips appear here once you record or import one.", Modifier.padding(top = 8.dp))
        }
        val recent = allTrips.take(RECENT_TRIPS)
        recent.forEachIndexed { index, trip ->
            TripRow(
                trip,
                formatTripDate(trip, short = true),
                loadRoute,
                onClick = { onOpenTrip(trip.id) },
                divider = index < recent.lastIndex,
            )
        }
    }
}

@Composable
private fun TripCount(count: Int) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(count.toString(), style = WheelType.PageTitle.copy(lineHeight = 34.sp))
        Caption(if (count == 1) "trip" else "trips")
    }
}

@Composable
private fun OpenRecordingKey(status: RecordingStatus, onClick: () -> Unit, modifier: Modifier) {
    val elapsed = rememberElapsedSeconds(status)
    Key(onClick, modifier.height(54.dp)) {
        Spacer(Modifier.width(16.dp))
        Box(Modifier.size(12.dp).background(WheelColors.Red, CircleShape))
        Spacer(Modifier.width(12.dp))
        val style = WheelType.BodyBold.copy(fontSize = 17.sp)
        Text(if (status.isFinalizing) "Saving trip" else "Open recording", style = style, maxLines = 1, modifier = Modifier.weight(1f))
        Text(formatDuration(elapsed.toDouble()), style = style)
        Spacer(Modifier.width(16.dp))
    }
}
