package com.shennarwp.wheel.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.ui.components.drawParkingSign
import com.shennarwp.wheel.ui.theme.ScreenFont
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons

/** The width of the frame around the screen. */
private val Frame = 12.dp

/** The letters of the screens in the car, which are a little narrow. */
internal fun screenStyle(size: Float, isBold: Boolean = false) = TextStyle(
    fontFamily = ScreenFont,
    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
    fontSize = (size * 1.09f).sp,
    lineHeight = (size * 1.27f).sp,
    letterSpacing = 0.25.sp,
    textGeometricTransform = TextGeometricTransform(scaleX = 0.95f),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    // Otherwise each letter starts at a whole pixel, which are too coarse for that.
    textMotion = TextMotion.Animated,
)

/** The month is in the status bar at the top, the last trip on the scale of the tuner, and the rest in the menu at the bottom. */
internal fun tunerLayout(overview: Overview, size: DpSize, scale: Float) =
    screenLayout(overview, size, DpRect(Frame, Frame, size.width - Frame, size.height - Frame), scale)

/** Three rows on a [screen]: the month, the last trip and a menu with the rest. */
internal fun screenLayout(overview: Overview, size: DpSize, screen: DpRect, scale: Float): OverviewLayout {
    val top = screen.top + 42.dp * scale
    val menu = 44.dp * scale
    val extras = overview.extras().takeIf { screen.bottom - top - menu >= 48.dp * scale }.orEmpty()
    val width = screen.width / extras.size.coerceAtLeast(1)
    val menuTop = if (extras.isEmpty()) screen.bottom else screen.bottom - menu
    val parts = buildMap {
        put(OverviewPart.MONTH, DpRect(screen.left, screen.top, screen.right, top))
        put(OverviewPart.TRIP, DpRect(screen.left, top, screen.right, menuTop))
        extras.forEachIndexed { index, part -> put(part, DpRect(screen.left + width * index, menuTop, screen.left + width * (index + 1), screen.bottom)) }
    }
    return OverviewLayout(size, parts)
}

/** For the screens with coarse pixels, whose rows are those of a [screenLayout]. */
internal abstract class ScreenPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : OverviewPainter(overview, layout, measurer, draw) {
    /** Below the last trip, on a [face] that gets its height. */
    protected fun menu(style: TextStyle, ink: Color, muted: Color, face: (DpRect) -> Unit) {
        val trip = layout.parts.getValue(OverviewPart.TRIP)
        val entries = overview.extras().mapNotNull { part -> layout.parts[part]?.let { part to it } }
        if (entries.isEmpty()) return
        face(DpRect(trip.left, trip.bottom, trip.right, entries.first().second.bottom))
        entries.forEach { (part, area) ->
            if (area.left > trip.left) drawRect(Color.White, Offset(area.left.toPx(), (area.top + 6.dp).toPx()), Size(1.dp.toPx(), (area.height - 12.dp).toPx()), alpha = 0.25f)
            val entry = (if (part == OverviewPart.PARKED) overview.parked else overview.reminder) ?: return@forEach
            val side = 23.dp.toPx()
            val middle = (area.top + area.height / 2).toPx()
            translate((area.left + 9.dp).toPx(), middle - side / 2) {
                if (part == OverviewPart.PARKED) drawParkingSign(side) else drawIcon(WheelIcons.Bell, ink, 0f, 0f, side)
            }
            twoLines(entry, (area.left + 40.dp).toPx(), middle, (area.width - 46.dp).toPx(), style, ink, muted)
        }
    }
}

/** The frame of the radio, with its [screen] enlarged so that each [pixel] of it can be seen. */
internal fun DrawScope.drawTuner(screen: ImageBitmap, pixel: Int) {
    fun face(brush: Brush, inset: Float, corner: Float) =
        drawRoundRect(brush, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(corner))
    face(Brush.verticalGradient(0f to Color(0xFFF4F5F5), 0.45f to Color(0xFF8B8E90), 0.55f to Color(0xFF55585A), 1f to Color(0xFFC9CCCD)), 0f, 20.dp.toPx())
    face(Brush.verticalGradient(listOf(Color(0xFF4A4C4E), Color(0xFF343638), Color(0xFF28292B))), 1.5.dp.toPx(), 18.5.dp.toPx())
    face(SolidColor(Color(0xFF060607)), 7.5.dp.toPx(), 9.dp.toPx())
    val frame = Frame.toPx()
    val glass = Rect(frame, frame, size.width - frame, size.height - frame)
    clipPath(Path().apply { addRoundRect(RoundRect(glass, CornerRadius(5.dp.toPx()))) }) {
        drawImage(screen, dstSize = IntSize(screen.width * pixel, screen.height * pixel), filterQuality = FilterQuality.None)
        val shine = Brush.linearGradient(0f to Color.White.copy(alpha = 0.09f), 0.42f to Color.White.copy(alpha = 0.02f), 0.43f to Color.Transparent, start = glass.topLeft, end = glass.bottomRight)
        drawRect(shine, glass.topLeft, glass.size)
    }
}

/** The radio page on the screen of an early W204. */
internal class TunerPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : ScreenPainter(overview, layout, measurer, draw) {
    override val small = screenStyle(12.5f)

