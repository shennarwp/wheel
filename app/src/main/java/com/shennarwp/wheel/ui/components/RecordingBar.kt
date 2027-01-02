package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.screens.rememberElapsedSeconds
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

/** The recording in progress, on the pages without keys for it. */
@Composable
internal fun RecordingBar(
    status: RecordingStatus,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val elapsed = rememberElapsedSeconds(status)
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 28.dp else 18.dp)
    val border = if (ClusterStyle.isModern) WheelColors.PanelBorder else WheelColors.WellBorder
    val landscape = isLandscape()
    Row(
        modifier
            .padding(horizontal = 20.dp, vertical = if (landscape) 3.dp else 6.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(if (ClusterStyle.isOneUi) WheelColors.Well else WheelColors.Panel)
            .border(1.dp, border, shape)
            .clickable(role = Role.Button, onClickLabel = "Open recording", onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 10.dp)
            .padding(vertical = if (landscape) 2.dp else 8.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(WheelColors.Accent, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(if (status.isFinalizing) "Saving trip…" else "Recording", style = WheelType.BodyBold, maxLines = 1)
            Caption("${formatDistance(status.liveTrack.meters)} · ${formatDuration(elapsed.toDouble())}")
        }
        if (!status.isFinalizing) StopKey(onStop)
    }
}

/** The key that stops a trip on the home page, in a size for the [RecordingBar]. */
@Composable
private fun StopKey(onStop: () -> Unit) {
    val action = KnobAction("Stop", WheelIcons.Stop, WheelColors.Red, "Stop trip", longLabel = "Stop trip", onClick = onStop)
    when {
        ClusterStyle.isW201 -> KeyTray {
            IconKey(WheelIcons.Stop, "Stop trip", onStop, width = 66.dp, height = 46.dp, tone = KeyTone.Danger)
        }
        ClusterStyle.isW204 -> Knob(action, 60.dp, showsLabel = false)
        ClusterStyle.isW206 -> GlassControlBar(action, Modifier.width(150.dp), left = null, right = null)
        ClusterStyle.isW220 -> FrameKeys(action, Modifier.width(156.dp), left = null, right = null, height = 48.dp)
        else -> LabelKey("Stop trip", onStop, icon = WheelIcons.Stop, height = 50.dp, textStyle = ModernKeyText)
    }
}
