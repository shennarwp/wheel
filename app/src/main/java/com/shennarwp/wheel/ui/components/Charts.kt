package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.SpeedBucketHistogram
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.stats.MonthSpending
import com.shennarwp.wheel.core.stats.TemperatureConsumption
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

data class ChartPoint(
    val x: Double,
    val y: Double,
)

/** Smallest 1, 2 or 5 times a power of ten that splits [range] into at most [maxSteps] steps, and is at least [minimum]. */
private fun niceStep(range: Double, maxSteps: Int, minimum: Double = 1.0): Double {
    val raw = range / maxSteps
    if (raw <= minimum) return minimum
    val magnitude = 10.0.pow(floor(log10(raw)))
    return listOf(1.0, 2.0, 5.0, 10.0).map { it * magnitude }.first { it >= raw }
}

/** Colours of the charts, which are always on a screen in the W220 design. */
private object ChartColors {
    val Grid get() = if (ClusterStyle.isW220) ScreenColors.Grid else WheelColors.Divider
    val Label get() = if (ClusterStyle.isW220) ScreenColors.Muted else WheelColors.Muted
    val Ink get() = if (ClusterStyle.isW220) ScreenColors.Ink else WheelColors.Ink
    val Line get() = if (ClusterStyle.isW220) ScreenColors.Blue else WheelColors.Route
}

/** The size of a unit of a chart on a tablet, in dp. */
private const val LARGE_UNIT = 1.1f

/** How much taller a chart is on a tablet, in units. */
@Composable
internal fun chartStretch(): Float = if (isLargeScreen()) 40f else 0f

/**
 * A drawing as wide as the page. On a phone it is [units] wide. On a tablet it gets more units instead of bigger ones,
 * so that text and lines are about as large as on a phone. In the One UI design, the labels in the first [axis] units are
 * at the right instead, so everything else moves to the left.
 */
@Composable
internal fun Chart(
    height: Float,
    description: String,
    modifier: Modifier = Modifier,
    units: Float = 350f,
    face: Still? = null,
    axis: Float = 0f,
    onDraw: InstrumentScope.() -> Unit,
) {
    val lettering = if (LocalOnScreen.current) Lettering.Screen else Lettering.Text
    val isLarge = isLargeScreen()
    val shape = if (isLarge) Modifier.height((height * LARGE_UNIT).dp) else Modifier.aspectRatio(units / height)
    InstrumentCanvas(description, modifier.fillMaxWidth().then(shape), { chartUnit(size.width, isLarge, units) }, lettering, origin = { unit -> Offset(-axisShift(axis) * unit, 0f) }, face = face, onDraw = onDraw)
}

/** How far a chart moves to the left, to have its labels at the right. */
private fun axisShift(axis: Float) = if (ClusterStyle.isOneUi) (axis - 2f).coerceAtLeast(0f) else 0f

/** The label of a grid line at [y], which ends at [x], or is at the right in the One UI design. */
private fun InstrumentScope.axisLabel(text: String, x: Float, y: Float) =
    if (ClusterStyle.isOneUi) label(text, width + 6f, y + 5f, 13f, color = ChartColors.Label, align = 0f) else label(text, x, y + 5f, 13f, color = ChartColors.Label, align = 1f)

/** The size of a unit in pixels, in a chart that is [width] pixels wide. */
private fun Density.chartUnit(width: Float, isLarge: Boolean, units: Float = 350f): Float = if (isLarge) LARGE_UNIT.dp.toPx() else width / units

/** The width of a chart in units. */
internal val InstrumentScope.width: Float get() = draw.size.width / unit

/** How much wider bars are in a wide chart. */
private fun InstrumentScope.barScale(): Float = (width / 350f).coerceIn(1f, 1.5f)

/** Reports where a chart is touched, in units, and how wide it is. */
@Composable
private fun Modifier.chartTouch(axis: Float, onTouch: (at: Offset, width: Float) -> Unit): Modifier {
    val isLarge = isLargeScreen()
    val currentOnTouch by rememberUpdatedState(onTouch)
    fun PointerInputScope.touch(at: Offset) {
        val unit = chartUnit(size.width.toFloat(), isLarge)
        currentOnTouch(at / unit + Offset(axisShift(axis), 0f), size.width / unit)
    }
    return pointerInput(isLarge) {
        detectTapGestures { touch(it) }
    }.pointerInput(isLarge) {
        detectHorizontalDragGestures { change, _ ->
            change.consume()
            touch(change.position)
        }
    }
}

/**
 * A line over trip time in seconds, with a ruler of minutes below it and a dashed line for the [average].
 * At the [cursorX], it shows its value with the [unitName]. A tap or a finger that slides over it does [onTouch] with the seconds there.
 */