    override fun paint() {
        val month = layout.parts.getValue(OverviewPart.MONTH)
        val trip = layout.parts.getValue(OverviewPart.TRIP)
        drawRect(Color(0xFF050508))
        monthInTwoLines(DpRect(month.left + 10.dp, month.top + 3.dp, month.right - 10.dp, month.bottom - 2.dp), screenStyle(18f, isBold = true))
        tuner(trip)
        menu(screenStyle(14f, isBold = true), WheelColors.Ink, Color(0xFFD0CFCB)) {
            face(it)
            line(trip.bottom.toPx())
        }
        line(trip.top.toPx())
    }

    /** Over the whole width. */
    private fun line(y: Float, alpha: Float = 1f) = drawRect(WheelColors.Ink, Offset(0f, y), Size(size.width, 1.dp.toPx()), alpha)

    /** Hatched metal behind the menu. */
    private fun face(area: DpRect) {
        val at = area.topLeft()
        val whole = area.pixels()
        drawRect(Brush.verticalGradient(listOf(Color(0xFF6D6A68), Color(0xFF413F40)), startY = at.y, endY = at.y + whole.height), at, whole)
        clipRect(at.x, at.y, at.x + whole.width, at.y + whole.height) {
            var x = at.x
            while (x < at.x + whole.width + whole.height) {
                drawLine(Color.White, Offset(x, at.y), Offset(x - whole.height, at.y + whole.height), 1.dp.toPx(), alpha = 0.05f)
                x += 5.dp.toPx()
            }
        }
    }

    private fun tuner(area: DpRect) {
        val at = area.topLeft()
        val whole = area.pixels()
        drawRect(Brush.verticalGradient(listOf(Color(0xFF14162A), Color(0xFF0B0C18)), startY = at.y, endY = at.y + whole.height), at, whole)
        val trip = overview.trip
        if (trip == null) {
            val text = measure(NO_TRIPS, screenStyle(16f), whole.width - 20.dp.toPx())
            drawText(text, WheelColors.Ink, Offset(at.x + 10.dp.toPx(), at.y + (whole.height - text.size.height) / 2))
            return
        }

        // The rows are the stations next to each other on the scale. A low screen leaves out the one with the date.
        val hasDate = whole.height >= 78.sp.toPx()
        val firstEnd = if (hasDate) at.y + whole.height * 0.29f else at.y
        val titleEnd = at.y + whole.height * if (hasDate) 0.68f else 0.6f
        if (hasDate) line(firstEnd, 0.13f)
        line(titleEnd, 0.13f)
        val hasPicture = (trip.hasRoute || trip.id == null) && area.width >= 230.dp
        val needle = at.x + if (hasPicture) whole.width * 0.29f else 6.dp.toPx()
        if (hasPicture) {
            val middle = Offset((at.x + needle) / 2, at.y + whole.height / 2)
            val room = Size(needle - at.x - 24.dp.toPx(), whole.height - 24.dp.toPx())
            if (trip.id == null) {
                drawCircle(WheelColors.Red, minOf(room.width, room.height) * 0.24f, middle)
            } else {
                val placed = placeRoute(trip.route, middle, room)
                drawRoute(placed, SolidColor(Color(0xFFC9CBD8)), 2.4.dp)
                listOf(placed.first().first(), placed.last().last()).forEach {
                    drawCircle(Color(0xFF0B0C14), 4.2.dp.toPx(), it)
                    drawCircle(WheelColors.Ink, 3.2.dp.toPx(), it)
                }
            }
        }
        drawRect(Color(0xFFFF6A1F), Offset(needle, at.y), Size(3.dp.toPx(), whole.height))
        drawRect(Color(0xFFFFC9A0), Offset(needle, at.y), Size(1.dp.toPx(), whole.height))

        val start = needle + 11.dp.toPx()
        val room = at.x + whole.width - 8.dp.toPx() - start
        val title = shrunk(trip.title, listOf(21f to 1, 18f to 1, 16f to 1, 14f to 2, 12.5f to 2).map { (size, lines) -> screenStyle(size, isBold = true) to lines }, room, titleEnd - firstEnd)
        drawText(title, WheelColors.Ink, Offset(start, (firstEnd + titleEnd - title.size.height) / 2))
        if (hasDate) stations(listOf(fitting(trip.date, room - 40.dp.toPx(), screenStyle(14f))), start + 26.dp.toPx(), room - 26.dp.toPx(), at.y, firstEnd)
        stations(trip.figures, start + 8.dp.toPx(), room - 8.dp.toPx(), titleEnd, at.y + whole.height)
    }

    /** The [texts] next to each other, each behind a dot. */
    private fun stations(texts: List<String>, x: Float, room: Float, top: Float, bottom: Float) {
        val dot = 10.dp.toPx()
        val sizes = listOf(14.5f, 13f, 11.5f).map { size -> texts.map { measure(it, screenStyle(size)) } }
        val shown = sizes.firstOrNull { line -> line.sumOf { it.size.width } + line.size * dot + (line.size - 1) * dot <= room } ?: sizes.last().take(1)
        val step = if (shown.size < 2) 0f else maxOf(shown[0].size.width + 2 * dot, minOf(room * 0.5f, room - dot - shown[1].size.width))
        shown.forEachIndexed { index, text ->
            val left = x + step * index
            val middle = (top + bottom) / 2
            drawRect(Color(0xFFA9AAA8), Offset(left, middle), Size(2.dp.toPx(), 2.dp.toPx()))
            drawText(text, Color(0xFFD8D9DE), Offset(left + dot, middle - text.size.height / 2f))
        }
    }
}
