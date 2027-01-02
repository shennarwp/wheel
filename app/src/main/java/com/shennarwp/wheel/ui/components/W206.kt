package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.FigureFont
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

// Parts that only the W206 design has: the blue horizon, fluted digital dials, wide figures and the glass key bar.

internal val NeedleRed = Color(0xFFFF3355)
private val FluteRed = Color(0xFFFF4A68)
private val FluteGrey = Color(0xFF9DB7DD)
private val RimWhite = Color(0xFFDCE4EE)
private val Halo = Color(0xFF050A16)
private val SoftInk = Color(0xFFD5E1F2)
private val PaleBlue = Color(0xFFCFE5FF)
private val DimBlue = Color(0xFF2C4A7C)
private val KeyLine = Color(0xFF596272)
private val KeyOutline = Color(0xFFDCE6F4)

// Backgrounds

/** True on pages with the blue glow at the bottom of the screen: those with tabs, and the recording. */
internal val LocalPageGlow = compositionLocalOf { false }

/**
 * The night sky behind every page. It is painted for the whole window wherever it is used, so that a page, the tabs
 * below it and a row sliding over others all line up.
 */
@Composable
internal fun Modifier.nightBackground(): Modifier {
    val glow = LocalPageGlow.current
    var position by remember { mutableStateOf(Offset.Zero) }
    var window by remember { mutableStateOf(Size.Zero) }
    return onGloballyPositioned {
        position = it.positionInRoot()
        window = it.findRootCoordinates().size.toSize()
    }.drawBehind {
        clipRect {
            translate(-position.x, -position.y) {
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0xFF020409),
                        0.55f to Color(0xFF040A17),
                        1f to Color(0xFF071530),
                        endY = window.height,
                    ),
                    size = window,
                )
                if (glow && window.width > 0f) drawGlow(window)
            }
        }
    }
}

private fun DrawScope.drawGlow(window: Size) {
    val center = Offset(window.width / 2f, window.height * 1.03f)
    val reach = window.width * 0.95f
    scale(1f, window.height * 0.3f / reach, center) {
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFF3E8FD9),
                0.32f to Color(0xFF1A56A3),
                0.62f to Color(0xBF0D2E62),
                1f to Color(0x00050C1C),
                center = center,
                radius = reach,
            ),
            reach,
            center,
        )
    }
}

/** Distances of the grid lines below the horizon, wider apart the closer they are. */
private val GridRows = listOf(0, 5, 12, 23, 38, 60, 92, 139, 207)

/**
 * A glowing horizon over a grid, level with the share [at] of the height of the content in front of it. It reaches
 * over the page margins to the edges of the screen, or fades out at both ends of a landscape column.
 */
@Composable
internal fun Modifier.horizon(above: Dp = 190.dp, below: Dp = 230.dp, at: Float = 0.5f): Modifier {
    val fades = isLandscape()
    return drawBehind {
        val level = size.height * at
        val area = Rect(-20.dp.toPx(), level - above.toPx(), size.width + 20.dp.toPx(), level + below.toPx())
        if (fades) drawIntoCanvas { it.saveLayer(area, Paint()) }
        drawHorizon(area, level)
        if (fades) {
            val edge = 60.dp.toPx() / area.width
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Transparent,
                    edge to Color.Black,
                    1f - edge to Color.Black,
                    1f to Color.Transparent,
                    startX = area.left,
                    endX = area.right,
                ),
                area.topLeft,
                area.size,
                blendMode = BlendMode.DstIn,
            )
            drawIntoCanvas { it.restore() }
        }
    }
}

private fun DrawScope.drawHorizon(area: Rect, level: Float) {
    drawRect(
        Brush.verticalGradient(
            0.25f to Color(0x0002050B),
            0.72f to Color(0xFF0D3B86),
            0.95f to Color(0xFF4C8EDC),
            1f to Color(0xFFA9CBF2),
            startY = area.top,
            endY = level,
        ),
        area.topLeft,
        Size(area.width, level - area.top),
    )
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF1D57B4),
            0.5f to Color(0xFF12388A),
            1f to Color(0x00050B18),
            startY = level,
            endY = area.bottom,
        ),
        Offset(area.left, level),
        Size(area.width, area.bottom - level),
    )
    val line = Brush.verticalGradient(listOf(Color(0x808FBCF5), Color(0x008FBCF5)), startY = level, endY = area.bottom)
    val middle = area.center.x
    val gap = 13.dp.toPx()
    val width = 0.8.dp.toPx()
    clipRect(area.left, level, area.right, area.bottom) {
        val count = (area.width / 2f / gap).toInt()
        for (index in -count..count) {
            // Every line runs towards the same point above the horizon.
            drawLine(line, Offset(middle + index * gap, level), Offset(middle + index * gap * 7.08f, area.bottom), width)
        }
        for (row in GridRows) {
            val y = level + row.dp.toPx()
            if (y < area.bottom) drawLine(line, Offset(area.left, y), Offset(area.right, y), width)
        }
    }
}

// Dials

/** The scale of every W206 dial runs from -[SWEEP] to [SWEEP] degrees. */
private const val SWEEP = 126f
private const val FLUTES = 90

/** How far the red light reaches back from the needle, in degrees. It fades out on the way. */
private const val TRAIL = 82f

@Composable
private fun W206Dial(units: Float, description: String, modifier: Modifier, onDraw: InstrumentScope.() -> Unit) =
    InstrumentCanvas(description, modifier.aspectRatio(1f), { size.width / units }, Lettering.Wide, onDraw = onDraw)

