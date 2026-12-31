package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.recording.LiveTrack
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Key
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.ModernKeyText
import com.shennarwp.wheel.ui.components.ModernLamps
import com.shennarwp.wheel.ui.components.SquareClock
import com.shennarwp.wheel.ui.components.StatusTellTales
import com.shennarwp.wheel.ui.components.TellTale
import com.shennarwp.wheel.ui.components.TellTaleKey
import com.shennarwp.wheel.ui.components.TellTaleLabels
import com.shennarwp.wheel.ui.components.TitledScreen
import com.shennarwp.wheel.ui.components.W212CompactSpeedometer
import com.shennarwp.wheel.ui.components.W212Drive
import com.shennarwp.wheel.ui.components.W212Gauge
import com.shennarwp.wheel.ui.components.W212Speedometer
import com.shennarwp.wheel.ui.components.aboutPercent
import com.shennarwp.wheel.ui.components.barText
import com.shennarwp.wheel.ui.components.bottomDivider
import com.shennarwp.wheel.ui.components.glowing
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.raised
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTime
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.roundToInt

private const val GAUGE_METERS = 50.0

/** The W212 recording page: the large dial above two small ones with the clock between them, and a screen with the figures of the trip. The map takes the place of the dials. */
@Composable
internal fun W212RecordingPage(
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
    val battery = rememberPhoneBattery()
    val lamps = statusTellTales(status, hasGps, battery.isLow)
    val time = formatDuration(elapsed.toDouble())
    val header = @Composable { modifier: Modifier ->
        Column(modifier) {
            if (!status.isRecording) BackKey(onBack)
            message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.RedInk) }
        }
    }
    val dial = @Composable { modifier: Modifier ->
        val drive = W212Drive(distance, time, if (status.isRecording) lamps.recording.label else "Not recording", status.isRecording)
        W212Speedometer(speedKmh, drive, limitKmh, modifier)
    }
    val gauges = @Composable { Gauges(status, setup, hasGps, distance, battery) }
    val details = @Composable {
        val limit = limitKmh?.let { "Limit $it km/h" }
        TitledScreen("Trip", trailing = { (limit ?: status.startedAtUtcMs?.let { "Since ${formatTime(it)}" })?.let { Text(it, style = barText(), maxLines = 1) } }) {
            if (showsMap) FigureLine("Distance" to formatDistance(distance), "Time" to time)
            val maximum = remember(status.liveTrack) { status.liveTrack.maxSpeedKmh() }
            FigureLine("Average" to formatSpeed(if (elapsed > 0) distance / elapsed * 3.6 else 0.0), maximum?.let { "Max" to formatSpeed(it) })
            val elevation = status.elevationMeters?.takeIf { hasGps }?.let { "Elevation" to "${it.roundToInt()} m" }
            val odometer = setup.odometerKm?.let { "Odometer" to "${(it + distance / 1_000.0).toLong()} km" }
            if (!showsMap && (elevation != null || odometer != null)) FigureLine(elevation, odometer, divider = false)
        }
    }
    val dialAndDetails = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            W212CompactSpeedometer(speedKmh, Modifier.widthIn(max = 150.dp).weight(1f, fill = false))
            Box(Modifier.weight(1.75f)) { details() }
        }
    }
    val keys = @Composable { RecordingKeys(status, showsMap, onToggleMap, onStart, onStop) }
    val mapLamps = @Composable { ModernLamps(with(lamps) { listOf(recording, gps, start, lowBeam) }, raised = true) }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (isLandscape()) {
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                    if (showsMap) {
                        LiveMap(status.liveTrack, Modifier.fillMaxSize(), Modifier.padding(end = 16.dp, bottom = 40.dp))
                        Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) { mapLamps() }
                    } else {
                        dial(Modifier.padding(start = 16.dp, top = 6.dp, bottom = 10.dp))
                        if (status.isRecording) CornerLamps(lamps, Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(start = 16.dp, top = 6.dp))
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) {
                    header(Modifier)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 10.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                        if (showsMap) {
                            dialAndDetails()
                        } else {
                            gauges()
                            details()
                        }
                    }
                    keys()
                }
            }
        } else if (showsMap) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LiveMap(status.liveTrack, Modifier.fillMaxSize(), Modifier.padding(end = 16.dp, bottom = 40.dp))
                    Box(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp)) { mapLamps() }
                }
                Column(Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
                    message?.let { Caption(it, color = WheelColors.RedInk) }
                    dialAndDetails()
                    keys()
                }
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                header(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // On low screens, the dial leaves room for what is below it.
                    val largest = (LocalConfiguration.current.screenHeightDp.dp - 390.dp).coerceIn(230.dp, 560.dp)
                    Box(Modifier.padding(horizontal = 9.dp), Alignment.TopCenter) {
                        dial(Modifier.widthIn(max = largest).fillMaxWidth())
                        if (status.isRecording) CornerLamps(lamps, Modifier.fillMaxWidth())
                    }
                    Column(Modifier.widthIn(max = 600.dp).raised(20.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp)) {
                        gauges()
                        details()
                    }
                }
                Box(Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp)) { keys() }
            }
        }
    }
}

