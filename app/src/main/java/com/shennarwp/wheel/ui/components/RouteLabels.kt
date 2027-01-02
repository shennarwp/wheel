package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import kotlinx.coroutines.flow.first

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
internal fun PinTip(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(12.dp, 9.dp)) {
    val tip = Path().apply {
        lineTo(size.width, 0f)
        lineTo(size.width / 2f, size.height)
        close()
    }
    drawPath(tip, color)
}

@Composable
private fun mapTextStyle() = WheelType.Lamp.copy(fontWeight = FontWeight.Bold)

internal enum class LabelKind { Fastest, Start, End }

/** A name or a speed on the map of a trip. A name can be at its [spots]. */
internal class RouteLabel(val kind: LabelKind, val text: String, val label: MapLabel, val spots: List<LabelSpot> = emptyList())

/** The empty space around a name on a map, which keeps it clear of its point. */
private val NameMargin = DpSize(14.dp, 12.dp)

/** The labels of a route, the most important one first. The names are in the title of the trip as well. */
@Composable
internal fun routeLabels(start: LatLng?, startText: String, end: LatLng?, endText: String, fastest: LatLng?, fastestText: String, bounds: LatLngBounds): List<RouteLabel> {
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

/** What the ends of a route cover. */
@Composable
internal fun takenByEnds(start: LatLng, end: LatLng): List<MapLabel> {
    val density = LocalDensity.current
    val hasPin = ClusterStyle.isModern && !ClusterStyle.isOneUi
    return remember(start, end, density, hasPin) {
        with(density) {
            val dot = anchoredBox(Size(18.dp.toPx(), 18.dp.toPx()), Offset(0.5f, 0.5f))
            val pin = anchoredBox(Size(26.dp.toPx(), 34.dp.toPx()), Offset(0.5f, 1f))
            listOf(MapLabel(start, listOf(dot)), MapLabel(end, listOf(if (hasPin) pin else dot)))
        }
    }
}

/** Where weather can be: the [spot] at its point, and how far away from it. */
internal data class WeatherPlace(val spot: LabelSpot, val distance: Dp) {
    companion object {
        private val spots = listOf(
            LabelSpot.Above,
            LabelSpot.Below,
            LabelSpot.RightAbove,
            LabelSpot.LeftAbove,
            LabelSpot.RightBelow,
            LabelSpot.LeftBelow,
            LabelSpot.Right,
            LabelSpot.Left,
        )

        /** From the best to the worst. The ones further away are clear of the pin at the end, and of the edge of the screen. */
        val all = listOf(14.dp, 40.dp).flatMap { distance -> spots.map { WeatherPlace(it, distance) } }
    }
}

/** The [weather] along a route, with a box for each [WeatherPlace]. */
@Composable
internal fun weatherLabels(weather: List<MapWeather>): List<MapLabel> {
    val measurer = rememberTextMeasurer()
    val style = mapTextStyle()
    val density = LocalDensity.current
    return remember(weather, style, density) {
        with(density) {
            weather.map {
                val text = measurer.measure(it.temperature, style, maxLines = 1).size
                val size = Size(text.width + 45.dp.toPx(), maxOf(text.height.toFloat(), 22.dp.toPx()) + 8.dp.toPx())
                val boxes = WeatherPlace.all.map { place -> anchoredBox(size, place.spot.anchor, Size(place.distance.toPx(), place.distance.toPx())) }
                MapLabel(it.position, boxes, avoidsRoute = true)
            }
        }
    }
}

@Composable
@GoogleMapComposable
internal fun FastestMarker(label: RouteLabel, isBelow: Boolean, onClick: (() -> Unit)?) {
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
internal fun PlaceLabel(label: RouteLabel, place: Int, onClick: (() -> Unit)?) {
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
