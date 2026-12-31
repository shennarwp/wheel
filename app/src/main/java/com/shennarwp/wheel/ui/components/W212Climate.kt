package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// The switches of the air conditioning in the W212, below a dark display.

private const val DISPLAY = 52f
private const val SWITCH = 72f
internal val ClimateHeight = (DISPLAY + SWITCH).dp

/** True if a tap at [y], in dp, is on the lower part of a switch or on its lower arrow. */
internal fun isClimateDown(y: Float): Boolean = if (y < DISPLAY) y > DISPLAY / 2 else y > DISPLAY + SWITCH / 2

/** The panel behind [count] [Thumbwheel]s of the same width. A strip of chrome runs along their switches, which are cut off at both ends of the panel. */
internal fun Modifier.climatePanel(count: Int): Modifier = drawWithContent {
    drawSilverSlot(12.dp)
    drawContent()
    val edge = 4.dp.toPx()
    val top = edge + DISPLAY.dp.toPx()
    val bottom = size.height - 5.dp.toPx()
    drawEnd(Offset(edge, top), bottom, 1f)
    drawEnd(Offset(size.width - edge, top), bottom, -1f)
    drawStrip(edge, top + (bottom - top) / 2, count)
}.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 5.dp).clip(RoundedCornerShape(8.dp))

/** The shaded end of the row of switches. It is on the left if [side] is 1, and on the right if it is -1. */
private fun DrawScope.drawEnd(corner: Offset, bottom: Float, side: Float) {
    val reach = side * 32.dp.toPx()
    val height = bottom - corner.y
    val shade = Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), corner.x, corner.x + reach)
    drawRect(shade, Offset(minOf(corner.x, corner.x + reach), corner.y), Size(abs(reach), height))
    val cut = Path().apply {
        moveTo(corner.x, corner.y)
        lineTo(corner.x + reach * 0.55f, corner.y + height * 0.72f)
        quadraticTo(corner.x + reach * 0.75f, bottom, corner.x + reach, bottom)
        lineTo(corner.x, bottom)
        close()
    }
    drawPath(cut, Color(0xFF020203))
}

private fun DrawScope.drawStrip(edge: Float, y: Float, count: Int) {
    val start = edge + 19.dp.toPx()
    val end = size.width - start
    val half = 1.6f.dp.toPx()
    val strip = Path().apply {
        moveTo(start, y)
        lineTo(start + 14.dp.toPx(), y - half)
        lineTo(end - 14.dp.toPx(), y - half)
        lineTo(end, y)
        lineTo(end - 14.dp.toPx(), y + half)
        lineTo(start + 14.dp.toPx(), y + half)
        close()
    }
    drawPath(strip, Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE3E6)), y - half, y + half))
    val gap = 3.dp.toPx()
    for (index in 1 until count) {
        val x = edge + (size.width - 2 * edge) * index / count
        drawRect(Color(0xFF020203), Offset(x - gap / 2, y - 2 * half), Size(gap, 4 * half))
    }
}

/** A value on the display, with a red arrow for more and a blue one for less, above the switch that changes it. */
internal fun InstrumentScope.climateSwitch(width: Float, text: String, textSize: Float, canRaise: Boolean, canLower: Boolean, lights: ArrowLights) {
    fun rect(color: Color, x: Float, y: Float, width: Float, height: Float) = draw.drawRect(color, Offset(x * unit, y * unit), Size(width * unit, height * unit))
    val display = Brush.verticalGradient(0f to Color(0xFF211E25), 0.45f to Color(0xFF141217), 1f to Color(0xFF08070A), endY = DISPLAY * unit)
    draw.drawRect(display, size = Size(width * unit, DISPLAY * unit))
    // The strip of trim above it.
    rect(Color(0xFFC9BDB0), 0f, 0f, width, 1.4f)

    fun arrow(y: Float, up: Boolean, color: Color, isPossible: Boolean, press: Float) {
        val tip = if (up) -5f else 5f
        val path = Path().apply {
            moveTo(9f * unit, (y - tip) * unit)
            lineTo(21f * unit, (y - tip) * unit)
            lineTo(15f * unit, (y + tip) * unit)
            close()
        }
        draw.drawPath(path, lerp(color, Color.White, 0.5f * press), alpha = if (isPossible) 1f else 0.3f)
    }
    arrow(19f, up = true, Color(0xFFFF2E22), canRaise, lights.raising)
    arrow(34f, up = false, Color(0xFF2E8DFF), canLower, lights.lowering)
    val room = width - 28f
    val fitted = fitTextSize(text, textSize, room, Lettering.Text)
    label(text, 24f + room / 2, 27f + fitted * Lettering.Text.digitCentre, fitted, color = Color(0xFFE4E0EC), lettering = Lettering.Text, weight = FontWeight.Medium)

    // The half that is pushed goes in, and the other one comes up.
    draw.climateKey(1.5f * unit, DISPLAY * unit, Size((width - 3f) * unit, SWITCH * unit), lights.raising, lights.lowering)
}

private fun DrawScope.climateKey(x: Float, y: Float, area: Size, raising: Float, lowering: Float) {
    drawRect(Color(0xFF020203), Offset(0f, y), Size(size.width, area.height))
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF9A9FA3), 0.05f to Color(0xFF7F8488), 0.47f to Color(0xFF60666B),
            0.53f to Color(0xFFC6CDD1), 0.7f to Color(0xFFA2A9AD), 0.92f to Color(0xFF5C6165), 1f to Color(0xFF2E3134),
            startY = y, endY = y + area.height,
        ),
        Offset(x, y),
        area,
    )
    val half = Size(area.width, area.height / 2)
    fun tilt(top: Float, press: Float, release: Float) {
        if (press > 0f) drawRect(Color.Black, Offset(x, top), half, alpha = 0.4f * press)
        if (release > 0f) drawRect(Color.White, Offset(x, top), half, alpha = 0.16f * release)
    }
    tilt(y, raising, lowering)
    tilt(y + half.height, lowering, raising)
    drawRect(Color.White.copy(alpha = 0.35f), Offset(x, y), Size(1.dp.toPx(), area.height))
}
