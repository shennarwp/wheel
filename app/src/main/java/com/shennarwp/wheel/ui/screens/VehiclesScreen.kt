package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository

@Composable
fun VehiclesScreen(repository: WheelRepository) {
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository) {
        value = repository.listVehicles()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Vehicles", style = MaterialTheme.typography.headlineMedium)
        if (vehicles.isEmpty()) {
            Text("No vehicles yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            vehicles.forEach { vehicle ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            vehicle.nickname.ifBlank { listOf(vehicle.make, vehicle.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { vehicle.id } },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val details = listOf(
                            vehicle.year?.toString(),
                            vehicle.make,
                            vehicle.model,
                            vehicle.plate.takeIf { it.isNotBlank() }?.let { "Plate $it" },
                            vehicle.fuelType.takeIf { it.isNotBlank() },
                        ).filterNotNull().joinToString(" · ")
                        if (details.isNotBlank()) {
                            Text(
                                details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Text(
            "Vehicle create/edit/delete and default-vehicle selection will be added in the next milestone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