/** A dark disc with fine flutes along the scale. The [needle] trails a red light over them, and lights a little ahead. */
private fun InstrumentScope.flutedFace(c: Float, radius: Float, needle: Float) {
    val center = Offset(c * unit, c * unit)
    val r = radius * unit
    val box = Offset(center.x - r, center.y - r)
    val boxSize = Size(2 * r, 2 * r)
    draw.drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF0B1B3A),
            0.55f to Color(0xFF050A16),
            1f to Color(0xFF020306),
            center = center + Offset(0f, r * 0.24f),
            radius = r * 1.2f,
        ),
        r,
        center,
    )
    val trail = (needle + SWEEP).coerceIn(0f, TRAIL)
    val glow = Brush.radialGradient(0.55f to Color(0x00D9143C), 1f to Color(0x80E0183F), center = center, radius = r)
    fun wedge(from: Float, sweep: Float, alpha: Float) =
        draw.drawArc(glow, from - 90f, sweep, useCenter = true, topLeft = box, size = boxSize, alpha = alpha)
    // Wedges of growing width on top of each other fade out smoothly.
    val layers = if (ClusterStyle.isSimple) 8 else 16
    if (trail > 0f) for (layer in 1..layers) {
        val reach = trail * (layer / layers.toFloat()).pow(1.5f)
        wedge(needle - reach, reach, 2.08f / layers)
    }
    for (layer in 1..3) wedge(needle, layer * 3f, 0.16f)
    val grey = Brush.radialGradient(0.42f to FluteGrey.copy(alpha = 0f), 1f to FluteGrey.copy(alpha = 0.62f), center = center, radius = r)
    val red = Brush.radialGradient(0.4f to NeedleRed.copy(alpha = 0f), 1f to FluteRed, center = center, radius = r)
    fun flutes(angles: List<Float>, brush: Brush, width: Float, alpha: Float) = draw.drawPoints(
        angles.flatMap { listOf(polar(c, c, radius * 0.45f, it), polar(c, c, radius * 0.95f, it)) },
        PointMode.Lines,
        brush,
        width * unit,
        alpha = alpha,
    )
    // The grey light of the flutes goes down where the needle has passed, and out where they are red.
    val (passed, ahead) = List(FLUTES + 1) { -SWEEP + it * 2 * SWEEP / FLUTES }.partition { it < needle }
    val (dark, lit) = passed.partition { needle - it >= TRAIL }
    flutes(ahead, grey, 1f, 1f)
    flutes(dark, grey, 1f, 0.3f)
    for (angle in lit) {
        val distance = (needle - angle) / TRAIL
        flutes(listOf(angle), grey, 1f, 0.3f * distance)
        flutes(listOf(angle), red, 1.3f, (1f - distance).pow(0.8f))
    }
    val rim = Stroke((1f + radius * 0.008f) * unit)
    draw.drawCircle(RimWhite, r, center, style = rim)
    for (layer in 1..8) {
        val reach = minOf(layer * 5.5f, trail)
        draw.drawArc(FluteRed.copy(alpha = 0.3f), needle - reach - 90f, reach, useCenter = false, topLeft = box, size = boxSize, style = rim)
    }
}

private fun InstrumentScope.scaleTick(c: Float, radius: Float, angle: Float, major: Boolean) =
    tick(c, c, radius - 2f, radius * if (major) 0.085f else 0.05f, angle, if (major) 2.6f else 1.8f, Color.White)

private fun InstrumentScope.scaleNumber(text: String, c: Float, radius: Float, angle: Float, size: Float) =
    scaleLabel(text, c, c, radius * 0.735f, angle, size, halo = Halo)

/** A thin red pointer that ends in a bright star on the rim. */
private fun InstrumentScope.starNeedle(c: Float, radius: Float, angle: Float) {
    val center = Offset(c * unit, c * unit)
    val tip = center.y - radius * unit
    val pointer = Path().apply {
        moveTo(center.x - 0.7f * unit, center.y)
        lineTo(center.x - radius * 0.0125f * unit, tip)
        lineTo(center.x + radius * 0.0125f * unit, tip)
        lineTo(center.x + 0.7f * unit, center.y)
        close()
    }
    draw.rotate(angle, center) {
        drawPath(
            pointer,
            Brush.verticalGradient(
                0f to Color(0xFFFFB3C0),
                0.6f to Color(0xFFFF3A5C),
                1f to Color(0x40FF2F52),
                startY = tip,
                endY = center.y,
            ),
        )
        drawStar(Offset(center.x, tip), radius * 0.08f * unit)
    }
}

/** A white glint with four points, each [reach] long. */
private fun DrawScope.drawStar(center: Offset, reach: Float, height: Float = reach) {
    val waist = reach * 0.14f
    val star = Path().apply {
        moveTo(center.x - reach, center.y)
        lineTo(center.x - waist, center.y - waist)
        lineTo(center.x, center.y - height)
        lineTo(center.x + waist, center.y - waist)
        lineTo(center.x + reach, center.y)
        lineTo(center.x + waist, center.y + waist)
        lineTo(center.x, center.y + height)
        lineTo(center.x - waist, center.y + waist)
        close()
    }
    drawPath(star, Color.White)
}

/** A green line outside the rim, from the average to an arrow at the maximum. */
private fun InstrumentScope.maximumArc(c: Float, radius: Float, from: Float, to: Float) {
    val outside = radius + 4.5f
    if (to > from) {
        draw.drawArc(
            WheelColors.Green,
            from - 90f,
            to - from,
            useCenter = false,
            topLeft = Offset((c - outside) * unit, (c - outside) * unit),
            size = Size(2 * outside * unit, 2 * outside * unit),
            style = Stroke(3f * unit),
        )
    }
    val size = 5f + radius * 0.07f
    rimPointer(c, outside + 1.5f, size, to, WheelColors.Green)
}

