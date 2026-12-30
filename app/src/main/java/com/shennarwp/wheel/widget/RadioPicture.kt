package com.shennarwp.wheel.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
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
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

private val Edge = 10.dp
private val Gap = 7.dp

/** The month is in the slot for the cassette, the last trip on the display, and the rest are keys below it. */
internal fun radioLayout(overview: Overview, size: DpSize, scale: Float): OverviewLayout {
    val right = size.width - Edge
    val bottom = size.height - Edge
    val slot = DpRect(Edge, Edge, right, Edge + 44.dp * scale)
    val top = slot.bottom + Gap
    val key = 43.dp * scale
    val keys = overview.extras()
        .takeIf { bottom - top - key - Gap >= 72.dp * scale }
        .orEmpty()
    val between = 4.dp
    val width = (right - Edge - between * (keys.size - 1).coerceAtLeast(0)) / keys.size.coerceAtLeast(1)
    val parts = buildMap {
        put(OverviewPart.MONTH, slot)
        put(OverviewPart.TRIP, DpRect(Edge, top, right, if (keys.isEmpty()) bottom else bottom - key - Gap))
        keys.forEachIndexed { index, part ->
            val left = Edge + (width + between) * index
            put(part, DpRect(left, bottom - key, left + width, bottom))
        }
    }
    return OverviewLayout(size, parts)
}

/** The front of an old car radio with an amber display, for the W201 design. */
internal class RadioPainter(overview: Overview, layout: OverviewLayout, measurer: TextMeasurer, draw: DrawScope) : OverviewPainter(overview, layout, measurer, draw) {
    override fun paint() {
        val corner = CornerRadius(22.dp.toPx())
        drawRoundRect(Brush.verticalGradient(0f to Color(0xFF2A2B2D), 0.06f to Color(0xFF17181A), 1f to Color(0xFF0C0D0E)), cornerRadius = corner)
        val rim = 1.dp.toPx()
        drawRoundRect(Color(0xFF3B3D40), Offset(rim / 2, rim / 2), Size(size.width - rim, size.height - rim), corner, Stroke(rim))
        layout.parts.forEach { (part, area) ->
            when (part) {
                OverviewPart.MONTH -> slot(area)
                OverviewPart.TRIP -> display(area)
                OverviewPart.PARKED -> overview.parked?.let { key(area, it) { side -> drawParkingSign(side) } }
                OverviewPart.REMINDER -> overview.reminder?.let { key(area, it) { side -> drawIcon(WheelIcons.Bell, WheelColors.Accent, 0f, 0f, side) } }
            }
        }
    }

    private fun slot(area: DpRect) {
        drawRoundRect(Color.Black, area.topLeft(), area.pixels(), CornerRadius(5.dp.toPx()))
        val rim = 1.5.dp
        val inside = DpRect(area.left + rim, area.top + rim, area.right - rim, area.bottom - rim)
        val top = inside.top.toPx()
        val face = Brush.verticalGradient(0f to Color(0xFF020202), 0.5f to Color(0xFF0C0D0E), 0.52f to Color(0xFF151618), 1f to Color(0xFF0A0A0B), startY = top, endY = top + inside.height.toPx())
        drawRoundRect(face, inside.topLeft(), inside.pixels(), CornerRadius(4.dp.toPx()))
        monthInTwoLines(DpRect(area.left + 12.dp, area.top + 2.dp, area.right - 12.dp, area.bottom - 3.dp), WheelType.Figure.copy(fontSize = 17.sp, lineHeight = 21.6.sp))
    }

    private fun key(area: DpRect, line: Overview.Line, icon: DrawScope.(Float) -> Unit) {
        val gap = 1.2.dp.toPx()
        val at = area.topLeft()
        val face = area.pixels()
        val corner = 5.dp.toPx()
        drawRoundRect(Color(0xFF020202), Offset(at.x - gap, at.y - gap), Size(face.width + 2 * gap, face.height + 2.4f * gap), CornerRadius(corner + gap))
        drawRoundRect(Brush.verticalGradient(0f to Color(0xFF2B2C2E), 0.18f to Color(0xFF1E1F21), 1f to Color(0xFF131415), startY = at.y, endY = at.y + face.height), at, face, CornerRadius(corner))
        drawRect(Color(0xFF55575A), Offset(at.x + corner, at.y), Size(face.width - 2 * corner, 0.8.dp.toPx()), alpha = 0.75f)

        val side = 22.dp.toPx()
        val middle = at.y + face.height / 2
        translate(at.x + 10.dp.toPx(), middle - side / 2) { icon(side) }
        val start = at.x + 42.dp.toPx()
        val room = at.x + face.width - 6.dp.toPx() - start
        twoLines(line, start, middle, room, WheelType.RowBold.copy(fontSize = 13.sp, lineHeight = 17.sp), WheelColors.Accent)
    }

