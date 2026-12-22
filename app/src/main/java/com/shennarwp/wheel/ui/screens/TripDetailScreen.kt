package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.LineChart
import com.shennarwp.wheel.ui.components.TrackMap
import com.shennarwp.wheel.ui.components.elevationChartSeries
import com.shennarwp.wheel.ui.components.speedChartSeries
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTripStart
import com.shennarwp.wheel.ui.formatVehicleName
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun TripDetailScreen(
    repository: WheelRepository,
    tripId: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reloadKey by remember { mutableStateOf(0) }
    var showEdit by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val trip by produceState<Trip?>(initialValue = null, repository, tripId, reloadKey) {
        value = repository.loadTrip(tripId)
    }
    val settings by produceState<AppSettings?>(initialValue = null, repository) {
        value = runCatching { repository.loadSettings() }.getOrNull()
    }
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository) {
        value = runCatching { repository.listVehicles() }.getOrDefault(emptyList())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("Back")
            }
            Text(
                trip?.title?.takeIf { it.isNotBlank() } ?: "Trip",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (trip != null) {
                TextButton(onClick = { showEdit = true }) {
                    Text("Edit")
                }
            }
        }
        val current = trip
        if (current == null) {
            Text("Trip not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val stats = current.stats ?: TripStats()

        Text(formatTripStart(current), style = MaterialTheme.typography.bodySmall)
        if (current.notes.isNotBlank()) {
            Text(current.notes, style = MaterialTheme.typography.bodyMedium)
        }
        if (current.tags.isNotEmpty()) {
            Text(
                "Tags: ${current.tags.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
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
                val vehicleLabel = vehicles.firstOrNull { it.id == current.vehicleId }
                    ?.let { formatVehicleName(it) }
                    ?: current.vehicleId
                DetailRow("Vehicle", vehicleLabel ?: "—")
                DetailRow("Segments", "${stats.segmentCount} · ${stats.pointCount} points")
            }
        }
        Text("Speed", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            val speedSeries = remember(current.segments, current.startUtcMs) {
                speedChartSeries(current.segments, current.startUtcMs)
            }
            LineChart(
                series = speedSeries,
                formatter = { formatSpeed(it) },
                fixedMinY = 0.0,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
        }
        Text("Elevation", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            val elevationSeries = remember(current.segments, current.startUtcMs) {
                elevationChartSeries(current.segments, current.startUtcMs)
            }
            LineChart(
                series = elevationSeries,
                formatter = { String.format(Locale.ROOT, "%.0f m", it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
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
            "Replay and post-trip over-speed analysis come in later milestones.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    val currentTrip = trip
    if (showEdit && currentTrip != null) {
        TripEditDialog(
            trip = currentTrip,
            vehicles = vehicles,
            onDismiss = { showEdit = false },
            onSave = { updated ->
                scope.launch {
                    runCatching { repository.saveTrip(updated) }
                        .onSuccess {
                            showEdit = false
                            reloadKey++
                            message = "Trip updated"
                        }
                        .onFailure { error ->
                            message = "Could not update trip: ${error.message}"
                        }
                }
            },
        )
    }
}

@Composable
private fun TripEditDialog(
    trip: Trip,
    vehicles: List<Vehicle>,
    onDismiss: () -> Unit,
    onSave: (Trip) -> Unit,
) {
    var title by remember(trip) { mutableStateOf(trip.title) }
    var notes by remember(trip) { mutableStateOf(trip.notes) }
    var tagsText by remember(trip) { mutableStateOf(trip.tags.joinToString(", ")) }
    var vehicleId by remember(trip) { mutableStateOf(trip.vehicleId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit trip") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Vehicle", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = vehicleId == null,
                        onClick = { vehicleId = null },
                    )
                    Text("No vehicle")
                }
                vehicles.forEach { vehicle ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = vehicleId == vehicle.id,
                            onClick = { vehicleId = vehicle.id },
                        )
                        Text(formatVehicleName(vehicle))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tags = tagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        trip.copy(
                            title = title.trim(),
                            notes = notes.trim(),
                            tags = tags,
                            vehicleId = vehicleId,
                        ),
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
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
