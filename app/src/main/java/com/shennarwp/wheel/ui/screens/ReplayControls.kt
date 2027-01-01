package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.at
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.ControlBar
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.Key
import com.shennarwp.wheel.ui.components.KeyShape
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.KnobAction
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.ReplayBar
import com.shennarwp.wheel.ui.components.ReplayRuler
import com.shennarwp.wheel.ui.components.SideAction
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.mutedInk
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

/** The time of the replay, which redraws alone. */
@Composable
private fun ReplayTime(seconds: () -> Double, color: Color = mutedInk()) = Caption(formatDuration(seconds()), color = color)

/** The speed at this moment of the replay, and how fast the replay is. */
@Composable
private fun ReplaySpeed(speedKmh: () -> Double?, rate: Int) =
    Text(listOfNotNull(speedKmh()?.let(::formatSpeed), "$rate×").joinToString(" · "), style = WheelType.Caption.copy(fontWeight = FontWeight.Bold))

@Composable
internal fun ReplayControls(
    seconds: () -> Double,
    totalSeconds: Double,
    playing: Boolean,
    rate: Int,
    onPlayPause: () -> Unit,
    onSeek: (Double) -> Unit,
    onRate: (Int) -> Unit,
    inRow: Boolean = false,
    speedKmh: () -> Double? = { null },
) {
    val rates = listOf(1, 2, 4, 8, 16)
    val index = rates.indexOf(rate).coerceAtLeast(0)
    if (inRow) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            IconKey(
                if (playing) WheelIcons.Pause else WheelIcons.Play,
                if (playing) "Pause replay" else "Play replay",
                onPlayPause,
                width = 48.dp,
                height = 48.dp,
                contentColor = WheelColors.Accent,
            )
            ReplayTime(seconds, WheelColors.Ink)
            ReplayRuler(seconds, totalSeconds, onSeek, Modifier.weight(1f))
            Caption(formatDuration(totalSeconds))
            // Back to normal speed after the fastest one.
            Key(
                { onRate(rates[(index + 1) % rates.size]) },
                Modifier.size(56.dp, 44.dp),
                description = "Replay speed ${rates[index]}×",
                shape = if (ClusterStyle.isW206) CircleShape else KeyShape,
                outlined = ClusterStyle.isW206,
            ) { Text("${rates[index]}×", Modifier.clearAndSetSemantics {}, style = WheelType.BodyBold, maxLines = 1) }
        }
        return
    }
    if (ClusterStyle.isOneUi) {
        Column(Modifier.padding(top = 8.dp)) {
            ReplayRuler(seconds, totalSeconds, onSeek)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                ReplayTime(seconds)
                ReplaySpeed(speedKmh, rates[index])
                Caption(formatDuration(totalSeconds))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                IconKey(WheelIcons.Slower, "Slower", { onRate(rates[index - 1]) }, enabled = index > 0)
                Key(onPlayPause, Modifier.size(60.dp), KeyTone.Primary, description = if (playing) "Pause replay" else "Play replay", shape = CircleShape) {
                    Icon(if (playing) WheelIcons.Pause else WheelIcons.Play, contentDescription = null, Modifier.size(26.dp))
                }
                IconKey(WheelIcons.Faster, "Faster", { onRate(rates[index + 1]) }, enabled = index < rates.lastIndex)
            }
        }
        return
    }
    if (ClusterStyle.isW212) {
        Column(Modifier.padding(top = 14.dp)) {
            ReplayRuler(seconds, totalSeconds, onSeek)
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), Arrangement.SpaceBetween) {
                ReplayTime(seconds, WheelColors.Ink)
                Caption(formatDuration(totalSeconds))
            }
            KeyTray(Modifier.fillMaxWidth()) {
                LabelKey(if (playing) "Pause" else "Replay", onPlayPause, Modifier.weight(1f), if (playing) WheelIcons.Pause else WheelIcons.Play, height = 48.dp)
                // Back to normal speed after the fastest one.
                Key({ onRate(rates[(index + 1) % rates.size]) }, Modifier.size(84.dp, 48.dp), description = "Replay speed ${rates[index]}×") {
                    Text("${rates[index]}×", Modifier.clearAndSetSemantics {}, style = WheelType.BodyBold, maxLines = 1)
                }
            }
        }
        return
    }
    if (ClusterStyle.isModern) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Key(
                onPlayPause,
                Modifier.size(52.dp),
                KeyTone.Primary,
                description = if (playing) "Pause replay" else "Play replay",
            ) { Icon(if (playing) WheelIcons.Pause else WheelIcons.Play, contentDescription = null, Modifier.size(22.dp)) }
            Column(Modifier.weight(1f)) {
                ReplayRuler(seconds, totalSeconds, onSeek)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    ReplayTime(seconds, WheelColors.Ink)
                    Caption(formatDuration(totalSeconds))
                }
            }
            // Back to normal speed after the fastest one.
            Key(
                { onRate(rates[(index + 1) % rates.size]) },
                Modifier.size(60.dp, 44.dp),
                description = "Replay speed ${rates[index]}×",
            ) { Text("${rates[index]}×", Modifier.clearAndSetSemantics {}, style = WheelType.BodyBold, maxLines = 1) }
        }
        return
    }
    if (!ClusterStyle.isW201) {
        Column(if (ClusterStyle.isW220) Modifier else Modifier.padding(top = 8.dp)) {
            if (ClusterStyle.isW220) {
                ReplayBar(seconds, totalSeconds, onSeek)
            } else {
                ReplayRuler(seconds, totalSeconds, onSeek)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ReplayTime(seconds)
                    Caption(formatDuration(totalSeconds))
                }
            }
            ControlBar(
                knob = KnobAction(
                    "${rates[index]}×",
                    if (playing) WheelIcons.Pause else WheelIcons.Play,
                    WheelColors.Accent,
                    (if (playing) "Pause replay" else "Play replay") + ", speed ${rates[index]}×",
                    longLabel = "${if (playing) "Pause" else "Play"} ${rates[index]}×",
                    onClick = onPlayPause,
                ),
                modifier = Modifier.edgeToEdge(8.dp).padding(top = 6.dp),
                left = SideAction("Slower", WheelIcons.Slower, enabled = index > 0) { onRate(rates[index - 1]) },
                right = SideAction("Faster", WheelIcons.Faster, enabled = index < rates.lastIndex) { onRate(rates[index + 1]) },
                knobSize = 92.dp,
            )
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyTray {
            IconKey(
                if (playing) WheelIcons.Pause else WheelIcons.Play,
                if (playing) "Pause replay" else "Play replay",
                onPlayPause,
                width = 46.dp,
                height = 46.dp,
                tone = KeyTone.Primary,
            )
        }
        Column(Modifier.weight(1f)) {
            ReplayRuler(seconds, totalSeconds, onSeek)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ReplayTime(seconds)
                Caption(formatDuration(totalSeconds))
            }
        }
        Thumbwheel(
            description = "Replay speed",
            previous = rates.getOrNull(index - 1)?.let { "$it×" },
            current = "${rates[index]}×",
            next = rates.getOrNull(index + 1)?.let { "$it×" },
            onStep = { direction -> rates.getOrNull(index + direction)?.let(onRate) },
            width = 56.dp,
            height = 64.dp,
            textSize = 17f,
            sideTextSize = 12f,
        )
    }
}
