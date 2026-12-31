package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.theme.ClusterStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A dial with its shadow is this many units wide. The chrome ring has a radius of 100. */
private const val DIAL_UNITS = 208f
private const val CENTRE = DIAL_UNITS / 2

/** Zero is at this angle, and the end of a scale at its mirror image. */
private const val START = -118f
private const val SPEED_END = 260

/** How far the face is seen below its place, as it is deep in the tube. */
private const val DROP = 2.6f

/** Radii of the face, of the raised ring on it and of the display with its rim. */
private const val FACE = 84f
private const val RING = 74f
private const val DISPLAY = 52f

private fun dialAngle(value: Double, end: Double) = (START - 2 * START * (value / end).coerceIn(0.0, 1.0)).toFloat()

/**
 * What the dials of the W212 design consist of: a tube behind a chrome ring with the face at its bottom, a raised ring on that,
 * and a display one step lower. The face is silver by day, and black with a lit edge after sunset. Positions are from the centre.
 */
private class W212Dial(private val scope: InstrumentScope, private val isSmall: Boolean = false) {
    private val unit = scope.unit
    private val night = scope.backlight
    private val simple = ClusterStyle.isSimple
    private val middle = Offset(CENTRE * unit, CENTRE * unit)
    private val face = middle + Offset(0f, DROP * unit)
    private val ink = mix(0xFF17191B, 0xFFFBF8F0)

    private fun mix(day: Long, dark: Long) = lerp(Color(day), Color(dark), night)

    private fun at(x: Float, y: Float) = face + Offset(x, y) * unit

    private fun point(radius: Float, angle: Float): Offset {
        val radians = Math.toRadians(angle.toDouble())
        return Offset(radius * sin(radians).toFloat(), -radius * cos(radians).toFloat())
    }

    /** From top to bottom of a circle around the [centre], a little tilted by [lean] as the light comes from the upper left. */
    private fun metal(centre: Offset, radius: Float, vararg stops: Pair<Float, Color>, lean: Float = 0.3f) = (radius * unit).let {
        Brush.linearGradient(*stops, start = centre + Offset(-lean * it, -it), end = centre + Offset(lean * it, it))
    }

    private fun disc(radius: Float, brush: Brush, centre: Offset = face, alpha: Float = 1f) = scope.draw.drawCircle(brush, radius * unit, centre, alpha)

    private fun disc(radius: Float, color: Color, centre: Offset = face) = scope.draw.drawCircle(color, radius * unit, centre)

    private fun ring(radius: Float, width: Float, brush: Brush, centre: Offset = face, alpha: Float = 1f) = scope.draw.drawCircle(brush, radius * unit, centre, alpha, Stroke(width * unit))

    /** A shadow with a soft edge, which reaches from the [inner] radius to the [outer] one. */
    private fun shadow(inner: Float, outer: Float, strength: Float, centre: Offset) {
        if (simple) return
        disc(outer, Brush.radialGradient(0f to Color.Black, inner / outer to Color.Black, 1f to Color.Transparent, center = centre, radius = outer * unit), centre, strength)
    }

    /** The shade of a wall around something round: none up to the [inner] radius, and full from the [outer] one. */
    private fun wallShade(inner: Float, outer: Float, reach: Float, strength: Float, centre: Offset, area: Path) = scope.draw.clipPath(area) {
        drawCircle(Brush.radialGradient(0f to Color.Transparent, inner / reach to Color.Transparent, outer / reach to Color.Black, 1f to Color.Black, center = centre, radius = reach * unit), reach * unit, centre, strength)
    }

    private fun circle(radius: Float, centre: Offset = face) = Path().apply { addOval(Rect(centre, radius * unit)) }

    private fun arc(radius: Float, from: Float, to: Float, width: Float, color: Color, centre: Offset = face) =
        scope.draw.drawArc(color, from - 90f, to - from, useCenter = false, topLeft = centre - Offset(radius, radius) * unit, size = Size(2 * radius, 2 * radius) * unit, style = Stroke(width * unit))

