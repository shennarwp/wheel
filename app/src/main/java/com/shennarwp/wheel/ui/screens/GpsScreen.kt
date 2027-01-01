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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.GpsSensitivity
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.PageSection
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    suspend fun downloadedBytes(): Long? = withContext(Dispatchers.IO) {
        repository.speedLimits.sizeBytes().takeIf { repository.speedLimits.isDownloaded() }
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
        data = data,
        onSensitivity = { value -> update { it.copy(gpsFilter = it.gpsFilter.withSensitivity(value)) } },
        onDownload = {
            scope.launch {
                data = data.copy(busy = true, progress = 0f, message = null)
                val message = try {
                    repository.speedLimits.download { fraction ->
                        scope.launch { if (data.busy) data = data.copy(progress = fraction) }
                    }
                    data = data.copy(bytes = downloadedBytes(), progress = null, message = "Checking your saved trips")
                    repository.lookups.analyzePendingOverspeed()
                    "Saved trips checked"
                } catch (error: Exception) {
                    "Could not finish: ${error.message}"
                }
                data = SpeedLimitData(bytes = downloadedBytes(), message = message)
            }
        },
        onDeleteData = {
            scope.launch {
                val message = runCatching { repository.speedLimits.delete() }
                    .fold({ null }, { "Could not delete the data: ${it.message}" })
                data = SpeedLimitData(bytes = downloadedBytes(), message = message)
            }
        },
        onBack = onBack,
    )
}

@Composable
internal fun GpsContent(
    settings: AppSettings,
    data: SpeedLimitData,
    onSensitivity: (GpsSensitivity) -> Unit,
    onDownload: () -> Unit,
    onDeleteData: () -> Unit,
    onBack: () -> Unit,
) {
    val filter = settings.gpsFilter

    WheelPage(
        header = { BackHeader("GPS and maps", onBack) },
        second = {
            PageSection("Speed limit data", Modifier.padding(top = 18.dp, bottom = 8.dp))
            SpeedLimitSection(data, onDownload, onDeleteData)
        },
    ) {
        PageSection("GPS sensitivity", Modifier.padding(top = 18.dp, bottom = 10.dp))
        SelectorKeys(
            listOf(GpsSensitivity.NORMAL to "Normal", GpsSensitivity.STRICT to "Strict"),
            filter.sensitivity,
            onSensitivity,
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        Group {
            ValueRow("Accuracy", "${filter.accMaxMeters.toInt()} m or better")
            ValueRow("Ignore GPS jumps above", "${filter.maxSpeedKmh.toInt()} km/h")
            ValueRow("Counts as a gap after", "${filter.gapSeconds.toInt()} s", divider = false)
        }
    }
}

private val ProgressShape get() = if (ClusterStyle.isModern) CircleShape else RectangleShape

@Composable
private fun SpeedLimitSection(data: SpeedLimitData, onDownload: () -> Unit, onDelete: () -> Unit) {
    val size = data.bytes?.let { String.format(Locale.ROOT, "%.1f MB", it / 1_000_000.0) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text("Germany", style = if (ClusterStyle.isModern) WheelType.BodyBold else LocalTextStyle.current)
            Caption("OpenStreetMap, ${size ?: "about 55 MB"}")
        }
        if (size != null) {
            Row(
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(if (ClusterStyle.isModern) 17.dp else 4.dp))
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
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp).clip(ProgressShape).background(WheelColors.Track)) {
            Box(Modifier.fillMaxWidth(data.progress.coerceIn(0f, 1f)).fillMaxHeight().background(WheelColors.Accent))
        }
    }
    data.message?.let { Caption(it, Modifier.padding(top = 10.dp), WheelColors.Ink) }
    Caption(
        "Compares each finished trip with the speed limits, and marks the current one in red on the speedometer. " +
            "Limits can be missing or out of date, so the signs on the road always count.",
        Modifier.padding(top = 10.dp),
    )
}
