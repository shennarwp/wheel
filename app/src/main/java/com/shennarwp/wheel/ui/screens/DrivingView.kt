package com.shennarwp.wheel.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.FullMapSpeedometer
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.LocalMapSpace
import com.shennarwp.wheel.ui.components.MapDrive
import com.shennarwp.wheel.ui.components.MapSpace
import com.shennarwp.wheel.ui.components.MapSpeedometer
import com.shennarwp.wheel.ui.components.ModernLimitSign
import com.shennarwp.wheel.ui.components.R50Lamps
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import kotlinx.coroutines.delay

/** How long the keys stay after the last touch. */
private const val KEYS_MS = 6_000L

private val KeysWidth = 340.dp

/**
 * The map on the whole sideways screen while a trip is recorded, with the speedometer at the left and the figures of the trip at the top.
 * The [keys] of the recording and those of the map go away by themselves. A tap on the map shows or hides them.
 */
@Composable
internal fun DrivingView(
    status: RecordingStatus,
    setup: DialSetup,
    hasGps: Boolean,
    distance: Double,
    elapsed: Long,
    limitKmh: Int?,
    message: String?,
    keys: @Composable () -> Unit,
) {
    var showsKeys by rememberSaveable { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    // With a screen reader, they stay as long as its user has set.
    val patience = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(KEYS_MS, containsControls = true) ?: KEYS_MS
    // A trip that is being saved shows that on its key.
    LaunchedEffect(showsKeys, touches, status.isFinalizing) {
        if (status.isFinalizing) {
            showsKeys = true
        } else if (showsKeys) {
            delay(patience)
            showsKeys = false
        }
    }

    val lamps = statusTellTales(status, hasGps, rememberPhoneBattery().isLow)
    val speedKmh = if (hasGps) status.liveSpeedKmh else 0.0
    val fullDial = fullSpeedometerSize(above = 28.dp, beside = KeysWidth)
    val dialSize = fullDial ?: SmallSpeedometer
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val barHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // The place of the car on the map does not change with the keys.
    val space = MapSpace(
        free = PaddingValues(
            start = sides.calculateStartPadding(LayoutDirection.Ltr) + dialSize + 24.dp,
            end = sides.calculateEndPadding(LayoutDirection.Ltr) + 84.dp,
            bottom = barHeight,
        ),
        cornerBottom = barHeight,
        showsKeys = showsKeys,
        onTap = { showsKeys = !showsKeys },
    )
    Box(
        Modifier.fillMaxSize().pageBackground().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touches++
            }
        },
    ) {
        CompositionLocalProvider(LocalMapSpace provides space) { LiveMap(status.liveTrack, Modifier.matchParentSize(), expandedMapKeys()) }
        val dial = Modifier
            .align(Alignment.BottomStart)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
            .padding(start = 12.dp, bottom = barHeight + 12.dp)
            .size(dialSize)
        if (fullDial != null) {
            // The estimate changes slowly.
            val tankLeft = remember(setup, (distance / 1_000.0).toInt()) { setup.tankLeft(distance) }
            val drive = MapDrive(
                speedKmh = speedKmh,
                meters = distance,
                seconds = elapsed,
                accuracyMeters = status.accuracyMeters?.takeIf { hasGps },
                startUtcMs = status.startedAtUtcMs ?: 0L,
                limitKmh = limitKmh,
                odometerKm = setup.odometerKm?.plus(distance / 1_000.0),
                tankLeft = tankLeft,
                state = lamps.recording.label,
                isReplay = false,
                lamps = with(lamps) { R50Lamps(start, recording, gps, lowBeam, battery) },
            )
            FullMapSpeedometer(drive, setup.thresholds.thresholdsKmh, dial)
        } else {
            MapSpeedometer(speedKmh, distance, dial)
        }
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Top))
                // Beside the keys of the map.
                .padding(top = 8.dp, end = 80.dp)
                .mapPanel(),
        ) {
            val label = if (showsKeys) "Hide keys" else "Show keys"
            Row(Modifier.clickable(onClickLabel = label) { showsKeys = !showsKeys }.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(WheelColors.Red, CircleShape))
                // The small dial shows it only with its needle.
                if (fullDial == null) Text(formatSpeed(speedKmh), style = WheelType.BodyBold, maxLines = 1)
                Text(formatDistance(distance), style = WheelType.BodyBold, maxLines = 1)
                Text(formatDuration(elapsed.toDouble()), style = WheelType.BodyBold, maxLines = 1)
                // Without a signal, the speed is not known either.
                if (!hasGps) Text("No GPS", style = WheelType.BodyBold, color = WheelColors.RedInk, maxLines = 1)
                if (lamps.lowBeam.light != null) Icon(lamps.lowBeam.icon, "Low beam on", Modifier.size(22.dp), WheelColors.Green)
                // Most of the small dials do not show it.
                if (limitKmh != null && (fullDial == null || ClusterStyle.isOneUi)) ModernLimitSign(limitKmh)
            }
            message?.let { Caption(it, Modifier.widthIn(max = KeysWidth).padding(start = 16.dp, end = 16.dp, bottom = 8.dp), WheelColors.RedInk) }
            AnimatedVisibility(showsKeys, enter = fadeIn() + expandIn(), exit = fadeOut() + shrinkOut()) {
                Box(Modifier.width(KeysWidth)) { keys() }
            }
        }
    }
}
