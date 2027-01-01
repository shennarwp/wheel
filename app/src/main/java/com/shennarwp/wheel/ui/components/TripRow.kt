package com.shennarwp.wheel.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.ui.breakableTitle
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatHours
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.cos
import kotlin.math.max
import kotlinx.coroutines.delay

/** Lights up the row of a trip for a moment after coming back from it. [onShown] is called once that is over. */
class TripHighlight(val tripId: String, private val onShown: () -> Unit) {
    private val glow = Animatable(0f)
    val strength: Float get() = glow.value

    suspend fun play(lifecycle: Lifecycle) {
        // During a back gesture, the list is already visible below the trip.
        lifecycle.withResumed {}
        glow.snapTo(1f)
        delay(700)
        glow.animateTo(0f, tween(900))
        onShown()
    }
}

val LocalTripHighlight = compositionLocalOf<TripHighlight?> { null }

/** The trip that is open beside the list. It is empty for as long as there is none, and null if trips open on a page of their own. */
val LocalOpenTrip = compositionLocalOf<String?> { null }

@Composable
private fun Modifier.highlighted(tripId: String): Modifier {
    val highlight = LocalTripHighlight.current?.takeIf { it.tripId == tripId }
    // The cursors of the W212 and the W220 show it.
    val isOpen = LocalOpenTrip.current == tripId && !ClusterStyle.isW212 && !ClusterStyle.isW220
    if (highlight == null && !isOpen) return this
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(highlight) { highlight?.play(lifecycle) }
    return drawWithContent {
        drawContent()
        // Rows without a card reach to the edges of their content, so the light goes a little beyond them.
        val beyond = if (ClusterStyle.isModern || ClusterStyle.isW220) 0f else 8.dp.toPx()
        val radius = if (ClusterStyle.sharesCards) 0.dp else if (ClusterStyle.isModern) 18.dp else if (ClusterStyle.isW220) 0.dp else 10.dp
        drawRoundRect(
            WheelColors.Accent.copy(alpha = maxOf(0.24f * (highlight?.strength ?: 0f), if (isOpen) 0.16f else 0f)),
            Offset(-beyond, 0f),
            Size(size.width + 2 * beyond, size.height),
            CornerRadius(radius.toPx()),
        )
    }
}

/** Trips are cards of their own in the modern designs. */
private val TripShape = RoundedCornerShape(18.dp)

