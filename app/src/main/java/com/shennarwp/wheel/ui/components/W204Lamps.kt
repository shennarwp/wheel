package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import kotlin.math.roundToInt

/** The lamps of the W204 and W220 designs are symbols that glow on black. [ink] is the symbol, [light] its glow and [haze] the glow around it. */
internal class LampColors(val ink: Color, val light: Color, val haze: Color, val reflection: Float = 0.75f)

private val RedLamp = LampColors(Color(0xFFFF6A5C), Color(0xFFF5141E), Color(0x6BF50F1C))
private val AmberLamp = LampColors(Color(0xFFFFC247), Color(0xFFF08A00), Color(0x4DF08700))
private val GreenLamp = LampColors(Color(0xFF5BEB6C), Color(0xFF0FB52A), Color(0x450FB92D))
private val WhiteLamp = LampColors(Color(0xFFF6F5EC), Color(0xBFD6DCEB), Color(0x26CDD4E6), reflection = 0.4f)

private val W220RedLamp = LampColors(Color(0xFFFF6F62), Color(0xFFFF1626), Color(0x57FF1426))
private val W220AmberLamp = LampColors(Color(0xFFFFD93B), Color(0xFFE08A00), Color(0x42EB9600))
private val W220GreenLamp = LampColors(Color(0xFF6BE97C), Color(0xFF14AE38), Color(0x4214AF3A))
private val W220CreamLamp = LampColors(Color(0xFFFFF4DE), Color(0x99DEC496), Color(0x21FFE8C4))

internal val TellTaleLight.colors: LampColors
    get() {
        val w220 = ClusterStyle.isW220
        return when (this) {
            TellTaleLight.Red -> if (w220) W220RedLamp else RedLamp
            TellTaleLight.Amber -> if (w220) W220AmberLamp else AmberLamp
            TellTaleLight.Green -> if (w220) W220GreenLamp else GreenLamp
            TellTaleLight.Neutral, TellTaleLight.White -> if (w220) W220CreamLamp else WhiteLamp
        }
    }

/** A glowing symbol, with its outlines made once. It may be wider than high. */
internal class LitSymbol(icon: ImageVector, private val colors: LampColors, private val simple: Boolean) {
    private class Part(val path: Path, val width: Float, val filled: Boolean)

    private val width = icon.viewportWidth
    private val height = icon.viewportHeight
    private val parts = icon.root.filterIsInstance<VectorPath>().map { Part(it.pathData.toPath(), it.strokeLineWidth, it.fill != null) }

    /** Draws it as wide as [side]. */
    fun DrawScope.draw(center: Offset, side: Float) {
        drawCircle(Brush.radialGradient(listOf(colors.haze, Color.Transparent), center, side), side, center)
        val unit = side / width
        translate(center.x - side / 2, center.y - height * unit / 2) {
            scale(unit, Offset.Zero) {
                if (!simple) for (layer in 7 downTo 1) draw(colors.light.copy(alpha = colors.light.alpha * 0.025f * (8 - layer)), layer * 1.3f)
                draw(colors.ink, 0f)
            }
        }
    }

    private fun DrawScope.draw(color: Color, extra: Float) = parts.forEach { part ->
        if (part.filled) {
            drawPath(part.path, color)
            if (extra > 0f) drawPath(part.path, color, style = stroke(extra))
        } else {
            drawPath(part.path, color, style = stroke(part.width + extra))
        }
    }

    private fun stroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
}

/** Keeps what is drawn as a finished picture until it changes, so that the needles beside it can move without drawing it again. */
internal fun Modifier.ownPicture(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }

/** A black panel with lamps that shine on the ledge below. A lamp that is off can't be seen. */
internal fun CacheDrawScope.drawLampPanel(tellTales: List<TellTale>, simple: Boolean) = run {
    val lamps = tellTales.map { it.light?.colors?.let { colors -> colors to LitSymbol(it.icon, colors, simple) } }
    val corner = CornerRadius(5.dp.toPx())
    val line = 1.dp.toPx()
    val ledgeTop = size.height - 12.dp.toPx()
    val cell = size.width / tellTales.size
    val black = Brush.verticalGradient(0f to Color.Black, 0.12f to Color(0xFF0C0D0F), 0.4f to Color(0xFF0E0F11), 0.85f to Color(0xFF050506))
    val ledge = Brush.verticalGradient(listOf(Color(0xFF3A3D40), Color(0xFF1E2022)), ledgeTop, size.height)
    onDrawBehind {
        drawRoundRect(ledge, cornerRadius = corner)
        drawRoundRect(black, size = Size(size.width, ledgeTop), cornerRadius = corner)
        // The lower corners of the black part are square.
        drawRect(Color(0xFF050506), Offset(0f, ledgeTop - corner.y), Size(size.width, corner.y))
        lamps.forEachIndexed { index, lamp ->
            val (colors, symbol) = lamp ?: return@forEachIndexed
            val middle = cell * (index + 0.5f)
            translate(middle, ledgeTop + 5.dp.toPx()) {
                val half = 7.dp.toPx()
                scale(cell * 0.38f / half, 1f, Offset.Zero) {
                    val light = colors.light.copy(alpha = colors.reflection)
                    drawRect(
                        Brush.radialGradient(listOf(light, Color.Transparent), Offset.Zero, half),
                        Offset(-half, -5.dp.toPx()),
                        Size(half * 2, 11.dp.toPx()),
                    )
                }
            }
            with(symbol) { draw(Offset(middle, ledgeTop / 2), 26.dp.toPx()) }
        }
        drawRoundRect(Color(0xFF2C2F31), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), corner, Stroke(line))
    }
}