/** A triangle pointing at the centre. Its base lies [outside] the rim. */
private fun InstrumentScope.rimPointer(c: Float, outside: Float, size: Float, angle: Float, color: Color) {
    val center = Offset(c * unit, c * unit)
    val pointer = Path().apply {
        moveTo(center.x, center.y - (outside - size) * unit)
        lineTo(center.x - size * 0.62f * unit, center.y - outside * unit)
        lineTo(center.x + size * 0.62f * unit, center.y - outside * unit)
        close()
    }
    draw.rotate(angle, center) { drawPath(pointer, color) }
}

private fun InstrumentScope.note(text: String, x: Float, baseline: Float, size: Float = 14f, color: Color = SoftInk) =
    label(text, x, baseline, size, color = color, lettering = Lettering.Text)

/** Town speeds take up most of the scale, as in the car. */
private fun w206SpeedAngle(kmh: Double): Float =
    (if (kmh <= 100.0) -SWEEP + 1.4 * kmh else 14.0 + 0.7 * (kmh - 100.0)).toFloat().coerceIn(-SWEEP, SWEEP)

private val SpeedNumbers = listOf(0, 20, 40, 60, 80, 100, 140, 180, 220, 260)

private fun InstrumentScope.speedScale(c: Float, radius: Float, thresholdsKmh: List<Double>) {
    for (kmh in (0..100 step 10) + (120..260 step 20)) {
        scaleTick(c, radius, w206SpeedAngle(kmh.toDouble()), major = kmh in SpeedNumbers)
    }
    thresholdsKmh.filter { it in 0.0..260.0 }.forEach {
        tick(c, c, radius - 2.5f, radius * 0.085f, w206SpeedAngle(it), 4f, NeedleRed)
    }
}

private fun InstrumentScope.speedNumbers(c: Float, radius: Float, size: Float) =
    SpeedNumbers.forEach { scaleNumber(it.toString(), c, radius, w206SpeedAngle(it.toDouble()), size) }

/**
 * The large dial of the recording page. The speed itself stands above it. The four bars at the bottom show how good
 * the GPS signal is, in the place of the fuel gauge. A road sign shows the speed limit. In a replay, the dial
 * [showsSpeed] itself, and an unknown accuracy does not mean that there was no signal.
 */
@Composable
internal fun W206SpeedDial(
    speedKmh: Double,
    accuracyMeters: Double?,
    thresholdsKmh: List<Double>,
    limitKmh: Int?,
    modifier: Modifier = Modifier,
    showsSpeed: Boolean = false,
) {
    val needle = rememberNeedle(w206SpeedAngle(speedKmh), -SWEEP, full = SWEEP)
    val description = buildString {
        append("Speedometer, ${speedKmh.roundToInt()} km/h")
        if (accuracyMeters != null) append(". GPS accuracy ${accuracyMeters.roundToInt()} m") else if (!showsSpeed) append(". No GPS signal")
        if (limitKmh != null) append(". Speed limit $limitKmh km/h")
    }
    W206Dial(356f, description, modifier) {
        val c = 178f
        val radius = 171f
        flutedFace(c, radius, needle.value)
        still(thresholdsKmh, accuracyMeters) {
            speedScale(c, radius, thresholdsKmh)

            val bars = when {
                accuracyMeters == null -> 0
                accuracyMeters <= 5.0 -> 4
                accuracyMeters <= 10.0 -> 3
                accuracyMeters <= 20.0 -> 2
                else -> 1
            }
            for (index in 0 until 4) {
                draw.drawArc(
                    if (index < bars) Color.White else DimBlue,
                    124f - index * 17.5f,
                    -15.5f,
                    useCenter = false,
                    topLeft = Offset((c - radius) * unit, (c - radius) * unit),
                    size = Size(2 * radius * unit, 2 * radius * unit),
                    style = Stroke(6f * unit),
                )
            }
            label("0", 83f, 299f, 15.4f)
            label("1", 273f, 299f, 15.4f)
            if (accuracyMeters == null && showsSpeed) return@still
            gpsSymbol(142f, 289f, if (accuracyMeters == null) WheelColors.Warning else Color.White)
            if (accuracyMeters == null) {
                note("No signal", 160f, 294f, 15f, WheelColors.Warning, align = 0f)
            } else {
                label("± ${accuracyMeters.roundToInt()} m", 162f, 295f, 17f, align = 0f)
            }
        }

        starNeedle(c, radius, needle.value)
        still(limitKmh) {
            speedNumbers(c, radius, 22f)
            if (limitKmh != null) {
                rimPointer(c, radius + 8f, 15f, w206SpeedAngle(limitKmh.toDouble()), NeedleRed)
                limitSign(c, 224f, 23f, limitKmh)
            }
        }
        if (showsSpeed) label(speedKmh.roundToInt().toString(), c, 262f, 52f)
    }
}

/** The small speedometer for maps. In its middle is the speed itself, or the speed limit where the speed stands above it. */
@Composable
internal fun W206CompactSpeedometer(speedKmh: Double, modifier: Modifier, showsSpeed: Boolean = true, limitKmh: Int? = null) {
    val needle = rememberNeedle(w206SpeedAngle(speedKmh), -SWEEP, full = SWEEP)
    val speed = speedKmh.roundToInt().toString()
    val description = "Speedometer, $speed km/h" + limitKmh?.let { ". Speed limit $it km/h" }.orEmpty()
    W206Dial(190f, description, modifier) {
        val c = 95f
        val radius = 86f
        flutedFace(c, radius, needle.value)
        still { speedScale(c, radius, emptyList()) }
        starNeedle(c, radius, needle.value)
        still(limitKmh, showsSpeed) {
            for (kmh in listOf(0, 40, 80, 140, 220)) scaleNumber(kmh.toString(), c, radius - 3f, w206SpeedAngle(kmh.toDouble()), 16f)
            if (showsSpeed) note("km/h", c, 160f)
            if (limitKmh != null) {
                rimPointer(c, radius + 6f, 10f, w206SpeedAngle(limitKmh.toDouble()), NeedleRed)
                if (!showsSpeed) limitSign(c, 135f, 20f, limitKmh)
            }
        }
        if (showsSpeed) label(speed, c, 141f, 34f)
    }
}

