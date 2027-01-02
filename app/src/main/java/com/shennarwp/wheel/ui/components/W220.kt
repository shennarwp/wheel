package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.R
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.Arimo
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Parts that only the W220 design has: dials of lit segments under a hood, screens in a black frame, raised keys and wood.

private val DisplayInk = Color(0xFFFFF6DF)
private val DisplayAmber = Color(0xFFFFC06A)
private val NeedleCream = Color(0xFFEDE6DA)
private val AmberMatrix = Color(0xFFFF9B21)

/** Text and lines on a screen, which are cooler than those on the panel. */
internal object ScreenColors {
    val Ink = Color(0xFFEEF3F7)
    val Muted = Color(0xFFA9BCC8)
    val Divider = Color(0xFF4B5254)
    val Grid = Color(0xFF4F5759)
    val Blue = Color(0xFF7CC0EE)
    val Gold = Color(0xFFDDA84A)
    val Unlit = Color(0xFF454C4E)
    val Row = Color(0xFF2E3333)
    val Month = Color(0xFF24502D)
}

/** The bar behind the chosen row of a menu, and behind the replay. */
internal val ScreenBar = Brush.verticalGradient(listOf(Color(0xFF3A7D99), Color(0xFF25566C)))

// Dials

/** Width of the drawings in design units. */
private const val HOOD_WIDTH = 390f

/**
 * One or more dials below an instrument hood as wide as the space it is given. [units] is the height that they need,
 * in design units. The hood fills the space, and the dials are as large as fits.
 */
@Composable
private fun HoodPanel(
    units: Float,
    description: String,
    modifier: Modifier,
    face: Still,
    rounded: Boolean = isLandscape(),
    onDraw: InstrumentScope.() -> Unit,
) {
    fun DrawScope.unit() = minOf(size.width / HOOD_WIDTH, size.height / units)
    InstrumentCanvas(
        description,
        modifier,
        { unit() },
        Lettering.Text,
        origin = { unit ->
            // Free-standing hoods can be higher than their dial, which then stands a little lower.
            val spare = if (rounded) size.height - units * unit else 0f
            Offset((size.width - HOOD_WIDTH * unit) / 2f, spare * 0.4f)
        },
        face = face,
        frameKeys = listOf(rounded),
        frame = { drawHood(unit(), rounded) },
        onDraw = onDraw,
    )
}

/** The shape of a hood with proportions for one upright page, over the available space. Free-standing ones have a round foot. */
private fun DrawScope.hoodPath(unit: Float, top: Float, shoulder: Float, overhang: Float, foot: Float) = Path().apply {
    val middle = size.width / 2f
    val side = -overhang * unit
    val right = size.width - side
    val reach = middle - side
    moveTo(side, size.height - foot)
    lineTo(side, shoulder * unit)
    cubicTo(side + reach * 0.32f, (top + (shoulder - top) * 0.2f) * unit, side + reach * 0.67f, top * unit, middle, top * unit)
    cubicTo(right - reach * 0.67f, top * unit, right - reach * 0.32f, (top + (shoulder - top) * 0.2f) * unit, right, shoulder * unit)
    lineTo(right, size.height - foot)
    if (foot > 0f) quadraticTo(right, size.height, right - foot, size.height) else lineTo(right, size.height)
    lineTo(side + foot, size.height)
    if (foot > 0f) quadraticTo(side, size.height, side, size.height - foot)
    close()
}

private fun DrawScope.drawHood(unit: Float, rounded: Boolean) {
    val foot = if (rounded) 12.dp.toPx() else 0f
    val overhang = if (rounded) 0f else 4f
    val inset = if (rounded) -3f else 0f
    val outer = hoodPath(unit, 6f, 78f, overhang, foot)
    val inner = hoodPath(unit, 26f, 96f, inset, foot)
    clipRect(-size.width, -size.height, size.width * 2f, if (rounded) size.height * 2f else size.height) {
        if (!ClusterStyle.isSimple) for (index in 1..5) {
            translate(top = -3f * unit) {
                drawPath(outer, Color.Black.copy(alpha = 0.15f), style = Stroke(index * 5f * unit, join = StrokeJoin.Round))
            }
        }
    }
    drawPath(
        outer,
        Brush.verticalGradient(
            0f to Color(0xFF6A6C6E),
            0.035f to Color(0xFF3A3B3D),
            0.12f to Color(0xFF232425),
            0.3f to Color(0xFF19191A),
            startY = 6f * unit,
            endY = minOf(size.height, 420f * unit),
        ),
    )
    drawPath(
        inner,
        Brush.radialGradient(
            listOf(Color(0xFF1D1C1F), Color(0xFF060607)),
            Offset(size.width / 2f, size.height * 0.45f),
            maxOf(size.width, size.height) * 0.58f,
        ),
    )
    clipPath(inner) {
        for (index in 1..6) drawPath(inner, Color.Black.copy(alpha = 0.26f), style = Stroke(index * 8f * unit, join = StrokeJoin.Round))
    }
    drawPath(inner, Color.Black, style = Stroke(3f * unit))
    drawPath(hoodPath(unit, 23.5f, 93.5f, inset + if (rounded) 1.5f else 0f, foot), Color(0xFF55575A).copy(alpha = 0.55f), style = Stroke(unit))
}

/** How the segments of a scale are lit. */
private class SegmentLight(val face: Color, val glow: Color, val shade: Color)

private val Violet = SegmentLight(Color(0xFFE8DEF7), Color(0xFFB9A8FF), Color(0xFF3B2F66))
private val Cream = SegmentLight(Color(0xFFFBF0D9), Color(0xFFFFDFA6), Color(0xFF5B4218))
private val YellowLight = SegmentLight(Color(0xFFFFC21A), Color(0xFFFFC21A), Color(0xFF5B4218))
private val RedLight = SegmentLight(Color(0xFFFF4A3A), Color(0xFFFF4A3A), Color(0xFF5B1810))

/**
 * A dial of lit segments between two angles. [radius] is the middle of the segments and [width] their width. On the
 * large ones the needle lies over the hub: [needleHalf] is half its width, and it starts [needleStart] from the centre.
 */
private class SegmentDial(
    val cx: Float,
    val cy: Float,
    val radius: Float,
    val width: Float,
    val hub: Float,
    val from: Float = -104f,
    val to: Float = 104f,
    val needleStart: Float = 0f,
    val needleHalf: Float = 0f,
) {
    fun angle(fraction: Double): Float = from + (to - from) * fraction.coerceIn(0.0, 1.0).toFloat()
}

private fun InstrumentScope.arc(dial: SegmentDial, radius: Float, from: Float, to: Float, color: Color, width: Float) = draw.drawArc(
    color,
    startAngle = from - 90f,
    sweepAngle = to - from,
    useCenter = false,
    topLeft = Offset((dial.cx - radius) * unit, (dial.cy - radius) * unit),
    size = Size(radius * 2 * unit, radius * 2 * unit),
    style = Stroke(width * unit),
)

