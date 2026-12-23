package com.shennarwp.wheel.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.shennarwp.wheel.ui.theme.Arimo
import com.shennarwp.wheel.ui.theme.GaugeFont
import com.shennarwp.wheel.ui.theme.WheelColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

// The gauge font is narrow with low digits, so it is set larger to fill the same space as Arimo.
private const val GAUGE_TEXT_SCALE = 1.2f
private const val GAUGE_DIGIT_HEIGHT = 0.632f

/** How far needle shadows fall, as a share of the needle length. Two faint ones make a soft edge. */
private val SHADOW_DEPTHS = listOf(0.025f, 0.045f)
private val NeedleShadow = Color.Black.copy(alpha = 0.32f)

/** Size of the dial floor inside its opening. The rest is the wall leading down to it. */
private const val FLOOR_SCALE = 0.945f

/** Drawing helpers in design units, where [unit] is the size of one design unit in pixels. Angles start at 12 o'clock. */
internal class InstrumentScope(
    val draw: DrawScope,
    private val measurer: TextMeasurer,
    val unit: Float,
    private val gauge: Boolean = false,
) {
    /** Distance from the middle of a digit down to its baseline, as a share of the text size. */
    val digitCentre = if (gauge) GAUGE_DIGIT_HEIGHT * GAUGE_TEXT_SCALE / 2f else 0.36f

    fun polar(cx: Float, cy: Float, radius: Float, angle: Float): Offset {
        val radians = Math.toRadians(angle.toDouble())
        return Offset((cx + radius * sin(radians).toFloat()) * unit, (cy - radius * cos(radians).toFloat()) * unit)
    }

    fun tick(
        cx: Float,
        cy: Float,
        outer: Float,
        length: Float,
        angle: Float,
        width: Float,
        color: Color = WheelColors.Ink,
    ) {
        draw.drawLine(color, polar(cx, cy, outer, angle), polar(cx, cy, outer - length, angle), width * unit)
    }

    fun needle(
        cx: Float,
        cy: Float,
        angle: Float,
        length: Float,
        baseWidth: Float,
        tipWidth: Float,
        color: Color = WheelColors.Amber,
        tail: Float = 0f,
    ) {
        val path = Path().apply {
            moveTo((cx - baseWidth / 2f) * unit, (cy + tail) * unit)
            lineTo((cx - tipWidth / 2f) * unit, (cy - length) * unit)
            lineTo((cx + tipWidth / 2f) * unit, (cy - length) * unit)
            lineTo((cx + baseWidth / 2f) * unit, (cy + tail) * unit)
            close()
        }
        val pivot = Offset(cx * unit, cy * unit)
        for (depth in SHADOW_DEPTHS) {
            draw.translate(top = length * depth * unit) { rotate(angle, pivot) { drawPath(path, NeedleShadow) } }
        }
        draw.rotate(angle, pivot) { drawPath(path, color) }
    }

    fun hub(cx: Float, cy: Float, radius: Float) {
        val center = Offset(cx * unit, cy * unit)
        for (depth in SHADOW_DEPTHS) {
            draw.drawCircle(NeedleShadow, radius * unit, center + Offset(0f, radius * depth * 5f * unit))
        }
        draw.drawCircle(WheelColors.Hub, radius * unit, center)
        draw.drawCircle(WheelColors.HubBorder, radius * unit, center, style = Stroke(unit))
    }

    private fun measure(text: String, size: Float, bold: Boolean, color: Color) = with(draw) {
        measurer.measure(
            text,
            TextStyle(
                fontFamily = if (gauge) GaugeFont else Arimo,
                fontSize = (size * unit * if (gauge) GAUGE_TEXT_SCALE else 1f).toSp(),
                // The gauge font is heavy already and has no bold, which Android would otherwise fake.
                fontWeight = if (bold && !gauge) FontWeight.Bold else FontWeight.Normal,
                // Kerning in the gauge font would swallow the decimal point.
                fontFeatureSettings = if (gauge) "\"kern\" 0" else "tnum",
                color = color,
            ),
            softWrap = false,
            maxLines = 1,
        )
    }

    /** Draws text with its baseline at [baseline]. [align] is 0 for left, 0.5 for centred and 1 for right. */
    fun label(
        text: String,
        x: Float,
        baseline: Float,
        size: Float,
        bold: Boolean = false,
        color: Color = WheelColors.Ink,
        align: Float = 0.5f,
    ) {
        val layout = measure(text, size, bold, color)
        draw.drawText(layout, topLeft = Offset(x * unit - layout.size.width * align, baseline * unit - layout.firstBaseline))
    }

    /** A scale number centred on a point of the dial. */
    fun scaleLabel(text: String, cx: Float, cy: Float, radius: Float, angle: Float, size: Float) {
        val center = polar(cx, cy, radius, angle)
        label(text, center.x / unit, center.y / unit + size * digitCentre, size)
    }

    fun fitTextSize(text: String, size: Float, maxWidth: Float): Float {
        val width = measure(text, size, bold = true, color = Color.Black).size.width / unit
        return if (width <= maxWidth) size else size * maxWidth / width
    }
}

