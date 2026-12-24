package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.acos
import kotlin.math.floor
import kotlin.math.roundToInt

// Parts that only the W204 design has: silver rings and trims, the dot matrix display and round controls.

private val ChromeLine = Brush.horizontalGradient(
    0f to Color(0xFF75797C),
    0.22f to Color(0xFFE9EBEC),
    0.5f to Color(0xFFA2A6A9),
    0.78f to Color(0xFFEDEFF0),
    1f to Color(0xFF75797C),
)
private val ChromeGrey = Color(0xFFDADCDD)
private val RingInk = Color(0xFF15171A)

/** Dark enough for a W204 dial, and light enough for shadows to show on it. */
private val FloorCentre = Color(0xFF292C2F)
private val FloorEdge = Color(0xFF1D2022)

private val DisplayTop = Color(0xFF2B2C22)
private val DisplayBottom = Color(0xFF1A1B14)
private val DisplayInk = Color(0xFFF1E9CC)
private val DisplayDim = Color(0xFFB0A98A)
private val DisplayLine = Color(0xFFB9B293)

/** Brushed metal that catches the light in two places. */
private fun silver(topLeft: Offset, size: Size) = Brush.linearGradient(
    0f to Color(0xFFF3F4F4),
    0.3f to Color(0xFFB4B7B9),
    0.52f to Color(0xFFDFE1E2),
    0.75f to Color(0xFF989C9F),
    1f to Color(0xFFD6D8D9),
    start = topLeft,
    end = topLeft + Offset(size.width, size.height),
)

private fun DrawScope.silverAround(center: Offset, radius: Float) =
    silver(center - Offset(radius, radius), Size(radius * 2, radius * 2))

/** A black bar between two silver trims, in which keys sit side by side. */
internal fun Modifier.chromeBar(): Modifier = this
    .drawBehind {
        val line = 2.dp.toPx()
        drawRect(Color(0xFF050506))
        drawRect(ChromeLine, size = Size(size.width, line))
        drawRect(ChromeLine, Offset(0f, size.height - line), Size(size.width, line))
        val shade = 5.dp.toPx()
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                startY = size.height,
                endY = size.height + shade,
            ),
            Offset(0f, size.height),
            Size(size.width, shade),
        )
    }
    .padding(vertical = 4.dp)

/** The black opening and fine silver ring around a round key. */
internal fun Modifier.roundKeyFrame(): Modifier = this
    .drawBehind {
        val radius = size.minDimension / 2f
        drawCircle(Color.Black.copy(alpha = 0.35f), radius, center + Offset(0f, 2.dp.toPx()))
        drawCircle(Color(0xFF050506), radius)
        val line = 1.5.dp.toPx()
        drawCircle(
            Brush.verticalGradient(listOf(Color(0xFFB4B7B9), Color(0xFF5F6467))),
            radius - 1.5.dp.toPx(),
            style = Stroke(line),
        )
    }
    .padding(3.5.dp)

// Dials

/**
 * A round gauge with a raised silver ring around a floor sunk below it. [ring] is where the ring ends on the
 * inside, as a share of the radius.
 */
@Composable
private fun W204Dial(
    units: Float,
    description: String,
    modifier: Modifier,
    ring: Float,
    onDraw: InstrumentScope.() -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val backlight = LocalBacklight.current
    Canvas(modifier.aspectRatio(1f).clearAndSetSemantics { contentDescription = description }) {
        drawDialBody(ring, backlight)
        InstrumentScope(this, measurer, size.width / units, Lettering.Scale, backlight).onDraw()
        drawGlass(size.minDimension / 2f * (ring - WALL))
    }
}

/** Width of the wall between the ring and the floor, as a share of the radius. */
private const val WALL = 0.028f
private const val RING_OUTER = 0.968f

