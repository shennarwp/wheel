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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.ActivityHeatmap
import com.shennarwp.wheel.ui.components.BarHistogram
import com.shennarwp.wheel.ui.components.ChartPoint
import com.shennarwp.wheel.ui.components.LineChart
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatSignedDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatVehicleName
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

@Composable
fun StatsScreen(repository: WheelRepository) {
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val allTrips by produceState(initialValue = emptyList<Trip>(), repository, dataVersion) {
        value = repository.listTripSummaries()
    }
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository, dataVersion) {
        value = repository.listVehicles()
    }
    var periodKey by rememberSaveable { mutableStateOf("all") }
    val cutoffMs = when (periodKey) {
        "30d" -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        "1y" -> System.currentTimeMillis() - 365L * 24 * 60 * 60 * 1000
        else -> Long.MIN_VALUE
    }
    val trips = allTrips.filter { it.startUtcMs >= cutoffMs }

    val stats = trips.mapNotNull { it.stats }
    val totalDistance = stats.sumOf { it.distanceMeters }
    val medianDuration = median(stats.map { it.durationSeconds })
    val medianDistance = median(stats.map { it.distanceMeters })
    val longest = trips.maxByOrNull { it.stats?.distanceMeters ?: 0.0 }

    val vehicleIds = vehicles.map { it.id }.toSet()
    val vehicleRows: List<Pair<Vehicle?, List<Trip>>> = buildList {
        vehicles.forEach { vehicle ->
            add(vehicle to trips.filter { it.vehicleId == vehicle.id })
        }
        val unassigned = trips.filter { it.vehicleId == null || it.vehicleId !in vehicleIds }
        if (unassigned.isNotEmpty()) {
            add(null to unassigned)
        }
    }

    val countryStats = trips.flatMap { trip ->
        trip.countries.distinct().map { country -> country to (trip.stats?.distanceMeters ?: 0.0) }
    }.groupBy({ it.first }, { it.second })
        .map { (country, distances) -> Triple(country, distances.size, distances.sum()) }
        .sortedByDescending { it.second }

    val hourCounts = IntArray(24)
    val weekdayCounts = IntArray(7)
    val weekdayHourCounts = List(7) { IntArray(24) }
    trips.forEach { trip ->
        val offset = ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60)
        val local = Instant.ofEpochMilli(trip.startUtcMs).atOffset(offset).toLocalDateTime()
        hourCounts[local.hour]++
        weekdayCounts[local.dayOfWeek.value - 1]++
        weekdayHourCounts[local.dayOfWeek.value - 1][local.hour]++
    }

    val etaTrips = trips.filter { it.etaSeconds != null && it.stats != null }
    val avgEtaDelta = if (etaTrips.isNotEmpty()) {
        etaTrips.sumOf { it.stats!!.durationSeconds - (it.etaSeconds ?: 0).toDouble() } / etaTrips.size
    } else {
        null
    }
    val avgEtaPercent = if (etaTrips.isNotEmpty()) {
        etaTrips.map { trip ->
            val eta = trip.etaSeconds ?: 0
            if (eta > 0) (trip.stats!!.durationSeconds - eta) / eta * 100.0 else 0.0
        }.average()
    } else {
        null
    }
    val etaTrendPoints = etaTrips
        .sortedBy { it.startUtcMs }
        .map { trip ->
            ChartPoint(
                x = trip.startUtcMs / 1000.0,
                y = (trip.stats?.durationSeconds ?: 0.0) - (trip.etaSeconds ?: 0).toDouble(),
            )
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Stats", style = MaterialTheme.typography.headlineMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("30d" to "30 days", "1y" to "1 year", "all" to "All time").forEach { (key, label) ->
                FilterChip(
                    selected = periodKey == key,
                    onClick = { periodKey = key },
                    label = { Text(label) },
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatRow("Trips", trips.size.toString())
                StatRow("Total distance", formatDistance(totalDistance))
                StatRow("Median distance", formatDistance(medianDistance))
                StatRow("Median duration", formatDuration(medianDuration))
                StatRow(
                    "Longest trip",
                    longest?.let { formatDistance(it.stats?.distanceMeters ?: 0.0) } ?: "—",
                )
            }
        }

        Text("Per vehicle", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (vehicleRows.isEmpty()) {
                    Text("No trips yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    vehicleRows.forEach { (vehicle, vehicleTrips) ->
                        val name = vehicle?.let { formatVehicleName(it) } ?: "Unassigned"
                        val distance = vehicleTrips.sumOf { it.stats?.distanceMeters ?: 0.0 }
                        StatRow(name, "${vehicleTrips.size} trips · ${formatDistance(distance)}")
                    }
                }
            }
        }

        Text("Countries", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (countryStats.isEmpty()) {
                    Text(
                        "No country data yet (requires geocoding).",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    countryStats.forEach { (country, count, distance) ->
                        StatRow(country, "$count trips · ${formatDistance(distance)}")
                    }
                }
            }
        }

        Text("You vs ETA", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatRow("Trips with ETA", etaTrips.size.toString())
                StatRow(
                    "Avg actual − ETA",
                    if (avgEtaDelta != null && avgEtaPercent != null) {
                        "${formatSignedDuration(avgEtaDelta)} (${String.format(Locale.ROOT, "%+.0f%%", avgEtaPercent)})"
                    } else {
                        "—"
                    },
                )
            }
        }

        Text("ETA trend (actual − ETA)", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            LineChart(
                series = if (etaTrendPoints.size >= 2) listOf(etaTrendPoints) else emptyList(),
                formatter = { formatSignedDuration(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
        }

        val overspeedTrips = trips.filter { (it.overspeed?.analyzedSeconds ?: 0.0) > 0.0 }
        val overspeedSeconds = trips.sumOf { it.overspeed?.overLimitSeconds ?: 0.0 }
        val overspeedDistance = trips.sumOf { it.overspeed?.overLimitDistanceMeters ?: 0.0 }
        val maxOverage = trips.mapNotNull { it.overspeed?.maxOverageKmh }.maxOrNull() ?: 0.0
        Text("Over-speed (OSM maxspeed)", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatRow("Analyzed trips", overspeedTrips.size.toString())
                StatRow("Time over limit", formatDuration(overspeedSeconds))
                StatRow("Distance over limit", formatDistance(overspeedDistance))
                StatRow("Max overage", formatSpeed(maxOverage))
            }
        }

        Text("Start time (local hour)", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            BarHistogram(
                counts = hourCounts.toList(),
                labels = listOf("00", "06", "12", "18", "23"),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
        }

        Text("Start weekday", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            BarHistogram(
                counts = weekdayCounts.toList(),
                labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
        }

        Text("Activity heatmap", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            ActivityHeatmap(
                weekdayHourCounts = weekdayHourCounts.map { it.toList() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            )
        }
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
