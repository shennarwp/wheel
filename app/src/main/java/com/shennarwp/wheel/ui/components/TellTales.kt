package com.shennarwp.wheel.ui.components

import android.graphics.Matrix
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The colour of a lit [TellTale] in the W201 design, from the bulb behind the glass to its far edge. */
internal enum class TellTaleLight(val hot: Color, val near: Color, val glass: Color, val edge: Color, val glow: Color, val ink: Color) {
    Red(Color(0xFFFF7A2C), Color(0xFFE93A1C), Color(0xFFCE1815), Color(0xFF80050C), Color(0x66F01914), Color(0xFF260203)),
    Amber(Color(0xFFFFC83A), Color(0xFFF09E18), Color(0xFFDB7E0C), Color(0xFF9A4204), Color(0x5CF0730F), Color(0xFF241000)),
    Green(Color(0xFF74E078), Color(0xFF33BE58), Color(0xFF17A043), Color(0xFF066227), Color(0x4D1EB94B), Color(0xFF021A09)),
    /** For something that is neither good nor bad. White or grey in all other designs. */
    Neutral(Color(0xFF62C2F2), Color(0xFF2F9FDC), Color(0xFF167FC2), Color(0xFF08457A), Color(0x57238CDC), Color(0xFF021322)),
    /** For something that does not matter here. */
    White(Color(0xFFFFFFFF), Color(0xFFEDEBE4), Color(0xFFD3D1CA), Color(0xFF85847F), Color(0x40F1EFEA), Color(0xFF17181A)),
}

/** A warning lamp. It is off without a [light]. A tap shows the [label], and runs [onClick] if there is one. */
internal class TellTale(
    val label: String,
    val icon: ImageVector,
    val light: TellTaleLight?,
    val state: String? = null,
    val onClick: (() -> Unit)? = null,
)

/** The lamps of a recording. Only the R50 design has the one for the [battery] of the phone. */
internal class StatusTellTales(val recording: TellTale, val gps: TellTale, val start: TellTale, val lowBeam: TellTale, val battery: TellTale)

/** Where the bulb shines through a glass, in parts of its size, and the direction in which it gets darker. No two neighbours are alike. */
private class Bulb(val x: Float, val y: Float, val degrees: Float)

private val Bulbs = listOf(
    Bulb(0.34f, 0.42f, 100f),
    Bulb(0.70f, 0.60f, 262f),
    Bulb(0.28f, 0.64f, 78f),
    Bulb(0.62f, 0.34f, 285f),
    Bulb(0.40f, 0.66f, 60f),
)

private val EdgePadding = 5.dp
private val LedgeHeight = 13.dp
private val GlassGap = 4.dp
private const val LABEL_MS = 2_800

/** Which lamp of a group shows its name now. */
internal class TellTaleLabels {
    var index by mutableIntStateOf(-1)
        private set
    var taps by mutableIntStateOf(0)
        private set

    fun show(lamp: Int) {
        index = lamp
        taps++
    }

    fun hide() {
        index = -1
    }
}

/** Warning lamps side by side: coloured glasses in a recess in the W201 design, and lit symbols on a black panel in the other W designs. */
@Composable
internal fun TellTaleStrip(tellTales: List<TellTale>, modifier: Modifier = Modifier) {
    val labels = remember { TellTaleLabels() }
    if (ClusterStyle.isW206) {
        W206LampPanel(tellTales, labels, modifier)
        return
    }
    val simple = ClusterStyle.isSimple
    if (ClusterStyle.isW204) {
        Row(modifier.fillMaxWidth().height(62.dp).ownPicture().drawWithCache { drawLampPanel(tellTales, simple) }.padding(bottom = 12.dp)) {
            tellTales.forEachIndexed { index, tellTale ->
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (tellTale.light != null) TellTaleKey(tellTale, index, labels, Modifier.fillMaxSize(), labelGap = (-5).dp)
                }
            }
        }
        return
    }
    if (ClusterStyle.isW220) {
        Row(modifier.wide().fillMaxWidth().height(54.dp).lampPanel().ownPicture().drawWithCache { drawSymbols(tellTales, simple) }) {
            tellTales.forEachIndexed { index, tellTale ->
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (tellTale.light != null) TellTaleKey(tellTale, index, labels, Modifier.fillMaxSize(), labelGap = (-5).dp)
                }
            }
        }
        return
    }
    val lights = tellTales.map { it.light }
    Row(
        modifier
            .fillMaxWidth()
            .height(60.dp)
            // The needles beside it move often.
            .graphicsLayer()
            .drawWithCache { drawStrip(lights, simple) }
            .padding(start = EdgePadding, end = EdgePadding, top = EdgePadding, bottom = LedgeHeight),
        horizontalArrangement = Arrangement.spacedBy(GlassGap),
    ) {
        tellTales.forEachIndexed { index, tellTale ->
            TellTaleKey(tellTale, index, labels, Modifier.weight(1f).fillMaxHeight(), labelGap = LedgeHeight + 6.dp) {
                val height = Modifier.height(28.dp)
                Icon(tellTale.icon, contentDescription = null, height.offset(y = 1.dp), tellTale.light?.near ?: Color.Black)
                Icon(tellTale.icon, contentDescription = null, height, tellTale.light?.ink ?: Color(0xFF7C8184))
            }
        }
    }
}