private fun DrawScope.drawDialBody(ring: Float, backlight: Float) {
    val radius = size.minDimension / 2f
    // The dial stands out from the panel and shades it.
    for (index in 1..3) {
        drawCircle(Color.Black.copy(alpha = 0.14f), radius + index.dp.toPx(), center + Offset(0f, (index * 1.5f).dp.toPx()))
    }
    drawCircle(Color.Black, radius)
    val fine = radius * 0.009f
    drawCircle(ChromeGrey, radius - fine, style = Stroke(fine))

    val outer = radius * RING_OUTER
    val inner = radius * ring
    drawCircle(silverAround(center, outer), outer)
    // At night the ring is dark, and its marks are lit instead.
    if (backlight > 0f) drawCircle(Color.Black.copy(alpha = 0.78f * backlight), outer)
    // The outer edge of the ring is lit from above, the inner one from below.
    drawCircle(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.8f - 0.5f * backlight), Color.Black.copy(alpha = 0.55f))),
        outer - fine / 2f,
        style = Stroke(fine * 1.4f),
    )
    drawCircle(
        Brush.verticalGradient(
            0f to Color(0xFF020303),
            0.55f to Color(0xFF25282A),
            1f to Color(0xFF8B9093),
            startY = center.y - inner,
            endY = center.y + inner,
        ),
        inner,
    )
    val floor = radius * (ring - WALL)
    drawCircle(Brush.radialGradient(listOf(FloorCentre, FloorEdge), center, floor), floor)
    innerShadow(circlePath(floor), center, floor)
    drawBacklight(floor, backlight)
}

/** The shadow that the upper edge of a round opening casts into it. */
private fun DrawScope.innerShadow(opening: Path, center: Offset, radius: Float) = clipPath(opening) {
    drawCircle(
        Brush.radialGradient(
            0.74f to Color.Transparent,
            0.9f to Color.Black.copy(alpha = 0.45f),
            1f to Color.Black.copy(alpha = 0.9f),
            center = center + Offset(0f, radius * 0.13f),
            radius = radius * 1.12f,
        ),
        radius * 1.01f,
        center,
    )
}

/** An amber or white needle with a ridge along its middle. It starts [from] the centre, below the display. */
private fun InstrumentScope.ridgedNeedle(
    cx: Float,
    cy: Float,
    angle: Float,
    length: Float,
    width: Float,
    from: Float = 0f,
    color: Color = WheelColors.Accent,
) {
    needle(cx, cy, angle, length, width, width * 0.72f, color, tail = -from)
    draw.drawLine(
        Color.White.copy(alpha = 0.4f),
        polar(cx, cy, from, angle),
        polar(cx, cy, length, angle),
        width * 0.18f * unit,
    )
}

private fun InstrumentScope.silverHub(cx: Float, cy: Float, radius: Float) {
    val center = Offset(cx * unit, cy * unit)
    hubShadow(cx, cy, radius)
    draw.drawCircle(draw.silverAround(center, radius * unit), radius * unit, center)
    draw.drawCircle(
        Brush.verticalGradient(
            listOf(Color.White, Color(0xFF55595C)),
            startY = center.y - radius * unit,
            endY = center.y + radius * unit,
        ),
        radius * unit,
        center,
        style = Stroke(unit),
    )
}

/** The dot matrix display in the middle of a dial: a circle with a flat bottom, raised above the floor. */
private fun InstrumentScope.display(c: Float, radius: Float, content: InstrumentScope.() -> Unit) {
    val bezel = 4f
    for (blur in ShadowLayers) {
        draw.translate(top = with(draw) { 6.dp.toPx() }) {
            drawPath(displayPath(c, radius + bezel, with(this) { blur.toPx() } / 2f), ShadowLayer)
        }
    }
    val frame = displayPath(c, radius + bezel)
    val edge = Brush.verticalGradient(
        0f to Color(0xFF6A6F72),
        0.35f to Color(0xFF1B1D1F),
        1f to Color(0xFF3A3E41),
        startY = (c - radius - bezel) * unit,
        endY = (c + radius * FLAT + bezel) * unit,
    )
    draw.drawPath(frame, Color(0xFF060707))
    draw.drawPath(frame, edge, style = Stroke(1.1f * unit))
    val glass = displayPath(c, radius)
    draw.drawPath(
        glass,
        Brush.verticalGradient(
            listOf(DisplayTop, DisplayBottom),
            startY = (c - radius) * unit,
            endY = (c + radius * FLAT) * unit,
        ),
    )
    draw.innerShadow(glass, Offset(c * unit, c * unit), radius * unit)
    content()
}

/** Where the bottom of the display lies below its centre, as a share of its radius. */
private const val FLAT = 0.69f

private fun InstrumentScope.displayPath(c: Float, radius: Float, spread: Float = 0f) = Path().apply {
    val half = Math.toDegrees(acos(FLAT.toDouble())).toFloat()
    arcTo(Rect(Offset(c * unit, c * unit), radius * unit + spread), 90f + half, 360f - 2 * half, forceMoveTo = true)
    close()
}

