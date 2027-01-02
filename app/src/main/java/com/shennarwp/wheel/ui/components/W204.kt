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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Parts that only the W204 design has: silver rings and trims, the dot matrix display and round controls.

internal val ChromeLine = Brush.horizontalGradient(
    0f to Color(0xFF75797C),
    0.22f to Color(0xFFE9EBEC),
    0.5f to Color(0xFFA2A6A9),
    0.78f to Color(0xFFEDEFF0),
    1f to Color(0xFF75797C),
)

private val DisplayTop = Color(0xFF7482A8)
private val DisplayMiddle = Color(0xFF56638A)
private val DisplayBottom = Color(0xFF3A4463)
private val DisplayInk = Color(0xFFF8FAFF)
private val DisplayDim = Color(0xFFD3DCF5)
private val DisplayLine = Color(0xFFD3DCF5)
private val DisplayAmber = Color(0xFFFFC078)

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

/** Light that catches the thin chrome ring around a dial in several places. */
private val ChromeStops = arrayOf(
    0f to Color(0xFFFFFFFF),
    0.12f to Color(0xFF8E9398),
    0.24f to Color(0xFFF6F8FA),
    0.36f to Color(0xFF3E4246),
    0.5f to Color(0xFFC9CDD1),
    0.62f to Color(0xFF4C5054),
    0.76f to Color(0xFFE9ECEE),
    0.88f to Color(0xFF5A5E62),
    1f to Color(0xFFC4C8CC),
)

/** The light of the marks and the display, on the parts around them. */
private val LampGlow = Color(0xFFC9D3FF)

// Radii as shares of the radius of the dial.
private const val BAND_OUTER = 0.879f
private const val BAND_INNER = 0.783f
private const val MARK_OUTER = 0.874f
private const val NUMBERS = 0.663f
private const val SMALL_NUMBERS = 0.585f

/** How far the face lies below the middle of the chrome ring, as it is seen from slightly above. */
private const val FACE_DROP = 0.03f

/** A round gauge behind a thin chrome ring: a grey band for the marks around a black floor, both sunk below the panel. */
@Composable
private fun W204Dial(
    units: Float,
    description: String,
    modifier: Modifier,
    face: Still? = null,
    onDraw: InstrumentScope.() -> Unit,
) {
    val night = LocalBacklight.current
    InstrumentCanvas(
        description,
        modifier.aspectRatio(1f),
        { size.width / units },
        // The marks are lit by day as well, so they stay white at night.
        Lettering.Scale,
        origin = { Offset(0f, size.minDimension / 2f * FACE_DROP) },
        face = face,
        frameKeys = listOf(night),
        frame = {
            val radius = size.minDimension / 2f
            drawBezel(radius)
            translate(top = radius * FACE_DROP) { drawFace(radius, night) }
        },
        onDraw = onDraw,
    )
}

/** A ring of [color] that fades out to both sides, for soft light and shade. */
private fun DrawScope.softCircle(color: Color, radius: Float, blur: Float, center: Offset = this.center) = drawCircle(
    Brush.radialGradient(
        (radius - blur) / (radius + blur) to color,
        1f to Color.Transparent,
        center = center,
        radius = radius + blur,
    ),
    radius + blur,
    center,
)

private fun DrawScope.drawBezel(radius: Float) {
    if (!ClusterStyle.isSimple) softCircle(Color.Black.copy(alpha = 0.8f), radius * 0.985f, radius * 0.09f, center + Offset(0f, radius * 0.045f))
    drawCircle(Color.Black, radius)
    val line = maxOf(radius * 0.024f, 1.6.dp.toPx())
    val ring = radius * 0.99f - line / 2f
    drawCircle(
        Brush.linearGradient(*ChromeStops, start = center + Offset(-radius * 0.8f, -radius), end = center + Offset(radius * 0.6f, radius)),
        ring,
        style = Stroke(line),
    )
    // The chrome reflects the sky on one side and warm light on the other.
    for ((color, angle) in listOf(Color(0x807F9BFF) to 45f, Color(0x66FF9D5C) to 217f)) {
        val radians = Math.toRadians(angle.toDouble())
        val spot = center + Offset(sin(radians).toFloat(), -cos(radians).toFloat()) * ring
        drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), spot, radius * 0.5f), ring, style = Stroke(line))
    }
    val well = ring - line / 2f
    drawCircle(
        Brush.verticalGradient(
            0f to Color(0xFF1D1E22),
            0.25f to Color(0xFF17181B),
            0.7f to Color(0xFF0B0C0D),
            1f to Color(0xFF2A2B2F),
            startY = center.y - well,
            endY = center.y + well,
        ),
        well,
    )
    drawCircle(Color.Black, well, style = Stroke(radius * 0.008f))
}