    /** Light on the wall of the tube around these angles, each with its colour. It fades out to all sides. */
    private fun reflections(vararg lights: Pair<Float, Color>) {
        val reach = 0.09f
        val stops = lights.sortedBy { it.first }.flatMap { (angle, color) ->
            // A sweep starts on the right.
            val at = (angle - 90f) / 360f
            listOf(at - reach to color.copy(alpha = 0f), at - reach / 2 to color.copy(alpha = color.alpha / 2), at to color, at + reach / 2 to color.copy(alpha = color.alpha / 2), at + reach to color.copy(alpha = 0f))
        }
        val sweep = Brush.sweepGradient(*stops.toTypedArray(), center = middle)
        for (width in listOf(12f, 8.5f, 5f, 2f)) ring(91f, width, sweep, middle)
    }

    /** Light from the face on the wall around it, as far as [end] on both sides. */
    private fun wallLight(color: Color, end: Float) {
        val brush = Brush.radialGradient(FACE / 97f to color, 0.93f to color.copy(alpha = color.alpha * 0.4f), 1f to color.copy(alpha = 0f), center = face, radius = 97f * unit)
        scope.draw.drawArc(brush, -end - 90f, 2 * end, useCenter = true, topLeft = face - Offset(97f, 97f) * unit, size = Size(194f, 194f) * unit)
    }

    /** The chrome ring, the tube behind it and the bare face. */
    fun housing() {
        shadow(92f, 112f, 0.85f, middle + Offset(0f, 5f * unit))
        disc(101.6f, Color.Black, middle)
        val chrome = metal(
            middle, 100f,
            0f to Color.White, 0.12f to Color(0xFF8E9398), 0.24f to Color(0xFFF6F8FA), 0.36f to Color(0xFF3E4246), 0.5f to Color(0xFFC9CDD1), 0.62f to Color(0xFF4C5054), 0.76f to Color(0xFFF3F5F6), 0.88f to Color(0xFF5A5E62), 1f to Color(0xFFD4D8DC),
            lean = 0.7f,
        )
        val width = if (isSmall) 4.5f else 3.2f
        ring(100f, width, chrome, middle)
        disc(100f - width / 2, Color.Black, middle)
        disc(97f, metal(middle, 97f, 0f to Color(0xFF040405), 0.45f to Color(0xFF121417), 0.8f to Color(0xFF24282C), 1f to Color(0xFF4A5056), lean = 0f), middle)
        if (!simple) {
            reflections(131f to Color(0x24D9B48C), 221f to Color(0x369FB4C8))
            if (night < 1f) wallLight(Color(0xFFDFE9EE).copy(alpha = 0.16f * (1f - night)), 180f)
            // The lit edge shines on the wall.
            if (night > 0f) for (beyond in listOf(-8f, -2f, 4f, 10f)) wallLight(Color(0xFFFFE9C4).copy(alpha = 0.2f * night), -START + beyond)
        }
        disc(FACE + 1.2f, Color.Black)
        disc(FACE, metal(face, FACE, 0f to mix(0xFF8D969B, 0xFF3C3D3F), 0.4f to mix(0xFFD7DEE1, 0xFF5F6062), 0.68f to mix(0xFFA7B0B5, 0xFF333436), 1f to mix(0xFFDFE6E9, 0xFF5A5B5D)))
    }

    private fun marks(angles: List<Float>, inner: Float, width: Float, color: Color, shift: Float = 0f) = scope.draw.drawPath(
        Path().apply {
            for (angle in angles) {
                val from = face + point(inner, angle) * unit
                val to = face + point(83f, angle) * unit
                moveTo(from.x + shift * unit, from.y + shift * unit)
                lineTo(to.x + shift * unit, to.y + shift * unit)
            }
        },
        color,
        style = Stroke(width * unit),
    )