private fun InstrumentScope.note(text: String, x: Float, baseline: Float, size: Float, color: Color, align: Float) =
    label(text, x, baseline, size, color = color, align = align, lettering = Lettering.Text)

private fun InstrumentScope.gpsSymbol(x: Float, y: Float, color: Color) {
    val center = Offset(x * unit, y * unit)
    draw.drawCircle(color, 5.5f * unit, center, style = Stroke(1.7f * unit))
    for (angle in 0 until 360 step 90) tick(x, y, 10f, 4f, angle.toFloat(), 1.7f, color)
}

/** A round road sign: black on white in a red ring. */
private fun InstrumentScope.limitSign(x: Float, y: Float, radius: Float, limitKmh: Int) {
    val center = Offset(x * unit, y * unit)
    draw.drawCircle(Color.White, radius * unit, center)
    draw.drawCircle(Color(0xFFD9142F), (radius - 2.8f) * unit, center, style = Stroke(5f * unit))
    val text = limitKmh.toString()
    val size = if (text.length > 2) radius * 0.72f else radius * 0.92f
    label(text, x, y + size * Lettering.Text.digitCentre, size, bold = true, color = Color.Black, lettering = Lettering.Text)
}

@Composable
internal fun W206PeriodSpeedometer(
    averageKmh: Double,
    maximumKmh: Double,
    totalMeters: Double,
    trips: String,
    thresholdsKmh: List<Double>,
    description: String,
    modifier: Modifier,
) {
    val average = rememberNeedle(w206SpeedAngle(averageKmh), -SWEEP)
    val maximum = rememberNeedle(w206SpeedAngle(maximumKmh), -SWEEP)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().horizon(), contentAlignment = Alignment.Center) {
            W206Dial(322f, description, Modifier.fillMaxWidth(0.92f)) {
                val c = 161f
                val radius = 150f
                flutedFace(c, radius, average.value)
                still(thresholdsKmh) { speedScale(c, radius, thresholdsKmh) }
                maximumArc(c, radius, average.value, maximum.value)
                starNeedle(c, radius, average.value)
                still { speedNumbers(c, radius, 20f) }
                label("km/h", c, 107f, 14.4f)
                label(averageKmh.roundToInt().toString(), 123f, 209f, 32f)
                label(maximumKmh.roundToInt().toString(), 199f, 209f, 32f, color = WheelColors.Green)
                note("avg", 123f, 229f)
                note("max", 199f, 229f)
            }
        }
        FigureStack(oneDecimal(totalMeters / 1_000.0), trips, 24f, 16f, Modifier.padding(top = 4.dp).fillMaxWidth(0.72f))
    }
}

/** Distance of the last 30 days, with the total below the dial. */
@Composable
internal fun W206DistanceDial(meters: Double, trips: Int, modifier: Modifier = Modifier) {
    val km = meters / 1_000.0
    val scale = roundScale(km)
    val needle = rememberNeedle((-SWEEP + 2 * SWEEP * km / scale).toFloat(), -SWEEP)
    val tripsText = if (trips == 1) "1 trip" else "$trips trips"
    W206Dial(300f, "${oneDecimal(km)} km and $tripsText in the last 30 days", modifier) {
        val c = 150f
        val radius = 143f
        flutedFace(c, radius, needle.value)
        still { for (index in 0..20) scaleTick(c, radius, -SWEEP + index * SWEEP / 10f, major = index % 4 == 0) }
        starNeedle(c, radius, needle.value)
        still(scale) {
            for (index in 0..5) {
                val text = (scale * index / 5).roundToInt().toString()
                scaleNumber(text, c, radius, -SWEEP + index * 2 * SWEEP / 5, if (text.length > 4) 15f else 18f)
            }
        }
        label("km", c, 107f, 13f)
        val text = oneDecimal(km)
        label(text, c, 198f, fitTextSize(text, 36f, 140f))
        note("last 30 days", c, 240f)
        label(tripsText, c, 263f, 15f)
    }
}

@Composable
internal fun W206TripSpeedDial(
    scale: Int,
    averageKmh: Double,
    maximumKmh: Double,
    replayKmh: Double?,
    description: String,
    modifier: Modifier,
) {
    fun angle(kmh: Double) = (-SWEEP + 2 * SWEEP * (kmh / scale).coerceIn(0.0, 1.0)).toFloat()
    val needle = rememberNeedle(angle(replayKmh ?: averageKmh), -SWEEP)
    val maximum = rememberNeedle(angle(maximumKmh), -SWEEP)
    W206Dial(152f, description, modifier) {
        val c = 76f
        val radius = 66f
        flutedFace(c, radius, needle.value)
        still { for (index in 0..16) scaleTick(c, radius, -SWEEP + index * SWEEP / 8f, major = index % 4 == 0) }
        maximumArc(c, radius, needle.value, maximum.value)
        starNeedle(c, radius, needle.value)
        still(scale) { for (index in 0..4) scaleNumber((scale * index / 4).toString(), c, radius - 2f, -SWEEP + index * SWEEP / 2f, 14f) }
        label("km/h", c, 112f, 12f)
    }
}