private fun DrawScope.drawFace(radius: Float, night: Float) {
    val band = radius * BAND_OUTER
    drawCircle(Color.Black, band + radius * 0.008f)
    drawCircle(
        Brush.linearGradient(
            0f to Color(0xFF6E7277),
            0.3f to Color(0xFF3D4044),
            0.55f to Color(0xFF5E6266),
            0.8f to Color(0xFF33363A),
            1f to Color(0xFF54575B),
            start = center + Offset(-band * 0.7f, -band),
            end = center + Offset(band * 0.7f, band),
        ),
        band,
    )
    if (night > 0f) drawCircle(Color.Black.copy(alpha = 0.4f * night), band)
    val fine = 1.dp.toPx()
    drawCircle(
        Brush.verticalGradient(
            0.5f to Color.Transparent,
            0.85f to Color(0xCCA6ABB0),
            startY = center.y - band,
            endY = center.y + band,
        ),
        band - fine / 2f,
        style = Stroke(fine),
    )
    val floor = radius * BAND_INNER
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF17191C),
            0.75f to Color(0xFF0A0B0C),
            1f to Color(0xFF020203),
            center = center + Offset(0f, floor * 0.24f),
            radius = floor * 1.24f,
        ),
        floor,
    )
    drawCircle(Color(0xFF9BA0A5).copy(alpha = 0.45f), floor, center + Offset(0f, radius * 0.011f), style = Stroke(fine))
    drawCircle(Color.Black, floor, style = Stroke(radius * 0.012f))
}

/** The angles of marks that have the same size, from [inner] out to [MARK_OUTER] of the radius. */
private class Marks(val inner: Float, val width: Float, val angles: List<Float>)

/** Marks lit from behind, whose light falls on the band and on the wall around it. */
private fun InstrumentScope.litMarks(c: Float, marks: List<Marks>) {
    val center = Offset(c * unit, c * unit)
    val paths = marks.map { mark -> mark to markPath(c, mark.inner, MARK_OUTER, mark.angles) }
    if (!ClusterStyle.isSimple) for ((mark, _) in paths) {
        val path = markPath(c, mark.inner - 0.02f, 0.965f, mark.angles)
        val brush = Brush.radialGradient(
            0.77f to Color.Transparent,
            0.85f to LampGlow.copy(alpha = 0.08f),
            0.89f to LampGlow.copy(alpha = 0.1f),
            0.965f to Color.Transparent,
            center = center,
            radius = c * unit,
        )
        for (layer in 1..4) draw.drawPath(path, brush, style = Stroke((mark.width + c * 0.017f * layer) * unit))
    }
    for ((mark, path) in paths) {
        draw.drawPath(path, Color(0x4DDCE3FF), style = Stroke((mark.width + c * 0.014f) * unit))
        draw.drawPath(path, Color.White, style = Stroke(mark.width * unit))
    }
}

private fun InstrumentScope.markPath(c: Float, inner: Float, outer: Float, angles: List<Float>) = Path().apply {
    for (angle in angles) {
        val from = polar(c, c, c * inner, angle)
        val to = polar(c, c, c * outer, angle)
        moveTo(from.x, from.y)
        lineTo(to.x, to.y)
    }
}

/** Fine dark lines on the band where there is no scale: [count] of them between two angles. */
private fun InstrumentScope.darkMarks(c: Float, from: Float, to: Float, count: Int) = draw.drawPath(
    markPath(c, 0.828f, 0.878f, List(count) { from + (it + 1) * (to - from) / (count + 1) }),
    Color(0xFF0D0E10),
    style = Stroke(1.1f * unit),
)

/** A number of the scale. */
private fun InstrumentScope.litNumber(text: String, c: Float, radius: Float, angle: Float, size: Float) {
    val spot = polar(c, c, c * radius, angle) / unit
    litLabel(text, spot.x, spot.y + size * digitCentre, size)
}

