package com.shennarwp.wheel.ui.components

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.geo.CountryOutline
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.stats.Road
import com.shennarwp.wheel.core.stats.RoadMap
import com.shennarwp.wheel.core.stats.Town
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