/** The highest speed that a point of this track has. */
private fun LiveTrack.maxSpeedKmh(): Double? =
    segments.maxOfOrNull { segment -> segment.maxOfOrNull { stretch -> stretch.maxOfOrNull { it.speedMetersPerSecond ?: 0f } ?: 0f } ?: 0f }?.let { it * 3.6 }

/** The tank and the signal, with the clock between them. They are smaller on a phone on its side, to leave room for the figures below. Without an estimate for the tank, the first shows the battery of the phone. */
@Composable
private fun Gauges(status: RecordingStatus, setup: DialSetup, hasGps: Boolean, distance: Double, battery: PhoneBattery) {
    // The estimate changes slowly.
    val tankLeft = remember(setup, (distance / 1_000.0).toInt()) { setup.tankLeft(distance) }
    val accuracy = status.accuracyMeters?.takeIf { hasGps }
    val parts = listOf("0", "½", "1")
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (tankLeft != null) {
            val label = "${aboutPercent(tankLeft)}% full"
            LabeledGauge(label) { W212Gauge(tankLeft, parts, "Tank", "Tank, about $label", it) }
        } else {
            val label = battery.percent?.let { "Phone $it%" } ?: "Phone"
            LabeledGauge(label) { W212Gauge((battery.percent ?: 0) / 100.0, parts, "Phone", "Battery of the phone", it) }
        }
        SquareClock(Modifier.size(if (isLargeScreen()) 116.dp else if (isLandscape()) 64.dp else 84.dp))
        val label = if (accuracy != null) "GPS ±${accuracy.roundToInt()} m" else if (status.isRecording) "No GPS" else "GPS"
        val part = if (accuracy != null) accuracy / GAUGE_METERS else if (status.isRecording) 1.0 else 0.0
        LabeledGauge(label) { W212Gauge(part, listOf("0", "25", "50"), "m", "Accuracy of the position", it) }
    }
}

@Composable
private fun RowScope.LabeledGauge(label: String, gauge: @Composable (Modifier) -> Unit) = Column(Modifier.weight(1f, fill = false).widthIn(max = if (isLargeScreen()) 150.dp else if (isLandscape()) 78.dp else 108.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    gauge(Modifier.fillMaxWidth())
    Text(label, style = WheelType.Lamp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Lamps in the free corners beside the dial: how the trip was started, unless the battery is low, and the low beam. */
@Composable
private fun CornerLamps(lamps: StatusTellTales, modifier: Modifier) = Box(modifier.padding(horizontal = 6.dp)) {
    val labels = remember { TellTaleLabels() }
    CornerLamp(if (lamps.battery.light != null) lamps.battery else lamps.start, 0, labels, Alignment.TopStart)
    CornerLamp(lamps.lowBeam, 1, labels, Alignment.TopEnd)
}

@Composable
private fun BoxScope.CornerLamp(lamp: TellTale, index: Int, labels: TellTaleLabels, alignment: Alignment) {
    if (lamp.light != null) TellTaleKey(lamp, index, labels, Modifier.align(alignment).size(48.dp).glowing(lamp, ClusterStyle.isSimple), labelGap = 4.dp)
}

/** Two figures of the trip with their names, at both ends of a row. */
@Composable
private fun FigureLine(left: Pair<String, String>?, right: Pair<String, String>?, divider: Boolean = true) =
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).bottomDivider(divider).padding(horizontal = 12.dp, vertical = 5.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        listOf(left to Alignment.Start, right to Alignment.End).forEach { (figure, alignment) ->
            Column(horizontalAlignment = alignment) {
                if (figure == null) return@Column
                Caption(figure.first)
                Text(figure.second, style = WheelType.BodyBold, maxLines = 1)
            }
        }
    }

@Composable
private fun RecordingKeys(status: RecordingStatus, showsMap: Boolean, onToggleMap: () -> Unit, onStart: () -> Unit, onStop: () -> Unit) = KeyTray(Modifier.fillMaxWidth()) {
    if (!status.isRecording) {
        LabelKey("Start trip", onStart, Modifier.weight(1f), WheelIcons.Play, KeyTone.Primary, height = 58.dp, textStyle = ModernKeyText)
        return@KeyTray
    }
    Key(onToggleMap, Modifier.size(78.dp, 58.dp), description = if (showsMap) "Show dials" else "Show map") {
        Icon(if (showsMap) WheelIcons.Dial else WheelIcons.Map, contentDescription = null, Modifier.size(26.dp))
    }
    LabelKey(
        if (status.isFinalizing) "Saving trip" else "Stop trip",
        onStop,
        Modifier.weight(1f),
        WheelIcons.Stop,
        height = 58.dp,
        textStyle = ModernKeyText,
        enabled = !status.isFinalizing,
    )
}
