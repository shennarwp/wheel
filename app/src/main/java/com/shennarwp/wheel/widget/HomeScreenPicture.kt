package com.shennarwp.wheel.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.ui.components.drawParkingSign
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons

private val Frame = 7.dp
private val Edge = 20.dp

/** A line about the month at the top, the last trip below it, and the rest as apps at the bottom. */
internal fun homeScreenLayout(overview: Overview, size: DpSize, scale: Float): OverviewLayout {
    val right = size.width - Frame
    val bottom = size.height - Frame
    val line = DpRect(Frame, Frame, right, Frame + 25.dp * scale)
    val apps = 82.dp * scale
    if (bottom - line.bottom - apps < 42.dp * scale) {
        return OverviewLayout(size, mapOf(OverviewPart.MONTH to line, OverviewPart.MIDDLE to DpRect(Frame, line.bottom, right, bottom)))
    }
    val shown = (listOf(OverviewPart.MONTH) + overview.extras()).take((size.width / (78.dp * scale)).toInt().coerceAtLeast(1))
    val width = (right - Frame) / shown.size
    val parts = shown.withIndex().associate { (index, part) -> part to DpRect(Frame + width * index, bottom - apps, Frame + width * (index + 1), bottom) }
    return OverviewLayout(size, parts + (OverviewPart.MIDDLE to DpRect(Frame, line.bottom, right, bottom - apps)), monthLine = line)
}

/** The coloured square behind the sign of an app. */
private fun DrawScope.tile(side: Float, top: Color, bottom: Color) {
    val corner = CornerRadius(side * 0.24f)
    drawRoundRect(Brush.verticalGradient(listOf(top, bottom), endY = side), size = Size(side, side), cornerRadius = corner)
    val line = 0.8.dp.toPx()
    drawRoundRect(Color.White, Offset(line / 2, line / 2), Size(side - line, side - line), corner, Stroke(line), alpha = 0.35f)
}

/** The home screen on the display of the W206. */
internal class HomeScreenPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : OverviewPainter(overview, layout, measurer, draw) {
    override val small = screenStyle(12f)

