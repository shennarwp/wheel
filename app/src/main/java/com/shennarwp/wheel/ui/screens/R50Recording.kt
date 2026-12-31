package com.shennarwp.wheel.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DisplayWord
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.ModernKeyText
import com.shennarwp.wheel.ui.components.ModernLamps
import com.shennarwp.wheel.ui.components.R50CompactSpeedometer
import com.shennarwp.wheel.ui.components.R50Drive
import com.shennarwp.wheel.ui.components.R50Lamps
import com.shennarwp.wheel.ui.components.R50Speedometer
import com.shennarwp.wheel.ui.components.RedDisplay
import com.shennarwp.wheel.ui.components.aboutPercent
import com.shennarwp.wheel.ui.components.hasNarrowColumns
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatTime
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The R50 recording page: the large central dial over a display like that of the radio, or the map in place of the dial. */
@Composable
internal fun R50RecordingPage(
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
    val landscape = isLandscape()
    val speedKmh = if (hasGps) status.liveSpeedKmh else 0.0
    val accuracy = status.accuracyMeters?.takeIf { hasGps }
    // The estimate changes slowly.
    val tankLeft = remember(setup, (distance / 1_000.0).toInt()) { setup.tankLeft(distance) }
    val lamps = statusTellTales(status, hasGps, isPhoneBatteryLow())
    var showsClock by rememberSaveable { mutableStateOf(false) }
    val now by produceState(System.currentTimeMillis(), showsClock) {
        while (showsClock) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val header = @Composable { modifier: Modifier ->
        Column(modifier) {
            if (!status.isRecording) BackKey(onBack)
            message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.RedInk) }
        }
    }
    val dial = @Composable { modifier: Modifier ->
        val dialLamps = with(lamps) { R50Lamps(start, recording, gps, lowBeam, battery) }.takeIf { status.isRecording }
        R50Speedometer(speedKmh, R50Drive(elapsed, distance, accuracy, tankLeft), dialLamps, if (showsClock) formatTime(now) else null, { showsClock = !showsClock }, modifier)
    }
    val details = @Composable {
        // Each pair shares a line.
        val gps = if (accuracy != null) "GPS within ${accuracy.roundToInt()} m" else if (status.isRecording) "No GPS signal" else null
        val lines = listOf(
            gps to tankLeft?.let { "Tank about ${aboutPercent(it)}% full" },
            status.elevationMeters?.takeIf { hasGps }?.let { "Elevation ${it.roundToInt()} m" } to setup.odometerKm?.let { "Odometer ${(it + distance / 1_000.0).toLong()} km" },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp)) {
            lines.filter { it.first != null || it.second != null }.forEach { (left, right) ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Caption(left.orEmpty())
                    Spacer(Modifier.weight(1f))
                    Caption(right.orEmpty())
                }
            }
        }
    }
    val keys = @Composable { R50Keys(status, showsMap, onToggleMap, onStart, onStop) }
    val mapLamps = @Composable { ModernLamps(with(lamps) { listOf(recording, gps, start, lowBeam) }, raised = true) }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (landscape) {
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                    if (showsMap) {
                        LiveMap(status.liveTrack, Modifier.fillMaxSize(), Modifier.padding(end = 16.dp, bottom = 40.dp))
                        Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) { mapLamps() }
                    } else {
                        dial(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 12.dp))
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp)) {
                    header(Modifier)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                        if (showsMap) MapDisplay(speedKmh, distance, elapsed, limitKmh) else SpeedDisplay(speedKmh, limitKmh)
                        details()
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
                Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(14.dp)) {
                    message?.let { Caption(it, color = WheelColors.RedInk) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        R50CompactSpeedometer(speedKmh, Modifier.widthIn(max = 124.dp).weight(1f, fill = false))
                        Box(Modifier.weight(1.9f)) { MapDisplay(speedKmh, distance, elapsed, limitKmh) }
                    }
                    keys()
                }
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                header(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // On low screens, the dial leaves room for the display below it.
                    val largest = (LocalConfiguration.current.screenHeightDp.dp - 360.dp).coerceIn(230.dp, 560.dp)
                    dial(Modifier.padding(horizontal = 9.dp).widthIn(max = largest).fillMaxWidth())
                    Column(Modifier.widthIn(max = 600.dp).padding(start = 20.dp, end = 20.dp, top = 32.dp), Arrangement.spacedBy(16.dp)) {
                        SpeedDisplay(speedKmh, limitKmh)
                        details()
                    }
                }
                Box(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp)) { keys() }
            }
        }
    }
}