    /** The marks of a scale with this many [steps] around the raised ring. Each step has a number from [labels], unless that is null, and is divided into [parts]. */
    fun scale(steps: Int, parts: Int, labels: List<String?>, size: Float, radius: Float = 62f) {
        val step = -2 * START / (steps * parts)
        val large = (0..steps).map { START + it * parts * step }
        val small = (0..steps * parts).filter { it % parts != 0 }.partition { parts % 2 == 0 && it % (parts / 2) == 0 }
        if (night > 0f) {
            arc(78.8f, START, -START, 9.4f, Color(0xFFFFF3DA).copy(alpha = night))
            for (layer in 1..3) arc(78.8f, START, -START, layer * 1.9f, Color(0xFFFFFCF5).copy(alpha = 0.4f * night))
        }
        marks(generateSequence(-START + step) { it + step }.takeWhile { it < 360f + START - 1f }.toList(), 78.5f, 0.7f, mix(0xFF3F474B, 0xFF0C0C0D))
        marks(small.second.map { START + it * step }, 78f, if (isSmall) 1.2f else 0.75f, Color(0xFF121416))
        marks(small.first.map { START + it * step }, 76f, if (isSmall) 1.8f else 1.2f, Color(0xFF121416))
        raisedRing()
        if (night < 1f) marks(large, 74f, 2f, Color.White.copy(alpha = 0.7f * (1f - night)), shift = 0.6f)
        marks(large, 73.6f, (if (isSmall) 3f else 2f) + 0.4f * night, Color(0xFF101214))
        if (!simple) wallShade(77f - 8f * night, 90f, 104f, 0.62f - 0.3f * night, face + Offset(0f, 9f * unit), circle(FACE))
        labels.forEachIndexed { index, text -> if (text != null) number(text, radius, START + index * parts * step, size) }
    }

    /** Marks and numbers for the 24 hours, all around the raised ring. */
    fun hours() {
        if (night > 0f) arc(78.8f, 0f, 360f, 9.4f, Color(0xFFFFF3DA).copy(alpha = night))
        marks((0 until 24).filter { it % 6 != 0 }.map { it * 15f }, 77.5f, 1.3f, Color(0xFF121416))
        raisedRing()
        marks(listOf(0f, 90f, 180f, 270f), 73.6f, 3f, Color(0xFF101214))
        if (!simple) wallShade(77f - 8f * night, 90f, 104f, 0.62f - 0.3f * night, face + Offset(0f, 9f * unit), circle(FACE))
        for (hour in listOf(0, 6, 12, 18)) number(hour.toString(), 62f, hour * 15f, 16f)
    }

    private fun raisedRing() {
        shadow(72.5f, 78f, 0.55f + 0.35f * night, face + Offset(0f, unit))
        disc(RING, metal(face, RING, 0f to mix(0xFFC5CDD1, 0xFF0C0D0F), 0.28f to mix(0xFFF3F7F9, 0xFF08090A), 0.5f to mix(0xFFC9D1D5, 0xFF050506), 0.72f to mix(0xFFEEF3F5, 0xFF0B0C0D), 1f to mix(0xFFB5BEC3, 0xFF191B1E)))
        if (!simple && night < 1f) {
            // Brushed in circles, so it shines in rays from the centre.
            val bright = Color.White.copy(alpha = 0.5f)
            val dark = Color(0xFF8E999F).copy(alpha = 0.5f)
            val clear = Color.White.copy(alpha = 0f)
            val rays = Brush.sweepGradient(0f to clear, 0.06f to bright, 0.13f to bright, 0.2f to clear, 0.34f to dark, 0.42f to clear, 0.57f to bright, 0.64f to bright, 0.71f to clear, 0.84f to dark, 0.92f to clear, 1f to clear, center = face)
            disc(RING, rays, alpha = 1f - night)
        }
        ring(73.6f, 0.7f, metal(face, RING, 0f to Color.White, 0.5f to Color(0xFFAEB5BA), 1f to Color(0xFFEEF1F3)), alpha = 0.9f - 0.55f * night)
    }

    private fun number(text: String, radius: Float, angle: Float, size: Float) {
        val place = point(radius, angle)
        words(text, place.x, place.y + size * 0.35f, size)
    }

    /** Printed on the face. */
    fun words(text: String, x: Float, y: Float, size: Float, color: Color = ink) {
        val left = CENTRE + x
        val baseline = CENTRE + DROP + y
        if (night < 1f) scope.label(text, left + 0.35f, baseline + 0.55f, size, color = Color.White.copy(alpha = 0.7f * (1f - night)))
        val glow = if (night > 0f) Shadow(Color(0xFFFFF0D0).copy(alpha = 0.55f * night), blurRadius = 5f * unit) else null
        scope.label(text, left, baseline, size, color = color, glow = glow)
    }

