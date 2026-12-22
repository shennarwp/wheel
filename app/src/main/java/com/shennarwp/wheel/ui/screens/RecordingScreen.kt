package com.shennarwp.wheel.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.components.TrackMap
import com.shennarwp.wheel.ui.formatDuration
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun RecordingScreen(
    repository: WheelRepository,
    autoStart: Boolean,
    onOpenDashboard: () -> Unit,
) {
    val context = LocalContext.current
    val status by RecordingController.status.collectAsStateWithLifecycle()
    var pendingAutoStart by rememberSaveable { mutableStateOf(autoStart) }
    var pendingSource by remember { mutableStateOf(TriggerSource.APP_SHORTCUT) }
    var showMap by rememberSaveable { mutableStateOf(false) }
    val thresholds by produceState(initialValue = SpeedThresholds(), repository) {
        value = runCatching { repository.loadSettings().speedThresholds }.getOrDefault(SpeedThresholds())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (RecordingController.canStart(context)) {
            RecordingController.start(context.applicationContext, pendingSource)
        }
    }

    fun requestStart(source: TriggerSource) {
        pendingSource = source
        if (RecordingController.canStart(context)) {
            RecordingController.start(context.applicationContext, source)
        } else {
            val permissions = buildList {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            permissionLauncher.launch(permissions.toTypedArray())
        }
    }

    LaunchedEffect(pendingAutoStart) {
        if (pendingAutoStart) {
            pendingAutoStart = false
            requestStart(TriggerSource.APP_SHORTCUT)
        }
    }

    val elapsedSeconds by produceState(
        initialValue = 0L,
        status.isRecording,
        status.startedAtUtcMs,
    ) {
        while (true) {
            val current = RecordingController.status.value
            val started = current.startedAtUtcMs
            if (!current.isRecording || started == null) {
                value = 0L
                break
            }
            value = ((System.currentTimeMillis() - started) / 1_000L).coerceAtLeast(0L)
            delay(1_000)
        }
    }

    val latestPoint = status.liveSegments.lastOrNull()?.points?.lastOrNull()
    val headingText = latestPoint?.bearingDegrees?.let { String.format(Locale.ROOT, "%.0f°", it) } ?: "—"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Recording", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        Text(
            String.format(Locale.ROOT, "%.0f", status.liveSpeedKmh),
            style = MaterialTheme.typography.displayLarge,
        )
        Text("km/h", style = MaterialTheme.typography.titleMedium)
        Text("Heading: $headingText", style = MaterialTheme.typography.bodyMedium)
        Text("Elapsed ${formatDuration(elapsedSeconds.toDouble())}", style = MaterialTheme.typography.bodyMedium)
        Text(
            "Trigger: ${status.triggerSource?.name?.replace('_', ' ') ?: "—"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { showMap = !showMap },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (showMap) "Hide map" else "Show map")
        }
        if (showMap) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
            ) {
                TrackMap(
                    segments = status.liveSegments,
                    thresholds = thresholds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        when {
            status.isFinalizing -> {
                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Saving trip…")
                }
            }

            status.isRecording -> {
                Button(
                    onClick = { RecordingController.stop(context) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Stop recording")
                }
            }

            else -> {
                Button(
                    onClick = { requestStart(TriggerSource.MANUAL) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Start recording")
                }
            }
        }
        status.lastSavedTripId?.let {
            Text("Trip saved", color = MaterialTheme.colorScheme.primary)
        }
        status.lastError?.let {
            Text("Save failed: $it", color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = onOpenDashboard) {
            Text("Open dashboard")
        }
    }
}
