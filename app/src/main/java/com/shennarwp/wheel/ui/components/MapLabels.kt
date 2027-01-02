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
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.shennarwp.wheel.core.geo.LabelLayout
import com.shennarwp.wheel.core.geo.ScreenBox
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
 * Null for those without room, which zooming in can give them, and for all before the map is there.
 */
@Composable
internal fun rememberLabelPlaces(camera: CameraPositionState, labels: List<MapLabel>, taken: List<MapLabel>, route: List<List<LatLng>> = emptyList(), area: () -> MapArea?): List<Int?> {
    var places by remember(camera, labels.size) { mutableStateOf<List<Int?>?>(null) }
    val currentArea by rememberUpdatedState(area)
    LaunchedEffect(camera, labels, taken, route) {
        // The projection belongs to one position of the camera.
        snapshotFlow { Triple(camera.position, camera.projection, currentArea()) }.conflate().collect { (_, projection, shown) ->
            if (projection == null || shown == null) return@collect
            fun onScreen(label: MapLabel): List<ScreenBox> {
                val at = projection.toScreenLocation(label.position)
                return label.boxes.map { ScreenBox(at.x + it.left, at.y + it.top, at.x + it.right, at.y + it.bottom) }
            }
            val lines = if (labels.any { it.avoidsRoute }) projection.visibleLines(route) else emptyList()
            fun free(label: MapLabel) = onScreen(label).map { box ->
                box.takeUnless { label.avoidsRoute && lines.any { (from, to) -> box.isCrossedBy(from.x, from.y, to.x, to.y, ROUTE_MARGIN) } }
            }
            places = LabelLayout.choose(labels.map(::free), taken.flatMap(::onScreen) + shown.keys, shown.visible, places)
            delay(100)
        }
    }
    return places ?: labels.map { null }
}

/** Half the width of the line of a route and a small gap, in pixels. */
private const val ROUTE_MARGIN = 12f

/** More would not change which labels the route touches. */
private const val MAX_LINES = 300

/** The part of the [route] that can be seen, as lines on the screen. */
private fun Projection.visibleLines(route: List<List<LatLng>>): List<Pair<Offset, Offset>> {
    val shown = visibleRegion.latLngBounds
    val step = route.sumOf { part -> part.count { it in shown } } / MAX_LINES + 1
    return route.flatMap { part ->
        val points = part.filterIndexed { index, _ -> index % step == 0 || index == part.lastIndex }
        val places = arrayOfNulls<Offset>(points.size)
        fun place(index: Int) = places[index] ?: toScreenLocation(points[index]).let { Offset(it.x.toFloat(), it.y.toFloat()) }.also { places[index] = it }
        (1..points.lastIndex).filter { points[it - 1] in shown || points[it] in shown }.map { place(it - 1) to place(it) }
    }
}
