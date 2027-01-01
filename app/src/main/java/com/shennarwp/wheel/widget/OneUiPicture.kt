package com.shennarwp.wheel.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.ui.components.OneUiColors
import com.shennarwp.wheel.ui.components.drawParkingSign
import com.shennarwp.wheel.ui.components.withSmallUnits
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

private val Edge = 16.dp

/** Of the list. */
private val ListEdge = 18.dp
private val ListIcon = 22.dp
private val ListTextLeft = ListIcon + 9.dp

/**
 * The trip, the parked car and the reminder are a short list, with the month in large figures below it and the route beside the month.
 * This is null for a widget that has no room for all of them, also when there is less to show now, so that the layout stays the same.
 */
private fun listLayout(overview: Overview, size: DpSize, scale: Float): OverviewLayout? {
    val right = size.width - ListEdge
    val bottom = size.height - 16.dp
    val row = maxOf(ListIcon, 19.dp * scale)
    val gap = 8.dp
    val month = 74.dp * scale
    val spare = bottom - 16.dp - row * 3 - gap * 2 - 6.dp - month
    if (size.width < 270.dp || spare < 0.dp) return null
    val extras = overview.extras()
    // A long title has the details of the trip below it. The text is not measured here, so this is about right.
    val letters = overview.middle?.let { it.title.length + it.details().first().length + 1 } ?: 0
    val second = 18.dp * scale
    val hasTwoLines = 6.4.dp * scale * letters > right - ListEdge - ListTextLeft && spare + (row + gap) * (2 - extras.size) >= second
    val trip = DpRect(ListEdge, 16.dp, right, 16.dp + row + if (hasTwoLines) second else 0.dp)
    val rowsEnd = trip.bottom + (gap + row) * extras.size
    val middle = ListEdge + (right - ListEdge) * 0.56f
    val parts = buildMap {
        put(OverviewPart.MIDDLE, trip)
        extras.forEachIndexed { index, part ->
            val top = trip.bottom + gap + (row + gap) * index
            put(part, DpRect(ListEdge, top, right, top + row))
        }
        put(OverviewPart.MONTH, DpRect(ListEdge, bottom - month, middle, bottom))
    }
    return OverviewLayout(size, parts, route = DpRect(middle + 8.dp, rowsEnd + 8.dp, right, bottom))
}

/** When the trip was and its figures on one line, and what is left of that in less room. */
private fun Overview.Middle.details() =
    (date.map { listOf(it.removePrefix("Today, ")) + figures } + listOf(figures, figures.take(1))).filter { it.isNotEmpty() }.map { it.joinToString(" · ") }

/** Everything is on one card: the month, below it the last trip, and then the parked car and the reminder. In a low widget, the trip is beside the month. A large one has a list. */
internal fun oneUiLayout(overview: Overview, size: DpSize, scale: Float): OverviewLayout {
    listLayout(overview, size, scale)?.let { return it }
    val right = size.width - Edge
    val top = 12.dp
    val bottom = size.height - 12.dp
    val month = 26.dp * scale
    val trip = 46.dp * scale
    val tile = 44.dp * scale
    val gap = 9.dp
    // The line between the month and the trip is in the middle of this.
    val divider = 14.dp
    if (bottom - top < month + divider + trip) {
        val middle = Edge + (right - Edge) * 0.36f
        return OverviewLayout(size, mapOf(OverviewPart.MONTH to DpRect(Edge, top, middle, bottom), OverviewPart.MIDDLE to DpRect(middle + 12.dp, top, right, bottom)))
    }
    val extras = overview.extras().take(if (size.width < 230.dp) 1 else 2).takeIf { bottom - top >= month + divider + trip + gap + tile }.orEmpty()
    // The trip gets all the height that is left, for its route.
    val tripTop = top + month + divider
    val tripBottom = if (extras.isEmpty()) bottom else bottom - tile - gap
    val width = (right - Edge - 8.dp * (extras.size - 1).coerceAtLeast(0)) / extras.size.coerceAtLeast(1)
    val parts = buildMap {
        put(OverviewPart.MONTH, DpRect(Edge, top, right, top + month))
        put(OverviewPart.MIDDLE, DpRect(Edge, tripTop, right, tripBottom))
        extras.forEachIndexed { index, part ->
            val left = Edge + (width + 8.dp) * index
            put(part, DpRect(left, bottom - tile, left + width, bottom))
        }
    }
    return OverviewLayout(size, parts, isStacked = true)
}

