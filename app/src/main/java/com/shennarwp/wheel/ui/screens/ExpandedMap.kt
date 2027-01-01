package com.shennarwp.wheel.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.google.android.gms.maps.model.LatLng
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.at
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.ChaseView
import com.shennarwp.wheel.ui.components.FullMapSpeedometer
import com.shennarwp.wheel.ui.components.LocalMapSpace
import com.shennarwp.wheel.ui.components.MapDrive
import com.shennarwp.wheel.ui.components.MapSpace
import com.shennarwp.wheel.ui.components.MapSpeedometer
import com.shennarwp.wheel.ui.components.MapWithSheet
import com.shennarwp.wheel.ui.components.ReplayFrame
import com.shennarwp.wheel.ui.components.ReplayPoint
import com.shennarwp.wheel.ui.components.floating
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.replayFrameAt
import com.shennarwp.wheel.ui.components.replayHeadingAt
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.min

/** The speed on the expanded map, which redraws alone. The needle rests until the replay starts. */
@Composable
internal fun ReplayingSpeedometer(frame: () -> ReplayFrame?, startUtcMs: Long, thresholdsKmh: List<Double>, isFull: Boolean, modifier: Modifier) {
    val now = frame()
    if (isFull) FullMapSpeedometer(MapDrive(now, startUtcMs), thresholdsKmh, modifier) else MapSpeedometer(now?.speedKmh ?: 0.0, now?.meters ?: 0.0, modifier)
}

/** The view of a camera behind the marker. A fast replay looks further ahead and from higher up, and turns more slowly. */
internal fun chaseView(timeline: List<ReplayPoint>, seconds: Double, rate: Int): ChaseView? {
    val now = replayFrameAt(timeline, seconds) ?: return null
    return ChaseView(
        LatLng(now.lat, now.lng),
        replayHeadingAt(timeline, seconds, meters = 25.0 + 10.0 * rate),
        zoom = 17f - 0.5f * log2(rate.toFloat()),
        turnSeconds = 0.45f + 0.05f * rate,
    )
}

/** How large the whole speedometer of the recording page can be on an expanded map. Null where only the small one fits. */
@Composable
internal fun fullSpeedometerSize(): Dp? = fullSpeedometerSize(above = 84.dp, beside = 400.dp)

/** The same with room for what is [above] the dial and [beside] it, next to the keys of the map. */
@Composable
internal fun fullSpeedometerSize(above: Dp, beside: Dp): Dp? {
    if (isLargeScreen()) return FullSpeedometer
    if (!isLandscape()) return null
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val height = window.height - bars.calculateTopPadding() - bars.calculateBottomPadding() - above
    val sides = bars.calculateLeftPadding(LayoutDirection.Ltr) + bars.calculateRightPadding(LayoutDirection.Ltr)
    val width = window.width - sides - 108.dp - beside
    return minOf(height, width, FullSpeedometer).takeIf { it >= 220.dp }
}

private val FullSpeedometer = 320.dp

/**
 * A map on the whole screen, with the [controls] below it, or beside it in landscape. On a tablet, the title and the controls
 * are on panels over the map, and [startCorner] is the width of what the map has in its lower left corner.
 */
@Composable
internal fun ExpandedMap(
    title: String,
    onBack: () -> Unit,
    map: @Composable (Modifier) -> Unit,
    controls: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    startCorner: Dp = 0.dp,
) {
    if (isLargeScreen()) {
        LargeExpandedMap(title, onBack, map, controls, trailing, startCorner)
    } else if (ClusterStyle.isOneUi && !isLandscape()) {
        MapWithSheet(corner = { BackKey(onBack) }, map = map) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).semantics { heading() }, style = WheelType.ScreenTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    trailing?.invoke()
                }
                controls()
            }
        }
    } else if (isLandscape()) {
        Row(Modifier.fillMaxSize().pageBackground()) {
            map(Modifier.weight(1.5f).fillMaxHeight())
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .safeDrawingPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                Arrangement.SpaceBetween,
            ) {
                BackHeader(title, onBack, trailing = trailing)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { controls() }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().pageBackground().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)) { BackHeader(title, onBack, trailing = trailing) }
            map(Modifier.fillMaxWidth().weight(1f))
            Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) { controls() }
        }
    }
}

