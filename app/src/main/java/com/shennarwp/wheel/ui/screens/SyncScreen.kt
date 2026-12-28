package com.shennarwp.wheel.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.storage.SyncFile
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.data.SyncRole
import com.shennarwp.wheel.data.SyncState
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.ConfirmDialog
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun SyncScreen(repository: WheelRepository, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val state by DeviceSync.state.collectAsStateWithLifecycle()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val tripCount by produceState(0, repository, dataVersion) { value = runCatching { repository.listTripSummaries().size }.getOrDefault(0) }
    var message by remember { mutableStateOf<String?>(null) }
    // The role that waits for its folder.
    var chosen by rememberSaveable { mutableStateOf(SyncRole.OFF) }
    var confirmsViewer by rememberSaveable { mutableStateOf(false) }

    suspend fun update() = if (DeviceSync.isViewer) DeviceSync.load(context, repository) else DeviceSync.save(context, repository)

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                message = try {
                    DeviceSync.enable(context, chosen, uri)
                    update()
                    null
                } catch (error: Exception) {
                    "Could not use this folder: ${error.message}"
                }
            }
        }
    }

    fun chooseFolder(role: SyncRole) {
        chosen = role
        folderLauncher.launch(state.folder)
    }

    SyncContent(
        state = state,
        tripCount = tripCount,
        message = message,
        onRole = { role ->
            val status = RecordingController.status.value
            message = null
            when {
                role == state.role -> Unit
                role == SyncRole.OFF -> scope.launch { DeviceSync.disable(context) }
                role == SyncRole.MAIN -> chooseFolder(role)
                status.isRecording || status.isFinalizing -> message = "Stop the trip first."
                else -> confirmsViewer = true
            }
        },
        onFolder = { chooseFolder(state.role) },
        onUpdate = { scope.launch { update() } },
        onBack = onBack,
    )

    if (confirmsViewer) {
        ConfirmDialog(
            title = "Only view on this device?",
            text = "Wheel will show what the main phone has. " +
                (if (tripCount > 0) "The ${formatCount(tripCount, "trip")} on this device will be replaced, and trips that the main phone doesn’t have are deleted. " else "") +
                "Recording and editing are off here until you change this back.",
            cancelLabel = "Cancel",
            confirmLabel = "Choose folder",
            icon = WheelIcons.Download,
            tone = if (tripCount > 0) KeyTone.Danger else KeyTone.Primary,
            onConfirm = {
                confirmsViewer = false
                chooseFolder(SyncRole.VIEWER)
            },
            onDismiss = { confirmsViewer = false },
        )
    }
}

@Composable
internal fun SyncContent(
    state: SyncState,
    tripCount: Int,
    message: String?,
    onRole: (SyncRole) -> Unit,
    onFolder: () -> Unit,
    onUpdate: () -> Unit,
    onBack: () -> Unit,
) {
    WheelPage(
        header = { BackHeader("Sync", onBack) },
        second = {
            SectionTitle("How it works", Modifier.padding(top = 28.dp, bottom = 4.dp))
            Caption(
                "The main phone records and saves everything in one file, “${SyncFile.NAME}”. An app such as Syncthing copies its folder " +
                    "to your other devices. Wheel loads the file there when you open it.",
            )
            Caption("The design and other settings stay as they are on each device.", Modifier.padding(top = 8.dp))
        },
    ) {
        SectionTitle("This device", Modifier.padding(top = 18.dp, bottom = 10.dp))
        SelectorKeys(
            listOf(SyncRole.OFF to "Off", SyncRole.MAIN to "Main phone", SyncRole.VIEWER to "Only view"),
            state.role,
            onRole,
            Modifier.edgeToEdge().fillMaxWidth(),
        )
        Caption(
            when (state.role) {
                SyncRole.OFF -> "Not synced with other devices"
                SyncRole.MAIN -> "Records, and saves its data for the others"
                SyncRole.VIEWER -> "Shows the trips of the main phone"
            },
            Modifier.padding(top = 8.dp),
        )
        message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.RedInk) }
        if (state.role != SyncRole.OFF) {
            Section("File", Modifier.padding(top = 22.dp)) {
                LinkRow("Folder", state.folderName, onFolder, divider = false, enabled = !state.isBusy, icon = WheelIcons.Download)
            }
            Caption(
                syncStatus(state, tripCount),
                Modifier.padding(top = 8.dp, bottom = 10.dp),
                if (state.problem != null && !state.isBusy) WheelColors.RedInk else WheelColors.Muted,
            )
            KeyTray(Modifier.edgeToEdge().fillMaxWidth()) {
                LabelKey(
                    if (state.role == SyncRole.MAIN) "Save now" else "Load now",
                    onUpdate,
                    Modifier.weight(1f),
                    if (state.role == SyncRole.MAIN) WheelIcons.Upload else WheelIcons.Download,
                    height = 50.dp,
                    enabled = !state.isBusy,
                )
            }
        }
    }
}

private val FileAtFormat = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

private fun fileAt(state: SyncState): String? = state.fileAtUtcMs?.let { FileAtFormat.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }

private fun syncStatus(state: SyncState, tripCount: Int): String {
    val time = fileAt(state)
    val isMain = state.role == SyncRole.MAIN
    return when {
        state.isBusy -> if (isMain) "Saving" else "Loading"
        state.problem != null -> state.problem + if (time == null) "." else if (isMain) ". Last saved $time." else ". Still showing the data from $time."
        time == null -> if (isMain) "Not saved yet" else "Not loaded yet"
        isMain -> "Last saved $time. Wheel saves the file again after each change."
        else -> "${formatCount(tripCount, "trip")}, as of $time"
    }
}

/** The line about the sync on the Settings page. */
internal fun syncSummary(state: SyncState): String {
    val time = fileAt(state)
    return when {
        state.role == SyncRole.OFF -> "Off"
        state.problem != null -> if (state.role == SyncRole.MAIN) "Saving failed" else "Loading failed"
        state.role == SyncRole.MAIN -> "Main phone"
        time == null -> "Only view"
        else -> "As of $time"
    }
}
