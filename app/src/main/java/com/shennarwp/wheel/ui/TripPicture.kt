package com.shennarwp.wheel.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.recording.TripNamer
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.widget.drawIcon
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.roundToInt

private const val WIDTH = 1080
private const val HEIGHT = 1350

/**
 * A trip to show to others, in the design of the app: its route, figures and weather. It has neither streets, named places
 * nor the time of day, and no map that would tell where the route starts.
 */
internal fun tripPicture(context: Context, trip: Trip): Bitmap {
    // The same picture on every phone, whatever its screen and text size are.
    val density = Density(3f, 1f)
    val image = ImageBitmap(WIDTH, HEIGHT)
    val measurer = TextMeasurer(createFontFamilyResolver(context), LocaleList("en"), density, LayoutDirection.Ltr)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(WIDTH.toFloat(), HEIGHT.toFloat())) { drawTrip(trip, measurer) }
    return image.asAndroidBitmap()
}

private fun DrawScope.drawTrip(trip: Trip, measurer: TextMeasurer) {
    val margin = 24.dp.toPx()
    val inside = size.width - 2 * margin

    /** Returns the height of the text. */
    fun text(text: String, style: TextStyle, color: Color, x: Float, y: Float, width: Float, lines: Int = 1): Float {
        val measured = measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = width.roundToInt()))
        drawText(measured, color, Offset(x, y))
        return measured.size.height.toFloat()
    }

    /** The first of the [sizes] at which all [texts] fit, or else the last one. */
    fun fitting(style: TextStyle, sizes: List<Int>, texts: List<String>, width: Float, lines: Int = 1): TextStyle {
        val styles = sizes.map { style.copy(fontSize = it.sp, lineHeight = (it * 1.25f).sp) }
        val room = Constraints(maxWidth = width.roundToInt())
        return styles.firstOrNull { look -> texts.none { measurer.measure(it, look, TextOverflow.Ellipsis, maxLines = lines, constraints = room).hasVisualOverflow } } ?: styles.last()
    }

    drawRect(WheelColors.Background)
    var top = 22.dp.toPx()
    val name = TripNamer.publicName(trip) ?: tripTitle(trip.copy(title = ""))
    top += text(name, fitting(WheelType.TripTitle, listOf(26, 22, 19, 16), listOf(name), inside, lines = 2), WheelColors.Ink, margin, top, inside, lines = 2)
    // Always with its year.
    top += text(formatDay(trip.localDate, LocalDate.MIN), WheelType.Body, WheelColors.Muted, margin, top + 2.dp.toPx(), inside) + 16.dp.toPx()

    var bottom = size.height - 22.dp.toPx()
    trip.weather?.let { weather ->
        val side = 26.dp.toPx()
        bottom -= side
        val isNight = trip.startPoint?.let { Sun.isDown(trip.startUtcMs, it.geoPoint) } == true
        drawIcon(weatherIcon(weather.kind, isNight), WheelColors.Muted, margin, bottom, side)
        text(formatWeather(weather), WheelType.Body, WheelColors.Ink, margin + side + 10.dp.toPx(), bottom + 2.dp.toPx(), inside - side - 10.dp.toPx())
        bottom -= 12.dp.toPx()
    }
    val stats = trip.stats
    val figures = listOf(
        "Distance" to formatDistance(stats?.distanceMeters ?: 0.0),
        "Time" to formatDuration(stats?.durationSeconds ?: 0.0),
        "Average" to formatSpeed(stats?.avgSpeedKmh ?: 0.0),
    )
    bottom -= 48.dp.toPx()
    val width = inside / figures.size - 6.dp.toPx()
    val figure = fitting(WheelType.Figure, listOf(22, 19, 16, 14), figures.map { it.second }, width)
    figures.forEachIndexed { index, (label, value) ->
        val x = margin + index * inside / figures.size
        text(label, WheelType.Caption, WheelColors.Muted, x, bottom, width)
        text(value, figure, WheelColors.Ink, x, bottom + 20.dp.toPx(), width)
    }
    bottom -= 16.dp.toPx()
    drawRoundRect(WheelColors.Tile, Offset(margin, top), Size(inside, bottom - top), CornerRadius(18.dp.toPx()))
    drawRoute(trip, Offset(margin, top), Size(inside, bottom - top))
}

/** The whole route in the middle of an area, with north at the top. */
private fun DrawScope.drawRoute(trip: Trip, corner: Offset, area: Size) {
    val points = trip.allPoints
    if (points.isEmpty()) return
    val north = points.maxOf { it.lat }
    val south = points.minOf { it.lat }
    val east = points.maxOf { it.lng }
    val west = points.minOf { it.lng }
    // Degrees of longitude are shorter than those of latitude.
    val narrow = cos(Math.toRadians((north + south) / 2))
    val gap = 28.dp.toPx()
    val scale = minOf(
        (area.width - 2 * gap) / ((east - west) * narrow).coerceAtLeast(1e-6),
        (area.height - 2 * gap) / (north - south).coerceAtLeast(1e-6),
    )
    val middle = corner + Offset(area.width / 2, area.height / 2)
    fun place(lat: Double, lng: Double) =
        middle + Offset(((lng - (east + west) / 2) * narrow * scale).toFloat(), (((north + south) / 2 - lat) * scale).toFloat())

    trip.segments.forEach { segment ->
        val path = Path()
        segment.points.forEachIndexed { index, point ->
            val at = place(point.lat, point.lng)
            if (index == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
        }
        drawPath(path, WheelColors.Route, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    val start = place(points.first().lat, points.first().lng)
    val end = place(points.last().lat, points.last().lng)
    drawCircle(WheelColors.Ink, 7.dp.toPx(), end)
    drawCircle(WheelColors.Ink, 8.dp.toPx(), start)
    drawCircle(WheelColors.Tile, 5.dp.toPx(), start)
}