    private fun pointer(vararg corners: Pair<Float, Float>) = Path().apply {
        corners.forEachIndexed { index, (x, y) -> at(x, y).let { if (index == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        close()
    }

    /** It comes out from under the display, or from the hub of a small dial. The [isSecond] of two is thin and red. */
    fun needle(angle: Float, isSecond: Boolean = false) = with(scope.draw) {
        val base = if (isSmall) 14f else -46f
        val tip = if (isSmall) -74f else -81.5f
        val baseHalf = if (isSecond) 1.4f else if (isSmall) 3.2f else 2.7f
        val tipHalf = if (isSecond) 0.8f else if (isSmall) 1.4f else 1.7f
        val shape = pointer(-baseHalf to base, -tipHalf to tip, tipHalf to tip, baseHalf to base)
        if (!simple) translate(2f * unit, 4.5f * unit) {
            rotate(angle, face) {
                drawPath(shape, Color.Black.copy(alpha = 0.3f))
                for (spread in listOf(1.5f, 3f)) drawPath(shape, Color.Black.copy(alpha = 0.16f), style = Stroke(spread * unit, join = StrokeJoin.Round))
            }
        }
        rotate(angle, face) {
            if (isSecond) {
                drawPath(shape, Color(0xFFE3261A))
                return@rotate
            }
            drawPath(shape, Color(0xFF0B0C0D), style = Stroke(1.6f * unit, join = StrokeJoin.Round))
            drawPath(shape, Color(0xFFFDFEFE))
            // One side of its ridge is in the shade.
            drawPath(pointer(0f to base, 0f to tip, tipHalf to tip, baseHalf to base), mix(0xFFA4ABB0, 0xFFE5DCC6))
        }
    }

    fun hub() {
        shadow(8f, 15f, 0.7f, at(1.5f, 4f))
        disc(11.6f, Color.Black)
        disc(11f, glossy(-11f, 11f))
        scope.draw.drawOval(Color.White.copy(alpha = 0.25f), at(-7f, -8.5f), Size(14f, 8f) * unit)
    }

    /** Black gloss from [top] to [bottom], which reflects the sky in its upper half. */
    private fun glossy(top: Float, bottom: Float) = Brush.verticalGradient(
        0f to Color(0xFF9CA3A8), 0.47f to Color(0xFF454A4F), 0.49f to Color(0xFF0D0F11), 1f to Color(0xFF2A2F34),
        startY = at(0f, top).y,
        endY = at(0f, bottom).y,
    )

    /** The round display, below which the needle ends. What it [shows] is over a road to the horizon, all of it in coarse pixels. */
    fun display(shows: W212Dial.() -> Unit) {
        shadow(DISPLAY - 2f, DISPLAY + 6f, 0.75f, at(0f, 2.2f))
        val edge = arrayOf(0f to mix(0xFFFFFFFF, 0xFF4A4B4D), 0.5f to mix(0xFFAEB5BA, 0xFF6A6B6D), 1f to mix(0xFFEEF1F3, 0xFF4A4B4D))
        disc(DISPLAY, metal(face, DISPLAY, *edge, lean = 0f))
        disc(DISPLAY - 1.1f, Color(0xFF0A0B0C))
        val glass = circle(DISPLAY - 3f)
        val pixel = (unit * 0.7f).roundToInt().coerceAtLeast(2)
        scope.draw.clipPath(glass) {
            scope.coarse(CENTRE - DISPLAY, CENTRE + DROP - DISPLAY, 2 * DISPLAY, pixel) {
                with(W212Dial(this)) {
                    road()
                    shows()
                }
            }
        }
        if (!simple) wallShade(39f, 53f, 60f, 0.85f, at(0f, HORIZON - 2f), glass)
    }

    private fun road() {
        disc(DISPLAY, Brush.radialGradient(0f to mix(0xFF33485C, 0xFF3D566C), 0.55f to Color(0xFF16202B), 1f to Color(0xFF040608), center = at(0f, 14f), radius = 66f * unit))
        with(scope.draw) {
            drawRect(
                Brush.verticalGradient(0f to Color(0xD9F3F8F8), 0.22f to Color(0x8C9FADB3), 1f to Color(0x0D0B0F14), startY = at(0f, HORIZON).y, endY = at(0f, DISPLAY).y),
                at(-DISPLAY, HORIZON),
                Size(2 * DISPLAY, DISPLAY - HORIZON) * unit,
            )
            for (side in listOf(-1f, 1f)) drawLine(Color.White.copy(alpha = 0.7f), at(side * 8f, HORIZON), at(side * 60f, HORIZON + 24f), 0.9f * unit)
            if (!simple) for (layer in 1..3) {
                val fade = Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White, 1f to Color.Transparent, startX = at(-46f, 0f).x, endX = at(46f, 0f).x)
                drawRect(fade, at(-46f, HORIZON - layer * 0.8f), Size(92f, layer * 1.6f) * unit, 0.24f)
            }
        }
    }

    /** A framed box for a figure on the upper half of the display. */
    fun box(width: Float, top: Float, height: Float) = with(scope.draw) {
        fun plate(inset: Float, brush: Brush, alpha: Float = 1f, y: Float = 0f) =
            drawRoundRect(brush, at(inset - width / 2, top + inset + y), Size(width - 2 * inset, height - 2 * inset) * unit, CornerRadius((5.5f - inset) * unit), alpha = alpha)
        if (!simple) for (layer in 1..3) plate(-layer * 0.7f, Brush.verticalGradient(listOf(Color.Black, Color.Black)), 0.3f, y = 1.5f)
        plate(0f, Brush.verticalGradient(listOf(Color.White, Color(0xFFAEB5BA), Color(0xFFEEF1F3)), at(0f, top).y, at(0f, top + height).y))
        plate(1.1f, glossy(top, top + height))
    }

    /** Lit on the display. */
    fun lit(text: String, x: Float, y: Float, size: Float, color: Color = Color.White, room: Float? = null, align: Float = 0.5f) {
        val fitted = if (room == null) size else scope.fitTextSize(text, size, room)
        scope.label(text, CENTRE + x, CENTRE + DROP + y, fitted, color = color, align = align, glow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 0.6f * unit), 2f * unit))
    }

