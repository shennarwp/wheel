package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout

/** Scrolls the two columns of a sideways page together, as far as the longer one goes. */
@Stable
class ColumnScroll internal constructor(internal val state: ScrollState) {
    private val ranges = List(2) { mutableIntStateOf(UNKNOWN) }

    /** How far both columns scroll, given that [column] needs [range] for itself. */
    internal fun shared(column: Int, range: Int): Int {
        ranges[column].intValue = range
        val other = ranges[1 - column].intValue
        // Coming back to a page, its place is kept until the other column is measured too.
        return maxOf(range, if (other == UNKNOWN) Snapshot.withoutReadObservation { state.value } else other)
    }

    private companion object {
        const val UNKNOWN = -1
    }
}

@Composable
internal fun rememberColumnScroll(state: ScrollState = rememberScrollState()): ColumnScroll = remember(state) { ColumnScroll(state) }

/**
 * Scrolls this [column], 0 or 1, together with the other one. The shorter one ends in empty space.
 * It needs a fixed height. The two can differ in height, as with a header above only one of them.
 */
internal fun Modifier.scrollsWith(scroll: ColumnScroll, column: Int): Modifier =
    // Without the stretch at the ends, which only the touched column would show.
    verticalScroll(scroll.state, overscrollEffect = null).layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        val visible = constraints.minHeight
        layout(content.width, visible + scroll.shared(column, content.height - visible)) { content.place(0, 0) }
    }

/** A column with [content] that fills its height, such as a picture, and scrolls away with the other column. */
@Composable
internal fun ScrollingPane(scroll: ColumnScroll, column: Int, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        val visible = maxHeight
        Box(Modifier.fillMaxSize().scrollsWith(scroll, column)) {
            Box(Modifier.fillMaxWidth().height(visible), content = content)
        }
    }
}