private fun InstrumentScope.displayText(
    text: String,
    x: Float,
    centreY: Float,
    size: Float,
    color: Color = DisplayInk,
    maxWidth: Float = Float.MAX_VALUE,
) {
    val fitted = fitTextSize(text, size, maxWidth, Lettering.Display)
    label(text, x, centreY + fitted * Lettering.Display.digitCentre, fitted, color = color, lettering = Lettering.Display)
}

private fun InstrumentScope.displayRule(c: Float, y: Float, halfWidth: Float) =
    draw.drawLine(DisplayLine, Offset((c - halfWidth) * unit, y * unit), Offset((c + halfWidth) * unit, y * unit), 1.2f * unit)

private fun InstrumentScope.unitLabel(text: String, x: Float, centreY: Float, size: Float) =
    label(text, x, centreY + size * 0.35f, size, lettering = Lettering.Unit)

/** Marks on the silver ring: dark by day, lit at night. */
private val InstrumentScope.ringInk: Color get() = lerp(RingInk, NightInk, backlight)

private const val SWEEP_START = -118f

/** Fine marks along the bottom of the ring, where there is no scale. */
private fun InstrumentScope.idleMarks(c: Float, outer: Float, length: Float) {
    for (index in 1..26) tick(c, c, outer, length, -SWEEP_START + index * (360f + 2 * SWEEP_START) / 27f, 1.1f, ringInk)
}

private fun w204SpeedAngle(kmh: Double): Float = ((kmh - 140.0) * 0.9 + 10.0).toFloat().coerceIn(-116f, 118f)

private fun InstrumentScope.w204SpeedScale(
    c: Float,
    thresholdsKmh: List<Double>,
    labelStep: Int,
    labelRadius: Float,
    labelSize: Float,
    ring: Float,
) {
    val outer = c * (RING_OUTER - 0.008f)
    val width = c * (RING_OUTER - ring - 0.012f)
    for (kmh in 20..260 step 5) {
        val angle = w204SpeedAngle(kmh.toDouble())
        val (length, thickness) = when {
            kmh % 20 == 0 -> 1f to 0.03f
            kmh % 10 == 0 -> 0.62f to 0.011f
            else -> 0.42f to 0.007f
        }
        tick(c, c, outer, width * length, angle, c * thickness, ringInk)
        if (kmh % labelStep == 20 % labelStep) scaleLabel(kmh.toString(), c, c, labelRadius, angle, labelSize)
    }
    idleMarks(c, outer, width * 0.42f)
    val floor = c * (ring - WALL)
    thresholdsKmh.filter { it in 20.0..260.0 }.forEach {
        tick(c, c, floor - c * 0.004f, c * 0.045f, w204SpeedAngle(it), c * 0.025f, WheelColors.Accent)
    }
}

@Composable
internal fun W204Speedometer(
    speedKmh: Double,
    tripMeters: Double,
    odometerKm: Double?,
    thresholdsKmh: List<Double>,
    note: String?,
    limitKmh: Int?,
    description: String,
    modifier: Modifier,
) {
    val needle = rememberNeedle(w204SpeedAngle(speedKmh), w204SpeedAngle(0.0), full = w204SpeedAngle(260.0))
    W204Dial(374f, description, modifier, ring = 0.84f) {
        w204SpeedScale(187f, thresholdsKmh, 20, 131f, 21f, 0.84f)
        if (limitKmh != null) limitMark(187f, 187f, 187f * (0.84f - WALL) - 1f, 13f, w204SpeedAngle(limitKmh.toDouble()))
        unitLabel("km/h", 187f, 295f, 17f)
        ridgedNeedle(187f, 187f, needle.value, 170f, 8f, from = 100f)
        display(187f, 107f) {
            displayText(kilometres(tripMeters), 187f, 111f, 22f)
            displayText(speedKmh.roundToInt().toString(), 187f, 167f, 82f)
            displayRule(187f, 213f, 90f)
            if (odometerKm != null) displayText("${odometerKm.toLong()} km", 187f, 226f, 18f)
            if (note != null) {
                val top = if (odometerKm != null) 237f else 226f
                val half = 6f + note.length * 4f
                displayText(note, 187f, top + 9.5f, 16f)
                draw.drawRect(
                    DisplayInk,
                    Offset((187f - half) * unit, top * unit),
                    Size(half * 2 * unit, 19f * unit),
                    style = Stroke(1.2f * unit),
                )
            }
        }
    }
}

