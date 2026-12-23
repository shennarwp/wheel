package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripTitle
import kotlin.math.cos
import kotlin.math.max

@Composable
fun TripRow(
    trip: Trip,
    date: String,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = true,
    background: Color = WheelColors.Background,
) {
    val route by produceState(trip.segments, trip) {
        value = trip.segments.ifEmpty { runCatching { loadRoute(trip.id) }.getOrDefault(emptyList()) }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(background)
            .drawBehind {
                if (divider) {
                    val y = size.height - 0.5.dp.toPx()
                    drawLine(WheelColors.Divider, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
            }
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RouteThumbnail(route)
        Column(Modifier.weight(1f)) {
            Text(tripTitle(trip), style = WheelType.BodyBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Caption(date)
        }
        DistanceDrums(trip.stats?.distanceMeters ?: 0.0, digits = 4, size = DrumSize.Small)
    }
}

/** The shape of the route, without a map behind it. */
@Composable
private fun RouteThumbnail(route: List<TrackSegment>) {
    val lines = remember(route) { thumbnailLines(route) }
    val shape = RoundedCornerShape(6.dp)
    Canvas(
        Modifier
            .size(66.dp, 50.dp)
            .clip(shape)
            .background(WheelColors.Tile)
            .border(1.dp, WheelColors.Divider, shape),
    ) {
        val inset = 9.dp.toPx()
        val width = size.width - 2 * inset
        val height = size.height - 2 * inset
        lines.forEach { line ->
            val path = Path()
            line.forEachIndexed { index, point ->
                val x = size.width / 2 + point.x * minOf(width, height * ASPECT)
                val y = size.height / 2 + point.y * minOf(width, height * ASPECT)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, WheelColors.Amber, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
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
