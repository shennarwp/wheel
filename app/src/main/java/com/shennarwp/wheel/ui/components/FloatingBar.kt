package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How much of the bottom of a page a floating bar covers, without the system bars. A page scrolls that much further, or ends above it. */
internal val LocalFloatingBar = compositionLocalOf { 0.dp }

/** The [content] with a [bar] that floats over its bottom. */
@Composable
internal fun WithFloatingBar(modifier: Modifier, bar: (@Composable () -> Unit)?, content: @Composable () -> Unit) {
    var height by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    Box(modifier) {
        CompositionLocalProvider(LocalFloatingBar provides if (bar == null) 0.dp else height, content = content)
        if (bar != null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().onSizeChanged { height = with(density) { it.height.toDp() } }) { bar() }
        }
    }
}

/** For a page with something at its bottom that has to stay free: it ends above the floating bar. */
@Composable
internal fun AboveFloatingBar(content: @Composable () -> Unit) = Box(Modifier.padding(bottom = LocalFloatingBar.current)) {
    CompositionLocalProvider(LocalFloatingBar provides 0.dp, content = content)
}

/** The space below the last row of a list or a page that scrolls behind the floating bar. */
@Composable
internal fun endSpace(space: Dp = 20.dp): Dp = space + LocalFloatingBar.current
