package com.shennarwp.wheel.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.RoundCap
import com.google.android.gms.maps.model.StyleSpan
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.geo.ScreenBox
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.stats.SpeedRun
import com.shennarwp.wheel.core.stats.StatsCalculator
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The ranges of speed that colour a route: their [thresholdsKmh], and the runs in each of its segments. */
class RouteSpeeds(segments: List<TrackSegment>, val thresholdsKmh: List<Double>) {
    val runs: List<List<SpeedRun>> = segments.map { StatsCalculator.speedRuns(it, thresholdsKmh) }
    val isKnown: Boolean = runs.any { it.isNotEmpty() }
    val driven: Set<Int> = runs.flatten().map { it.range }.toSet()
}

private val SpeedColors = listOf(Color(0xFFE5392E), Color(0xFFF58A1F), Color(0xFFFFD43B), Color(0xFF3DBB5C), Color(0xFF3B8CFF))

/** From red for the slowest of [count] ranges to blue for the fastest. */
private fun speedColor(range: Int, count: Int): Color {
    val position = if (count < 2) 0f else range.toFloat() / (count - 1) * SpeedColors.lastIndex
    val index = position.toInt().coerceAtMost(SpeedColors.lastIndex - 1)
    return lerp(SpeedColors[index], SpeedColors[index + 1], position - index)
}

@Composable
@GoogleMapComposable
private fun SpeedLines(segments: List<TrackSegment>, speeds: RouteSpeeds, width: Float, highlightedRange: Int? = null) {
    // An outline, so that every colour stands out from every map.
    RouteLines(segments, width * 1.6f, Color(0xFF14181A))
    val muted = WheelColors.Muted.copy(alpha = 0.45f).toArgb()
    val rangeCount = speeds.thresholdsKmh.size + 1
    segments.zip(speeds.runs).forEach { (segment, runs) ->
        if (runs.isEmpty()) {
            RouteLines(listOf(segment), width, WheelColors.Muted)
        } else {
            Polyline(
                points = remember(segment) { segment.points.map { LatLng(it.lat, it.lng) } },
                spans = remember(runs, highlightedRange) {
                    runs.map {
                        val color = if (highlightedRange == null || it.range == highlightedRange) {
                            speedColor(it.range, rangeCount).toArgb()
                        } else {
                            muted
                        }
                        StyleSpan(color, it.steps.toDouble())
                    }
                },
                width = width,
                jointType = JointType.ROUND,
                startCap = RoundCap(),
                endCap = RoundCap(),
            )
        }
    }
}

private val LegendHeight = 48.dp

/** Where the legend starts on a map with a title over it. */
private val LegendBelowTitle = 88.dp

/** What the colours of [SpeedLines] mean: a key for every range, with the speed it starts at. It shows only the [selected] range, or all of them again. Ranges that are not [driven] are pale. */
@Composable
internal fun SpeedLegend(thresholdsKmh: List<Double>, driven: Set<Int>, selected: Int?, onSelect: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val starts = (listOf(0.0) + thresholdsKmh).map { it.roundToInt() }
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(WheelColors.Panel.copy(alpha = 0.92f)).padding(start = 3.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        starts.forEachIndexed { index, start ->
            val isSelected = index == selected
            val range = starts.getOrNull(index + 1)?.let { "$start to $it km/h" } ?: "From $start km/h"
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .width(44.dp)
                    .height(LegendHeight)
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) WheelColors.Accent.copy(alpha = 0.22f) else Color.Transparent)
                    .selectable(isSelected, enabled = index in driven, role = Role.Button) { onSelect(if (isSelected) null else index) }
                    .clearAndSetSemantics {
                        contentDescription = range
                        this.selected = isSelected
                        if (index in driven) {
                            onClick("Show only this speed") {
                                onSelect(if (isSelected) null else index)
                                true
                            }
                        } else {
                            disabled()
                        }
                    }
                    .alpha(if (index !in driven) 0.35f else if (selected == null || isSelected) 1f else 0.6f)
                    .padding(horizontal = 5.dp),
                Arrangement.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(5.dp).background(speedColor(index, starts.size), RoundedCornerShape(2.dp)))
                Text(start.toString(), style = if (isSelected) WheelType.Caption.copy(fontWeight = FontWeight.Bold) else WheelType.Caption, color = WheelColors.Ink, maxLines = 1)
            }
        }
        Text("km/h", Modifier.padding(start = 3.dp), style = WheelType.Caption, color = WheelColors.Muted, maxLines = 1)
    }
}

