package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.ModernCompactSpeedometer
import com.shennarwp.wheel.ui.components.ModernKeyText
import com.shennarwp.wheel.ui.components.ModernLamps
import com.shennarwp.wheel.ui.components.ModernLimitSign
import com.shennarwp.wheel.ui.components.ModernSpeedometer
import com.shennarwp.wheel.ui.components.RingCard
import com.shennarwp.wheel.ui.components.ScrollingPane
import com.shennarwp.wheel.ui.components.SheetShape
import com.shennarwp.wheel.ui.components.TonalStrip
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.hasNarrowColumns
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.raised
import com.shennarwp.wheel.ui.components.rememberColumnScroll
import com.shennarwp.wheel.ui.components.scrollsWith
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.roundToInt

/** How far the sheet with the figures reaches over the map above it. */
private val SheetOverlap = 28.dp

/** The recording page of the modern designs: a large open dial over cards, or a map with a sheet below it. */
@Composable
internal fun ModernRecordingPage(
    status: RecordingStatus,
    setup: DialSetup,
    hasGps: Boolean,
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
    val speedKmh = if (hasGps) status.liveSpeedKmh else 0.0
    val landscape = isLandscape()
    val header = @Composable {
        Column {
            if (status.isRecording) {
                with(statusTellTales(status, hasGps)) {
                    ModernLamps(listOf(recording, gps, start, lowBeam), raised = showsMap && !landscape)
                }
            } else {
                BackKey(onBack)
            }
            message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.RedInk) }
        }
    }
    val dial = @Composable { modifier: Modifier -> ModernSpeedometer(speedKmh, setup.thresholds.thresholdsKmh, limitKmh, modifier) }
    val footer = @Composable { ModernFooter(status, showsMap, onToggleMap, onStart, onStop) }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (landscape) {
            val columns = rememberColumnScroll()
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                if (showsMap) {
                    LiveMap(status.liveTrack, Modifier.weight(1f).fillMaxHeight(), Modifier.padding(end = 16.dp, bottom = 40.dp))
                } else {
                    ScrollingPane(columns, 0, Modifier.weight(1f).fillMaxHeight()) {
                        Box(
                            Modifier.fillMaxSize().padding(start = 20.dp, top = 12.dp, bottom = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { dial(Modifier) }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = 12.dp)) {
                    Box(Modifier.padding(horizontal = 20.dp)) { header() }
                    Column(
                        // The map keeps its place. A drag on it moves the map.
                        Modifier
                            .weight(1f)
                            .then(if (showsMap) Modifier.verticalScroll(rememberScrollState()) else Modifier.scrollsWith(columns, 1))
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        Arrangement.Center,
                    ) {
                        if (showsMap) MapFigures(speedKmh, distance, elapsed, limitKmh) else DialFigures(status, setup, hasGps, distance, elapsed)
                    }
                    footer()
                }
            }
        } else if (showsMap) {
            Column(Modifier.fillMaxSize()) {
                LiveMap(
                    status.liveTrack,
                    Modifier.fillMaxWidth().weight(1f),
                    Modifier.padding(end = 16.dp, bottom = SheetOverlap + 24.dp),
                )
                Column(Modifier.raised(SheetOverlap).fillMaxWidth().clip(SheetShape).background(WheelColors.Background)) {
                    Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) { MapFigures(speedKmh, distance, elapsed, limitKmh) }
                    footer()
                }
            }
            Box(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp)) { header() }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                ) {
                    header()
                    // On low screens, the dial leaves room for the figures below it.
                    val largest = (LocalConfiguration.current.screenHeightDp.dp - 428.dp).coerceIn(200.dp, 380.dp)
                    Box(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp), contentAlignment = Alignment.Center) {
                        dial(Modifier.widthIn(max = largest).fillMaxWidth())
                    }
                    DialFigures(status, setup, hasGps, distance, elapsed)
                }
                footer()
            }
        }
    }
}