private fun kilometres(meters: Double) = formatOneDecimal(meters / 1_000.0) + " km"

@Composable
internal fun W204PeriodSpeedometer(
    averageKmh: Double,
    maximumKmh: Double,
    totalMeters: Double,
    trips: String,
    period: String,
    thresholdsKmh: List<Double>,
    description: String,
    modifier: Modifier,
) {
    val average = rememberNeedle(w204SpeedAngle(averageKmh), w204SpeedAngle(0.0))
    val maximum = rememberNeedle(w204SpeedAngle(maximumKmh), w204SpeedAngle(0.0))
    W204Dial(374f, description, modifier, ring = 0.84f) {
        w204SpeedScale(187f, thresholdsKmh, 20, 131f, 21f, 0.84f)
        unitLabel("km/h", 187f, 295f, 17f)
        ridgedNeedle(187f, 187f, average.value, 163f, 7f, from = 100f, color = WheelColors.Ink)
        ridgedNeedle(187f, 187f, maximum.value, 170f, 8f, from = 100f)
        display(187f, 107f) {
            displayText(kilometres(totalMeters), 187f, 112f, 22f, maxWidth = 130f)
            displayText(trips, 187f, 139f, 18f, DisplayDim)
            displayText(averageKmh.roundToInt().toString(), 141f, 180f, 48f, Color.White)
            displayText(maximumKmh.roundToInt().toString(), 233f, 180f, 48f, WheelColors.Accent)
            displayText("avg", 141f, 212f, 16f, DisplayDim)
            displayText("max", 233f, 212f, 16f, DisplayDim)
            displayRule(187f, 227f, 90f)
            displayText(period, 187f, 243f, 18f)
        }
    }
}

@Composable
internal fun W204DistanceDial(
    meters: Double,
    trips: Int,
    totalMeters: Double,
    totalTrips: Int,
    modifier: Modifier = Modifier,
) {
    val km = meters / 1_000.0
    val scale = roundScale(km)
    val needle = rememberNeedle((SWEEP_START + -2 * SWEEP_START * km / scale).toFloat(), SWEEP_START)
    val tripsText = if (trips == 1) "1 trip" else "$trips trips"
    val totalText = if (totalTrips == 1) "1 trip" else "$totalTrips trips"
    val description = "${kilometres(meters)} and $tripsText in the last 30 days. ${kilometres(totalMeters)} and $totalText in all"
    W204Dial(316f, description, modifier, ring = 0.84f) {
        val outer = 158f * (RING_OUTER - 0.008f)
        for (index in 0..50) {
            val angle = SWEEP_START - 2 * SWEEP_START * index / 50f
            val major = index % 5 == 0
            tick(158f, 158f, outer, if (major) 18f else 8f, angle, if (major) 4.5f else 1.1f, ringInk)
            if (major) {
                val text = (scale * index / 50.0).roundToInt().toString()
                scaleLabel(text, 158f, 158f, 110f, angle, if (text.length > 4) 13f else 17f)
            }
        }
        idleMarks(158f, outer, 8f)
        unitLabel("km", 158f, 250f, 15f)
        ridgedNeedle(158f, 158f, needle.value, 143f, 7f, from = 84f)
        display(158f, 91f) {
            displayText("Last 30 days", 158f, 98f, 16f, DisplayDim)
            displayText(formatOneDecimal(km), 158f, 128f, 48f, maxWidth = 150f)
            displayText("km, $tripsText", 158f, 161f, 17f)
            displayRule(158f, 178f, 78f)
            displayText(kilometres(totalMeters), 158f, 192f, 17f)
            displayText("$totalText in all", 158f, 209f, 14f, DisplayDim)
        }
    }
}

private fun formatOneDecimal(value: Double) = String.format(Locale.ROOT, "%.1f", value)

