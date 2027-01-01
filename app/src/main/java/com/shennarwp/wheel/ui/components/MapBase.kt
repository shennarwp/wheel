package com.shennarwp.wheel.ui.components

import android.content.Context
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.maps.CameraUpdate
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Marker as MapMarker
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

private val hiddenControls = MapUiSettings(
    compassEnabled = false,
    mapToolbarEnabled = false,
    myLocationButtonEnabled = false,
    zoomControlsEnabled = false,
)

/** Camera updates fail before the Maps SDK is ready, which can be later than the first composition. */
internal suspend fun CameraPositionState.animateTo(context: Context, update: () -> CameraUpdate) {
    if (MapsInitializer.initialize(context) == ConnectionResult.SUCCESS) animate(update())
}

/** Runs [show] when a map opens. While the page around it is still settling, its animation can end on the way without a word, so the map jumps there afterwards. */
internal suspend fun CameraPositionState.openWith(context: Context, update: () -> CameraUpdate, show: suspend () -> Unit) {
    try {
        show()
    } catch (_: CancellationException) {
        currentCoroutineContext().ensureActive()
    }
    if (cameraMoveStartedReason != CameraMoveStartedReason.GESTURE && MapsInitializer.initialize(context) == ConnectionResult.SUCCESS) move(update())
}

/**
 * What panels over a map on the whole screen leave of it. Routes, the logo and the middle of the map stay in the [free] part.
 * Keys and dials are in the bottom corners, [cornerBottom] above the edge. A tap next to the markers does [onTap], which can hide the keys with [showsKeys].
 */
internal class MapSpace(val free: PaddingValues, val cornerBottom: Dp, val showsKeys: Boolean = true, val onTap: (() -> Unit)? = null)

internal val LocalMapSpace = compositionLocalOf<MapSpace?> { null }

/** Darkens the part of a bright map that is under the status bar, whose symbols are white. */
@Composable
private fun Modifier.statusShade(): Modifier {
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current)
    val top = remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned { top.floatValue = it.positionInWindow().y }.drawWithContent {
        drawContent()
        val covered = bar - top.floatValue
        if (covered <= 0f) return@drawWithContent
        val end = covered * 1.35f
        drawRect(Brush.verticalGradient(0f to Color(0xB3000000), 0.6f to Color(0x80000000), 1f to Color.Transparent, endY = end), size = Size(size.width, minOf(end, size.height)))
    }
}

@Composable
internal fun DarkMap(
    camera: CameraPositionState,
    modifier: Modifier,
    padding: PaddingValues = PaddingValues(),
    onClick: (() -> Unit)? = null,
    onLoaded: (() -> Unit)? = null,
    content: @Composable @GoogleMapComposable () -> Unit,
) {
    val style = if (LocalBacklight.current > 0.5f) nightMapStyle() else mapStyle()
    val background = WheelColors.Tile.toArgb()
    val properties = remember(style) { MapProperties(mapStyleOptions = MapStyleOptions(style)) }
    GoogleMap(
        modifier = modifier.then(if (ClusterStyle.isW212 && LocalBacklight.current <= 0.5f) Modifier.statusShade() else Modifier).background(WheelColors.Tile),
        cameraPositionState = camera,
        // Without it, the map is bright until it has loaded.
        googleMapOptionsFactory = { GoogleMapOptions().backgroundColor(background) },
        properties = properties,
        uiSettings = hiddenControls,
        contentPadding = LocalMapSpace.current?.free ?: padding,
        onMapLoaded = onLoaded,
        onMapClick = (onClick ?: LocalMapSpace.current?.onTap)?.let { action -> { action() } },
        content = content,
    )
}

@Composable
@GoogleMapComposable
internal fun RouteLines(segments: List<TrackSegment>, width: Float, color: Color? = null) {
    if (color == null && ClusterStyle.isW206) RouteLines(segments, width * 2.4f, Color(0x801E6FE0))
    if (color == null && ClusterStyle.isW220) RouteLines(segments, width * 1.6f, Color(0xFF14181A))
    segments.forEach { RouteLine(it.points, color ?: WheelColors.Route, width) }
}