    private fun display(area: DpRect) {
        val rim = 1.dp.toPx()
        val at = area.topLeft()
        val whole = area.pixels()
        drawRoundRect(Color(0xFF050505), at, whole, CornerRadius(6.dp.toPx()))
        drawRoundRect(Color(0xFF2B2C2E), Offset(at.x + rim / 2, at.y + rim / 2), Size(whole.width - rim, whole.height - rim), CornerRadius(6.dp.toPx()), Stroke(rim))
        val frame = 5.dp
        val glass = DpRect(area.left + frame, area.top + frame, area.right - frame, area.bottom - frame)
        val corner = CornerRadius(2.5.dp.toPx())
        val middle = Offset((glass.left + glass.width / 2).toPx(), (glass.top + glass.height / 2).toPx())
        val light = Brush.radialGradient(0f to Color(0xFFFFB04A), 0.6f to Color(0xFFF99A30), 1f to Color(0xFFE27D17), center = middle, radius = glass.width.toPx() * 0.6f)
        drawRoundRect(light, glass.topLeft(), glass.pixels(), corner)
        val shade = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent), startY = glass.top.toPx(), endY = (glass.top + 7.dp).toPx())
        drawRoundRect(shade, glass.topLeft(), glass.pixels(), corner)

        val inset = 10.dp
        val upper = glass.top + 5.dp
        val lower = glass.bottom - 5.dp
        val trip = overview.trip
        if (trip == null) {
            title(NO_TRIPS, DpRect(glass.left + inset, upper, glass.right - inset, lower))
            return
        }
        val hasPicture = (trip.id == null || trip.hasRoute) && glass.width >= 230.dp
        val side = if (hasPicture) minOf(lower - upper, 66.dp) else 0.dp
        if (hasPicture) {
            val picture = DpRect(glass.left + 6.dp, glass.top + (glass.height - side) / 2, glass.left + 6.dp + side, glass.top + (glass.height + side) / 2)
            if (trip.id == null) recordingDot(picture) else route(trip.route, picture)
            drawRect(Ink, Offset((picture.right + 6.dp).toPx(), upper.toPx()), Size(1.dp.toPx(), (lower - upper).toPx()), alpha = 0.25f)
        }
        val text = DpRect(if (hasPicture) glass.left + side + 21.dp else glass.left + inset, upper, glass.right - inset, lower)

        // The date and the figures have the time at the right edge. A low display leaves out the date.
        val figures = line(trip.figures, 16, text)
        val date = line(trip.date.first().split(", ", limit = 2), 13, text)
        val figuresHeight = figures.maxOfOrNull { it.size.height } ?: 0
        val dateHeight = date.maxOf { it.size.height }
        val height = text.height.toPx()
        val showsDate = height >= figuresHeight + dateHeight + 17.sp.toPx()
        if (showsDate) ends(date, text, text.top.toPx())
        ends(figures, text, text.bottom.toPx() - figuresHeight)
        val titleTop = text.top + if (showsDate) dateHeight.toDp() else 0.dp
        title(trip.title, DpRect(text.left, titleTop, text.right, text.bottom - figuresHeight.toDp()))
    }

    private fun pixelStyle(size: Int) = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.15f).sp, fontFeatureSettings = "\"kern\" 0")

    /** The [texts] in pixel letters that are small enough to be next to each other in the [area]. */
    private fun line(texts: List<String>, size: Int, area: DpRect) = (size downTo 9)
        .map { fontSize -> texts.map { measure(it.uppercase(Locale.ROOT), pixelStyle(fontSize)) } }
        .let { sizes -> sizes.firstOrNull { line -> line.sumOf { it.size.width } + 10.dp.toPx() * (line.size - 1) <= area.width.toPx() } ?: sizes.last() }

    private fun ends(texts: List<TextLayoutResult>, area: DpRect, y: Float) {
        texts.firstOrNull()?.let { drawText(it, Ink, Offset(area.left.toPx(), y)) }
        texts.drop(1).lastOrNull()?.let { drawText(it, Ink, Offset(area.right.toPx() - it.size.width, y)) }
    }

    /** In segments, on two lines if one would make them small. Pixel letters are for what segments cannot show, and for very long names. */
    private fun title(title: String, area: DpRect) {
        val text = title.uppercase(Locale.ROOT).replace('→', '>')
        val room = area.width.toPx()
        val height = area.height.toPx()
        val middle = area.top.toPx() + height / 2
        val cells = segmentCells(text)
        if (cells != null) {
            fun side(lines: List<List<String>>) = minOf(20.5.sp.toPx(), room / (lines.maxOf { it.size } * SEGMENT_STEP), (height - 4.dp.toPx()) / (1 + (lines.size - 1) * SEGMENT_LINE_STEP))
            val oneLine = listOf(cells)
            val breaks = cells.indices.filter { cells[it].isEmpty() }.map { listOf(cells.take(it), cells.drop(it + 1)) }
            // Best before the arrow, unless that makes the letters small.
            val twoLines = breaks.firstOrNull { it[1].firstOrNull() == Segments['>'] && side(it) >= 14.sp.toPx() } ?: breaks.minByOrNull { lines -> lines.maxOf { it.size } }
            val lines = if (twoLines == null || side(oneLine) >= 16.sp.toPx() || side(oneLine) >= side(twoLines)) oneLine else twoLines
            val side = side(lines)
            if (side >= 10.sp.toPx()) {
                val top = middle - side * (1 + (lines.size - 1) * SEGMENT_LINE_STEP) / 2
                lines.forEachIndexed { index, line -> segments(line, Offset(area.left.toPx(), top + index * side * SEGMENT_LINE_STEP), side, (room / (side * SEGMENT_STEP)).toInt()) }
                return
            }
        }
        val shown = shrunk(text, listOf(17 to 1, 15 to 1, 14 to 2, 12 to 2, 11 to 2).map { (size, lines) -> pixelStyle(size) to lines }, room, height)
        drawText(shown, Ink, Offset(area.left.toPx(), middle - shown.size.height / 2f))
    }

    /** The segments of each letter in the [text], or null if they cannot show it. A dot is in the same cell as the letter before it. */
    private fun segmentCells(text: String): List<String>? {
        val spelled = text.replace("Ä", "AE").replace("Ö", "OE").replace("Ü", "UE").replace(',', '.').replace('–', '-').replace('’', '\'').replace('&', '+')
        val plain = Normalizer.normalize(spelled, Normalizer.Form.NFD).filter { it.category != CharCategory.NON_SPACING_MARK }.trim()
        val cells = mutableListOf<String>()
        plain.forEach { letter ->
            if (letter == '.' && cells.lastOrNull()?.endsWith('.') == false) cells += cells.removeAt(cells.lastIndex) + "." else cells += Segments[letter] ?: return null
        }
        return cells.takeIf { it.isNotEmpty() }
    }

    /** The [letters] in this [height], each in 14 segments. The segments that are off can still be seen a little, in all [cells]. */
    private fun segments(letters: List<String>, at: Offset, height: Float, cells: Int) {
        val width = height * 0.47f
        val line = height * 0.09f
        for (index in 0 until maxOf(cells, letters.size)) {
            val on = letters.getOrNull(index).orEmpty()
            val left = at.x + index * height * SEGMENT_STEP + height * 0.05f
            // They lean a little to the right.
            fun point(x: Float, y: Float) = Offset(left + x + (0.5f - y / height) * height * 0.09f, at.y + y)
            segmentLines(width, height, line).forEach { (name, ends) ->
                drawLine(Ink, point(ends[0], ends[1]), point(ends[2], ends[3]), line, alpha = if (name in on) 1f else 0.055f)
            }
            if ('.' in on) drawRect(Ink, point(width + line * 0.7f, height - line * 0.9f), Size(line * 1.4f, line * 1.4f))
        }
    }

    private fun segmentLines(width: Float, height: Float, line: Float): Map<Char, FloatArray> {
        val half = height / 2
        val centre = width / 2
        val gap = line * 0.55f
        val x = line * 0.9f
        val y = line * 1.1f
        val inner = line * 0.7f
        return mapOf(
            'a' to floatArrayOf(gap, 0f, width - gap, 0f),
            'b' to floatArrayOf(width, gap, width, half - gap),
            'c' to floatArrayOf(width, half + gap, width, height - gap),
            'd' to floatArrayOf(gap, height, width - gap, height),
            'e' to floatArrayOf(0f, half + gap, 0f, height - gap),
            'f' to floatArrayOf(0f, gap, 0f, half - gap),
            'g' to floatArrayOf(gap, half, centre - gap, half),
            'G' to floatArrayOf(centre + gap, half, width - gap, half),
            'h' to floatArrayOf(x, y, centre - inner, half - y),
            'i' to floatArrayOf(centre, line, centre, half - line),
            'j' to floatArrayOf(width - x, y, centre + inner, half - y),
            'k' to floatArrayOf(x, height - y, centre - inner, half + y),
            'l' to floatArrayOf(centre, half + line, centre, height - line),
            'm' to floatArrayOf(width - x, height - y, centre + inner, half + y),
        )
    }

    /** Fills the [cells] of a grid over the [area]. */
    private fun pixels(cells: Set<Pair<Int, Int>>, area: DpRect) {
        val cell = Pixel.toPx()
        val gap = 0.5.dp.toPx()
        cells.forEach { (x, y) -> drawRect(Ink, Offset(area.left.toPx() + x * cell, area.top.toPx() + y * cell), Size(cell - gap, cell - gap)) }
    }

    private fun route(route: List<List<GeoPoint>>, area: DpRect) {
        val cell = Pixel.toPx()
        val count = (area.width.toPx() / cell).toInt()
        // Room for the dots at the ends.
        val placed = placeRoute(route, Offset(count / 2f - 0.5f, count / 2f - 0.5f), Size(count - 4f, count - 4f))
        val cells = mutableSetOf<Pair<Int, Int>>()
        fun fill(at: Offset, steps: IntRange, isRound: Boolean) {
            val x = at.x.roundToInt()
            val y = at.y.roundToInt()
            for (across in steps) for (down in steps) {
                val isCorner = (across == steps.first || across == steps.last) && (down == steps.first || down == steps.last)
                if (!isRound || !isCorner) cells += x + across to y + down
            }
        }
        placed.forEach { segment ->
            segment.zipWithNext { from, to ->
                val steps = ceil(maxOf(abs(to.x - from.x), abs(to.y - from.y)) * 2).toInt().coerceAtLeast(1)
                for (step in 0..steps) fill(from + (to - from) * (step / steps.toFloat()), 0..1, isRound = false)
            }
        }
        val all = placed.flatten()
        fill(all.first(), -1..2, isRound = true)
        fill(all.last(), -1..2, isRound = true)
        pixels(cells, area)
    }

    private fun recordingDot(area: DpRect) {
        val count = (area.width.toPx() / Pixel.toPx()).toInt()
        val middle = (count - 1) / 2f
        pixels((0 until count).flatMap { x -> (0 until count).map { y -> x to y } }.filter { (x, y) -> hypot(x - middle, y - middle) < count * 0.24f }.toSet(), area)
    }

    private companion object {
        /** From one letter to the next, as a share of their height. */
        const val SEGMENT_STEP = 0.7f

        /** From one line to the next, as a share of the height of the letters. */
        const val SEGMENT_LINE_STEP = 1.35f

        val Ink = Color(0xFF1C0E04)
        val Pixel = 2.8.dp

        /** The segments of each letter: a to f around the outside from the top, g and G in the middle, h to m from the centre outwards. */
        val Segments = mapOf(
            'A' to "abcefgG", 'B' to "abcdiGl", 'C' to "adef", 'D' to "abcdil", 'E' to "adefgG", 'F' to "aefg", 'G' to "acdefG",
            'H' to "bcefgG", 'I' to "adil", 'J' to "bcde", 'K' to "efgjm", 'L' to "def", 'M' to "bcefhj", 'N' to "bcefhm",
            'O' to "abcdef", 'P' to "abefgG", 'Q' to "abcdefm", 'R' to "abefgGm", 'S' to "acdfgG", 'T' to "ail", 'U' to "bcdef",
            'V' to "efkj", 'W' to "bcefkm", 'X' to "hjkm", 'Y' to "hjl", 'Z' to "adjk",
            '0' to "abcdefjk", '1' to "bcj", '2' to "abdegG", '3' to "abcdG", '4' to "bcfgG", '5' to "acdfgG", '6' to "acdefgG",
            '7' to "abc", '8' to "abcdefgG", '9' to "abcdfgG",
            '>' to "hk", '-' to "gG", '/' to "jk", '+' to "gGil", '\'' to "i", '(' to "jm", ')' to "hk", '.' to ".", ' ' to "",
        )
    }
}