@Composable
internal fun W204CompactSpeedometer(speedKmh: Double, tripMeters: Double, modifier: Modifier = Modifier, limitKmh: Int? = null) {
    val needle = rememberNeedle(w204SpeedAngle(speedKmh), w204SpeedAngle(0.0), full = w204SpeedAngle(260.0))
    val description = "Speedometer, ${speedKmh.roundToInt()} km/h. Trip ${kilometres(tripMeters)}" +
        limitKmh?.let { ". Speed limit $it km/h" }.orEmpty()
    W204Dial(212f, description, modifier, ring = 0.86f) {
        w204SpeedScale(106f, emptyList(), 40, 75f, 15f, 0.86f)
        if (limitKmh != null) limitMark(106f, 106f, 106f * (0.86f - WALL) - 0.5f, 8f, w204SpeedAngle(limitKmh.toDouble()))
        unitLabel("km/h", 106f, 168f, 12f)
        ridgedNeedle(106f, 106f, needle.value, 97f, 5f, from = 52f)
        display(106f, 58f) {
            displayText(speedKmh.roundToInt().toString(), 106f, 99f, 48f)
            displayRule(106f, 125f, 48f)
            displayText(kilometres(tripMeters), 106f, 136f, 15f)
        }
    }
}

private const val SMALL_RING = 0.89f

/** The ring of the small dials: [count] fine marks, every [majorEvery]th of them long. */
private fun InstrumentScope.smallRing(c: Float, count: Int, majorEvery: Int) {
    val outer = c * (RING_OUTER - 0.008f)
    val width = c * (RING_OUTER - SMALL_RING - 0.01f)
    for (index in 0 until count) {
        val major = index % majorEvery == 0
        tick(c, c, outer, if (major) width else width * 0.6f, index * 360f / count, c * if (major) 0.026f else 0.011f, ringInk)
    }
}

/** A mark on the floor of a small dial, next to its ring. */
private fun InstrumentScope.floorMark(c: Float, angle: Float, color: Color = ink) =
    tick(c, c, c * (SMALL_RING - WALL - 0.01f), c * 0.075f, angle, c * 0.035f, color)

/** Elevation on the left and GPS accuracy on the right, each with its own needle. */
@Composable
internal fun W204ElevationDial(elevationMeters: Double?, accuracyMeters: Double?, description: String, modifier: Modifier) {
    val base = floor((elevationMeters ?: 0.0) / 100.0) * 100.0
    val elevation = rememberNeedle(elevationMeters?.let { (-126.0 + (it - base) * 0.72).toFloat() } ?: -126f, -126f, full = -54f)
    val accuracy = rememberNeedle(accuracyMeters?.let { (54.0 + it.coerceIn(0.0, 50.0) * 1.44).toFloat() } ?: 126f, 126f, full = 54f)
    W204Dial(166f, description, modifier, SMALL_RING) {
        smallRing(83f, 60, 5)
        for (angle in listOf(-54f, -90f, 90f, 54f, -126f)) floorMark(83f, angle)
        floorMark(83f, 126f, WheelColors.RedZone)
        if (elevationMeters != null) {
            label((base + 100.0).toInt().toString(), 33f, 52f, 15f, align = 0f)
            label(base.toInt().toString(), 33f, 124f, 15f, align = 0f)
        }
        label("0", 133f, 52f, 15f, align = 1f)
        label("50", 133f, 124f, 15f, align = 1f)
        unitLabel("m", 66f, 137f, 13f)
        unitLabel("± m", 101f, 137f, 13f)
        ridgedNeedle(68f, 83f, elevation.value, 51f, 4f)
        ridgedNeedle(98f, 83f, accuracy.value, 51f, 4f)
        silverHub(68f, 83f, 9f)
        silverHub(98f, 83f, 9f)
    }
}

@Composable
internal fun W204ElapsedDial(elapsedSeconds: Long, description: String, modifier: Modifier) {
    W204Dial(166f, description, modifier, SMALL_RING) {
        smallRing(83f, 60, 5)
        for (index in 0 until 12) floorMark(83f, index * 30f)
        listOf("60", "15", "30", "45").forEachIndexed { index, text ->
            scaleLabel(text, 83f, 83f, 51f, index * 90f, 16f)
        }
        ridgedNeedle(83f, 83f, elapsedSeconds % 3600 / 10f, 62f, 5f)
        needle(83f, 83f, elapsedSeconds % 60 * 6f, 66f, 1.8f, 1f, WheelColors.Ink, tail = 14f)
        silverHub(83f, 83f, 11f)
    }
}