    /** The speed limit as a red wedge at the edge of the scale. */
    fun limit(angle: Float) = scope.draw.rotate(angle, face) { drawPath(pointer(0f to -75f, -3.4f to -84f, 3.4f to -84f), Color(0xFFE3261A)) }

    /** Rays from the hub of a small dial for the trips of each hour. */
    fun ray(angle: Float, length: Float, width: Float, color: Color) =
        scope.draw.drawLine(color, face + point(20f, angle) * unit, face + point(20f + length, angle) * unit, width * unit)

    /** The reflection on the glass in front of everything. */
    fun glass() = scope.draw.clipPath(circle(97f, middle)) {
        val shine = Path().apply {
            arcTo(Rect(middle, 97f * unit), -174f, 122f, forceMoveTo = true)
            quadraticTo(middle.x - 30f * unit, middle.y - 70f * unit, middle.x - 97f * unit, middle.y - 10f * unit)
            close()
        }
        drawPath(shine, Color.White.copy(alpha = 0.055f))
    }

    private companion object {
        const val HORIZON = 6f
    }
}

@Composable
private fun W212Instrument(description: String, modifier: Modifier, face: Still, onDraw: InstrumentScope.() -> Unit) =
    InstrumentCanvas(description, modifier.aspectRatio(1f), { size.width / DIAL_UNITS }, Lettering.Scale, LocalBacklight.current, face = face, onDraw = onDraw)

