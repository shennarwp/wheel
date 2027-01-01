package com.shennarwp.wheel.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.createBitmap
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.maps.CameraUpdate
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Marker as MapMarker
import com.google.android.gms.maps.model.RoundCap
import com.google.android.gms.maps.model.StyleSpan
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.geo.CountryOutline
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.geo.ScreenBox
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.FuelOffer
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.PriceLevel
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.recording.LiveTrack
import com.shennarwp.wheel.core.recording.LiveZoom
import com.shennarwp.wheel.core.stats.Road
import com.shennarwp.wheel.core.stats.RoadMap
import com.shennarwp.wheel.core.stats.SpeedRun
import com.shennarwp.wheel.core.stats.StatsCalculator
import com.shennarwp.wheel.core.stats.Town
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val DARK_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#17191b"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#a9adac"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#0c0d0e"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#34383a"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#2c3032"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#3a3e40"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#1d2e38"}]}
]"""

private const val BLUE_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#06112a"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#aab8cc"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#06112a"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#2a3b57"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#2b4468"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#47699b"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#0d2e62"}]}
]"""

/** After the navigation screen of the W220. */
private const val SCREEN_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#2c3030"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#ffffff"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#1c2020"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#24502d"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#59636a"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#d3dfeb"}]},
{"featureType":"road","elementType":"labels.text.stroke","stylers":[{"color":"#1c2020"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#dda84a"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#7cc0ee"}]}
]"""

private const val LIGHT_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#f2efe7"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#55607a"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#fffbf5"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#cfefc2"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#c9c4b6"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#ffffff"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#fde7b0"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#a9dbfa"}]}
]"""

/** By day in the W212, after a screen that has switched to its bright colours. */
private const val SILVER_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#ccd3cf"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#2f3638"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#e6ebe8"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#b7c7b4"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#98a19d"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#f4f6f4"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#ffffff"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#9dbccb"}]}
]"""

private const val GREEN_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#23292a"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#aeb4b1"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#16191a"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#24392a"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#4a5355"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#3a4244"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#55605f"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#22394b"}]}
]"""

private const val BLACK_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#15191d"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#a5abb3"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#0b0d0f"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#16241c"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#3a4149"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#2a3138"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#3d4650"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#17324a"}]}
]"""

private val hiddenControls = MapUiSettings(
    compassEnabled = false,
    mapToolbarEnabled = false,
    myLocationButtonEnabled = false,
    zoomControlsEnabled = false,
)

/** Camera updates fail before the Maps SDK is ready, which can be later than the first composition. */
private suspend fun CameraPositionState.animateTo(context: Context, update: () -> CameraUpdate) {
    if (MapsInitializer.initialize(context) == ConnectionResult.SUCCESS) animate(update())
}

/** Runs [show] when a map opens. While the page around it is still settling, its animation can end on the way without a word, so the map jumps there afterwards. */
private suspend fun CameraPositionState.openWith(context: Context, update: () -> CameraUpdate, show: suspend () -> Unit) {
    try {
        show()
    } catch (_: CancellationException) {
        currentCoroutineContext().ensureActive()
    }
    if (cameraMoveStartedReason != CameraMoveStartedReason.GESTURE && MapsInitializer.initialize(context) == ConnectionResult.SUCCESS) move(update())
}

/** Only the W212 has two styles, of which the dark one is for the [isNight]. */
private fun mapStyle(isNight: Boolean = false): String = when (ClusterStyle.design) {
    ClusterDesign.W201, ClusterDesign.W204, ClusterDesign.R50 -> DARK_MAP_STYLE
    ClusterDesign.W206 -> BLUE_MAP_STYLE
    ClusterDesign.W212 -> if (isNight) DARK_MAP_STYLE else SILVER_MAP_STYLE
    ClusterDesign.W220 -> SCREEN_MAP_STYLE
    ClusterDesign.LIGHT_BLUE -> LIGHT_MAP_STYLE
    ClusterDesign.DARK_GREEN -> GREEN_MAP_STYLE
    ClusterDesign.ONE_UI_DARK -> BLACK_MAP_STYLE
}

/** The same with brighter roads, since the recording page is dimmed at night. Light maps stay clear enough. */
private fun nightMapStyle(): String = if (ClusterStyle.isLight) mapStyle() else mapStyle(isNight = true).removeSuffix("\n]") + """,
{"featureType":"road","elementType":"geometry","stylers":[{"lightness":25}]},
{"elementType":"labels.text.fill","stylers":[{"lightness":25}]}
]"""

/** The map for a picture, which cannot be zoomed: with the names of towns and clearer roads. */
internal fun detailedMapStyle(): String {
    val lightness = if (ClusterStyle.isLight || ClusterStyle.isW212) -15 else 15
    val details = """,
{"featureType":"administrative.locality","elementType":"labels","stylers":[{"visibility":"on"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"lightness":$lightness}]}
]"""
    return mapStyle().removeSuffix("\n]") + details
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
private fun DarkMap(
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
private fun RouteLines(segments: List<TrackSegment>, width: Float, color: Color? = null) {
    if (color == null && ClusterStyle.isW206) RouteLines(segments, width * 2.4f, Color(0x801E6FE0))
    if (color == null && ClusterStyle.isW220) RouteLines(segments, width * 1.6f, Color(0xFF14181A))
    segments.forEach { RouteLine(it.points, color ?: WheelColors.Route, width) }
}

@Composable
@GoogleMapComposable
private fun RouteLine(points: List<TrackPoint>, color: Color, width: Float, zIndex: Float = 0f) {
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

/** The stretches of a running recording. Only the one that still grows is sent to the map again for a new point. */
@Composable
@GoogleMapComposable
private fun LiveLines(track: LiveTrack, width: Float) {
    // The outline is opaque, so that it does not show where stretches overlap, and lies below all of them.
    val outline = when {
        ClusterStyle.isW206 -> Color(0xFF124085) to 2.4f
        ClusterStyle.isW220 -> Color(0xFF14181A) to 1.6f
        else -> null
    }
    track.segments.forEachIndexed { segment, stretches ->
        stretches.forEachIndexed { index, points ->
            key(segment, index) {
                if (outline != null) RouteLine(points, outline.first, width * outline.second)
                RouteLine(points, WheelColors.Route, width, zIndex = 1f)
            }
        }
    }
}

@Composable
@GoogleMapComposable
private fun StartMarker(position: LatLng, onClick: (() -> Unit)? = null) {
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

/** The ranges of speed that colour a route: their [thresholdsKmh], and the runs in each of its segments. */
class RouteSpeeds(segments: List<TrackSegment>, val thresholdsKmh: List<Double>) {
    val runs: List<List<SpeedRun>> = segments.map { StatsCalculator.speedRuns(it, thresholdsKmh) }
    val isKnown: Boolean = runs.any { it.isNotEmpty() }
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
private fun SpeedLines(segments: List<TrackSegment>, speeds: RouteSpeeds, width: Float) {
    // An outline, so that every colour stands out from every map.
    RouteLines(segments, width * 1.6f, Color(0xFF14181A))
    segments.zip(speeds.runs).forEach { (segment, runs) ->
        if (runs.isEmpty()) {
            RouteLines(listOf(segment), width, WheelColors.Muted)
        } else {
            Polyline(
                points = remember(segment) { segment.points.map { LatLng(it.lat, it.lng) } },
                spans = remember(runs) {
                    runs.map { StyleSpan(speedColor(it.range, speeds.thresholdsKmh.size + 1).toArgb(), it.steps.toDouble()) }
                },
                width = width,
                jointType = JointType.ROUND,
                startCap = RoundCap(),
                endCap = RoundCap(),
            )
        }
    }
}

/** What the colours of [SpeedLines] mean: a bar for every range, with the speed it starts at. */
@Composable
internal fun SpeedLegend(thresholdsKmh: List<Double>, modifier: Modifier = Modifier) {
    val starts = listOf(0.0) + thresholdsKmh
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WheelColors.Panel.copy(alpha = 0.92f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = "Colors from slow in red to fast in blue, in km/h" },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            starts.forEachIndexed { index, start ->
                Column {
                    Box(Modifier.size(30.dp, 5.dp).background(speedColor(index, starts.size), RoundedCornerShape(2.dp)))
                    Text(start.roundToInt().toString(), style = WheelType.Caption, color = WheelColors.Ink, maxLines = 1)
                }
            }
            Text("km/h", Modifier.align(Alignment.Bottom), style = WheelType.Caption, color = WheelColors.Muted, maxLines = 1)
        }
    }
}

/** A tap on a marker does the same as one on the map, or else shows the title of the marker. */
private fun markerClick(onClick: (() -> Unit)?): (MapMarker) -> Boolean = {
    onClick?.invoke()
    onClick != null
}

/**
 * The whole route of a saved trip. [replayPosition] adds the replay marker, which moves without redrawing the rest. With [kept], the rest of the route is grey.
 * With [keysModifier], there are keys to zoom and to show the whole route again. A pin with [fastestLabel] marks [fastest].
 * With [speeds], a key colours the route by them, as long as [showSpeeds] is on. [weather] is in the order of the route.
 * While the replay [isPlaying], a map that shows only a part of the route follows the marker, until it is dragged away from it. Without a value, it never does.
 * With a [chaseView], a key tilts the map and lets it drive along behind the marker.
 * A route that [drawsIn] draws itself once, and then does [onDrawn]. Names without room are hidden until the map is closer.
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
    LaunchedEffect(bounds, LocalMapSpace.current?.free) {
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
    val covered = LocalMapSpace.current?.free ?: padding
    val labels = routeLabels(start.takeIf { startLabel != null }, startLabel.orEmpty(), end.takeIf { endLabel != null }, endLabel.orEmpty(), fastest, fastestLabel, bounds)
    val places = rememberLabelPlaces(camera, labels.map { it.label }, takenByMarkers(start, end, weather)) {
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
        val mapModifier = Modifier.matchParentSize().onSizeChanged { mapSize = it }.freeHeight(mapHeight, padding)
        DarkMap(camera, mapModifier.then(if (isPlaying != null) follower.touches else Modifier), padding, onClick, onLoaded = { isLoaded = true }) {
            if (kept != null) RouteLines(segments, width = 8f, WheelColors.Muted)
            if (!isDrawn) {
                GrowingLines(segments) { drawn.floatValue }
            } else if (showSpeeds && speeds != null) {
                SpeedLines(segments, speeds, width = 12f)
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
            if (isDrawn) labels.forEachIndexed { index, label ->
                val place = places.getOrNull(index) ?: return@forEachIndexed
                key(label.kind) { if (label.kind == LabelKind.Fastest) FastestMarker(label, isBelow = place == 1, onClick) else PlaceLabel(label, place, onClick) }
            }
            weather.forEachIndexed { index, it -> key(index) { WeatherMarker(it, below = isWeatherBelow(index, weather), onClick) } }
            ReplayMarker(replayPosition, onClick, heading = if (chase.isOn) ({ chase.heading }) else null)
        }
        if (speeds != null) {
            // The expanded map can reach under the status bar and a camera hole.
            val edges = if (keysModifier == null) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            Box(Modifier.matchParentSize().padding(padding).then(edges).padding(horizontal = if (keysModifier == null) 8.dp else 16.dp, vertical = 8.dp)) {
                // Below the title, if that is over the map.
                val top = if (LocalMapSpace.current == null) 0.dp else 88.dp
                if (showSpeeds) SpeedLegend(speeds.thresholdsKmh, Modifier.align(Alignment.TopStart).padding(top = top))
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

/** Turns a tilted map back to north, seen from right above. */
private suspend fun CameraPositionState.flatten(context: Context, middle: LatLng) =
    animateTo(context) { CameraUpdateFactory.newCameraPosition(CameraPosition(middle, position.zoom, 0f, 0f)) }

/** Tells how much [height] in dp the panels over a map leave of it. */
@Composable
private fun Modifier.freeHeight(height: MutableFloatState, padding: PaddingValues): Modifier {
    val density = LocalDensity.current
    val covered = (LocalMapSpace.current?.free ?: padding).let { it.calculateTopPadding() + it.calculateBottomPadding() }
    var whole by remember { mutableStateOf(0.dp) }
    LaunchedEffect(whole, covered) { height.floatValue = (whole - covered).value.coerceAtLeast(0f) }
    return onSizeChanged { whole = with(density) { it.height.toDp() } }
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

/** Weather above its point, or [below] it. */
@Composable
@GoogleMapComposable
private fun WeatherMarker(weather: MapWeather, below: Boolean, onClick: (() -> Unit)?) {
    MarkerComposable(
        weather,
        below,
        state = rememberUpdatedMarkerState(weather.position),
        anchor = Offset(0.5f, if (below) 0f else 1f),
        title = weather.description,
        onClick = markerClick(onClick),
        zIndex = 0.25f,
    ) {
        // Clear of the dot on the route.
        Row(
            Modifier
                .padding(top = if (below) 14.dp else 0.dp, bottom = if (below) 0.dp else 14.dp)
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

/** The colour of the maximum on the trip's dial. */
internal fun speedPinColor(): Color = when (ClusterStyle.design) {
    ClusterDesign.W201, ClusterDesign.W204, ClusterDesign.W212, ClusterDesign.W220 -> WheelColors.Accent
    ClusterDesign.W206 -> WheelColors.Green
    ClusterDesign.R50, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> ModernColors.Second
}

/** A pin that carries a speed, above its point or [isBelow] it. The picture of a trip draws the same one. */
@Composable
private fun SpeedPin(text: String, isBelow: Boolean) {
    val color = speedPinColor()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (isBelow) PinTip(color, Modifier.rotate(180f))
        Box(
            Modifier
                .background(WheelColors.Panel, CircleShape)
                .border(2.dp, color, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(text, style = mapTextStyle(), color = WheelColors.Ink, maxLines = 1)
        }
        if (!isBelow) PinTip(color)
    }
}

@Composable
private fun PinTip(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(12.dp, 9.dp)) {
    val tip = Path().apply {
        lineTo(size.width, 0f)
        lineTo(size.width / 2f, size.height)
        close()
    }
    drawPath(tip, color)
}

@Composable
private fun mapTextStyle() = WheelType.Lamp.copy(fontWeight = FontWeight.Bold)

private enum class LabelKind { Fastest, Start, End }

/** A name or a speed on the map of a trip. A name can be at its [spots]. */
private class RouteLabel(val kind: LabelKind, val text: String, val label: MapLabel, val spots: List<LabelSpot> = emptyList())

/** The empty space around a name on a map, which keeps it clear of its point. */
private val NameMargin = DpSize(14.dp, 12.dp)

/** The labels of a route, the most important one first. The names are in the title of the trip as well. */
@Composable
private fun routeLabels(start: LatLng?, startText: String, end: LatLng?, endText: String, fastest: LatLng?, fastestText: String, bounds: LatLngBounds): List<RouteLabel> {
    val measurer = rememberTextMeasurer()
    val style = mapTextStyle()
    val density = LocalDensity.current
    return remember(start, startText, end, endText, fastest, fastestText, bounds, style, density) {
        with(density) {
            // Two names side by side would read as one.
            val gap = 4.dp.toPx()
            fun name(kind: LabelKind, text: String, at: LatLng): RouteLabel {
                val spots = LabelSpot.order(isOnRightHalf = at.longitude > bounds.center.longitude)
                val size = measurer.measure(text, style, maxLines = 1).size.toSize()
                return RouteLabel(kind, text, MapLabel(at, spots.map { spot -> anchoredBox(size, spot.anchor, NameMargin.toSize()).let { it.copy(left = it.left - gap, right = it.right + gap) } }), spots)
            }
            listOfNotNull(
                fastest?.let {
                    val text = measurer.measure(fastestText, style, maxLines = 1).size
                    val size = Size(text.width + 20.dp.toPx(), text.height + 8.dp.toPx())
                    // The tip is between the speed and its point.
                    val above = anchoredBox(size, Offset(0.5f, 1f), Size(0f, 9.dp.toPx()))
                    val below = anchoredBox(size, Offset(0.5f, 0f), Size(0f, 9.dp.toPx()))
                    RouteLabel(LabelKind.Fastest, fastestText, MapLabel(it, listOf(above, below)))
                },
                start?.let { name(LabelKind.Start, startText, it) },
                end?.let { name(LabelKind.End, endText, it) },
            )
        }
    }
}

/** What the ends of a route and the [weather] along it cover. */
@Composable
private fun takenByMarkers(start: LatLng, end: LatLng, weather: List<MapWeather>): List<MapLabel> {
    val measurer = rememberTextMeasurer()
    val style = mapTextStyle()
    val density = LocalDensity.current
    val hasPin = ClusterStyle.isModern && !ClusterStyle.isOneUi
    return remember(start, end, weather, style, density, hasPin) {
        with(density) {
            val dot = anchoredBox(Size(18.dp.toPx(), 18.dp.toPx()), Offset(0.5f, 0.5f))
            val pin = anchoredBox(Size(26.dp.toPx(), 34.dp.toPx()), Offset(0.5f, 1f))
            listOf(MapLabel(start, listOf(dot)), MapLabel(end, listOf(if (hasPin) pin else dot))) + weather.mapIndexed { index, it ->
                val text = measurer.measure(it.temperature, style, maxLines = 1).size
                val size = Size(text.width + 45.dp.toPx(), maxOf(text.height.toFloat(), 22.dp.toPx()) + 8.dp.toPx())
                MapLabel(it.position, listOf(anchoredBox(size, Offset(0.5f, if (isWeatherBelow(index, weather)) 0f else 1f), Size(0f, 14.dp.toPx()))))
            }
        }
    }
}

/** The last one is below its point, since a round trip ends where it started. */
private fun isWeatherBelow(index: Int, weather: List<MapWeather>) = index > 0 && index == weather.lastIndex

/** The part of a route that is [drawn] so far. Only these lines are made again while it grows. */
@Composable
@GoogleMapComposable
private fun GrowingLines(segments: List<TrackSegment>, drawn: () -> Float) {
    val route = remember(segments) { GrowingRoute(segments) }
    RouteLines(route.upTo(drawn()), width = 12f)
}

@Composable
@GoogleMapComposable
private fun FastestMarker(label: RouteLabel, isBelow: Boolean, onClick: (() -> Unit)?) {
    MarkerComposable(
        label.text,
        isBelow,
        state = rememberUpdatedMarkerState(label.label.position),
        anchor = Offset(0.5f, if (isBelow) 0f else 1f),
        title = "Maximum speed",
        onClick = markerClick(onClick),
        zIndex = 0.5f,
    ) {
        SpeedPin(label.text, isBelow)
    }
}

/** A street name beside its point, at one of its spots. */
@Composable
@GoogleMapComposable
private fun PlaceLabel(label: RouteLabel, place: Int, onClick: (() -> Unit)?) {
    val text = label.text
    MarkerComposable(
        text,
        state = rememberUpdatedMarkerState(label.label.position),
        anchor = label.spots[place].anchor,
        onClick = markerClick(onClick),
    ) {
        Box(Modifier.padding(NameMargin.width, NameMargin.height)) {
            val style = mapTextStyle()
            if (ClusterStyle.isModern || ClusterStyle.isW220) {
                val halo = with(LocalDensity.current) { Stroke(4.dp.toPx(), join = StrokeJoin.Round) }
                Text(text, Modifier.clearAndSetSemantics {}, style = style.copy(drawStyle = halo), color = WheelColors.Tile, maxLines = 1)
            }
            Text(text, style = style, color = WheelColors.Ink, maxLines = 1)
        }
    }
}

/**
 * Many routes at once, such as those of a year. The map opens on the [focus], or on all routes without one.
 * With [keysModifier], there are keys to zoom and to show all routes.
 */
@Composable
fun RoutesMap(
    routes: List<List<TrackSegment>>,
    modifier: Modifier = Modifier,
    focus: List<TrackPoint> = emptyList(),
    onClick: (() -> Unit)? = null,
    keysModifier: Modifier? = null,
) {
    val points = remember(routes) { routes.flatten().flatMap { it.points } }
    if (points.isEmpty()) {
        Box(modifier.background(WheelColors.Tile), contentAlignment = Alignment.Center) { Caption("No GPS tracks") }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all = remember(points) { boundsOf(points) }
    val opening = remember(points, focus) { if (focus.isEmpty()) all else boundsOf(focus) }
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(opening.center, 8f) }
    suspend fun show(bounds: LatLngBounds) = camera.animateTo(context) { CameraUpdateFactory.newLatLngBounds(bounds, 60) }
    LaunchedEffect(opening, LocalMapSpace.current?.free) {
        if (camera.cameraMoveStartedReason != CameraMoveStartedReason.GESTURE) camera.openWith(context, { CameraUpdateFactory.newLatLngBounds(opening, 60) }) { show(opening) }
    }
    Box(modifier.then(expandable("Map of the year", onClick))) {
        DarkMap(camera, Modifier.matchParentSize(), onClick = onClick) {
            routes.forEach { RouteLines(it, width = 6f) }
        }
        if (keysModifier != null) {
            MapKeys(
                camera,
                WheelIcons.Map,
                "Show all routes",
                onCentre = { scope.launch { show(all) } },
                keysModifier.align(Alignment.BottomEnd),
            )
        }
    }
}

private val RoadWidths = listOf(5f, 7f, 10f, 14f)
private const val NEW_ROAD_WIDTH = 9f

/** Roads are the brighter the more often they were driven. The colours are opaque, so that no overlap shows. */
@Composable
private fun roadColor(level: Int): Color = lerp(WheelColors.Tile, WheelColors.Route, listOf(0.55f, 0.75f, 1f, 1f)[level])

/**
 * The [roads] of many trips, with the [newRoads] in another colour. The map opens on the [focus], or on all roads without one, and stays there while more
 * roads come in, unless it was moved. With [keysModifier], there are keys to zoom and to show all roads.
 */
@Composable
fun RoadsMap(
    roads: List<Road>,
    focus: List<TrackPoint>,
    modifier: Modifier = Modifier,
    newRoads: List<List<GeoPoint>> = emptyList(),
    onClick: (() -> Unit)? = null,
    keysModifier: Modifier? = null,
) {
    if (roads.isEmpty()) {
        Box(modifier.background(WheelColors.Tile), contentAlignment = Alignment.Center) { Caption("No GPS tracks") }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all = remember(roads) {
        LatLngBounds.builder().apply { roads.forEach { road -> road.points.forEach { include(LatLng(it.lat, it.lng)) } } }.build()
    }
    val opening = remember(roads, focus) { if (focus.isEmpty()) all else boundsOf(focus) }
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(opening.center, 8f) }
    var wasMoved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(camera.isMoving) {
        if (camera.isMoving && camera.cameraMoveStartedReason != CameraMoveStartedReason.DEVELOPER_ANIMATION) wasMoved = true
    }
    suspend fun show(bounds: LatLngBounds) = camera.animateTo(context) { CameraUpdateFactory.newLatLngBounds(bounds, 60) }
    LaunchedEffect(opening, LocalMapSpace.current?.free) { if (!wasMoved) camera.openWith(context, { CameraUpdateFactory.newLatLngBounds(opening, 60) }) { show(opening) } }
    Box(modifier.then(expandable("Map of all roads", onClick))) {
        DarkMap(camera, Modifier.matchParentSize(), onClick = onClick) {
            roads.forEach { road ->
                key(road) {
                    Polyline(
                        points = remember { road.points.map { LatLng(it.lat, it.lng) } },
                        color = roadColor(road.level),
                        width = RoadWidths[road.level],
                        jointType = JointType.ROUND,
                        startCap = RoundCap(),
                        endCap = RoundCap(),
                        zIndex = road.level.toFloat(),
                    )
                }
            }
            newRoads.forEach { road ->
                key(road) {
                    Polyline(
                        points = remember { road.map { LatLng(it.lat, it.lng) } },
                        color = WheelColors.NewRoute,
                        width = NEW_ROAD_WIDTH,
                        jointType = JointType.ROUND,
                        startCap = RoundCap(),
                        endCap = RoundCap(),
                        zIndex = RoadWidths.size.toFloat(),
                    )
                }
            }
        }
        if (keysModifier != null) {
            MapKeys(
                camera,
                WheelIcons.Map,
                "Show all roads",
                onCentre = {
                    wasMoved = true
                    scope.launch { show(all) }
                },
                keysModifier.align(Alignment.BottomEnd),
            )
        }
    }
}

/** All towns, and the mainland of each country. */
private fun allVisited(countries: List<CountryOutline>, towns: List<Town>): List<GeoPoint> =
    countries.flatMap { it.areas.first().border } + towns.map { it.point }

/** What a map of visited places opens on. If they are on several continents, these are the ones around the town with the most trips. */
internal fun visitedFocus(countries: List<CountryOutline>, towns: List<Town>): List<GeoPoint> {
    val all = allVisited(countries, towns)
    val home = towns.firstOrNull()?.point ?: return all
    if (all.maxOf { it.lng } - all.minOf { it.lng } < 60.0) return all
    return all.filter { Geodesic.distanceMeters(home, it) < 2_500_000.0 }
}

/**
 * The visited [countries] in colour, with a dot on each of the [towns]. A tap on a dot is told to [onSelect], and the [selected] one stands out.
 * With [keysModifier], there are keys to zoom and to show everything.
 */
@Composable
internal fun VisitedMap(
    countries: List<CountryOutline>,
    towns: List<Town>,
    modifier: Modifier = Modifier,
    selected: Town? = null,
    onSelect: (Town?) -> Unit = {},
    onClick: (() -> Unit)? = null,
    keysModifier: Modifier? = null,
) {
    val focus = remember(countries, towns) { visitedFocus(countries, towns) }
    if (focus.isEmpty()) {
        Box(modifier.background(WheelColors.Tile), contentAlignment = Alignment.Center) { Caption("No places yet") }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun bounds(points: List<GeoPoint>) = LatLngBounds.builder().apply { points.forEach { include(LatLng(it.lat, it.lng)) } }.build()
    val opening = remember(focus) { bounds(focus) }
    val all = remember(countries, towns) { bounds(allVisited(countries, towns)) }
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(opening.center, 4f) }
    LaunchedEffect(opening, LocalMapSpace.current?.free) {
        fun update() = CameraUpdateFactory.newLatLngBounds(opening, 40)
        if (camera.cameraMoveStartedReason != CameraMoveStartedReason.GESTURE) camera.openWith(context, { update() }) { camera.animateTo(context) { update() } }
    }
    Box(modifier.then(expandable("Map of visited places", onClick))) {
        DarkMap(camera, Modifier.matchParentSize(), onClick = onClick) {
            val fill = WheelColors.Route.copy(alpha = 0.3f)
            countries.forEach { country ->
                country.areas.forEach { area ->
                    key(area) {
                        Polygon(
                            points = remember { area.border.map { LatLng(it.lat, it.lng) } },
                            holes = remember { area.holes.map { hole -> hole.map { LatLng(it.lat, it.lng) } } },
                            fillColor = fill,
                            strokeColor = WheelColors.Route,
                            strokeWidth = 3f,
                        )
                    }
                }
            }
            val density = LocalDensity.current.density
            val dot = rememberTownDot(5f * density, WheelColors.Ink)
            val chosenDot = rememberTownDot(8f * density, WheelColors.NewRoute)
            towns.forEach { town ->
                key(town) {
                    Marker(
                        state = rememberUpdatedMarkerState(LatLng(town.point.lat, town.point.lng)),
                        contentDescription = town.name,
                        anchor = Offset(0.5f, 0.5f),
                        icon = if (town == selected) chosenDot else dot,
                        zIndex = if (town == selected) 1f else 0f,
                        onClick = {
                            if (onClick != null) onClick() else onSelect(town)
                            true
                        },
                    )
                }
            }
        }
        if (keysModifier != null) {
            MapKeys(
                camera,
                WheelIcons.Map,
                "Show all places",
                onCentre = { scope.launch { camera.animateTo(context) { CameraUpdateFactory.newLatLngBounds(all, 40) } } },
                keysModifier.align(Alignment.BottomEnd),
            )
        }
    }
}

/** One picture for the dots of all towns, since each composable on a map has a picture of its own. The space around it is easier to tap. */
@Composable
private fun rememberTownDot(radius: Float, color: Color): BitmapDescriptor {
    val edge = WheelColors.Background
    return remember(radius, color, edge) {
        val side = (radius * 4).roundToInt()
        val bitmap = createBitmap(side, side)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        AndroidCanvas(bitmap).apply {
            drawCircle(side / 2f, side / 2f, radius, paint.apply { this.color = edge.toArgb() })
            drawCircle(side / 2f, side / 2f, radius * 0.72f, paint.apply { this.color = color.toArgb() })
        }
        BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}

/** What the roads in another colour on [RoadsMap] mean. */
@Composable
internal fun NewRoadsLegend(modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.size(28.dp, (NEW_ROAD_WIDTH / 2f).dp).background(WheelColors.NewRoute, CircleShape))
        Caption("New in the last 30 days")
    }
}

/** What the lines of [RoadsMap] mean: one for every level, with the number of trips it starts at. */
@Composable
internal fun RoadsLegend(modifier: Modifier = Modifier) {
    val levels = RoadMap.LEVELS
    Column(modifier.clearAndSetSemantics { contentDescription = "Bolder roads were driven more often" }) {
        Caption("Trips")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            levels.forEachIndexed { level, trips ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(28.dp, 10.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(28.dp, (RoadWidths[level] / 2f).dp).background(roadColor(level), CircleShape))
                    }
                    val isLast = level == levels.lastIndex
                    Text(if (isLast) "$trips+" else trips.toString(), style = WheelType.Caption, color = WheelColors.Ink, maxLines = 1)
                }
            }
        }
    }
}

private fun boundsOf(points: List<TrackPoint>): LatLngBounds =
    LatLngBounds.builder().apply { points.forEach { include(LatLng(it.lat, it.lng)) } }.build()

/** The map takes the touches itself. This is for TalkBack. */
private fun expandable(description: String, onExpand: (() -> Unit)?): Modifier = if (onExpand == null) {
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

/** A map to move under a pin in its middle. The circle around the pin is what belongs to the place. */
@Composable
fun PlaceMap(camera: CameraPositionState, radiusMeters: Int, onCentre: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.semantics { contentDescription = "Map. Move it until the pin is on the place." }) {
        DarkMap(camera, Modifier.matchParentSize()) {
            Circle(
                center = camera.position.target,
                radius = radiusMeters.toDouble(),
                fillColor = WheelColors.Accent.copy(alpha = 0.2f),
                strokeColor = WheelColors.Accent,
                strokeWidth = 4f,
            )
        }
        Box(Modifier.matchParentSize().padding(LocalMapSpace.current?.free ?: PaddingValues()), Alignment.Center) {
            Canvas(Modifier.size(1.dp)) { drawPin(center, 1.3f) }
        }
        MapKeys(
            camera,
            WheelIcons.Gps,
            "Centre on my position",
            onCentre,
            Modifier.padding(end = 16.dp, bottom = 16.dp).align(Alignment.BottomEnd),
        )
    }
}

/** The parked [car] and the [position] of the user, if it is known. A key shows both again. */
@Composable
internal fun ParkedMap(car: GeoPoint, position: GeoPoint?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val parked = LatLng(car.lat, car.lng)
    val here = position?.let { LatLng(it.lat, it.lng) }
    val camera = rememberCameraPositionState { this.position = CameraPosition.fromLatLngZoom(parked, 17f) }
    var wasMoved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(camera.isMoving) {
        if (camera.isMoving && camera.cameraMoveStartedReason != CameraMoveStartedReason.DEVELOPER_ANIMATION) wasMoved = true
    }
    suspend fun showBoth() = camera.animateTo(context) {
        // Around two points close to each other, the map would show little more than a lawn.
        if (position == null || Geodesic.distanceMeters(car, position) < 60.0) {
            CameraUpdateFactory.newLatLngZoom(parked, 18f)
        } else {
            CameraUpdateFactory.newLatLngBounds(LatLngBounds.builder().include(parked).include(here!!).build(), 150)
        }
    }
    LaunchedEffect(position != null) { if (position != null && !wasMoved) showBoth() }
    Box(modifier.semantics { contentDescription = "Map of the parked car" }) {
        DarkMap(camera, Modifier.matchParentSize()) {
            if (here != null) {
                MarkerComposable(state = rememberUpdatedMarkerState(here), anchor = Offset(0.5f, 0.5f), title = "Your position") { PositionDot() }
            }
            MarkerComposable(state = rememberUpdatedMarkerState(parked), anchor = Offset(0.5f, 1f), title = "Parked car", zIndex = 1f) { ParkingPin() }
        }
        MapKeys(
            camera,
            WheelIcons.Gps,
            "Show the car and my position",
            onCentre = { scope.launch { showBoth() } },
            Modifier.padding(end = 16.dp, bottom = 16.dp).align(Alignment.BottomEnd),
        )
    }
}

/** The prices around the [centre]. The [position] of the user can be somewhere else. A key shows the whole area again. */
@Composable
internal fun FuelMap(centre: GeoPoint, position: GeoPoint?, radiusKm: Int, offers: List<FuelOffer>, onOpen: (FuelOffer) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val area = remember(centre, radiusKm) {
        val north = radiusKm / 111.2
        val east = north / cos(Math.toRadians(centre.lat))
        LatLngBounds(LatLng(centre.lat - north, centre.lng - east), LatLng(centre.lat + north, centre.lng + east))
    }
    val camera = rememberCameraPositionState { this.position = CameraPosition.fromLatLngZoom(LatLng(centre.lat, centre.lng), 11f) }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    suspend fun showArea() = camera.animateTo(context) { CameraUpdateFactory.newLatLngBounds(area, 0) }
    LaunchedEffect(area) {
        // After a rotation, the map stays where it was.
        if (shown == area.toString()) return@LaunchedEffect
        camera.openWith(context, { CameraUpdateFactory.newLatLngBounds(area, 0) }) { showArea() }
        shown = area.toString()
    }
    Box(modifier.semantics { contentDescription = "Map of the fuel prices" }) {
        DarkMap(camera, Modifier.matchParentSize()) {
            if (position != null) {
                MarkerComposable(
                    state = rememberUpdatedMarkerState(LatLng(position.lat, position.lng)),
                    anchor = Offset(0.5f, 0.5f),
                    title = "Your position",
                ) { PositionDot() }
            }
            offers.forEach { offer ->
                key(offer.station.id) {
                    val point = offer.station.point
                    MarkerComposable(
                        offer,
                        state = rememberUpdatedMarkerState(LatLng(point.lat, point.lng)),
                        anchor = Offset(0.5f, 1f),
                        // Where they overlap, the best one is on top.
                        zIndex = when (offer.level) {
                            PriceLevel.LOWEST -> 4f
                            PriceLevel.NORMAL -> 3f
                            PriceLevel.HIGH -> 2f
                            null -> 1f
                        },
                        onClick = {
                            onOpen(offer)
                            true
                        },
                    ) { PricePin(offer) }
                }
            }
        }
        MapKeys(
            camera,
            WheelIcons.Gps,
            "Show the whole area",
            onCentre = { scope.launch { showArea() } },
            Modifier.padding(end = 16.dp, bottom = 16.dp).align(Alignment.BottomEnd),
        )
    }
}

/** A pin with the brand and the price. Its edge is green for the lowest price, and grey if the station is closed. */
@Composable
private fun PricePin(offer: FuelOffer) {
    if (ClusterStyle.isOneUi) {
        PricePill(offer)
        return
    }
    val color = when (offer.level) {
        PriceLevel.LOWEST -> WheelColors.Green
        PriceLevel.NORMAL -> WheelColors.WellBorder
        PriceLevel.HIGH -> WheelColors.Warning
        null -> WheelColors.Divider
    }
    val isClosed = offer.level == null
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.background(WheelColors.Panel, PinShape).border(2.dp, color, PinShape).padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val name = offer.station.name
            if (name.isNotEmpty()) {
                Text(name, Modifier.widthIn(max = 72.dp), style = WheelType.Lamp, color = WheelColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                String.format(Locale.ROOT, "%.3f", offer.price.perLiter),
                style = WheelType.Lamp.copy(fontWeight = FontWeight.Bold, textDecoration = if (isClosed) TextDecoration.LineThrough else null),
                color = if (isClosed) WheelColors.Muted else WheelColors.Ink,
                maxLines = 1,
            )
        }
        PinTip(color)
    }
}

private val PinShape = RoundedCornerShape(10.dp)

/** The price alone, in blue where it is the lowest. */
@Composable
private fun PricePill(offer: FuelOffer) {
    val isLowest = offer.level == PriceLevel.LOWEST
    val face = if (isLowest) ModernColors.Filled else OneUiColors.Floating
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            String.format(Locale.ROOT, "%.3f", offer.price.perLiter),
            Modifier.background(face, CircleShape).border(1.dp, if (isLowest) face else WheelColors.WellBorder, CircleShape).padding(horizontal = 11.dp, vertical = 5.dp),
            style = WheelType.Caption.copy(fontWeight = FontWeight.Bold, textDecoration = if (offer.level == null) TextDecoration.LineThrough else null),
            color = if (offer.level == null) WheelColors.Muted else Color.White,
            maxLines = 1,
        )
        PinTip(if (isLowest) face else WheelColors.WellBorder)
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

fun placeCamera(point: GeoPoint): CameraPosition = CameraPosition.fromLatLngZoom(LatLng(point.lat, point.lng), 17f)

/**
 * The route so far. The camera follows the car until the map is dragged; the centre key resumes following. A tilted map turns with the car.
 * With a [bar], the keys are side by side below it instead of on the map. A small window has no room for them, so it has none without [hasKeys].
 */
@Composable
fun LiveMap(
    track: LiveTrack,
    modifier: Modifier = Modifier,
    keysModifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(),
    hasKeys: Boolean = true,
    bar: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    var following by rememberSaveable { mutableStateOf(true) }
    val first = track.first?.let { LatLng(it.lat, it.lng) }
    val position = track.latest?.let { LatLng(it.lat, it.lng) }

    if (first == null || position == null) {
        Column(modifier) {
            Box(Modifier.weight(1f).fillMaxWidth().background(WheelColors.Tile), contentAlignment = Alignment.Center) { Caption("Waiting for GPS") }
            bar?.invoke()
        }
        return
    }

    val isTilted = MapTilt.isOn(context)
    val camera = rememberCameraPositionState { this.position = CameraPosition.fromLatLngZoom(position, 15f) }
    val chase = remember(camera) { ChaseCamera(camera) }
    val car = remember { LiveCar(track, position) }
    LaunchedEffect(track, isTilted) { car.drive(track, position, glides = isTilted) }
    val mapHeight = remember { mutableFloatStateOf(0f) }
    // From higher up, a small window shows as much of the road.
    LaunchedEffect(chase) { chase.run(context, { mapHeight.floatValue }) { if (hasKeys) car.view else car.view.copy(zoom = car.view.zoom - 0.8f) } }
    LaunchedEffect(isTilted, following) { if (isTilted && following) chase.start() else chase.stop() }
    LaunchedEffect(camera.isMoving) {
        if (camera.isMoving && camera.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE) following = false
    }
    LaunchedEffect(position, following, isTilted) {
        if (following && !isTilted) camera.flatten(context, position)
    }
    val touches = Modifier.mapTouches(chase, { chase.isTouched = it }) { following = false }
    val onTilt = { isOn: Boolean ->
        MapTilt.choose(context, isOn)
        following = true
    }

    val onTap = LocalMapSpace.current?.onTap

    val map = @Composable { mapModifier: Modifier ->
        DarkMap(camera, mapModifier.freeHeight(mapHeight, padding).then(touches), padding) {
            LiveLines(if (isTilted) car.passed else track, width = 16f)
            if (isTilted) NewestLine(car, width = 16f)
            StartMarker(first, onTap)
            // Only the marker is drawn again for each step of the car.
            if (isTilted) CarMarker({ car.position }, onTap) { chase.heading.takeIf { chase.isOn } ?: car.heading } else CarMarker({ position }, onTap) { track.bearingDegrees ?: 0f }
        }
    }
    if (bar != null) {
        Column(modifier) {
            map(Modifier.weight(1f).fillMaxWidth().clip(FrameScreenShape))
            bar()
            MapKeyRow(camera, onCentre = { following = true }, chase, onTilt)
        }
        return
    }
    Box(modifier) {
        map(Modifier.matchParentSize())
        if (hasKeys) MapKeys(
            camera,
            WheelIcons.Gps,
            "Centre on my position",
            onCentre = { following = true },
            keysModifier.align(Alignment.BottomEnd),
            chase = chase,
            onTilt = onTilt,
        )
    }
}

/** The car on a tilted map. It glides from one point of the [passed] track to the next, since a jump every second would shake the map. */
private class LiveCar(track: LiveTrack, start: LatLng) {
    private var newest = track

    /** The track without the piece that the car drives on now. */
    var passed by mutableStateOf(track)
        private set
    var position by mutableStateOf(start)
        private set
    var heading by mutableFloatStateOf(track.bearingDegrees ?: 0f)
        private set
    private val liveZoom = LiveZoom()
    private var zoom by mutableFloatStateOf(LiveZoom.zoomAt((track.latest?.speedMetersPerSecond ?: 0f) * 3.6))

    val view get() = ChaseView(position, heading, zoom, turnSeconds = 0.5f, zoomSeconds = 1.2f)

    suspend fun drive(track: LiveTrack, to: LatLng, glides: Boolean) {
        val before = newest
        newest = track
        val point = track.latest ?: return
        val from = position
        val meters = Geodesic.distanceMeters(from.latitude, from.longitude, to.latitude, to.longitude)
        // The direction of a car that stands is noise.
        val speed = point.speedMetersPerSecond ?: 0f
        zoom = liveZoom.update(speed * 3.6, point.timestampMs)
        if (speed >= 1.4f) {
            val course = point.bearingDegrees
            if (course != null) heading = course else if (meters >= 5.0) heading = Geodesic.bearingDegrees(GeoPoint(from.latitude, from.longitude), point.geoPoint)
        }
        val millis = point.timestampMs - (before.latest?.timestampMs ?: point.timestampMs)
        if (glides && millis > 0 && meters < 300.0 && before.segments.size == track.segments.size) {
            passed = before
            animate(0f, 1f, animationSpec = tween(millis.coerceAtMost(1_500L).toInt(), easing = LinearEasing)) { part, _ -> position = between(from, to, part) }
        }
        position = to
        passed = track
    }
}

/** The piece of the track between its last point and the car. */
@Composable
@GoogleMapComposable
private fun NewestLine(car: LiveCar, width: Float) {
    val from = car.passed.latest ?: return
    val to = car.position
    Polyline(
        points = listOf(LatLng(from.lat, from.lng), to),
        color = WheelColors.Route,
        width = width,
        startCap = RoundCap(),
        endCap = RoundCap(),
        zIndex = 1f,
    )
}

@Composable
@GoogleMapComposable
private fun CarMarker(position: () -> LatLng, onClick: (() -> Unit)?, heading: () -> Float) {
    MarkerComposable(
        state = rememberUpdatedMarkerState(position()),
        anchor = Offset(0.5f, 0.5f),
        rotation = heading(),
        flat = true,
        title = "Your position",
        onClick = markerClick(onClick),
        zIndex = 1f,
    ) {
        PositionArrow()
    }
}

@Composable
private fun MapKeyRow(camera: CameraPositionState, onCentre: () -> Unit, chase: ChaseCamera, onTilt: (Boolean) -> Unit) {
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
private fun MapKeys(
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

@Composable
private fun PositionArrow() {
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