/** Elapsed time, on an arc that fills once an hour. */
@Composable
internal fun W206ElapsedDial(elapsedSeconds: Long, description: String, modifier: Modifier) {
    val needle = rememberNeedle(-140f + elapsedSeconds % 3600 * 280f / 3600f, -140f, full = 140f)
    W206Dial(140f, description, modifier) {
        val center = Offset(70f * unit, 70f * unit)
        draw.drawCircle(Color(0xD1071227), 67f * unit, center)
        draw.drawCircle(RimWhite, 67f * unit, center, style = Stroke(1.8f * unit))
        fun arc(color: Color, sweep: Float) = draw.drawArc(
            color,
            130f,
            sweep,
            useCenter = false,
            topLeft = Offset(11f * unit, 11f * unit),
            size = Size(118f * unit, 118f * unit),
            style = Stroke(4f * unit),
        )
        arc(DimBlue, 280f)
        arc(Color.White, needle.value + 140f)
        draw.rotate(needle.value, center) { drawStar(Offset(center.x, 11f * unit), 11f * unit) }
        val text = formatDuration(elapsedSeconds.toDouble())
        label(text, 70f, 76f, fitTextSize(text, 24f, 92f))
        note("Elapsed", 70f, 96f)
        label("0", 42f, 124f, 11f)
        label("60", 98f, 124f, 11f)
    }
}

/** Trips by start hour as rays around a 24-hour dial. */
@Composable
internal fun W206StartHourDial(tripsByHour: List<Int>, busiest: Int, description: String, modifier: Modifier) {
    val max = tripsByHour.max()
    W206Dial(144f, description, modifier) {
        val c = 72f
        val center = Offset(c * unit, c * unit)
        draw.drawCircle(Color(0xFF040A17), 69f * unit, center)
        draw.drawCircle(RimWhite, 69f * unit, center, style = Stroke(1.8f * unit))
        tripsByHour.forEachIndexed { hour, count ->
            val color = when {
                count == 0 -> Color(0xFF4A5F80)
                hour == busiest -> NeedleRed
                else -> WheelColors.Route
            }
            val length = if (count == 0) 2f else 3f + 31f * count / max
            for (step in -1..1) tick(c, c, 65.5f, length, hour * 15f + step * 5f, 2.6f, color)
        }
        for (hour in 0 until 24 step 6) scaleLabel(hour.toString(), c, c, 21.4f, hour * 15f, 14f)
    }
}

private fun oneDecimal(value: Double) = String.format(Locale.ROOT, "%.1f", value)

// Figures

/** A value in the wide slanted figures of the car. */
@Composable
internal fun WideFigure(text: String, size: Float, modifier: Modifier = Modifier, color: Color = WheelColors.Ink) {
    Text(
        text,
        modifier,
        style = TextStyle(
            fontFamily = FigureFont,
            fontSize = size.sp,
            lineHeight = (size * 1.05f).sp,
            // The font has tall margins. Without this, single lines keep them.
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            color = color,
            fontFeatureSettings = "tnum",
        ),
        maxLines = 1,
        softWrap = false,
    )
}

/** Kilometres in large figures over a red line, with [below] under it. */
@Composable
internal fun FigureStack(
    kilometres: String,
    below: String?,
    size: Float,
    belowSize: Float,
    modifier: Modifier = Modifier,
    description: String = listOfNotNull("$kilometres km", below).joinToString(", "),
) {
    Column(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WideFigure(kilometres, size)
        LinedUnit("km", NeedleRed, 0.4f, WheelType.Caption.copy(fontWeight = FontWeight.Medium))
        if (below != null) {
            Text(
                below,
                style = WheelType.Body.copy(
                    fontSize = belowSize.sp,
                    lineHeight = (belowSize * 1.4f).sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/** A unit between two lines that fade away from it. */
@Composable
private fun LinedUnit(unit: String, color: Color, solidFrom: Float, style: TextStyle) {
    val clear = color.copy(alpha = 0f)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(0f to clear, solidFrom to color, 1f to color)))
        Text(unit, style = style, maxLines = 1)
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(0f to color, 1f - solidFrom to color, 1f to clear)))
    }
}

/**
 * The speed at the top of the recording page with the lamps around it. In a [compact] header all are beside the speed.
 * The low beam has its place near the dial otherwise.
 */
@Composable
internal fun SpeedHeader(speedKmh: Double, lamps: StatusTellTales?, compact: Boolean, back: @Composable () -> Unit) {
    val labels = remember { TellTaleLabels() }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            // The recording lamp lies closely above the figures.
            val top = if (compact) 0.dp else 21.dp
            WideFigure(
                speedKmh.roundToInt().toString(),
                if (compact) 50f else 54f,
                Modifier.align(Alignment.Center).padding(top = top).clearAndSetSemantics {},
            )
            if (lamps == null) {
                Box(Modifier.align(Alignment.CenterStart)) { back() }
            } else {
                val shown = if (compact) {
                    listOf(lamps.recording to -124, lamps.gps to -82, lamps.start to 82, lamps.lowBeam to 124)
                } else {
                    listOf(lamps.gps to -96, lamps.start to 96)
                }
                shown.forEachIndexed { index, (lamp, x) ->
                    W206Lamp(lamp, index, labels, Modifier.align(Alignment.Center).padding(top = top).offset(x = x.dp).size(42.dp, 44.dp))
                }
                if (!compact) {
                    W206Lamp(lamps.recording, shown.size, labels, Modifier.align(Alignment.TopCenter).size(48.dp, 30.dp), size = 25.dp)
                }
            }
        }
        LinedUnit("km/h", PaleBlue, 0.6f, TextStyle(fontFamily = FigureFont, fontSize = 14.sp, lineHeight = 16.sp, color = WheelColors.Ink))
    }
}

/** The odometer of a vehicle over the horizon, with what Wheel has logged below it. */
@Composable
internal fun W206Odometer(km: Long, logged: String, trips: String, modifier: Modifier) {
    val above = 74.dp
    val below = 90.dp
    Box(
        modifier.fillMaxWidth().height(above + below).horizon(above, below, at = above / (above + below)),
        contentAlignment = Alignment.TopCenter,
    ) {
        FigureStack(
            km.toString(),
            "$logged, $trips",
            42f,
            17f,
            Modifier.padding(top = 24.dp).fillMaxWidth(0.86f),
            description = "Odometer $km km. $logged, $trips",
        )
    }
}