/** The part of a lamp that can be tapped. Its name then appears [labelGap] below it, or above it. */
@Composable
internal fun TellTaleKey(
    tellTale: TellTale,
    index: Int,
    labels: TellTaleLabels,
    modifier: Modifier,
    labelGap: Dp,
    labelAbove: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier
            .clickable(interactionSource = null, indication = null, role = Role.Button) {
                labels.show(index)
                tellTale.onClick?.invoke()
            }
            .semantics {
                contentDescription = tellTale.label
                tellTale.state?.let { stateDescription = it }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (labels.index == index) key(labels.taps) { TellTaleLabel(tellTale.label, labelGap, labelAbove, labels::hide) }
    }
}

/** The name of a lamp, beside it for a moment. */
@Composable
private fun TellTaleLabel(label: String, gap: Dp, above: Boolean, onDone: () -> Unit) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(170))
        delay(LABEL_MS - 500L)
        alpha.animateTo(0f, tween(330))
        onDone()
    }
    val density = LocalDensity.current
    val position = remember(density, gap, above) { with(density) { LabelPosition(gap.roundToPx(), 25.dp.roundToPx(), above) } }
    Popup(position) {
        val w206 = ClusterStyle.isW206
        val w220 = ClusterStyle.isW220
        val modern = ClusterStyle.isModern
        val shape = RoundedCornerShape(if (modern) 10.dp else if (w206) 8.dp else if (w220) 7.dp else 5.dp)
        val background = when {
            modern -> listOf(WheelColors.Ink, WheelColors.Ink)
            w206 -> listOf(Color(0xFF16305C), Color(0xFF0B1A38))
            w220 -> listOf(Color(0xFF2C2E30), Color(0xFF111213))
            else -> listOf(Color(0xFF0A0B0C), Color(0xFF0A0B0C))
        }
        val border = when {
            modern -> Color.Transparent
            w206 -> Color(0xFF7F9CC8)
            w220 -> Color(0xFF55575A)
            else -> WheelColors.WellBorder
        }
        val weight = if (modern) FontWeight.SemiBold else if (w206 || w220) FontWeight.Medium else FontWeight.Bold
        Text(
            label,
            Modifier
                .graphicsLayer { this.alpha = alpha.value }
                .background(Brush.verticalGradient(background), shape)
                .border(1.dp, border, shape)
                .padding(horizontal = if (modern) 12.dp else 10.dp, vertical = if (modern) 6.dp else 5.dp),
            style = WheelType.Caption.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = weight),
            color = if (modern) WheelColors.Background else WheelColors.Ink,
            maxLines = 1,
        )
    }
}

/** Below or [above] the middle of a lamp, but not in the margins of the page. */
private class LabelPosition(private val gap: Int, private val margin: Int, private val above: Boolean) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val last = (windowSize.width - margin - popupContentSize.width).coerceAtLeast(margin)
        val top = if (above) anchorBounds.top - gap - popupContentSize.height else anchorBounds.bottom + gap
        return IntOffset((anchorBounds.center.x - popupContentSize.width / 2).coerceIn(margin, last), top)
    }
}

private fun CacheDrawScope.drawStrip(lights: List<TellTaleLight?>, simple: Boolean) = run {
    val strip = Rect(Offset.Zero, size)
    val edge = EdgePadding.toPx()
    val gap = GlassGap.toPx()
    val width = (size.width - 2 * edge - gap * (lights.size - 1)) / lights.size
    val glasses = lights.mapIndexed { index, light ->
        val left = edge + index * (width + gap)
        Glass(Rect(left, edge, left + width, size.height - LedgeHeight.toPx()), light, Bulbs[index % Bulbs.size], density)
    }
    val recess = Brush.verticalGradient(
        0f to Color.Black,
        0.12f to Color(0xFF0A0B0C),
        0.74f to Color(0xFF101213),
        0.78f to Color(0xFF050606),
        0.80f to Color(0xFF2B2E30),
        0.84f to Color(0xFF17191A),
        1f to Color(0xFF0B0C0D),
    )
    val side = 5.dp.toPx()
    val shadeLeft = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), 0f, side)
    val shadeRight = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), size.width - side, size.width)
    onDrawBehind {
        val corner = 7.dp.toPx()
        val line = 1.dp.toPx()
        if (!simple) for (layer in 1..6) round(Color.Black.copy(alpha = 0.12f), strip.translate(0f, 6.dp.toPx()).inflate((layer - 3) * 1.8f * density), corner + layer * density)
        round(Color(0xFF1C1E20), strip.translate(0f, -line).inflate(line), corner + line)
        round(Color(0xFF44484B), Rect(0f, size.height / 2, size.width, size.height).translate(0f, line).inflate(line), corner + line)
        round(Color.Black, strip.inflate(line), corner + line)
        round(recess, strip, corner)
        round(shadeLeft, strip, corner)
        round(shadeRight, strip, corner)
        if (!simple) glasses.forEach { with(it) { drawGlow() } }
        glasses.forEach { with(it) { drawGlass() } }
    }
}

