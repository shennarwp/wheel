package com.shennarwp.wheel.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.recording.TripNamer
import com.shennarwp.wheel.core.stats.StatsCalculator
import com.shennarwp.wheel.ui.components.speedPinColor
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.widget.drawIcon
import java.time.LocalDate
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

/** The same picture on every phone, whatever its screen and text size are. */
private val PictureDensity = Density(3f, 1f)
private const val WIDTH = 1080
private const val MARGIN = 72

/** The width and height of the map in a [tripPicture], in pixels. */
internal const val PICTURE_MAP_SIDE = WIDTH - 2 * MARGIN

/** A picture of a map with north at the top, and what is in two of its corners. */
internal class MapPicture(val bitmap: Bitmap, val topLeft: GeoPoint, val bottomRight: GeoPoint)

/**
 * A trip to show to others, in the design of the app: its route with the maximum speed, figures and weather. Its name has neither streets nor
 * named places. Without a [map], the route is drawn on an empty area.
 */
internal fun tripPicture(context: Context, trip: Trip, map: MapPicture?): Bitmap {
    val painter = TripPainter(trip, map, TextMeasurer(createFontFamilyResolver(context), LocaleList("en"), PictureDensity, LayoutDirection.Ltr))
    val image = ImageBitmap(WIDTH, painter.paint(null).roundToInt())
    CanvasDrawScope().draw(PictureDensity, LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) { painter.paint(this) }
    return image.asAndroidBitmap()
}

private class TripPainter(private val trip: Trip, private val map: MapPicture?, private val measurer: TextMeasurer) {
    private val margin = MARGIN.toFloat()
    private val inside = PICTURE_MAP_SIDE.toFloat()

    private fun Dp.px() = value * PictureDensity.density

