package com.shennarwp.wheel.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.PressGestureScope
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Keys that light up or sink in while held, in the W206 and W220 designs.

private const val PRESS_MS = 70
private const val RELEASE_MS = 320

private val softPress get() = (ClusterStyle.isW206 || ClusterStyle.isW220) && !ClusterStyle.isSimple

private suspend fun Animatable<Float, *>.hold(isSoft: Boolean = softPress) {
    if (isSoft) animateTo(1f, tween(PRESS_MS)) else snapTo(1f)
}

/** A short tap reaches the full light too, before it fades. */
private suspend fun Animatable<Float, *>.release(isSoft: Boolean = softPress) {
    if (isSoft) {
        animateTo(1f, tween(PRESS_MS))
        animateTo(0f, tween(RELEASE_MS))
    } else {
        snapTo(0f)
    }
}

/** How far a key is held in, from 0 to 1. Only for drawing, as it changes with every frame. Other designs and simple graphics know no steps. */
@Composable
internal fun rememberPress(source: InteractionSource): State<Float> {
    val press = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.collectLatest {
            when (it) {
                is PressInteraction.Press -> press.hold()
                is PressInteraction.Release, is PressInteraction.Cancel -> press.release()
            }
        }
    }
    return press.asState()
}

/** The light of a lamp or a selected key, which fades in and out. */
@Composable
internal fun rememberLight(lit: Boolean): State<Float> =
    animateFloatAsState(if (lit) 1f else 0f, if (softPress) tween(220) else snap(), label = "light")

/** What lies on a W220 key goes down with it. */
internal fun Modifier.sinking(press: State<Float>): Modifier =
    if (ClusterStyle.isW220) graphicsLayer { translationY = press.value * 1.5.dp.toPx() } else this

/** The light on the two arrows of a [Thumbwheel]. */
internal class ArrowLights(private val scope: CoroutineScope) {
    private val raise = Animatable(0f)
    private val lower = Animatable(0f)
    val raising get() = raise.value
    val lowering get() = lower.value

    private fun light(direction: Int) = if (direction > 0) raise else lower

    /** The switches of the W212 move too, unlike its other keys. */
    private val isShown get() = softPress || ClusterStyle.isW212 && !ClusterStyle.isSimple

    fun flash(direction: Int) {
        if (isShown) scope.launch { light(direction).release(isSoft = true) }
    }

    /** Lights the arrow for as long as it is held. A finger that only scrolls past does not light it. */
    suspend fun follow(gesture: PressGestureScope, direction: Int) {
        if (!isShown || withTimeoutOrNull(100) { gesture.tryAwaitRelease() } != null) return
        scope.launch { light(direction).hold(isSoft = true) }
        gesture.tryAwaitRelease()
        flash(direction)
    }
}

@Composable
internal fun rememberArrowLights(): ArrowLights {
    val scope = rememberCoroutineScope()
    return remember { ArrowLights(scope) }
}