/** The floor of a dial with its lit scale of [count] segments. [light] gives the colour of each of them. */
private fun InstrumentScope.segmentFace(dial: SegmentDial, count: Int, light: (Int) -> SegmentLight = { Violet }) = with(dial) {
    val center = Offset(cx * unit, cy * unit)
    val rim = radius + width + 1.5f
    // The floor fades into the panel below the scale.
    val layer = Rect(center, (rim + 2f) * unit)
    draw.drawContext.canvas.saveLayer(layer, Paint())
    draw.drawCircle(
        Brush.radialGradient(
            0.55f to Color.Black,
            0.84f to Color(0xFF151518),
            0.955f to Color(0xFF26262B),
            1f to Color(0xFF0C0C0E),
            center = center,
            radius = rim * unit,
        ),
        rim * unit,
        center,
    )
    draw.drawCircle(
        Brush.verticalGradient(
            0f to Color(0xFF77787C),
            0.3f to Color(0xFF3A3B3E),
            0.7f to Color(0xFF1A1A1C),
            startY = center.y - rim * unit,
            endY = center.y + rim * unit,
        ),
        rim * unit,
        center,
        style = Stroke(1.6f * unit),
    )
    draw.drawRect(
        Brush.verticalGradient(
            listOf(Color.White, Color.Transparent),
            startY = center.y + radius * 0.12f * unit,
            endY = center.y + radius * 0.55f * unit,
        ),
        layer.topLeft,
        layer.size,
        blendMode = BlendMode.DstIn,
    )
    draw.drawContext.canvas.restore()

    val step = (to - from) / count
    // Neighbours with the same colour are one arc, so that their glow does not add up where they meet.
    var first = 0
    while (first < count) {
        val shown = light(first)
        var last = first
        while (last + 1 < count && light(last + 1) === shown) last++
        val start = from + first * step
        val end = from + (last + 1) * step
        if (!ClusterStyle.isSimple) for (index in 1..5) arc(dial, radius, start, end, shown.glow.copy(alpha = 0.1f), width + index * 3.2f)
        arc(dial, radius, start, end, shown.face, width)
        arc(dial, radius + width * 0.27f, start, end, Color.White.copy(alpha = 0.75f), width * 0.22f)
        arc(dial, radius - width * 0.4f, start, end, shown.shade.copy(alpha = 0.45f), width * 0.2f)
        first = last + 1
    }
    val gap = Math.toDegrees(1.9 / radius).toFloat()
    for (index in 1 until count) arc(dial, radius, from + index * step - gap / 2f, from + index * step + gap / 2f, Color(0xFF0C0C0E), width + 1f)
}

private val NumberGlow = Color(0xFFFBF0D9).copy(alpha = 0.55f)

/** A number outside the scale. Its nearest edge is at the same distance from the scale all around. */
private fun InstrumentScope.rimNumber(dial: SegmentDial, text: String, angle: Float, size: Float) {
    val radians = Math.toRadians(angle.toDouble())
    val reach = dial.radius + dial.width / 2f + 7f +
        abs(sin(radians)).toFloat() * textWidth(text, size) / 2f + abs(cos(radians)).toFloat() * size * 0.35f
    val center = polar(dial.cx, dial.cy, reach, angle) / unit
    label(text, center.x, center.y + size * 0.35f, size, weight = FontWeight.Medium, glow = Shadow(NumberGlow, blurRadius = 7f * unit))
}

/** Small amber blocks inside the scale at the speed thresholds. */
private fun InstrumentScope.thresholdBlocks(dial: SegmentDial, thresholdsKmh: List<Double>) =
    thresholdsKmh.filter { it in 0.0..MAX_KMH }.forEach {
        tick(dial.cx, dial.cy, dial.radius - dial.width / 2f - 3f, 6f, dial.angle(it / MAX_KMH), 6f, WheelColors.Accent)
    }

private const val MAX_KMH = 260.0

/** The tapered needle of a small dial, between the hub and the scale, with one side in the shade. */
private fun InstrumentScope.segmentNeedle(dial: SegmentDial, angle: Float, cream: Boolean = false) = with(dial) {
    val pivot = Offset(cx * unit, cy * unit)
    val color = if (cream) NeedleCream else WheelColors.Accent
    val base = hub * 0.88f
    val tip = radius + width * 0.35f
    val half = (if (radius > 70f) 0.036f * radius else 3.5f) * if (cream) 0.8f else 1f
    fun shape(spread: Float, left: Float = -1f) = Path().apply {
        val bottom = pivot.y - base * unit
        val top = pivot.y - tip * unit - spread
        moveTo(pivot.x + left * (half * unit + spread), bottom)
        lineTo(pivot.x + left * (half * 0.4f * unit + spread), top)
        lineTo(pivot.x + half * 0.4f * unit + spread, top)
        lineTo(pivot.x + half * unit + spread, bottom)
        close()
    }
    draw.translate(1.5f * unit, radius * 0.04f * unit) {
        rotate(angle, pivot) { for (blur in ShadowLayers) drawPath(shape(blur.toPx() / 2f), Color.Black.copy(alpha = 0.3f)) }
    }
    draw.rotate(angle, pivot) {
        if (!cream && !ClusterStyle.isSimple) for (index in 1..4) drawPath(shape(index * 1.6f * unit), Color(0xFFFF8A1A).copy(alpha = 0.12f))
        drawPath(shape(0f), color)
        drawPath(shape(0f, left = 0f), (if (cream) Color(0xFFA79F90) else Color(0xFFB85A00)).copy(alpha = 0.6f))
        val ridge = pivot.x - half * 0.25f * unit
        drawLine(
            if (cream) Color.White else Color(0xFFFFC98A),
            Offset(ridge, pivot.y - base * unit),
            Offset(ridge, pivot.y - tip * unit),
            half * 0.33f * unit,
        )
    }
}

/** The needle of a large dial. It lies over the hub and comes out of a black foot. */
private fun InstrumentScope.raisedNeedle(dial: SegmentDial, angle: Float, cream: Boolean = false) = with(dial) {
    val pivot = Offset(cx * unit, cy * unit)
    val half = needleHalf * unit
    val bottom = pivot.y - needleStart * unit
    val top = pivot.y - (radius + width * 0.35f) * unit
    fun shape(spread: Float = 0f, lowerLeft: Float = -1f, upperLeft: Float = -0.6f) = Path().apply {
        moveTo(pivot.x + lowerLeft * half - spread, bottom)
        lineTo(pivot.x + upperLeft * half - spread, top - spread)
        lineTo(pivot.x + 0.6f * half + spread, top - spread)
        lineTo(pivot.x + half + spread, bottom)
        close()
    }
    val footTop = bottom - 0.7f * half
    fun DrawScope.foot(color: Color, spread: Float = 0f) = drawRoundRect(
        color,
        Offset(pivot.x - 1.6f * half - spread, footTop - spread),
        Size(3.2f * half + 2 * spread, 2.6f * half + 2 * spread),
        CornerRadius(0.28f * half + spread),
    )
    draw.translate(1.5f * unit, radius * 0.045f * unit) {
        rotate(angle, pivot) {
            for (blur in ShadowLayers) {
                drawPath(shape(blur.toPx() / 2f), Color.Black.copy(alpha = 0.3f))
                foot(Color.Black.copy(alpha = 0.3f), blur.toPx() / 2f)
            }
        }
    }
    draw.rotate(angle, pivot) {
        if (!cream && !ClusterStyle.isSimple) for (index in 1..4) drawPath(shape(index * 1.6f * unit), Color(0xFFFF8A1A).copy(alpha = 0.12f))
        drawPath(shape(), if (cream) NeedleCream else Color(0xFFFFA21C))
        drawPath(shape(lowerLeft = 0.33f, upperLeft = 0.2f), (if (cream) Color(0xFFA79F90) else Color(0xFFD97800)).copy(alpha = 0.7f))
        drawLine(
            if (cream) Color.White else Color(0xFFFFD27A),
            Offset(pivot.x - 0.4f * half, bottom),
            Offset(pivot.x - 0.2f * half, top),
            0.4f * half,
        )
        foot(Color(0xFF0A0A0B))
        val edge = footTop + 0.6f * unit
        drawLine(Color(0xFF5A5C60), Offset(pivot.x - 1.4f * half, edge), Offset(pivot.x + 1.4f * half, edge), 0.9f * unit)
    }
}

/** The dark round cover over the middle of a dial, lit from above. */
private fun InstrumentScope.segmentHub(dial: SegmentDial) = with(dial) {
    val center = Offset(cx * unit, cy * unit)
    val drop = hub * 0.1f
    if (!ClusterStyle.isSimple) for (index in 1..5) {
        draw.drawCircle(Color.Black.copy(alpha = 0.28f), (hub + index * (1f + hub * 0.018f)) * unit, center + Offset(0f, drop * unit))
    }
    val top = center.y - hub * unit
    val bottom = center.y + hub * unit
    draw.drawCircle(
        Brush.verticalGradient(
            0f to Color(0xFF85888B),
            0.22f to Color(0xFF3E4042),
            0.6f to Color(0xFF17181A),
            1f to Color(0xFF2E3032),
            startY = top,
            endY = bottom,
        ),
        hub * unit,
        center,
    )
    val face = (hub - if (hub > 40f) hub * 0.055f else 2f) * unit
    draw.drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF34373A),
            0.55f to Color(0xFF1B1D1F),
            1f to Color(0xFF08090A),
            center = Offset(center.x, bottom),
            radius = hub * 2.1f * unit,
        ),
        face,
        center,
    )
    draw.drawCircle(Color.Black.copy(alpha = 0.7f), face, center, style = Stroke(unit))
}