private fun InstrumentScope.litLabel(text: String, x: Float, baseline: Float, size: Float) = label(
    text,
    x,
    baseline,
    size,
    color = Color.White,
    glow = Shadow(LampGlow.copy(alpha = 0.6f), blurRadius = size * 0.3f * unit),
)

private fun InstrumentScope.unitLabel(text: String, x: Float, baseline: Float, size: Float) =
    label(text, x, baseline, size, color = Color.White, lettering = Lettering.Unit)

/** The outline of a needle in design units: half its width at the [base], at the [shoulder] and at the [tip], and where they are. */
private class NeedleShape(
    val base: Float,
    val baseHalf: Float,
    val shoulder: Float,
    val shoulderHalf: Float,
    val tip: Float,
    val tipHalf: Float,
) {
    /** The needle pointing up from [pivot], [spread] pixels larger on all sides. */
    fun path(pivot: Offset, unit: Float, spread: Float = 0f) = Path().apply {
        val sides = listOf(base to baseHalf, shoulder to shoulderHalf, tip to tipHalf)
        fun y(at: Float) = pivot.y - at * unit + if (at == base) spread else -spread
        moveTo(pivot.x - baseHalf * unit - spread, y(base))
        for ((at, half) in sides.drop(1)) lineTo(pivot.x - half * unit - spread, y(at))
        for ((at, half) in sides.reversed()) lineTo(pivot.x + half * unit + spread, y(at))
        close()
    }
}

/** A lit needle in a black border. The light goes [glowWidth] beyond it. */
private fun InstrumentScope.litNeedle(cx: Float, cy: Float, angle: Float, border: NeedleShape, core: NeedleShape, glowWidth: Float, amber: Boolean, plate: NeedleShape? = null) {
    val pivot = Offset(cx * unit, cy * unit)
    draw.translate(border.tip * 0.014f * unit, border.tip * 0.041f * unit) {
        rotate(angle, pivot) { for (blur in ShadowLayers) drawPath(border.path(pivot, unit, blur.toPx() / 2f), Color.Black.copy(alpha = 0.3f)) }
    }
    val glow = if (amber) Color(0xFFFF8A1E) else Color(0xFFBFCBFF)
    val face = if (amber) Color(0xFFFFB45C) else Color.White
    draw.rotate(angle, pivot) {
        if (!ClusterStyle.isSimple) {
            for (layer in 1..8) drawPath(border.path(pivot, unit, glowWidth * layer / 8f * unit), glow.copy(alpha = 0.055f))
        }
        val outline = border.path(pivot, unit)
        drawPath(outline, Color(0xFF060708))
        drawPath(outline, Color(0xFF3B3F45), style = Stroke(0.5f * unit))
        if (plate != null) drawPath(plate.path(pivot, unit), Color(0xFF24272B))
        drawPath(
            core.path(pivot, unit),
            Brush.horizontalGradient(
                0.6f to face,
                1f to if (amber) Color(0xFFD97200) else Color(0xFFC3C8D4),
                startX = pivot.x - core.baseHalf * unit,
                endX = pivot.x + core.baseHalf * unit,
            ),
        )
    }
}

/** The needle of a small dial, [length] long and [half] as wide at its base. It lies over the cap and reaches past the pivot. */
private fun InstrumentScope.smallNeedle(cx: Float, cy: Float, angle: Float, length: Float, half: Float, amber: Boolean = false) {
    val tail = -0.253f * length
    val plateEnd = -0.118f * length
    litNeedle(
        cx,
        cy,
        angle,
        border = NeedleShape(tail, half, length - 0.23f * half, 0.44f * half, length, 0.19f * half),
        core = NeedleShape(-0.096f * length, 0.44f * half, length - 1.2f * half, 0.21f * half, length - half, 0.083f * half),
        glowWidth = 0.95f * half,
        amber = amber,
        plate = NeedleShape(tail, 0.9f * half, (tail + plateEnd) / 2f, 0.89f * half, plateEnd, 0.88f * half),
    )
}

/** The dark cap in the middle of a small dial, lit from above. */
private fun InstrumentScope.darkHub(cx: Float, cy: Float, radius: Float) {
    val center = Offset(cx * unit, cy * unit)
    hubShadow(cx, cy, radius)
    val reach = radius * unit
    draw.drawCircle(
        Brush.verticalGradient(
            0f to Color(0xFF8A8E93),
            0.3f to Color(0xFF3A3D41),
            1f to Color(0xFF0E0F11),
            startY = center.y - reach,
            endY = center.y + reach,
        ),
        reach,
        center,
    )
    draw.drawCircle(
        Brush.radialGradient(listOf(Color(0xFF4A4F55), Color(0xFF2B2F33)), center + Offset(0f, reach * 0.84f), reach * 1.68f),
        reach * 0.84f,
        center,
    )
}