/**
 * The whole route of a saved trip. [replayPosition] adds the replay marker, which moves without redrawing the rest. With [kept], the rest of the route is grey.
 * With [keysModifier], there are keys to zoom and to show the whole route again. A pin with [fastestLabel] marks [fastest].
 * With [speeds], a key colours the route by them, as long as [showSpeeds] is on. A tap on their legend leaves only the [highlightedSpeedRange] in colour. [weather] is in the order of the route.
 * While the replay [isPlaying], a map that shows only a part of the route follows the marker, until it is dragged away from it. Without a value, it never does.
 * With a [chaseView], a key tilts the map and lets it drive along behind the marker.
 * A route that [drawsIn] draws itself once, and then does [onDrawn]. Names and weather without room are hidden until the map is closer.
 */
@Composable
internal fun RouteMap(
    segments: List<TrackSegment>,
    startLabel: String?,
    endLabel: String?,
    modifier: Modifier = Modifier,
    replayPosition: () -> LatLng? = { null },
    padding: PaddingValues = PaddingValues(),
    kept: List<TrackSegment>? = null,
    onClick: (() -> Unit)? = null,
    keysModifier: Modifier? = null,
    fastest: LatLng? = null,
    fastestLabel: String = "",
    speeds: RouteSpeeds? = null,
    showSpeeds: Boolean = false,
    onShowSpeeds: (Boolean) -> Unit = {},
    highlightedSpeedRange: Int? = null,
    onHighlightSpeedRange: (Int?) -> Unit = {},
    weather: List<MapWeather> = emptyList(),
    isPlaying: Boolean? = null,
    chaseView: (() -> ChaseView?)? = null,
    drawsIn: Boolean = false,
    onDrawn: () -> Unit = {},
) {
    val points = remember(segments) { segments.flatMap { it.points }.map { LatLng(it.lat, it.lng) } }
    if (points.isEmpty()) {
        Box(modifier.background(WheelColors.Tile), contentAlignment = Alignment.Center) { Caption("No GPS track") }
        return
    }
    val context = LocalContext.current
    // The route stays clear of the legend.
    val space = LocalMapSpace.current
    val showsLegend = showSpeeds && speeds != null
    val free = (space?.free ?: padding).let { free ->
        if (!showsLegend) return@let free
        val above = when {
            space == null -> free.calculateTopPadding()
            else -> WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + if (isLandscape()) 0.dp else LegendBelowTitle
        }
        PaddingValues(
            start = free.calculateLeftPadding(LayoutDirection.Ltr),
            top = maxOf(free.calculateTopPadding(), above + 8.dp + LegendHeight),
            end = free.calculateRightPadding(LayoutDirection.Ltr),
            bottom = free.calculateBottomPadding(),
        )
    }
    val mapSpace = space?.let { MapSpace(free, it.cornerBottom, it.showsKeys, it.onTap) }
    val shown = kept?.flatMap { it.points }?.takeIf { it.isNotEmpty() }
    val start = shown?.first()?.let { LatLng(it.lat, it.lng) } ?: points.first()
    val end = shown?.last()?.let { LatLng(it.lat, it.lng) } ?: points.last()
    val bounds = remember(points) {
        LatLngBounds.builder().apply { points.forEach { include(it) } }.build()
    }
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(start, 14f) }
    fun wholeRoute() = if (bounds.northeast == bounds.southwest) {
        CameraUpdateFactory.newLatLngZoom(bounds.northeast, 16f)
    } else {
        CameraUpdateFactory.newLatLngBounds(bounds, if (weather.isEmpty()) 100 else 160)
    }
    suspend fun showAll() = camera.animateTo(context) { wholeRoute() }
    val chase = remember(camera) { ChaseCamera(camera).apply { if (chaseView != null && isPlaying == true && MapTilt.isOn(context)) start() } }
    // The size of the system bars can be known a moment after the map opens, which changes its space.
    LaunchedEffect(bounds, space?.free, showsLegend) {
        if (!chase.isOn && camera.cameraMoveStartedReason != CameraMoveStartedReason.GESTURE) camera.openWith(context, { wholeRoute() }) { showAll() }
    }
    val scope = rememberCoroutineScope()
    val chasedView by rememberUpdatedState(chaseView)
    fun isTilted() = chaseView != null && MapTilt.isOn(context)
    val follower = remember(camera) {
        ReplayFollower(camera, chase) {
            val view = chasedView?.invoke()?.takeIf { MapTilt.isOn(context) }
            // Someone who looks at a large area wants to keep it.
            if (view == null) true else false.also { if (camera.position.zoom > view.zoom - 3f) chase.resume(view) }
        }
    }
    val mapHeight = remember { mutableFloatStateOf(0f) }
    if (chaseView != null) LaunchedEffect(chase) { chase.run(context, { mapHeight.floatValue }) { chasedView?.invoke() } }
    if (isPlaying != null) {
        LaunchedEffect(isPlaying) {
            if (!isPlaying) return@LaunchedEffect
            if (isTilted()) {
                follower.stop()
                chase.start()
            } else {
                follower.start()
            }
        }
        LaunchedEffect(follower, bounds) { snapshotFlow { replayPosition() }.collectLatest { if (it != null) follower.follow(it, bounds) } }
    }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val covered = free
    val labels = routeLabels(start.takeIf { startLabel != null }, startLabel.orEmpty(), end.takeIf { endLabel != null }, endLabel.orEmpty(), fastest, fastestLabel, bounds)
    // Names give way to the weather, since the title has them as well.
    val (speedLabels, nameLabels) = labels.partition { it.kind == LabelKind.Fastest }
    val allLabels = speedLabels.map { it.label } + weatherLabels(weather) + nameLabels.map { it.label }
    val route = remember(segments) { segments.map { segment -> segment.points.map { LatLng(it.lat, it.lng) } } }
    val places = rememberLabelPlaces(camera, allLabels, takenByEnds(start, end), route) {
        if (mapSize == IntSize.Zero) null else with(density) {
            val visible = ScreenBox(
                covered.calculateLeftPadding(LayoutDirection.Ltr).toPx(),
                covered.calculateTopPadding().toPx(),
                mapSize.width - covered.calculateRightPadding(LayoutDirection.Ltr).toPx(),
                mapSize.height - covered.calculateBottomPadding().toPx(),
            )
            // The key for the speed colours. An expanded map has room around its keys.
            val key = visible.copy(left = visible.right - 64.dp.toPx(), bottom = visible.top + 64.dp.toPx())
            MapArea(visible, if (speeds != null && keysModifier == null) listOf(key) else emptyList())
        }
    }
    val isStill = ClusterStyle.isSimple || !ValueAnimator.areAnimatorsEnabled()
    val drawn = remember(segments) { mutableFloatStateOf(if (drawsIn && !isStill) 0f else 1f) }
    val isDrawn by remember(drawn) { derivedStateOf { drawn.floatValue >= 1f } }
    var isLoaded by remember { mutableStateOf(false) }
    if (drawsIn) {
        val currentOnDrawn by rememberUpdatedState(onDrawn)
        LaunchedEffect(drawn) {
            if (drawn.floatValue < 1f) {
                // Without a connection, the map never finishes.
                withTimeoutOrNull(1_500) { snapshotFlow { isLoaded }.first { it } }
                animate(0f, 1f, animationSpec = tween(1_400, easing = FastOutSlowInEasing)) { part, _ -> drawn.floatValue = part }
            }
            currentOnDrawn()
        }
    }
    Box(modifier.then(expandable("Map of the trip", onClick))) {
        CompositionLocalProvider(LocalMapSpace provides mapSpace) {
            val mapModifier = Modifier.matchParentSize().onSizeChanged { mapSize = it }.freeHeight(mapHeight, free)
            DarkMap(camera, mapModifier.then(if (isPlaying != null) follower.touches else Modifier), free, onClick, onLoaded = { isLoaded = true }) {
                if (kept != null) RouteLines(segments, width = 8f, WheelColors.Muted)
                if (!isDrawn) {
                    GrowingLines(segments) { drawn.floatValue }
                } else if (showSpeeds && speeds != null) {
                    SpeedLines(segments, speeds, width = 12f, highlightedRange = highlightedSpeedRange)
                } else {
                    RouteLines(kept ?: segments, width = 12f)
                }
                StartMarker(start, onClick)
                if (isDrawn) MarkerComposable(
                    state = rememberUpdatedMarkerState(end),
                    anchor = Offset(0.5f, if (ClusterStyle.isModern && !ClusterStyle.isOneUi) 1f else 0.5f),
                    title = "End",
                    onClick = markerClick(onClick),
                ) {
                    if (ClusterStyle.isOneUi) {
                        RouteEnd(OneUiColors.Red)
                    } else if (ClusterStyle.isModern) {
                        Canvas(Modifier.size(26.dp, 34.dp)) { drawPin(Offset(size.width / 2f, size.height - 1.dp.toPx()), 1.05f) }
                    } else if (ClusterStyle.isW220) {
                        Box(Modifier.size(18.dp).background(WheelColors.Route, CircleShape).border(3.dp, Color.White, CircleShape))
                    } else {
                        Box(Modifier.size(14.dp).background(WheelColors.Ink, CircleShape))
                    }
                }
                if (isDrawn) {
                    speedLabels.forEachIndexed { index, label ->
                        val place = places.getOrNull(index) ?: return@forEachIndexed
                        key(label.kind) { FastestMarker(label, isBelow = place == 1, onClick) }
                    }
                    weather.forEachIndexed { index, it ->
                        val place = places.getOrNull(speedLabels.size + index) ?: return@forEachIndexed
                        key(index) { WeatherMarker(it, WeatherPlace.all[place], onClick) }
                    }
                    nameLabels.forEachIndexed { index, label ->
                        val place = places.getOrNull(speedLabels.size + weather.size + index) ?: return@forEachIndexed
                        key(label.kind) { PlaceLabel(label, place, onClick) }
                    }
                }
                ReplayMarker(replayPosition, onClick, heading = if (chase.isOn) ({ chase.heading }) else null)
            }
        }
        if (speeds != null) {
            // The expanded map can reach under the status bar and a camera hole.
            val edges = if (keysModifier == null) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            Box(Modifier.matchParentSize().padding(padding).then(edges).padding(horizontal = if (keysModifier == null) 8.dp else 16.dp, vertical = 8.dp)) {
                if (showSpeeds) {
                    val place = when {
                        // Next to the key.
                        LocalMapSpace.current == null -> Modifier.padding(end = 64.dp)
                        // A dial takes the left side of a sideways map, so the legend is between the title and the key.
                        isLandscape() -> Modifier.fillMaxWidth().padding(start = if (isLargeScreen()) 448.dp else 312.dp, end = 64.dp).wrapContentWidth(Alignment.End)
                        // Below the title.
                        else -> Modifier.padding(top = LegendBelowTitle)
                    }
                    SpeedLegend(speeds.thresholdsKmh, speeds.driven, highlightedSpeedRange, onHighlightSpeedRange, place)
                }
                if (LocalMapSpace.current?.showsKeys != false) CompositionLocalProvider(LocalKeysOnPicture provides true) {
                    IconKey(
                        WheelIcons.Dial,
                        if (showSpeeds) "Hide speed colors" else "Show speed colors",
                        { onShowSpeeds(!showSpeeds) },
                        Modifier.align(Alignment.TopEnd).then(if (ClusterStyle.isW201) Modifier.well().padding(4.dp) else Modifier),
                        width = 48.dp,
                        height = 48.dp,
                        contentColor = if (showSpeeds) WheelColors.Accent else WheelColors.Ink,
                    )
                }
            }
        }
        if (keysModifier != null) {
            MapKeys(
                camera,
                WheelIcons.Map,
                "Show the whole route",
                onCentre = {
                    chase.stop()
                    follower.stop()
                    scope.launch { follower.pauseFor { camera.openWith(context, { wholeRoute() }) { showAll() } } }
                },
                keysModifier.align(Alignment.BottomEnd),
                onZoom = { zoom ->
                    follower.pauseFor { zoom() }
                    if (isPlaying == true && !isTilted()) follower.start()
                },
                chase = chase,
                onTilt = if (chaseView == null) null else { isOn ->
                    MapTilt.choose(context, isOn)
                    if (isOn) {
                        follower.stop()
                        chase.start()
                    } else {
                        chase.stop()
                        scope.launch { follower.pauseFor { camera.flatten(context, replayPosition() ?: camera.position.target) } }
                        if (isPlaying == true) follower.start()
                    }
                },
            )
        }
    }
}

