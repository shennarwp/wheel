package com.shennarwp.wheel.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.storage.AutoBackupFiles
import com.shennarwp.wheel.core.storage.BackupImportMode
import com.shennarwp.wheel.core.storage.FuelioImportResult
import com.shennarwp.wheel.core.storage.GpxImportResult
import com.shennarwp.wheel.data.AutoBackup
import com.shennarwp.wheel.data.AutoBackupState
import com.shennarwp.wheel.data.SafFiles
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.PageSection
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.StackedKey
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupScreen(repository: WheelRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var restoreUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    /** Runs one job with its own temporary folder and reports the text it returns. */
    fun run(progress: String, failure: String, job: suspend (File) -> String) {
        scope.launch {
            busy = true
            message = progress
            val directory = File(context.cacheDir, "wheel-transfer-${System.nanoTime()}").apply { mkdirs() }
            message = try {
                job(directory)
            } catch (error: Exception) {
                "$failure: ${error.message}"
            } finally {
                busy = false
                directory.deleteRecursively()
            }
        }
    }

    val autoBackup by AutoBackup.state.collectAsStateWithLifecycle()
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                message = try {
                    AutoBackup.enable(context.applicationContext, uri)
                    null
                } catch (error: Exception) {
                    "Could not use this folder: ${error.message}"
                }
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            run("Exporting", "Could not export the backup") { directory ->
                val zip = File(directory, "wheel-backup.zip")
                val counts = repository.exportBackup(zip).manifest.counts
                withContext(Dispatchers.IO) { SafFiles.writeFileToUri(context, uri, zip) }
                "Exported ${formatCount(counts.trips, "trip")} and ${formatCount(counts.vehicles, "vehicle")}."
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri
    }
    val gpxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            run("Importing", "Could not import the files") { directory ->
                val result = repository.importGpxFiles(uris.map { copy(context, it, directory) })
                importSummary(result) + if (repository.lookups.isAvailable && result.imported.isNotEmpty()) LOOKUP_NOTE else ""
            }
        }
    }
    val fuelioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            run("Importing", "Could not import the Fuelio backup") { directory ->
                val result = repository.importFuelioBackup(copy(context, uri, directory))
                fuelioSummary(result) + if (repository.lookups.isAvailable && result.importedTrips.isNotEmpty()) LOOKUP_NOTE else ""
            }
        }
    }

    BackupContent(
        busy = busy,
        message = message,
        onExport = {
            val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm", Locale.ROOT).format(LocalDateTime.now())
            exportLauncher.launch("wheel-backup-$stamp.zip")
        },
        onRestore = { restoreLauncher.launch(arrayOf("*/*")) },
        onImportGpx = { gpxLauncher.launch(arrayOf("*/*")) },
        onImportFuelio = { fuelioLauncher.launch(arrayOf("*/*")) },
        onBack = onBack,
        autoBackup = autoBackup,
        onAutoBackup = { on -> if (on) folderLauncher.launch(null) else AutoBackup.disable(context.applicationContext) },
        onFolder = { folderLauncher.launch(autoBackup.folder) },
    )

    restoreUri?.let { uri ->
        fun restore(mode: BackupImportMode) {
            restoreUri = null
            run("Restoring", "Could not restore the backup") { directory ->
                val result = repository.importBackup(copy(context, uri, directory), mode)
                val trips = formatCount(result.importedTrips.size, "trip")
                val vehicles = formatCount(result.vehiclesAdded, "vehicle")
                val skipped = result.skippedTripIds.size
                "Restored $trips and $vehicles." + if (skipped > 0) " Skipped $skipped you already have." else ""
            }
        }
        RestoreSheet(
            onMerge = { restore(BackupImportMode.MERGE) },
            onReplace = { restore(BackupImportMode.REPLACE) },
            onDismiss = { restoreUri = null },
        )
    }
}

private const val LOOKUP_NOTE = " Addresses and ETAs follow in the next minutes."

private suspend fun copy(context: Context, uri: Uri, directory: File): File = withContext(Dispatchers.IO) {
    SafFiles.copyToTempFile(context, uri, directory)
}

private fun fuelioSummary(result: FuelioImportResult): String = buildString {
    append("Imported ${formatCount(result.importedTrips.size, "trip")}.")
    append(" Added ${formatCount(result.vehiclesAdded, "vehicle")}")
    append(if (result.vehiclesUpdated > 0) ", updated ${result.vehiclesUpdated}." else ".")
    if (result.duplicateCount > 0) append(" Skipped ${result.duplicateCount} you already have.")
    if (result.warnings.isNotEmpty()) {
        append(" ${formatCount(result.warnings.size, "warning")}: ${result.warnings.first()}")
    }
}

