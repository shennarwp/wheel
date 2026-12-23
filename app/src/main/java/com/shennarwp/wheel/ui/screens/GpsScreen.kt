package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.GpsSensitivity
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** State of the offline speed limit data. [bytes] is null while nothing is downloaded. */
internal data class SpeedLimitData(
    val bytes: Long? = null,
    val busy: Boolean = false,
    val progress: Float? = null,
    val message: String? = null,
)

@Composable
fun GpsScreen(repository: WheelRepository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    var data by remember { mutableStateOf(SpeedLimitData()) }
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository) { value = repository.listVehicles() }

    suspend fun downloadedBytes(): Long? = withContext(Dispatchers.IO) {
        repository.maxspeedIndexBytes().takeIf { repository.hasMaxspeedIndex() }
    }
    LaunchedEffect(repository) {
        settings = repository.loadSettings()
        data = data.copy(bytes = downloadedBytes())
    }

    fun update(change: (AppSettings) -> AppSettings) {
        val updated = change(settings ?: return)
        settings = updated
        repository.saveSettings(updated)
    }

    GpsContent(
        settings = settings ?: return,
        vehicles = vehicles,
        data = data,
        onSensitivity = { value -> update { it.copy(gpsFilter = it.gpsFilter.withSensitivity(value)) } },
        onDownload = {
            scope.launch {
                data = data.copy(busy = true, progress = 0f, message = null)
                val message = try {
                    repository.downloadMaxspeedIndex { fraction ->
                        scope.launch { if (data.busy) data = data.copy(progress = fraction) }
                    }
                    data = data.copy(bytes = downloadedBytes(), progress = null, message = "Checking your saved trips")
                    repository.analyzePendingOverspeed()
                    "Saved trips checked"
                } catch (error: Exception) {
                    "Could not finish: ${error.message}"
                }
                data = SpeedLimitData(bytes = downloadedBytes(), message = message)
            }
        },
        onDeleteData = {
            scope.launch {
                val message = runCatching { repository.deleteMaxspeedIndex() }
                    .fold({ null }, { "Could not delete the data: ${it.message}" })
                data = SpeedLimitData(bytes = downloadedBytes(), message = message)
            }
        },
        onDefaultVehicle = { id -> update { it.copy(defaultVehicleId = id) } },
        onBack = onBack,
    )
}

@Composable
internal fun GpsContent(
    settings: AppSettings,
    vehicles: List<Vehicle>,
    data: SpeedLimitData,
    onSensitivity: (GpsSensitivity) -> Unit,
    onDownload: () -> Unit,
    onDeleteData: () -> Unit,
    onDefaultVehicle: (String?) -> Unit,
    onBack: () -> Unit,
) {
    var choosingVehicle by remember { mutableStateOf(false) }
    val filter = settings.gpsFilter

    WheelPage(header = { BackHeader("GPS and maps", onBack) }) {
        SectionTitle("GPS sensitivity", Modifier.padding(top = 18.dp, bottom = 10.dp))
        SelectorKeys(
            listOf(GpsSensitivity.NORMAL to "Normal", GpsSensitivity.STRICT to "Strict"),
            filter.sensitivity,
            onSensitivity,
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        ValueRow("Accuracy", "${filter.accMaxMeters.toInt()} m or better")
        ValueRow("Highest speed", "${filter.maxSpeedKmh.toInt()} km/h")
        ValueRow("Counts as a gap after", "${filter.gapSeconds.toInt()} s")
        ValueRow("Mock locations", if (filter.rejectMock) "Rejected" else "Accepted", divider = false)

        SectionTitle("Speed limit data", Modifier.padding(top = 18.dp, bottom = 8.dp))
        SpeedLimitSection(data, onDownload, onDeleteData)

        SectionTitle("Defaults", Modifier.padding(top = 18.dp))
        ValueRow("Map provider", "Google")
        LinkRow(
            title = "Default vehicle",
            subtitle = vehicles.firstOrNull { it.id == settings.defaultVehicleId }?.let(::formatVehicleName) ?: "Not set",
            onClick = { choosingVehicle = true },
            divider = false,
        )
        Caption(
            "Routing and address lookup send each trip’s start and end points to Google Maps Platform.",
            Modifier.padding(top = 14.dp),
        )
    }

    if (choosingVehicle) {
        WheelSheet("Default vehicle", onDismiss = { choosingVehicle = false }) {
            VehicleKeys(vehicles, settings.defaultVehicleId) {
                onDefaultVehicle(it)
                choosingVehicle = false
            }
            Caption(
                if (vehicles.isEmpty()) "Add a vehicle first, under Vehicles." else "Used for new trips.",
                Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun SpeedLimitSection(data: SpeedLimitData, onDownload: () -> Unit, onDelete: () -> Unit) {
    val size = data.bytes?.let { String.format(Locale.ROOT, "%.1f MB", it / 1_000_000.0) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text("Germany")
            Caption("OpenStreetMap, ${size ?: "about 55 MB"}")
        }
        if (size != null) {
            Row(
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(WheelColors.GreenDim)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(WheelIcons.Check, null, Modifier.size(18.dp), WheelColors.Green)
                Text("Downloaded", style = WheelType.RowBold, color = WheelColors.Green)
            }
        }
    }
    KeyTray(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        LabelKey(
            label = when {
                data.busy -> data.progress?.let { "${(it * 100).toInt()}%" } ?: "Working"
                size != null -> "Update"
                else -> "Download"
            },
            onClick = onDownload,
            modifier = Modifier.weight(1f),
            icon = WheelIcons.Download,
            height = 52.dp,
            enabled = !data.busy,
        )
        if (size != null) {
            LabelKey(
                "Delete",
                onDelete,
                Modifier.weight(1f),
                WheelIcons.Trash,
                contentColor = WheelColors.RedInk,
                height = 52.dp,
                enabled = !data.busy,
            )
        }
    }
    if (data.busy && data.progress != null) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp).background(WheelColors.Track)) {
            Box(Modifier.fillMaxWidth(data.progress.coerceIn(0f, 1f)).fillMaxHeight().background(WheelColors.Amber))
        }
    }
    data.message?.let { Caption(it, Modifier.padding(top = 10.dp), WheelColors.Ink) }
    Caption(
        "Compares each finished trip with the speed limits. Roads without a limit in the data are skipped.",
        Modifier.padding(top = 10.dp),
    )
}