/**
 * Keeps the marker of a replay in the middle of a map that shows only a part of the route. [onReturn] tells whether it goes on
 * after a drag that ends with the marker in view.
 */
private class ReplayFollower(private val camera: CameraPositionState, private val chase: ChaseCamera, private val onReturn: () -> Boolean) {
    private var isOn = false
    private var animations = 0
    private var isTouched = false
    private var wasDragged = false

    /** Notices fingers that move the map, which would lose it to the next step of the camera. */
    val touches = Modifier.mapTouches(
        this,
        onTouch = {
            isTouched = it
            chase.isTouched = it
        },
        onDrag = {
            chase.stop()
            wasDragged = true
        },
    )

    fun start() {
        isOn = true
        wasDragged = false
    }

    fun stop() {
        isOn = false
        wasDragged = false
    }

    /** Leaves the camera to the [animation] of a key. */
    suspend fun pauseFor(animation: suspend () -> Unit) {
        animations++
        try {
            animation()
        } finally {
            animations--
        }
    }

    /** Glides to the [marker], which moves on meanwhile. Dragging the map away from it stops that, until the marker is in view again after another drag. */
    suspend fun follow(marker: LatLng, route: LatLngBounds) {
        while (isOn || wasDragged) {
            withFrameNanos {}
            if (animations > 0 || isTouched) continue
            val shown = camera.projection?.visibleRegion?.latLngBounds ?: return
            if (wasDragged) {
                // It can still slide on after the fingers have left.
                if (camera.isMoving) continue
                wasDragged = false
                isOn = marker in shown && onReturn()
                continue
            }
            if (route.southwest in shown && route.northeast in shown) return
            val middle = camera.position.target
            val north = marker.latitude - middle.latitude
            val east = marker.longitude - middle.longitude
            val height = shown.northeast.latitude - shown.southwest.latitude
            val isClose = maxOf(abs(north), abs(east)) < height / 2_000
            val step = if (isClose) 1.0 else 0.12
            camera.move(CameraUpdateFactory.newLatLng(LatLng(middle.latitude + north * step, middle.longitude + east * step)))
            if (isClose) return
        }
    }
}