internal class OneUiPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : OverviewPainter(overview, layout, measurer, draw) {
    override val small = WheelType.Caption.copy(fontSize = 12.5.sp, lineHeight = 17.sp)
    private val bold = WheelType.RowBold.copy(fontSize = 15.sp, lineHeight = 19.sp)

    override fun paint() {
        layout.route?.let {
            list(it)
            return
        }
        drawRoundRect(WheelColors.Panel, cornerRadius = CornerRadius(26.dp.toPx()))
        layout.parts.forEach { (part, area) ->
            when (part) {
                OverviewPart.MONTH -> month(area)
                OverviewPart.MIDDLE -> trip(area)
                OverviewPart.PARKED -> overview.parked?.let { tile(area, it) { side -> drawParkingSign(side) } }
                OverviewPart.REMINDER -> overview.reminder?.let {
                    tile(area, it) { side -> bell(side) }
                }
            }
        }
        if (!layout.isStacked) return
        val y = (layout.parts.getValue(OverviewPart.MONTH).bottom.toPx() + layout.parts.getValue(OverviewPart.MIDDLE).top.toPx()) / 2
        drawLine(WheelColors.Divider, Offset(Edge.toPx(), y), Offset(size.width - Edge.toPx(), y), 1.dp.toPx())
    }

    private fun bell(side: Float) {
        drawRoundRect(OneUiColors.square(WheelIcons.Bell), size = Size(side, side), cornerRadius = CornerRadius(side * 0.36f))
        drawIcon(WheelIcons.Bell, Color.White, side * 0.2f, side * 0.19f, side * 0.6f)
    }

    private fun list(route: DpRect) {
        drawRoundRect(Color.Black, cornerRadius = CornerRadius(28.dp.toPx()))
        layout.parts.forEach { (part, area) ->
            when (part) {
                OverviewPart.MONTH -> largeMonth(area)
                OverviewPart.MIDDLE -> tripRow(area)
                OverviewPart.PARKED -> overview.parked?.let { row(area, it.text, it.detail) { side -> drawParkingSign(side) } }
                OverviewPart.REMINDER -> overview.reminder?.let { row(area, it.text, it.detail) { side -> bell(side) } }
            }
        }
        overview.middle?.takeIf { it.hasRoute }?.let {
            val room = route.pixels()
            route(it, route.topLeft() + Offset(room.width / 2, room.height / 2), room, 4.5.dp, 7.5.dp)
        }
    }

    private fun tripRow(area: DpRect) {
        val trip = overview.middle
        row(area, trip?.title ?: NO_TRIPS, trip?.details().orEmpty()) { side ->
            val centre = Offset(side / 2, side / 2)
            drawCircle(OneUiColors.RouteTile, side / 2, centre)
            when {
                trip != null && trip.isRecording -> drawCircle(WheelColors.Red, 5.dp.toPx(), centre)
                trip != null && trip.hasRoute -> route(trip, centre, Size(side * 0.68f, side * 0.68f), 1.6.dp, 2.2.dp)
                else -> drawIcon(trip?.icon ?: WheelIcons.Car, WheelColors.Muted, side * 0.2f, side * 0.2f, side * 0.6f)
            }
        }
    }