/** The backlit dot matrix display in the middle of a dial: a circle with a flat bottom, in a black frame. */
private fun InstrumentScope.display(c: Float, content: InstrumentScope.() -> Unit) {
    val radius = c * 0.5556f
    val frame = c * 0.575f
    draw.drawPath(displayPath(c, frame), Color(0xFF030304))
    val half = frame * sqrt(1f - FLAT * FLAT)
    val foot = (c + frame * FLAT) * unit
    draw.drawLine(Color(0xFF7C8188).copy(alpha = 0.6f), Offset((c - half) * unit, foot), Offset((c + half) * unit, foot), unit)

    val glass = displayPath(c, radius)
    val center = Offset(c * unit, c * unit)
    val reach = radius * unit
    draw.drawPath(
        glass,
        Brush.linearGradient(
            listOf(DisplayTop, DisplayMiddle, DisplayBottom),
            start = center - Offset(reach * 0.8f, reach),
            end = center + Offset(reach * 0.4f, reach * FLAT),
        ),
    )
    // The rows of the display.
    val row = Color(0xFF0A1030).copy(alpha = 0.16f)
    draw.drawPath(
        glass,
        Brush.verticalGradient(
            0f to row,
            0.34f to row,
            0.34f to Color.Transparent,
            1f to Color.Transparent,
            startY = 0f,
            endY = maxOf(1.5f * unit, 3f),
            tileMode = TileMode.Repeated,
        ),
    )
    draw.drawPath(
        glass,
        Brush.radialGradient(
            0.72f to Color.Transparent,
            1f to Color(0xFF05070F).copy(alpha = 0.75f),
            center = center + Offset(0f, reach * 0.12f),
            radius = reach * 1.08f,
        ),
    )
    content()
}

/** Where the bottom of the display lies below its centre, as a share of its radius. */
private const val FLAT = 0.72f

private fun InstrumentScope.displayPath(c: Float, radius: Float, spread: Float = 0f) = Path().apply {
    val half = Math.toDegrees(acos(FLAT.toDouble())).toFloat()
    arcTo(Rect(Offset(c * unit, c * unit), radius * unit + spread), 90f + half, 360f - 2 * half, forceMoveTo = true)
    close()
}

private fun InstrumentScope.displayText(
    text: String,
    x: Float,
    baseline: Float,
    size: Float,
    color: Color = DisplayInk,
    maxWidth: Float = Float.MAX_VALUE,
) {
    val fitted = fitTextSize(text, size, maxWidth, Lettering.Display)
    val glow = Shadow(color.copy(alpha = 0.6f), blurRadius = 4f * unit)
    label(text, x, baseline, fitted, color = color, lettering = Lettering.Display, glow = glow)
}

private fun InstrumentScope.displayRule(c: Float, y: Float) {
    val half = c * 0.478f
    draw.drawLine(DisplayLine, Offset((c - half) * unit, y * unit), Offset((c + half) * unit, y * unit), 1.2f * unit)
}

private const val SWEEP_START = -118f

private fun w204SpeedAngle(kmh: Double): Float = (SWEEP_START - 2 * SWEEP_START * kmh / MAX_KMH).toFloat().coerceIn(SWEEP_START, -SWEEP_START)

private const val MAX_KMH = 260.0

