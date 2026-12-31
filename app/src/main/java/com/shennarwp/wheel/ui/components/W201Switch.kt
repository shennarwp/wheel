package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

private val RaisedRed = Color(0xFFE63C25)
private val RaisedEdge = Color(0xFFF4664E)
private val LoweredRed = Color(0xFFB9240F)
private val LoweredEdge = Color(0xFFCB3019)
private val FoldShade = Color(0xFF8E1808)

/** True if the rocker is so wide that its halves lie beside each other. A narrow one has them above each other. */
internal val Size.isWideRocker get() = width > height * 1.9f

/**
 * The red switch of the hazard lights, a rocker with a fold across it. The half with the triangle is raised, until [press]
 * pushes it in and the other half comes up.
 */
internal fun DrawScope.drawHazardRocker(press: Float = 0f) {
    val near = lerp(RaisedRed, LoweredRed, press)
    val nearEdge = lerp(RaisedEdge, LoweredEdge, press)
    val far = lerp(LoweredRed, RaisedRed, press)
    val farEdge = lerp(LoweredEdge, RaisedEdge, press)
    // The fold is soft: the plastic is moulded, not bent.
    val stops = arrayOf(0f to nearEdge, 0.07f to near, 0.42f to near, 0.5f to FoldShade, 0.58f to far, 0.93f to far, 1f to farEdge)
    if (size.isWideRocker) {
        drawRect(Brush.horizontalGradient(*stops))
        // The light comes from above.
        drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.16f), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.2f)))
    } else {
        val folded = stops.map { (at, color) -> (if (at <= 0.5f) at * 1.44f else 0.72f + (at - 0.5f) * 0.56f) to color }
        drawRect(Brush.verticalGradient(*folded.toTypedArray()))
    }
    val rim = 1.dp.toPx()
    drawRect(Color.White.copy(alpha = 0.3f), size = Size(size.width, rim))
    val shade = 4.dp.toPx()
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)), size.height - shade, size.height),
        Offset(0f, size.height - shade),
        Size(size.width, shade),
    )
}

/** The three thin white triangles on that switch, in a square of [side]. */
internal fun DrawScope.drawHazardLines(at: Offset, side: Float, alpha: Float = 1f) = translate(at.x, at.y) {
    scale(side / 36f, Offset.Zero) {
        fun triangle(reach: Float, width: Float) {
            drawPath(trianglePath(Offset(18f, 22f), reach), Color.White, alpha, Stroke(width, join = StrokeJoin.Miter))
        }
        triangle(9.6f, 1.3f)
        triangle(7.3f, 1.3f)
        triangle(3.7f, 1.7f)
    }
}

@Composable
internal fun HazardLines(modifier: Modifier = Modifier) = Canvas(modifier) { drawHazardLines(Offset.Zero, size.width) }
