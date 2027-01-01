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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.ui.theme.Arimo
import com.shennarwp.wheel.ui.theme.WheelColors
import kotlin.math.roundToInt

private val Side = 12.dp
private val Top = 21.dp
private val Bottom = 11.dp

private fun comandStyle(size: Float, isBold: Boolean = false) = TextStyle(
    fontFamily = Arimo,
    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = (size * 1.25f).sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    textMotion = TextMotion.Animated,
)

internal fun comandLayout(overview: Overview, size: DpSize, scale: Float) =
    screenLayout(overview, size, DpRect(Side, Top, size.width - Side, size.height - Bottom), scale)

/** The black radio in its [wood], with its [screen] enlarged so that each [pixel] of it can be seen. */
internal fun DrawScope.drawComand(screen: ImageBitmap, pixel: Int, wood: ImageBitmap) {
    val whole = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(22.dp.toPx()))) }
    clipPath(whole) {
        val scale = maxOf(size.width / wood.width, size.height / wood.height)
        val shown = IntSize((wood.width * scale).roundToInt(), (wood.height * scale).roundToInt())
        drawImage(wood, dstOffset = IntOffset(((size.width - shown.width) / 2).roundToInt(), ((size.height - shown.height) / 2).roundToInt()), dstSize = shown)
        val lacquer = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.7f), 0.25f to Color.White.copy(alpha = 0.12f), 1f to Color.Transparent, endY = 15.dp.toPx())
        drawRect(lacquer, size = Size(size.width, 15.dp.toPx()))
    }
    val left = 5.dp.toPx()
    val top = 15.dp.toPx()
    val body = Brush.verticalGradient(0f to Color(0xFF3A3B3D), 0.08f to Color(0xFF1C1D1F), 1f to Color(0xFF0D0E0F), startY = top)
    drawRoundRect(body, Offset(left, top), Size(size.width - 2 * left, size.height - top - left), CornerRadius(14.dp.toPx()))
    val rim = 2.dp.toPx()
    val glass = RoundRect(Side.toPx(), Top.toPx(), size.width - Side.toPx(), size.height - Bottom.toPx(), CornerRadius(3.dp.toPx()))
    drawRoundRect(Color(0xFF020203), Offset(glass.left - rim, glass.top - rim), Size(glass.width + 2 * rim, glass.height + 2 * rim), CornerRadius(5.dp.toPx()))
    clipPath(Path().apply { addRoundRect(glass) }) {
        drawImage(screen, dstSize = IntSize(screen.width * pixel, screen.height * pixel), filterQuality = FilterQuality.None)
    }
}

/** The pale screen in the W220, with its dark blue menu. */
internal class ComandPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : ScreenPainter(overview, layout, measurer, draw) {
    override val small = comandStyle(12.5f)

    override fun paint() {
        val month = layout.parts.getValue(OverviewPart.MONTH)
        val trip = layout.parts.getValue(OverviewPart.MIDDLE)
        fun face(area: DpRect, top: Color, bottom: Color) =
            drawRect(Brush.verticalGradient(listOf(top, bottom), startY = area.top.toPx(), endY = area.bottom.toPx()), area.topLeft(), area.pixels())
        face(month, Color(0xFF8FBBE0), Color(0xFFD2E4EE))
        monthInTwoLines(DpRect(month.left + 10.dp, month.top + 3.dp, month.right - 10.dp, month.bottom - 3.dp), comandStyle(17f, isBold = true), Ink, Color(0xFF46608F))
        face(trip, Color(0xFFF3F8FA), Color(0xFFD3E2EA))
        trip(trip)
        drawRect(Ink, trip.topLeft(), Size(trip.width.toPx(), 1.dp.toPx()))
        menu(comandStyle(13.5f, isBold = true), Color(0xFFF4F7FF), Color(0xFFB9C9EC)) { face(it, Color(0xFF1D3F8A), Color(0xFF0C1F57)) }
    }

