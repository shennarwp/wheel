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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.GpsSensitivity
import com.shennarwp.wheel.data.WheelRepository
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SettingsScreen(repository: WheelRepository) {
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    LaunchedEffect(repository) {
        settings = repository.loadSettings()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        val current = settings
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
            SettingsCard(
                title = "Default vehicle",
                body = current.defaultVehicleId ?: "Not set",
            )
            SettingsCard(
                title = "Map provider",
                body = current.mapProvider.name,
            )
            SettingsCard(
                title = "Triggers",
                body = "Car Bluetooth ${onOff(current.triggers.carBluetoothEnabled)} · " +
                    "Android Auto ${onOff(current.triggers.androidAutoEnabled)} · " +
                    "auto-stop delay ${current.triggers.autoStopDelaySeconds} s",
            )
            Text(
                "Backup/restore, GPX import, battery help, and Maps API key configuration will be wired in the next milestone.",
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

private fun onOff(value: Boolean): String = if (value) "on" else "off"