    private fun measure(text: String, style: TextStyle, width: Float, lines: Int = 1) =
        measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = width.roundToInt()))

    /** Returns the height of the text. */
    private fun DrawScope?.text(text: String, style: TextStyle, color: Color, x: Float, y: Float, width: Float, lines: Int = 1): Float {
        val measured = measure(text, style, width, lines)
        this?.drawText(measured, color, Offset(x, y))
        return measured.size.height.toFloat()
    }

    /** The first of the [sizes] at which all [texts] fit, or else the last one. */
    private fun fitting(style: TextStyle, sizes: List<Int>, texts: List<String>, width: Float, lines: Int = 1): TextStyle {
        val styles = sizes.map { style.copy(fontSize = it.sp, lineHeight = (it * 1.25f).sp) }
        return styles.firstOrNull { look -> texts.none { measure(it, look, width, lines).hasVisualOverflow } } ?: styles.last()
    }

    /** Returns the height of the picture, which is all it does without a [draw]. */
    fun paint(draw: DrawScope?): Float {
        draw?.drawRect(WheelColors.Background)
        var top = 22.dp.px()
        val name = TripNamer.publicName(trip) ?: tripTitle(trip.copy(title = ""))
        top += draw.text(name, fitting(WheelType.TripTitle, listOf(26, 22, 19, 16), listOf(name), inside, lines = 2), WheelColors.Ink, margin, top, inside, lines = 2)
        // Always with its year.
        top += draw.text(formatDay(trip.localDate, LocalDate.MIN), WheelType.Body, WheelColors.Muted, margin, top + 2.dp.px(), inside) + 16.dp.px()

        draw?.route(Rect(Offset(margin, top), Size(inside, inside)))
        top += inside + 16.dp.px()

        val stats = trip.stats
        val figures = listOf(
            "Distance" to formatDistance(stats?.distanceMeters ?: 0.0),
            "Time" to formatDuration(stats?.durationSeconds ?: 0.0),
            "Average" to formatSpeed(stats?.avgSpeedKmh ?: 0.0),
        )
        // From one edge of the map to the other, with the same gap between all of them.
        fun widths(style: TextStyle) = figures.map { (label, value) ->
            maxOf(measure(label, WheelType.Caption, inside).size.width, measure(value, style, inside).size.width)
        }
        val styles = listOf(22, 20, 18, 16, 14, 12).map { WheelType.Figure.copy(fontSize = it.sp, lineHeight = (it * 1.25f).sp) }
        val figure = styles.firstOrNull { widths(it).sum() + (figures.size - 1) * 14.dp.px() <= inside } ?: styles.last()
        val widths = widths(figure)
        val gap = (inside - widths.sum()) / (figures.size - 1)
        var x = margin
        figures.forEachIndexed { index, (label, value) ->
            draw.text(label, WheelType.Caption, WheelColors.Muted, x, top, inside)
            draw.text(value, figure, WheelColors.Ink, x, top + 20.dp.px(), inside)
            x += widths[index] + gap
        }
        top += 48.dp.px()
        trip.weather?.let { weather ->
            top += 10.dp.px()
            val side = 26.dp.px()
            val isNight = trip.startPoint?.let { Sun.isDown(trip.startUtcMs, it.geoPoint) } == true
            draw?.drawIcon(weatherIcon(weather.kind, isNight), WheelColors.Muted, margin, top, side)
            draw.text(formatWeather(weather), WheelType.Body, WheelColors.Ink, margin + side + 10.dp.px(), top + 2.dp.px(), inside - side - 10.dp.px())
            top += side
        }
        return top + 22.dp.px()
    }

    private fun DrawScope.route(area: Rect) {
        val shape = Path().apply { addRoundRect(RoundRect(area, CornerRadius(18.dp.px()))) }
        clipPath(shape) {
            drawRect(WheelColors.Tile, area.topLeft, area.size)
            map?.let {
                drawImage(
                    it.bitmap.asImageBitmap(),
                    dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
                    dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()),
                )
            }
            val points = trip.allPoints
            if (points.isNotEmpty()) {
                val place = if (map == null) wholeRoute(area) else onMap(map, area)
                line(place)
                StatsCalculator.fastestPoint(trip.segments)?.let { speedPin(formatSpeed(trip.stats?.maxSpeedKmh ?: 0.0), place(it.geoPoint), area) }
            }
        }
    }

    private fun DrawScope.line(place: (GeoPoint) -> Offset) {
        val lines = trip.segments.map { segment ->
            Path().apply {
                segment.points.forEachIndexed { index, point ->
                    val at = place(point.geoPoint)
                    if (index == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
                }
            }
        }
        fun draw(color: Color, width: Dp) = lines.forEach { drawPath(it, color, style = Stroke(width.px(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        // An outline, so that the route stands out from the roads of the map.
        if (map != null) draw(WheelColors.Background, 7.dp)
        draw(WheelColors.Route, 4.dp)
        val start = place(trip.allPoints.first().geoPoint)
        val end = place(trip.allPoints.last().geoPoint)
        drawCircle(WheelColors.Background, 9.dp.px(), end)
        drawCircle(WheelColors.Ink, 7.dp.px(), end)
        drawCircle(WheelColors.Background, 10.dp.px(), start)
        drawCircle(WheelColors.Ink, 8.dp.px(), start)
        drawCircle(WheelColors.Background, 5.dp.px(), start)
    }

    /** Like the pin on the map of the trip, with its tip at a point. */
    private fun DrawScope.speedPin(text: String, tip: Offset, area: Rect) {
        val color = speedPinColor()
        val label = measure(text, WheelType.Lamp.copy(fontWeight = FontWeight.Bold), inside)
        val size = Size(label.size.width + 20.dp.px(), label.size.height + 8.dp.px())
        val bottom = tip.y - 9.dp.px()
        val left = (tip.x - size.width / 2).coerceIn(area.left + 6.dp.px(), area.right - 6.dp.px() - size.width)
        val corner = Offset(left, bottom - size.height)
        val round = CornerRadius(size.height / 2)
        val line = 2.dp.px()
        val arrow = Path().apply {
            moveTo(tip.x - 6.dp.px(), bottom)
            lineTo(tip.x + 6.dp.px(), bottom)
            lineTo(tip.x, tip.y)
            close()
        }
        drawPath(arrow, color)
        drawRoundRect(WheelColors.Panel, corner, size, round)
        drawRoundRect(color, corner + Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, Stroke(line))
        drawText(label, WheelColors.Ink, corner + Offset(10.dp.px(), 4.dp.px()))
    }

    private fun onMap(map: MapPicture, area: Rect): (GeoPoint) -> Offset {
        val from = mercator(map.topLeft)
        val to = mercator(map.bottomRight)
        return { point ->
            val at = mercator(point)
            Offset(
                area.left + (area.width * (at.first - from.first) / (to.first - from.first)).toFloat(),
                area.top + (area.height * (at.second - from.second) / (to.second - from.second)).toFloat(),
            )
        }
    }

    /** The whole route in the middle of the [area]. */
    private fun wholeRoute(area: Rect): (GeoPoint) -> Offset {
        val all = trip.allPoints.map { mercator(it.geoPoint) }
        val left = all.minOf { it.first }
        val right = all.maxOf { it.first }
        val upper = all.maxOf { it.second }
        val lower = all.minOf { it.second }
        val room = area.width - 2 * 44.dp.px()
        val scale = room / maxOf(right - left, upper - lower, 1e-6)
        return { point ->
            val at = mercator(point)
            area.center + Offset(((at.first - (left + right) / 2) * scale).toFloat(), (((upper + lower) / 2 - at.second) * scale).toFloat())
        }
    }

    /** Where a point is on a map: to the right and up. */
    private fun mercator(point: GeoPoint): Pair<Double, Double> =
        Math.toRadians(point.lng) to ln(tan(Math.PI / 4 + Math.toRadians(point.lat) / 2))
}