    private fun trip(area: DpRect) {
        val at = area.topLeft()
        val whole = area.pixels()
        val trip = overview.middle
        val hasPicture = trip != null && (trip.hasRoute || trip.isRecording) && area.width >= 230.dp
        val mapWidth = if (hasPicture) whole.width * 0.265f else 0f
        val left = at.x + mapWidth + 10.dp.toPx()
        val right = at.x + whole.width - 10.dp.toPx()
        waves(at, whole)
        if (trip == null) {
            val text = measure(NO_TRIPS, comandStyle(18f), right - left)
            drawText(text, Title, Offset((left + right - text.size.width) / 2, at.y + (whole.height - text.size.height) / 2))
            return
        }
        if (hasPicture) map(trip, at, Size(mapWidth, whole.height))

        val room = right - left
        val sizes = listOf(14f, 13f, 12f, 11f).map { size -> trip.figures.map { measure(it, comandStyle(size, isBold = true)) } }
        val figures = sizes.firstOrNull { line -> line.sumOf { it.size.width } + 10.dp.toPx() * (line.size - 1) <= room } ?: sizes.last().take(1)
        val figuresHeight = figures.maxOfOrNull { it.size.height } ?: 0
        val date = measure(fitting(trip.date, room), small, room)
        val inset = 6.dp.toPx()
        // A low screen leaves out the date.
        val showsDate = whole.height >= date.size.height + figuresHeight + 2 * inset + 24.sp.toPx()
        val titleTop = at.y + if (showsDate) inset + date.size.height else inset / 2
        val titleEnd = at.y + whole.height - figuresHeight - if (showsDate) inset else inset / 2
        if (showsDate) drawText(date, Ink, Offset((left + right - date.size.width) / 2, at.y + inset))
        val title = shrunk(trip.title, listOf(24f to 1, 21f to 1, 18f to 1, 15.5f to 1, 15f to 2, 12.5f to 2).map { (size, lines) -> comandStyle(size) to lines }, room, titleEnd - titleTop)
        // Two lines begin at the left.
        val x = if (title.lineCount > 1) left else (left + right - title.size.width) / 2
        drawText(title, Title, Offset(x, (titleTop + titleEnd - title.size.height) / 2))
        figures.firstOrNull()?.let { drawText(it, Ink, Offset(left, titleEnd)) }
        figures.drop(1).lastOrNull()?.let { drawText(it, Ink, Offset(right - it.size.width, titleEnd)) }
    }

    /** The pale lines behind the text. */
    private fun waves(at: Offset, whole: Size) = clipRect(at.x, at.y, at.x + whole.width, at.y + whole.height) {
        repeat(4) { index ->
            val path = Path().apply {
                moveTo(at.x, at.y + whole.height * (0.5f + index * 0.1f))
                quadraticTo(at.x + whole.width * 0.7f, at.y + whole.height * (0.75f + index * 0.1f), at.x + whole.width, at.y + whole.height * (index * 0.12f - 0.05f))
            }
            drawPath(path, Color(0xFFA9CDE6), alpha = 0.4f, style = Stroke((3f - index * 0.6f).dp.toPx()))
        }
    }

    private fun map(trip: Overview.Middle, at: Offset, whole: Size) {
        drawRect(Color(0xFFC3C8E4), at, whole)
        drawRect(Ink, Offset(at.x + whole.width, at.y), Size(1.dp.toPx(), whole.height))
        val middle = Offset(at.x + whole.width / 2, at.y + whole.height / 2)
        if (trip.isRecording) {
            drawCircle(WheelColors.Red, minOf(whole.width, whole.height) * 0.18f, middle)
            return
        }
        val placed = placeRoute(trip.route, middle, Size(whole.width - 26.dp.toPx(), whole.height - 26.dp.toPx()))
        drawRoute(placed, SolidColor(Color(0xFF16307A)), 2.8.dp)
        val first = placed.first().first()
        drawCircle(Color(0xFF111111), 4.2.dp.toPx(), first)
        drawCircle(Color.White, 3.dp.toPx(), first)
        arrow(placed.flatten(), 0.8.dp, Color(0xFF2F86FF), Color(0xFF2F86FF), Color.White)
    }

    private companion object {
        val Ink = Color(0xFF1B2F6B)
        val Title = Color(0xFF2B5CB0)
    }
}
