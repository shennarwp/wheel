package com.shennarwp.wheel.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.ui.components.drawGlassScreen
import com.shennarwp.wheel.ui.components.drawGlossBar
import com.shennarwp.wheel.ui.theme.DialFont
import com.shennarwp.wheel.ui.theme.ScreenFont
import com.shennarwp.wheel.ui.theme.WheelColors

/** Around the frame there is some space for its shadow, and inside of it is the screen. */
private val Outside = 3.dp
private val Border = 9.dp

private val Corner = 20.dp

/** The month in a bar at the top, the last trip in rows below it, and the rest in a bar at the bottom. */
internal fun menuLayout(overview: Overview, size: DpSize, scale: Float) =
    screenLayout(overview, size, DpRect(Border, Border, size.width - Border, size.height - Border), scale)

/** The chrome frame around its [screen], which is enlarged so that each [pixel] of it can be seen. */
internal fun DrawScope.drawMenu(screen: ImageBitmap, pixel: Int) {
    inset(Outside.toPx()) { drawGlassScreen(Corner - Outside) }
    val border = Border.toPx()
    val glass = RoundRect(border, border, size.width - border, size.height - border, CornerRadius((Corner - Border).toPx()))
    clipPath(Path().apply { addRoundRect(glass) }) {
        drawImage(screen, dstSize = IntSize(screen.width * pixel, screen.height * pixel), filterQuality = FilterQuality.None)
    }
}

/** A menu on the screen of the W212. */
internal class MenuPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : ScreenPainter(overview, layout, measurer, draw) {
    override val small = plain(12.5f)

    /** The slanted letters of the dials for the trip. */
    private fun slanted(size: Float) = TextStyle(fontFamily = DialFont, fontSize = size.sp, lineHeight = (size * 1.2f).sp)

    private fun plain(size: Float) = TextStyle(fontFamily = ScreenFont, fontSize = size.sp, lineHeight = (size * 1.27f).sp)

    override fun paint() {
        val month = layout.parts.getValue(OverviewPart.MONTH)
        bar(month, isLit = true)
        monthInTwoLines(DpRect(month.left + 11.dp, month.top + 2.dp, month.right - 11.dp, month.bottom - 4.dp), plain(18f).copy(fontWeight = FontWeight.Bold), muted = Color(0xFFE4EAE8))
        trip(layout.parts.getValue(OverviewPart.MIDDLE))
        menu(plain(14.5f), Color.White, Color(0xFFC9D0D2)) { bar(it, isLit = false) }
    }

    private fun within(area: Size, block: DrawScope.() -> Unit) {
        val old = drawContext.size
        drawContext.size = area
        block()
        drawContext.size = old
    }

    private fun bar(area: DpRect, isLit: Boolean) {
        val size = area.pixels()
        translate(area.left.toPx(), area.top.toPx()) { this@MenuPainter.within(size) { drawGlossBar(isLit) } }
    }

    private fun trip(area: DpRect) {
        val left = area.left.toPx()
        val width = area.width.toPx()
        val top = area.top.toPx()
        val bottom = area.bottom.toPx()
        fun row(from: Float, to: Float, vararg stops: Pair<Float, Color>) = drawRect(Brush.verticalGradient(*stops, startY = from, endY = to), Offset(left, from), Size(width, to - from))
        fun line(y: Float) = drawRect(Color.White, Offset(left, y), Size(width, 1.dp.toPx()), alpha = 0.2f)

        val trip = overview.middle
        val start = left + 12.dp.toPx()
        val room = width - 24.dp.toPx()
        if (trip == null) {
            val text = measure(NO_TRIPS, slanted(18f), room)
            drawText(text, Color.White, Offset(start, (top + bottom - text.size.height) / 2))
            return
        }
        // A low screen leaves out the row with the date, and then the one with the figures.
        val height = bottom - top
        val side = 24.sp.toPx()
        val title = 30.sp.toPx()
        val hasFigures = trip.figures.isNotEmpty() && height >= title + side
        val hasDate = height >= title + 2 * side
        val upper = if (hasDate) top + height * 0.28f else top
        val lower = if (hasFigures) bottom - height * (if (hasDate) 0.28f else 0.4f) else bottom
        if (hasDate) row(top, upper, 0f to Color(0xFF737C7B), 1f to Color(0xFF4A5251))
        row(upper, lower, 0f to Color(0xFF4A5251), 0.3f to Color(0xFF242829), 0.32f to Color(0xFF0A0B0C), 1f to Color(0xFF0A0B0C))
        if (hasFigures) row(lower, bottom, 0f to Color(0xFF0D0E0F), 1f to Color(0xFF34393A))

        fun drawIn(text: TextLayoutResult, x: Float, from: Float, to: Float, color: Color = Color.White) = drawText(text, color, Offset(x, (from + to - text.size.height) / 2))
        if (hasDate) {
            line(upper)
            drawIn(measure(fitting(trip.date, room, slanted(15.5f)), slanted(15.5f), room), start, top, upper, Color(0xFFE9EEED))
        }
        val hasPicture = (trip.isRecording || trip.hasRoute) && area.width >= 230.dp
        val picture = if (hasPicture) minOf(lower - upper - 10.dp.toPx(), 40.dp.toPx()) else 0f
        if (hasPicture) {
            val middle = Offset(start + picture / 2, (upper + lower) / 2)
            if (trip.isRecording) drawCircle(WheelColors.Route, picture * 0.24f, middle) else drawRoute(placeRoute(trip.route, middle, Size(picture, picture)), SolidColor(WheelColors.Route), 2.8.dp)
        }
        val beside = if (hasPicture) picture + 12.dp.toPx() else 0f
        val styles = listOf(25f to 1, 22f to 1, 19f to 1, 17f to 1, 15f to 2, 13.5f to 2, 12f to 2).map { (size, lines) -> slanted(size) to lines }
        drawIn(shrunk(trip.title, styles, room - beside, lower - upper), start + beside, upper, lower)
        if (!hasFigures) return
        line(lower)
        val figures = trip.figures.map { measure(it, slanted(16.5f), room) }
        drawIn(figures.first(), start, lower, bottom)
        if (figures.size > 1 && figures.sumOf { it.size.width } + 12.dp.toPx() <= room) drawIn(figures.last(), start + room - figures.last().size.width, lower, bottom)
    }
}