@Composable
@GoogleMapComposable
internal fun RouteLine(points: List<TrackPoint>, color: Color, width: Float, zIndex: Float = 0f) {
    if (points.size < 2) return
    Polyline(
        points = remember(points) { points.map { LatLng(it.lat, it.lng) } },
        color = color,
        width = width,
        jointType = JointType.ROUND,
        startCap = RoundCap(),
        endCap = RoundCap(),
        zIndex = zIndex,
    )
}

@Composable
@GoogleMapComposable
internal fun StartMarker(position: LatLng, onClick: (() -> Unit)? = null) {
    MarkerComposable(
        state = rememberUpdatedMarkerState(position),
        anchor = Offset(0.5f, 0.5f),
        title = "Start",
        onClick = markerClick(onClick),
    ) {
        if (ClusterStyle.isOneUi) {
            RouteEnd(OneUiColors.Teal)
        } else if (ClusterStyle.isModern) {
            Box(Modifier.size(18.dp).background(WheelColors.Accent, CircleShape).border(2.5.dp, WheelColors.Background, CircleShape))
        } else {
            val ring = if (ClusterStyle.isW220) Color.White else WheelColors.Ink
            Box(Modifier.size(17.dp).background(WheelColors.Panel, CircleShape).border(3.dp, ring, CircleShape))
        }
    }
}

/** A tap on a marker does the same as one on the map, or else shows the title of the marker. */
internal fun markerClick(onClick: (() -> Unit)?): (MapMarker) -> Boolean = {
    onClick?.invoke()
    onClick != null
}

/** Turns a tilted map back to north, seen from right above. */
internal suspend fun CameraPositionState.flatten(context: Context, middle: LatLng) =
    animateTo(context) { CameraUpdateFactory.newCameraPosition(CameraPosition(middle, position.zoom, 0f, 0f)) }

/** Tells how much [height] in dp the panels over a map leave of it. */
@Composable
internal fun Modifier.freeHeight(height: MutableFloatState, padding: PaddingValues): Modifier {
    val density = LocalDensity.current
    val covered = (LocalMapSpace.current?.free ?: padding).let { it.calculateTopPadding() + it.calculateBottomPadding() }
    var whole by remember { mutableStateOf(0.dp) }
    LaunchedEffect(whole, covered) { height.floatValue = (whole - covered).value.coerceAtLeast(0f) }
    return onSizeChanged { whole = with(density) { it.height.toDp() } }
}

internal fun boundsOf(points: List<TrackPoint>): LatLngBounds =
    LatLngBounds.builder().apply { points.forEach { include(LatLng(it.lat, it.lng)) } }.build()

/** The map takes the touches itself. This is for TalkBack. */
internal fun expandable(description: String, onExpand: (() -> Unit)?): Modifier = if (onExpand == null) {
    Modifier
} else {
    Modifier.semantics {
        contentDescription = description
        onClick("Expand map") {
            onExpand()
            true
        }
    }
}

@Composable
internal fun PositionDot() {
    Canvas(Modifier.size(36.dp)) {
        drawCircle(WheelColors.Accent.copy(alpha = 0.25f))
        drawCircle(Color.White, 10.dp.toPx())
        drawCircle(WheelColors.Accent, 7.dp.toPx())
    }
}

@Composable
internal fun PositionArrow() {
    Canvas(Modifier.size(44.dp)) {
        if (ClusterStyle.isW206) {
            drawCarArrow()
            return@Canvas
        }
        if (ClusterStyle.isModern) {
            drawPositionDot()
            return@Canvas
        }
        val unit = size.width / 44f
        drawCircle(WheelColors.Accent.copy(alpha = 0.22f))
        val arrow = Path().apply {
            moveTo(22f * unit, 6f * unit)
            lineTo(35f * unit, 36f * unit)
            lineTo(22f * unit, 29f * unit)
            lineTo(9f * unit, 36f * unit)
            close()
        }
        drawPath(arrow, if (ClusterStyle.isW220) Color.White else WheelColors.Ink)
        drawPath(arrow, WheelColors.Background, style = Stroke(2f * unit, join = StrokeJoin.Round))
    }
}