    override fun paint() {
        val aluminium = Brush.linearGradient(0f to Color(0xFFF3F5F6), 0.3f to Color(0xFF9DA3A8), 0.6f to Color(0xFFDFE3E5), 1f to Color(0xFF7F868B))
        drawRoundRect(aluminium, cornerRadius = CornerRadius(21.dp.toPx()))
        val rim = 2.2.dp.toPx()
        drawRoundRect(Color(0xFF040507), Offset(rim, rim), Size(size.width - 2 * rim, size.height - 2 * rim), CornerRadius(19.dp.toPx()))
        val frame = Frame.toPx()
        val glass = Rect(frame, frame, size.width - frame, size.height - frame)
        clipPath(Path().apply { addRoundRect(RoundRect(glass, CornerRadius(14.dp.toPx()))) }) {
            drawRect(Brush.verticalGradient(0f to Color(0xFF02040B), 0.35f to Color(0xFF051233), 0.62f to Color(0xFF0C3277), 0.78f to Color(0xFF2C67B8), 0.8f to Color(0xFF17458F), 1f to Color(0xFF081B45)))
            // The corners are darker.
            drawRect(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0xBF01030A), center = Offset(size.width / 2, size.height * 0.6f), radius = size.width * 0.62f))
        }
        val hasApps = layout.monthLine != null
        monthLine(layout.monthLine ?: layout.parts.getValue(OverviewPart.MONTH), !hasApps)
        trip(layout.parts.getValue(OverviewPart.MIDDLE))
        if (!hasApps) return
        layout.parts.forEach { (part, area) ->
            when (part) {
                OverviewPart.MIDDLE -> Unit
                OverviewPart.MONTH -> app(area, Overview.Line(overview.month.distance, listOf("This month"))) { side ->
                    tile(side, Color(0xFF4A5F86), Color(0xFF16233F))
                    drawIcon(WheelIcons.Dial, Color.White, side * 0.13f, side * 0.13f, side * 0.74f)
                }
                OverviewPart.PARKED -> overview.parked?.let { app(area, it) { side -> drawParkingSign(side) } }
                OverviewPart.REMINDER -> overview.reminder?.let {
                    app(area, it) { side ->
                        tile(side, Color(0xFFFFC24A), Color(0xFFE58606))
                        drawIcon(WheelIcons.Bell, Color.White, side * 0.15f, side * 0.14f, side * 0.7f)
                    }
                }
            }
        }
        val line = Brush.horizontalGradient(listOf(Color.Transparent, Color(0xCCCFE2FF), Color.Transparent), startX = 14.dp.toPx(), endX = size.width - 14.dp.toPx())
        drawRect(line, Offset(14.dp.toPx(), size.height - 15.dp.toPx()), Size(size.width - 28.dp.toPx(), 1.dp.toPx()))
    }

    private fun app(area: DpRect, line: Overview.Line, icon: DrawScope.(Float) -> Unit) {
        val side = 30.dp.toPx()
        val centre = (area.left + area.width / 2).toPx()
        val room = (area.width - 10.dp).toPx()
        val text = shrunk(line.text, listOf(15f, 13.5f, 12f).map { screenStyle(it) to 1 }, room)
        val detail = measure(fitting(line.detail, room), small, room)
        // Above the line at the bottom of the screen.
        val detailTop = (area.bottom - 9.dp).toPx() - detail.size.height
        // The same for all apps, also if the text of one is smaller.
        val textTop = detailTop - measure(line.text, screenStyle(15f), room).size.height
        val top = area.top.toPx()
        translate(centre - side / 2, top + ((textTop - top - side) / 2).coerceAtLeast(0f)) { icon(side) }
        drawText(text, WheelColors.Ink, Offset(centre - text.size.width / 2f, detailTop - text.size.height))
        drawText(detail, Color(0xFFD5E2FA), Offset(centre - detail.size.width / 2f, detailTop))
    }

    private fun monthLine(area: DpRect, showsDistance: Boolean) {
        val month = overview.month
        val left = Edge.toPx()
        val right = size.width - Edge.toPx()
        val bottom = area.bottom.toPx()
        val gap = 10.dp.toPx()
        val name = measure(month.name + if (showsDistance) "  ${month.distance}" else "", small.copy(fontWeight = screenStyle(1f, isBold = true).fontWeight), right - left)
        drawText(name, WheelColors.Ink, Offset(left, bottom - name.size.height))
        val room = right - left - name.size.width - gap
        val trips = measure(fitting(month.time.map { "${month.trips}, $it" } + month.trips, room), small)
        if (trips.size.width > room) return
        drawText(trips, Muted, Offset(right - trips.size.width, bottom - trips.size.height))
    }

    private fun trip(area: DpRect) {
        val left = Edge.toPx()
        val right = size.width - Edge.toPx()
        val top = area.top.toPx()
        val height = area.height.toPx()
        val trip = overview.middle
        if (trip == null) {
            val text = measure(NO_TRIPS, screenStyle(17f), right - left)
            drawText(text, WheelColors.Ink, Offset(left, top + (height - text.size.height) / 2))
            return
        }
        val hasPicture = (trip.hasRoute || trip.isRecording) && area.width >= 230.dp
        val room = (right - left) * if (hasPicture) 0.56f else 1f
        val date = measure(fitting(trip.date, room), screenStyle(12.5f), room)
        val figureStyle = screenStyle(13.5f)
        val figures = measure(fitting(listOf(trip.figures.joinToString("   "), trip.figures.firstOrNull().orEmpty()), room, figureStyle), figureStyle, room)
        val showsDate = height >= date.size.height + figures.size.height + 22.sp.toPx()
        val others = figures.size.height + if (showsDate) date.size.height else 0
        val title = shrunk(trip.title, listOf(19.5f to 1, 17f to 1, 15f to 1, 14f to 2, 12.5f to 2).map { (size, lines) -> screenStyle(size) to lines }, room, height - others)
        var y = top + ((height - others - title.size.height) / 2).coerceAtLeast(0f)
        if (showsDate) {
            drawText(date, Muted, Offset(left, y))
            y += date.size.height
        }
        drawText(title, WheelColors.Ink, Offset(left, y))
        drawText(figures, WheelColors.Ink, Offset(left, y + title.size.height))
        if (!hasPicture) return

        val start = left + room + 14.dp.toPx()
        val middle = Offset((start + right) / 2, top + height / 2)
        if (trip.isRecording) {
            drawCircle(WheelColors.Red, minOf(right - start, height) * 0.2f, middle)
            return
        }
        // Room for the arrow at the end.
        val placed = placeRoute(trip.route, middle, Size(right - start - 18.dp.toPx(), height - 32.dp.toPx()))
        val points = placed.flatten()
        val first = points.first()
        val last = points.last()
        val faded = WheelColors.Ink.copy(alpha = 0.3f)
        val isRoundTrip = (last - first).getDistance() < 20.dp.toPx()
        drawRoute(placed, if (isRoundTrip) SolidColor(WheelColors.Ink) else Brush.linearGradient(0f to faded, 0.6f to WheelColors.Ink, start = first, end = last), 2.2.dp)
        drawCircle(WheelColors.Ink, 3.dp.toPx(), first)
        arrow(points, 0.95.dp, Color(0xFFFF3348), Color(0xFFA30A1E), Color(0xFFFF8B98))
    }

    private companion object {
        val Muted = Color(0xFFB9C8E6)
    }
}
