package com.shennarwp.wheel.ui.screens

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.MapSpeedometer
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.roundToInt

/**
 * Whether the app is a small window over other apps now. While [isRecording], it becomes one when the user leaves it, and goes
 * away when the trip ends. The settings of the phone can turn this off for the app.
 */
@Composable
internal fun rememberSmallWindow(isRecording: Boolean): Boolean {
    val activity = LocalActivity.current as? ComponentActivity ?: return false
    var isSmall by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { isSmall = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }
    // The window is as upright or as wide as the page, since Android would open the page again for another orientation.
    val isWide = isLandscape()
    val canShrink = remember { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    if (canShrink) DisposableEffect(isRecording, isWide) {
        fun params(isAllowed: Boolean) = PictureInPictureParams.Builder().setAspectRatio(if (isWide) Rational(4, 3) else Rational(3, 4)).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(isAllowed).setSeamlessResizeEnabled(false)
        }.build()
        val onLeave = Runnable {
            // Some phones say that they can do it, but refuse.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) runCatching { activity.enterPictureInPictureMode(params(true)) }
        }
        if (isRecording) {
            activity.setPictureInPictureParams(params(true))
            activity.addOnUserLeaveHintListener(onLeave)
        }
        onDispose {
            activity.removeOnUserLeaveHintListener(onLeave)
            activity.setPictureInPictureParams(params(false))
        }
    }
    LaunchedEffect(isRecording, isSmall) { if (isSmall && !isRecording) activity.moveTaskToBack(true) }
    return isSmall
}

/** The recording in a small window: the map or the speedometer, with the speed and the distance. */
@Composable
internal fun SmallRecording(status: RecordingStatus, speedKmh: Double, distance: Double, showsMap: Boolean) {
    val density = LocalDensity.current
    // The window does not grow with the font size of the phone.
    fun style(size: Dp, isBold: Boolean = false) = (if (isBold) WheelType.BodyBold else WheelType.Caption).copy(fontSize = with(density) { size.toSp() }, lineHeight = TextUnit.Unspecified)
    val speed = @Composable {
        Row {
            // Numbers on a dial of this size are hard to read.
            Text(speedKmh.roundToInt().toString(), Modifier.alignByBaseline(), WheelColors.Ink, maxLines = 1, style = style(21.dp, isBold = true))
            Text(" km/h", Modifier.alignByBaseline(), WheelColors.Muted, maxLines = 1, style = style(11.dp))
        }
    }
    val driven = @Composable { Text(formatDistance(distance), color = WheelColors.Ink, maxLines = 1, style = style(12.dp)) }
    if (!showsMap && isLandscape()) {
        Row(Modifier.fillMaxSize().pageBackground().padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) { MapSpeedometer(speedKmh, distance, Modifier.aspectRatio(1f)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                speed()
                driven()
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().then(if (showsMap) Modifier.background(WheelColors.Background) else Modifier.pageBackground())) {
        if (showsMap) {
            WithRunningMap { LiveMap(status.liveTrack, Modifier.fillMaxWidth().weight(1f), hasKeys = false) }
        } else {
            Box(Modifier.fillMaxWidth().weight(1f).padding(start = 8.dp, end = 8.dp, top = 8.dp), Alignment.Center) { MapSpeedometer(speedKmh, distance, Modifier.aspectRatio(1f)) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            speed()
            driven()
        }
    }
}

/** Android pauses an app in a small window, although it is still visible. A paused map would stand still. */
@Composable
private fun WithRunningMap(content: @Composable () -> Unit) {
    val parent = LocalLifecycleOwner.current
    val owner = remember(parent) { VisibleOwner() }
    DisposableEffect(parent) {
        val observer = LifecycleEventObserver { source, _ -> owner.follow(source.lifecycle.currentState) }
        parent.lifecycle.addObserver(observer)
        onDispose {
            parent.lifecycle.removeObserver(observer)
            owner.follow(Lifecycle.State.DESTROYED)
        }
    }
    CompositionLocalProvider(LocalLifecycleOwner provides owner, content)
}

/** Counts as resumed for as long as it is visible. */
private class VisibleOwner : LifecycleOwner {
    override val lifecycle = LifecycleRegistry(this)

    fun follow(state: Lifecycle.State) {
        // One that never started can't end.
        if (state == Lifecycle.State.DESTROYED && lifecycle.currentState == Lifecycle.State.INITIALIZED) return
        lifecycle.currentState = if (state == Lifecycle.State.STARTED) Lifecycle.State.RESUMED else state
    }
}
