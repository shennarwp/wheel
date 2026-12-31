package com.shennarwp.wheel.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.shennarwp.wheel.ui.theme.Arimo
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.DialFont
import com.shennarwp.wheel.ui.theme.DialUnitFont
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.FigureFont
import com.shennarwp.wheel.ui.theme.GaugeFont
import com.shennarwp.wheel.ui.theme.NarrowFont
import com.shennarwp.wheel.ui.theme.TextFont
import com.shennarwp.wheel.ui.theme.WheelColors
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/** How far shadows fall below needles and hubs. Like the keys, they are lit from straight above. */
private val ShadowDrop = 6.dp

/** Widths of the layers that build up a shadow, from its blurred edge in to its core. */
private val SoftShadow = listOf(5.dp, 3.dp, 1.5.dp, 0.dp)

/** None with simple graphics. */
internal val ShadowLayers get() = if (ClusterStyle.isSimple) emptyList() else SoftShadow

/** Four layers add up to about 0.6, between the shade on a key's lower edge and the one inside its well. */
internal val ShadowLayer = Color.Black.copy(alpha = 0.2f)

/** How far the lighting of the dials is turned up: 0 by day and 1 at night. */
internal val LocalBacklight = compositionLocalOf { 0f }

/** True while the needles swing to the end of their scales, as when switching on the ignition. */
internal val LocalNeedleSweep = compositionLocalOf { false }

internal const val NEEDLE_SWEEP_MS = 800

/** Scales and numbers lit from behind. Paler than the amber needles, so that these stand out. */
internal val NightInk = Color(0xFFFFD49A)

/** Lamp light on the floor of a dial, strongest at its edge. */
private val NightGlow = Color(0xFFFFA040)

/** The grey of the key faces, light enough for shadows to show on it. */
private val DialFloor = Color(0xFF212527)

/** Size of the dial floor inside its opening. The rest is the wall leading down to it. */
private const val FLOOR_SCALE = 0.945f

/**
 * The fonts used in drawings. [scale] evens out their sizes, and [digitCentre] is the distance from the middle of
 * a digit down to its baseline, as a share of the text size.
 */
internal enum class Lettering(val scale: Float, val digitCentre: Float, val features: String, val hasBold: Boolean = false) {
    Text(1f, 0.36f, "tnum", hasBold = true),

    /** Dials and drums of the W201. The font is narrow with low digits, so it is set larger. Its kerning would swallow the decimal point. */
    Gauge(1.2f, 0.632f * 1.2f / 2f, "\"kern\" 0"),

    /** Scales of the W204. */
    Scale(1f, 0.35f, "tnum"),

    /** Small words on the W204 dials. */
    Unit(1f, 0.35f, "tnum"),

    /** Dials and figures of the W206. */
    Wide(1f, 0.344f, "tnum"),

    /** Charts on a screen of the W220. */
    Screen(1f, 0.36f, "tnum", hasBold = true),

    /** Dot matrix display of the W204, the W220 and the R50. */
    Display(1f, 0.38f, "\"kern\" 0"),

    /** Words on the R50 dials. */
    Narrow(1f, 0.36f, "tnum"),
    ;

    val family: FontFamily
        get() = when (this) {
            Text -> TextFont
            Screen -> Arimo
            Gauge -> GaugeFont
            Scale -> DialFont
            Unit -> DialUnitFont
            Wide -> FigureFont
            Display -> DisplayFont
            Narrow -> NarrowFont
        }
}

/** Closes the gap that the dot matrix font leaves after a decimal point, where every character is equally wide. */
internal fun displayString(text: String) = buildAnnotatedString {
    append(text)
    text.forEachIndexed { index, char ->
        if (char == '.') addStyle(SpanStyle(letterSpacing = (-0.08).em), index, index + 1)
    }
}

