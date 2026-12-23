package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.components.SwipeableTripCard
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.groupTripsByMonth
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    repository: WheelRepository,
    onOpenRecording: () -> Unit,
    onOpenTrip: (String) -> Unit,
    onEditTrip: (String) -> Unit,
    onOpenAllTrips: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val recordingStatus by RecordingController.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val trips by produceState(initialValue = emptyList<Trip>(), repository, refreshKey, dataVersion) {
        value = repository.listTripSummaries()
    }
    val hasMaxspeedData by produceState(initialValue = true, repository, refreshKey, dataVersion) {
        value = repository.hasMaxspeedIndex()
    }
    val last30Threshold = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
    val last30 = trips.filter { it.startUtcMs >= last30Threshold }
    val recentGroups = remember(trips) { groupTripsByMonth(trips.take(20)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Wheel", style = MaterialTheme.typography.headlineMedium)
        if (recordingStatus.isRecording || recordingStatus.isFinalizing) {
            OutlinedButton(onClick = onOpenRecording, modifier = Modifier.fillMaxWidth()) {
                Text(if (recordingStatus.isFinalizing) "Saving trip…" else "Open recording")
            }
        }
        if (!hasMaxspeedData) {
            Card(Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Enable over-speed analysis", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Download the offline OSM maxspeed data (~55 MB) in Settings to compare " +
                            "saved trips against road speed limits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Settings")
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryCard(
                title = "Last 30 days",
                distanceMeters = last30.sumOf { it.stats?.distanceMeters ?: 0.0 },
                tripCount = last30.size,
                modifier = Modifier.weight(1f),
            )
            SummaryCard(
                title = "All time",
                distanceMeters = trips.sumOf { it.stats?.distanceMeters ?: 0.0 },
                tripCount = trips.size,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Recent trips",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenAllTrips) {
                Text("All trips")
            }
        }
        if (trips.isEmpty()) {
            Text("No trips saved yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            recentGroups.forEach { group ->
                Text(
                    group.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                group.trips.forEach { trip ->
                    key(trip.id) {
                        SwipeableTripCard(
                            trip = trip,
                            onOpen = { onOpenTrip(trip.id) },
                            onEdit = { onEditTrip(trip.id) },
                            onDelete = {
                                scope.launch { repository.deleteTrip(trip.id) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    distanceMeters: Double,
    tripCount: Int,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(formatDistance(distanceMeters), style = MaterialTheme.typography.titleLarge)
            Text("$tripCount trips", style = MaterialTheme.typography.bodySmall)
        }
    }
}
