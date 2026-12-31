package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.shennarwp.wheel.ui.theme.ClusterStyle

// The key that stops a trip looks like the one for the hazard lights. These parts are shared by the designs.

private val GlowRed = Color(0xFFFF2A2E)

/** The share of the light behind a key that is also on by day. */
private const val DAY_GLOW = 0.55f

/** A triangle with equal sides, all of them [reach] away from its [middle]. */
internal fun trianglePath(middle: Offset, reach: Float) = Path().apply {
    val half = reach * 1.732f
    moveTo(middle.x, middle.y - reach * 2)
    lineTo(middle.x + half, middle.y + reach)
    lineTo(middle.x - half, middle.y + reach)
    close()
}

/** How strong the light behind a key is, from 0 to 1. None with simple graphics. */
internal fun hazardGlow(night: Float) = if (ClusterStyle.isSimple) 0f else DAY_GLOW + (1 - DAY_GLOW) * night

/** The red light around a symbol, as strong as [glow]. */
internal fun DrawScope.drawHazardGlow(middle: Offset, radius: Float, glow: Float) {
    if (glow > 0f) drawCircle(Brush.radialGradient(0f to GlowRed.copy(alpha = 0.6f), 0.5f to GlowRed.copy(alpha = 0.3f), 1f to Color.Transparent, center = middle, radius = radius), radius, middle, glow)
}

/** The red light around the edge of a [face], which has a border of [width]. */
internal fun DrawScope.drawHazardHalo(face: Path, width: Float, spread: Float, glow: Float) {
    if (glow > 0f) for (index in 1..5) drawPath(face, GlowRed, 0.18f * glow, Stroke(width + spread * index / 5, join = StrokeJoin.Round))
}

/** Two flat red triangles inside each other, for the modern designs. In a square of [side]. */
internal fun DrawScope.drawFlatTriangle(at: Offset, side: Float, alpha: Float = 1f) = translate(at.x, at.y) {
    val color = when {
        ClusterStyle.isLight -> Color(0xFFD3231C)
        else -> Color(0xFFFF4B40)
    }
    scale(side / 36f, Offset.Zero) {
        for (reach in listOf(8.4f, 3.6f)) drawPath(trianglePath(Offset(18f, 22f), reach), color, alpha, Stroke(2.8f, join = StrokeJoin.Round))
    }
}

/** The symbol of the hazard lights in the look of the design, for a [LabelKey]. */
@Composable
internal fun HazardSign(modifier: Modifier = Modifier) {
    val night = LocalBacklight.current
    Canvas(modifier) {
        when {
            ClusterStyle.isW212 -> drawHazardTriangle(Offset.Zero, size.width, night = night)
            ClusterStyle.isR50 -> drawRedLines(Offset.Zero, size.width, night = night)
            else -> drawFlatTriangle(Offset.Zero, size.width)
        }
    }
}