/** A backlit dot matrix display with a black frame. */
private fun InstrumentScope.matrixDisplay(x: Float, y: Float, width: Float, height: Float, content: InstrumentScope.() -> Unit) {
    draw.translate(x * unit, y * unit) { drawMatrix(Size(width * unit, height * unit), unit) }
    content()
}

private fun DrawScope.drawMatrix(area: Size, unit: Float) {
    val frame = 2f * unit
    drawRoundRect(Color(0xFF040405), size = area, cornerRadius = CornerRadius(3.5f * unit))
    drawLine(
        Color(0xFF6A6C70).copy(alpha = 0.35f),
        Offset(frame, area.height + unit / 2f),
        Offset(area.width - frame, area.height + unit / 2f),
        unit,
    )
    val glass = Size(area.width - 2 * frame, area.height - 2 * frame)
    val corner = CornerRadius(2f * unit)
    drawRoundRect(
        Brush.linearGradient(
            listOf(Color(0xFF666E92), Color(0xFF434966)),
            Offset(frame, frame),
            Offset(frame + glass.width * 0.6f, frame + glass.height),
        ),
        Offset(frame, frame),
        glass,
        corner,
    )
    val shade = 9f * unit
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent), startY = frame, endY = frame + shade),
        Offset(frame, frame),
        glass,
        corner,
    )
}

private fun matrixGlow(color: Color, blur: Float) = Shadow(color.copy(alpha = 0.6f), blurRadius = blur)

private fun InstrumentScope.matrixText(
    text: String,
    x: Float,
    baseline: Float,
    size: Float,
    align: Float = 0.5f,
    color: Color = DisplayInk,
    maxWidth: Float = Float.MAX_VALUE,
) {
    val fitted = fitTextSize(text, size, maxWidth, Lettering.Display)
    label(
        text,
        x,
        baseline,
        fitted,
        color = color,
        align = align,
        lettering = Lettering.Display,
        glow = matrixGlow(color, 4f * unit),
    )
}

private fun InstrumentScope.matrixRule(from: Float, to: Float, y: Float) =
    draw.drawLine(DisplayInk.copy(alpha = 0.6f), Offset(from * unit, y * unit), Offset(to * unit, y * unit), unit)

/** A small display with its name below it. */
private fun InstrumentScope.readout(x: Float, y: Float, width: Float, text: String, caption: String) {
    matrixDisplay(x, y, width, 32f) { matrixText(text, x + width / 2f, y + 23f, 19f, maxWidth = width - 12f) }
    label(caption, x + width / 2f, y + 48f, 14f, color = WheelColors.Muted)
}

private fun InstrumentScope.unitWord(text: String, x: Float, baseline: Float, size: Float = 15f) =
    label(text, x, baseline, size, weight = FontWeight.Medium)

private fun oneDecimal(value: Double) = String.format(Locale.ROOT, "%.1f", value)

/** The dial of the home page. */
@Composable
internal fun W220DistanceDial(meters: Double, trips: Int, totalMeters: Double, totalTrips: Int, modifier: Modifier) {
    val km = meters / 1_000.0
    val scale = roundScale(km)
    val dial = remember { SegmentDial(195f, 200f, 122f, 7f, 87.8f, needleStart = 54.9f, needleHalf = 3.6f) }
    val needle = rememberNeedle(dial.angle(km / scale), dial.from)
    fun tripsText(count: Int) = if (count == 1) "1 trip" else "$count trips"
    val total = oneDecimal(totalMeters / 1_000.0)
    val description = "${oneDecimal(km)} km and ${tripsText(trips)} in the last 30 days. $total km and ${tripsText(totalTrips)} in all"
    val face = Still(scale) {
        segmentFace(dial, 20)
        for (index in 0..5) rimNumber(dial, (scale * index / 5.0).roundToInt().toString(), dial.angle(index / 5.0), 20f)
    }
    HoodPanel(330f, description, modifier, face) {
        still(meters, trips, total, totalTrips) {
            segmentHub(dial)
            unitWord("Last 30 days", 195f, 150f)
            matrixDisplay(125f, 162f, 140f, 82f) {
                matrixText(oneDecimal(km), 195f, 197f, 30f, maxWidth = 128f)
                matrixText("km", 195f, 214f, 15f)
                matrixText(tripsText(trips), 195f, 234f, 17f, maxWidth = 128f)
            }
            readout(12f, 260f, 116f, "$total km", "All time")
            readout(262f, 260f, 116f, tripsText(totalTrips), "All time")
        }
        raisedNeedle(dial, needle.value)
    }
}

private fun InstrumentScope.speedScale(dial: SegmentDial, thresholdsKmh: List<Double>, segments: Int, step: Int, size: Float) {
    segmentFace(dial, segments)
    for (kmh in 0..MAX_KMH.toInt() step step) rimNumber(dial, kmh.toString(), dial.angle(kmh / MAX_KMH), size)
    thresholdBlocks(dial, thresholdsKmh)
}

/** What the recording page shows on its dials. */
internal class DriveFigures(
    val speedKmh: Double,
    val tripMeters: Double,
    val odometerKm: Double?,
    val thresholdsKmh: List<Double>,
    val limitKmh: Int?,
    val accuracyMeters: Double?,
    val elapsedSeconds: Long,
    val elapsedText: String,
    val note: String?,
) {
    val description: String
        get() = listOfNotNull(
            "Speedometer, ${speedKmh.roundToInt()} km/h",
            limitKmh?.let { "Speed limit $it km/h" },
            odometerKm?.let { "Odometer ${it.toLong()} km" },
            "Trip ${oneDecimal(tripMeters / 1_000.0)} km",
        ).joinToString(". ")

    val gaugesDescription: String
        get() = listOfNotNull(
            accuracyMeters?.let { "GPS accuracy ${it.roundToInt()} m" } ?: "No GPS signal",
            "Elapsed time ${elapsedSeconds / 60} minutes ${elapsedSeconds % 60} seconds",
            note,
        ).joinToString(". ")

    /** What the still parts of the dials show, see [Still]. */
    val faceKeys: Array<Any?> get() = arrayOf(thresholdsKmh, limitKmh)
    val displayKeys: Array<Any?> get() = arrayOf(speedKmh.roundToInt(), oneDecimal(tripMeters / 1_000.0), odometerKm?.toLong())
    val gaugeKeys: Array<Any?> get() = arrayOf(accuracyMeters?.roundToInt(), elapsedText, note)
}

private val DriveDial = SegmentDial(195f, 262f, 142f, 8f, 104.4f, needleStart = 63.9f, needleHalf = 4f)

/** The height of the speedometer below its hood in design units, without the gauges. */
internal const val SPEEDOMETER_UNITS = 386f

/** The space that the two gauges need below the speedometer. */
private const val GAUGE_UNITS = 250f

@Composable
private fun rememberSpeedNeedle(dial: SegmentDial, speedKmh: Double) =
    rememberNeedle(dial.angle(speedKmh / MAX_KMH), dial.from, full = dial.to)

private fun InstrumentScope.speedometerFace(figures: DriveFigures) {
    speedScale(DriveDial, figures.thresholdsKmh, 26, 20, 21f)
    if (figures.limitKmh != null) limitMark(DriveDial.cx, DriveDial.cy, 136f, 13f, DriveDial.angle(figures.limitKmh / MAX_KMH))
}

private fun InstrumentScope.speedometerDisplay(figures: DriveFigures) {
    segmentHub(DriveDial)
    unitWord("km/h", 195f, 192f)
    matrixDisplay(115f, 202f, 160f, 118f) {
        matrixText(figures.speedKmh.roundToInt().toString(), 195f, 264f, 66f)
        matrixRule(127f, 263f, 276f)
        matrixText("Trip", 126f, 293f, 15f, align = 0f)
        matrixText("${oneDecimal(figures.tripMeters / 1_000.0)} km", 264f, 293f, 16f, align = 1f)
        if (figures.odometerKm != null) {
            matrixText("Total", 126f, 311f, 15f, align = 0f)
            matrixText("${figures.odometerKm.toLong()} km", 264f, 311f, 16f, align = 1f)
        }
    }
}

