package com.shennarwp.wheel.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.ui.components.ChromeLine
import com.shennarwp.wheel.ui.components.GlassFrame
import com.shennarwp.wheel.ui.components.W204Panel
import com.shennarwp.wheel.ui.components.W220Panel
import com.shennarwp.wheel.ui.components.drawParkingSign
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

internal const val NO_TRIPS = "No trips yet"

/** Larger text would leave no room for the last trip. */
private const val LARGEST_TEXT = 1.3f

internal enum class OverviewPart { MONTH, TRIP, PARKED, REMINDER }

/** Where the [parts] are in a widget of [size], which leaves out what it has no room for. */
internal data class OverviewLayout(val size: DpSize, val parts: Map<OverviewPart, DpRect>, val isStacked: Boolean)

private val Edge = 14.dp
private val Gap = 12.dp

internal fun overviewLayout(overview: Overview, size: DpSize, fontScale: Float): OverviewLayout {
    val scale = fontScale.coerceIn(1f, LARGEST_TEXT)
    val bottom = size.height - Edge
    // In a narrow widget the month is above the rest, and otherwise beside it.
    val isStacked = size.width < 290.dp && size.height >= 150.dp * scale
    val monthEnd = if (isStacked) Edge + 46.dp * scale else bottom
    val middle = if (isStacked) size.width - Edge else Edge + (size.width - Edge * 2) * 0.36f
    val left = if (isStacked) Edge else middle + Gap * 2
    val top = if (isStacked) monthEnd + Gap else Edge
    val right = size.width - Edge
    val row = (if (isStacked) 26.dp else 28.dp) * scale
    val rows = listOfNotNull(OverviewPart.PARKED.takeIf { overview.parked != null }, OverviewPart.REMINDER.takeIf { overview.reminder != null })
        // The last trip needs three lines.
        .take(((bottom - top - 58.dp * scale) / row).toInt().coerceAtLeast(0))
    val rowsTop = bottom - row * rows.size
    val parts = buildMap {
        put(OverviewPart.MONTH, DpRect(Edge, Edge, middle, monthEnd))
        put(OverviewPart.TRIP, DpRect(left, top, right, if (rows.isEmpty()) bottom else rowsTop - 4.dp))
        rows.forEachIndexed { index, part -> put(part, DpRect(left, rowsTop + row * index, right, rowsTop + row * (index + 1))) }
    }
    return OverviewLayout(size, parts, isStacked)
}

/** Draws in the design of the app. */
internal fun overviewPicture(context: Context, overview: Overview, layout: OverviewLayout): Bitmap =
    widgetPicture(context, layout.size, LARGEST_TEXT) { OverviewPainter(overview, layout, it, this).paint() }

