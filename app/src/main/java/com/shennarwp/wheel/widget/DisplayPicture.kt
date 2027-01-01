package com.shennarwp.wheel.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.ui.components.R50Colors
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.WheelIcons

/** The chrome edge and the dark gap around the screen. */
private val Rim = 5.dp
private val Inset = 12.dp

/** The letters on the screen, by day and after sunset. */
internal fun screenInk(isLit: Boolean) = if (isLit) R50Colors.NightDigits else R50Colors.Digits

/** Letters of dots that glow a little in their [ink]. */
internal fun Density.displayStyle(size: Float, ink: Color) =
    TextStyle(fontFamily = DisplayFont, fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontFeatureSettings = "\"kern\" 0", shadow = Shadow(ink.copy(alpha = 0.55f), blurRadius = 5.dp.toPx()))

/** A screen like the one in the speedometer of the R50 over the whole size: nearly black by day, and lit unevenly by two bulbs after sunset. */
internal fun DrawScope.drawScreen(corner: Dp, isLit: Boolean) {
    fun plate(inset: Dp, brush: Brush, alpha: Float = 1f) = inset.toPx().let {
        drawRoundRect(brush, Offset(it, it), Size(size.width - 2 * it, size.height - 2 * it), CornerRadius((corner.toPx() - it).coerceAtLeast(0f)), alpha = alpha)
    }
    plate(0.dp, Brush.linearGradient(0f to Color(0xFFFDFDFD), 0.2f to Color(0xFF8B8E92), 0.4f to Color(0xFFE7E8EA), 0.62f to Color(0xFF55585C), 0.8f to Color(0xFFD9DBDD), 1f to Color(0xFF66696D)))
    plate(2.5.dp, SolidColor(Color(0xFF0A0605)))
    plate(Rim - 1.dp, Brush.verticalGradient(if (isLit) listOf(Color(0xFF9E1C07), Color(0xFFC62E0C)) else listOf(Color(0xFF1C0503), Color(0xFF2A0805))))
    if (isLit) for ((x, power) in listOf(0.26f to 0.95f, 0.86f to 0.6f)) {
        val glow = Brush.radialGradient(0f to Color(0xFFFF4E1C), 0.5f to Color(0x80F03C12), 1f to Color(0x00D02C0A), center = Offset(size.width * x, size.height * 0.72f), radius = size.width * 0.42f)
        plate(Rim - 1.dp, glow, power)
    }
    // In the shade of its upper edge.
    plate(Rim - 1.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent), endY = 14.dp.toPx()))
}

/** Three rows on one screen: the month, the last trip and the rest. */
internal fun displayLayout(overview: Overview, size: DpSize, scale: Float) =
    screenLayout(overview, size, DpRect(Rim, Rim + 3.dp, size.width - Rim, size.height - Rim - 1.dp), scale)

/** The small screen in the speedometer of the R50, as large as the widget. */
internal class DisplayPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : OverviewPainter(overview, layout, measurer, draw) {
    private val ink = screenInk(overview.isLit)
    private val muted = ink.copy(alpha = 0.8f)
    override val small = style(13f)

    private fun style(size: Float) = displayStyle(size, ink)

    override fun paint() {
        drawScreen(22.dp, overview.isLit)
        val month = layout.parts.getValue(OverviewPart.MONTH)
        val trip = layout.parts.getValue(OverviewPart.MIDDLE)
        monthInTwoLines(DpRect(month.left + Inset, month.top + 1.dp, month.right - Inset, month.bottom - 1.dp), style(18f), ink, muted)
        line(trip.top)
        trip(trip)
        val extras = overview.extras().mapNotNull { part -> layout.parts[part]?.let { part to it } }
        if (extras.isNotEmpty()) line(trip.bottom)
        extras.forEach { (part, area) -> extra(part, area, isFirst = area.left == trip.left, isLast = area.right == trip.right) }
    }

    /** A row of dots over the whole width. */
    private fun line(y: Dp) {
        val dot = 1.5.dp.toPx()
        var x = (Rim + Inset).toPx()
        while (x < size.width - (Rim + Inset).toPx()) {
            drawRect(ink, Offset(x, y.toPx() - dot / 2), Size(dot, dot), alpha = 0.55f)
            x += 2 * dot
        }
    }