private class GaugeNeedles(val accuracy: Float, val elapsed: Float)

@Composable
private fun rememberGaugeNeedles(figures: DriveFigures): GaugeNeedles {
    val accuracy = rememberNeedle(-112f + 170f * ((figures.accuracyMeters ?: 30.0) / 30.0).coerceIn(0.0, 1.0).toFloat(), 58f, full = -112f)
    val elapsed = rememberNeedle(-58f + 170f * (figures.elapsedSeconds % 3600) / 3600f, -58f, full = 112f)
    return GaugeNeedles(accuracy.value, elapsed.value)
}

/** GPS accuracy and elapsed time side by side. [top] is where their space starts. */
private class Gauges(private val top: Float) {
    private val gps = SegmentDial(104f, top + 104f, 62f, 7f, 22.3f, from = -112f, to = 58f)
    private val time = SegmentDial(286f, top + 104f, 62f, 7f, 22.3f, from = -58f, to = 112f)

    fun face(scope: InstrumentScope) = with(scope) {
        segmentFace(gps, 6) { if (it < 4) Cream else if (it == 4) YellowLight else RedLight }
        for (meters in 0..30 step 10) rimNumber(gps, meters.toString(), gps.angle(meters / 30.0), 17f)
        segmentFace(time, 6) { Cream }
        for (minutes in 0..60 step 15) rimNumber(time, minutes.toString(), time.angle(minutes / 60.0), 17f)
    }

    fun needles(scope: InstrumentScope, needles: GaugeNeedles) = with(scope) {
        segmentNeedle(gps, needles.accuracy)
        segmentNeedle(time, needles.elapsed)
    }

    fun displays(scope: InstrumentScope, figures: DriveFigures) = with(scope) {
        segmentHub(gps)
        segmentHub(time)
        readout(20f, top + 154f, 134f, figures.accuracyMeters?.let { "± ${it.roundToInt()} m" } ?: "No signal", "GPS accuracy, m")
        readout(236f, top + 154f, 134f, figures.elapsedText, "Elapsed, min")
        figures.note?.let { label(it, 195f, top + 232f, 14f, color = WheelColors.Muted) }
    }
}

/** The whole instrument panel of the recording page held upright. */
@Composable
internal fun W220DrivePanel(figures: DriveFigures, modifier: Modifier) {
    val speed = rememberSpeedNeedle(DriveDial, figures.speedKmh)
    val needles = rememberGaugeNeedles(figures)
    // The gauges stand in the middle of the space that is left, a little higher on tall screens.
    fun InstrumentScope.gauges() =
        Gauges(SPEEDOMETER_UNITS + (draw.size.height / unit - SPEEDOMETER_UNITS - GAUGE_UNITS).coerceAtLeast(0f) * 0.4f)
    val face = Still(*figures.faceKeys) {
        speedometerFace(figures)
        gauges().face(this)
    }
    HoodPanel(SPEEDOMETER_UNITS + GAUGE_UNITS, "${figures.description}. ${figures.gaugesDescription}", modifier, face) {
        gauges().needles(this, needles)
        still(*figures.displayKeys) { speedometerDisplay(figures) }
        still(*figures.gaugeKeys) { gauges().displays(this, figures) }
        raisedNeedle(DriveDial, speed.value)
    }
}

/** The speedometer alone under its hood. On a map, the hood [isRounded] at its foot. */
@Composable
internal fun W220Speedometer(figures: DriveFigures, modifier: Modifier, isRounded: Boolean = isLandscape()) {
    val speed = rememberSpeedNeedle(DriveDial, figures.speedKmh)
    HoodPanel(SPEEDOMETER_UNITS, figures.description, modifier, Still(*figures.faceKeys) { speedometerFace(figures) }, isRounded) {
        still(*figures.displayKeys) { speedometerDisplay(figures) }
        raisedNeedle(DriveDial, speed.value)
    }
}

/** The two gauges on a black panel of their own. */
@Composable
internal fun W220Gauges(figures: DriveFigures, modifier: Modifier) {
    val needles = rememberGaugeNeedles(figures)
    val units = if (figures.note == null) 208f else 236f
    val gauges = remember { Gauges(0f) }
    InstrumentCanvas(
        figures.gaugesDescription,
        modifier.blackPanel(),
        { minOf(size.width / HOOD_WIDTH, size.height / units) },
        Lettering.Text,
        origin = { unit -> Offset((size.width - HOOD_WIDTH * unit) / 2f, (size.height - units * unit) / 2f) },
        face = Still { gauges.face(this) },
    ) {
        gauges.needles(this, needles)
        still(*figures.gaugeKeys) { gauges.displays(this, figures) }
    }
}

private val CompactDial = SegmentDial(195f, 138f, 78f, 6f, 59.3f, needleStart = 35.1f, needleHalf = 2.8f)

/** The low speedometer under the live map. */
@Composable
internal fun W220CompactSpeedometer(figures: DriveFigures, modifier: Modifier) {
    val needle = rememberSpeedNeedle(CompactDial, figures.speedKmh)
    val face = Still(*figures.faceKeys) {
        speedScale(CompactDial, figures.thresholdsKmh, 13, 40, 15f)
        if (figures.limitKmh != null) limitMark(CompactDial.cx, CompactDial.cy, 73f, 9f, CompactDial.angle(figures.limitKmh / MAX_KMH))
    }
    val speed = figures.speedKmh.roundToInt().toString()
    HoodPanel(COMPACT_UNITS, figures.description, modifier, face) {
        still(speed) {
            segmentHub(CompactDial)
            matrixDisplay(151f, 100f, 88f, 58f) { matrixText(speed, 195f, 144f, 40f, maxWidth = 80f) }
            unitWord("km/h", 195f, 175f, 14f)
        }
        raisedNeedle(CompactDial, needle.value)
    }
}

@Composable
internal fun W220PeriodSpeedometer(
    averageKmh: Double,
    maximumKmh: Double,
    totalMeters: Double,
    trips: Int,
    thresholdsKmh: List<Double>,
    description: String,
    modifier: Modifier,
) {
    val dial = remember { SegmentDial(195f, 196f, 134f, 8f, 96.5f, needleStart = 74.4f, needleHalf = 3.6f) }
    val average = rememberNeedle(dial.angle(averageKmh / MAX_KMH), dial.from)
    val maximum = rememberNeedle(dial.angle(maximumKmh / MAX_KMH), dial.from)
    val face = Still(thresholdsKmh) { speedScale(dial, thresholdsKmh, 26, 20, 19f) }
    HoodPanel(326f, description, modifier.aspectRatio(HOOD_WIDTH / 326f), face) {
        still(averageKmh, maximumKmh, totalMeters, trips) {
            segmentHub(dial)
            unitWord("km/h", 195f, 134f)
            matrixDisplay(117f, 144f, 156f, 106f) {
                matrixText(averageKmh.roundToInt().toString(), 157f, 196f, 36f)
                matrixText(maximumKmh.roundToInt().toString(), 233f, 196f, 36f, color = DisplayAmber)
                matrixText("average", 157f, 215f, 14f)
                matrixText("maximum", 233f, 215f, 14f, color = DisplayAmber)
                matrixText(if (trips == 1) "1 trip" else "$trips trips", 195f, 238f, 16f)
            }
            readout(12f, 260f, 116f, "${oneDecimal(totalMeters / 1_000.0)} km", "Distance")
            readout(262f, 260f, 116f, trips.toString(), "Trips")
        }
        raisedNeedle(dial, maximum.value)
        raisedNeedle(dial, average.value, cream = true)
    }
}

private val RoundDial = SegmentDial(107f, 112f, 66f, 6f, 50f, needleStart = 30f, needleHalf = 2.8f)