@Composable
internal fun W204TripSpeedDial(scale: Int, averageAngle: Float, amberAngle: Float, replaying: Boolean, description: String, modifier: Modifier) {
    val average = rememberNeedle(averageAngle, -120f)
    val amber = rememberNeedle(amberAngle, -120f)
    W204Dial(170f, description, modifier, SMALL_RING) {
        smallRing(85f, 48, 4)
        for (index in 0..4) {
            val angle = -120f + index * 60f
            floorMark(85f, angle)
            scaleLabel((scale * index / 4).toString(), 85f, 85f, 53f, angle, 15f)
        }
        unitLabel("km/h", 85f, 131f, 13f)
        if (!replaying) ridgedNeedle(85f, 85f, average.value, 66f, 4f, color = WheelColors.Ink)
        ridgedNeedle(85f, 85f, amber.value, 70f, 5f)
        silverHub(85f, 85f, 11f)
    }
}

@Composable
internal fun W204StartHourDial(tripsByHour: List<Int>, busiest: Int, description: String, modifier: Modifier) {
    val max = tripsByHour.max()
    W204Dial(200f, description, modifier, SMALL_RING) {
        smallRing(100f, 48, 2)
        for (hour in 0 until 24) {
            val angle = hour * 15f
            if (hour % 6 == 0) {
                floorMark(100f, angle)
                scaleLabel(hour.toString(), 100f, 100f, 66f, angle, 17f)
            }
            if (tripsByHour[hour] > 0) {
                val length = 6f + 32f * tripsByHour[hour] / max
                tick(100f, 100f, 16f + length, length, angle, 6f, if (hour == busiest) WheelColors.Accent else ChromeGrey)
            }
        }
        silverHub(100f, 100f, 14f)
    }
}

// Displays outside of dials

/** Glass of a dot matrix display set into the panel. */
private fun Modifier.displayGlass(): Modifier = this
    .drawBehind {
        val corner = CornerRadius(4.dp.toPx())
        val rim = 1.5.dp.toPx()
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF0A0B0C), Color(0xFF6A6F72))),
            Offset(-rim, -rim),
            Size(size.width + 2 * rim, size.height + 2 * rim),
            CornerRadius(5.5.dp.toPx()),
        )
        drawRoundRect(Color.Black, cornerRadius = corner)
        val edge = 1.dp.toPx()
        val glass = Size(size.width - 2 * edge, size.height - 2 * edge)
        drawRoundRect(Brush.verticalGradient(listOf(DisplayTop, DisplayBottom)), Offset(edge, edge), glass, CornerRadius(3.dp.toPx()))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent), endY = 8.dp.toPx()),
            Offset(edge, edge),
            glass,
            CornerRadius(3.dp.toPx()),
        )
    }

private fun displayStyle(size: Float) = TextStyle(
    fontFamily = DisplayFont,
    fontSize = size.sp,
    lineHeight = (size * 1.1f).sp,
    color = DisplayInk,
    fontFeatureSettings = "\"kern\" 0",
)

/** One value on a small display. */
@Composable
internal fun Readout(text: String, textSize: Float, description: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(1.5.dp)
            .displayGlass()
            .padding(horizontal = (textSize * 0.5f).dp, vertical = (textSize * 0.27f).dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Text(displayString(text), style = displayStyle(textSize), maxLines = 1, softWrap = false)
    }
}

/** The odometer of a vehicle, with what Wheel has logged below it. */
@Composable
internal fun OdometerReadout(km: Long, loggedMeters: Double, trips: String, modifier: Modifier = Modifier) {
    val logged = "${kilometres(loggedMeters)} logged"
    if (ClusterStyle.isW206) {
        W206Odometer(km, logged, trips, modifier)
        return
    }
    if (ClusterStyle.isW220) {
        W220Odometer(km, logged, trips, modifier)
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .displayGlass()
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp)
            .clearAndSetSemantics { contentDescription = "Odometer $km km. $logged, $trips" },
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(km.toString(), Modifier.alignByBaseline(), style = displayStyle(50f), maxLines = 1)
            Text("km", Modifier.alignByBaseline(), style = displayStyle(20f))
        }
        Box(Modifier.padding(top = 8.dp, bottom = 7.dp).fillMaxWidth().height(1.dp).background(DisplayLine))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(displayString(logged), style = displayStyle(16f), maxLines = 1)
            Text(trips, style = displayStyle(16f), maxLines = 1)
        }
    }
}

/** A black field on the live map that holds a lamp or a value. */
@Composable
internal fun MapField(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF070809))
            .drawWithContent {
                drawContent()
                drawRoundRect(WheelColors.Divider, cornerRadius = CornerRadius(4.dp.toPx()), style = Stroke(1.dp.toPx()))
            }
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
internal fun DisplayText(text: String, size: Float) = Text(text, style = displayStyle(size), maxLines = 1)

