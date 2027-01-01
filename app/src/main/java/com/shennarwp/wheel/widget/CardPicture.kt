package com.shennarwp.wheel.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.ui.components.drawParkingSign
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

private val Edge = 10.dp
private val Gap = 8.dp
private val Corner = 16.dp

/** Each part is a card. The month is beside the last trip, or above it in a narrow widget. */
internal fun cardLayout(overview: Overview, size: DpSize, scale: Float): OverviewLayout {
    val right = size.width - Edge
    val bottom = size.height - Edge
    val isStacked = size.width < 250.dp && size.height >= 150.dp * scale
    val month = if (isStacked) DpRect(Edge, Edge, right, Edge + 54.dp * scale) else null
    val top = if (month == null) Edge else month.bottom + Gap
    val row = 50.dp * scale
    val extras = overview.extras().takeIf { bottom - top - row - Gap >= 72.dp * scale }.orEmpty()
    val upperEnd = if (extras.isEmpty()) bottom else bottom - row - Gap
    val middle = Edge + maxOf((right - Edge - Gap) * 0.375f, minOf(96.dp * scale, (right - Edge) / 2))
    val width = (right - Edge - Gap * (extras.size - 1).coerceAtLeast(0)) / extras.size.coerceAtLeast(1)
    val parts = buildMap {
        put(OverviewPart.MONTH, month ?: DpRect(Edge, Edge, middle, upperEnd))
        put(OverviewPart.MIDDLE, DpRect(if (isStacked) Edge else middle + Gap, top, right, upperEnd))
        extras.forEachIndexed { index, part ->
            val left = Edge + (width + Gap) * index
            put(part, DpRect(left, bottom - row, left + width, bottom))
        }
    }
    return OverviewLayout(size, parts, isStacked)
}

/** Flat cards for the modern designs, which differ from each other only in their colours. */
internal class CardPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : OverviewPainter(overview, layout, measurer, draw) {
    override val small = WheelType.Caption.copy(fontSize = 12.5.sp, lineHeight = 17.sp)
    private val medium = small.copy(fontWeight = FontWeight.Medium)
    private val card = if (ClusterStyle.isLight) WheelColors.Panel else Color(0xFF1C2021)

    override fun paint() {
        drawRoundRect(if (ClusterStyle.isLight) WheelColors.Well else WheelColors.Background, cornerRadius = CornerRadius(24.dp.toPx()))
        val line = 1.dp.toPx()
        drawRoundRect(WheelColors.PanelBorder, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(24.dp.toPx()), Stroke(line))
        layout.parts.forEach { (part, area) ->
            drawRoundRect(if (part == OverviewPart.MONTH) ModernColors.Filled else card, area.topLeft(), area.pixels(), CornerRadius(Corner.toPx()))
            when (part) {
                OverviewPart.MONTH -> if (layout.isStacked) {
                    monthInTwoLines(DpRect(area.left + 13.dp, area.top + 5.dp, area.right - 13.dp, area.bottom - 4.dp), WheelType.Figure, Color.White, Pale)
                } else {
                    month(area)
                }
                OverviewPart.MIDDLE -> trip(area)
                OverviewPart.PARKED -> overview.parked?.let { row(area, it) { side -> drawParkingSign(side) } }
                OverviewPart.REMINDER -> overview.reminder?.let {
                    row(area, it) { side ->
                        drawRoundRect(ModernColors.Tonal, size = Size(side, side), cornerRadius = CornerRadius(side * 0.32f))
                        drawIcon(WheelIcons.Bell, WheelColors.Accent, side * 0.17f, side * 0.16f, side * 0.66f)
                    }
                }
            }
        }
    }

    private fun row(area: DpRect, line: Overview.Line, icon: DrawScope.(Float) -> Unit) {
        val side = 32.dp.toPx()
        val middle = (area.top + area.height / 2).toPx()
        translate((area.left + 9.dp).toPx(), middle - side / 2) { icon(side) }
        twoLines(line, (area.left + 50.dp).toPx(), middle, (area.width - 58.dp).toPx(), WheelType.RowBold.copy(fontSize = 14.sp, lineHeight = 18.sp), WheelColors.Ink)
    }