/** The compact speedometer without its hood, on a black disc that stands on a map. */
@Composable
internal fun W220RoundSpeedometer(speedKmh: Double, modifier: Modifier) {
    val needle = rememberSpeedNeedle(RoundDial, speedKmh)
    val speed = speedKmh.roundToInt().toString()
    val face = Still {
        val center = Offset(107f * unit, 107f * unit)
        draw.drawCircle(Color(0xFF080808), 106f * unit, center)
        draw.drawCircle(Color(0xFF414345), 105.5f * unit, center, style = Stroke(unit))
        speedScale(RoundDial, emptyList(), 13, 40, 14f)
    }
    Instrument(214f, "Speedometer, $speed km/h", modifier, face = face) {
        still(speed) {
            segmentHub(RoundDial)
            matrixDisplay(70f, 82f, 74f, 46f) { matrixText(speed, 107f, 117f, 33f, maxWidth = 66f) }
            unitWord("km/h", 107f, 145f, 13f)
        }
        raisedNeedle(RoundDial, needle.value)
    }
}

/** Average speed in cream and maximum speed in amber. It lies on a black panel, beside the figures. */
@Composable
internal fun W220TripSpeedDial(
    scale: Int,
    averageKmh: Double,
    maximumKmh: Double,
    replayKmh: Double?,
    description: String,
    modifier: Modifier,
) {
    val dial = remember { SegmentDial(84f, 86f, 54f, 7f, 20.5f, from = -112f, to = 112f) }
    val average = rememberNeedle(dial.angle(averageKmh / scale), dial.from)
    val amber = rememberNeedle(dial.angle((replayKmh ?: maximumKmh) / scale), dial.from)
    val face = Still(scale) {
        segmentFace(dial, 8)
        for (index in 0..4) rimNumber(dial, (scale * index / 4).toString(), dial.angle(index / 4.0), 16f)
    }
    Instrument(168f, description, modifier, aspectRatio = 168f / 144f, face = face) {
        if (replayKmh == null) segmentNeedle(dial, average.value, cream = true)
        segmentNeedle(dial, amber.value)
        still {
            segmentHub(dial)
            unitWord("km/h", 84f, 134f, 14f)
        }
    }
}

/** Trips by start hour as bars on a screen. */
@Composable
internal fun W220StartHours(tripsByHour: List<Int>, busiest: Int, description: String, modifier: Modifier) {
    val max = tripsByHour.max()
    val stretch = chartStretch() / 2
    Chart(100f + stretch, description, modifier, units = 330f) {
        val gap = width / 24
        val bottom = 76f + stretch
        tripsByHour.forEachIndexed { hour, count ->
            val left = 2f + hour * gap
            val height = if (count == 0) 2f else ((68.4f + stretch) * count / max).coerceAtLeast(4f)
            val color = if (count == 0) Color(0xFF59636A) else if (hour == busiest) ScreenColors.Gold else ScreenColors.Blue
            draw.drawRect(color, Offset(left * unit, (if (count == 0) bottom else bottom - height) * unit), Size((gap - 2.75f) * unit, height * unit))
            if (hour % 6 == 0) label(hour.toString(), left + gap / 2 - 1.375f, bottom + 19f, 14f, color = ScreenColors.Muted)
        }
    }
}

// Displays

private fun matrixStyle(size: Float, color: Color = DisplayInk) = TextStyle(
    fontFamily = DisplayFont,
    fontSize = size.sp,
    lineHeight = (size * 1.1f).sp,
    color = color,
    fontFeatureSettings = "\"kern\" 0",
    shadow = matrixGlow(color, size * 0.4f),
)

/** One value on a small display. */
@Composable
internal fun MatrixReadout(text: String, size: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .drawBehind { drawMatrix(this.size, 1.dp.toPx()) }
            .padding(horizontal = (size * 0.55f).dp, vertical = (size * 0.27f).dp)
            .clearAndSetSemantics { contentDescription = text },
    ) {
        Text(displayString(text), style = matrixStyle(size), maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun W220Odometer(km: Long, logged: String, trips: String, modifier: Modifier) {
    Box(modifier.wide().fillMaxWidth().blackPanel().padding(8.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind { drawMatrix(size, 1.dp.toPx()) }
                .padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 8.dp)
                .clearAndSetSemantics { contentDescription = "Odometer $km km. $logged, $trips" },
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(km.toString(), Modifier.alignByBaseline(), style = matrixStyle(46f), maxLines = 1)
                Text("km", Modifier.alignByBaseline(), style = matrixStyle(22f))
            }
            Box(Modifier.padding(top = 1.dp, bottom = 5.dp).fillMaxWidth().height(1.dp).background(DisplayInk.copy(alpha = 0.5f)))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(displayString(logged), style = matrixStyle(16f), maxLines = 1)
                Text(trips, style = matrixStyle(16f), maxLines = 1)
            }
        }
    }
}

// Frames and screens

/** How far frames reach beyond the text on a page. The two columns of a sideways page are close to each other. */
@Composable
private fun frameOverhang(): Dp = if (isLandscape()) 5.dp else 10.dp

/** Room for the frame around a screen, so that what is in it lines up with the text on the page. */
@Composable
internal fun Modifier.wide(): Modifier = if (ClusterStyle.isW220) overMargins(frameOverhang()) else this

private fun DrawScope.drawFrame(topLeft: Offset, area: Size, face: Brush, line: Color) {
    val corner = 9.dp.toPx()
    val edge = 1.dp.toPx()
    fun ring(spread: Float, brush: Brush) = drawRoundRect(
        brush,
        topLeft - Offset(spread, spread),
        Size(area.width + 2 * spread, area.height + 2 * spread),
        CornerRadius(corner + spread),
    )
    ring(2 * edge, SolidColor(line))
    ring(edge, SolidColor(Color.Black))
    ring(0f, face)
}

private fun DrawScope.bezelFace(top: Float, bottom: Float): Brush {
    val lip = (12.dp.toPx() / (bottom - top)).coerceIn(0.01f, 0.9f)
    return Brush.verticalGradient(0f to Color(0xFF2B2C2E), lip to Color(0xFF141516), 1f to Color(0xFF0B0B0C), startY = top, endY = bottom)
}

private val BezelPadding = 8.dp

/** The black frame that holds a screen and the keys below it. */
internal fun Modifier.bezel(): Modifier = drawBehind {
    drawFrame(Offset.Zero, size, bezelFace(0f, size.height), Color(0xFF414345))
}.padding(BezelPadding)

/** The black panel behind lamps. */
internal fun Modifier.lampPanel(): Modifier = drawBehind {
    drawFrame(Offset.Zero, size, Brush.verticalGradient(listOf(Color(0xFF040404), Color(0xFF101011))), Color(0xFF38393A))
}

/** A flat black panel with a fine edge, for gauges. */
internal fun Modifier.blackPanel(): Modifier = drawBehind {
    drawFrame(Offset.Zero, size, SolidColor(Color(0xFF080808)), Color(0xFF38393A))
}

internal val FrameScreenShape = RoundedCornerShape(2.dp)

internal fun Modifier.screenGlass(): Modifier = this
    .clip(FrameScreenShape)
    .background(Brush.verticalGradient(listOf(Color(0xFF363B3C), Color(0xFF272B2B))))

/** A line above a row on a screen. */
internal fun Modifier.screenDivider(): Modifier = drawBehind { drawRect(ScreenColors.Divider, size = Size(size.width, 1.dp.toPx())) }

/** True for text on a screen, which has its own font and colours. */
internal val LocalOnScreen = compositionLocalOf { false }

@Composable
@ReadOnlyComposable
internal fun mutedInk(): Color = if (LocalOnScreen.current) ScreenColors.Muted else WheelColors.Muted

/** This style in the font of the surface below it. */
@Composable
@ReadOnlyComposable
internal fun TextStyle.onSurface(): TextStyle = if (!LocalOnScreen.current) {
    this
} else {
    copy(fontFamily = Arimo, fontWeight = if ((fontWeight ?: FontWeight.Normal) > FontWeight.Normal) FontWeight.Bold else FontWeight.Normal)
}

@Composable
internal fun OnScreen(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOnScreen provides true, LocalContentColor provides ScreenColors.Ink) {
        ProvideTextStyle(WheelType.Body.copy(fontFamily = Arimo), content)
    }
}

/** The blue title line at the top of a screen. */
@Composable
internal fun ScreenTitle(title: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E2222))
            .drawBehind { drawRect(Color(0xFF33718C), Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx())) }
            .heightIn(min = 30.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val style = WheelType.RowBold.copy(fontFamily = Arimo, fontWeight = FontWeight.Bold)
        Text(title, Modifier.semantics { heading() }, ScreenColors.Blue, style = style, maxLines = 1)
    }
}

