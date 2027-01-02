package com.shennarwp.wheel.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** How many rows of a [MonthList] are next to each other. */
@Composable
internal fun monthListColumns(): Int = if (isLandscape() || isLargeScreen()) 2 else 1

/** A long list of rows below their months, in two columns if held sideways or on a tablet. In the W220 design, one that is not [isEmpty] is on a screen. */
@Composable
internal fun ColumnScope.MonthList(state: LazyGridState, isEmpty: Boolean, content: LazyGridScope.() -> Unit) {
    val list = @Composable {
        LazyVerticalGrid(
            GridCells.Fixed(1),
            state = state,
            contentPadding = PaddingValues(bottom = if (ClusterStyle.isW220) 0.dp else endSpace()),
            verticalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern && !ClusterStyle.sharesCards) 8.dp else 0.dp),
            content = content,
        )
    }
    if (ClusterStyle.isW220 && !isEmpty) {
        Box(Modifier.weight(1f, fill = false).padding(top = 6.dp, bottom = 16.dp).wide().bezel().screenGlass()) { OnScreen(list) }
    } else {
        list()
    }
}

/** For the page around a [MonthList]: the list scrolls behind a floating bar, but the screen of the W220 design ends above it. */
@Composable
internal fun Modifier.aroundMonthList(): Modifier = if (ClusterStyle.isW220) padding(bottom = LocalFloatingBar.current) else this

/** How many lines of a [MonthList] this many rows take. */
internal fun monthLines(rows: Int, columns: Int): Int = (rows + columns - 1) / columns

/** The [items] of a month in a [MonthList]. Those next to each other are as tall as the taller one. The last line has no divider. Without a [hasHeading], they are a list of their own. */
internal fun <T> LazyGridScope.monthRows(items: List<T>, columns: Int, keyOf: (T) -> Any, hasHeading: Boolean = true, row: @Composable (index: Int, item: T, divider: Boolean) -> Unit) {
    val lines = monthLines(items.size, columns)
    items(lines, key = { keyOf(items[it * columns]) }) { line ->
        val gap = if (ClusterStyle.isModern) 12.dp else if (ClusterStyle.isW220) 1.dp else 24.dp
        val card = if (ClusterStyle.sharesCards) Modifier.cardLine(line == 0 && !(hasHeading && ClusterStyle.isW212), line == lines - 1) else Modifier
        Row(card.height(IntrinsicSize.Min), Arrangement.spacedBy(gap)) {
            for (index in line * columns until (line + 1) * columns) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val item = items.getOrNull(index) ?: return@Box
                    key(keyOf(item)) { row(index, item, line < lines - 1) }
                }
            }
        }
    }
}

/** The heading of a month. The rows scroll away behind it. */
@Composable
internal fun MonthHeading(month: String, summary: String) {
    if (ClusterStyle.isW220) {
        MonthBar(month, summary)
        return
    }
    if (ClusterStyle.isW212) {
        MonthScreenBar(month, summary)
        return
    }
    if (ClusterStyle.isR50) {
        MonthDisplay(month, summary)
        return
    }
    if (ClusterStyle.isOneUi) {
        Row(Modifier.fillMaxWidth().then(rowBackground()).padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
            SectionTitle(month, Modifier.weight(1f).alignByBaseline())
            Caption(summary, Modifier.alignByBaseline())
        }
        return
    }
    val accent = WheelColors.Accent
    Row(
        Modifier
            .fillMaxWidth()
            .then(rowBackground())
            .padding(top = 10.dp)
            .drawBehind {
                val line = 1.5.dp.toPx()
                drawRect(accent.copy(alpha = 0.55f), Offset(0f, size.height - line), Size(size.width, line))
            }
            .padding(bottom = 6.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Text(
            month,
            Modifier.weight(1f).alignByBaseline().semantics { heading() },
            color = accent,
            style = WheelType.Section.copy(fontSize = 19.sp, lineHeight = 24.sp),
            maxLines = 1,
        )
        Caption(summary, Modifier.alignByBaseline(), WheelColors.Ink)
    }
}

/** Slides the row of a [noun] left to uncover a delete key, and right for an edit key. On a viewer it stays where it is. */
@Composable
internal fun SwipeKeys(noun: String, onEdit: () -> Unit, onDelete: () -> Unit, row: @Composable (Modifier) -> Unit) {
    if (LocalIsViewer.current) {
        row(Modifier.fillMaxHeight())
        return
    }
    val scope = rememberCoroutineScope()
    val reveal = with(LocalDensity.current) { 96.dp.toPx() }
    val offset = remember { Animatable(0f) }

    @Composable
    fun BoxScope.UncoveredKey(label: String, icon: ImageVector, tone: KeyTone, alignment: Alignment, onClick: () -> Unit) {
        KeyTray(Modifier.align(alignment).padding(horizontal = if (ClusterStyle.isOneUi) 11.dp else 0.dp)) {
            StackedKey(
                label = label,
                icon = icon,
                onClick = {
                    scope.launch { offset.animateTo(0f) }
                    onClick()
                },
                modifier = Modifier.width(74.dp),
                height = 47.dp,
                iconSize = 22.dp,
                gap = 2.dp,
                tone = tone,
                textStyle = SmallKeyText,
            )
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (offset.value < 0f) UncoveredKey("Delete", WheelIcons.Trash, KeyTone.Danger, Alignment.CenterEnd, onDelete)
        if (offset.value > 0f) UncoveredKey("Edit", WheelIcons.Edit, KeyTone.Neutral, Alignment.CenterStart, onEdit)
        row(
            Modifier
                .fillMaxHeight()
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    state = rememberDraggableState { delta ->
                        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-reveal, reveal)) }
                    },
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val end = offset.value + velocity * 0.1f
                        offset.animateTo(
                            when {
                                end < -reveal / 2 && offset.value < 0f -> -reveal
                                end > reveal / 2 && offset.value > 0f -> reveal
                                else -> 0f
                            },
                        )
                    },
                )
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Edit $noun") {
                            onEdit()
                            true
                        },
                        CustomAccessibilityAction("Delete $noun") {
                            onDelete()
                            true
                        },
                    )
                },
        )
    }
}