/** The distance of the last 30 days on a scale that grows with it, and the totals on the display. */
@Composable
internal fun W212DistanceDial(recentMeters: Double, recentTrips: Int, allMeters: Double, modifier: Modifier = Modifier) {
    val km = recentMeters / 1_000.0
    val end = roundScale(km)
    val needle = rememberNeedle(dialAngle(km, end), START)
    val text = if (km < 100.0) String.format(Locale.ROOT, "%.1f", km) else km.roundToInt().toString()
    val trips = formatCount(recentTrips, "trip")
    val all = String.format(Locale.ROOT, "All time %,d km", (allMeters / 1_000.0).toLong())
    val face = Still(end) {
        with(W212Dial(this)) {
            housing()
            val largest = end.toInt().toString().length
            scale(10, 4, (0..10).map { step -> (end / 10 * step).toInt().toString().takeIf { step > 0 } }, if (largest > 4) 7.6f else if (largest > 3) 9.6f else 11.8f)
            words("km", 0f, 66f, 7.5f)
        }
    }
    W212Instrument("$text km. Last 30 days, $trips. $all", modifier, face) {
        W212Dial(this).needle(needle.value)
        still(text, trips, all) {
            with(W212Dial(this)) {
                display {
                    box(52f, -33f, 25f)
                    lit(text, 0f, -17.8f, 15f, room = 46f)
                    lit("km", 0f, -10.6f, 6.8f)
                    lit("Last 30 days", 0f, 18.6f, 8.8f)
                    lit(trips, 0f, 28.6f, 8.8f)
                    lit(all, 0f, 38f, 7.6f, Color(0xFFD5DDE1), room = 62f)
                }
                glass()
            }
        }
    }
}

/** What the display of the speedometer shows of a trip. */
internal class W212Drive(val meters: Double, val elapsed: String, val state: String, val isRecording: Boolean)

/** The speed over a road with the distance, the time and the state of the recording. */
@Composable
internal fun W212Speedometer(speedKmh: Double, drive: W212Drive, limitKmh: Int?, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(dialAngle(speedKmh, SPEED_END.toDouble()), START, full = -START)
    val speed = speedKmh.roundToInt().toString()
    val km = String.format(Locale.ROOT, "%.1f km", drive.meters / 1_000.0)
    val description = listOfNotNull("Speedometer, $speed km/h", limitKmh?.let { "limit $it" }, "trip $km", "elapsed ${drive.elapsed}", drive.state).joinToString(". ")
    val face = Still(limitKmh) {
        with(W212Dial(this)) {
            housing()
            scale(13, 4, (0..13).map { step -> (step * 20).toString().takeIf { step > 0 } }, 11.5f)
            words("km/h", 0f, 66f, 7.5f)
            if (limitKmh != null) limit(dialAngle(limitKmh.toDouble(), SPEED_END.toDouble()))
        }
    }
    W212Instrument(description, modifier, face) {
        W212Dial(this).needle(needle.value)
        still(speed, km, drive.elapsed, drive.state, drive.isRecording) {
            with(W212Dial(this)) {
                display {
                    box(48f, -36f, 29f)
                    lit("km/h", 0f, -9.8f, 6.6f)
                    lit(speed, 0f, -17f, 20f)
                    lit(km, -4f, 21f, 8.4f, room = 34f, align = 1f)
                    lit(drive.elapsed, 4f, 21f, 8.4f, room = 34f, align = 0f)
                    lit((if (drive.isRecording) "● " else "") + drive.state, 0f, 33f, 7.6f, if (drive.isRecording) Color(0xFFFF6A58) else Color(0xFFD5DDE1), room = 60f)
                }
                glass()
            }
        }
    }
}

/** A small round gauge from 0 to 1 with its [labels] and [unit]. */
@Composable
internal fun W212Gauge(value: Double, labels: List<String>, unit: String, description: String, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(dialAngle(value, 1.0), START, full = -START)
    val face = Still(labels, unit) {
        with(W212Dial(this, isSmall = true)) {
            housing()
            scale(labels.size - 1, 4, labels, 19f, 54f)
            words(unit, 0f, 48f, 17f)
        }
    }
    W212Instrument(description, modifier, face) { smallNeedles(needle.value) }
}

private fun InstrumentScope.smallNeedles(angle: Float, second: Float? = null) = with(W212Dial(this, isSmall = true)) {
    if (second != null) needle(second, isSecond = true)
    needle(angle)
    hub()
    glass()
}