/** The heading of a month in the list of trips. */
@Composable
internal fun MonthBar(month: String, summary: String) {
    Row(Modifier.fillMaxWidth().background(ScreenColors.Month).padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.SpaceBetween) {
        val style = WheelType.Caption.copy(fontFamily = Arimo, color = ScreenColors.Ink)
        Text(month, Modifier.alignByBaseline().semantics { heading() }, style = style.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp), maxLines = 1)
        Text(summary, Modifier.alignByBaseline(), style = style, maxLines = 1)
    }
}

/** A framed screen with a title. */
@Composable
internal fun ScreenSection(
    title: String,
    modifier: Modifier = Modifier,
    inset: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.wide().fillMaxWidth().bezel()) {
        Column(Modifier.fillMaxWidth().screenGlass()) {
            OnScreen {
                ScreenTitle(title)
                Column(Modifier.padding(horizontal = inset, vertical = if (inset > 0.dp) 5.dp else 0.dp), content = content)
            }
        }
    }
}

/** A photo or a map in the frame of a screen. */
internal fun Modifier.framedPicture(): Modifier = bezel().clip(FrameScreenShape)

// Keys

/** Keys that stand alone, and those next to each other in the frame of a screen. */
internal val RaisedKeyShape = RoundedCornerShape(15.dp)
internal val FrameKeyShape = RoundedCornerShape(5.dp)

/** The black gap around a raised key and the shadow below it. */
internal fun Modifier.raisedKey(corner: Dp): Modifier = drawBehind { drawKeyGap(corner) }

internal fun DrawScope.drawKeyGap(corner: Dp) {
    val gap = 1.5.dp.toPx()
    for (index in 1..4) {
        val spread = gap + index * 1.1.dp.toPx()
        drawRoundRect(
            Color.Black.copy(alpha = 0.16f),
            Offset(-spread, 3.dp.toPx() - spread),
            Size(size.width + 2 * spread, size.height + 2 * spread),
            CornerRadius(corner.toPx() + spread),
        )
    }
    drawRoundRect(
        Color(0xFF050505),
        Offset(-gap, -gap),
        Size(size.width + 2 * gap, size.height + 2 * gap),
        CornerRadius(corner.toPx() + gap),
    )
}

/** A key that sinks as far as [press], in the amber light of the lamps. */
private fun DrawScope.drawSunkenKey(area: Size, press: Float) {
    if (press <= 0f) return
    drawRect(Brush.verticalGradient(listOf(Color(0xFF08090A), Color(0xFF17181A)), endY = area.height), size = area, alpha = press)
    val light = Brush.radialGradient(
        0f to WheelColors.Accent.copy(alpha = 0.5f),
        0.5f to WheelColors.Accent.copy(alpha = 0.2f),
        1f to WheelColors.Accent.copy(alpha = 0f),
        center = Offset(area.width / 2f, area.height),
        radius = maxOf(area.width / 2f, area.height),
    )
    drawRect(light, size = area, alpha = press)
    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = 7.dp.toPx()), size = area, alpha = press)
}

internal fun DrawScope.drawW220Key(press: Float, corner: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF47494B),
            0.09f to Color(0xFF26282A),
            0.45f to Color(0xFF1A1B1C),
            1f to Color(0xFF101112),
        ),
    )
    // The upper edge catches the light, around the corners as well.
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.Transparent), endY = corner.coerceAtLeast(4.dp.toPx())),
        Offset(line / 2f, line / 2f),
        Size(size.width - line, size.height * 2f),
        CornerRadius(corner),
        style = Stroke(line),
    )
    drawSunkenKey(size, press)
}

/** Keys side by side in the frame below a screen. */
@Composable
internal fun FrameKey(onClick: () -> Unit, modifier: Modifier, description: String? = null, enabled: Boolean = true, content: @Composable () -> Unit) =
    Key(onClick, modifier, enabled = enabled, description = description, shape = FrameKeyShape) { content() }

/** The W220 look of a [ControlBar]: the main key between two smaller ones, in the frame of the screen above. */
@Composable
internal fun FrameKeys(main: KnobAction, modifier: Modifier, left: SideAction?, right: SideAction?, height: Dp) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        @Composable
        fun side(action: SideAction) = FrameKey(action.onClick, Modifier.weight(1f).height(height), action.description, action.enabled) {
            Icon(action.icon, contentDescription = null, Modifier.size(24.dp))
            if (action.selected != null) {
                Text(
                    action.label,
                    Modifier.padding(start = 8.dp).clearAndSetSemantics {},
                    style = WheelType.BodyBold,
                    maxLines = 1,
                )
            }
        }
        left?.let { side(it) }
        FrameKey(main.onClick, Modifier.weight(if (left != null && right != null) 1.8f else 1.3f).height(height), main.description, main.enabled) {
            if (main.icon == WheelIcons.Stop) {
                Canvas(Modifier.size(42.dp, 32.dp)) { drawStopKeySymbol() }
            } else {
                Icon(main.icon, contentDescription = null, Modifier.size(20.dp), main.color)
            }
            Text(
                main.longLabel,
                Modifier.padding(start = 10.dp).clearAndSetSemantics {},
                style = WheelType.BodyBold.copy(fontSize = if (height > 50.dp) 20.sp else 18.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        right?.let { side(it) }
    }
}

/** The red triangle of the key for stopping, with the white sign on it. */
internal fun DrawScope.drawStopKeySymbol() {
    drawStopTriangle()
    val sign = size.width * 0.38f
    drawTriangleSign(Offset((size.width - sign) / 2f, size.height * 0.36f), sign)
}

/** The round lamp on a key. */
@Composable
internal fun LampDot(lit: Boolean) {
    val light = rememberLight(lit)
    Box(
        Modifier.size(6.dp).drawBehind {
            val shown = light.value
            if (shown > 0f) for (index in 1..5) drawCircle(WheelColors.Accent.copy(alpha = 0.13f * shown), size.width / 2f + index * 1.4.dp.toPx())
            drawCircle(lerp(Color(0xFF5B5650), WheelColors.Accent, shown))
        },
    )
}

/** A key with an icon, its name and a lamp. */
@Composable
internal fun LampKey(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier, role: Role = Role.Tab) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    Column(
        modifier
            .raisedKey(15.dp)
            .clip(RaisedKeyShape)
            .keyFace(KeyTone.Neutral, press)
            .selectable(selected, interaction, ripple(), role = role, onClick = onClick)
            .padding(top = 6.dp, bottom = 5.dp)
            .sinking(press),
        Arrangement.SpaceEvenly,
        Alignment.CenterHorizontally,
    ) {
        val ink = if (selected) WheelColors.Ink else WheelColors.WheelInk
        Icon(icon, contentDescription = null, Modifier.size(24.dp), ink)
        Text(label, style = WheelType.Lamp.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium), color = ink, maxLines = 1)
        LampDot(selected)
    }
}

@Composable
internal fun <T> LampSelector(options: List<Pair<T, String>>, selected: Set<T>, role: Role, onSelect: (T) -> Unit, modifier: Modifier, height: Dp) {
    Row(modifier.selectableGroup(), Arrangement.spacedBy(7.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value in selected
            val interaction = remember { MutableInteractionSource() }
            val press = rememberPress(interaction)
            Column(
                Modifier
                    .weight(1f)
                    .height(height)
                    .raisedKey(14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .keyFace(KeyTone.Neutral, press)
                    .selectable(isSelected, interaction, ripple(), role = role) { onSelect(value) }
                    .padding(start = 4.dp, end = 4.dp, top = 3.dp)
                    .sinking(press),
                Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Text(
                    label,
                    style = WheelType.Body.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, lineHeight = 20.sp),
                    color = if (isSelected) WheelColors.Ink else WheelColors.WheelInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LampDot(isSelected)
            }
        }
    }
}

/** The key at the end of a [SwitchRow]. */
@Composable
internal fun LampSwitch(icon: ImageVector, checked: Boolean, press: State<Float>) {
    Column(
        Modifier
            .padding(vertical = 5.dp)
            .size(46.dp, 54.dp)
            .raisedKey(14.dp)
            .clip(RoundedCornerShape(14.dp))
            .keyFace(KeyTone.Neutral, press)
            .padding(top = 8.dp, bottom = 8.dp)
            .sinking(press),
        Arrangement.SpaceBetween,
        Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(23.dp))
        LampDot(checked)
    }
}