/** A square drawing surface of [units] design units that scales to the space it is given. */
@Composable
internal fun Instrument(
    units: Float,
    description: String,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 1f,
    onDraw: InstrumentScope.() -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    Canvas(modifier.aspectRatio(aspectRatio).clearAndSetSemantics { contentDescription = description }) {
        InstrumentScope(this, measurer, size.width / units).onDraw()
    }
}

/** A round gauge sunk below the panel, behind clear glass and lit from above. */
@Composable
internal fun Dial(
    units: Float,
    description: String,
    modifier: Modifier = Modifier,
    onDraw: InstrumentScope.() -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    Canvas(modifier.aspectRatio(1f).clearAndSetSemantics { contentDescription = description }) {
        drawRecess()
        scale(FLOOR_SCALE) { InstrumentScope(this, measurer, size.width / units, gauge = true).onDraw() }
        drawGlass()
    }
}

/** The wall of the opening, dark at the top and lit at the bottom, and the floor with the shadow cast on it. */
private fun DrawScope.drawRecess() {
    val radius = size.minDimension / 2f
    val floor = radius * FLOOR_SCALE
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF020303), Color(0xFF0D0F10), Color(0xFF3A3F42))), radius)
    val lip = radius * 0.012f
    drawCircle(
        Brush.verticalGradient(listOf(WheelColors.PanelBorder, WheelColors.WellBorder)),
        radius - lip / 2f,
        style = Stroke(lip),
    )
    drawCircle(WheelColors.Panel, floor)
    clipPath(circlePath(floor)) {
        val shadow = floor * 1.12f
        drawCircle(
            Brush.radialGradient(
                0.74f to Color.Transparent,
                0.9f to Color.Black.copy(alpha = 0.5f),
                1f to Color.Black.copy(alpha = 0.9f),
                center = center + Offset(0f, floor * 0.13f),
                radius = shadow,
            ),
            floor,
        )
    }
    drawCircle(Color.Black.copy(alpha = 0.7f), floor, style = Stroke(lip))
}

/** A faint reflection across the upper part of the glass. */
private fun DrawScope.drawGlass() {
    val radius = size.minDimension / 2f * FLOOR_SCALE
    clipPath(circlePath(radius)) {
        val height = radius * 1.5f
        drawOval(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.02f)),
                startY = center.y - radius,
                endY = center.y - radius * 0.1f,
            ),
            topLeft = Offset(center.x - radius * 1.3f, center.y - radius * 0.1f - height),
            size = Size(radius * 2.6f, height),
        )
    }
}

private fun DrawScope.circlePath(radius: Float) = Path().apply { addOval(Rect(center, radius)) }

/** Swings a needle from its [rest] position to [target], and on to later targets. */
@Composable
internal fun rememberNeedle(target: Float, rest: Float): Animatable<Float, *> {
    val needle = remember { Animatable(rest) }
    LaunchedEffect(target) {
        needle.animateTo(target, tween(durationMillis = 900, easing = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)))
    }
    return needle
}

