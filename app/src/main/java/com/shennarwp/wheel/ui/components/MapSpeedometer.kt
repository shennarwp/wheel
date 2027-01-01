package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatTime
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors

/** What the whole speedometer on a map shows, of a recording or of a replay. */
internal class MapDrive(
    val speedKmh: Double,
    val meters: Double,
    val seconds: Long,
    val accuracyMeters: Double?,
    val startUtcMs: Long,
    val limitKmh: Int? = null,
    val odometerKm: Double? = null,
    val tankLeft: Double? = null,
    val state: String = "Replay",
    val isReplay: Boolean = true,
    /** Only the R50 has lamps on its speedometer. */
    val lamps: R50Lamps? = null,
) {
    /** A replay that is at [frame]. */
    constructor(frame: ReplayFrame?, startUtcMs: Long) :
        this(frame?.speedKmh ?: 0.0, frame?.meters ?: 0.0, frame?.realSeconds?.toLong() ?: 0L, frame?.accuracyMeters, startUtcMs)
}

/** The whole speedometer of the recording page on a map. */
@Composable
internal fun FullMapSpeedometer(drive: MapDrive, thresholdsKmh: List<Double>, modifier: Modifier = Modifier) = with(drive) {
    val elapsed = formatDuration(seconds.toDouble())
    // The open dials have no face of their own.
    val disc = modifier.background(WheelColors.Background, CircleShape).border(1.dp, WheelColors.PanelBorder, CircleShape).padding(14.dp)
    when (ClusterStyle.design) {
        ClusterDesign.W201, ClusterDesign.W204 -> Speedometer(speedKmh, meters, odometerKm, thresholdsKmh, modifier, limitKmh = limitKmh)
        ClusterDesign.W206 -> W206SpeedDial(speedKmh, accuracyMeters, thresholdsKmh, limitKmh, modifier, showsSpeed = true)
        ClusterDesign.W220 -> {
            val figures = DriveFigures(speedKmh, meters, odometerKm, thresholdsKmh, limitKmh, accuracyMeters, seconds, elapsed, note = null)
            W220Speedometer(figures, modifier, isRounded = true)
        }
        ClusterDesign.W212 -> W212Speedometer(speedKmh, W212Drive(meters, elapsed, state, isRecording = !isReplay), limitKmh, modifier)
        ClusterDesign.R50 -> {
            // The time of day at this moment of the trip.
            var showsClock by rememberSaveable { mutableStateOf(false) }
            val clock = if (showsClock) formatTime(startUtcMs + seconds * 1_000) else null
            R50Speedometer(speedKmh, R50Drive(seconds, meters, accuracyMeters, tankLeft), lamps, clock, { showsClock = !showsClock }, modifier)
        }
        ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN -> ModernSpeedometer(speedKmh, thresholdsKmh, limitKmh, disc)
        ClusterDesign.ONE_UI_DARK -> OneUiSpeedometer(speedKmh, limitKmh, accuracyMeters, seconds, disc, isReplay)
    }
}

/** The speedometer of the recording page as a small round dial that stands on a map. */
@Composable
internal fun MapSpeedometer(speedKmh: Double, tripMeters: Double, modifier: Modifier = Modifier) {
    when (ClusterStyle.design) {
        ClusterDesign.W201 -> CompactSpeedometer(speedKmh, modifier)
        ClusterDesign.W204 -> W204CompactSpeedometer(speedKmh, tripMeters, modifier)
        ClusterDesign.W206 -> W206CompactSpeedometer(speedKmh, modifier)
        ClusterDesign.W220 -> W220RoundSpeedometer(speedKmh, modifier)
        ClusterDesign.W212 -> W212CompactSpeedometer(speedKmh, modifier)
        ClusterDesign.R50 -> R50CompactSpeedometer(speedKmh, modifier)
        // The open dial has no face of its own.
        ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> ModernCompactSpeedometer(
            speedKmh,
            null,
            modifier.background(WheelColors.Background, CircleShape).border(1.dp, WheelColors.PanelBorder, CircleShape).padding(8.dp),
        )
    }
}