/** The shape of a route as a glowing line. */
internal fun DrawScope.drawGlowingRoute(path: Path) {
    drawPath(path, Color(0x8C1E6FE0), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color(0xFFD3E7FF), style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Lets a photo sink into the page at the bottom, and darkens it at the top, where keys lie over it. */
internal fun Modifier.photoFade(): Modifier = drawWithContent {
    drawContent()
    drawRect(
        Brush.verticalGradient(
            0f to Color(0x8C030711),
            0.3f to Color(0x00030711),
            0.72f to Color(0x00030711),
            1f to Color(0xFF030813),
        ),
    )
}

// Keys

/** The silver around a glass panel. */
internal val GlassFrame = Brush.verticalGradient(
    0f to Color(0xFFF1F4F7),
    0.35f to Color(0xFF8D949E),
    0.65f to Color(0xFF5B626D),
    1f to Color(0xFFD5DAE0),
)

private val GlassShape = RoundedCornerShape(18.dp)
private val GlassInnerShape = RoundedCornerShape(16.dp)

/** A black glass panel in a silver frame. The gaps between the keys in it show as fine lines. */
internal fun Modifier.glassBar(): Modifier = this
    .drawBehind {
        for (index in 1..4) {
            val spread = (5 - index).dp.toPx()
            drawRoundRect(
                Color.Black.copy(alpha = 0.16f),
                Offset(-spread, 7.dp.toPx() - spread),
                Size(size.width + 2 * spread, size.height + 2 * spread),
                CornerRadius(18.dp.toPx() + spread),
            )
        }
    }
    .clip(GlassShape)
    .background(GlassFrame)
    .padding(2.dp)
    .clip(GlassInnerShape)
    .background(KeyLine)

/** The face of a round or pill-shaped key: a white outline over the page. */
internal fun Modifier.outlinedFace(shape: androidx.compose.ui.graphics.Shape, press: State<Float>): Modifier = this
    .background(Color(0xB8060E1E), shape)
    .drawBehind { drawRect(Color(0xFF1B56A8), alpha = press.value) }
    .border(1.4.dp, KeyOutline, shape)

/** The W206 look of a [ControlBar]: three keys in one glass bar, the main one in the middle. */
@Composable
internal fun GlassControlBar(main: KnobAction, modifier: Modifier, left: SideAction?, right: SideAction?, height: Dp = 62.dp) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        GlassKeys(main, left, right, narrow = maxWidth < 300.dp && (left != null || right != null), height)
    }
}

@Composable
private fun GlassKeys(main: KnobAction, left: SideAction?, right: SideAction?, narrow: Boolean, height: Dp) {
    Row(Modifier.fillMaxWidth().glassBar(), Arrangement.spacedBy(1.dp)) {
        if (left != null) GlassSideKey(left, narrow)
        val interaction = remember { MutableInteractionSource() }
        val press = rememberPress(interaction)
        Row(
            Modifier
                .weight(1.55f)
                .height(height)
                .keyFace(KeyTone.Neutral, press)
                .clickable(interaction, ripple(), enabled = main.enabled, role = Role.Button, onClick = main.onClick)
                .clearAndSetSemantics { contentDescription = main.description }
                .dimmed(!main.enabled),
            Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            if (main.icon == WheelIcons.Stop) {
                val night = LocalBacklight.current
                Canvas(Modifier.size(32.dp)) { drawGlassTriangle(Offset.Zero, size.width, night = night) }
            } else {
                Icon(if (main.icon == WheelIcons.Play) WheelIcons.PlayOutlined else main.icon, contentDescription = null, Modifier.size(26.dp), NeedleRed)
            }
            val label = if (narrow) main.label else main.longLabel
            if (label.isNotEmpty()) Text(label, style = WheelType.BodyBold.copy(fontSize = 18.sp), maxLines = 1)
        }
        if (right != null) GlassSideKey(right, narrow)
    }
}

/** The symbol of the key for the hazard lights: two white triangles on a red one. At [night] all of it shines red. In a square of [side]. */
internal fun DrawScope.drawGlassTriangle(at: Offset, side: Float, alpha: Float = 1f, night: Float = 0f) = translate(at.x, at.y) {
    scale(side / 36f, Offset.Zero) {
        val middle = Offset(18f, 22f)
        fun triangle(reach: Float) = trianglePath(middle, reach)
        drawHazardGlow(Offset(18f, 20f), 27f, hazardGlow(night) * alpha)
        drawPath(triangle(8.1f), lerp(Color(0xFFC01F33), Color(0xFFE0182F), night), alpha)
        drawPath(triangle(8.1f), lerp(Color(0xFFF6F1F2), Color(0xFFFF4A5E), night), alpha, Stroke(2.3f, join = StrokeJoin.Round))
        drawPath(triangle(3.7f), lerp(Color(0xFFFFD3D8), Color(0xFF7E0B1A), night), alpha, Stroke(1.8f, join = StrokeJoin.Miter))
    }
}

@Composable
private fun RowScope.GlassSideKey(action: SideAction, narrow: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    Column(
        Modifier
            .weight(1f)
            .height(62.dp)
            .keyFace(KeyTone.Neutral, press)
            .drawWithContent {
                drawContent()
                val line = 3.dp.toPx()
                if (action.selected == true) drawRect(WheelColors.Accent, Offset(0f, size.height - line), Size(size.width, line))
            }
            .clickable(interaction, ripple(), enabled = action.enabled, role = Role.Button, onClick = action.onClick)
            .clearAndSetSemantics {
                contentDescription = action.description
                action.selected?.let { selected = it }
            }
            .dimmed(!action.enabled),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(action.icon, contentDescription = null, Modifier.size(22.dp))
        val style = WheelType.Caption.copy(fontWeight = FontWeight.Medium)
        Text(action.label, style = if (narrow) style.copy(fontSize = 12.sp) else style, maxLines = 1, softWrap = false)
    }
}

