package com.shennarwp.wheel.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.imageResource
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.R
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

internal const val NO_TRIPS = "No trips yet"

/** Larger text would leave no room for the last trip. */
private const val LARGEST_TEXT = 1.3f

internal enum class OverviewPart { MONTH, TRIP, PARKED, REMINDER }

/** Where the [parts] are in a widget of [size], which leaves out what it has no room for. More about the month can be on a [monthLine], and the [route] of the trip can be away from its text. */
internal data class OverviewLayout(val size: DpSize, val parts: Map<OverviewPart, DpRect>, val isStacked: Boolean = false, val monthLine: DpRect? = null, val route: DpRect? = null)

internal fun overviewLayout(overview: Overview, size: DpSize, fontScale: Float): OverviewLayout {
    val scale = fontScale.coerceIn(1f, LARGEST_TEXT)
    return when (overview.design) {
        ClusterDesign.W201 -> radioLayout(overview, size, scale)
        ClusterDesign.W204 -> tunerLayout(overview, size, scale)
        ClusterDesign.W206 -> homeScreenLayout(overview, size, scale)
        ClusterDesign.W220 -> comandLayout(overview, size, scale)
        ClusterDesign.W212 -> menuLayout(overview, size, scale)
        ClusterDesign.R50 -> displayLayout(overview, size, scale)
        ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN -> cardLayout(overview, size, scale)
        ClusterDesign.ONE_UI_DARK -> oneUiLayout(overview, size, scale)
    }
}

/** The parked car and the reminder, as far as there are any. */
internal fun Overview.extras() = listOfNotNull(OverviewPart.PARKED.takeIf { parked != null }, OverviewPart.REMINDER.takeIf { reminder != null })

/** Draws in the design of the app. */
internal fun overviewPicture(context: Context, overview: Overview, layout: OverviewLayout): Bitmap =
    when (overview.design) {
        ClusterDesign.W201 -> widgetPicture(context, layout.size, LARGEST_TEXT) { RadioPainter(overview, layout, it, this).paint() }
        ClusterDesign.W204, ClusterDesign.W220 -> {
            val isW204 = overview.design == ClusterDesign.W204
            val pixel = coarsePixel(context, layout.size)
            val screen = widgetPicture(context, layout.size, LARGEST_TEXT, pixel) {
                (if (isW204) TunerPainter(overview, layout, it, this) else ComandPainter(overview, layout, it, this)).paint()
            }.asImageBitmap()
            val wood = if (isW204) null else ImageBitmap.imageResource(context.resources, R.drawable.wood_w220)
            widgetPicture(context, layout.size) { if (wood == null) drawTuner(screen, pixel) else drawComand(screen, pixel, wood) }
        }
        ClusterDesign.W206 -> widgetPicture(context, layout.size, LARGEST_TEXT) { HomeScreenPainter(overview, layout, it, this).paint() }
        ClusterDesign.W212 -> {
            val pixel = coarsePixel(context, layout.size)
            val screen = widgetPicture(context, layout.size, LARGEST_TEXT, pixel) { MenuPainter(overview, layout, it, this).paint() }.asImageBitmap()
            widgetPicture(context, layout.size) { drawMenu(screen, pixel) }
        }
        ClusterDesign.R50 -> widgetPicture(context, layout.size, LARGEST_TEXT) { DisplayPainter(overview, layout, it, this).paint() }
        ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN -> widgetPicture(context, layout.size, LARGEST_TEXT) { CardPainter(overview, layout, it, this).paint() }
        ClusterDesign.ONE_UI_DARK -> widgetPicture(context, layout.size, LARGEST_TEXT) { OneUiPainter(overview, layout, it, this).paint() }
    }