private val TriangleShape = GenericShape { size, _ ->
    moveTo(size.width / 2f, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** Fills an area of 128 by 98, or one of that shape. */
internal fun DrawScope.drawStopTriangle(press: Float = 0f, night: Float = 0f) {
    val unit = size.width / 128f
    val face = Path().apply {
        moveTo(64f * unit, 14f * unit)
        lineTo(112f * unit, 84f * unit)
        lineTo(16f * unit, 84f * unit)
        close()
    }
    fun outline(width: Float) = Stroke(width * unit, join = StrokeJoin.Round)
    for (index in 1..4) translate(top = 4f * unit) { drawPath(face, Color.Black.copy(alpha = 0.18f), style = outline(24f + index * 3f)) }
    val glow = hazardGlow(night)
    drawHazardHalo(face, 25f * unit, 14f * unit, glow)
    drawPath(face, Color(0xFF1C0205), style = outline(25f))
    // The edges slope down from the face. The lower one is in the shade.
    val slope = if (ClusterStyle.isSimple) 0 else 5
    for (step in 0..slope) {
        val height = if (slope == 0) 1f else step / slope.toFloat()
        val upper = lerp(Color(0xFF8F1520), lerp(Color(0xFFD62C37), Color(0xFF8C111C), press), height)
        val lower = lerp(Color(0xFF4A060D), lerp(Color(0xFFAE1521), Color(0xFF740B15), press), height)
        translate(top = -1.6f * height * (1f - press) * unit) {
            val red = Brush.verticalGradient(listOf(upper, lower), startY = 4f * unit, endY = 94f * unit)
            drawPath(face, red, style = outline(21f - 9f * height))
            if (step == slope) drawPath(face, red)
        }
    }
    clipPath(face) { drawHazardGlow(Offset(64f, 58f) * unit, 46f * unit, glow * 0.8f) }
}

/** The white symbol of that key, in a square of [side]: a small triangle with a red dot in it, inside a thick one. */
internal fun DrawScope.drawTriangleSign(at: Offset, side: Float, alpha: Float = 1f) = translate(at.x, at.y) {
    scale(side / 36f, Offset.Zero) {
        val middle = Offset(18f, 23f)
        fun triangle(reach: Float) = trianglePath(middle, reach)
        drawPath(triangle(8.2f), Color.White, alpha, Stroke(3.6f, join = StrokeJoin.Miter))
        drawPath(triangle(4.6f), Color.White, alpha)
        drawCircle(Color(0xFFB51824), 1.3f, middle, alpha)
    }
}

/** The red key that stops a trip, shaped like the one for the hazard lights. */
@Composable
internal fun StopTriangle(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    val night = LocalBacklight.current
    Box(
        modifier
            .size(128.dp, 98.dp)
            .drawBehind { drawStopTriangle(press.value, night) }
            .clip(TriangleShape)
            .clickable(interaction, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.offset(y = 23.dp).dimmed(!enabled).sinking(press), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(34.dp)) { drawTriangleSign(Offset.Zero, size.width) }
            Text(label, Modifier.padding(top = 4.dp), Color.White, style = WheelType.BodyBold.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}

// Wood

/** The wooden console behind the keys at the bottom. It reaches [below] the content, under the navigation bar. */
@Composable
internal fun Modifier.woodConsole(below: Dp = 0.dp): Modifier {
    val wood = ImageBitmap.imageResource(R.drawable.wood_w220)
    return drawBehind { drawWood(wood, Size(size.width, size.height + below.toPx())) }
}

/** The height of the navigation bar, for a console that is drawn below it. */
@Composable
internal fun navigationBarHeight(): Dp = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }

/** A narrow piece of wood along the bottom of a picture. */
@Composable
internal fun Modifier.woodTrim(): Modifier {
    val wood = ImageBitmap.imageResource(R.drawable.wood_w220)
    return drawWithContent {
        drawContent()
        val height = 14.dp.toPx()
        translate(top = size.height - height) { drawWood(wood, Size(size.width, height)) }
    }.padding(bottom = 14.dp)
}

/** The wood behind the tabs at the left edge. It reaches into the space beside a camera cutout. */
@Composable
internal fun Modifier.woodRail(): Modifier {
    val wood = ImageBitmap.imageResource(R.drawable.wood_w220)
    return drawBehind {
        val cutout = 100.dp.toPx()
        translate(left = -cutout) { drawWood(wood, Size(size.width + cutout, size.height), rail = true) }
    }
}

private fun DrawScope.drawWood(wood: ImageBitmap, area: Size, rail: Boolean = false) {
    val line = 1.dp.toPx()
    val shadow = 14.dp.toPx()
    if (rail) {
        drawRect(
            Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), startX = area.width, endX = area.width + shadow),
            Offset(area.width, 0f),
            Size(shadow, area.height),
        )
        drawRect(Color(0xFF38393A), Offset(area.width + line, 0f), Size(2 * line, area.height))
        drawRect(Color.Black, Offset(area.width, 0f), Size(line, area.height))
    } else {
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)), startY = -shadow, endY = 0f),
            Offset(0f, -shadow),
            Size(area.width, shadow),
        )
        drawRect(Color(0xFF38393A), Offset(0f, -3 * line), Size(area.width, 2 * line))
        drawRect(Color.Black, Offset(0f, -line), Size(area.width, line))
    }
    // The grain keeps its size and is only enlarged for areas that it does not cover.
    val scale = maxOf(1.dp.toPx() * 800f / wood.width, area.width / wood.width, area.height / wood.height)
    clipRect(0f, 0f, area.width, area.height) {
        val shown = IntSize((wood.width * scale).roundToInt(), (wood.height * scale).roundToInt())
        drawImage(
            wood,
            dstOffset = IntOffset(((area.width - shown.width) / 2f).roundToInt(), ((area.height - shown.height) / 2f).roundToInt()),
            dstSize = shown,
        )
    }
    if (rail) {
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.45f),
                0.75f to Color.Black.copy(alpha = 0.1f),
                1f to Color(0xFFFFE2BE).copy(alpha = 0.3f),
                endX = area.width,
            ),
            size = area,
        )
        return
    }
    val sheen = Color(0xFFFFE2BE)
    drawRect(
        Brush.verticalGradient(
            0f to sheen.copy(alpha = 0.5f),
            (4 * line / area.height).coerceAtMost(0.2f) to sheen.copy(alpha = 0.1f),
            0.24f to sheen.copy(alpha = 0.16f),
            0.27f to Color.Black.copy(alpha = 0.05f),
            1f to Color.Black.copy(alpha = 0.45f),
            endY = area.height,
        ),
        size = area,
    )
}

// Rows, bars and steppers

/** The arrow in front of the chosen row of a menu. */
@Composable
internal fun MenuCursor(shown: Boolean) {
    Canvas(Modifier.size(9.dp, 12.dp)) {
        if (!shown) return@Canvas
        drawPath(
            Path().apply {
                lineTo(size.width, size.height / 2f)
                lineTo(0f, size.height)
                close()
            },
            Color.White,
        )
    }
}

/** The blue bar below a map, with the position in the replay above its times. */
@Composable
internal fun ReplayBar(seconds: () -> Double, totalSeconds: Double, onSeek: (Double) -> Unit) {
    Column(Modifier.fillMaxWidth().background(ScreenBar).padding(start = 8.dp, end = 8.dp, bottom = 6.dp)) {
        ReplayRuler(seconds, totalSeconds, onSeek)
        ReplayBarTimes(seconds, totalSeconds)
    }
}