/** Choices side by side over a fine line. A star on the line marks the selected one. */
@Composable
internal fun <T> StarSelector(options: List<Pair<T, String>>, selected: Set<T>, role: Role, onSelect: (T) -> Unit, modifier: Modifier, height: Dp) {
    Row(
        modifier.selectableGroup().padding(bottom = 8.dp).drawBehind {
            drawRect(dividerBrush(size.width), Offset(0f, size.height), Size(size.width, 1.dp.toPx()))
        },
    ) {
        options.forEach { (value, label) ->
            val isSelected = value in selected
            val light = rememberLight(isSelected)
            val interaction = remember { MutableInteractionSource() }
            val press = rememberPress(interaction)
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .drawBehind {
                        drawTouchLight(Offset(size.width / 2f, size.height), size.width / 2f, press.value)
                        drawStarLine(light.value)
                    }
                    .selectable(isSelected, interaction, ripple(), role = role) { onSelect(value) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = if (isSelected) WheelType.BodyBold else WheelType.Body,
                    color = if (isSelected) WheelColors.Ink else Color(0xFFC3D0E3),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Blue light around a place that is touched. */
private fun DrawScope.drawTouchLight(center: Offset, radius: Float, press: Float) {
    if (press <= 0f) return
    val light = Brush.radialGradient(
        0f to WheelColors.Accent.copy(alpha = 0.75f),
        0.45f to WheelColors.Accent.copy(alpha = 0.32f),
        1f to WheelColors.Accent.copy(alpha = 0f),
        center = center,
        radius = radius,
    )
    drawCircle(light, radius, center, alpha = press)
}

private fun DrawScope.drawStarLine(light: Float) {
    if (light <= 0f) return
    val line = 3.dp.toPx()
    drawRect(
        Brush.horizontalGradient(listOf(WheelColors.Accent.copy(alpha = 0f), PaleBlue, WheelColors.Accent.copy(alpha = 0f))),
        Offset(0f, size.height - line / 2f),
        Size(size.width, line),
        alpha = light,
    )
    drawStar(Offset(size.width / 2f, size.height), 8.dp.toPx() * light)
}

/** A line that fades out towards both ends. */
internal fun dividerBrush(width: Float): Brush {
    val line = Color(0xFF96BEF0)
    return Brush.horizontalGradient(
        0f to line.copy(alpha = 0f),
        0.15f to line.copy(alpha = 0.55f),
        0.85f to line.copy(alpha = 0.55f),
        1f to line.copy(alpha = 0f),
        endX = width,
    )
}

/** A tab: its symbol lies in a lit blue ball while open. */
@Composable
internal fun BallTab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    val light = rememberLight(selected)
    Column(
        modifier.selectable(selected, interaction, ripple(bounded = false, radius = 40.dp), role = Role.Tab, onClick = onClick),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        // On a low screen, the ball gets smaller to leave room for the label.
        val ball = Modifier.weight(1f, fill = false).heightIn(max = 44.dp).aspectRatio(1f, matchHeightConstraintsFirst = true)
        Box(ball.drawBehind { drawBall(maxOf(light.value, press.value)) }, contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, Modifier.size(25.dp), if (selected) WheelColors.Ink else SoftInk)
        }
        Text(
            label,
            style = WheelType.Caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = if (selected) WheelColors.Ink else SoftInk,
            maxLines = 1,
        )
    }
}

private fun DrawScope.drawBall(light: Float) {
    if (light <= 0f) return
    val radius = size.minDimension / 2f
    val glow = radius + 14.dp.toPx()
    drawCircle(
        Brush.radialGradient(
            radius / glow * 0.9f to WheelColors.Accent.copy(alpha = 0.55f),
            1f to WheelColors.Accent.copy(alpha = 0f),
            center = center,
            radius = glow,
        ),
        glow,
        alpha = light,
    )
    val highlight = Offset(center.x, size.height * 0.22f)
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF8CC4FF),
            0.48f to Color(0xFF2E7BDB),
            1f to Color(0xFF1653A6),
            center = highlight,
            radius = radius * 1.75f,
        ),
        radius,
        alpha = light,
    )
    drawCircle(Color(0xA6BEDCFF), radius, alpha = light, style = Stroke(1.dp.toPx()))
}

/** A sliding switch, blue while on. */
@Composable
internal fun PillSwitch(checked: Boolean) {
    val light = rememberLight(checked)
    Box(
        Modifier
            .size(62.dp, 34.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRect(Color(0xFF0A1020))
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1653A6), Color(0xFF3B8BEE))), alpha = light.value)
            }
            .border(1.4.dp, if (checked) Color(0xFFA9D0FF) else Color(0xFF77859A), CircleShape)
            .padding(4.5.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset { IntOffset((28.dp.toPx() * light.value).roundToInt(), 0) }.size(25.dp).background(Brush.verticalGradient(listOf(Color.White, Color(0xFFAEB8C5))), CircleShape))
    }
}

/** True for wheels that share the panel of a [Modifier.wheelPanel]. */
internal val LocalSharedWheelPanel = compositionLocalOf { false }

/** One panel behind [count] [Thumbwheel]s of the same width, [height] high, with a line between each two of them. */
internal fun Modifier.wheelPanel(count: Int, height: Dp = 92.dp): Modifier = drawBehind {
    drawWheelPanel(Size(size.width, height.toPx()))
    for (index in 1 until count) {
        drawLine(Color(0xFF3A4557), Offset(size.width * index / count, 0f), Offset(size.width * index / count, height.toPx()), 1.dp.toPx())
    }
}