/** The distances, the GPS accuracy and the time below the large dial. */
@Composable
private fun DialFigures(status: RecordingStatus, setup: DialSetup, hasGps: Boolean, distance: Double, elapsed: Long) {
    val trip = "Trip" to formatDistance(distance)
    val odometer = setup.odometerKm?.let { "Odometer" to "${(it + distance / 1_000.0).toLong()} km" }
    val elevation = status.elevationMeters?.takeIf { hasGps }?.let { "Elevation" to "${it.roundToInt()} m" }
    val accuracy = status.accuracyMeters?.takeIf { hasGps }
    Column {
        TonalStrip(*listOfNotNull(trip, odometer ?: elevation).toTypedArray())
        BoxWithConstraints(Modifier.padding(top = 10.dp)) {
            val accuracyLabel = if (maxWidth < 300.dp) "GPS" else if (maxWidth < 340.dp) "Accuracy" else "GPS accuracy"
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                RingCard(
                    // Full at 0 m and empty from 50 m.
                    fraction = if (accuracy == null) 0f else (1.0 - accuracy / 50.0).coerceIn(0.0, 1.0).toFloat(),
                    WheelIcons.Gps,
                    if (accuracy == null) "–" else "± ${accuracy.roundToInt()} m",
                    if (status.isRecording && !hasGps) "No signal" else accuracyLabel,
                )
                // Once around in an hour.
                RingCard(elapsed % 3_600 / 3_600f, WheelIcons.Automatic, formatDuration(elapsed.toDouble()), "Elapsed")
            }
        }
        if (odometer != null && elevation != null) {
            Caption("Elevation ${elevation.second}", Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp))
        }
    }
}

@Composable
private fun MapFigures(speedKmh: Double, distance: Double, elapsed: Long, limitKmh: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        ModernCompactSpeedometer(speedKmh, limitKmh, Modifier.weight(1f, fill = false).widthIn(max = 136.dp))
        Column(Modifier.weight(1.45f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                    Text(
                        speedKmh.roundToInt().toString(),
                        Modifier.alignByBaseline(),
                        style = WheelType.Figure.copy(fontSize = 50.sp, lineHeight = 54.sp),
                    )
                    Text("km/h", Modifier.alignByBaseline(), style = WheelType.BodyBold.copy(fontSize = 17.sp), color = WheelColors.Muted)
                }
                limitKmh?.let { ModernLimitSign(it) }
            }
            ValueRow("Trip", formatDistance(distance))
            ValueRow("Elapsed", formatDuration(elapsed.toDouble()), divider = false)
        }
    }
}

@Composable
private fun ModernFooter(status: RecordingStatus, showsMap: Boolean, onToggleMap: () -> Unit, onStart: () -> Unit, onStop: () -> Unit) {
    Row(
        Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp).fillMaxWidth(),
        Arrangement.spacedBy(12.dp),
    ) {
        if (!status.isRecording) {
            LabelKey("Start trip", onStart, Modifier.weight(1f), WheelIcons.Play, KeyTone.Primary, height = 60.dp, textStyle = ModernKeyText)
            return@Row
        }
        LabelKey(
            if (hasNarrowColumns() || LocalConfiguration.current.screenWidthDp < 350) { if (showsMap) "Dials" else "Map" } else if (showsMap) "Show dials" else "Show map",
            onToggleMap,
            Modifier.weight(1f),
            if (showsMap) WheelIcons.Dial else WheelIcons.Map,
            height = 60.dp,
            textStyle = ModernKeyText,
        )
        LabelKey(
            if (status.isFinalizing) "Saving trip" else "Stop trip",
            onStop,
            Modifier.weight(1.1f),
            WheelIcons.Stop,
            KeyTone.Primary,
            height = 60.dp,
            textStyle = ModernKeyText,
            enabled = !status.isFinalizing,
        )
    }
}