    /** With a dot of this [radius] at both ends, all within the [room] around the [middle]. */
    private fun route(trip: Overview.Middle, middle: Offset, room: Size, width: Dp, radius: Dp) {
        val dot = radius.toPx()
        val placed = placeRoute(trip.route, middle, Size(room.width - 2 * dot, room.height - 2 * dot))
        placed.forEach { segment ->
            val path = Path().apply { segment.forEachIndexed { index, at -> if (index == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) } }
            drawPath(path, OneUiColors.Teal, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        listOf(placed.first().first() to OneUiColors.Teal, placed.last().last() to OneUiColors.Red).forEach { (at, color) ->
            drawCircle(color, dot, at)
            drawCircle(Color.White, dot * 0.32f, at)
        }
    }

    /** The [text] with the first of the [details] that fits beside it. In a high area, they are below it. */
    private fun row(area: DpRect, text: String, details: List<String>, icon: (Float) -> Unit) {
        val style = WheelType.Row.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
        val side = ListIcon.toPx()
        val x = (area.left + ListTextLeft).toPx()
        val width = area.right.toPx() - x
        val gap = 8.dp.toPx()
        val hasTwoLines = area.height > maxOf(ListIcon, 19.sp.toDp()) + 4.dp
        val whole = measure(text, style, width)
        val room = width - whole.size.width - gap
        val detail = if (details.isEmpty()) null else measure(fitting(details, if (hasTwoLines) width else room), small, width)
        val title = if (hasTwoLines || detail == null || detail.size.width <= room) whole else measure(text, style, width - detail.size.width - gap)
        val height = title.size.height + if (hasTwoLines && detail != null) detail.size.height else 0
        val y = (area.top + area.height / 2).toPx() - height / 2f
        translate(area.left.toPx(), (area.top + area.height / 2).toPx() - side / 2) { icon(side) }
        drawText(title, WheelColors.Ink, Offset(x, y))
        if (detail == null) return
        val at = if (hasTwoLines) Offset(x, y + title.size.height) else Offset(x + title.size.width + gap, y + title.firstBaseline - detail.firstBaseline)
        drawText(detail, WheelColors.Muted, at)
    }

    private fun largeMonth(area: DpRect) {
        val month = overview.month
        val width = area.width.toPx()
        val name = measure(month.name, small, width)
        val driven = measure(fitting(month.time.map { "${month.trips} · $it" } + month.trips, width), small, width)
        val figures = listOf(34, 30, 26, 22).map { measurer.measure(withSmallUnits(month.distance), WheelType.Figure.copy(fontSize = it.sp, lineHeight = (it * 1.15f).sp), maxLines = 1) }
        val figure = figures.firstOrNull { it.size.width <= width } ?: figures.last()
        val x = area.left.toPx()
        val bottom = area.bottom.toPx()
        val y = bottom - driven.size.height - figure.size.height
        drawText(name, WheelColors.Muted, Offset(x, y - name.size.height))
        drawText(figure, WheelColors.Ink, Offset(x, y))
        drawText(driven, WheelColors.Muted, Offset(x, bottom - driven.size.height))
    }

    private fun month(area: DpRect) {
        val month = overview.month
        val width = area.width.toPx()
        if (layout.isStacked) {
            monthLine(area)
            return
        }
        val name = measure(month.name, small, width)
        val figures = listOf(25, 22, 19, 16).map { measurer.measure(withSmallUnits(month.distance), WheelType.Figure.copy(fontSize = it.sp, lineHeight = (it * 1.15f).sp), maxLines = 1) }
        val figure = figures.firstOrNull { it.size.width <= width } ?: figures.last()
        val x = area.left.toPx()
        val y = (area.top + area.height / 2).toPx() - (name.size.height + figure.size.height) / 2f
        drawText(name, WheelColors.Muted, Offset(x, y))
        drawText(figure, WheelColors.Ink, Offset(x, y + name.size.height))
    }

    /** The distance, the month and its trips on one line. */
    private fun monthLine(area: DpRect) {
        val month = overview.month
        val x = area.left.toPx()
        val right = area.right.toPx()
        val figure = measurer.measure(withSmallUnits(month.distance), WheelType.Figure.copy(fontSize = 21.sp, lineHeight = 25.sp), maxLines = 1)
        val y = (area.top + area.height / 2).toPx() - figure.size.height / 2f
        val baseline = y + figure.firstBaseline
        drawText(figure, WheelColors.Ink, Offset(x, y))
        val nameLeft = x + figure.size.width + 8.dp.toPx()
        val name = measure(month.name, small, right - nameLeft)
        drawText(name, WheelColors.Muted, Offset(nameLeft, baseline - name.firstBaseline))
        val room = right - nameLeft - name.size.width - 12.dp.toPx()
        val driven = measure(fitting(month.time.map { "${month.trips} · $it" } + month.trips, room), small)
        if (driven.size.width <= room) drawText(driven, WheelColors.Muted, Offset(right - driven.size.width, baseline - driven.firstBaseline))
    }

    private fun trip(area: DpRect) {
        val middle = (area.top + area.height / 2).toPx()
        val left = area.left.toPx()
        val trip = overview.middle
        if (trip == null) {
            val text = measure(NO_TRIPS, WheelType.Row, area.width.toPx())
            drawText(text, WheelColors.Muted, Offset(left, middle - text.size.height / 2))
            return
        }
        val side = if (layout.isStacked) minOf(area.height, area.width * 0.38f).toPx() else 40.dp.toPx()
        val corner = Offset(left, middle - side / 2)
        drawRoundRect(OneUiColors.RouteTile, corner, Size(side, side), CornerRadius(minOf(side * 0.375f, 20.dp.toPx())))
        val centre = corner + Offset(side / 2, side / 2)
        if (trip.isRecording) {
            drawCircle(WheelColors.Red, 7.dp.toPx(), centre)
        } else if (trip.hasRoute) {
            drawRoute(placeRoute(trip.route, centre, Size(side * 0.64f, side * 0.64f)), SolidColor(OneUiColors.Teal), if (side > 60.dp.toPx()) 3.dp else 2.2.dp)
        } else {
            val icon = side * 0.5f
            drawIcon(trip.icon, WheelColors.Muted, centre.x - icon / 2, centre.y - icon / 2, icon)
        }
        val x = left + side + 14.dp.toPx()
        val width = area.right.toPx() - x
        if (area.height >= 68.dp && layout.isStacked) {
            val title = shrunk(trip.title, listOf(16f to 2, 14.5f to 2, 13f to 3).map { (size, lines) -> bold.copy(fontSize = size.sp, lineHeight = (size * 1.22f).sp) to lines }, width, (area.height - 38.dp).toPx())
            val lines = listOf(measure(fitting(trip.date, width), small, width), measure(trip.figures.joinToString(" · "), small, width))
            var y = middle - (title.size.height + 3.dp.toPx() + lines.sumOf { it.size.height }) / 2f
            drawText(title, WheelColors.Ink, Offset(x, y))
            y += title.size.height + 3.dp.toPx()
            lines.forEach {
                drawText(it, WheelColors.Muted, Offset(x, y))
                y += it.size.height
            }
            return
        }
        val details = trip.date.map { (listOf(it) + trip.figures).joinToString(" · ") } + trip.figures.joinToString(" · ")
        twoLines(Overview.Line(trip.title, details), x, middle, width, bold, WheelColors.Ink)
    }

    private fun tile(area: DpRect, line: Overview.Line, icon: (Float) -> Unit) {
        drawRoundRect(WheelColors.Well, area.topLeft(), area.pixels(), CornerRadius(18.dp.toPx()))
        val side = 28.dp.toPx()
        val middle = (area.top + area.height / 2).toPx()
        translate((area.left + 9.dp).toPx(), middle - side / 2) { icon(side) }
        twoLines(line, (area.left + 46.dp).toPx(), middle, (area.width - 54.dp).toPx(), bold.copy(fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold), WheelColors.Ink)
    }
}