/** The marks of a large speedometer, with amber blocks at the thresholds and the pointer at the speed limit. */
private fun InstrumentScope.w204SpeedScale(c: Float, thresholdsKmh: List<Double>, limitKmh: Int?, compact: Boolean = false) {
    darkMarks(c, -SWEEP_START, 360f + SWEEP_START, if (compact) 13 else 26)
    fun angles(speeds: IntProgression, skip: Int) = speeds.filter { it % skip != 0 }.map { w204SpeedAngle(it.toDouble()) }
    val long = (0..260 step 20).map { w204SpeedAngle(it.toDouble()) }
    litMarks(
        c,
        if (compact) {
            listOf(Marks(0.786f, c * 0.0227f, long), Marks(0.809f, c * 0.0113f, angles(10..250 step 10, skip = 20)))
        } else {
            listOf(
                Marks(0.789f, c * 0.0228f, long),
                Marks(0.812f, c * 0.0114f, angles(10..250 step 10, skip = 20)),
                Marks(0.828f, c * 0.0076f, angles(5..255 step 5, skip = 10)),
            )
        },
    )
    thresholdsKmh.filter { it in 0.0..MAX_KMH }.forEach {
        val angle = w204SpeedAngle(it)
        val spot = polar(c, c, c * 0.7535f, angle)
        val glow = c * 0.06f * unit
        draw.drawCircle(Brush.radialGradient(listOf(WheelColors.Accent.copy(alpha = 0.55f), Color.Transparent), spot, glow), glow, spot)
        tick(c, c, c * 0.771f, c * 0.035f, angle, c * 0.0247f, WheelColors.Accent)
    }
    displayLight(c)
    if (limitKmh != null) limitMark(c, c, c * BAND_INNER - 1.5f, c * 0.07f, w204SpeedAngle(limitKmh.toDouble()))
}

/** The numbers of a speedometer. */
private fun InstrumentScope.speedNumbers(c: Float, step: Int, size: Float) {
    for (kmh in 20..260 step step) litNumber(kmh.toString(), c, NUMBERS, w204SpeedAngle(kmh.toDouble()), size)
}

/** The light that the display casts on the floor. It lies below the needle and the numbers. */
private fun InstrumentScope.displayLight(c: Float) {
    if (!ClusterStyle.isSimple) for (layer in 1..12) draw.drawPath(displayPath(c, c * 0.575f, c * 0.0075f * layer * unit), Color(0xFF6F86D6).copy(alpha = 0.025f))
}

/** A needle that comes out from below the display of a large dial. */
private fun InstrumentScope.displayNeedle(c: Float, angle: Float, amber: Boolean = false) =
    litNeedle(
        c,
        c,
        angle,
        border = NeedleShape(c * 0.565f, c * 0.0374f, c * 0.866f, c * 0.0295f, c * 0.88f, c * 0.0134f),
        core = NeedleShape(c * 0.596f, c * 0.0246f, c * 0.842f, c * 0.0176f, c * 0.86f, c * 0.007f),
        glowWidth = c * 0.043f,
        amber = amber,
    )

