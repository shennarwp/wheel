package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.BigFigure
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.MapWithSheet
import com.shennarwp.wheel.ui.components.ModernLamps
import com.shennarwp.wheel.ui.components.ModernLimitSign
import com.shennarwp.wheel.ui.components.OneUiCompactSpeedometer
import com.shennarwp.wheel.ui.components.OneUiLamps
import com.shennarwp.wheel.ui.components.OneUiSpeedometer
import com.shennarwp.wheel.ui.components.bottomDivider
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.keysBesideSheet
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.wideCard
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.roundToInt

/** The recording page of the One UI design: a dial like on a watch above the figures, or a map below a floating sheet. */
@Composable
internal fun OneUiRecordingPage(
    status: RecordingStatus,
    setup: DialSetup,
    hasGps: Boolean,
    speedKmh: Double,
    distance: Double,
    elapsed: Long,
    limitKmh: Int?,
    message: String?,
    showsMap: Boolean,
    onToggleMap: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
) {
    val lamps = statusTellTales(status, hasGps)
    val keys = @Composable { RecordingKeys(status, showsMap, onToggleMap, onStart, onStop) }
    if (showsMap) {
        MapWithSheet(
            corner = { ModernLamps(with(lamps) { listOf(recording, gps, start, lowBeam) }, Arrangement.spacedBy(10.dp), raised = true) },
            map = { LiveMap(status.liveTrack, it, Modifier.padding(end = keysBesideSheet(), bottom = 16.dp)) },
        ) {
            Column(Modifier.padding(18.dp), Arrangement.spacedBy(16.dp)) {
                message?.let { Caption(it, color = WheelColors.RedInk) }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    OneUiCompactSpeedometer(speedKmh, limitKmh, Modifier.size(112.dp))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        BigFigure("Trip", formatDistance(distance), style = WheelType.Figure)
                        BigFigure("Elapsed", formatDuration(elapsed.toDouble()), style = WheelType.Figure)
                    }
                    limitKmh?.let { ModernLimitSign(it) }
                }
                keys()
            }
        }
        return
    }

    val landscape = isLandscape()
    val title = @Composable {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (status.isRecording) {
                Box(Modifier.padding(start = 4.dp).size(10.dp).background(WheelColors.Red, CircleShape))
            } else {
                BackKey(onBack)
            }
            val text = if (status.isFinalizing) "Saving trip" else if (status.isRecording) "Recording" else "New trip"
            Text(text, Modifier.semantics { heading() }, style = WheelType.PageTitle)
            // Sideways, there is no room for the lamps below the figures.
            if (landscape && status.isRecording) {
                Box(Modifier.weight(1f)) { ModernLamps(with(lamps) { listOf(gps, start, lowBeam) }, Arrangement.spacedBy(8.dp, Alignment.End)) }
            }
        }
        message?.let { Caption(it, Modifier.padding(top = 4.dp), WheelColors.RedInk) }
    }
    val dial = @Composable { modifier: Modifier -> OneUiSpeedometer(speedKmh, limitKmh, status.accuracyMeters?.takeIf { hasGps }, elapsed, modifier) }
    val figures = @Composable {
        val shown = listOfNotNull(
            "Trip" to formatDistance(distance),
            "Elapsed" to formatDuration(elapsed.toDouble()),
            setup.odometerKm?.let { "Odometer" to "${(it + distance / 1_000.0).toLong()} km" },
            "Elevation" to (status.elevationMeters?.takeIf { hasGps }?.let { "${it.roundToInt()} m" } ?: "–"),
        )
        val rows = shown.chunked(2)
        Column(Modifier.fillMaxWidth().wideCard().padding(horizontal = 24.dp, vertical = 6.dp)) {
            rows.forEachIndexed { index, row ->
                Row(Modifier.fillMaxWidth().bottomDivider(index < rows.lastIndex).padding(vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
                    row.forEach { (label, value) -> BigFigure(label, value, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    val switches = @Composable {
        if (status.isRecording) {
            OneUiLamps(with(lamps) { listOf(gps to "GPS", start to "Start", lowBeam to "Low beam") }, Modifier.padding(vertical = 16.dp))
        }
    }
    Box(Modifier.fillMaxSize().pageBackground().statusBarsPadding().navigationBarsPadding()) {
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), Arrangement.spacedBy(24.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp), Alignment.Center) { dial(Modifier) }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                        title()
                        Box(Modifier.padding(top = 8.dp)) { figures() }
                    }
                    Box(Modifier.padding(vertical = 10.dp)) { keys() }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                    title()
                    // On low screens, the dial leaves room for what is below it.
                    val largest = (LocalConfiguration.current.screenHeightDp.dp - 440.dp).coerceIn(220.dp, 400.dp)
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) { dial(Modifier.widthIn(max = largest)) }
                    figures()
                    switches()
                }
                Box(Modifier.padding(top = 4.dp, bottom = 12.dp)) { keys() }
            }
        }
    }
}

@Composable
private fun RecordingKeys(status: RecordingStatus, showsMap: Boolean, onToggleMap: () -> Unit, onStart: () -> Unit, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        if (!status.isRecording) {
            LabelKey("Start trip", onStart, Modifier.weight(1f), WheelIcons.Play, KeyTone.Primary)
            return@Row
        }
        LabelKey(if (showsMap) "Dials" else "Show map", onToggleMap, Modifier.weight(1f), if (showsMap) WheelIcons.Dial else WheelIcons.Map)
        LabelKey(if (status.isFinalizing) "Saving trip" else "Stop trip", onStop, Modifier.weight(1f), WheelIcons.Stop, KeyTone.Danger, enabled = !status.isFinalizing)
    }
}