@Composable
private fun LargeExpandedMap(
    title: String,
    onBack: () -> Unit,
    map: @Composable (Modifier) -> Unit,
    controls: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)?,
    startCorner: Dp,
) {
    var titleHeight by remember { mutableStateOf(0.dp) }
    var controlsHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    // Whether the panel with the controls leaves the lower corners free.
    val hasDial = startCorner > 0.dp
    val between = LocalConfiguration.current.screenWidthDp.dp - (if (hasDial) startCorner + 28.dp else 240.dp) * 2
    val hasCorners = between >= if (hasDial) 520.dp else ControlsWidth
    val controlsWidth = if (hasCorners) minOf(between, ControlsWidth) else ControlsWidth
    // Without free corners, the dial stands above the controls. The route is then beside it, or above it on an upright tablet.
    val isBesideDial = hasCorners || isLandscape()
    val barHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val space = MapSpace(
        free = PaddingValues(
            start = if (isBesideDial) startCorner else 0.dp,
            top = titleHeight,
            end = if (hasCorners) 80.dp else 0.dp,
            bottom = if (isBesideDial) controlsHeight else controlsHeight + startCorner,
        ),
        cornerBottom = if (hasCorners) barHeight else controlsHeight,
    )
    Box(Modifier.fillMaxSize().pageBackground()) {
        // The map shows its whole route once, so it has to know its space from the start.
        if (titleHeight > 0.dp && controlsHeight > 0.dp) {
            CompositionLocalProvider(LocalMapSpace provides space) { map(Modifier.matchParentSize()) }
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { titleHeight = with(density) { it.height.toDp() } }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                .padding(start = 16.dp, top = 8.dp)
                .widthIn(max = 440.dp)
                .mapPanel()
                .padding(8.dp),
        ) { BackHeader(title, onBack, trailing = trailing) }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { controlsHeight = with(density) { it.height.toDp() } }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(16.dp)
                .widthIn(max = controlsWidth)
                .fillMaxWidth()
                .mapPanel()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        ) { controls() }
    }
}

/** Where the keys of an expanded map are. On a sideways phone, the navigation buttons can be beside them. */
@Composable
internal fun expandedMapKeys(): Modifier =
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)).padding(end = 16.dp, bottom = 16.dp)

/** How wide the area of these points is for its height, as a map shows it. */
internal fun widthToHeight(points: List<GeoPoint>): Float {
    if (points.isEmpty()) return 1f
    val south = points.minOf { it.lat }
    val north = points.maxOf { it.lat }
    val width = (points.maxOf { it.lng } - points.minOf { it.lng }) * cos(Math.toRadians((south + north) / 2))
    return (width / (north - south).coerceAtLeast(1e-6)).toFloat().coerceIn(0.01f, 100f)
}

/**
 * A map on the whole screen of a sideways phone, with the title and a row of [controls] on panels over it. A tap on the map hides them and its keys.
 * [shape] is how wide the shown routes are for their height. They get the space next to the title or the one below it, where they are larger.
 * [startCorner] is the width of what the map has in its lower left corner.
 */
@Composable
internal fun SidewaysMap(
    title: String,
    onBack: () -> Unit,
    shape: Float,
    map: @Composable (Modifier) -> Unit,
    startCorner: Dp = 0.dp,
    controls: (@Composable () -> Unit)?,
) {
    var showPanels by rememberSaveable { mutableStateOf(true) }
    var titleSize by remember { mutableStateOf(DpSize.Zero) }
    var controlsHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    // What the dial takes at the left and the keys at the right.
    val start = sides.calculateLeftPadding(LayoutDirection.Ltr) + if (startCorner > 0.dp) startCorner + 24.dp else 12.dp
    val end = sides.calculateRightPadding(LayoutDirection.Ltr) + 84.dp
    val barHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize().pageBackground()) {
        val bottom = if (controls == null) barHeight else controlsHeight
        fun routeHeight(from: Dp, top: Dp) = min((maxWidth - from - end - RouteMargin).value / shape, (maxHeight - top - bottom - RouteMargin).value)
        val beside = maxOf(start, titleSize.width)
        val isBeside = routeHeight(beside, 0.dp) > routeHeight(start, titleSize.height)
        val free = if (isBeside) PaddingValues(beside, 0.dp, end, bottom) else PaddingValues(start, titleSize.height, end, bottom)
        // The map shows its whole route once, so it has to know its space from the start.
        if (titleSize.height > 0.dp && (controls == null || controlsHeight > 0.dp)) {
            CompositionLocalProvider(LocalMapSpace provides MapSpace(free, cornerBottom = barHeight, showsKeys = showPanels, onTap = { showPanels = !showPanels })) { map(Modifier.matchParentSize()) }
        }
        AnimatedVisibility(showPanels, Modifier.align(Alignment.TopStart), enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .onSizeChanged { titleSize = with(density) { DpSize(it.width.toDp(), it.height.toDp()) } }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                    .padding(start = 12.dp, top = 4.dp)
                    .widthIn(max = 300.dp)
                    .width(IntrinsicSize.Max)
                    .mapPanel()
                    .padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            ) { BackHeader(title, onBack, WheelType.ScreenTitle.copy(fontSize = 18.sp)) }
        }
        if (controls != null) {
            AnimatedVisibility(showPanels, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier
                        .onSizeChanged { controlsHeight = with(density) { it.height.toDp() } }
                        .padding(start = start, end = end, bottom = barHeight + 12.dp)
                        .fillMaxWidth()
                        .mapPanel()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) { controls() }
            }
        }
    }
}

/** What a route leaves free around itself on a map, for its labels. */
private val RouteMargin = 110.dp

internal val SmallSpeedometer = 112.dp

private val ControlsWidth = 720.dp

/** A panel over a map, which gets no touches from it. */
@Composable
internal fun Modifier.mapPanel(): Modifier {
    if (ClusterStyle.isOneUi) return floating().pointerInput(Unit) {}
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 24.dp else 16.dp)
    return clip(shape).pageBackground().border(1.dp, WheelColors.PanelBorder, shape).pointerInput(Unit) {}
}