@Composable
internal fun W204Speedometer(
    speedKmh: Double,
    tripMeters: Double,
    odometerKm: Double?,
    thresholdsKmh: List<Double>,
    limitKmh: Int?,
    description: String,
    modifier: Modifier,
) {
    val needle = rememberNeedle(w204SpeedAngle(speedKmh), w204SpeedAngle(0.0), full = w204SpeedAngle(MAX_KMH))
    val face = Still(thresholdsKmh, limitKmh) {
        w204SpeedScale(187f, thresholdsKmh, limitKmh)
        speedNumbers(187f, 20, 22f)
        unitLabel("km/h", 187f, 298f, 15f)
    }
    val trip = kilometres(tripMeters)
    val speed = speedKmh.roundToInt().toString()
    W204Dial(374f, description, modifier, face) {
        displayNeedle(187f, needle.value)
        still(trip, speed, odometerKm?.toLong()) {
            display(187f) {
                displayText(trip, 187f, 123f, 19f)
                displayText(speed, 187f, 197.4f, 76f)
                displayRule(187f, 211.9f)
                if (odometerKm != null) displayText("${odometerKm.toLong()} km", 187f, 230.6f, 17f)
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
    val face = Still(thresholdsKmh) {
        w204SpeedScale(183f, thresholdsKmh, limitKmh = null)
        speedNumbers(183f, 20, 21.5f)
        unitLabel("km/h", 183f, 291.6f, 15f)
    }
    W204Dial(366f, description, modifier, face) {
        displayNeedle(183f, maximum.value, amber = true)
        displayNeedle(183f, average.value)
        still(averageKmh, maximumKmh, totalMeters, trips, period) {
            display(183f) {
                displayText(kilometres(totalMeters), 183f, 124f, 19f, maxWidth = 130f)
                displayText(trips, 183f, 149.4f, 16f, DisplayDim)
                displayText(averageKmh.roundToInt().toString(), 140.3f, 191f, 38f)
                displayText(maximumKmh.roundToInt().toString(), 225.7f, 191f, 38f, DisplayAmber)
                displayText("avg", 140.3f, 210.5f, 15f, DisplayDim)
                displayText("max", 225.7f, 210.5f, 15f, DisplayDim)
                displayRule(183f, 221.6f)
                displayText(period, 183f, 242f, 16f)
            }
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
    val face = Still(scale) {
        darkMarks(159f, -SWEEP_START, 360f + SWEEP_START, 20)
        fun angles(marks: List<Int>) = marks.map { SWEEP_START - 2 * SWEEP_START * it / 40f }
        litMarks(
            159f,
            listOf(
                Marks(0.789f, 3.62f, angles((0..40).filter { it % 4 == 0 })),
                Marks(0.812f, 1.81f, angles((0..40).filter { it % 4 == 2 })),
                Marks(0.828f, 1.21f, angles((0..40).filter { it % 2 == 1 })),
            ),
        )
        displayLight(159f)
        for (index in 0..10) {
            val text = (scale * index / 10.0).roundToInt().toString()
            litNumber(text, 159f, NUMBERS, SWEEP_START - 2 * SWEEP_START * index / 10f, if (text.length > 4) 13f else 17f)
        }
        unitLabel("km", 159f, 253.3f, 14f)
    }
    W204Dial(318f, description, modifier, face) {
        displayNeedle(159f, needle.value)
        still(meters, tripsText, totalMeters, totalText) {
            display(159f) {
                displayText("Last 30 days", 159f, 106f, 15f, DisplayDim)
                displayText(formatOneDecimal(km), 159f, 146.6f, 44f, maxWidth = 145f)
                displayText("km, $tripsText", 159f, 168f, 16f)
                displayRule(159f, 180.2f)
                displayText(kilometres(totalMeters), 159f, 197.8f, 16f)
                displayText("$totalText in all", 159f, 214.6f, 14f, DisplayDim)
            }
        }
    }
}

private fun formatOneDecimal(value: Double) = String.format(Locale.ROOT, "%.1f", value)

@Composable
internal fun W204CompactSpeedometer(speedKmh: Double, tripMeters: Double, modifier: Modifier = Modifier, limitKmh: Int? = null) {
    val needle = rememberNeedle(w204SpeedAngle(speedKmh), w204SpeedAngle(0.0), full = w204SpeedAngle(MAX_KMH))
    val description = "Speedometer, ${speedKmh.roundToInt()} km/h. Trip ${kilometres(tripMeters)}" +
        limitKmh?.let { ". Speed limit $it km/h" }.orEmpty()
    val face = Still(limitKmh) {
        w204SpeedScale(107f, emptyList(), limitKmh, compact = true)
        speedNumbers(107f, 40, 15f)
        unitLabel("km/h", 107f, 172f, 12f)
    }
    val trip = kilometres(tripMeters)
    val speed = speedKmh.roundToInt().toString()
    W204Dial(214f, description, modifier, face) {
        displayNeedle(107f, needle.value)
        still(trip, speed) {
            display(107f) {
                displayText(speed, 107f, 116.5f, 46f)
                displayRule(107f, 126f)
                displayText(trip, 107f, 142f, 15f)
            }
        }
    }
}

/** The marks of a small dial. The long ones reach over the floor. */
private fun InstrumentScope.smallMarks(c: Float, long: List<Float>, short: List<Float>) =
    litMarks(c, listOf(Marks(0.731f, c * 0.031f, long), Marks(0.806f, c * 0.0135f, short)))

/** Elevation on the left and GPS accuracy on the right, each with its own needle. */
@Composable
internal fun W204ElevationDial(elevationMeters: Double?, accuracyMeters: Double?, description: String, modifier: Modifier) {
    val base = floor((elevationMeters ?: 0.0) / 100.0) * 100.0
    val elevation = rememberNeedle(elevationMeters?.let { (-126.0 + (it - base) * 0.72).toFloat() } ?: -126f, -126f, full = -54f)
    val accuracy = rememberNeedle(accuracyMeters?.let { (54.0 + it.coerceIn(0.0, 50.0) * 1.44).toFloat() } ?: 126f, 126f, full = 54f)
    val face = Still(base, elevationMeters == null) {
        darkMarks(83f, 126f, 234f, 8)
        darkMarks(83f, -54f, 54f, 8)
        val left = List(9) { -126f + it * 9f }
        val sides = left + left.map { -it }
        val (long, short) = sides.partition { it in listOf(-126f, -90f, -54f, 54f, 90f, 126f) }
        smallMarks(83f, long, short)
        // Where the signal is too weak to use.
        tick(83f, 83f, 83f * MARK_OUTER, 83f * 0.143f, 126f, 4.4f, WheelColors.RedZone)
        if (elevationMeters != null) {
            litLabel((base + 100.0).toInt().toString(), 46.4f, 57.5f, 15f)
            litLabel(base.toInt().toString(), 46.4f, 119f, 15f)
        }
        litLabel("0", 119.6f, 57.5f, 15f)
        litLabel("50", 119.6f, 119f, 15f)
        unitLabel("m", 64.2f, 136.3f, 13f)
        unitLabel("± m", 102.6f, 136.3f, 13f)
        darkHub(68f, 83f, 10.2f)
    }
    W204Dial(166f, description, modifier, face) {
        smallNeedle(68f, 83f, elevation.value, 53f, 4.2f)
        still { darkHub(98f, 83f, 10.2f) }
        smallNeedle(98f, 83f, accuracy.value, 53f, 4.2f)
    }
}

@Composable
internal fun W204ElapsedDial(elapsedSeconds: Long, description: String, modifier: Modifier) {
    val face = Still {
        val (long, short) = List(60) { it * 6f }.partition { it % 30f == 0f }
        smallMarks(83f, long, short)
        listOf("60", "15", "30", "45").forEachIndexed { index, text -> litNumber(text, 83f, SMALL_NUMBERS, index * 90f, 16f) }
    }
    W204Dial(166f, description, modifier, face) {
        needle(83f, 83f, elapsedSeconds % 60 * 6f, 66f, 1.6f, 1f, WheelColors.Ink, tail = 11f)
        still { darkHub(83f, 83f, 13.3f) }
        smallNeedle(83f, 83f, elapsedSeconds % 3600 / 10f, 69.6f, 4.8f)
    }
}

@Composable
internal fun W204TripSpeedDial(scale: Int, averageAngle: Float, amberAngle: Float, replaying: Boolean, description: String, modifier: Modifier) {
    val average = rememberNeedle(averageAngle, -120f)
    val amber = rememberNeedle(amberAngle, -120f)
    val face = Still(scale) {
        darkMarks(75f, 120f, 240f, 9)
        val (long, short) = List(21) { -120f + it * 12f }.partition { it % 60f == 0f }
        smallMarks(75f, long, short)
        for (index in 0..4) litNumber((scale * index / 4).toString(), 75f, SMALL_NUMBERS, -120f + index * 60f, 15f)
        unitLabel("km/h", 75f, 118f, 13f)
        darkHub(75f, 75f, 12f)
    }
    W204Dial(150f, description, modifier, face) {
        smallNeedle(75f, 75f, amber.value, 63f, 4.8f, amber = true)
        if (!replaying) smallNeedle(75f, 75f, average.value, 62.8f, 4.4f)
    }
}

@Composable
internal fun W204StartHourDial(tripsByHour: List<Int>, busiest: Int, description: String, modifier: Modifier) {
    val max = tripsByHour.max()
    W204Dial(156f, description, modifier) {
        val (long, short) = List(24) { it * 15f }.partition { it % 90f == 0f }
        smallMarks(78f, long, short)
        for (hour in 0 until 24) {
            if (tripsByHour[hour] > 0) {
                val length = 3.4f + 18.6f * tripsByHour[hour] / max
                tick(78f, 78f, 15f + length, length, hour * 15f, 5f, if (hour == busiest) WheelColors.Accent else Color(0xFFC9CCCE))
            }
        }
        darkHub(78f, 78f, 12.5f)
        for (hour in 0 until 24 step 6) litNumber(hour.toString(), 78f, SMALL_NUMBERS, hour * 15f, 16f)
    }
}

// Displays outside of dials

/** Backlit glass of a dot matrix display set into the panel. */
private fun Modifier.displayGlass(): Modifier = this
    .drawBehind {
        val rim = 1.dp.toPx()
        drawRoundRect(
            Color(0xFF45484A),
            Offset(-rim, -rim),
            Size(size.width + 2 * rim, size.height + 2 * rim),
            CornerRadius(5.dp.toPx()),
        )
        drawRoundRect(Color.Black, cornerRadius = CornerRadius(4.dp.toPx()))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF64719A), DisplayBottom)),
            Offset(rim, rim),
            Size(size.width - 2 * rim, size.height - 2 * rim),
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

/** A black field on the live map that holds a value. */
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
internal fun DrawScope.drawKnobRing(radius: Float) {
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

/** The raised cap of a knob. Held in, it is dark and shaded by the edge around it, like a pressed key. */
internal fun DrawScope.drawKnobCap(radius: Float, pressed: Boolean) {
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

/** From one end of the scale of a rotary knob to the other, in degrees. */
internal const val KNOB_SWEEP = 260f

/** Face of a rotary knob with a dotted scale. The amber mark stands at [position], from 0 to 1. */
internal fun InstrumentScope.rotaryKnob(size: Float, text: String, textSize: Float, position: Float) {
    val c = size / 2f
    draw.drawKnobRing(c * 0.96f * unit)
    val dots = c * 0.72f
    for (index in 0..10) {
        draw.drawCircle(Color(0xFF8C9093), c * 0.03f * unit, polar(c, c, dots, (index / 10f - 0.5f) * KNOB_SWEEP))
    }
    tick(c, c, c * 0.78f, c * 0.12f, (position.coerceIn(0f, 1f) - 0.5f) * KNOB_SWEEP, c * 0.11f, WheelColors.Accent)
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
 * With [blanks], the W204 bar shows a track key without a function in place of a missing one, as on a car radio.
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

internal val LeftKeyShape = GenericShape { size, _ ->
    val slope = size.height * 0.11f
    moveTo(0f, slope)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height - slope)
    close()
}

internal val RightKeyShape = GenericShape { size, _ ->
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
                    // Only for the look, so TalkBack skips it.
                    Modifier.clickable(interaction, ripple()) {}.clearAndSetSemantics {}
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
        if (action == null) {
            Icon(if (isLeft) WheelIcons.PreviousTrack else WheelIcons.NextTrack, contentDescription = null, modifier = Modifier.size(26.dp))
            return@Column
        }
        action.selected?.let { KeyLamp(it) }
        Icon(action.icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(action.label, style = WheelType.Row, maxLines = 1)
    }
}

/** The side of the red triangle on a knob, as a share of its width. */
internal const val HAZARD_SHARE = 0.33f

/** The key of the hazard lights, a dark red triangle of clear plastic with two white ones in it, lit from behind. In a square of [side]. */
internal fun DrawScope.drawRedTriangle(at: Offset, side: Float, alpha: Float = 1f, night: Float = 0f) = translate(at.x, at.y) {
    scale(side / 36f, Offset.Zero) {
        fun triangle(reach: Float) = trianglePath(Offset(18f, 22.5f), reach)
        // The thick lines with round joins make its round corners.
        val body = triangle(7.6f)
        drawHazardGlow(Offset(18f, 20f), 27f, hazardGlow(night) * alpha)
        drawPath(body, Color(0xFF060607), alpha, Stroke(6.4f, join = StrokeJoin.Round))
        val plastic = Brush.verticalGradient(0f to Color(0xFFA8202B), 0.55f to Color(0xFF8A131E), 1f to Color(0xFF5E0A12), startY = 5f, endY = 32f)
        drawPath(body, plastic, alpha, Stroke(4.6f, join = StrokeJoin.Round))
        drawPath(body, plastic, alpha)
        val white = Color(0xFFF1E4E4)
        drawPath(triangle(5.2f), white, alpha, Stroke(1.9f, join = StrokeJoin.Miter))
        drawPath(triangle(2.1f), white, alpha, Stroke(1.5f, join = StrokeJoin.Miter))
    }
}

/** The label is left out of a small one. */
@Composable
internal fun Knob(action: KnobAction, size: Dp, showsLabel: Boolean = true) {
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
            verticalArrangement = Arrangement.spacedBy(size * if (action.icon == WheelIcons.Stop) 0.01f else 0.05f),
        ) {
            if (action.icon == WheelIcons.Stop) {
                val night = LocalBacklight.current
                Canvas(Modifier.size(size * if (showsLabel) HAZARD_SHARE else 0.48f)) { drawRedTriangle(Offset.Zero, this.size.width, night = night) }
            } else {
                Icon(action.icon, contentDescription = null, Modifier.size(size * 0.21f), action.color)
            }
            if (showsLabel) Text(action.label, Modifier.clearAndSetSemantics {}, style = WheelType.Section.copy(lineHeight = 20.sp), maxLines = 1)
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
