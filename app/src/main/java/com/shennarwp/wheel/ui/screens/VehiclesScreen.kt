package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.formatOdometerKm
import com.shennarwp.wheel.ui.formatVehicleName
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

@Composable
fun VehiclesScreen(repository: WheelRepository) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var vehicles by remember { mutableStateOf<List<Vehicle>?>(null) }
    var defaultVehicleId by remember { mutableStateOf<String?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var deletingVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository, dataVersion) {
        vehicles = repository.listVehicles()
        defaultVehicleId = repository.loadSettings().defaultVehicleId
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Vehicles", style = MaterialTheme.typography.headlineMedium)
            Button(
                onClick = {
                    editingVehicle = null
                    showEditor = true
                },
            ) {
                Text("Add vehicle")
            }
        }
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        val currentVehicles = vehicles
        if (currentVehicles == null) {
            Text("Loading…")
        } else if (currentVehicles.isEmpty()) {
            Text("No vehicles yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            currentVehicles.forEach { vehicle ->
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(formatVehicleName(vehicle), style = MaterialTheme.typography.titleSmall)
                            if (vehicle.id == defaultVehicleId) {
                                Text(
                                    "Default",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        val details = listOfNotNull(
                            vehicle.year?.toString(),
                            vehicle.make.takeIf { it.isNotBlank() },
                            vehicle.model.takeIf { it.isNotBlank() },
                            vehicle.plate.takeIf { it.isNotBlank() }?.let { "Plate $it" },
                            vehicle.fuelType.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (details.isNotBlank()) {
                            Text(
                                details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        vehicle.odometerKm?.let {
                            Text(
                                "Odometer: ${formatOdometerKm(it)} km",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (vehicle.notes.isNotBlank()) {
                            Text(vehicle.notes, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    editingVehicle = vehicle
                                    showEditor = true
                                },
                            ) {
                                Text("Edit")
                            }
                            if (vehicle.id != defaultVehicleId) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            repository.setDefaultVehicle(vehicle.id)
                                            defaultVehicleId = vehicle.id
                                            message = "Default vehicle set"
                                        }
                                    },
                                ) {
                                    Text("Set default")
                                }
                            }
                            TextButton(onClick = { deletingVehicle = vehicle }) {
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Assign a vehicle to a trip from the trip detail screen. New trips use the default vehicle.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showEditor) {
        VehicleEditDialog(
            vehicle = editingVehicle,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                scope.launch {
                    val existing = repository.listVehicles()
                    val updated = if (existing.any { it.id == saved.id }) {
                        existing.map { if (it.id == saved.id) saved else it }
                    } else {
                        existing + saved
                    }
                    repository.saveVehicles(updated)
                    vehicles = updated
                    showEditor = false
                    message = "Vehicle saved"
                }
            },
        )
    }

    deletingVehicle?.let { vehicle ->
        AlertDialog(
            onDismissRequest = { deletingVehicle = null },
            title = { Text("Delete vehicle?") },
            text = {
                Text(
                    "Delete \"${formatVehicleName(vehicle)}\"? Trips assigned to it keep the stored vehicle ID.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.deleteVehicle(vehicle.id)
                            vehicles = repository.listVehicles()
                            defaultVehicleId = repository.loadSettings().defaultVehicleId
                            deletingVehicle = null
                            message = "Vehicle deleted"
                        }
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingVehicle = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun VehicleEditDialog(
    vehicle: Vehicle?,
    onDismiss: () -> Unit,
    onSave: (Vehicle) -> Unit,
) {
    var make by remember(vehicle) { mutableStateOf(vehicle?.make.orEmpty()) }
    var model by remember(vehicle) { mutableStateOf(vehicle?.model.orEmpty()) }
    var yearText by remember(vehicle) { mutableStateOf(vehicle?.year?.toString().orEmpty()) }
    var plate by remember(vehicle) { mutableStateOf(vehicle?.plate.orEmpty()) }
    var nickname by remember(vehicle) { mutableStateOf(vehicle?.nickname.orEmpty()) }
    var fuelType by remember(vehicle) { mutableStateOf(vehicle?.fuelType.orEmpty()) }
    var odometerText by remember(vehicle) {
        mutableStateOf(vehicle?.odometerKm?.let { formatOdometerKm(it) }.orEmpty())
    }
    var notes by remember(vehicle) { mutableStateOf(vehicle?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (vehicle == null) "Add vehicle" else "Edit vehicle") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("Nickname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = make,
                    onValueChange = { make = it },
                    label = { Text("Make") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { yearText = it.filter(Char::isDigit) },
                    label = { Text("Year") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = it },
                    label = { Text("Plate") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = fuelType,
                    onValueChange = { fuelType = it },
                    label = { Text("Fuel type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = odometerText,
                    onValueChange = { input ->
                        odometerText = input.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    label = { Text("Odometer (km)") },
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
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val year = if (yearText.isBlank()) null else yearText.toIntOrNull()
                    val odometer = if (odometerText.isBlank()) {
                        null
                    } else {
                        odometerText.replace(',', '.').toDoubleOrNull()
                    }
                    if (yearText.isNotBlank() && year == null) {
                        error = "Year must be a number"
                        return@TextButton
                    }
                    if (odometerText.isNotBlank() && odometer == null) {
                        error = "Odometer must be a number"
                        return@TextButton
                    }
                    error = null
                    onSave(
                        Vehicle(
                            id = vehicle?.id ?: UUID.randomUUID().toString(),
                            make = make.trim(),
                            model = model.trim(),
                            year = year,
                            plate = plate.trim(),
                            nickname = nickname.trim(),
                            fuelType = fuelType.trim(),
                            odometerKm = odometer,
                            notes = notes.trim(),
                            guid = vehicle?.guid,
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
