package com.shennarwp.wheel.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.size
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.components.ChromeLine
import com.shennarwp.wheel.ui.components.GlassFrame
import com.shennarwp.wheel.ui.components.HAZARD_SHARE
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.LargeKeyText
import com.shennarwp.wheel.ui.components.LeftKeyShape
import com.shennarwp.wheel.ui.components.ModernKeyText
import com.shennarwp.wheel.ui.components.NeedleRed
import com.shennarwp.wheel.ui.components.RightKeyShape
import com.shennarwp.wheel.ui.components.W212Colors
import com.shennarwp.wheel.ui.components.drawFlatTriangle
import com.shennarwp.wheel.ui.components.drawGlassTriangle
import com.shennarwp.wheel.ui.components.drawHazardLines
import com.shennarwp.wheel.ui.components.drawHazardRocker
import com.shennarwp.wheel.ui.components.drawHazardTriangle
import com.shennarwp.wheel.ui.components.drawKeyFace
import com.shennarwp.wheel.ui.components.drawKeyGap
import com.shennarwp.wheel.ui.components.drawKnobCap
import com.shennarwp.wheel.ui.components.drawKnobRing
import com.shennarwp.wheel.ui.components.drawRedLines
import com.shennarwp.wheel.ui.components.drawRedTriangle
import com.shennarwp.wheel.ui.components.drawSilverKey
import com.shennarwp.wheel.ui.components.drawSilverSlot
import com.shennarwp.wheel.ui.components.drawStopTriangle
import com.shennarwp.wheel.ui.components.drawTriangleSign
import com.shennarwp.wheel.ui.components.isWideRocker
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Widgets can use neither the fonts nor the drawing code of the app, so each one is a picture drawn by the app.

/** The most pixels in a picture. Android refuses widgets that take too much memory. */
private const val MAX_PIXELS = 1_000_000f

/** Enough for the shadows of the keys. */
private val Margin = 5.dp

private fun isKnob(state: WidgetState, size: DpSize) = state.design == ClusterDesign.W204 && minOf(size.width, size.height) >= 56.dp

/** Where the key is in a widget of [size]. Around it, the home screen shows. */
internal fun widgetKey(state: WidgetState, size: DpSize): DpRect {
    val width = size.width - Margin * 2
    // The knob and the triangle cast a deeper shadow, which needs space below them.
    var shadow = 0.dp
    val key = when {
        state.design == ClusterDesign.W220 && state.isActive -> {
            val scale = min(size.height / 107.dp, width / 128.dp).coerceAtMost(1.2f)
            shadow = 9.dp * scale
            DpSize(128.dp * scale, 98.dp * scale)
        }
        isKnob(state, size) -> {
            shadow = 10.dp
            minOf(width, size.height - shadow).coerceAtMost(108.dp).let { DpSize(it, it) }
        }
        else -> DpSize(width, (size.height - Margin * 2).coerceAtMost(68.dp))
    }
    val x = (size.width - key.width) / 2
    val y = (size.height - key.height - shadow) / 2
    return DpRect(x, y, x + key.width, y + key.height)
}

/** Draws in the design of the app, with the same keys as on its pages. */
internal fun widgetPicture(context: Context, state: WidgetState, size: DpSize): Bitmap = widgetPicture(context, size) { measurer ->
    WidgetPainter(state, measurer, this).key(widgetKey(state, size), isKnob(state, size))
}

/** The pixels per dp in a picture for a widget of [size]. */
private fun pictureScale(context: Context, size: DpSize) = min(context.resources.displayMetrics.density, sqrt(MAX_PIXELS / (size.width.value * size.height.value)))

/** How many pixels of a picture for a widget of [size] are about one dp. */
internal fun coarsePixel(context: Context, size: DpSize) = pictureScale(context, size).roundToInt().coerceAtLeast(1)

/**
 * A picture for a widget of [size]. The text on it follows the text size of the phone, up to [largestText].
 * With a larger [pixel] it is that many times smaller, to be enlarged to one with coarse pixels.
 */