private fun importSummary(result: GpxImportResult): String = buildString {
    append("Imported ${formatCount(result.imported.size, "trip")}.")
    if (result.duplicateCount > 0) append(" Skipped ${result.duplicateCount} you already have.")
    if (result.errors.isNotEmpty()) {
        append(" ${formatCount(result.errors.size, "file")} could not be read: ${result.errors.first()}")
    }
}

@Composable
internal fun BackupContent(
    busy: Boolean,
    message: String?,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onImportGpx: () -> Unit,
    onImportFuelio: () -> Unit,
    onBack: () -> Unit,
    autoBackup: AutoBackupState = AutoBackupState(),
    onAutoBackup: (Boolean) -> Unit = {},
    onFolder: () -> Unit = {},
) {
    // The next file of the main phone would replace what is restored or imported.
    val isViewer = LocalIsViewer.current
    WheelPage(
        header = { BackHeader(if (isViewer) "Backup" else "Backup and import", onBack) },
        second = {
            if (isViewer) return@WheelPage
            Section("Import from other apps", Modifier.padding(top = 28.dp)) {
                LinkRow("GPX files", "One or more files, or a ZIP", onImportGpx, enabled = !busy, icon = WheelIcons.Map)
                LinkRow("Fuelio backup", "Vehicles and trip tracks", onImportFuelio, divider = false, enabled = !busy, icon = WheelIcons.Car)
            }
            Caption(
                "Trips you already have are skipped. Fuel and cost logs from Fuelio are not imported.",
                Modifier.padding(top = 12.dp),
            )
        },
    ) {
        message?.let { Caption(it, Modifier.padding(top = 16.dp), WheelColors.Ink) }
        PageSection("Backup", Modifier.padding(top = 18.dp))
        Caption("One ZIP file with your trips, vehicles, fuel logs, costs, reminders and settings. Fuel logs and costs are also in it as CSV files for a spreadsheet.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        KeyTray(Modifier.fillMaxWidth()) {
            StackedKey("Export backup", WheelIcons.Upload, onExport, Modifier.weight(1f), enabled = !busy)
            if (!isViewer) StackedKey("Restore backup", WheelIcons.Download, onRestore, Modifier.weight(1f), enabled = !busy)
        }
        Section("Automatic backup", Modifier.padding(top = 28.dp)) {
            val isOn = autoBackup.folder != null
            SwitchRow(
                title = "Every week",
                subtitle = "To a folder you choose",
                icon = WheelIcons.Automatic,
                checked = isOn,
                onCheckedChange = onAutoBackup,
                divider = isOn,
            )
            if (isOn) LinkRow("Folder", autoBackup.folderName, onFolder, divider = false, icon = WheelIcons.Download)
        }
        Caption(
            autoBackupStatus(autoBackup),
            Modifier.padding(top = 8.dp),
            if (autoBackup.hasFailed) WheelColors.RedInk else WheelColors.Muted,
        )
    }
}

private val SavedAtFormat = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

private fun autoBackupStatus(state: AutoBackupState): String {
    val savedAt = state.lastSavedAtUtcMs?.let { SavedAtFormat.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }
    return when {
        state.folder == null -> "Wheel keeps the last ${AutoBackupFiles.KEEP} and removes older ones."
        state.hasFailed && savedAt != null -> "The last backup failed. Try choosing the folder again. Last saved $savedAt."
        state.hasFailed -> "The backup failed. Try choosing the folder again."
        savedAt == null -> "The first backup is saved shortly."
        else -> "Last saved $savedAt. Wheel keeps the last ${AutoBackupFiles.KEEP}."
    }
}

@Composable
private fun RestoreSheet(onMerge: () -> Unit, onReplace: () -> Unit, onDismiss: () -> Unit) {
    WheelSheet("Restore backup", onDismiss) {
        Caption("Merge adds what is missing and keeps everything you have now.")
        Caption(
            "Replace first deletes all trips, vehicles and settings on this phone. This can’t be undone.",
            Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(18.dp))
        KeyTray(Modifier.fillMaxWidth()) {
            LabelKey("Replace all", onReplace, Modifier.weight(1f), tone = KeyTone.Danger)
            LabelKey("Merge", onMerge, Modifier.weight(1f), tone = KeyTone.Primary)
        }
        Spacer(Modifier.height(12.dp))
        KeyTray(Modifier.fillMaxWidth()) {
            LabelKey("Cancel", onDismiss, Modifier.weight(1f), height = 52.dp)
        }
    }
}
