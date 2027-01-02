package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.screens.rememberElapsedSeconds
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

/** The recording in progress, on the pages without keys for it. It floats over them. */
@Composable
internal fun RecordingBar(
    status: RecordingStatus,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val elapsed = rememberElapsedSeconds(status)
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 24.dp else 16.dp)
    val border = if (ClusterStyle.isModern) WheelColors.PanelBorder else WheelColors.WellBorder
    Row(
        modifier
            .padding(horizontal = 20.dp, vertical = if (isLandscape()) 4.dp else 8.dp)
            .fillMaxWidth()
            // Where the keys are flat, only a shadow lifts it off the page.
            .then(if (ClusterStyle.isModern && !ClusterStyle.hasRaisedKeys) Modifier.shadow(10.dp, shape) else Modifier)
            .clip(shape)
            .background(if (ClusterStyle.isOneUi) WheelColors.Well else WheelColors.Panel)
            .border(1.dp, border, shape)
            .clickable(role = Role.Button, onClickLabel = "Open recording", onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = if (ClusterStyle.isW212) 12.dp else 5.dp, top = 3.dp, bottom = 3.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(WheelColors.Accent, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(if (status.isFinalizing) "Saving trip…" else "Recording", style = WheelType.BodyBold.copy(lineHeight = 19.sp), maxLines = 1)
            Text(
                "${formatDistance(status.liveTrack.meters)} · ${formatDuration(elapsed.toDouble())}",
                style = WheelType.Caption.copy(lineHeight = 17.sp),
                color = mutedInk(),
                maxLines = 1,
            )
        }
        if (!status.isFinalizing) StopKey(onStop)
    }
}

/** The key that stops a trip on the home page, in a size for the [RecordingBar]. In the W204 and W220 designs, only its red triangle. */
@Composable
private fun StopKey(onStop: () -> Unit) {
    val description = "Stop trip"
    when {
        ClusterStyle.isW201 -> KeyTray {
            IconKey(WheelIcons.Stop, description, onStop, width = 54.dp, height = 34.dp, tone = KeyTone.Danger)
        }
        ClusterStyle.isW204 -> {
            val night = LocalBacklight.current
            TriangleKey(description, onStop) {
                Canvas(Modifier.size(34.dp)) { drawRedTriangle(Offset.Zero, size.width, night = night) }
            }
        }
        ClusterStyle.isW206 -> {
            val action = KnobAction("", WheelIcons.Stop, WheelColors.Red, description, onClick = onStop)
            GlassControlBar(action, Modifier.width(60.dp), left = null, right = null, height = 38.dp)
        }
        ClusterStyle.isW220 -> TriangleKey(description, onStop) {
            Canvas(Modifier.size(46.dp, 35.dp)) { drawStopKeySymbol() }
        }
        ClusterStyle.hasRaisedKeys -> Key(onStop, Modifier.size(58.dp, 42.dp), description = description) {
            HazardSign(Modifier.size(25.dp))
        }
        else -> LabelKey("Stop", onStop, icon = WheelIcons.Stop, height = 40.dp, textStyle = ModernKeyText)
    }
}

/** A triangle that is a key by itself, without a face around it. */
@Composable
private fun TriangleKey(description: String, onStop: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(54.dp, 42.dp)
            .clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = 26.dp), role = Role.Button, onClick = onStop)
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { content() }
}