/** The symbols of the W220 design in the middle of equal parts of a panel. */
internal fun CacheDrawScope.drawSymbols(tellTales: List<TellTale>, simple: Boolean) = run {
    val symbols = tellTales.map { it.light?.let { light -> LitSymbol(it.icon, light.colors, simple) } }
    val cell = size.width / tellTales.size
    onDrawBehind {
        symbols.forEachIndexed { index, symbol ->
            if (symbol != null) with(symbol) { draw(Offset(cell * (index + 0.5f), size.height / 2), 27.dp.toPx()) }
        }
    }
}

/** Where light from a lamp falls on the edge of a dial. */
internal class EdgeLight(val x: Float, val y: Float, val radius: Float, val strength: Float)

/** A lamp on the face of a dial. [x], [y] and the [size] of the symbol are in the units of the dial. */
internal class DialLamp(
    val tellTale: TellTale,
    val x: Float,
    val y: Float,
    val size: Float,
    val edgeLight: EdgeLight? = null,
    val labelAbove: Boolean = false,
)

/** How large a [unit] of a dial is in pixels, and where its corner lies. */
internal class DialPlace(val unit: Float, val corner: Offset = Offset.Zero)

/** The start of the recording and how it began, on both sides of the unit of the speedometer. */
internal fun speedometerLamps(recording: TellTale, start: TellTale) = listOf(
    DialLamp(recording, 133.5f, 299f, 28f, EdgeLight(118f, 346f, 68f, 0.55f)),
    DialLamp(start, 240.5f, 299f, 28f, EdgeLight(256f, 346f, 68f, 0.17f)),
)

/** The low beam and GPS above and below the needles of the dial for the elevation. */
internal fun elevationLamps(lowBeam: TellTale, gps: TellTale) = listOf(
    DialLamp(lowBeam, 83f, 40.5f, 25.6f, EdgeLight(83f, 6f, 30f, 0.4f)),
    DialLamp(gps, 83f, 113f, 21.5f),
)

/** A W204 dial that is [units] wide, with [lamps] on its face. */
@Composable
internal fun WithDialLamps(units: Float, lamps: List<DialLamp>, modifier: Modifier, dial: @Composable () -> Unit) =
    WithLamps(lamps, { DialPlace(it.width / units) }, modifier, dial = dial)

/** A dial with [lamps] on its face. Those that are off can't be seen. [place] tells where the dial lies in a space. */
@Composable
internal fun WithLamps(
    lamps: List<DialLamp>,
    place: (Size) -> DialPlace,
    modifier: Modifier,
    smallestSymbol: Dp = 0.dp,
    smallestKey: Dp = 40.dp,
    dial: @Composable () -> Unit,
) {
    val labels = remember { TellTaleLabels() }
    val simple = ClusterStyle.isSimple
    val lit = lamps.filter { it.tellTale.light != null }
    Box(modifier, propagateMinConstraints = true) {
        dial()
        Layout(
            content = {
                lamps.forEachIndexed { index, lamp ->
                    if (lamp.tellTale.light != null) TellTaleKey(lamp.tellTale, index, labels, Modifier, labelGap = (-2).dp, lamp.labelAbove)
                }
            },
            modifier = Modifier.matchParentSize().ownPicture().drawWithCache {
                val dialPlace = place(size)
                val unit = dialPlace.unit
                val symbols = lit.map { LitSymbol(it.tellTale.icon, it.tellTale.light!!.colors, simple) }
                onDrawBehind {
                    lit.forEachIndexed { index, lamp ->
                        lamp.edgeLight?.let { drawEdgeLight(it, lamp.tellTale.light!!.colors.light.copy(alpha = it.strength), unit) }
                        with(symbols[index]) { draw(dialPlace.corner + Offset(lamp.x, lamp.y) * unit, maxOf(lamp.size * unit, smallestSymbol.toPx())) }
                    }
                }
            },
        ) { measurables, constraints ->
            val dialPlace = place(Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()))
            val side = maxOf(44f * dialPlace.unit, smallestKey.toPx()).roundToInt()
            val keys = measurables.map { it.measure(Constraints.fixed(side, side)) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                keys.forEachIndexed { index, key ->
                    val middle = dialPlace.corner + Offset(lit[index].x, lit[index].y) * dialPlace.unit
                    key.place(middle.x.roundToInt() - side / 2, middle.y.roundToInt() - side / 2)
                }
            }
        }
    }
}

/** Light on the grey band around the face, up to the chrome ring. */
private fun DrawScope.drawEdgeLight(light: EdgeLight, color: Color, unit: Float) {
    val radius = size.minDimension / 2
    val inner = radius * 0.82f
    val outer = radius * 0.96f
    drawCircle(
        Brush.radialGradient(listOf(color, Color.Transparent), Offset(light.x, light.y) * unit, light.radius * unit),
        (outer + inner) / 2,
        style = Stroke(outer - inner),
    )
}