    private fun month(area: DpRect) {
        val month = overview.month
        val x = area.left.toPx() + 13.dp.toPx()
        val width = area.width.toPx() - 24.dp.toPx()
        val name = measure(month.name, medium, width)
        val (number, unit) = month.distance.split(' ', limit = 2).let { it.first() to it.getOrElse(1) { "" } }
        val gap = 5.dp.toPx()
        val figures = listOf(33, 31, 28, 25, 22, 19).map { size ->
            val figure = WheelType.Figure.copy(lineHeight = (size * 1.1f).sp)
            measure(number, figure.copy(fontSize = size.sp)) to measure(unit, figure.copy(fontSize = (size * 0.48f).sp, fontWeight = FontWeight.Medium))
        }
        val (figure, km) = figures.firstOrNull { (figure, km) -> figure.size.width + gap + km.size.width <= width } ?: figures.last()
        val trips = measure(month.trips, medium, width)
        val time = measure(fitting(month.time, width), small, width)
        val texts = listOf(name to Pale, figure to Color.White, trips to Color.White, time to Color.White)
        // A low card leaves out the time.
        val room = area.height.toPx() - 14.dp.toPx()
        val shown = if (texts.sumOf { it.first.size.height } <= room) texts else texts.dropLast(1)
        var y = area.top.toPx() + (area.height.toPx() - shown.sumOf { it.first.size.height }) / 2
        shown.forEach { (text, color) ->
            if (text === figure) drawText(km, Pale, Offset(x + figure.size.width + gap, y + figure.firstBaseline - km.firstBaseline))
            drawText(text, color, Offset(x, y))
            y += text.size.height
        }
    }

    private fun trip(area: DpRect) {
        val x = area.left.toPx() + 13.dp.toPx()
        val width = area.width.toPx() - 24.dp.toPx()
        val height = area.height.toPx()
        val top = area.top.toPx()
        val trip = overview.middle
        if (trip == null) {
            val text = measure(NO_TRIPS, WheelType.Row, width)
            drawText(text, WheelColors.Muted, Offset(x, top + (height - text.size.height) / 2))
            return
        }
        val inset = 7.dp.toPx()
        val titleStyles = listOf(17 to 1, 15 to 1, 14 to 2, 12 to 2).map { (size, lines) -> WheelType.RowBold.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp) to lines }
        val date = measure(fitting(trip.date, width), small, width)
        val figures = measure(fitting(listOf(trip.figures.joinToString(", "), trip.figures.firstOrNull().orEmpty()), width, medium), medium, width)
        val showsDate = height - 2 * inset >= date.size.height + figures.size.height + 20.sp.toPx()
        val others = figures.size.height + if (showsDate) date.size.height else 0
        val title = shrunk(trip.title, titleStyles, width, height - 2 * inset - others)
        val textHeight = title.size.height + others

        // The route is above the text, if there is room.
        val picture = height - textHeight - 2 * inset
        val hasPicture = (trip.hasRoute || trip.isRecording) && picture >= 34.dp.toPx()
        var y = top + if (hasPicture) picture + inset else (height - textHeight) / 2
        if (hasPicture) {
            val band = Rect(area.left.toPx(), top, area.right.toPx(), top + picture)
            val corner = CornerRadius(Corner.toPx())
            clipPath(Path().apply { addRoundRect(RoundRect(band, topLeft = corner, topRight = corner)) }) {
                drawRect(ModernColors.Tonal, band.topLeft, band.size)
            }
            if (trip.isRecording) drawCircle(WheelColors.Red, picture * 0.22f, band.center) else route(trip.route, band)
        }
        drawText(title, WheelColors.Ink, Offset(x, y))
        y += title.size.height
        if (showsDate) {
            drawText(date, WheelColors.Muted, Offset(x, y))
            y += date.size.height
        }
        drawText(figures, WheelColors.Ink, Offset(x, y))
    }

    private fun route(route: List<List<GeoPoint>>, band: Rect) {
        val placed = placeRoute(route, band.center, Size(band.width - 40.dp.toPx(), band.height - 18.dp.toPx()))
        drawRoute(placed, SolidColor(WheelColors.Route), 3.dp)
        val first = placed.first().first()
        val last = placed.last().last()
        drawCircle(WheelColors.Route, 5.dp.toPx(), first)
        drawCircle(card, 2.8.dp.toPx(), first)
        drawCircle(card, 6.2.dp.toPx(), last)
        drawCircle(WheelColors.Route, 4.6.dp.toPx(), last)
    }

    private companion object {
        /** On the card of the month. */
        val Pale = Color.White.copy(alpha = 0.86f)
    }
}