/** The speed, and the limit if it is known. The digits keep their size whatever the text size of the phone is, as those on the dial do. */
@Composable
private fun SpeedDisplay(speedKmh: Double, limitKmh: Int?) {
    val scale = 1f / LocalDensity.current.fontScale
    val speed = speedKmh.roundToInt().toString()
    RedDisplay(Modifier.clearAndSetSemantics { contentDescription = listOfNotNull("Speed $speed km/h", limitKmh?.let { "limit $it" }).joinToString(", ") }) {
        Row(Modifier.fillMaxWidth().padding(start = 21.dp, end = 21.dp, top = 12.dp, bottom = 8.dp)) {
            Column {
                DisplayWord("Speed", (15 * scale).sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DisplayWord(speed, (62 * scale).sp, Modifier.alignByBaseline())
                    DisplayWord("km/h", (24 * scale).sp, Modifier.alignByBaseline())
                }
            }
            Spacer(Modifier.weight(1f))
            if (limitKmh != null) {
                Column(horizontalAlignment = Alignment.End) {
                    DisplayWord("Limit", (15 * scale).sp)
                    DisplayWord(limitKmh.toString(), (40 * scale).sp, Modifier.padding(top = 9.dp))
                }
            }
        }
    }
}

/** The speed and the limit above the distance and the time, for the page with the map. */
@Composable
private fun MapDisplay(speedKmh: Double, distance: Double, elapsed: Long, limitKmh: Int?) {
    val scale = 1f / LocalDensity.current.fontScale
    val speed = speedKmh.roundToInt().toString()
    val km = formatDistance(distance)
    val time = formatDuration(elapsed.toDouble())
    val description = listOfNotNull("Speed $speed km/h", limitKmh?.let { "limit $it" }, "trip $km", "elapsed $time").joinToString(", ")
    RedDisplay(Modifier.clearAndSetSemantics { contentDescription = description }) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                DisplayWord(speed, (46 * scale).sp, Modifier.alignByBaseline())
                DisplayWord("km/h", (17 * scale).sp, Modifier.alignByBaseline())
                Spacer(Modifier.weight(1f))
                if (limitKmh != null) DisplayWord(limitKmh.toString(), (30 * scale).sp, Modifier.alignByBaseline())
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                DisplayWord(time, (17 * scale).sp)
                DisplayWord(km, (17 * scale).sp)
            }
        }
    }
}

@Composable
private fun R50Keys(status: RecordingStatus, showsMap: Boolean, onToggleMap: () -> Unit, onStart: () -> Unit, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        if (!status.isRecording) {
            LabelKey("Start trip", onStart, Modifier.weight(1f), WheelIcons.Play, KeyTone.Primary, height = 60.dp, textStyle = ModernKeyText)
            return@Row
        }
        val isNarrow = hasNarrowColumns() || LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 350
        LabelKey(
            if (isNarrow) { if (showsMap) "Dials" else "Map" } else if (showsMap) "Show dials" else "Show map",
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
            KeyTone.Danger,
            height = 60.dp,
            textStyle = ModernKeyText,
            enabled = !status.isFinalizing,
        )
    }
}

private const val LOW_BATTERY_PERCENT = 15

/** Whether the phone could run out of power during the trip. */
@Composable
private fun isPhoneBatteryLow(): Boolean {
    val context = LocalContext.current
    var isLow by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val isPlugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                isLow = level >= 0 && !isPlugged && level * 100 <= LOW_BATTERY_PERCENT * scale
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return isLow
}
