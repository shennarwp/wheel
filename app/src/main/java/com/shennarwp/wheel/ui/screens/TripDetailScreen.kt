package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.TrackMap
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTripStart

@Composable
fun TripDetailScreen(
    repository: WheelRepository,
    tripId: String,
    onBack: () -> Unit,
) {
    val trip by produceState<Trip?>(initialValue = null, repository, tripId) {
        value = repository.loadTrip(tripId)
    }
    val settings by produceState<AppSettings?>(initialValue = null, repository) {
        value = runCatching { repository.loadSettings() }.getOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("Back")
            }
            Text(
                trip?.title?.takeIf { it.isNotBlank() } ?: "Trip",
                style = MaterialTheme.typography.titleLarge,
            )
        }
        val current = trip
        if (current == null) {
            Text("Trip not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val stats = current.stats ?: TripStats()

        Text(formatTripStart(current), style = MaterialTheme.typography.bodySmall)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
        ) {
            TrackMap(
                segments = current.segments,
                thresholds = settings?.speedThresholds ?: SpeedThresholds(),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow("Distance", formatDistance(stats.distanceMeters))
                DetailRow("Duration", formatDuration(stats.durationSeconds))
                DetailRow("Avg speed", formatSpeed(stats.avgSpeedKmh))
                DetailRow("Max speed", formatSpeed(stats.maxSpeedKmh))
                DetailRow(
                    "Elevation",
                    "+${stats.elevationGainMeters.toInt()} / -${stats.elevationLossMeters.toInt()} m",
                )
                DetailRow(
                    "ETA",
                    current.etaSeconds?.let { formatDuration(it.toDouble()) + " (${current.etaSource ?: "routing"})" }
                        ?: "Not computed",
                )
                DetailRow("Start address", current.startAddress ?: "—")
                DetailRow("End address", current.endAddress ?: "—")
                DetailRow("Segments", "${stats.segmentCount} · ${stats.pointCount} points")
            }
        }
        Text("Time in speed buckets", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val buckets = stats.timeInSpeedBuckets
                val seconds = buckets.seconds
                for (index in seconds.indices) {
                    val label = if (index < seconds.size) buckets.labelFor(index) else "Bucket $index"
                    DetailRow(label, formatDuration(seconds[index]))
                }
            }
        }
        val anomalies = current.anomalies
        if (anomalies.droppedOutliers > 0 || anomalies.gaps.isNotEmpty() || anomalies.mockRejected > 0) {
            Text("GPS anomalies", style = MaterialTheme.typography.titleMedium)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DetailRow("Dropped outliers", anomalies.droppedOutliers.toString())
                    DetailRow("GPS gaps", anomalies.gaps.size.toString())
                    DetailRow("Mock rejected", anomalies.mockRejected.toString())
                    anomalies.maxImpliedRejectedKmh?.let {
                        DetailRow("Max rejected implied speed", formatSpeed(it))
                    }
                }
            }
        }
        HorizontalDivider()
        Text(
            "Speed/elevation charts, replay, and post-trip over-speed analysis come in later milestones.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