/** What the widget has in common in all designs. */
internal abstract class OverviewPainter(protected val overview: Overview, protected val layout: OverviewLayout, protected val measurer: TextMeasurer, draw: DrawScope) : DrawScope by draw {
    protected open val small = WheelType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp)

    protected fun measure(text: String, style: TextStyle, width: Float = Float.MAX_VALUE, lines: Int = 1) = measurer.measure(
        text,
        style,
        TextOverflow.Ellipsis,
        maxLines = lines,
        constraints = if (width == Float.MAX_VALUE) Constraints() else Constraints(maxWidth = width.roundToInt().coerceAtLeast(0)),
    )

    /** The first of the [texts] that fits, or else the last. */
    protected fun fitting(texts: List<String>, width: Float, style: TextStyle = small) = texts.firstOrNull { measure(it, style).size.width <= width } ?: texts.last()

    /** In the first of the [styles], each with its number of lines, in which the whole text fits. */
    protected fun shrunk(text: String, styles: List<Pair<TextStyle, Int>>, width: Float, height: Float = Float.MAX_VALUE): TextLayoutResult {
        val texts = styles.map { (style, lines) -> measure(text, style, width, lines) }
        return texts.firstOrNull { !it.hasVisualOverflow && it.size.height <= height } ?: texts.lastOrNull { it.size.height <= height } ?: measure(text, styles.last().first, width)
    }

    /** The text of a [line] with its detail below, around the [middle]. */
    protected fun twoLines(line: Overview.Line, x: Float, middle: Float, width: Float, style: TextStyle, color: Color, muted: Color = WheelColors.Muted) {
        val text = shrunk(line.text, listOf(1f, 0.92f, 0.84f).map { style.copy(fontSize = style.fontSize * it) to 1 }, width)
        val detail = measure(fitting(line.detail, width), small, width)
        // Measured from the baselines, as some fonts have a lot of space around their letters.
        val step = small.lineHeight.toPx()
        val baseline = middle - (step - style.fontSize.toPx() * 0.7f) / 2
        drawText(text, color, Offset(x, baseline - text.firstBaseline))
        drawText(detail, muted, Offset(x, baseline + step - detail.firstBaseline))
    }

    protected fun DpRect.topLeft() = Offset(left.toPx(), top.toPx())

    protected fun DpRect.pixels() = Size(width.toPx(), height.toPx())

    abstract fun paint()

    /** The month with its distance on the left, and its trips and their time on the right. */
    protected fun monthInTwoLines(area: DpRect, figureStyle: TextStyle, ink: Color = WheelColors.Ink, muted: Color = WheelColors.Muted) {
        val month = overview.month
        val figure = measure(month.distance, figureStyle)
        val name = measure(month.name, small)
        val left = area.left.toPx()
        val bottom = area.bottom.toPx()
        drawText(name, muted, Offset(left, area.top.toPx()))
        drawText(figure, ink, Offset(left, bottom - figure.size.height))
        fun onTheRight(texts: List<String>, color: Color, beside: TextLayoutResult, y: (TextLayoutResult) -> Float) {
            val room = area.width.toPx() - beside.size.width - 12.dp.toPx()
            val text = measure(fitting(texts, room), small, room)
            drawText(text, color, Offset(area.right.toPx() - text.size.width, y(text)))
        }
        onTheRight(listOf(month.trips), ink, name) { area.top.toPx() }
        onTheRight(month.time, muted, figure) { bottom - it.size.height - 3.dp.toPx() }
    }

    /** The whole route on a map of this [size] around the [middle], without its empty segments. */
    protected fun placeRoute(route: List<List<GeoPoint>>, middle: Offset, size: Size): List<List<Offset>> {
        fun x(point: GeoPoint) = Math.toRadians(point.lng)
        fun y(point: GeoPoint) = ln(tan(Math.PI / 4 + Math.toRadians(point.lat) / 2))
        val all = route.flatten()
        val left = all.minOf(::x)
        val right = all.maxOf(::x)
        val lower = all.minOf(::y)
        val upper = all.maxOf(::y)
        val scale = minOf(size.width / maxOf(right - left, 1e-6), size.height / maxOf(upper - lower, 1e-6))
        fun place(point: GeoPoint) = middle + Offset(((x(point) - (left + right) / 2) * scale).toFloat(), (((upper + lower) / 2 - y(point)) * scale).toFloat())
        return route.filter { it.isNotEmpty() }.map { it.map(::place) }
    }

    /** Fills the [cells] of a grid over the [area]. */
    private fun pixels(cells: Set<Pair<Int, Int>>, area: DpRect, ink: Color, pixel: Dp) {
        val cell = pixel.toPx()
        val gap = 0.5.dp.toPx()
        cells.forEach { (x, y) -> drawRect(ink, Offset(area.left.toPx() + x * cell, area.top.toPx() + y * cell), Size(cell - gap, cell - gap)) }
    }

    /** The route in square dots of the size of a [pixel]. */
    protected fun pixelRoute(route: List<List<GeoPoint>>, area: DpRect, ink: Color, pixel: Dp) {
        val cell = pixel.toPx()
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
        pixels(cells, area, ink, pixel)
    }

    /** For a recording, whose route is not known yet. */
    protected fun pixelDot(area: DpRect, ink: Color, pixel: Dp) {
        val count = (area.width.toPx() / pixel.toPx()).toInt()
        val middle = (count - 1) / 2f
        pixels((0 until count).flatMap { x -> (0 until count).map { y -> x to y } }.filter { (x, y) -> hypot(x - middle, y - middle) < count * 0.24f }.toSet(), area, ink, pixel)
    }

    protected fun drawRoute(placed: List<List<Offset>>, brush: Brush, width: Dp) = placed.forEach { segment ->
        val path = Path().apply { segment.forEachIndexed { index, at -> if (index == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) } }
        drawPath(path, brush, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    /** At the end of a route with these [points], in the direction of travel. The [unit] is a twentieth of its length. */
    protected fun arrow(points: List<Offset>, unit: Dp, left: Color, right: Color, outline: Color) {
        val at = points.last()
        val before = points.lastOrNull { (at - it).getDistance() >= 6.dp.toPx() } ?: points.first()
        val direction = at - before
        val step = unit.toPx()
        fun half(side: Float) = Path().apply {
            moveTo(0f, -11 * step)
            lineTo(side * 8 * step, 9 * step)
            lineTo(0f, 4.5f * step)
        }
        translate(at.x, at.y) {
            rotate((atan2(direction.x, -direction.y) * 180 / PI).toFloat(), Offset.Zero) {
                drawPath(half(1f), right)
                drawPath(half(-1f), left)
                listOf(1f, -1f).forEach { drawPath(half(it), outline, style = Stroke(0.7f * step)) }
            }
        }
    }

    /** False for a recording, whose route is not known yet. */
    protected val Overview.LastTrip.hasRoute get() = route.sumOf { it.size } > 1
}