private fun DrawScope.drawWheelPanel(panel: Size) {
    val corner = CornerRadius(14.dp.toPx())
    drawRoundRect(
        Brush.verticalGradient(
            0f to Color(0xFF171C26),
            0.45f to Color(0xFF06080D),
            1f to Color(0xFF0A0E16),
            endY = panel.height,
        ),
        size = panel,
        cornerRadius = corner,
    )
    drawRoundRect(WheelColors.WellBorder, size = panel, cornerRadius = corner, style = Stroke(1.dp.toPx()))
}

/** The W206 and modern look of a [Thumbwheel], which is a silver key in the W212 design: a value between an arrow up and an arrow down, dim at the ends of the range. */
internal fun InstrumentScope.arrowStepper(width: Float, height: Float, text: String, textSize: Float, canRaise: Boolean, canLower: Boolean, framed: Boolean, lights: ArrowLights) {
    val modern = ClusterStyle.isModern
    val silver = ClusterStyle.isW212
    val lettering = if (modern) Lettering.Text else Lettering.Wide
    if (silver) {
        val key = Path().apply { addRoundRect(RoundRect(draw.size.toRect(), CornerRadius(8f * unit))) }
        draw.clipPath(key) { drawSilverKey(0f) }
    } else if (modern) {
        draw.drawRoundRect(ModernColors.Tonal, cornerRadius = CornerRadius(16f * unit))
    } else if (framed) {
        draw.drawWheelPanel(draw.size.toRect().size)
    }
    val reach = (width * 0.16f).coerceAtMost(10f)
    fun arrow(y: Float, up: Boolean, color: Color, press: Float) {
        val rise = reach * 0.4f * if (up) -1f else 1f
        val path = Path().apply {
            moveTo((width / 2f - reach) * unit, (y - rise) * unit)
            lineTo(width / 2f * unit, (y + rise) * unit)
            lineTo((width / 2f + reach) * unit, (y - rise) * unit)
        }
        fun line(color: Color, thickness: Float) =
            draw.drawPath(path, color, style = Stroke(thickness * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // While held, the arrow is brighter, with a thin glow of the same colour along it.
        val lit = lerp(color, Color.White, 0.35f * press)
        if (press > 0f) for (index in 1..4) line(lit.copy(alpha = 0.16f * press), 2.8f + index * 1.7f)
        line(lit, 2.8f + 0.4f * press)
    }
    arrow(height * 0.19f, up = true, (if (silver) W212Colors.Ink else if (modern) WheelColors.Accent else NeedleRed).copy(alpha = if (canRaise) 1f else 0.3f), lights.raising)
    arrow(height * 0.81f, up = false, (if (silver) W212Colors.Ink else WheelColors.Accent).copy(alpha = if (canLower) 1f else 0.3f), lights.lowering)
    val fitted = fitTextSize(text, textSize, width - 10f, lettering)
    label(text, width / 2f, height / 2f + fitted * lettering.digitCentre, fitted, bold = modern, color = if (silver) W212Colors.Ink else WheelColors.Ink, lettering = lettering)
}

// Bars and lines

/** A glowing line, lit up to [fraction]. */
@Composable
internal fun GlowBar(fraction: Float, modifier: Modifier) {
    Canvas(modifier.height(18.dp)) {
        val height = 6.dp.toPx()
        val top = (size.height - height) / 2f
        val corner = CornerRadius(height / 2f)
        drawRoundRect(WheelColors.Track, Offset(0f, top), Size(size.width, height), corner)
        if (fraction <= 0f) return@Canvas
        val lit = (size.width * fraction).coerceAtLeast(height)
        for (index in 1..3) {
            val spread = (index * 1.8f).dp.toPx()
            drawRoundRect(
                WheelColors.Accent.copy(alpha = 0.13f),
                Offset(-spread, top - spread),
                Size(lit + 2 * spread, height + 2 * spread),
                CornerRadius(height / 2f + spread),
            )
        }
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF1E5FC4), PaleBlue), endX = lit), Offset(0f, top), Size(lit, height), corner)
    }
}

/** The W206 look of a [ReplayRuler]: a line, red up to a star at the position. */
internal fun DrawScope.drawStarSlider(inset: Float, span: Float, fraction: Float) {
    val y = size.height / 2f
    val x = inset + span * fraction
    val line = 3.dp.toPx()
    drawLine(Color(0xFF4A5F80), Offset(inset, y), Offset(inset + span, y), line)
    drawLine(NeedleRed, Offset(inset, y), Offset(x, y), line)
    drawStar(Offset(x, y), 14.dp.toPx())
    drawCircle(Color.White, 5.5.dp.toPx(), Offset(x, y))
}

/** Fills a bar of a chart. The leading one is red. */
internal fun barBrush(leads: Boolean, top: Float, bottom: Float): Brush = Brush.verticalGradient(
    if (leads) listOf(Color(0xFFFF5C78), Color(0xFFA80E30)) else listOf(Color(0xFFB5D7FF), Color(0xFF1E5FC4)),
    startY = top,
    endY = bottom,
)

/** The red arrow of the car on the map, over its cyan shadow. It points up. */
internal fun DrawScope.drawCarArrow() {
    val unit = size.width / 44f
    fun wing(side: Float) = Path().apply {
        moveTo(22f * unit, 4f * unit)
        lineTo((22f + side * 13f) * unit, 37f * unit)
        lineTo(22f * unit, 29f * unit)
        close()
    }
    drawOval(Color(0x8C39B7E6), Offset(5f * unit, 29f * unit), Size(34f * unit, 12f * unit))
    drawPath(wing(-1f), Color(0xFFFF3B52))
    drawPath(wing(1f), Color(0xFFC4122F))
}
