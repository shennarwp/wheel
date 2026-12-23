package com.shennarwp.wheel.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.android.gms.maps.model.LatLng
import com.shennarwp.wheel.R
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.storage.GpxCodec
import com.shennarwp.wheel.data.SafFiles
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.HorizontalBarHistogram
import com.shennarwp.wheel.ui.components.LineChart
import com.shennarwp.wheel.ui.components.TrackMap
import com.shennarwp.wheel.ui.components.buildReplayTimeline
import com.shennarwp.wheel.ui.components.elevationChartSeries
import com.shennarwp.wheel.ui.components.replayFrameAt
import com.shennarwp.wheel.ui.components.speedChartSeries
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatGpxFileName
import com.shennarwp.wheel.ui.formatSignedDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTripStart
import com.shennarwp.wheel.ui.formatVehicleName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.max

@Composable
fun TripDetailScreen(
    repository: WheelRepository,
    tripId: String,
    startEditing: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reloadKey by remember { mutableStateOf(0) }
    var showEdit by rememberSaveable { mutableStateOf(startEditing) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var tripForExport by remember { mutableStateOf<Trip?>(null) }
    val trip by produceState<Trip?>(initialValue = null, repository, tripId, reloadKey) {
        value = repository.loadTrip(tripId)
    }
    val settings by produceState<AppSettings?>(initialValue = null, repository) {
        value = runCatching { repository.loadSettings() }.getOrNull()
    }
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository) {
        value = runCatching { repository.listVehicles() }.getOrDefault(emptyList())
    }

    val replayTimeline = remember(trip) { trip?.let { buildReplayTimeline(it) } ?: emptyList() }
    var replaySeconds by remember(trip?.id) { mutableStateOf(0.0) }
    var replayPlaying by remember(trip?.id) { mutableStateOf(false) }
    var replaySpeed by rememberSaveable { mutableStateOf(1f) }
    val totalReplaySeconds = replayTimeline.lastOrNull()?.replaySeconds ?: 0.0
    val replayFrame = remember(replayTimeline, replaySeconds) {
        replayFrameAt(replayTimeline, replaySeconds)
    }
    val showReplayCursor = replayPlaying || replaySeconds > 0.0
    val chartCursor = if (showReplayCursor) replayFrame?.realSeconds else null

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        if (uri != null) {
            val tripToExport = tripForExport
            tripForExport = null
            if (tripToExport != null) {
                scope.launch {
                    runCatching {
                        SafFiles.writeTextToUri(context, uri, GpxCodec.write(tripToExport))
                    }.onSuccess {
                        message = "GPX exported"
                    }.onFailure { error ->
                        message = "GPX export failed: ${error.message}"
                    }
                }
            }
        }
    }

    fun shareTrip(tripToShare: Trip) {
        try {
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            sharedDir.listFiles()?.forEach { existing ->
                if (existing.isFile && existing.name.endsWith(".gpx")) {
                    existing.delete()
                }
            }
            val file = File(sharedDir, formatGpxFileName(tripToShare))
            file.writeText(GpxCodec.write(tripToShare), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/gpx+xml"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, tripToShare.title.ifBlank { "Wheel trip" })
                clipData = ClipData.newUri(context.contentResolver, "Wheel trip GPX", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share trip GPX"))
        } catch (error: Exception) {
            message = "GPX share failed: ${error.message}"
        }
    }

    LaunchedEffect(replayPlaying, replaySpeed, totalReplaySeconds) {
        if (!replayPlaying) return@LaunchedEffect
        while (replayPlaying && replaySeconds < totalReplaySeconds) {
            delay(50)
            replaySeconds = (replaySeconds + 0.05 * replaySpeed).coerceAtMost(totalReplaySeconds)
        }
        if (replaySeconds >= totalReplaySeconds) {
            replayPlaying = false
        }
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
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                )
            }
            Text(
                trip?.title?.takeIf { it.isNotBlank() } ?: "Trip",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (trip != null) {
                IconButton(onClick = { showEdit = true }) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit trip",
                    )
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete trip",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        val current = trip
        if (current == null) {
            Text("Trip not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val stats = current.stats ?: TripStats()
        val thresholds = settings?.speedThresholds ?: SpeedThresholds()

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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
                onClick = {
                    tripForExport = current
                    exportLauncher.launch(formatGpxFileName(current))
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_file_download),
                    contentDescription = "Export GPX",
                )
            }
            IconButton(onClick = { shareTrip(current) }) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share GPX",
                )
            }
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
                thresholds = thresholds,
                highlightPosition = if (showReplayCursor) {
                    replayFrame?.let { LatLng(it.lat, it.lng) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Card(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Replay", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${formatDuration(replaySeconds)} / ${formatDuration(totalReplaySeconds)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            if (totalReplaySeconds <= 0.0) return@Button
                            if (!replayPlaying && replaySeconds >= totalReplaySeconds) {
                                replaySeconds = 0.0
                            }
                            replayPlaying = !replayPlaying
                        },
                        enabled = totalReplaySeconds > 0.0,
                    ) {
                        Text(if (replayPlaying) "Pause" else "Play")
                    }
                    if (replayFrame?.speedKmh != null && showReplayCursor) {
                        Text(
                            formatSpeed(replayFrame.speedKmh),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                val sliderRange = 0f..max(totalReplaySeconds.toFloat(), 0.001f)
                val sliderState = key(totalReplaySeconds) {
                    rememberSliderState(
                        replaySeconds.toFloat().coerceIn(sliderRange.start, sliderRange.endInclusive),
                        0,
                        sliderRange,
                    )
                }
                LaunchedEffect(replaySeconds) {
                    val target = replaySeconds.toFloat().coerceIn(sliderRange.start, sliderRange.endInclusive)
                    if (sliderState.value != target) {
                        sliderState.value = target
                    }
                }
                Slider(
                    state = sliderState,
                    onValueChange = { value ->
                        replayPlaying = false
                        replaySeconds = value.toDouble().coerceAtMost(totalReplaySeconds)
                    },
                    enabled = totalReplaySeconds > 0.0,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(1f, 2f, 4f, 8f, 16f).forEach { multiplier ->
                        FilterChip(
                            selected = replaySpeed == multiplier,
                            onClick = { replaySpeed = multiplier },
                            label = { Text("${multiplier.toInt()}×") },
                        )
                    }
                }
            }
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
                val etaSeconds = current.etaSeconds
                DetailRow(
                    "ETA",
                    etaSeconds?.let { formatDuration(it.toDouble()) + " (${current.etaSource ?: "routing"})" }
                        ?: "Not computed",
                )
                if (etaSeconds != null) {
                    val delta = stats.durationSeconds - etaSeconds.toDouble()
                    val percent = if (etaSeconds > 0) delta / etaSeconds * 100.0 else null
                    DetailRow(
                        "Actual vs ETA",
                        if (percent != null) {
                            "${formatSignedDuration(delta)} (${String.format(Locale.ROOT, "%+.0f%%", percent)})"
                        } else {
                            formatSignedDuration(delta)
                        },
                    )
                }
                DetailRow("Start address", current.startAddress ?: "—")
                DetailRow("End address", current.endAddress ?: "—")
                if (current.countries.isNotEmpty()) {
                    DetailRow("Countries", current.countries.joinToString(", "))
                }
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
                cursorX = chartCursor,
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
                cursorX = chartCursor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
        }
        Text("Time in speed buckets", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            val buckets = stats.timeInSpeedBuckets
            HorizontalBarHistogram(
                entries = buckets.seconds.mapIndexed { index, seconds ->
                    buckets.labelFor(index) to seconds
                },
                formatter = { formatDuration(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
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
        current.overspeed?.let { overspeed ->
            Text("Over-speed (OSM maxspeed)", style = MaterialTheme.typography.titleMedium)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DetailRow("Time over limit", formatDuration(overspeed.overLimitSeconds))
                    DetailRow("Distance over limit", formatDistance(overspeed.overLimitDistanceMeters))
                    DetailRow("Max overage", formatSpeed(overspeed.maxOverageKmh))
                    DetailRow(
                        "Matched roads",
                        "${formatDistance(overspeed.analyzedDistanceMeters)} · " +
                            formatDuration(overspeed.analyzedSeconds),
                    )
                    if (overspeed.analyzedSeconds <= 0.0) {
                        Text(
                            "No tagged OSM maxspeed roads matched this trip.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        HorizontalDivider()
        Text(
            "Offline DEM elevation comes in a later milestone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    val currentTrip = trip
    if (showDeleteConfirm && currentTrip != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete trip?") },
            text = {
                Text(
                    "Delete \"${currentTrip.title.ifBlank { "Untitled trip" }}\"? This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            runCatching { repository.deleteTrip(tripId) }
                                .onSuccess { onBack() }
                                .onFailure { error ->
                                    message = "Could not delete trip: ${error.message}"
                                }
                        }
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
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