// Round controls

/** The knurled silver ring around a knob, with the black gap inside it. */
private fun DrawScope.drawKnobRing(radius: Float) {
    for (index in 1..4) {
        drawCircle(Color.Black.copy(alpha = 0.16f), radius + index.dp.toPx() * 0.6f, center + Offset(0f, (index * 1.8f).dp.toPx()))
    }
    drawCircle(Color.Black, radius)
    val outer = radius * 0.98f
    val inner = radius * 0.865f
    drawCircle(silverAround(center, outer), outer)
    val ridges = (radius / 1.dp.toPx() * 1.15f).roundToInt().coerceAtLeast(36)
    for (index in 0 until ridges) {
        rotate(index * 360f / ridges) {
            drawLine(
                Color(0xFF3A3E41),
                Offset(center.x, center.y - outer),
                Offset(center.x, center.y - inner),
                1.2.dp.toPx(),
            )
        }
    }
    drawCircle(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.6f))),
        outer,
        style = Stroke(1.dp.toPx()),
    )
    drawCircle(Color(0xFF08090A), inner)
    drawCircle(
        Brush.verticalGradient(listOf(Color(0xFF111314), Color(0xFF6A6F72))),
        inner,
        style = Stroke(1.dp.toPx()),
    )
}

/** The raised cap of a knob. Held in, it is dark and shaded by the edge around it, like a pressed key. */
private fun DrawScope.drawKnobCap(radius: Float, pressed: Boolean) {
    val top = center.y - radius
    val bottom = center.y + radius
    if (pressed) {
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF0B0C0D), Color(0xFF1C1F21)), top, bottom), radius)
        innerShadow(circlePath(radius), center, radius)
    } else {
        drawCircle(Color.Black, radius, center + Offset(0f, 2.dp.toPx()))
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF3D4145), Color(0xFF24272A), Color(0xFF181A1C)), top, bottom), radius)
        drawCircle(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.35f),
                0.4f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.6f),
                startY = top,
                endY = bottom,
            ),
            radius - 0.5.dp.toPx(),
            style = Stroke(1.dp.toPx()),
        )
    }
}

/** Face of a rotary knob with a dotted scale. The amber mark stands at [position], from 0 to 1. */
internal fun InstrumentScope.rotaryKnob(size: Float, text: String, textSize: Float, position: Float) {
    val c = size / 2f
    draw.drawKnobRing(c * 0.96f * unit)
    val dots = c * 0.72f
    for (index in 0..10) {
        draw.drawCircle(Color(0xFF8C9093), c * 0.03f * unit, polar(c, c, dots, -130f + index * 26f))
    }
    tick(c, c, c * 0.78f, c * 0.12f, -130f + 260f * position.coerceIn(0f, 1f), c * 0.11f, WheelColors.Accent)
    val cap = c * 0.57f
    for (blur in ShadowLayers) {
        val spread = with(draw) { blur.toPx() } / 2f
        draw.drawCircle(ShadowLayer, cap * unit + spread, draw.center + Offset(0f, with(draw) { 4.dp.toPx() }))
    }
    draw.drawKnobCap(cap * unit, pressed = false)
    val fitted = fitTextSize(text, textSize, cap * 1.7f, Lettering.Unit)
    label(text, c, c + fitted * 0.35f, fitted, lettering = Lettering.Unit)
}

/** The large round key in the middle of a [ControlBar]. The W206 bar has room for the [longLabel]. */
class KnobAction(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val description: String = label,
    val enabled: Boolean = true,
    val longLabel: String = label,
    val onClick: () -> Unit,
)

/** A key beside the knob of a [ControlBar]. [selected] is null for keys without a lamp. */
class SideAction(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean? = null,
    val enabled: Boolean = true,
    val description: String = label,
    val onClick: () -> Unit,
)

/**
 * A round knob between two keys that widen towards it, or three keys in one bar in the W206 design.
 * With [blanks], the W204 bar keeps its sides without a key in place of a missing one.
 */
