package com.shennarwp.wheel.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.google.android.gms.maps.Projection
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.CameraPositionState
import com.shennarwp.wheel.core.geo.LabelLayout
import com.shennarwp.wheel.core.geo.ScreenBox
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

/** Where a name can be beside its point. The [anchor] is the part of the name, with the space around it, that is on the point. */
internal enum class LabelSpot(val anchor: Offset) {
    Right(Offset(0f, 0.5f)),
    RightAbove(Offset(0f, 1f)),
    RightBelow(Offset(0f, 0f)),
    Left(Offset(1f, 0.5f)),
    LeftAbove(Offset(1f, 1f)),
    LeftBelow(Offset(1f, 0f)),
    Above(Offset(0.5f, 1f)),
    Below(Offset(0.5f, 0f)),
    ;

    companion object {
        /** From the best to the worst. Names are beside their point, on the side that has more room. */
        fun order(isOnRightHalf: Boolean): List<LabelSpot> {
            val right = listOf(Right, RightAbove, RightBelow)
            val left = listOf(Left, LeftAbove, LeftBelow)
            return (if (isOnRightHalf) left else right) + listOf(Above, Below) + if (isOnRightHalf) right else left
        }
    }
}

/** Something on a map with the [boxes] that it can have, in pixels from its [position]. One that [avoidsRoute] never covers the line of the route. */
internal data class MapLabel(val position: LatLng, val boxes: List<ScreenBox>, val avoidsRoute: Boolean = false)

/** The [visible] part of a map in pixels, and the [keys] on it. */
internal data class MapArea(val visible: ScreenBox, val keys: List<ScreenBox>)

/** The box of something of this [size] with its [anchor] at the point, without the empty [margin] on each side. */
internal fun anchoredBox(size: Size, anchor: Offset, margin: Size = Size.Zero): ScreenBox {
    val left = -anchor.x * (size.width + 2 * margin.width) + margin.width
    val top = -anchor.y * (size.height + 2 * margin.height) + margin.height
    return ScreenBox(left, top, left + size.width, top + size.height)
}

/**
 * Which of its boxes each of the [labels] gets on the map as it is now, so that they cover neither each other nor what is [taken],
 * and some of them not the lines of the [route] either.
 * They keep their places while fingers move the map. Zooming or turning it moves only those that would cover something.
 * Null for those without room, which zooming in can give them, and for all before the map is there.
 */
@Composable
internal fun rememberLabelPlaces(camera: CameraPositionState, labels: List<MapLabel>, taken: List<MapLabel>, route: List<List<LatLng>> = emptyList(), area: () -> MapArea?): List<Int?> {
    var places by remember(camera, labels.size) { mutableStateOf<List<Int?>?>(null) }
    val currentArea by rememberUpdatedState(area)
    LaunchedEffect(camera, labels, taken, route) {
        var chosenFor: CameraPosition? = null
        // The projection belongs to one position of the camera.
        snapshotFlow { Triple(camera.position, camera.projection, currentArea()) }.conflate().collect { (position, projection, shown) ->
            if (projection == null || shown == null) return@collect
            val isMovedByHand = camera.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE
            val before = chosenFor
            if (isMovedByHand && before != null && before.zoom == position.zoom && before.bearing == position.bearing && before.tilt == position.tilt) return@collect
            chosenFor = position
            fun onScreen(label: MapLabel): List<ScreenBox> {
                val at = projection.toScreenLocation(label.position)
                return label.boxes.map { ScreenBox(at.x + it.left, at.y + it.top, at.x + it.right, at.y + it.bottom) }
            }
            val lines = if (labels.any { it.avoidsRoute }) projection.linesNear(labels.filter { it.avoidsRoute }.map { it.position }, route) else emptyList()
            fun free(label: MapLabel) = onScreen(label).map { box ->
                box.takeUnless { label.avoidsRoute && lines.any { (from, to) -> box.isCrossedBy(from.x, from.y, to.x, to.y, ROUTE_MARGIN) } }
            }
            // The edges of the screen count only for the whole route, as it is shown at first.
            val isWhole = !isMovedByHand && (labels + taken).all { label ->
                val at = projection.toScreenLocation(label.position)
                ScreenBox(at.x.toFloat(), at.y.toFloat(), at.x.toFloat(), at.y.toFloat()) in shown.visible
            }
            places = LabelLayout.choose(
                labels.map(::free),
                taken.flatMap(::onScreen) + shown.keys,
                if (isWhole) shown.visible else null,
                if (isWhole) null else places,
            )
            delay(100)
        }
    }
    return places ?: labels.map { null }
}

/** Half the width of the line of a route and a small gap, in pixels. */
private const val ROUTE_MARGIN = 12f

/** More would not change which labels the route touches. */
private const val MAX_LINES = 300

/** The parts of the [route] less than half a screen away from the [places], as lines on the screen. The places can be out of view. */
private fun Projection.linesNear(places: List<LatLng>, route: List<List<LatLng>>): List<Pair<Offset, Offset>> {
    val shown = visibleRegion.latLngBounds
    val height = (shown.northeast.latitude - shown.southwest.latitude) / 2
    val width = (shown.northeast.longitude - shown.southwest.longitude).mod(360.0) / 2
    fun isNear(point: LatLng) = places.any { abs(it.latitude - point.latitude) < height && abs(it.longitude - point.longitude) < width }
    val step = route.sumOf { part -> part.count(::isNear) } / MAX_LINES + 1
    return route.flatMap { part ->
        val points = part.filterIndexed { index, _ -> index % step == 0 || index == part.lastIndex }
        val near = points.map(::isNear)
        val onScreen = arrayOfNulls<Offset>(points.size)
        fun at(index: Int) = onScreen[index] ?: toScreenLocation(points[index]).let { Offset(it.x.toFloat(), it.y.toFloat()) }.also { onScreen[index] = it }
        (1..points.lastIndex).filter { near[it - 1] || near[it] }.map { at(it - 1) to at(it) }
    }
}
