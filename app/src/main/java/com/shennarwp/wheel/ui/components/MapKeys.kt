package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.maps.android.compose.CameraPositionState
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import kotlinx.coroutines.launch

@Composable
internal fun MapKeyRow(camera: CameraPositionState, onCentre: () -> Unit, chase: ChaseCamera, onTilt: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    @Composable
    fun RowScope.MapKey(icon: ImageVector, description: String, color: Color = WheelColors.Ink, onClick: () -> Unit) =
        FrameKey(onClick, Modifier.weight(1f).height(48.dp), description) { Icon(icon, contentDescription = null, Modifier.size(24.dp), color) }
    Row(Modifier.padding(top = 7.dp), Arrangement.spacedBy(4.dp)) {
        MapKey(WheelIcons.MapTilted, tiltLabel(chase.isOn), if (chase.isOn) WheelColors.Accent else WheelColors.Ink) { onTilt(!chase.isOn) }
        MapKey(WheelIcons.Gps, "Centre on my position", onClick = onCentre)
        MapKey(WheelIcons.Plus, "Zoom in") { if (chase.isOn) chase.zoomBy(1f) else scope.launch { camera.animateTo(context) { CameraUpdateFactory.zoomIn() } } }
        MapKey(WheelIcons.Minus, "Zoom out") { if (chase.isOn) chase.zoomBy(-1f) else scope.launch { camera.animateTo(context) { CameraUpdateFactory.zoomOut() } } }
    }
}

private fun tiltLabel(isTilted: Boolean) = if (isTilted) "Show the map flat" else "Tilt the map in driving direction"

/** Keys above each other to centre the map and to zoom. With [onTilt], one more switches the [chase] on or off. */
@Composable
internal fun MapKeys(
    camera: CameraPositionState,
    centreIcon: ImageVector,
    centreLabel: String,
    onCentre: () -> Unit,
    modifier: Modifier,
    onZoom: suspend (zoom: suspend () -> Unit) -> Unit = { it() },
    chase: ChaseCamera? = null,
    onTilt: ((Boolean) -> Unit)? = null,
) {
    if (LocalMapSpace.current?.showsKeys == false) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val w201 = ClusterStyle.isW201
    Column(
        modifier = modifier.padding(bottom = LocalMapSpace.current?.cornerBottom ?: 0.dp).then(if (w201) Modifier.well().padding(4.dp) else Modifier),
        verticalArrangement = Arrangement.spacedBy(if (w201) 3.dp else 10.dp),
    ) {
        CompositionLocalProvider(LocalKeysOnPicture provides true) {
            val isTilted = chase?.isOn == true
            if (onTilt != null) {
                IconKey(
                    WheelIcons.MapTilted,
                    tiltLabel(isTilted),
                    { onTilt(!isTilted) },
                    width = 48.dp,
                    height = 48.dp,
                    contentColor = if (isTilted) WheelColors.Accent else WheelColors.Ink,
                )
            }
            IconKey(centreIcon, centreLabel, onCentre, width = 48.dp, height = 48.dp)
            IconKey(
                WheelIcons.Plus,
                "Zoom in",
                { if (isTilted) chase.zoomBy(1f) else scope.launch { onZoom { camera.animateTo(context) { CameraUpdateFactory.zoomIn() } } } },
                width = 48.dp,
                height = 48.dp,
            )
            IconKey(
                WheelIcons.Minus,
                "Zoom out",
                { if (isTilted) chase.zoomBy(-1f) else scope.launch { onZoom { camera.animateTo(context) { CameraUpdateFactory.zoomOut() } } } },
                width = 48.dp,
                height = 48.dp,
            )
        }
    }
}