@Composable
internal fun ControlBar(
    knob: KnobAction,
    modifier: Modifier = Modifier,
    left: SideAction? = null,
    right: SideAction? = null,
    knobSize: Dp = 108.dp,
    blanks: Boolean = false,
) {
    if (ClusterStyle.isW206) {
        GlassControlBar(knob, modifier, left, right)
        return
    }
    if (ClusterStyle.isW220) {
        FrameKeys(knob, modifier, left, right, height = if (knobSize > 100.dp) 62.dp else 48.dp)
        return
    }
    Box(modifier.fillMaxWidth().height(knobSize), contentAlignment = Alignment.Center) {
        if (blanks || (left != null && right != null)) {
            Row(Modifier.fillMaxWidth()) {
                SideKey(left, knobSize, isLeft = true)
                SideKey(right, knobSize, isLeft = false)
            }
        }
        Knob(knob, knobSize)
    }
}

/** Slope of the upper and lower edges of the side keys. */
private val SideKeySlope = 8.dp

private val LeftKeyShape = GenericShape { size, _ ->
    val slope = size.height * 0.11f
    moveTo(0f, slope)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height - slope)
    close()
}

private val RightKeyShape = GenericShape { size, _ ->
    val slope = size.height * 0.11f
    moveTo(0f, 0f)
    lineTo(size.width, slope)
    lineTo(size.width, size.height - slope)
    lineTo(0f, size.height)
    close()
}

@Composable
private fun RowScope.SideKey(action: SideAction?, knobSize: Dp, isLeft: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = if (isLeft) LeftKeyShape else RightKeyShape
    Column(
        modifier = Modifier
            .weight(1f)
            .height((knobSize * 0.64f + SideKeySlope).coerceAtLeast(76.dp))
            .drawWithContent {
                drawContent()
                val outline = shape.createOutline(size, layoutDirection, this)
                val path = (outline as Outline.Generic).path
                drawPath(path, ChromeLine, style = Stroke(1.8.dp.toPx()))
            }
            .clip(shape)
            .keyFace(KeyTone.Neutral, pressed || action?.selected == true)
            .then(
                if (action == null) {
                    Modifier
                } else {
                    Modifier
                        .clickable(interaction, ripple(), enabled = action.enabled, role = Role.Button, onClick = action.onClick)
                        .clearAndSetSemantics {
                            contentDescription = action.description
                            action.selected?.let { selected = it }
                        }
                },
            )
            .padding(start = if (isLeft) 0.dp else knobSize / 2, end = if (isLeft) knobSize / 2 else 0.dp)
            .dimmed(action?.enabled == false),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        if (action == null) return@Column
        action.selected?.let { KeyLamp(it) }
        Icon(action.icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(action.label, style = WheelType.Row, maxLines = 1)
    }
}

@Composable
private fun Knob(action: KnobAction, size: Dp) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .size(size)
            .drawBehind {
                drawKnobRing(this.size.minDimension / 2f)
                drawKnobCap(this.size.minDimension / 2f * 0.79f, pressed)
            }
            .clip(CircleShape)
            .clickable(interaction, ripple(), enabled = action.enabled, role = Role.Button, onClick = action.onClick)
            .semantics(mergeDescendants = true) { contentDescription = action.description },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.offset(y = if (pressed) 1.dp else 0.dp).dimmed(!action.enabled),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(size * 0.05f),
        ) {
            Icon(action.icon, contentDescription = null, Modifier.size(size * 0.21f), action.color)
            Text(action.label, Modifier.clearAndSetSemantics {}, style = WheelType.Section.copy(lineHeight = 20.sp), maxLines = 1)
        }
    }
}

/** A row of 16 blocks, lit up to [fraction]. */
@Composable
internal fun BlockBar(fraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.height(16.dp)) {
        val gap = 3.dp.toPx()
        val width = (size.width - 15 * gap) / 16
        // Any time at all lights the first block.
        val lit = if (fraction > 0f) (fraction * 16).roundToInt().coerceAtLeast(1) else 0
        val edge = 1.dp.toPx()
        for (index in 0 until 16) {
            val x = index * (width + gap)
            val on = index < lit
            drawRect(if (on) WheelColors.Accent else Color(0xFF2B2E31), Offset(x, 0f), Size(width, size.height))
            drawRect(
                if (on) Color.White.copy(alpha = 0.45f) else Color.Black,
                Offset(x, 0f),
                Size(width, edge),
            )
            drawRect(
                if (on) Color.Black.copy(alpha = 0.35f) else Color(0xFF45494C),
                Offset(x, size.height - edge),
                Size(width, edge),
            )
        }
    }
}