/** Drawing helpers in design units, where [unit] is the size of one design unit in pixels. Angles start at 12 o'clock. */
internal class InstrumentScope(
    val draw: DrawScope,
    private val measurer: TextMeasurer,
    val unit: Float,
    private val lettering: Lettering = Lettering.Text,
    val backlight: Float = 0f,
    private val stills: Stills? = null,
    /** Where the design units start on the canvas, in pixels. */
    private val origin: Offset = Offset.Zero,
    /** Coarse pixels show the spacing of letters that are moved to whole pixels. */
    private val isCoarse: Boolean = false,
) {
    /** Draws a part that only changes with its [keys], see [Still]. Until then, its finished picture is used again. */
    fun still(vararg keys: Any?, block: InstrumentScope.() -> Unit) = still(keys.asList(), {}, block)

    /** The same with a [frame] behind it, which is drawn in pixels of the canvas. */
    fun still(keys: List<Any?>, frame: DrawScope.() -> Unit, block: InstrumentScope.() -> Unit) {
        val stills = checkNotNull(stills) { "A still part inside another one" }
        draw.translate(-origin.x, -origin.y) {
            stills.draw(this, keys + listOf(unit, origin, lettering, backlight)) {
                frame()
                translate(origin.x, origin.y) { InstrumentScope(this, measurer, unit, lettering, backlight).block() }
            }
        }
    }

    /** Draws the [block] in coarse pixels, each as wide as [pixel] of the real ones, on the square of [side] at [left] and [top]. */
    fun coarse(left: Float, top: Float, side: Float, pixel: Int, block: InstrumentScope.() -> Unit) {
        val count = ceil(side * unit / pixel).toInt().coerceAtLeast(1)
        val image = ImageBitmap(count, count)
        val small = unit / pixel
        CanvasDrawScope().draw(draw, LayoutDirection.Ltr, Canvas(image), Size(count.toFloat(), count.toFloat())) {
            translate(-left * small, -top * small) { InstrumentScope(this, measurer, small, lettering, backlight, isCoarse = true).block() }
        }
        val at = IntOffset((left * unit).roundToInt(), (top * unit).roundToInt())
        draw.drawImage(image, dstOffset = at, dstSize = IntSize(count * pixel, count * pixel), filterQuality = FilterQuality.None)
    }

    val ink = if (ClusterStyle.isModern) WheelColors.Ink else lerp(WheelColors.Ink, NightInk, backlight)

    val digitCentre = lettering.digitCentre

    private val shadowDrop = with(draw) { ShadowDrop.toPx() }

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
        color: Color = ink,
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
        color: Color = WheelColors.Accent,
        tail: Float = 0f,
    ) {
        val pivot = Offset(cx * unit, cy * unit)
        draw.translate(top = shadowDrop) {
            rotate(angle, pivot) {
                for (blur in ShadowLayers) {
                    drawPath(needlePath(cx, cy, length, baseWidth, tipWidth, tail, blur.toPx() / 2f), ShadowLayer)
                }
            }
        }
        draw.rotate(angle, pivot) { drawPath(needlePath(cx, cy, length, baseWidth, tipWidth, tail), color) }
    }

    /** A needle pointing up, grown by [spread] pixels on every side. */
    private fun needlePath(
        cx: Float,
        cy: Float,
        length: Float,
        baseWidth: Float,
        tipWidth: Float,
        tail: Float,
        spread: Float = 0f,
    ) = Path().apply {
        val base = baseWidth / 2f * unit + spread
        val tip = tipWidth / 2f * unit + spread
        val bottom = (cy + tail) * unit + spread
        val top = (cy - length) * unit - spread
        moveTo(cx * unit - base, bottom)
        lineTo(cx * unit - tip, top)
        lineTo(cx * unit + tip, top)
        lineTo(cx * unit + base, bottom)
        close()
    }

    /** Diagonal amber stripes filling the part of a ring between two angles. */
    fun hatch(cx: Float, cy: Float, outer: Float, length: Float, from: Float, to: Float, stripes: Int) {
        val center = Offset(cx * unit, cy * unit)
        val sweep = to - from
        val block = Path().apply {
            arcTo(Rect(center, outer * unit), from - 90f, sweep, forceMoveTo = true)
            arcTo(Rect(center, (outer - length) * unit), to - 90f, -sweep, forceMoveTo = false)
            close()
        }
        // Each stripe drops by the length of the block on its way in, so the first ones start above it.
        val height = Math.toRadians(sweep.toDouble()).toFloat() * outer
        val step = (height + length) / (stripes + 2)
        draw.clipPath(block) {
            rotate((from + to) / 2f + 90f, center) {
                for (index in 0..stripes + 2) {
                    val y = cy - height / 2f - length + index * step
                    drawLine(
                        WheelColors.Accent,
                        Offset((cx - outer) * unit, y * unit),
                        Offset((cx - outer + length) * unit, (y + length) * unit),
                        step * 0.36f * unit,
                    )
                }
            }
        }
    }

    fun hub(cx: Float, cy: Float, radius: Float) {
        val center = Offset(cx * unit, cy * unit)
        hubShadow(cx, cy, radius)
        draw.drawCircle(WheelColors.Hub, radius * unit, center)
        draw.drawCircle(WheelColors.HubBorder, radius * unit, center, style = Stroke(unit))
    }

    fun hubShadow(cx: Float, cy: Float, radius: Float) {
        val center = Offset(cx * unit, cy * unit)
        for (blur in ShadowLayers) {
            val spread = with(draw) { blur.toPx() } / 2f
            draw.drawCircle(ShadowLayer, radius * unit + spread, center + Offset(0f, shadowDrop))
        }
    }

    private fun measure(text: String, size: Float, weight: FontWeight, color: Color, lettering: Lettering) = with(draw) {
        measurer.measure(
            if (lettering == Lettering.Display) displayString(text) else AnnotatedString(text),
            TextStyle(
                textMotion = if (isCoarse) TextMotion.Animated else null,
                fontFamily = lettering.family,
                fontSize = (size * unit * lettering.scale).toSp(),
                // Android would fake a bold that the font does not have.
                fontWeight = if (lettering.hasBold) weight else FontWeight.Normal,
                fontFeatureSettings = lettering.features,
                color = color,
            ),
            softWrap = false,
            maxLines = 1,
        )
    }

    /** Draws text with its baseline at [baseline]. [align] is 0 for left, 0.5 for centred and 1 for right. A [halo] sets it off from the lines behind it, and a [glow] makes it shine. */
    fun label(
        text: String,
        x: Float,
        baseline: Float,
        size: Float,
        bold: Boolean = false,
        color: Color = ink,
        align: Float = 0.5f,
        lettering: Lettering = this.lettering,
        halo: Color? = null,
        weight: FontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        glow: Shadow? = null,
    ) {
        val layout = measure(text, size, weight, color, lettering)
        val topLeft = Offset(x * unit - layout.size.width * align, baseline * unit - layout.firstBaseline)
        if (halo != null) draw.drawText(layout, halo, topLeft, drawStyle = Stroke(3f * unit, join = StrokeJoin.Round))
        draw.drawText(layout, color, topLeft, shadow = glow.takeUnless { ClusterStyle.isSimple }, drawStyle = Fill)
    }

    /** A scale number centred on a point of the dial. */
    fun scaleLabel(
        text: String,
        cx: Float,
        cy: Float,
        radius: Float,
        angle: Float,
        size: Float,
        lettering: Lettering = this.lettering,
        halo: Color? = null,
    ) {
        val center = polar(cx, cy, radius, angle)
        label(text, center.x / unit, center.y / unit + size * lettering.digitCentre, size, lettering = lettering, halo = halo)
    }

    fun textWidth(text: String, size: Float): Float = measure(text, size, FontWeight.Medium, color = Color.Black, lettering).size.width / unit

    fun fitTextSize(text: String, size: Float, maxWidth: Float, lettering: Lettering = this.lettering): Float {
        val width = measure(text, size, FontWeight.Bold, color = Color.Black, lettering).size.width / unit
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
    face: Still? = null,
    onDraw: InstrumentScope.() -> Unit,
) {
    val lettering = if (LocalOnScreen.current) Lettering.Screen else Lettering.Text
    InstrumentCanvas(description, modifier.aspectRatio(aspectRatio), { size.width / units }, lettering, face = face, onDraw = onDraw)
}