internal fun widgetPicture(context: Context, size: DpSize, largestText: Float = Float.MAX_VALUE, pixel: Int = 1, paint: DrawScope.(TextMeasurer) -> Unit): Bitmap {
    val scale = pictureScale(context, size) / pixel
    val density = Density(scale, context.resources.configuration.fontScale.coerceAtMost(largestText))
    val pixels = with(density) { Size(size.width.toPx(), size.height.toPx()) }
    val image = ImageBitmap(pixels.width.roundToInt().coerceAtLeast(1), pixels.height.roundToInt().coerceAtLeast(1))
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), pixels) {
        paint(TextMeasurer(createFontFamilyResolver(context), LocaleList("en"), density, LayoutDirection.Ltr))
    }
    return image.asAndroidBitmap()
}

/** Draws an icon of the app in a square of [side]. */
internal fun DrawScope.drawIcon(icon: ImageVector, color: Color, x: Float, y: Float, side: Float) {
    val unit = side / icon.viewportWidth
    translate(x, y) {
        scale(unit, unit, Offset.Zero) {
            icon.root.filterIsInstance<VectorPath>().forEach {
                val path = it.pathData.toPath()
                if (it.fill != null) drawPath(path, color)
                if (it.stroke != null) drawPath(path, color, style = Stroke(it.strokeLineWidth, cap = it.strokeLineCap, join = StrokeJoin.Round))
            }
        }
    }
}