@Composable
@GoogleMapComposable
private fun ReplayMarker(position: () -> LatLng?, onClick: (() -> Unit)?, heading: (() -> Float)?) {
    MarkerComposable(
        heading != null,
        state = rememberUpdatedMarkerState(position() ?: return),
        anchor = Offset(0.5f, 0.5f),
        rotation = heading?.invoke() ?: 0f,
        flat = heading != null,
        title = "Replay",
        onClick = markerClick(onClick),
        zIndex = 1f,
    ) {
        if (heading != null) {
            PositionArrow()
            return@MarkerComposable
        }
        if (ClusterStyle.isModern) {
            Box(Modifier.size(20.dp).background(Color.White, CircleShape).border(4.dp, ModernColors.Filled, CircleShape))
            return@MarkerComposable
        }
        Box(
            Modifier
                .size(20.dp)
                .background(if (ClusterStyle.isW206) WheelColors.Yellow else WheelColors.Accent, CircleShape)
                .border(3.dp, if (ClusterStyle.isW206) WheelColors.Ink else WheelColors.Background, CircleShape),
        )
    }
}

/** The weather at a point of the route: its [icon] and [temperature], and a [description] that a tap shows. */
internal data class MapWeather(val position: LatLng, val icon: ImageVector, val temperature: String, val description: String)