private fun DrawScope.round(color: Color, rect: Rect, corner: Float) = drawRoundRect(color, rect.topLeft, rect.size, CornerRadius(corner))

private fun DrawScope.round(brush: Brush, rect: Rect, corner: Float) = drawRoundRect(brush, rect.topLeft, rect.size, CornerRadius(corner))

/** One coloured glass at [rect], with its brushes made once. */
private class Glass(private val rect: Rect, private val light: TellTaleLight?, bulb: Bulb, private val density: Float) {
    private val center = Offset(rect.left + rect.width * bulb.x, rect.top + rect.height * bulb.y)
    private val shine: List<Brush>
    private val reflection: Rect
    private val reflectionLight: Brush?

    init {
        val clear = Color.Transparent
        reflection = Rect(
            Offset(rect.left + rect.width * 0.03f, rect.bottom + 3.5f * density),
            Size(rect.width * 0.94f, 8f * density),
        )
        if (light == null) {
            shine = listOf(
                Brush.linearGradient(
                    0f to Color(0x17FFFFFF),
                    0.38f to Color(0x06FFFFFF),
                    0.39f to clear,
                    start = across(168f).first,
                    end = across(168f).second,
                ),
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), clear), rect.top, rect.top + 5 * density),
            )
            reflectionLight = null
        } else {
            val (start, end) = across(bulb.degrees)
            shine = listOf(
                // The outermost colour lies beyond the edge of the gradient, so the gradient is made larger instead.
                ellipse(
                    center,
                    rect.width * 0.95f * 1.15f,
                    rect.height * 1.2f * 1.15f,
                    0f to light.near,
                    0.25f / 1.15f to light.near,
                    0.75f / 1.15f to light.glass,
                    1f to light.edge,
                ),
                Brush.linearGradient(0f to light.edge.copy(alpha = 0f), 0.45f to light.edge.copy(alpha = 0f), 1f to light.edge, start = start, end = end),
                ellipse(center, rect.width * 0.34f, rect.height * 0.62f, 0f to light.hot, 1f to light.hot.copy(alpha = 0f)),
                Brush.verticalGradient(
                    0f to Color(0x14FFFFFF),
                    0.32f to Color(0x04FFFFFF),
                    0.33f to clear,
                    startY = rect.top,
                    endY = rect.bottom,
                ),
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), clear), rect.top, rect.top + 4 * density),
                Brush.verticalGradient(listOf(clear, Color.Black.copy(alpha = 0.3f)), rect.bottom - 3 * density, rect.bottom),
            )
            reflectionLight = ellipse(
                Offset(reflection.left + reflection.width * bulb.x, reflection.center.y),
                // It fades out before the nearer end of the glass.
                reflection.width * minOf(bulb.x, 1 - bulb.x) * 1.1f,
                reflection.height / 2,
                0f to light.glass.copy(alpha = 0.8f),
                1f to light.glass.copy(alpha = 0f),
            )
        }
    }

    /** The ends of a gradient over the whole glass, where 0 degrees points up and 90 to the right. */
    private fun across(degrees: Float): Pair<Offset, Offset> {
        val angle = Math.toRadians(degrees.toDouble())
        val direction = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
        val half = direction * ((abs(rect.width * direction.x) + abs(rect.height * direction.y)) / 2)
        return rect.center - half to rect.center + half
    }

    private fun ellipse(center: Offset, radiusX: Float, radiusY: Float, vararg stops: Pair<Float, Color>): Brush {
        val shader = RadialGradientShader(Offset.Zero, 1f, stops.map { it.second }, stops.map { it.first })
        val matrix = Matrix()
        matrix.setScale(radiusX, radiusY)
        matrix.postTranslate(center.x, center.y)
        shader.setLocalMatrix(matrix)
        return ShaderBrush(shader)
    }

    fun DrawScope.drawGlow() {
        if (light == null) return
        for (layer in 1..7) round(light.glow.copy(alpha = light.glow.alpha * 0.1f), rect.inflate(layer * 1.6f * density), (3 + layer * 1.6f) * density)
        round(light.glass.copy(alpha = 0.3f), rect.inflate(1.2f * density), 4 * density)
    }

    fun DrawScope.drawGlass() {
        val corner = 3 * density
        if (light == null) {
            round(Color.White.copy(alpha = 0.1f), rect.translate(0f, density), corner)
            round(Color(0xFF121415), rect, corner)
        }
        shine.forEach { round(it, rect, corner) }
        val line = rect.deflate(density / 2)
        val rim = if (light == null) Color.Black else lerp(light.edge, Color.Black, 0.5f).copy(alpha = 0.6f)
        drawRoundRect(rim, line.topLeft, line.size, CornerRadius(corner - density / 2), Stroke(density))
        reflectionLight?.let { drawRect(it, reflection.topLeft, reflection.size) }
    }
}
