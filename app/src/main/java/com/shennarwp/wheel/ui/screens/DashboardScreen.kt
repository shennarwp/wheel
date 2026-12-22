package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatTripStart

@Composable
fun DashboardScreen(
    repository: WheelRepository,
    onRecord: () -> Unit,
    onOpenTrip: (String) -> Unit,
) {
    val trips by produceState(initialValue = emptyList<Trip>(), repository) {
        value = repository.listTrips()
    }
    val last30Threshold = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
    val last30 = trips.filter { it.startUtcMs >= last30Threshold }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Wheel", style = MaterialTheme.typography.headlineMedium)
        Button(onClick = onRecord, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Record trip")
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
        Text("Recent trips", style = MaterialTheme.typography.titleMedium)
        if (trips.isEmpty()) {
            Text("No trips saved yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            trips.take(20).forEach { trip ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenTrip(trip.id) },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            trip.title.ifBlank { "Untitled trip" },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "${formatTripStart(trip)} · ${formatDistance(trip.stats?.distanceMeters ?: 0.0)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