/** The next round number at or above [value] whose fifth is easy to read. */
internal fun roundScale(value: Double): Double {
    if (value <= 50.0) return 50.0
    val magnitude = 10.0.pow(floor(log10(value)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it >= value }
}

/** Distance of the last 30 days, on a scale that grows with it. */
@Composable
fun DistanceDial(meters: Double, modifier: Modifier = Modifier) {
    val km = meters / 1_000.0
    val scale = roundScale(km)
    val needle = rememberNeedle((-125.0 + 250.0 * km / scale).toFloat(), rest = -125f)
    val kmText = String.format(Locale.ROOT, "%.1f", km)
    Dial(224f, "$kmText km in the last 30 days", modifier) {
        for (index in 0..20) {
            val angle = -125f + index * 12.5f
            val major = index % 4 == 0
            tick(112f, 112f, 105f, if (major) 15f else if (index % 2 == 0) 11f else 7f, angle, if (major) 4.5f else 2f)
            if (major) {
                val text = (scale * index / 20.0).roundToInt().toString()
                scaleLabel(text, 112f, 112f, if (text.length > 4) 64f else 70f, angle, if (text.length > 4) 14f else 17f)
            }
        }
        label(kmText, 112f, 191f, 27f, bold = true)
        label("km", 112f, 208f, 14f)
        needle(112f, 112f, needle.value, 95f, 6f, 3f)
        hub(112f, 112f, 13f)
    }
}

private const val SPEED_DEGREES_PER_KMH = 1.28f
private const val SPEED_REST = -137f

private fun speedAngle(kmh: Double): Float =
    ((kmh - 120.0) * SPEED_DEGREES_PER_KMH).toFloat().coerceIn(SPEED_REST, -SPEED_REST)

/** The main speedometer. The yellow marks show the speed thresholds from Settings. */
@Composable
fun Speedometer(
    speedKmh: Double,
    tripMeters: Double,
    odometerKm: Double?,
    thresholdsKmh: List<Double>,
    modifier: Modifier = Modifier,
) {
    val needle = rememberNeedle(speedAngle(speedKmh), SPEED_REST)
    val speedText = speedKmh.roundToInt().toString()
    val tenths = (tripMeters / 100.0).roundToLong()
    val description = buildString {
        append("Speedometer, $speedText km/h. ")
        if (odometerKm != null) append("Odometer ${odometerKm.toLong()} km, ")
        append("trip ${tenths / 10.0} km")
    }
    Dial(350f, description, modifier) {
        for (kmh in 20..220 step 10) {
            val angle = speedAngle(kmh.toDouble())
            val major = kmh % 20 == 0
            tick(175f, 175f, 166f, if (major) 22f else 14f, angle, if (major) 6f else 3f)
            if (major) scaleLabel(kmh.toString(), 175f, 175f, 113f, angle, 23f)
        }
        thresholdsKmh.filter { it in 20.0..220.0 }.forEach { threshold ->
            val angle = speedAngle(threshold)
            tick(175f, 175f, 141f, 9f, angle - 1.1f, 2f, WheelColors.Yellow)
            tick(175f, 175f, 141f, 9f, angle + 1.1f, 2f, WheelColors.Yellow)
        }
        if (odometerKm != null) {
            label("km", 175f, 103f, 13f)
            centeredDrums(odometerKm.toLong().toString().padStart(6, '0'), false, 111f)
        }
        centeredDrums(tenths.toString().padStart(4, '0'), true, 209f)
        label(speedText, 175f, 299f, 56f, bold = true)
        label("km/h", 175f, 323f, 16f)
        needle(175f, 175f, needle.value, 150f, 8f, 4f)
        hub(175f, 175f, 19f)
    }
}

private fun InstrumentScope.centeredDrums(text: String, lastIsTenths: Boolean, top: Float) {
    val width = text.length * (DrumSize.Small.cellWidth.value + 1.5f) - 1.5f
    drums(text, lastIsTenths, 175f - width / 2f, top)
}

/** The small speedometer shown under the live map. */
@Composable
fun CompactSpeedometer(speedKmh: Double, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(speedAngle(speedKmh), SPEED_REST)
    Dial(166f, "Speedometer, ${speedKmh.roundToInt()} km/h", modifier) {
        for (kmh in 20..220 step 10) {
            val angle = speedAngle(kmh.toDouble())
            val major = kmh % 40 == 20
            tick(83f, 83f, 78f, if (major) 11f else if (kmh % 20 == 0) 8f else 5f, angle, if (major) 3.5f else 1.5f)
            if (major) scaleLabel(kmh.toString(), 83f, 83f, 52f, angle, 14f)
        }
        label("km/h", 83f, 141f, 13f)
        needle(83f, 83f, needle.value, 70f, 5f, 2.5f)
        hub(83f, 83f, 11f)
    }
}

/** Elevation above, GPS accuracy below. Both needles rest on the left without a signal. */
@Composable
fun ElevationDial(elevationMeters: Double?, accuracyMeters: Double?, modifier: Modifier = Modifier) {
    val base = floor((elevationMeters ?: 0.0) / 100.0) * 100.0
    val elevationAngle = elevationMeters?.let { ((it - base) * 1.2 - 60.0).toFloat() } ?: -72f
    val accuracyAngle = accuracyMeters?.let { (60.0 - it.coerceIn(0.0, 50.0) * 2.4).toFloat() } ?: -60f
    val elevationNeedle = rememberNeedle(elevationAngle, -72f)
    val accuracyNeedle = rememberNeedle(accuracyAngle, -60f)
    val description = if (accuracyMeters == null) {
        "No GPS signal"
    } else {
        listOfNotNull(
            elevationMeters?.let { "Elevation ${it.roundToInt()} m" },
            "GPS accuracy ${accuracyMeters.roundToInt()} m",
        ).joinToString(", ")
    }
    Dial(166f, description, modifier) {
        for (index in 0..4) {
            val major = index % 2 == 0
            tick(83f, 70f, 58f, if (major) 9f else 6f, -60f + index * 30f, if (major) 3f else 2f)
        }
        if (elevationMeters != null) {
            label(base.toInt().toString(), 50f, 56f, 13f)
            label((base + 100.0).toInt().toString(), 116f, 56f, 13f)
        }
        needle(83f, 70f, elevationNeedle.value, 51f, 4f, 2f)
        hub(83f, 70f, 7f)

        for (index in 0..4) {
            tick(83f, 136f, 40f, 7f, -60f + index * 30f, 2.5f, if (index == 0) WheelColors.RedZone else WheelColors.Ink)
        }
        draw.drawArc(
            color = WheelColors.RedZone,
            startAngle = -150f,
            sweepAngle = 22f,
            useCenter = false,
            topLeft = Offset(45f * unit, 98f * unit),
            size = Size(76f * unit, 76f * unit),
            style = Stroke(4f * unit),
        )
        label("50", 44f, 140f, 13f)
        label("0", 122f, 140f, 13f)
        needle(83f, 136f, accuracyNeedle.value, 35f, 4f, 2f)
        hub(83f, 136f, 7f)
    }
}

/** Elapsed time as a stopwatch: minutes in amber, seconds in white. */
@Composable
fun ElapsedDial(elapsedSeconds: Long, modifier: Modifier = Modifier) {
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    Dial(166f, "Elapsed time $minutes minutes $seconds seconds", modifier) {
        for (index in 0 until 60) {
            val major = index % 5 == 0
            tick(83f, 83f, 78f, if (major) 11f else 5f, index * 6f, if (major) 3.5f else 1f)
        }
        listOf("60", "15", "30", "45").forEachIndexed { index, text ->
            scaleLabel(text, 83f, 83f, 54f, index * 90f, 15f)
        }
        needle(83f, 83f, elapsedSeconds % 3600 / 10f, 58f, 5f, 2.5f)
        needle(83f, 83f, seconds * 6f, 66f, 2f, 1f, WheelColors.Ink, tail = 12f)
        hub(83f, 83f, 8f)
    }
}

/** Average speed in white and maximum speed in amber. While replaying, amber follows the replay instead. */
@Composable
fun TripSpeedDial(averageKmh: Double, maximumKmh: Double, replayKmh: Double?, modifier: Modifier = Modifier) {
    val scale = listOf(40, 80, 120, 160, 200, 240, 320).firstOrNull { it >= maximumKmh } ?: 400
    fun angle(kmh: Double) = (-120.0 + 240.0 * (kmh / scale).coerceIn(0.0, 1.0)).toFloat()
    val average = rememberNeedle(angle(averageKmh), -120f)
    val amber = rememberNeedle(angle(replayKmh ?: maximumKmh), -120f)
    val description = if (replayKmh != null) {
        "Replay speed ${replayKmh.roundToInt()} km/h"
    } else {
        "Average ${averageKmh.roundToInt()} km/h, maximum ${maximumKmh.roundToInt()} km/h"
    }
    Dial(170f, description, modifier) {
        for (index in 0..16) {
            val major = index % 4 == 0
            tick(85f, 85f, 79f, if (major) 11f else 6f, -120f + index * 15f, if (major) 3.5f else 1.5f)
        }
        listOf(0, scale / 2, scale).forEachIndexed { index, value ->
            scaleLabel(value.toString(), 85f, 85f, 54f, -120f + index * 120f, 15f)
        }
        label("km/h", 85f, 147f, 13f)
        if (replayKmh == null) needle(85f, 85f, average.value, 66f, 4f, 2f, WheelColors.Ink)
        needle(85f, 85f, amber.value, 70f, 5f, 2.5f)
        hub(85f, 85f, 10f)
    }
}

/** Trips by start hour on a 24-hour dial, with midnight at the top. */
@Composable
fun StartHourDial(tripsByHour: List<Int>, modifier: Modifier = Modifier) {
    val max = tripsByHour.max()
    val busiest = if (max > 0) tripsByHour.indexOf(max) else -1
    val description = if (max > 0) "Trips by start hour. Most trips start at $busiest" else "Trips by start hour. No trips"
    Dial(224f, description, modifier) {
        for (hour in 0 until 24) {
            val angle = hour * 15f
            val major = hour % 6 == 0
            tick(112f, 112f, 106f, if (major) 10f else 5f, angle, if (major) 3.5f else 1.5f)
            if (major) scaleLabel(hour.toString(), 112f, 112f, 84f, angle, 16f)
            if (tripsByHour[hour] > 0) {
                val length = 45f * tripsByHour[hour] / max
                tick(112f, 112f, 29f + length, length, angle, 8f, if (hour == busiest) WheelColors.Amber else WheelColors.Ink)
            }
        }
        draw.drawCircle(
            WheelColors.PanelBorder,
            26f * unit,
            Offset(112f * unit, 112f * unit),
            style = Stroke(1.5f * unit),
        )
    }
}