/**
 * A canvas for an [InstrumentScope]. The [frame], drawn in pixels, and the [face] are kept as one picture, below [onDraw]
 * and the [glass]. The canvas has a layer of its own, so that a moving needle does not redraw the page around it.
 */
@Composable
internal fun InstrumentCanvas(
    description: String,
    modifier: Modifier,
    unit: DrawScope.() -> Float,
    lettering: Lettering,
    backlight: Float = 0f,
    origin: DrawScope.(unit: Float) -> Offset = { Offset.Zero },
    face: Still? = null,
    frameKeys: List<Any?> = emptyList(),
    frame: (DrawScope.() -> Unit)? = null,
    glass: DrawScope.() -> Unit = {},
    onDraw: InstrumentScope.() -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val stills = rememberStills()
    Canvas(modifier.graphicsLayer().clearAndSetSemantics { contentDescription = description }) {
        stills.restart()
        val pixels = unit()
        val start = origin(pixels)
        translate(start.x, start.y) {
            with(InstrumentScope(this, measurer, pixels, lettering, backlight, stills, start)) {
                if (face != null || frame != null) still(frameKeys + face?.keys.orEmpty(), frame ?: {}) { face?.draw?.invoke(this) }
                onDraw()
            }
        }
        glass()
    }
}

/** A round gauge sunk below the panel, behind clear glass and lit from above. */
@Composable
internal fun Dial(
    units: Float,
    description: String,
    modifier: Modifier = Modifier,
    face: Still? = null,
    onDraw: InstrumentScope.() -> Unit,
) {
    val backlight = LocalBacklight.current
    InstrumentCanvas(
        description,
        modifier.aspectRatio(1f),
        { size.width / units * FLOOR_SCALE },
        Lettering.Gauge,
        backlight,
        origin = { Offset(size.width, size.height) * ((1f - FLOOR_SCALE) / 2f) },
        face = face,
        frame = {
            drawRecess()
            drawBacklight(size.minDimension / 2f * FLOOR_SCALE, backlight)
        },
        glass = { drawGlass(size.minDimension / 2f * FLOOR_SCALE) },
        onDraw = onDraw,
    )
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
    drawCircle(DialFloor, floor)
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

/** The light that spills from the scale onto the floor of a dial at night. */
internal fun DrawScope.drawBacklight(floor: Float, backlight: Float) {
    if (backlight == 0f) return
    drawCircle(
        Brush.radialGradient(
            0.2f to Color.Transparent,
            0.85f to NightGlow.copy(alpha = 0.2f * backlight),
            1f to NightGlow.copy(alpha = 0.08f * backlight),
            center = center,
            radius = floor,
        ),
        floor,
    )
}

/** A faint reflection across the upper part of the glass. */
internal fun DrawScope.drawGlass(radius: Float) {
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

internal fun DrawScope.circlePath(radius: Float) = Path().apply { addOval(Rect(center, radius)) }

/**
 * Swings a needle from its [rest] position to [target], and on to later targets. A needle with a [full] position
 * takes part in the sweep at the start of a recording. With simple graphics, needles jump to their targets.
 */
@Composable
internal fun rememberNeedle(target: Float, rest: Float, full: Float? = null): Animatable<Float, *> {
    val needle = remember { Animatable(rest) }
    val simple = ClusterStyle.isSimple
    val sweepTo = full.takeIf { LocalNeedleSweep.current && !simple }
    LaunchedEffect(sweepTo ?: target, sweepTo != null, simple) {
        if (simple) {
            needle.snapTo(target)
        } else if (sweepTo != null) {
            needle.animateTo(sweepTo, tween(NEEDLE_SWEEP_MS, easing = FastOutSlowInEasing))
        } else {
            needle.animateTo(target, tween(durationMillis = 900, easing = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)))
        }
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
    val face = Still(scale, kmText) {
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
    }
    Dial(224f, "$kmText km in the last 30 days", modifier, face) {
        needle(112f, 112f, needle.value, 95f, 6f, 3f)
        hub(112f, 112f, 13f)
    }
}

private const val SPEED_DEGREES_PER_KMH = 1.28f
private const val SPEED_REST = -137f

private fun speedAngle(kmh: Double): Float =
    ((kmh - 120.0) * SPEED_DEGREES_PER_KMH).toFloat().coerceIn(SPEED_REST, -SPEED_REST)

/** The hatched amber block from 50 to 60 km/h, as on old Mercedes speedometers. Its ends are full-length ticks. */
private fun InstrumentScope.townMark(cx: Float, cy: Float, outer: Float, length: Float, tickWidth: Float) {
    val from = speedAngle(50.0)
    val to = speedAngle(60.0)
    tick(cx, cy, outer, length, from, tickWidth / 2f)
    tick(cx, cy, outer, length, to, tickWidth)
    hatch(cx, cy, outer - length * 0.05f, length * 0.9f, from + 1.4f, to - 1.9f, stripes = 5)
}

/** A red pointer on the dial floor, just inside the scale, at the speed limit of the current road. */
internal fun InstrumentScope.limitMark(cx: Float, cy: Float, tip: Float, size: Float, angle: Float) {
    val center = Offset(cx * unit, cy * unit)
    val pointer = Path().apply {
        moveTo(center.x, center.y - tip * unit)
        lineTo(center.x - size * 0.62f * unit, center.y - (tip - size) * unit)
        lineTo(center.x + size * 0.62f * unit, center.y - (tip - size) * unit)
        close()
    }
    draw.rotate(angle, center) {
        drawPath(pointer, Color.Black, style = Stroke(size * 0.22f * unit, join = StrokeJoin.Round))
        drawPath(pointer, WheelColors.Red)
    }
}

/** Everything the large speedometers share: the scale, the threshold marks and the odometer. */
private fun InstrumentScope.speedometerFace(thresholdsKmh: List<Double>, odometerKm: Double?) {
    for (kmh in 20..220 step 10) {
        val angle = speedAngle(kmh.toDouble())
        val major = kmh % 20 == 0
        tick(175f, 175f, 166f, if (major) 22f else 14f, angle, if (major) 6f else 3f)
        if (major) scaleLabel(kmh.toString(), 175f, 175f, 113f, angle, 23f)
    }
    townMark(175f, 175f, 166f, 22f, 6f)
    thresholdsKmh.filter { it in 20.0..220.0 }.forEach { threshold ->
        val angle = speedAngle(threshold)
        tick(175f, 175f, 141f, 9f, angle - 1.1f, 2f, WheelColors.Yellow)
        tick(175f, 175f, 141f, 9f, angle + 1.1f, 2f, WheelColors.Yellow)
    }
    if (odometerKm != null) {
        label("km", 175f, 103f, 13f)
        centeredDrums(odometerKm.toLong().toString().padStart(6, '0'), false, 111f)
    }
}

/**
 * The main speedometer. The yellow marks show the speed thresholds from
 * Settings, the red one [limitKmh], the limit of the current road.
 */
@Composable
fun Speedometer(
    speedKmh: Double,
    tripMeters: Double,
    odometerKm: Double?,
    thresholdsKmh: List<Double>,
    modifier: Modifier = Modifier,
    limitKmh: Int? = null,
) {
    val needle = rememberNeedle(speedAngle(speedKmh), SPEED_REST, full = speedAngle(220.0))
    val speedText = speedKmh.roundToInt().toString()
    val tenths = (tripMeters / 100.0).roundToLong()
    val description = buildString {
        append("Speedometer, $speedText km/h. ")
        if (odometerKm != null) append("Odometer ${odometerKm.toLong()} km, ")
        append("trip ${tenths / 10.0} km")
        if (limitKmh != null) append(". Speed limit $limitKmh km/h")
    }
    if (ClusterStyle.isW204) {
        W204Speedometer(speedKmh, tripMeters, odometerKm, thresholdsKmh, limitKmh, description, modifier)
        return
    }
    val face = Still(thresholdsKmh, odometerKm?.toLong(), limitKmh) {
        speedometerFace(thresholdsKmh, odometerKm)
        if (limitKmh != null) limitMark(175f, 175f, 143f, 14f, speedAngle(limitKmh.toDouble()))
        label("km/h", 175f, 323f, 16f)
    }
    Dial(350f, description, modifier, face) {
        still(tenths) { centeredDrums(tenths.toString().padStart(4, '0'), true, 209f) }
        label(speedText, 175f, 299f, 56f, bold = true)
        needle(175f, 175f, needle.value, 150f, 8f, 4f)
        hub(175f, 175f, 19f)
    }
}

/**
 * The main speedometer for a whole period: average speed in white, maximum speed in amber, with the total
 * distance on the odometer and the number of trips on the trip counter.
 */
@Composable
fun PeriodSpeedometer(
    averageKmh: Double,
    maximumKmh: Double,
    totalMeters: Double,
    trips: Int,
    period: String,
    thresholdsKmh: List<Double>,
    modifier: Modifier = Modifier,
) {
    val average = rememberNeedle(speedAngle(averageKmh), SPEED_REST)
    val maximum = rememberNeedle(speedAngle(maximumKmh), SPEED_REST)
    val averageText = averageKmh.roundToInt().toString()
    val maximumText = maximumKmh.roundToInt().toString()
    if (ClusterStyle.isW212) {
        W212PeriodSpeeds(averageKmh, maximumKmh, totalMeters, trips, modifier)
        return
    }
    if (ClusterStyle.isR50) {
        R50PeriodSpeeds(averageKmh, maximumKmh, totalMeters, trips, modifier)
        return
    }
    if (ClusterStyle.isModern) {
        ModernPeriodSpeeds(averageKmh, maximumKmh, totalMeters, trips, thresholdsKmh, modifier)
        return
    }
    val totalKm = totalMeters / 1_000.0
    val tripsLabel = if (trips == 1) "trip" else "trips"
    val description = "Average speed $averageText km/h, maximum speed $maximumText km/h. " +
        "Total distance ${totalKm.toLong()} km, $trips $tripsLabel"
    if (ClusterStyle.isW204) {
        W204PeriodSpeedometer(
            averageKmh,
            maximumKmh,
            totalMeters,
            "$trips $tripsLabel",
            period,
            thresholdsKmh,
            description,
            modifier,
        )
        return
    }
    if (ClusterStyle.isW220) {
        W220PeriodSpeedometer(averageKmh, maximumKmh, totalMeters, trips, thresholdsKmh, description, modifier)
        return
    }
    if (ClusterStyle.isW206) {
        W206PeriodSpeedometer(averageKmh, maximumKmh, totalMeters, "$trips $tripsLabel", thresholdsKmh, description, modifier)
        return
    }
    val face = Still(thresholdsKmh, totalKm.toLong(), trips, averageText, maximumText) {
        speedometerFace(thresholdsKmh, totalKm)
        centeredDrums(trips.toString().padStart(4, '0'), false, 209f)
        label(tripsLabel, 175f, 252f, 13f)
        label(averageText, 139f, 291f, 36f, bold = true)
        label("avg", 139f, 307f, 13f)
        label(maximumText, 211f, 291f, 36f, bold = true, color = WheelColors.Accent)
        label("max", 211f, 307f, 13f, color = WheelColors.Accent)
        label("km/h", 175f, 325f, 14f)
    }
    Dial(350f, description, modifier, face) {
        needle(175f, 175f, average.value, 142f, 7f, 3.5f, WheelColors.Ink)
        needle(175f, 175f, maximum.value, 150f, 8f, 4f)
        hub(175f, 175f, 19f)
    }
}

private fun InstrumentScope.centeredDrums(text: String, lastIsTenths: Boolean, top: Float) {
    val width = text.length * (DrumSize.Small.cellWidth.value + 1.5f) - 1.5f
    drums(text, lastIsTenths, 175f - width / 2f, top)
}

/** The small speedometer shown under the live map. */
@Composable
fun CompactSpeedometer(speedKmh: Double, modifier: Modifier = Modifier, limitKmh: Int? = null) {
    val needle = rememberNeedle(speedAngle(speedKmh), SPEED_REST, full = speedAngle(220.0))
    val limit = limitKmh?.let { ". Speed limit $it km/h" }.orEmpty()
    val face = Still(limitKmh) {
        for (kmh in 20..220 step 10) {
            val angle = speedAngle(kmh.toDouble())
            val major = kmh % 40 == 20
            tick(83f, 83f, 78f, if (major) 11f else if (kmh % 20 == 0) 8f else 5f, angle, if (major) 3.5f else 1.5f)
            if (major) scaleLabel(kmh.toString(), 83f, 83f, 52f, angle, 14f)
        }
        townMark(83f, 83f, 78f, 11f, 3.5f)
        if (limitKmh != null) limitMark(83f, 83f, 66.5f, 8.5f, speedAngle(limitKmh.toDouble()))
        label("km/h", 83f, 141f, 13f)
    }
    Dial(166f, "Speedometer, ${speedKmh.roundToInt()} km/h$limit", modifier, face) {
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
    val elevationNeedle = rememberNeedle(elevationAngle, -72f, full = 60f)
    val accuracyNeedle = rememberNeedle(accuracyAngle, -60f, full = 60f)
    val description = if (accuracyMeters == null) {
        "No GPS signal"
    } else {
        listOfNotNull(
            elevationMeters?.let { "Elevation ${it.roundToInt()} m" },
            "GPS accuracy ${accuracyMeters.roundToInt()} m",
        ).joinToString(", ")
    }
    if (ClusterStyle.isW204) {
        W204ElevationDial(elevationMeters, accuracyMeters, description, modifier)
        return
    }
    val face = Still(base, elevationMeters == null) {
        for (index in 0..4) {
            val major = index % 2 == 0
            tick(83f, 70f, 58f, if (major) 9f else 6f, -60f + index * 30f, if (major) 3f else 2f)
        }
        if (elevationMeters != null) {
            label(base.toInt().toString(), 50f, 56f, 13f)
            label((base + 100.0).toInt().toString(), 116f, 56f, 13f)
        }
        for (index in 0..4) {
            tick(83f, 136f, 40f, 7f, -60f + index * 30f, 2.5f, if (index == 0) WheelColors.RedZone else ink)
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
    }
    Dial(166f, description, modifier, face) {
        needle(83f, 70f, elevationNeedle.value, 51f, 4f, 2f)
        hub(83f, 70f, 7f)
        needle(83f, 136f, accuracyNeedle.value, 35f, 4f, 2f)
        hub(83f, 136f, 7f)
    }
}

/** Elapsed time as a stopwatch: minutes in amber, seconds in white. */
@Composable
fun ElapsedDial(elapsedSeconds: Long, modifier: Modifier = Modifier) {
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    val description = "Elapsed time $minutes minutes $seconds seconds"
    if (ClusterStyle.isW204) {
        W204ElapsedDial(elapsedSeconds, description, modifier)
        return
    }
    if (ClusterStyle.isW206) {
        W206ElapsedDial(elapsedSeconds, description, modifier)
        return
    }
    val face = Still {
        for (index in 0 until 60) {
            val major = index % 5 == 0
            tick(83f, 83f, 78f, if (major) 11f else 5f, index * 6f, if (major) 3.5f else 1f)
        }
        listOf("60", "15", "30", "45").forEachIndexed { index, text ->
            scaleLabel(text, 83f, 83f, 54f, index * 90f, 15f)
        }
    }
    Dial(166f, description, modifier, face) {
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
    if (ClusterStyle.isW204) {
        W204TripSpeedDial(
            scale,
            angle(averageKmh),
            angle(replayKmh ?: maximumKmh),
            replaying = replayKmh != null,
            description,
            modifier,
        )
        return
    }
    if (ClusterStyle.isW212) {
        W212TripSpeedDial(scale, averageKmh, maximumKmh, replayKmh, description, modifier)
        return
    }
    if (ClusterStyle.isR50) {
        R50TripSpeedDial(scale, averageKmh, maximumKmh, replayKmh, description, modifier)
        return
    }
    if (ClusterStyle.isModern) {
        ModernTripSpeedDial(scale, averageKmh, maximumKmh, replayKmh, description, modifier)
        return
    }
    if (ClusterStyle.isW220) {
        W220TripSpeedDial(scale, averageKmh, maximumKmh, replayKmh, description, modifier)
        return
    }
    if (ClusterStyle.isW206) {
        W206TripSpeedDial(scale, averageKmh, maximumKmh, replayKmh, description, modifier)
        return
    }
    val face = Still(scale) {
        for (index in 0..16) {
            val major = index % 4 == 0
            tick(85f, 85f, 79f, if (major) 11f else 6f, -120f + index * 15f, if (major) 3.5f else 1.5f)
        }
        listOf(0, scale / 2, scale).forEachIndexed { index, value ->
            scaleLabel(value.toString(), 85f, 85f, 54f, -120f + index * 120f, 15f)
        }
        label("km/h", 85f, 147f, 13f)
    }
    Dial(170f, description, modifier, face) {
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
    if (ClusterStyle.isW204) {
        W204StartHourDial(tripsByHour, busiest, description, modifier)
        return
    }
    if (ClusterStyle.isW212) {
        W212StartHourDial(tripsByHour, busiest, description, modifier)
        return
    }
    if (ClusterStyle.isR50) {
        R50StartHourDial(tripsByHour, busiest, description, modifier)
        return
    }
    if (ClusterStyle.isModern) {
        ModernStartHourDial(tripsByHour, busiest, description, modifier)
        return
    }
    if (ClusterStyle.isW220) {
        W220StartHours(tripsByHour, busiest, description, modifier)
        return
    }
    if (ClusterStyle.isW206) {
        W206StartHourDial(tripsByHour, busiest, description, modifier)
        return
    }
    Dial(224f, description, modifier) {
        for (hour in 0 until 24) {
            val angle = hour * 15f
            val major = hour % 6 == 0
            tick(112f, 112f, 106f, if (major) 10f else 5f, angle, if (major) 3.5f else 1.5f)
            if (major) scaleLabel(hour.toString(), 112f, 112f, 84f, angle, 16f)
            if (tripsByHour[hour] > 0) {
                val length = 45f * tripsByHour[hour] / max
                tick(112f, 112f, 29f + length, length, angle, 8f, if (hour == busiest) WheelColors.Accent else WheelColors.Ink)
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