/** Weather at its [place] beside the route. */
@Composable
@GoogleMapComposable
private fun WeatherMarker(weather: MapWeather, place: WeatherPlace, onClick: (() -> Unit)?) {
    MarkerComposable(
        weather,
        place,
        state = rememberUpdatedMarkerState(weather.position),
        anchor = place.spot.anchor,
        title = weather.description,
        onClick = markerClick(onClick),
        zIndex = 0.25f,
    ) {
        // Clear of the dot on the route.
        Row(
            Modifier
                .padding(place.distance)
                .background(WheelColors.Panel, CircleShape)
                .border(1.dp, WheelColors.Muted, CircleShape)
                .padding(start = 7.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
            Arrangement.spacedBy(4.dp),
            Alignment.CenterVertically,
        ) {
            Icon(weather.icon, contentDescription = null, Modifier.size(22.dp), WheelColors.Ink)
            Text(weather.temperature, style = WheelType.Lamp.copy(fontWeight = FontWeight.Bold), color = WheelColors.Ink, maxLines = 1)
        }
    }
}

/** The part of a route that is [drawn] so far. Only these lines are made again while it grows. */
@Composable
@GoogleMapComposable
private fun GrowingLines(segments: List<TrackSegment>, drawn: () -> Float) {
    val route = remember(segments) { GrowingRoute(segments) }
    RouteLines(route.upTo(drawn()), width = 12f)
}