private const val SMALL_END = 240

/** The speed on a small dial, beside the live map or on the map of a replay. */
@Composable
internal fun W212CompactSpeedometer(speedKmh: Double, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(dialAngle(speedKmh, SMALL_END.toDouble()), START, full = -START)
    val face = Still { speedFace(SMALL_END, 6) }
    W212Instrument("Speedometer, ${speedKmh.roundToInt()} km/h", modifier, face) { smallNeedles(needle.value) }
}

private fun InstrumentScope.speedFace(end: Int, steps: Int) = with(W212Dial(this, isSmall = true)) {
    housing()
    scale(steps, 4, (0..steps).map { (end / steps * it).toString() }, 17f, 56f)
    words("km/h", 0f, 52f, 14f)
}

/** Average and maximum speed of a period, above its distance and number of trips. */
@Composable
internal fun W212PeriodSpeeds(averageKmh: Double, maximumKmh: Double, totalMeters: Double, trips: Int, modifier: Modifier) {
    val average = rememberNeedle(dialAngle(averageKmh, SPEED_END.toDouble()), START)
    val maximum = rememberNeedle(dialAngle(maximumKmh, SPEED_END.toDouble()), START)
    val averageText = averageKmh.roundToInt().toString()
    val maximumText = maximumKmh.roundToInt().toString()
    val face = Still {
        with(W212Dial(this)) {
            housing()
            scale(13, 4, (0..13).map { step -> (step * 20).toString().takeIf { step > 0 } }, 11.5f)
            words("km/h", 0f, 66f, 7.5f)
        }
    }
    Column(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        W212Instrument("Average speed $averageText km/h, maximum speed $maximumText km/h", Modifier.widthIn(max = 340.dp).fillMaxWidth(0.94f), face) {
            with(W212Dial(this)) {
                needle(maximum.value, isSecond = true)
                needle(average.value)
            }
            still(averageText, maximumText) {
                with(W212Dial(this)) {
                    display {
                        box(48f, -36f, 29f)
                        lit(averageText, 0f, -17f, 20f)
                        lit("Average", 0f, -9.8f, 6.6f)
                        lit(maximumText, 0f, 25f, 17f, Color(0xFFFF6A58))
                        lit("Maximum", 0f, 34f, 7.4f)
                    }
                    glass()
                }
            }
        }
        ScreenFigures(arrayOf("Distance" to String.format(Locale.ROOT, "%.1f km", totalMeters / 1_000.0), "Trips" to trips.toString()), Modifier, isOnCard = false)
    }
}

/** The average of a trip in white and its maximum in red. During a replay, the white needle shows the speed. */
@Composable
internal fun W212TripSpeedDial(scale: Int, averageKmh: Double, maximumKmh: Double, replayKmh: Double?, description: String, modifier: Modifier) {
    val maximum = rememberNeedle(dialAngle(maximumKmh, scale.toDouble()), START)
    val main = rememberNeedle(dialAngle(replayKmh ?: averageKmh, scale.toDouble()), START)
    val face = Still(scale) { speedFace(scale, 4) }
    W212Instrument(description, modifier, face) { smallNeedles(main.value, maximum.value.takeIf { replayKmh == null }) }
}

/** Trips by start hour as rays, with midnight at the top. */
@Composable
internal fun W212StartHourDial(tripsByHour: List<Int>, busiest: Int, description: String, modifier: Modifier) {
    val max = tripsByHour.max().coerceAtLeast(1)
    val face = Still(tripsByHour, busiest) {
        with(W212Dial(this, isSmall = true)) {
            housing()
            hours()
            val length = 32f
            tripsByHour.forEachIndexed { hour, count ->
                ray(hour * 15f, length, 1.6f, if (backlight > 0.5f) Color(0x40FFFFFF) else Color(0x40101214))
                if (count > 0) ray(hour * 15f, (length * count / max).coerceAtLeast(3f), 5.4f, if (hour == busiest) Color(0xFFE3261A) else if (backlight > 0.5f) Color(0xFFFBF8F0) else Color(0xFF24282B))
            }
            glass()
        }
    }
    W212Instrument(description, modifier, face) {}
}
