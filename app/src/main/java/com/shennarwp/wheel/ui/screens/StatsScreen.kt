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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration

@Composable
fun StatsScreen(repository: WheelRepository) {
    val trips by produceState(initialValue = emptyList<Trip>(), repository) {
        value = repository.listTrips()
    }
    val stats = trips.mapNotNull { it.stats }
    val totalDistance = stats.sumOf { it.distanceMeters }
    val medianDuration = median(stats.map { it.durationSeconds })
    val longest = stats.maxByOrNull { it.distanceMeters }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Stats", style = MaterialTheme.typography.headlineMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatRow("Trips", trips.size.toString())
                StatRow("Total distance", formatDistance(totalDistance))
                StatRow("Median duration", formatDuration(medianDuration))
                StatRow(
                    "Longest trip",
                    longest?.let { formatDistance(it.distanceMeters) } ?: "—",
                )
            }
        }
        Text(
            "Per-vehicle, countries, time-of-day/weekday histograms, and You-vs-ETA stats will be added in the next milestones.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

private fun median(values: List<Double>): Double {
    if (values.isEmpty()) return 0.0
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) {
        sorted[middle]
    } else {
        (sorted[middle - 1] + sorted[middle]) / 2.0
    }
}