@Composable
private fun ReplayBarTimes(seconds: () -> Double, totalSeconds: Double) {
    val now = seconds()
    val fraction = if (totalSeconds > 0.0) (now / totalSeconds).toFloat().coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        val style = WheelType.Caption.copy(fontFamily = Arimo, color = Color(0xFFDDEBF2))
        // The ends give way to the current time once it reaches them.
        if (fraction > 0.16f) Text(formatDuration(0.0), Modifier.align(Alignment.CenterStart), style = style)
        if (fraction < 0.84f) Text(formatDuration(totalSeconds), Modifier.align(Alignment.CenterEnd), style = style)
        Text(
            formatDuration(now),
            Modifier.align(BiasAlignment(fraction * 2 - 1, 0f)),
            style = style.copy(color = Color.White, fontWeight = FontWeight.Bold),
        )
    }
}

/** The blue bar below the live map. */
@Composable
internal fun MapBar(left: String, right: String) {
    Row(Modifier.fillMaxWidth().background(ScreenBar).padding(horizontal = 12.dp, vertical = 7.dp), Arrangement.SpaceBetween) {
        val style = WheelType.BodyBold.copy(fontFamily = Arimo, fontWeight = FontWeight.Bold, color = Color.White)
        Text(left, style = style, maxLines = 1)
        Text(right, style = style, maxLines = 1)
    }
}

/** A row of 16 flat blocks on a screen, lit up to [fraction]. */
@Composable
internal fun ScreenBlocks(fraction: Float, modifier: Modifier) {
    Canvas(modifier.height(11.dp)) {
        val gap = 3.dp.toPx()
        val width = (size.width - 15 * gap) / 16
        val lit = if (fraction > 0f) (fraction * 16).roundToInt().coerceAtLeast(1) else 0
        for (index in 0 until 16) {
            drawRect(if (index < lit) ScreenColors.Blue else ScreenColors.Unlit, Offset(index * (width + gap), 0f), Size(width, size.height))
        }
    }
}

/** The W220 look of a [ReplayRuler]: a bar, amber up to a white diamond at the position. */
internal fun DrawScope.drawDiamondSlider(inset: Float, span: Float, fraction: Float) {
    val y = size.height / 2f
    val x = inset + span * fraction
    val height = 6.dp.toPx()
    drawRect(Color(0xFF1B3F50), Offset(inset, y - height / 2f), Size(span, height))
    drawRect(WheelColors.Accent, Offset(inset, y - height / 2f), Size(x - inset, height))
    val reach = 8.dp.toPx()
    val diamond = Path().apply {
        moveTo(x, y - reach)
        lineTo(x + reach, y)
        lineTo(x, y + reach)
        lineTo(x - reach, y)
        close()
    }
    drawPath(diamond, Color.White)
}

private val StepperFrame = 8.dp

/** The frame around steppers of the same [height] side by side. What follows them on the page keeps clear of it. */
@Composable
internal fun Modifier.stepperFrame(height: Dp): Modifier = padding(horizontal = 10.dp - frameOverhang()).padding(top = StepperFrame).drawBehind {
    val side = 10.dp.toPx()
    val edge = StepperFrame.toPx()
    val area = Size(size.width + 2 * side, height.toPx() + 2 * edge)
    drawFrame(Offset(-side, -edge), area, bezelFace(-edge, height.toPx() + edge), Color(0xFF414345))
}

/** The one frame around [count] thumbwheels in the designs that have such a frame. */
@Composable
internal fun Modifier.sharedPanel(count: Int): Modifier = if (ClusterStyle.isW220) stepperFrame(92.dp) else if (ClusterStyle.isW212) climatePanel(count) else wheelPanel(count)

/** An amber value above a key with two arrows: blue for less on the left, and red for more on the right. */
internal fun InstrumentScope.arrowKeys(width: Float, height: Float, text: String, textSize: Float, canRaise: Boolean, canLower: Boolean, framed: Boolean, lights: ArrowLights) {
    val keyHeight = (height * 0.44f).coerceIn(26f, 46f)
    val gap = if (framed) 4f else 7f
    val glass = height - keyHeight - gap
    if (framed) draw.drawFrame(Offset.Zero, draw.size, SolidColor(Color(0xFF0B0B0C)), Color(0xFF414345))
    draw.drawRect(Brush.verticalGradient(listOf(Color(0xFF120A04), Color(0xFF241406)), endY = glass * unit), size = Size(width * unit, glass * unit))
    val fitted = fitTextSize(text, textSize, width - 8f, Lettering.Display)
    label(
        text,
        width / 2f,
        glass / 2f + fitted * Lettering.Display.digitCentre,
        fitted,
        color = AmberMatrix,
        lettering = Lettering.Display,
        glow = matrixGlow(AmberMatrix, 4f * unit),
    )
    val side = 2.5f
    val key = Size((width - 2 * side) * unit, keyHeight * unit)
    draw.translate(side * unit, (glass + gap) * unit) {
        val corner = 5f * unit
        val edge = 1.5f * unit
        drawRoundRect(Color(0xFF050505), Offset(-edge, -edge), Size(key.width + 2 * edge, key.height + 3 * edge), CornerRadius(corner + edge))
        val face = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, key), CornerRadius(corner))) }
        drawPath(
            face,
            Brush.verticalGradient(
                0f to Color(0xFF47494B),
                0.09f to Color(0xFF26282A),
                0.45f to Color(0xFF1A1B1C),
                1f to Color(0xFF101112),
                endY = key.height,
            ),
        )
        // The key tips to the side that is held.
        val half = Size(key.width / 2f, key.height)
        clipPath(face) {
            clipRect(right = half.width) { drawSunkenKey(half, lights.lowering) }
            translate(left = half.width) { clipRect(right = half.width) { drawSunkenKey(half, lights.raising) } }
        }
        drawLine(Color.Black, Offset(key.width / 2f, key.height * 0.2f), Offset(key.width / 2f, key.height * 0.8f), unit)
    }
    fun arrow(x: Float, up: Boolean, color: Color, press: Float) {
        val reach = (width * 0.1f).coerceAtMost(7f)
        val y = glass + gap + keyHeight / 2f + press * 1.5f
        val rise = reach * 0.78f * if (up) 1f else -1f
        val path = Path().apply {
            moveTo((x - reach) * unit, (y + rise) * unit)
            lineTo((x + reach) * unit, (y + rise) * unit)
            lineTo(x * unit, (y - rise) * unit)
            close()
        }
        draw.drawPath(path, lerp(color, Color.White, press * 0.6f))
    }
    arrow(width * 0.27f, up = false, Color(0xFF5AA2FF).copy(alpha = if (canLower) 1f else 0.3f), lights.lowering)
    arrow(width * 0.73f, up = true, Color(0xFFFF5A44).copy(alpha = if (canRaise) 1f else 0.3f), lights.raising)
}

/** The height of each dial under its hood in design units. */
internal const val DRIVE_UNITS = SPEEDOMETER_UNITS + GAUGE_UNITS
internal const val COMPACT_UNITS = 196f

/** The lamps in the free corners below the ends of the scale. */
internal fun driveLamps(lamps: StatusTellTales) = listOf(
    DialLamp(lamps.recording, 53f, 361f, 27f),
    DialLamp(lamps.start, 103f, 361f, 27f),
    DialLamp(lamps.lowBeam, 287f, 361f, 27f),
    DialLamp(lamps.gps, 337f, 361f, 27f),
)

/** The lamps on both sides of the low speedometer. */
internal fun compactLamps(lamps: StatusTellTales) = listOf(
    DialLamp(lamps.recording, 44f, 117f, 27f),
    DialLamp(lamps.start, 44f, 163f, 27f, labelAbove = true),
    DialLamp(lamps.gps, 346f, 117f, 27f),
    DialLamp(lamps.lowBeam, 346f, 163f, 27f, labelAbove = true),
)

/** A dial of [units] under its hood, with [lamps] beside it. */
@Composable
internal fun WithHoodLamps(units: Float, lamps: List<DialLamp>, modifier: Modifier, dial: @Composable () -> Unit) {
    // As in HoodPanel, a dial in a higher free-standing hood stands a little lower.
    val drop = if (isLandscape()) 0.4f else 0f
    val place = { size: Size ->
        val unit = minOf(size.width / HOOD_WIDTH, size.height / units)
        DialPlace(unit, Offset((size.width - HOOD_WIDTH * unit) / 2, (size.height - units * unit) * drop))
    }
    WithLamps(lamps, place, modifier, smallestSymbol = 23.dp, smallestKey = 34.dp, dial = dial)
}