    private fun trip(area: DpRect) {
        val top = area.top + 6.dp
        val bottom = area.bottom - 6.dp
        val trip = overview.middle
        val middle = ((top + bottom) / 2).toPx()
        if (trip == null) {
            val text = measure(NO_TRIPS, style(17f), (area.width - Inset * 2).toPx())
            drawText(text, ink, Offset((area.left + Inset).toPx(), middle - text.size.height / 2))
            return
        }
        val hasPicture = (trip.isRecording || trip.hasRoute) && area.width >= 230.dp
        val side = if (hasPicture) minOf(bottom - top, 70.dp) else 0.dp
        if (hasPicture) {
            val left = area.left + Inset - 2.dp
            val picture = DpRect(left, (top + bottom - side) / 2, left + side, (top + bottom + side) / 2)
            if (trip.isRecording) pixelDot(picture, ink, RoutePixel) else pixelRoute(trip.route, picture, ink, RoutePixel)
        }
        val left = (area.left + Inset + if (hasPicture) side + 10.dp else 0.dp).toPx()
        val room = (area.right - Inset).toPx() - left

        // The date is above the names, and the figures are below them. A low screen leaves out the date, then the figures.
        val figureStyle = listOf(16f, 14.5f, 13f).map { style(it) }
            .firstOrNull { style -> trip.figures.sumOf { measure(it, style).size.width } + (trip.figures.size - 1) * 12.dp.toPx() <= room } ?: small
        val figures = trip.figures.map { measure(it, figureStyle, room) }
        val figuresHeight = figures.maxOfOrNull { it.size.height } ?: 0
        val date = measure(fitting(trip.date, room), small, room)
        val height = (bottom - top).toPx()
        val least = 20.sp.toPx()
        val showsFigures = figures.isNotEmpty() && height >= figuresHeight + least
        val showsDate = height >= (if (showsFigures) figuresHeight else 0) + date.size.height + least
        val upper = top.toPx() + if (showsDate) date.size.height else 0
        val lower = bottom.toPx() - if (showsFigures) figuresHeight else 0
        if (showsDate) drawText(date, muted, Offset(left, top.toPx()))
        val title = shrunk(trip.title, listOf(19f to 1, 17f to 1, 15.5f to 1, 15.5f to 2, 14f to 2, 12.5f to 2, 11.5f to 2).map { (size, lines) -> style(size) to lines }, room, lower - upper)
        drawText(title, ink, Offset(left, (upper + lower - title.size.height) / 2))
        if (!showsFigures) return
        figures.forEachIndexed { index, text ->
            val x = if (index == 0) left else left + room - text.size.width
            if (index == 0 || index == figures.lastIndex) drawText(text, ink, Offset(x, bottom.toPx() - text.size.height))
        }
    }

    private fun extra(part: OverviewPart, area: DpRect, isFirst: Boolean, isLast: Boolean) {
        val entry = (if (part == OverviewPart.PARKED) overview.parked else overview.reminder) ?: return
        val left = area.left + if (isFirst) Inset else 4.dp
        val side = 21.dp.toPx()
        val middle = (area.top + area.height / 2).toPx()
        if (part == OverviewPart.PARKED) parkingSign(Offset(left.toPx(), middle - side / 2), side) else drawIcon(WheelIcons.Bell, ink, left.toPx(), middle - side / 2, side)
        val start = left + 28.dp
        twoLines(entry, start.toPx(), middle, (area.right - (if (isLast && area.width > 130.dp) Inset else 6.dp) - start).toPx(), style(14f), ink, muted)
    }

    /** In the only colour that the screen has. */
    private fun parkingSign(at: Offset, side: Float) {
        drawRoundRect(ink, at, Size(side, side), CornerRadius(side * 0.16f))
        val letter = measure("P", style(17f).copy(shadow = null, fontSize = (side * 0.95f).toSp()))
        drawText(letter, if (overview.isLit) Color(0xFFB92A0A) else Color(0xFF230604), Offset(at.x + (side - letter.size.width) / 2, at.y + side * 0.84f - letter.firstBaseline))
    }

    private companion object {
        val RoutePixel = 2.dp
    }
}