@Composable
fun TimeChart(
    series: List<List<ChartPoint>>,
    description: String,
    modifier: Modifier = Modifier,
    fixedMinY: Double? = null,
    average: Double? = null,
    unitName: String = "",
    cursorX: () -> Double? = { null },
    onTouch: ((Double) -> Unit)? = null,
) {
    val points = remember(series) { series.flatten() }
    if (points.isEmpty()) {
        Caption("No data", modifier)
        return
    }
    val rawMin = fixedMinY ?: points.minOf { it.y }
    val rawMax = points.maxOf { it.y }
    val step = niceStep((rawMax - rawMin).coerceAtLeast(4.0), 4)
    val minY = floor(rawMin / step) * step
    val maxY = (ceil(rawMax / step) * step).coerceAtLeast(minY + step)
    val maxX = points.maxOf { it.x }.coerceAtLeast(60.0)
    val minutes = maxX / 60.0
    val stretch = chartStretch()
    val bottom = 116f + stretch

    fun InstrumentScope.x(seconds: Double) = 36f + (width - 42f) * (seconds / maxX).toFloat()
    // While replaying, only the cursor moves over the finished chart.
    val chart = Still(series, minY, maxY, average) {
        fun y(value: Double) = bottom - (106f + stretch) * ((value - minY) / (maxY - minY)).toFloat()
        val majorMinutes = listOf(1, 5, 10, 15, 30, 60, 120, 240).firstOrNull { minutes / it <= 4.5 * barScale() } ?: 480

        for (index in 0..((maxY - minY) / step).roundToInt()) {
            val value = minY + index * step
            draw.drawLine(ChartColors.Grid, Offset(36f * unit, y(value) * unit), Offset((width - 6f) * unit, y(value) * unit), unit)
            axisLabel(value.roundToInt().toString(), 28f, y(value))
        }
        val shaded = ClusterStyle.isW206 || ClusterStyle.isW220 || ClusterStyle.isModern
        val ticksPerMajor = if (majorMinutes == 1) 4 else 5
        val tickSeconds = majorMinutes * 60.0 / ticksPerMajor
        for (index in 0..(maxX / tickSeconds).toInt()) {
            val major = index % ticksPerMajor == 0
            val tickX = x(index * tickSeconds)
            if (!shaded) draw.drawLine(
                WheelColors.Ink,
                Offset(tickX * unit, bottom * unit),
                Offset(tickX * unit, (bottom + if (major) 9f else 5f) * unit),
                (if (major) 2.5f else 1f) * unit,
            )
            if (major && tickX < width - 24f) {
                val text = if (index == 0) "0" else "${index / ticksPerMajor * majorMinutes} min"
                label(text, tickX, bottom + 24f, 13f, color = ChartColors.Label)
            }
        }
        for (line in series) {
            if (line.size < 2) continue
            val path = Path()
            line.forEachIndexed { index, point ->
                val px = x(point.x) * unit
                val py = y(point.y) * unit
                if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            if (shaded) fillBelow(path, x(line.first().x), x(line.last().x), bottom)
            draw.drawPath(path, ChartColors.Line, style = Stroke(2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (average != null) {
            val dashes = PathEffect.dashPathEffect(floatArrayOf(5f * unit, 4f * unit))
            draw.drawLine(OneUiColors.Average, Offset(36f * unit, y(average) * unit), Offset((width - 6f) * unit, y(average) * unit), 1.5f * unit, pathEffect = dashes)
        }
    }
    val touch = if (onTouch == null) modifier else modifier.chartTouch(36f) { at, width ->
        onTouch(((at.x - 36f) / (width - 42f)).coerceIn(0f, 1f) * maxX)
    }
    Chart(142f + stretch, description, touch, face = chart, axis = 36f) {
        val seconds = cursorX()?.takeIf { it in 0.0..maxX } ?: return@Chart
        val cursor = x(seconds)
        draw.drawLine(ChartColors.Ink, Offset(cursor * unit, 10f * unit), Offset(cursor * unit, bottom * unit), 1.5f * unit)
        val index = points.binarySearchBy(seconds) { it.x }.let { if (it < 0) -it - 2 else it }.coerceIn(points.indices)
        val value = points[index].y
        val at = Offset(cursor * unit, (bottom - (106f + stretch) * ((value - minY) / (maxY - minY)).toFloat()) * unit)
        draw.drawCircle(ChartColors.Ink, 5.5f * unit, at)
        draw.drawCircle(ChartColors.Line, 3.5f * unit, at)
        // Beside the line, on the side that has room.
        val text = "${value.roundToInt()} $unitName"
        val textWidth = textWidth(text, 13f) + 12f
        val left = if (cursor + 8f + textWidth <= width - 6f) cursor + 8f else cursor - 8f - textWidth
        draw.drawRoundRect(ChartColors.Ink, Offset(left * unit, 8f * unit), Size(textWidth * unit, 20f * unit), CornerRadius(5f * unit))
        label(text, left + textWidth / 2f, 22.5f, 13f, bold = true, color = if (ClusterStyle.isW220) Color(0xFF24292B) else WheelColors.Background)
    }
}

/** Difference from the ETA in minutes for each trip in order. Below the bright zero line is faster than the ETA. */
@Composable
fun EtaTrendChart(minutes: List<Double>, modifier: Modifier = Modifier) {
    if (minutes.size < 2) return
    val rawMin = minutes.min().coerceAtMost(0.0)
    val rawMax = minutes.max().coerceAtLeast(0.0)
    val step = niceStep((rawMax - rawMin).coerceAtLeast(4.0), 4)
    val minY = floor(rawMin / step) * step
    val maxY = (ceil(rawMax / step) * step).coerceAtLeast(minY + step)
    val description = "Difference from the ETA over ${minutes.size} trips. Latest ${minutes.last().roundToInt()} minutes"

    val stretch = chartStretch()
    Chart(126f + stretch, description, modifier, axis = 36f) {
        fun x(index: Int) = 36f + (width - 42f) * index / minutes.lastIndex
        fun y(value: Double) = 116f + stretch - (106f + stretch) * ((value - minY) / (maxY - minY)).toFloat()

        for (index in 0..((maxY - minY) / step).roundToInt()) {
            val value = minY + index * step
            val color = if (value.roundToInt() == 0) (if (ClusterStyle.isW220) Color(0xFF8FA3B0) else WheelColors.Ink) else ChartColors.Grid
            draw.drawLine(color, Offset(36f * unit, y(value) * unit), Offset((width - 6f) * unit, y(value) * unit), unit)
            axisLabel(value.roundToInt().toString(), 28f, y(value))
        }
        val path = Path()
        minutes.forEachIndexed { index, value ->
            if (index == 0) path.moveTo(x(index) * unit, y(value) * unit) else path.lineTo(x(index) * unit, y(value) * unit)
        }
        if (ClusterStyle.isW206 || ClusterStyle.isW220 || ClusterStyle.isModern) fillBelow(path, x(0), x(minutes.lastIndex), y(0.0))
        draw.drawPath(path, ChartColors.Line, style = Stroke(2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** One value after the other, with a dashed line for the [average]. Tap or drag to choose the [selected] one. */
@Composable
fun ValueChart(
    values: List<Double>,
    average: Double?,
    selected: Int,
    onSelect: (Int) -> Unit,
    firstLabel: String,
    lastLabel: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    if (values.isEmpty()) return
    val all = values + listOfNotNull(average)
    val step = niceStep((all.max() - all.min()).coerceAtLeast(all.max() * 0.1), 4, minimum = 0.01)
    val minY = floor(all.min() / step) * step
    val maxY = (ceil(all.max() / step) * step).coerceAtLeast(minY + step)
    val decimals = if (step >= 1.0) 0 else if (step >= 0.1) 1 else 2
    val left = 44f
    val stretch = chartStretch()
    val bottom = 116f + stretch

    Chart(146f + stretch, description, modifier.chartTouch(left) { at, width -> onSelect(nearest(at.x, left, width - 10f, values.size)) }, axis = left) {
        val right = width - 10f
        fun x(index: Int) = if (values.size == 1) (left + right) / 2 else left + (right - left) * index / values.lastIndex
        fun y(value: Double) = bottom - (106f + stretch) * ((value - minY) / (maxY - minY)).toFloat()

        for (index in 0..((maxY - minY) / step).roundToInt()) {
            val value = minY + index * step
            draw.drawLine(ChartColors.Grid, Offset(left * unit, y(value) * unit), Offset(right * unit, y(value) * unit), unit)
            axisLabel(String.format(Locale.ROOT, "%.${decimals}f", value), 36f, y(value))
        }
        if (values.size == 1) {
            label(firstLabel, x(0), bottom + 22f, 13f, color = ChartColors.Label)
        } else {
            label(firstLabel, left, bottom + 22f, 13f, color = ChartColors.Label, align = 0f)
            label(lastLabel, right, bottom + 22f, 13f, color = ChartColors.Label, align = 1f)
        }
        val path = Path()
        values.forEachIndexed { index, value ->
            if (index == 0) path.moveTo(x(index) * unit, y(value) * unit) else path.lineTo(x(index) * unit, y(value) * unit)
        }
        if (values.size > 1) {
            if (ClusterStyle.isW206 || ClusterStyle.isW220 || ClusterStyle.isModern) fillBelow(path, x(0), x(values.lastIndex), bottom)
            draw.drawPath(path, ChartColors.Line, style = Stroke(2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (average != null) {
            draw.drawLine(
                ChartColors.Label,
                Offset(left * unit, y(average) * unit),
                Offset(right * unit, y(average) * unit),
                1.5f * unit,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * unit, 4f * unit)),
            )
        }
        // More of them would run together.
        if (values.size <= 30) values.forEachIndexed { index, value -> draw.drawCircle(ChartColors.Line, 3f * unit, Offset(x(index) * unit, y(value) * unit)) }
        val index = selected.coerceIn(values.indices)
        val point = Offset(x(index) * unit, y(values[index]) * unit)
        draw.drawLine(ChartColors.Ink, Offset(point.x, 10f * unit), Offset(point.x, bottom * unit), unit)
        draw.drawCircle(ChartColors.Ink, 5.5f * unit, point)
        draw.drawCircle(ChartColors.Line, 3.5f * unit, point)
    }
}

/** One point per tank, with its temperature from left to right and a dashed line for the trend. Tap or drag to choose the [selected] one. */
@Composable
internal fun TemperatureChart(consumption: TemperatureConsumption, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tanks = consumption.tanks
    if (tanks.isEmpty()) return
    val liters = tanks.map { it.litersPer100Km }
    val degrees = tanks.map { it.temperatureC }
    val stepY = niceStep((liters.max() - liters.min()).coerceAtLeast(liters.max() * 0.1), 4, minimum = 0.1)
    val minY = floor(liters.min() / stepY) * stepY
    val maxY = (ceil(liters.max() / stepY) * stepY).coerceAtLeast(minY + stepY)
    val stepX = niceStep(degrees.max() - degrees.min(), 5, minimum = 2.0)
    val minX = floor(degrees.min() / stepX) * stepX
    val maxX = (ceil(degrees.max() / stepX) * stepX).coerceAtLeast(minX + stepX)
    val left = 44f
    val top = 10f
    val stretch = chartStretch()
    val bottom = 146f + stretch

    fun x(celsius: Double, width: Float) = left + (width - 16f - left) * ((celsius - minX) / (maxX - minX)).toFloat()
    fun y(value: Double) = bottom - (bottom - top) * ((value - minY) / (maxY - minY)).toFloat()
    fun points(width: Float) = tanks.map { Offset(x(it.temperatureC, width), y(it.litersPer100Km)) }

    val touch = modifier.chartTouch(left) { at, width ->
        val points = points(width)
        onSelect(points.indices.minBy { (points[it] - at).getDistanceSquared() })
    }
    val description = "Consumption by temperature, ${tanks.size} ${if (tanks.size == 1) "tank" else "tanks"} between ${degrees.min().roundToInt()} and ${degrees.max().roundToInt()} °C"
    Chart(176f + stretch, description, touch, axis = left) {
        val right = width - 16f
        val points = points(width)
        for (index in 0..((maxY - minY) / stepY).roundToInt()) {
            val value = minY + index * stepY
            draw.drawLine(ChartColors.Grid, Offset(left * unit, y(value) * unit), Offset(right * unit, y(value) * unit), unit)
            axisLabel(String.format(Locale.ROOT, if (stepY >= 1.0) "%.0f" else "%.1f", value), 36f, y(value))
        }
        for (index in 0..((maxX - minX) / stepX).roundToInt()) {
            val value = minX + index * stepX
            label("${value.roundToInt()}°", x(value, width), bottom + 22f, 13f, color = ChartColors.Label)
        }
        consumption.trend?.let { trend ->
            draw.clipRect(left * unit, top * unit, right * unit, bottom * unit) {
                drawLine(
                    ChartColors.Label,
                    Offset(x(degrees.min(), width) * unit, y(trend.litersAt(degrees.min())) * unit),
                    Offset(x(degrees.max(), width) * unit, y(trend.litersAt(degrees.max())) * unit),
                    1.5f * unit,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * unit, 4f * unit)),
                )
            }
        }
        // Points on top of each other look darker.
        points.forEach { draw.drawCircle(ChartColors.Line.copy(alpha = 0.7f), 4f * unit, it * unit) }
        val point = points[selected.coerceIn(points.indices)] * unit
        draw.drawCircle(ChartColors.Ink, 6.5f * unit, point)
        draw.drawCircle(ChartColors.Line, 4.5f * unit, point)
    }
}

/** The two parts of each bar of a [SpendingChart]. */
internal object SpendingColors {
    val Fuel get() = if (ClusterStyle.isW220) ScreenColors.Gold else WheelColors.Accent
    val Other get() = if (ClusterStyle.isW220) ScreenColors.Blue else if (ClusterStyle.isModern) ModernColors.Bar else WheelColors.Ink
}

/** What each of the [months] cost, fuel below everything else. Tap or drag to choose the [selected] one. */
@Composable
internal fun SpendingChart(months: List<MonthSpending>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val highest = months.maxOf { it.fuel + it.other.coerceAtLeast(0.0) }.coerceAtLeast(4.0)
    val step = niceStep(highest, 3)
    val top = ceil(highest / step) * step
    val description = "Costs of the last ${months.size} months. The most in one month is ${months.maxOf { it.total }.roundToInt()}"
    val stretch = chartStretch()
    Chart(150f + stretch, description, modifier.chartTouch(46f) { at, width -> onSelect(nearest(at.x, 60f, width - 12f, months.size)) }, axis = 46f) {
        fun y(value: Double) = 118f + stretch - (105.6f + stretch) * (value / top).toFloat()
        for (index in 0..(top / step).roundToInt()) {
            val value = index * step
            draw.drawLine(ChartColors.Grid, Offset(46f * unit, y(value) * unit), Offset(width * unit, y(value) * unit), unit)
            axisLabel(value.roundToInt().toString(), 40f, y(value))
        }
        val gap = (width - 72f) / (months.size - 1).coerceAtLeast(1)
        val barWidth = 14f * barScale()
        months.forEachIndexed { index, month ->
            val center = 60f + index * gap
            val isSelected = index == selected
            val alpha = if (isSelected) 1f else 0.6f
            fun part(from: Double, to: Double, color: Color) {
                if (to <= from) return
                draw.drawRect(color.copy(alpha = color.alpha * alpha), Offset((center - barWidth / 2) * unit, y(to) * unit), Size(barWidth * unit, (y(from) - y(to)) * unit))
            }
            part(0.0, month.fuel, SpendingColors.Fuel)
            part(month.fuel, month.fuel + month.other, SpendingColors.Other)
            val name = months[index].month.month.getDisplayName(TextStyle.NARROW, Locale.ENGLISH)
            label(name, center, 140f + stretch, 14f, bold = isSelected, color = if (isSelected) ChartColors.Ink else ChartColors.Label)
        }
    }
}

/** Which of [count] values between [left] and [right] is closest to [x]. */
private fun nearest(x: Float, left: Float, right: Float, count: Int): Int =
    ((x - left) / (right - left) * (count - 1)).roundToInt().coerceIn(0, count - 1)

/** Shades the area between a line and [base]. */
private fun InstrumentScope.fillBelow(line: Path, from: Float, to: Float, base: Float) {
    val area = Path().apply {
        addPath(line)
        lineTo(to * unit, base * unit)
        lineTo(from * unit, base * unit)
        close()
    }
    if (ClusterStyle.isW220) {
        draw.drawPath(area, ScreenColors.Blue.copy(alpha = 0.2f))
        return
    }
    draw.drawPath(
        area,
        Brush.verticalGradient(
            listOf(WheelColors.Accent.copy(alpha = if (ClusterStyle.isModern) 0.38f else 0.55f), WheelColors.Accent.copy(alpha = 0.04f)),
            startY = area.getBounds().top,
            endY = area.getBounds().bottom,
        ),
    )
}

/** One bar of a chart. The leading one stands out. [gap] is the distance to the next one, from middle to middle. */
private fun InstrumentScope.chartBar(center: Float, top: Float, bottom: Float, leads: Boolean, gap: Float) {
    if (ClusterStyle.isModern) {
        val width = minOf(24f * barScale(), gap * 0.62f)
        if (bottom > top) roundBar(center, top, bottom, width, if (!leads) ModernColors.Bar else if (ClusterStyle.isOneUi) ModernColors.Filled else WheelColors.Accent)
        return
    }
    val width = if (ClusterStyle.isW220) minOf(18f * barScale(), gap * 0.7f) else (if (ClusterStyle.isW206) 14f else 12f) * barScale()
    val brush = when {
        ClusterStyle.isW220 -> SolidColor(if (leads) ScreenColors.Gold else ScreenColors.Blue)
        ClusterStyle.isW206 -> barBrush(leads, top * unit, bottom * unit)
        leads -> SolidColor(WheelColors.Accent)
        else -> SolidColor(WheelColors.Ink)
    }
    draw.drawRect(brush, Offset((center - width / 2f) * unit, top * unit), Size(width * unit, (bottom - top) * unit))
}

fun speedChartSeries(
    segments: List<TrackSegment>,
    startUtcMs: Long,
): List<List<ChartPoint>> = segments.mapNotNull { segment ->
    val points = segment.points
    if (points.size < 2) return@mapNotNull null
    points.mapIndexed { index, point ->
        val x = ((point.timestampMs - startUtcMs) / 1000.0).coerceAtLeast(0.0)
        val speedKmh = point.speedMetersPerSecond?.takeIf { it >= 0f }?.toDouble()?.times(3.6)
            ?: if (index > 0) {
                val from = points[index - 1]
                val dtSeconds = (point.timestampMs - from.timestampMs) / 1000.0
                if (dtSeconds > 0.0) {
                    Geodesic.distanceMeters(from.geoPoint, point.geoPoint) / dtSeconds * 3.6
                } else {
                    0.0
                }
            } else {
                0.0
            }
        ChartPoint(x, speedKmh)
    }
}

fun elevationChartSeries(
    segments: List<TrackSegment>,
    startUtcMs: Long,
): List<List<ChartPoint>> = segments.mapNotNull { segment ->
    val points = segment.points.mapNotNull { point ->
        val elevation = point.eleMeters ?: return@mapNotNull null
        val x = ((point.timestampMs - startUtcMs) / 1000.0).coerceAtLeast(0.0)
        ChartPoint(x, elevation)
    }
    points.takeIf { it.size >= 2 }
}

/**
 * Time spent in each speed range, as the sliders of an old Mercedes heater panel. The longest one is amber.
 * The W204 design shows rows of lit blocks instead, the W206 design glowing lines, the W220 design
 * flat blocks, and the modern designs plain bars.
 */
@Composable
fun SpeedBuckets(
    histogram: SpeedBucketHistogram,
    modifier: Modifier = Modifier,
    selectedBucket: Int? = null,
    onSelectBucket: ((Int?) -> Unit)? = null,
) {
    val max = histogram.seconds.maxOrNull() ?: 0.0
    val busiest = if (max > 0.0) histogram.seconds.indexOf(max) else -1
    Column(modifier) {
        histogram.seconds.forEachIndexed { index, seconds ->
            val isSelected = selectedBucket == index
            val isAccent = if (selectedBucket != null) isSelected else index == busiest
            val rowModifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (ClusterStyle.isModern) 34.dp else if (ClusterStyle.isW220) 32.dp else 46.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(if (isSelected) Modifier.background(WheelColors.Accent.copy(alpha = 0.14f)) else Modifier)
                .then(
                    if (onSelectBucket != null && seconds > 0.0) {
                        Modifier.clickable(role = Role.Button) { onSelectBucket(if (isSelected) null else index) }
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 4.dp)
                .semantics(mergeDescendants = true) {}
            Row(
                modifier = rowModifier,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    bucketLabel(histogram.thresholdsKmh, index),
                    style = if (isSelected) WheelType.RowBold.onSurface() else WheelType.Row.onSurface(),
                    color = if (isSelected) WheelColors.Accent else mutedInk(),
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = if (ClusterStyle.isModern) 70.dp else 64.dp),
                )
                val fraction = if (max > 0.0) (seconds / max).toFloat() else 0f
                LevelBar(fraction, Modifier.weight(1f), if (isAccent) WheelColors.Accent else WheelColors.Ink)
                Text(
                    formatDuration(seconds),
                    style = WheelType.RowBold.onSurface(),
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = 46.dp),
                )
            }
        }
    }
}

/** How much of something there is, from 0 to 1, in the style of the design. Only the slider of the W201 and the blocks of the W212 have the [knobColor]. */
@Composable
internal fun LevelBar(fraction: Float, modifier: Modifier = Modifier, knobColor: Color = WheelColors.Accent) = when (ClusterStyle.design) {
    ClusterDesign.W201 -> HeaterSlider(fraction, knobColor, modifier)
    ClusterDesign.W204 -> BlockBar(fraction, modifier)
    ClusterDesign.W206 -> GlowBar(fraction, modifier)
    ClusterDesign.W212 -> LitBlocks(fraction, modifier, knobColor)
    ClusterDesign.W220 -> ScreenBlocks(fraction, modifier)
    ClusterDesign.R50, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> PillBar(fraction, modifier)
}

/** Widths of the marks under a slider, from min to max, relative to the gap between them. */
private val SliderMarks = listOf(1f, 1f, 1f, 1f, 1.5f, 2.2f, 3.2f, 4.5f, 6f, 8f)

/** A knob in a slot, above marks that grow longer towards the right and are lit up to the knob. */
@Composable
private fun HeaterSlider(fraction: Float, color: Color, modifier: Modifier) {
    Canvas(modifier.height(38.dp)) {
        val knob = Size(13.dp.toPx(), 25.dp.toPx())
        val start = knob.width / 2
        val travel = size.width - knob.width
        val position = start + travel * fraction
        val slotY = 13.5.dp.toPx()

        val slot = Size(size.width, 8.dp.toPx())
        val slotTop = Offset(0f, slotY - slot.height / 2)
        val slotCorner = CornerRadius(2.dp.toPx())
        drawRoundRect(WheelColors.Well, slotTop, slot, slotCorner)
        drawRoundRect(
            Brush.verticalGradient(
                listOf(Color.Black, WheelColors.WellBorder.copy(alpha = 0.7f)),
                startY = slotTop.y,
                endY = slotTop.y + slot.height,
            ),
            slotTop,
            slot,
            slotCorner,
            style = Stroke(1.dp.toPx()),
        )

        val gap = travel / (SliderMarks.sum() + SliderMarks.size - 1)
        val markTop = 30.dp.toPx()
        val markHeight = 5.dp.toPx()
        fun marks(ink: Color) {
            var x = start
            SliderMarks.forEach { width ->
                drawRect(ink, Offset(x, markTop), Size(width * gap, markHeight))
                x += (width + 1) * gap
            }
        }
        marks(WheelColors.PanelBorder)
        clipRect(right = position) { marks(color) }

        val knobTop = Offset(position - knob.width / 2, slotY - knob.height / 2)
        val corner = CornerRadius(3.dp.toPx())
        for (drop in listOf(1.dp, 2.dp, 3.dp)) {
            drawRoundRect(Color.Black.copy(alpha = 0.3f), knobTop + Offset(0f, drop.toPx()), knob, corner)
        }
        drawRoundRect(
            Brush.verticalGradient(
                0f to KeyTone.Neutral.face.top,
                0.49f to KeyTone.Neutral.face.upper,
                0.51f to KeyTone.Neutral.face.lower,
                1f to KeyTone.Neutral.face.bottom,
                startY = knobTop.y,
                endY = knobTop.y + knob.height,
            ),
            knobTop,
            knob,
            corner,
        )
        drawRoundRect(WheelColors.WellBorder, knobTop, knob, corner, style = Stroke(1.dp.toPx()))
        val line = 2.dp.toPx()
        drawRect(color, Offset(position - line / 2, slotY - 7.dp.toPx()), Size(line, 14.dp.toPx()))
    }
}

internal fun bucketLabel(thresholds: List<Double>, index: Int): String {
    fun text(value: Double) = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
    return when {
        thresholds.isEmpty() -> "All"
        index == 0 -> "Under ${text(thresholds.first())}"
        index >= thresholds.size -> "Over ${text(thresholds.last())}"
        else -> "${text(thresholds[index - 1])}–${text(thresholds[index])}"
    }
}

private val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun WeekdayChart(tripsByWeekday: List<Int>, modifier: Modifier = Modifier) {
    val max = tripsByWeekday.max()
    val busiest = if (max > 0) tripsByWeekday.indexOf(max) else -1
    val description = if (max > 0) "Trips by weekday. ${weekdays[busiest]} leads with $max" else "Trips by weekday. No trips"
    val stretch = chartStretch()
    Chart(150f + stretch, description, modifier, axis = 26f) {
        val top = max.coerceAtLeast(4)
        val gap = (width - 74f) / 6
        fun y(count: Int) = 118f + stretch - (105.6f + stretch) * count / top
        val step = niceStep(top.toDouble(), 3).toInt()
        for (value in 0..top step step) {
            draw.drawLine(ChartColors.Grid, Offset(26f * unit, y(value) * unit), Offset(width * unit, y(value) * unit), unit)
            axisLabel(value.toString(), 18f, y(value))
        }
        tripsByWeekday.forEachIndexed { index, count ->
            val center = 50f + index * gap
            val leads = index == busiest
            chartBar(center, y(count), 118f + stretch, leads, gap)
            label(weekdays[index], center, 140f + stretch, 14f, bold = leads, color = if (leads) ChartColors.Ink else ChartColors.Label)
            if (leads) label(count.toString(), center + (if (ClusterStyle.isModern) 17f else 12f) * barScale(), y(count) + 12f, 15f, bold = true, align = 0f)
        }
    }
}

private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** The distance of twelve months, from January or from [firstMonth] on. */
@Composable
fun MonthChart(metersByMonth: List<Double>, modifier: Modifier = Modifier, firstMonth: Int = 1, title: String = "Distance by month") {
    val months = months.drop(firstMonth - 1) + months.take(firstMonth - 1)
    val km = metersByMonth.map { it / 1_000.0 }
    val busiest = km.indices.maxByOrNull { km[it] }?.takeIf { km[it] > 0.0 }
    val description = "$title." + busiest?.let { " ${months[it]} leads with ${km[it].roundToInt()} km" }.orEmpty()
    val stretch = chartStretch()
    Chart(150f + stretch, description, modifier, axis = 38f) {
        val gap = (width - 64f) / 11
        val step = niceStep(km.max().coerceAtLeast(4.0), 3)
        val top = ceil(km.max().coerceAtLeast(4.0) / step) * step
        fun y(value: Double) = 118f + stretch - (105.6f + stretch) * (value / top).toFloat()
        for (index in 0..(top / step).roundToInt()) {
            val value = index * step
            draw.drawLine(ChartColors.Grid, Offset(38f * unit, y(value) * unit), Offset(width * unit, y(value) * unit), unit)
            axisLabel(value.roundToInt().toString(), 32f, y(value))
        }
        km.forEachIndexed { index, value ->
            val center = 52f + index * gap
            val leads = index == busiest
            chartBar(center, y(value), 118f + stretch, leads, gap)
            label(months[index].take(1), center, 140f + stretch, 14f, bold = leads, color = if (leads) ChartColors.Ink else ChartColors.Label)
        }
    }
}

private val heatLevels get() = when {
    ClusterStyle.isModern -> ModernColors.Heat
    ClusterStyle.isW206 -> W206HeatLevels
    ClusterStyle.isW220 -> ScreenHeatLevels
    else -> AmberHeatLevels
}

private val AmberHeatLevels = listOf(
    Color(0xFF1B1E20),
    Color(0xFF3E2A10),
    Color(0xFF654112),
    Color(0xFF8B5915),
    Color(0xFFD8881A),
    Color(0xFFFF9F1C),
)

private val W206HeatLevels = listOf(
    Color(0xFF132038),
    Color(0xFF1B417F),
    Color(0xFF2560BD),
    Color(0xFF3E86EA),
    Color(0xFF8CC2FF),
    Color.White,
)

private val ScreenHeatLevels = listOf(
    Color(0xFF3E4445),
    Color(0xFF35596A),
    Color(0xFF417C98),
    Color(0xFF5BA2C6),
    Color(0xFF7CC0EE),
    Color(0xFFDDA84A),
)

/** Trips by weekday (rows, Monday first) and start hour (columns). */
@Composable
fun WeekdayHourGrid(trips: List<List<Int>>, modifier: Modifier = Modifier) {
    val max = trips.maxOf { it.max() }
    if (ClusterStyle.isOneUi) {
        HourTracks(trips, max, modifier)
        return
    }
    Chart(154f, "Trips by weekday and start hour", modifier) {
        val gap = (width - 38f) / 24
        trips.forEachIndexed { day, hours ->
            label(weekdays[day], 0f, 12f + day * 18f, 13f, color = ChartColors.Label, align = 0f)
            hours.forEachIndexed { hour, count ->
                val level = if (count == 0) 0 else ceil(count * 5.0 / max).toInt()
                draw.drawRoundRect(
                    heatLevels[level],
                    Offset((38f + hour * gap) * unit, day * 18f * unit),
                    Size((gap - 2f) * unit, 15f * unit),
                    CornerRadius((if (ClusterStyle.isModern) 3f else 1.5f) * unit),
                )
            }
        }
        for (hour in 0 until 24 step 3) {
            val x = 37f + (hour + 0.5f) * gap
            val major = hour % 6 == 0
            if (!ClusterStyle.isW206 && !ClusterStyle.isW220 && !ClusterStyle.isModern) draw.drawLine(
                WheelColors.Ink,
                Offset(x * unit, 127f * unit),
                Offset(x * unit, (if (major) 134f else 131f) * unit),
                (if (major) 2.5f else 1f) * unit,
            )
            if (major) label(hour.toString(), x, 150f, 13f, color = ChartColors.Label)
        }
    }
}

/** The same on a track for each day, with the hours in which there were trips. */
@Composable
private fun HourTracks(trips: List<List<Int>>, max: Int, modifier: Modifier) = Chart(170f, "Trips by weekday and start hour", modifier) {
    val end = width - 34f
    val hour = end / 24
    trips.forEachIndexed { day, hours ->
        val top = day * 21f
        val track = Path().apply { addRoundRect(RoundRect(0f, top * unit, end * unit, (top + 15f) * unit, CornerRadius(7.5f * unit))) }
        draw.drawPath(track, heatLevels[0])
        draw.clipPath(track) {
            hours.forEachIndexed { index, count ->
                if (count > 0) drawRect(heatLevels[ceil(count * 5.0 / max).toInt()], Offset(index * hour * unit, top * unit), Size((hour - 1f) * unit, 15f * unit))
            }
        }
        label(weekdays[day], width, top + 12f, 13f, color = ChartColors.Label, align = 1f)
    }
    for (at in 0..24 step 6) {
        val x = at * hour
        if (at in 1..23) {
            val dashes = PathEffect.dashPathEffect(floatArrayOf(3f * unit, 3f * unit))
            draw.drawLine(ChartColors.Label, Offset(x * unit, 0f), Offset(x * unit, 144f * unit), unit, pathEffect = dashes)
        }
        label(at.toString(), x, 164f, 13f, color = ChartColors.Label, align = at / 24f)
    }
}

/** Replay position on a ruler. Tap or drag to seek. */
@Composable
fun ReplayRuler(seconds: () -> Double, totalSeconds: Double, onSeek: (Double) -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    val currentOnSeek by rememberUpdatedState(onSeek)
    val total by rememberUpdatedState(totalSeconds)
    val inset = if (ClusterStyle.isW212) RollerInset else 4.dp
    fun fraction() = if (totalSeconds > 0.0) (seconds() / totalSeconds).toFloat().coerceIn(0f, 1f) else 0f
    Canvas(
        modifier
            .graphicsLayer()
            .fillMaxWidth()
            .height(if (ClusterStyle.isW212) 46.dp else 34.dp)
            .pointerInput(inset) {
                val inset = inset.toPx()
                fun seek(x: Float) = currentOnSeek(((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f) * total)
                detectTapGestures { seek(it.x) }
            }
            .pointerInput(inset) {
                val inset = inset.toPx()
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    currentOnSeek(((change.position.x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f) * total)
                }
            }
            .semantics {
                contentDescription = description ?: "Replay position ${formatDuration(seconds())} of ${formatDuration(totalSeconds)}"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction(), 0f..1f)
                setProgress { target ->
                    currentOnSeek(target.coerceIn(0f, 1f) * total)
                    true
                }
            },
    ) {
        val fraction = fraction()
        if (ClusterStyle.isW212) {
            drawRoller(fraction)
            return@Canvas
        }
        val inset = inset.toPx()
        val span = size.width - 2 * inset
        if (ClusterStyle.isW206) {
            drawStarSlider(inset, span, fraction)
            return@Canvas
        }
        if (ClusterStyle.isW220) {
            drawDiamondSlider(inset, span, fraction)
            return@Canvas
        }
        if (ClusterStyle.isModern) {
            drawGapSlider(inset, span, fraction)
            return@Canvas
        }
        for (index in 0..38) {
            val major = index % 10 == 0
            val x = inset + span * index / 38f
            drawLine(
                if (major) WheelColors.Ink else WheelColors.Muted,
                Offset(x, (if (major) 12.dp else 18.dp).toPx()),
                Offset(x, 28.dp.toPx()),
                (if (major) 2.5.dp else 1.2.dp).toPx(),
            )
        }
        drawRect(
            WheelColors.Accent,
            Offset(inset + span * fraction - 2.dp.toPx(), 2.dp.toPx()),
            Size(4.dp.toPx(), 30.dp.toPx()),
        )
    }
}