/** A trip in a list, with a [note] below its date. An [isLow] row in the W212 leaves room for more of them. In the W220 design, the first row carries the cursor of a menu. */
@Composable
fun TripRow(
    trip: Trip,
    date: String,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = true,
    background: Color? = null,
    isFirst: Boolean = false,
    note: String? = null,
    isLow: Boolean = false,
) {
    val route by produceState(trip.segments, trip) {
        value = trip.segments.ifEmpty { runCatching { loadRoute(trip.id) }.getOrDefault(emptyList()) }
    }
    if (ClusterStyle.sharesCards) {
        val inset = if (ClusterStyle.isR50) 14.dp else if (ClusterStyle.isW212) 10.dp else 24.dp
        // The cursor of the menus in the W212.
        val isLit = ClusterStyle.isW212 && isFirst
        val ink = if (isLit) W212Colors.Ink else WheelColors.Ink
        val muted = if (isLit) W212Colors.Muted else WheelColors.Muted
        Row(
            modifier
                .highlighted(trip.id)
                .fillMaxWidth()
                .heightIn(min = if (isLow) 54.dp else 66.dp)
                // Opaque, to hide the keys under a row that can be swiped.
                .then(if (isLit) Modifier.selectedRow() else Modifier.background(background ?: WheelColors.Panel))
                .bottomDivider(divider && !isLit, start = if (ClusterStyle.isR50) 70.dp else if (ClusterStyle.isW212) 0.dp else 80.dp, end = if (ClusterStyle.isW212) 0.dp else inset)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = inset),
            Arrangement.spacedBy(if (hasNarrowColumns()) 10.dp else if (ClusterStyle.isOneUi) 16.dp else 12.dp),
            Alignment.CenterVertically,
        ) {
            RouteThumbnail(route, trip.isStarred, isLit)
            Column(Modifier.weight(1f).padding(vertical = if (isLow) 5.dp else 9.dp)) {
                Text(breakableTitle(trip), color = ink, style = if (ClusterStyle.isOneUi) WheelType.Body else WheelType.BodyBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Caption(date, color = muted)
                if (note != null) RowNote(note, ink)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formatDistance(trip.stats?.distanceMeters ?: 0.0), color = ink, style = WheelType.RowBold, maxLines = 1)
                trip.stats?.let { Caption(formatHours(it.durationSeconds), color = muted) }
            }
        }
        return
    }
    if (ClusterStyle.isModern) {
        Row(
            modifier.highlighted(trip.id).fillMaxWidth().heightIn(min = 78.dp).card(TripShape).clickable(role = Role.Button, onClick = onClick).padding(start = 8.dp, end = 12.dp),
            Arrangement.spacedBy(if (hasNarrowColumns()) 8.dp else 12.dp),
            Alignment.CenterVertically,
        ) {
            RouteThumbnail(route, trip.isStarred)
            Column(Modifier.weight(1f).padding(vertical = if (note != null && !ClusterStyle.isW220) 7.dp else 0.dp)) {
                Text(breakableTitle(trip), style = WheelType.BodyBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Caption(date)
                if (note != null) RowNote(note)
            }
            DistanceDrums(trip.stats?.distanceMeters ?: 0.0, digits = 4, size = DrumSize.Small)
            if (!hasNarrowColumns()) Icon(WheelIcons.Chevron, contentDescription = null, Modifier.size(18.dp), WheelColors.Muted)
        }
        return
    }
    if (ClusterStyle.isW220) {
        val face = when {
            isFirst -> Modifier.background(ScreenBar)
            background == null -> Modifier.background(ScreenColors.Row)
            else -> Modifier
        }
        val narrow = hasNarrowColumns()
        Row(
            modifier
                .highlighted(trip.id)
                .fillMaxWidth()
                .heightIn(min = 49.dp)
                .then(face)
                .bottomDivider(divider && !isFirst)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = if (narrow) 5.dp else 9.dp, end = if (narrow) 8.dp else 12.dp, top = 5.dp, bottom = 5.dp),
            Arrangement.spacedBy(if (narrow) 5.dp else 8.dp),
            Alignment.CenterVertically,
        ) {
            MenuCursor(isFirst)
            RouteThumbnail(route, trip.isStarred)
            Column(Modifier.weight(1f).padding(vertical = if (note != null && !ClusterStyle.isW220) 7.dp else 0.dp)) {
                Text(breakableTitle(trip), style = WheelType.BodyBold.onSurface(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Caption(date, color = if (isFirst) Color(0xFFDDEBF2) else ScreenColors.Muted)
                if (note != null) RowNote(note, if (isFirst) Color.White else ScreenColors.Ink)
            }
            Text(formatDistance(trip.stats?.distanceMeters ?: 0.0), style = WheelType.BodyBold.onSurface(), maxLines = 1)
        }
        return
    }
    Row(
        modifier = modifier
            .highlighted(trip.id)
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            // Opaque, to hide the keys under a row that can be swiped.
            .then(if (background != null) Modifier.background(background) else rowBackground())
            .drawBehind {
                if (divider) {
                    val y = size.height - 0.5.dp.toPx()
                    drawLine(dividerBrush(), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
            }
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RouteThumbnail(route, trip.isStarred)
        Column(Modifier.weight(1f).padding(vertical = if (note != null && !ClusterStyle.isW220) 7.dp else 0.dp)) {
            Text(breakableTitle(trip), style = WheelType.BodyBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Caption(date)
            if (note != null) RowNote(note)
        }
        DistanceDrums(trip.stats?.distanceMeters ?: 0.0, digits = 4, size = DrumSize.Small)
    }
}

@Composable
private fun RowNote(text: String, color: Color = WheelColors.Ink) =
    Text(text, style = WheelType.Caption, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The background of a list whose rows can be swiped, and of the rows, so that they match. */
@Composable
internal fun rowBackground(): Modifier =
    if (ClusterStyle.isW206 || ClusterStyle.isW220) Modifier.pageBackground() else Modifier.background(WheelColors.Background)

/** A trip as one of several side by side: its route above its name, date and distance. */
@Composable
internal fun TripTile(trip: Trip, date: String, loadRoute: suspend (String) -> List<TrackSegment>, onClick: () -> Unit, modifier: Modifier) {
    val route by produceState(trip.segments, trip) {
        value = trip.segments.ifEmpty { runCatching { loadRoute(trip.id) }.getOrDefault(emptyList()) }
    }
    Column(
        modifier.highlighted(trip.id).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RouteThumbnail(route, trip.isStarred)
        Text(
            breakableTitle(trip),
            Modifier.padding(top = 2.dp),
            style = WheelType.Row.copy(fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(date, style = WheelType.Caption.copy(textAlign = TextAlign.Center), color = WheelColors.Muted)
        DistanceDrums(trip.stats?.distanceMeters ?: 0.0, digits = 4, size = DrumSize.Small)
    }
}

/** The shape of the route, with a star in the corner if the trip has one. */
@Composable
private fun RouteThumbnail(route: List<TrackSegment>, isStarred: Boolean, isLit: Boolean = false) {
    Box {
        RouteShape(route, isLit)
        if (isStarred) {
            val inset = if (ClusterStyle.isW206 || ClusterStyle.isOneUi) 0.dp else if (ClusterStyle.isModern) 5.dp else 3.dp
            val color = if (ClusterStyle.isW220) ScreenColors.Gold else WheelColors.Accent
            if (ClusterStyle.hasRaisedKeys) {
                // Beside the route, on a spot of its own.
                Icon(WheelIcons.StarFilled, "Starred", Modifier.align(Alignment.BottomEnd).offset(3.dp, 2.dp).background(WheelColors.Panel, CircleShape).padding(2.dp).size(13.dp), color)
                return@Box
            }
            Icon(WheelIcons.StarFilled, "Starred", Modifier.padding(inset).size(if (ClusterStyle.isModern) 15.dp else 13.dp), color)
        }
    }
}

private fun DrawScope.drawPlainRoute(lines: List<List<Offset>>, reach: Float, color: Color) = lines.forEach { line ->
    val path = Path()
    line.forEachIndexed { index, point -> (center + point * reach).let { if (index == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
    drawPath(path, color, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The route alone, without a map behind it. [isLit] is for one on a white row. */
@Composable
private fun RouteShape(route: List<TrackSegment>, isLit: Boolean) {
    val lines = remember(route) { thumbnailLines(route) }
    if (ClusterStyle.isR50) {
        val ink = discInk(R50Colors.Route)
        SilverDisc(44.dp) { Canvas(Modifier.fillMaxSize()) { drawPlainRoute(lines, size.width * 0.62f, ink) } }
        return
    }
    if (ClusterStyle.isW212) {
        Canvas(Modifier.size(44.dp)) { drawPlainRoute(lines, size.width * 0.86f, if (isLit) W212Colors.RedInk else WheelColors.Route) }
        return
    }
    if (ClusterStyle.isOneUi) {
        Canvas(Modifier.size(40.dp).background(OneUiColors.RouteTile, RoundedCornerShape(15.dp))) {
            // The lines are wider than they are high.
            val reach = size.width - 17.dp.toPx()
            drawRouteLines(lines, 2.2.dp.toPx()) { center + it * reach }
        }
        return
    }
    if (ClusterStyle.isModern) {
        val hasRoute = lines.isNotEmpty() || route.any { it.points.isNotEmpty() }
        Canvas(Modifier.size(if (hasNarrowColumns()) 60.dp else 88.dp, 60.dp).clip(RoundedCornerShape(12.dp)).background(WheelColors.Tile)) {
            // The pin at the end needs room above it.
            val reach = minOf(size.width - 26.dp.toPx(), (size.height - 28.dp.toPx()) * ASPECT)
            if (hasRoute) drawRouteTile(lines) { center + it * reach + Offset(0f, 5.dp.toPx()) }
        }
        return
    }
    val shape = RoundedCornerShape(if (ClusterStyle.isW220) 3.dp else 6.dp)
    Canvas(
        Modifier
            // Small enough for the low rows of the W220 screen.
            .then(if (ClusterStyle.isW220) Modifier.size(if (hasNarrowColumns()) 42.dp else 54.dp, 38.dp) else Modifier.size(66.dp, 50.dp))
            .then(if (ClusterStyle.isW206) Modifier else Modifier.clip(shape).background(if (ClusterStyle.isW220) Color(0xFF1A1E1E) else WheelColors.Tile).border(1.dp, WheelColors.Divider, shape)),
    ) {
        val inset = if (ClusterStyle.isW220) 7.dp.toPx() else 9.dp.toPx()
        val width = size.width - 2 * inset
        val height = size.height - 2 * inset
        lines.forEach { line ->
            val path = Path()
            line.forEachIndexed { index, point ->
                val x = size.width / 2 + point.x * minOf(width, height * ASPECT)
                val y = size.height / 2 + point.y * minOf(width, height * ASPECT)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            if (ClusterStyle.isW206) {
                drawGlowingRoute(path)
                return@forEach
            }
            drawPath(path, WheelColors.Route, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private const val ASPECT = 1.5f
private const val THUMBNAIL_POINTS = 60

/** Route points around the origin, scaled so the route fits a box of width 1 and height 1 / [ASPECT]. */
private fun thumbnailLines(route: List<TrackSegment>): List<List<Offset>> {
    val all = route.flatMap { it.points }
    if (all.size < 2) return emptyList()
    val minLat = all.minOf { it.lat }
    val maxLat = all.maxOf { it.lat }
    val minLng = all.minOf { it.lng }
    val maxLng = all.maxOf { it.lng }
    val lngScale = cos(Math.toRadians((minLat + maxLat) / 2))
    val span = max((maxLng - minLng) * lngScale, (maxLat - minLat) * ASPECT)
    if (span <= 0.0) return emptyList()
    val stride = (all.size / THUMBNAIL_POINTS).coerceAtLeast(1)
    return route.map { segment ->
        segment.points.filterIndexed { index, _ -> index % stride == 0 || index == segment.points.lastIndex }.map {
            Offset(
                ((it.lng - (minLng + maxLng) / 2) * lngScale / span).toFloat(),
                (((minLat + maxLat) / 2 - it.lat) / span).toFloat(),
            )
        }
    }.filter { it.size >= 2 }
}