private class OverviewPainter(private val overview: Overview, private val layout: OverviewLayout, private val measurer: TextMeasurer, draw: DrawScope) : DrawScope by draw {
    private val small = WheelType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp)
    private val name = WheelType.RowBold.copy(fontSize = 15.sp, lineHeight = 20.sp)

    private fun measure(text: String, style: TextStyle, width: Float = Float.MAX_VALUE, lines: Int = 1) = measurer.measure(
        text,
        style,
        TextOverflow.Ellipsis,
        maxLines = lines,
        constraints = if (width == Float.MAX_VALUE) Constraints() else Constraints(maxWidth = width.roundToInt().coerceAtLeast(0)),
    )

    /** The first of the [texts] that fits, or else the last. */
    private fun fitting(texts: List<String>, width: Float) = texts.firstOrNull { measure(it, small).size.width <= width } ?: texts.last()

    fun paint() {
        panel()
        layout.parts.forEach { (part, area) ->
            when (part) {
                OverviewPart.MONTH -> if (layout.isStacked) monthInTwoLines(area) else month(area)
                OverviewPart.TRIP -> trip(area)
                OverviewPart.PARKED -> overview.parked?.let { line(area, it) { side -> drawParkingSign(side) } }
                OverviewPart.REMINDER -> overview.reminder?.let { line(area, it) { side -> drawIcon(WheelIcons.Bell, WheelColors.Accent, side * 0.05f, side * 0.05f, side * 0.9f) } }
            }
        }
        val month = layout.parts.getValue(OverviewPart.MONTH)
        if (layout.isStacked) {
            drawRect(WheelColors.Divider, Offset(month.left.toPx(), (month.bottom + Gap / 2).toPx()), Size(month.width.toPx(), 1.dp.toPx()))
        } else {
            drawRect(WheelColors.Divider, Offset((month.right + Gap).toPx(), month.top.toPx()), Size(1.dp.toPx(), month.height.toPx()))
        }
    }

    private fun panel() {
        val (frame, width) = when (overview.design) {
            ClusterDesign.W204 -> ChromeLine to 1.5.dp
            ClusterDesign.W206 -> GlassFrame to 2.dp
            ClusterDesign.W201, ClusterDesign.W220 -> SolidColor(WheelColors.WellBorder) to 1.dp
            ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN -> SolidColor(WheelColors.PanelBorder) to 1.dp
        }
        val face = when (overview.design) {
            ClusterDesign.W204 -> W204Panel
            ClusterDesign.W206 -> Brush.verticalGradient(listOf(WheelColors.Panel, WheelColors.Background))
            ClusterDesign.W220 -> W220Panel
            ClusterDesign.W201, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN -> SolidColor(WheelColors.Panel)
        }
        val corner = 22.dp.toPx()
        val line = width.toPx()
        drawRoundRect(frame, cornerRadius = CornerRadius(corner))
        drawRoundRect(face, Offset(line, line), Size(size.width - 2 * line, size.height - 2 * line), CornerRadius(corner - line))
    }

    private class Line(val text: String, val style: TextStyle, val color: Color, val lines: Int = 1)

    /** Texts above each other in the middle of the [area]: the first of the [variants] that is not too high for it, or else the last. */
    private fun column(area: DpRect, variants: List<List<Line>>, start: Float = 0f) {
        val width = area.width.toPx() - start
        val measured = variants.map { lines -> lines.map { measure(it.text, it.style, width, it.lines) to it.color } }
        fun height(texts: List<Pair<TextLayoutResult, Color>>) = texts.sumOf { it.first.size.height }
        val shown = measured.firstOrNull { height(it) <= area.height.toPx() } ?: measured.last()
        var y = area.top.toPx() + ((area.height.toPx() - height(shown)) / 2).coerceAtLeast(0f)
        shown.forEach { (text, color) ->
            drawText(text, color, Offset(area.left.toPx() + start, y))
            y += text.size.height
        }
    }

    private fun month(area: DpRect) {
        val month = overview.month
        val figures = listOf(28, 25, 22, 19).map { WheelType.Figure.copy(fontSize = it.sp, lineHeight = (it * 1.25f).sp) }
        val figure = figures.firstOrNull { measure(month.distance, it).size.width <= area.width.toPx() } ?: figures.last()
        val least = listOf(Line(month.name, small, WheelColors.Muted), Line(month.distance, figure, WheelColors.Ink), Line(month.trips, small, WheelColors.Ink))
        val timed = least + Line(fitting(month.time, area.width.toPx()), small, WheelColors.Ink)
        column(area, listOf(timed + listOfNotNull(month.before?.let { Line(fitting(it, area.width.toPx()), small, WheelColors.Muted) }), timed, least))
    }

    /** The month with its distance on the left, and its trips and the month before on the right. */
    private fun monthInTwoLines(area: DpRect) {
        val month = overview.month
        val figure = measure(month.distance, WheelType.Figure.copy(fontSize = 22.sp, lineHeight = 28.sp))
        val name = measure(month.name, small)
        val left = area.left.toPx()
        val bottom = area.bottom.toPx()
        drawText(name, WheelColors.Muted, Offset(left, area.top.toPx()))
        drawText(figure, WheelColors.Ink, Offset(left, bottom - figure.size.height))
        fun onTheRight(texts: List<String>, color: Color, beside: TextLayoutResult, y: (TextLayoutResult) -> Float) {
            val room = area.width.toPx() - beside.size.width - Gap.toPx()
            val text = measure(fitting(texts, room), small, room)
            drawText(text, color, Offset(area.right.toPx() - text.size.width, y(text)))
        }
        onTheRight(month.time.map { "${month.trips}, $it" } + month.trips, WheelColors.Ink, name) { area.top.toPx() }
        month.before?.let { before -> onTheRight(before, WheelColors.Muted, figure) { bottom - it.size.height - 3.dp.toPx() } }
    }

    private fun trip(area: DpRect) {
        val trip = overview.trip
        if (trip == null) {
            column(area, listOf(listOf(Line(NO_TRIPS, small, WheelColors.Muted))))
            return
        }
        val side = min(area.height, min(area.width * 0.34f, 96.dp))
        val hasPicture = trip.route.sumOf { it.size } > 1 || trip.id == null
        if (hasPicture) {
            val top = area.top + (area.height - side) / 2
            drawRoundRect(WheelColors.Tile, Offset(area.left.toPx(), top.toPx()), Size(side.toPx(), side.toPx()), CornerRadius(10.dp.toPx()))
            val middle = Offset((area.left + side / 2).toPx(), (top + side / 2).toPx())
            if (trip.id == null) drawCircle(WheelColors.Red, side.toPx() * 0.16f, middle) else route(trip.route, middle, side.toPx() - 18.dp.toPx())
        }
        val start = if (hasPicture) (side + 10.dp).toPx() else 0f
        val inOneLine = trip.figures.joinToString(", ")
        val fits = measure(inOneLine, small).size.width <= area.width.toPx() - start
        val figures = (if (fits) listOf(inOneLine) else trip.figures).map { Line(it, small, WheelColors.Ink) }
        val date = Line(fitting(trip.date, area.width.toPx() - start), small, WheelColors.Muted)
        fun title(lines: Int) = Line(trip.title, name, WheelColors.Ink, lines)
        column(
            area,
            listOf(
                listOf(title(2), date) + figures,
                listOf(title(1), date) + figures,
                listOf(title(1), date) + figures.take(1),
                listOf(title(1)) + figures.take(1),
            ),
            start,
        )
    }

    /** The whole route around the [middle], with dots at its ends. */
    private fun route(route: List<List<GeoPoint>>, middle: Offset, side: Float) {
        fun x(point: GeoPoint) = Math.toRadians(point.lng)
        fun y(point: GeoPoint) = ln(tan(Math.PI / 4 + Math.toRadians(point.lat) / 2))
        val all = route.flatten()
        val left = all.minOf(::x)
        val right = all.maxOf(::x)
        val lower = all.minOf(::y)
        val upper = all.maxOf(::y)
        val scale = side / maxOf(right - left, upper - lower, 1e-6)
        fun place(point: GeoPoint) = middle + Offset(((x(point) - (left + right) / 2) * scale).toFloat(), (((upper + lower) / 2 - y(point)) * scale).toFloat())
        route.filter { it.isNotEmpty() }.forEach { segment ->
            val path = Path().apply {
                segment.map(::place).forEachIndexed { index, at -> if (index == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
            }
            drawPath(path, WheelColors.Route, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        dot(place(all.first()), 3.dp)
        dot(place(all.last()), 3.5.dp)
    }

    private fun dot(at: Offset, radius: Dp) {
        drawCircle(WheelColors.Tile, (radius + 1.dp).toPx(), at)
        drawCircle(WheelColors.Ink, radius.toPx(), at)
    }

    /** An icon and a text, with the detail at the right edge. The [icon] is drawn in a square of the side it is given. */
    private fun line(area: DpRect, line: Overview.Line, icon: DrawScope.(Float) -> Unit) {
        val side = 18.dp.toPx()
        val left = area.left.toPx() + side + 8.dp.toPx()
        val right = area.right.toPx()
        val middle = (area.top + area.height / 2).toPx()
        val gap = 8.dp.toPx()
        translate(area.left.toPx(), middle - side / 2) { icon(side) }
        val whole = measure(line.text, small).size.width
        val details = line.detail.map { measure(it, small) }
        val detail = details.firstOrNull { whole + gap + it.size.width <= right - left } ?: details.last()
        val text = measure(line.text, small, right - left - gap - detail.size.width)
        drawText(text, WheelColors.Ink, Offset(left, middle - text.size.height / 2f))
        drawText(detail, WheelColors.Muted, Offset(right - detail.size.width, middle - detail.size.height / 2f))
    }
}
