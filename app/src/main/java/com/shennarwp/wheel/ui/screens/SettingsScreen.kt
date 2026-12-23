package com.shennarwp.wheel.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.GpsSensitivity
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.storage.BackupImportMode
import com.shennarwp.wheel.data.SafFiles
import com.shennarwp.wheel.data.WheelRepository
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SettingsScreen(repository: WheelRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var showThresholdEditor by remember { mutableStateOf(false) }

    LaunchedEffect(repository) {
        settings = repository.loadSettings()
    }

    fun exportBackup(uri: Uri) {
        scope.launch {
            busy = true
            message = null
            val tempRoot = File(context.cacheDir, "wheel-export-${System.nanoTime()}").apply { mkdirs() }
            try {
                val zipFile = File(tempRoot, "wheel-backup.zip")
                val result = repository.exportBackup(zipFile)
                SafFiles.writeFileToUri(context, uri, zipFile)
                val counts = result.manifest.counts
                message = "Backup exported: ${counts.trips} trip(s), ${counts.vehicles} vehicle(s)"
            } catch (error: Exception) {
                message = "Backup export failed: ${error.message}"
            } finally {
                busy = false
                tempRoot.deleteRecursively()
            }
        }
    }

    fun importBackup(uri: Uri, mode: BackupImportMode) {
        scope.launch {
            busy = true
            message = null
            val tempRoot = File(context.cacheDir, "wheel-restore-${System.nanoTime()}").apply { mkdirs() }
            try {
                val zipFile = SafFiles.copyToTempFile(context, uri, tempRoot)
                val result = repository.importBackup(zipFile, mode)
                message = when (mode) {
                    BackupImportMode.MERGE -> "Backup merged: ${result.importedTrips.size} trip(s) imported, " +
                        "${result.skippedTripIds.size} skipped, ${result.vehiclesAdded} vehicle(s) added"

                    BackupImportMode.REPLACE -> "Backup restored: ${result.importedTrips.size} trip(s), " +
                        "${result.vehiclesAdded} vehicle(s)"
                }
                settings = repository.loadSettings()
            } catch (error: Exception) {
                message = "Backup restore failed: ${error.message}"
            } finally {
                busy = false
                tempRoot.deleteRecursively()
            }
        }
    }

    fun importGpx(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            busy = true
            message = null
            val tempRoot = File(context.cacheDir, "wheel-gpx-import-${System.nanoTime()}").apply { mkdirs() }
            try {
                val files = uris.map { uri -> SafFiles.copyToTempFile(context, uri, tempRoot) }
                val result = repository.importGpxFiles(files)
                message = buildString {
                    append("Imported ${result.imported.size} trip(s)")
                    if (result.duplicateCount > 0) {
                        append(", skipped ${result.duplicateCount} duplicate(s)")
                    }
                    if (result.errors.isNotEmpty()) {
                        append(", ${result.errors.size} error(s): ${result.errors.first()}")
                    }
                }
            } catch (error: Exception) {
                message = "GPX import failed: ${error.message}"
            } finally {
                busy = false
                tempRoot.deleteRecursively()
            }
        }
    }

    fun importFuelio(uri: Uri) {
        scope.launch {
            busy = true
            message = null
            val tempRoot = File(context.cacheDir, "wheel-fuelio-import-${System.nanoTime()}").apply { mkdirs() }
            try {
                val zipFile = SafFiles.copyToTempFile(context, uri, tempRoot)
                val result = repository.importFuelioBackup(zipFile)
                message = buildString {
                    append("Fuelio import: ${result.importedTrips.size} trip(s)")
                    if (result.vehiclesAdded > 0 || result.vehiclesUpdated > 0) {
                        append(", vehicles +${result.vehiclesAdded}/~${result.vehiclesUpdated}")
                    }
                    if (result.duplicateCount > 0) {
                        append(", skipped ${result.duplicateCount} duplicate(s)")
                    }
                    if (result.warnings.isNotEmpty()) {
                        append(", ${result.warnings.size} warning(s): ${result.warnings.first()}")
                    }
                }
            } catch (error: Exception) {
                message = "Fuelio import failed: ${error.message}"
            } finally {
                busy = false
                tempRoot.deleteRecursively()
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) exportBackup(uri)
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) pendingBackupUri = uri
    }
    val gpxImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        importGpx(uris)
    }
    val fuelioImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importFuelio(uri)
    }
    val suggestedBackupName = remember {
        val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm", Locale.ROOT).format(LocalDateTime.now())
        "wheel-backup-$stamp.zip"
    }

    pendingBackupUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingBackupUri = null },
            title = { Text("Restore backup") },
            text = {
                Text(
                    "Merge keeps current data and skips trip IDs already present. " +
                        "Replace deletes all current trips, vehicles, and settings before importing the backup.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingBackupUri = null
                        importBackup(uri, BackupImportMode.MERGE)
                    },
                ) {
                    Text("Merge")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            pendingBackupUri = null
                            importBackup(uri, BackupImportMode.REPLACE)
                        },
                    ) {
                        Text("Replace")
                    }
                    TextButton(onClick = { pendingBackupUri = null }) {
                        Text("Cancel")
                    }
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        SettingsCard(
            title = "Backup, restore & GPX import",
            body = "Backup ZIP contains trips, vehicles and settings. GPX import accepts one or more .gpx " +
                "files or a ZIP of GPX files; duplicates are skipped. Fuelio backup import migrates " +
                "Fuelio vehicles and TripLog tracks (fuel and cost logs are skipped).",
        )
        OutlinedButton(
            onClick = { exportLauncher.launch(suggestedBackupName) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Export backup (ZIP)")
        }
        OutlinedButton(
            onClick = { backupImportLauncher.launch(arrayOf("*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Restore backup (ZIP)")
        }
        OutlinedButton(
            onClick = { gpxImportLauncher.launch(arrayOf("*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Import GPX files (single, multiple, or ZIP)")
        }
        OutlinedButton(
            onClick = { fuelioImportLauncher.launch(arrayOf("*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Import Fuelio backup (ZIP)")
        }
        if (busy) {
            Text("Working…", style = MaterialTheme.typography.bodySmall)
        }
        message?.let { text ->
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        val current = settings
        PermissionsSection()
        if (current == null) {
            Text("Loading…")
        } else {
            val filter = current.gpsFilter
            SettingsCard(
                title = "GPS filtering",
                body = "Sensitivity ${filter.sensitivity.name} · accuracy ≤ ${filter.accMaxMeters.toInt()} m · " +
                    "max ${filter.maxSpeedKmh.toInt()} km/h · gap ${filter.gapSeconds.toInt()} s · " +
                    "K=${filter.corroborationK} · mock ${if (filter.rejectMock) "rejected" else "allowed"}",
            )
            val next = if (filter.sensitivity == GpsSensitivity.NORMAL) GpsSensitivity.STRICT else GpsSensitivity.NORMAL
            OutlinedButton(
                onClick = {
                    val updated = current.copy(gpsFilter = filter.withSensitivity(next))
                    settings = updated
                    scope.launch { repository.saveSettings(updated) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Switch GPS sensitivity to ${next.name}")
            }
            SettingsCard(
                title = "Speed thresholds",
                body = current.speedThresholds.thresholdsKmh.joinToString(" / ") {
                    String.format(Locale.ROOT, "%.0f", it)
                } + " km/h",
            )
            OutlinedButton(
                onClick = { showThresholdEditor = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Edit speed thresholds")
            }
            if (showThresholdEditor) {
                ThresholdsDialog(
                    thresholds = current.speedThresholds.thresholdsKmh,
                    onDismiss = { showThresholdEditor = false },
                    onSave = { edges ->
                        val updated = current.copy(speedThresholds = SpeedThresholds(edges))
                        settings = updated
                        showThresholdEditor = false
                        scope.launch { repository.saveSettings(updated) }
                    },
                )
            }
            SettingsCard(
                title = "Default vehicle",
                body = current.defaultVehicleId ?: "Not set",
            )
            SettingsCard(
                title = "Map provider",
                body = current.mapProvider.name,
            )
            MaxspeedSection(repository)
            TriggersSection(
                triggers = current.triggers,
                onUpdate = { updatedTriggers ->
                    val updatedSettings = current.copy(triggers = updatedTriggers)
                    settings = updatedSettings
                    scope.launch { repository.saveSettings(updatedSettings) }
                },
            )
            Text(
                "Routing and reverse geocoding send trip start/end coordinates to Google Maps Platform.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ThresholdsDialog(
    thresholds: List<Double>,
    onDismiss: () -> Unit,
    onSave: (List<Double>) -> Unit,
) {
    var text by remember(thresholds) {
        mutableStateOf(
            thresholds.joinToString(", ") {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            },
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Speed thresholds") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter ascending km/h boundaries (e.g. 30, 50, 80, 120).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Thresholds (km/h)") },
                    singleLine = true,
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
                    val tokens = text.split(',', ';', ' ', '\t', '\n')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val parsed = tokens.map { it.toDoubleOrNull() }
                    if (parsed.isEmpty() || parsed.any { it == null || it <= 0.0 }) {
                        error = "Enter comma-separated positive speeds"
                        return@TextButton
                    }
                    val edges = parsed.filterNotNull().distinct().sorted()
                    if (edges.size > 8) {
                        error = "Maximum 8 thresholds"
                        return@TextButton
                    }
                    onSave(edges)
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