private class WidgetPainter(
    private val state: WidgetState,
    private val measurer: TextMeasurer,
    private val draw: DrawScope,
) {
    private fun text(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1, softWrap = false)

    private fun show(text: TextLayoutResult, color: Color, x: Float, y: Float) = draw.drawText(text, color, Offset(x, y))

    private fun icon(icon: ImageVector, color: Color, x: Float, y: Float, side: Float) = draw.drawIcon(icon, color, x, y, side)

    /** Draws with its origin in the corner of [area], and with its size. */
    private fun inside(area: DpRect, block: DrawScope.() -> Unit) = with(draw) {
        val old = drawContext.size
        translate(area.left.toPx(), area.top.toPx()) {
            drawContext.size = Size(area.width.toPx(), area.height.toPx())
            block()
            drawContext.size = old
        }
    }

    fun key(key: DpRect, isKnob: Boolean) = when (state.design) {
        ClusterDesign.W201 -> if (state.isActive) {
            rocker(key)
        } else {
            inside(key) { rounded(12.dp) { drawKeyFace(KeyTone.Primary) } }
            label(key, KeyTone.Primary.content, KeyTone.Primary.content, LargeKeyText)
        }
        ClusterDesign.W204 -> if (isKnob) knob(key) else chromeKey(key)
        ClusterDesign.W206 -> glassKey(key)
        ClusterDesign.W220 -> if (state.isActive) triangle(key) else raisedKey(key)
        ClusterDesign.W212 -> {
            val corner = minOf(14.dp, key.height / 3)
            inside(key) { drawSilverSlot(corner) }
            inside(key.inset(5.dp)) { rounded(corner - 4.dp) { drawSilverKey(0f) } }
            label(key, W212Colors.Ink, W212Colors.Ink, ModernKeyText.copy(fontSize = 20.sp), hazard = { at, side, alpha -> drawHazardTriangle(at, side, alpha) })
        }
        ClusterDesign.R50 -> {
            inside(key) { drawScreen(key.height / 4, state.isLit) }
            val ink = screenInk(state.isLit)
            label(key, ink, ink, draw.displayStyle(22f, ink), hazard = { at, side, alpha -> drawRedLines(at, side, alpha, color = ink) })
        }
        ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> {
            val tone = if (state.isActive) KeyTone.Neutral else KeyTone.Primary
            inside(key) { drawRoundRect(tone.face.top, cornerRadius = CornerRadius(size.height / 2f)) }
            label(key, tone.content, tone.content, ModernKeyText, hazard = { at, side, alpha -> drawFlatTriangle(at, side, alpha) })
        }
    }

    /** The switch of the hazard lights, with the triangle on one half and the name on the other. A small one is a plain key with the triangle. */
    private fun rocker(key: DpRect) {
        val isWide = with(draw) { key.size.toSize() }.isWideRocker
        inside(key) { rounded(12.dp) { if (isWide) drawHazardRocker() else drawKeyFace(KeyTone.Danger) } }
        with(draw) {
            val area = key.size.toSize()
            val dim = if (state.isSaving) 0.45f else 1f
            val small = LargeKeyText.copy(fontSize = 16.sp)
            val names = if (state.isSaving) listOf("Saving trip", "Saving") else listOf("Stop trip", "Stop")
            val name = listOf(names[0] to LargeKeyText, names[0] to small, names[1] to LargeKeyText, names[1] to small)
                .map { (name, look) -> text(name, look) }
                .firstOrNull { isWide && it.size.width <= area.width / 2f - 14.dp.toPx() }
            val half = if (isWide) Size(area.width / 2f, area.height) else area
            val side = minOf(38.dp.toPx(), half.minDimension * 0.7f)
            val left = key.left.toPx()
            val top = key.top.toPx()
            // The triangle is higher than the middle of its square.
            val lift = if (isWide) 0f else side * 0.06f
            drawHazardLines(Offset(left + (half.width - side) / 2f, top + (half.height - side) / 2f - lift), side, dim)
            if (name != null) {
                show(name, Color.White.copy(alpha = dim), left + half.width + (half.width - name.size.width) / 2f, top + (area.height - name.size.height) / 2f)
            }
        }
    }

    private fun knob(key: DpRect) {
        // The keys beside the knob are only there for the look, as on the home page.
        val right = with(draw) { size.width.toDp() } - Margin
        val side = key.left - Margin
        if (side >= 14.dp) {
            val height = key.height * 0.71f
            val top = key.top + (key.height - height) / 2
            val middle = key.left + key.width / 2
            sideKey(DpRect(Margin, top, middle, top + height), LeftKeyShape, WheelIcons.PreviousTrack, side, isLeft = true)
            sideKey(DpRect(middle, top, right, top + height), RightKeyShape, WheelIcons.NextTrack, side, isLeft = false)
        }
        inside(key) {
            val radius = size.minDimension / 2f
            drawKnobRing(radius)
            drawKnobCap(radius * 0.79f, pressed = false)
        }
        with(draw) {
            val side = key.width.toPx()
            val dim = if (state.isSaving) 0.45f else 1f
            val name = text(if (state.isSaving) "Saving" else if (state.isRecording) "Stop" else "Start", WheelType.Section.copy(fontSize = (16f * key.width.value / 108f).coerceIn(12f, 16f).sp, lineHeight = 20.sp))
            val fits = name.size.width <= side * 0.6f
            val sign = side * if (state.isActive) (if (fits) HAZARD_SHARE else 0.44f) else if (fits) 0.21f else 0.3f
            val gap = side * if (state.isActive) 0.01f else 0.04f
            val height = sign + if (fits) gap + name.size.height else 0f
            val x = (key.left + key.width / 2).toPx()
            val y = (key.top + key.height / 2).toPx() - height / 2f
            if (state.isActive) drawRedTriangle(Offset(x - sign / 2f, y), sign, dim) else icon(WheelIcons.Play, WheelColors.Accent.copy(alpha = dim), x - sign / 2f, y, sign)
            if (fits) show(name, WheelColors.Ink.copy(alpha = dim), x - name.size.width / 2f, y + sign + gap)
        }
    }

    private fun sideKey(area: DpRect, shape: Shape, sign: ImageVector, visible: Dp, isLeft: Boolean) {
        inside(area) {
            shaped(shape) { drawKeyFace(KeyTone.Neutral) }
            (shape.createOutline(size, layoutDirection, this) as? Outline.Generic)?.let { drawPath(it.path, ChromeLine, style = Stroke(1.8.dp.toPx())) }
        }
        if (visible < 32.dp) return
        with(draw) {
            val side = minOf(26.dp, visible * 0.6f)
            val x = if (isLeft) area.left + (visible - side) / 2 else area.right - (visible + side) / 2
            icon(sign, WheelColors.Ink, x.toPx(), (area.top + (area.height - side) / 2).toPx(), side.toPx())
        }
    }

    /** For widgets that are too low for the knob. */
    private fun chromeKey(key: DpRect) {
        inside(key) {
            rounded(6.dp) {
                drawRect(Color(0xFF050506))
                val line = 2.dp.toPx()
                drawRect(ChromeLine, size = Size(size.width, line))
                drawRect(ChromeLine, Offset(0f, size.height - line), Size(size.width, line))
            }
        }
        val face = DpRect(key.left, key.top + 4.dp, key.right, key.bottom - 4.dp)
        inside(face) { drawKeyFace(KeyTone.Neutral) }
        label(face, WheelColors.Accent, WheelColors.Ink, LargeKeyText, hazard = { at, side, alpha -> drawRedTriangle(at, side, alpha) })
    }

    private fun glassKey(key: DpRect) {
        inside(key) { rounded(18.dp) { drawRect(GlassFrame) } }
        inside(key.inset(2.dp)) { rounded(16.dp) { drawKeyFace(KeyTone.Neutral) } }
        label(key, NeedleRed, WheelColors.Ink, WheelType.BodyBold.copy(fontSize = 18.sp), 26.dp, hazard = { at, side, alpha -> drawGlassTriangle(at, side, alpha) })
    }

    private fun raisedKey(key: DpRect) {
        val corner = minOf(15.dp, key.height / 3)
        inside(key) {
            drawKeyGap(corner)
            rounded(corner) { drawKeyFace(KeyTone.Neutral, corner = corner) }
        }
        label(key, WheelColors.Accent, WheelColors.Ink, LargeKeyText.copy(fontSize = 20.sp))
    }

    private fun triangle(key: DpRect) {
        inside(key) { drawStopTriangle() }
        with(draw) {
            val unit = key.width.toPx() / 128f
            val dim = Color.White.copy(alpha = if (state.isSaving) 0.45f else 1f)
            val size = (18f * key.width.value / 128f).sp
            val name = listOf(if (state.isSaving) "Saving" else "Stop trip", if (state.isSaving) "Saving" else "Stop")
                .map { text(it, WheelType.BodyBold.copy(fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold)) }
                .firstOrNull { it.size.width <= 84 * unit }
                ?.takeIf { size.value >= 11f }
            val sign = (if (name != null) 34f else 46f) * unit
            val x = (key.left + key.width / 2).toPx()
            val y = key.top.toPx() + (if (name != null) 23f else 32f) * unit
            drawTriangleSign(Offset(x - sign / 2f, y), sign, dim.alpha)
            if (name != null) show(name, dim, x - name.size.width / 2f, key.top.toPx() + 72f * unit - name.size.height / 2f)
        }
    }

    /** The sign and the name of the key in one line. Leaves out what does not fit. [hazard] draws the sign for stopping, if it is a triangle. */
    private fun label(key: DpRect, signColor: Color, textColor: Color, style: TextStyle, signSize: Dp = 22.dp, hazard: (DrawScope.(Offset, Float, Float) -> Unit)? = null) = with(draw) {
        val drawHazard = hazard.takeIf { state.isActive }
        val dim = if (state.isSaving) 0.45f else 1f
        val names = when {
            state.isSaving -> listOf("Saving trip", "Saving")
            state.isRecording -> listOf("Stop trip", "Stop")
            else -> listOf("Start trip", "Start")
        }
        val sign = if (state.isActive) WheelIcons.Stop else if (signColor == NeedleRed) WheelIcons.PlayOutlined else WheelIcons.Play
        val side = minOf(if (drawHazard != null) 28.dp else signSize, key.height * 0.6f).toPx()
        val gap = 9.dp.toPx()
        val room = (key.width - 16.dp).toPx() - side - gap
        val small = style.copy(fontSize = 16.sp)
        val name = listOf(names[0] to style, names[0] to small, names[1] to style, names[1] to small)
            .map { (name, look) -> text(name, look) }
            .firstOrNull { it.size.width <= room && it.size.height <= key.height.toPx() }
        val width = side + if (name != null) gap + name.size.width else 0f
        val x = (key.left + key.width / 2).toPx() - width / 2f
        val y = (key.top + key.height / 2).toPx()
        if (drawHazard != null) drawHazard(Offset(x, y - side / 2f), side, dim) else icon(sign, signColor.copy(alpha = dim), x, y - side / 2f, side)
        if (name != null) show(name, textColor.copy(alpha = dim), x + side + gap, y - name.size.height / 2f)
    }
}

private fun DpRect.inset(by: Dp) = DpRect(left + by, top + by, right - by, bottom - by)

private fun DrawScope.shaped(shape: Shape, block: DrawScope.() -> Unit) {
    val path = when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Generic -> outline.path
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    }
    clipPath(path) { block() }
}

private fun DrawScope.rounded(corner: Dp, block: DrawScope.() -> Unit) {
    val path = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner.toPx()))) }
    clipPath(path) { block() }
}
