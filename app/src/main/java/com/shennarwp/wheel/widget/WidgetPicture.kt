package com.shennarwp.wheel.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.res.imageResource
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.shennarwp.wheel.R
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.components.ChromeLine
import com.shennarwp.wheel.ui.components.GlassFrame
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.LargeKeyText
import com.shennarwp.wheel.ui.components.LeftKeyShape
import com.shennarwp.wheel.ui.components.ModernKeyText
import com.shennarwp.wheel.ui.components.NeedleRed
import com.shennarwp.wheel.ui.components.RightKeyShape
import com.shennarwp.wheel.ui.components.TrayShape
import com.shennarwp.wheel.ui.components.drawKeyFace
import com.shennarwp.wheel.ui.components.drawKeyGap
import com.shennarwp.wheel.ui.components.drawKnobCap
import com.shennarwp.wheel.ui.components.drawKnobRing
import com.shennarwp.wheel.ui.components.drawStopTriangle
import com.shennarwp.wheel.ui.components.drawWood
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Widgets can use neither the fonts nor the drawing code of the app, so each one is a picture drawn by the app.

private val Margin = 8.dp

/** The most pixels in a picture. Android refuses widgets that take too much memory. */
private const val MAX_PIXELS = 1_000_000f

/**
 * Where the parts of a widget are. Only the [key] can be tapped to start or stop a trip.
 * [hasKnob] is true if there is enough space for the round key of the W204 design.
 */
internal class WidgetLayout(val status: DpRect?, val keys: DpRect, val key: DpRect, val hasKnob: Boolean)

private fun DpRect.centered(size: DpSize): DpRect {
    val x = left + (width - size.width) / 2
    val y = top + (height - size.height) / 2
    return DpRect(x, y, x + size.width, y + size.height)
}

internal fun widgetLayout(state: WidgetState, size: DpSize): WidgetLayout {
    val w220 = state.design == ClusterDesign.W220
    val isTall = size.height >= 110.dp
    val isWide = !isTall && size.width >= 230.dp
    val right = size.width - Margin
    val bottom = size.height - Margin
    val tallest = when (state.design) {
        ClusterDesign.W204 -> 108.dp
        ClusterDesign.W220 -> 104.dp
        else -> 62.dp
    }
    val keys = when {
        // The wooden console reaches the edges of the widget.
        w220 && isTall -> DpRect(0.dp, size.height - (size.height * 0.52f).coerceAtMost(tallest), size.width, size.height)
        w220 -> DpRect(if (isWide) size.width / 2 else 0.dp, 0.dp, size.width, size.height)
        isTall -> {
            val height = if (state.design == ClusterDesign.W204) size.height * 0.52f else (size.height * 0.4f).coerceAtLeast(50.dp)
            DpRect(Margin, bottom - height.coerceAtMost(tallest), right, bottom)
        }
        else -> DpRect(if (isWide) size.width / 2 else Margin, Margin, right, bottom)
            .let { it.centered(DpSize(it.width, it.height.coerceAtMost(tallest))) }
    }
    val across = minOf(keys.width, keys.height)
    val hasKnob = state.design == ClusterDesign.W204 && across >= 64.dp
    val key = when {
        w220 && state.isActive -> {
            val scale = min((keys.height - 6.dp) / 98.dp, (keys.width - 6.dp) / 128.dp).coerceAtMost(1f)
            keys.centered(DpSize(128.dp * scale, 98.dp * scale))
        }
        w220 -> keys.centered(DpSize(keys.width - 24.dp, (keys.height - 18.dp).coerceAtMost(62.dp)))
        hasKnob -> keys.centered(DpSize(across, across))
        else -> keys
    }
    val status = when {
        isTall -> DpRect(Margin + 4.dp, Margin, right - 4.dp, keys.top - 6.dp)
        isWide -> DpRect(Margin + 4.dp, Margin, keys.left - 8.dp, bottom)
        else -> null
    }
    return WidgetLayout(status, keys, key, hasKnob)
}

/** Draws in the design of the app, with the same keys as on its pages. */
internal fun widgetPicture(context: Context, state: WidgetState, size: DpSize): Bitmap {
    val screen = context.resources.displayMetrics.density
    val scale = min(screen, sqrt(MAX_PIXELS / (size.width.value * size.height.value)))
    val density = Density(scale, context.resources.configuration.fontScale)
    val pixels = with(density) { Size(size.width.toPx(), size.height.toPx()) }
    val image = ImageBitmap(pixels.width.roundToInt().coerceAtLeast(1), pixels.height.roundToInt().coerceAtLeast(1))
    val layout = widgetLayout(state, size)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), pixels) {
        WidgetPainter(context, state, TextMeasurer(createFontFamilyResolver(context), LocaleList("en"), density, LayoutDirection.Ltr), this).run {
            drawable(state.design.panel, DpRect(0.dp, 0.dp, size.width, size.height))
            layout.status?.let(::status)
            keys(layout)
        }
    }
    return image.asAndroidBitmap()
}

private class WidgetPainter(
    private val context: Context,
    private val state: WidgetState,
    private val measurer: TextMeasurer,
    private val draw: DrawScope,
) {
    fun drawable(id: Int, area: DpRect) = with(draw) {
        val drawable = checkNotNull(ContextCompat.getDrawable(context, id))
        // Lines and corners of drawables are made for the density of the screen, and not for that of the picture.
        val unit = density / context.resources.displayMetrics.density
        scale(unit, unit, Offset.Zero) {
            drawIntoCanvas {
                fun px(value: Dp) = (value.toPx() / unit).roundToInt()
                drawable.setBounds(px(area.left), px(area.top), px(area.right), px(area.bottom))
                drawable.draw(it.nativeCanvas)
            }
        }
    }

    private fun text(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1, softWrap = false)

    private fun show(text: TextLayoutResult, color: Color, x: Float, y: Float) = draw.drawText(text, color, Offset(x, y))

    /** Draws an icon of the app in a square of [side]. */
    private fun icon(icon: ImageVector, color: Color, x: Float, y: Float, side: Float) = with(draw) {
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

    /** Draws with its origin in the corner of [area], and with its size. */
    private fun inside(area: DpRect, block: DrawScope.() -> Unit) = with(draw) {
        val old = drawContext.size
        translate(area.left.toPx(), area.top.toPx()) {
            drawContext.size = Size(area.width.toPx(), area.height.toPx())
            block()
            drawContext.size = old
        }
    }

    fun status(area: DpRect) = with(draw) {
        val dial = minOf(area.height, area.width * 0.38f, 72.dp)
        val top = area.top + (area.height - dial) / 2
        drawable(state.design.dial(state.isRecording), DpRect(area.left, top, area.left + dial, top + dial))
        val x = (area.left + dial + 9.dp).toPx()
        val room = area.right.toPx() - x
        val since = state.since
        val lines = when {
            state.isSaving -> listOf("Saving")
            since == null -> listOf("Ready")
            else -> listOf("Since $since", since)
        }
        val second = lines.map { text(it, WheelType.Row.copy(fontSize = 14.sp)) }.let { all -> all.firstOrNull { it.size.width <= room } ?: all.last() }
        val first = text("Wheel", WheelType.Section.copy(lineHeight = 22.sp)).takeIf { it.size.width <= room && it.size.height + second.size.height <= area.height.toPx() }
        val height = second.size.height + (first?.size?.height ?: 0)
        val y = (area.top + area.height / 2).toPx() - height / 2f
        first?.let { show(it, WheelColors.Ink, x, y) }
        show(second, if (state.isRecording) WheelColors.Accent else WheelColors.Muted, x, y + (first?.size?.height ?: 0))
    }

    fun keys(layout: WidgetLayout) {
        val key = layout.key
        when (state.design) {
            ClusterDesign.W201 -> trayKey(key)
            ClusterDesign.W204 -> if (layout.hasKnob) knob(layout) else chromeKey(key)
            ClusterDesign.W206 -> glassKey(key)
            ClusterDesign.W220 -> {
                wood(layout.keys)
                if (state.isActive) triangle(key) else raisedKey(key)
            }
            ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN -> {
                inside(key) { drawRoundRect(KeyTone.Primary.face.top, cornerRadius = CornerRadius(size.height / 2f)) }
                label(key, KeyTone.Primary.content, KeyTone.Primary.content, ModernKeyText)
            }
        }
    }

    private fun trayKey(key: DpRect) {
        val tone = if (state.isActive) KeyTone.Danger else KeyTone.Primary
        inside(key) {
            shaped(TrayShape) {
                drawRect(WheelColors.Well)
                drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = 6.dp.toPx()))
            }
            val line = 1.dp.toPx()
            drawRoundRect(WheelColors.WellBorder, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(12.5.dp.toPx()), Stroke(line))
        }
        inside(key.inset(4.dp)) { rounded(9.dp) { drawKeyFace(tone, pressed = false) } }
        label(key.inset(4.dp), tone.content, tone.content, LargeKeyText)
    }

    private val knobColor get() = if (state.isActive) WheelColors.Red else WheelColors.Accent

    private fun knob(layout: WidgetLayout) {
        val key = layout.key
        val side = (layout.keys.width - key.width) / 2
        // The keys beside the knob are only there for the look, as on the home page.
        if (side >= 14.dp) {
            val height = key.height * 0.71f
            val top = key.top + (key.height - height) / 2
            val middle = layout.keys.left + layout.keys.width / 2
            sideKey(DpRect(layout.keys.left, top, middle, top + height), LeftKeyShape, WheelIcons.PreviousTrack, side, isLeft = true)
            sideKey(DpRect(middle, top, layout.keys.right, top + height), RightKeyShape, WheelIcons.NextTrack, side, isLeft = false)
        }
        inside(key) {
            // The ring leaves room for its shadow within the widget.
            val radius = size.minDimension / 2f - 3.dp.toPx()
            drawKnobRing(radius)
            drawKnobCap(radius * 0.79f, pressed = false)
        }
        with(draw) {
            val side = key.width.toPx()
            val dim = if (state.isSaving) 0.45f else 1f
            val name = text(if (state.isSaving) "Saving" else if (state.isRecording) "Stop" else "Start", WheelType.Section.copy(fontSize = (16f * key.width.value / 108f).coerceIn(12f, 16f).sp, lineHeight = 20.sp))
            val fits = name.size.width <= side * 0.6f
            val sign = side * if (fits) 0.21f else 0.3f
            val gap = side * 0.04f
            val height = sign + if (fits) gap + name.size.height else 0f
            val x = (key.left + key.width / 2).toPx()
            val y = (key.top + key.height / 2).toPx() - height / 2f
            icon(if (state.isActive) WheelIcons.Stop else WheelIcons.Play, knobColor.copy(alpha = dim), x - sign / 2f, y, sign)
            if (fits) show(name, WheelColors.Ink.copy(alpha = dim), x - name.size.width / 2f, y + sign + gap)
        }
    }

    private fun sideKey(area: DpRect, shape: Shape, sign: ImageVector, visible: Dp, isLeft: Boolean) {
        inside(area) {
            shaped(shape) { drawKeyFace(KeyTone.Neutral, pressed = false) }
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
        inside(face) { drawKeyFace(KeyTone.Neutral, pressed = false) }
        label(face, knobColor, WheelColors.Ink, LargeKeyText)
    }

    private fun glassKey(key: DpRect) {
        inside(key) { rounded(18.dp) { drawRect(GlassFrame) } }
        inside(key.inset(2.dp)) { rounded(16.dp) { drawKeyFace(KeyTone.Neutral, pressed = false) } }
        label(key, NeedleRed, WheelColors.Ink, WheelType.BodyBold.copy(fontSize = 18.sp), 26.dp)
    }

    private fun wood(area: DpRect) = with(draw) {
        val wood = ImageBitmap.imageResource(context.resources, R.drawable.wood_w220)
        val edge = 2.5.dp.toPx()
        val frame = Path().apply { addRoundRect(RoundRect(edge, edge, size.width - edge, size.height - edge, CornerRadius(17.5.dp.toPx()))) }
        clipPath(frame) {
            translate(area.left.toPx(), area.top.toPx()) {
                drawWood(wood, Size(area.width.toPx(), area.height.toPx()))
                if (area.left > 0.dp) {
                    val line = 1.dp.toPx()
                    drawRect(Color(0xFF38393A), Offset(-3 * line, 0f), Size(2 * line, area.height.toPx()))
                    drawRect(Color.Black, Offset(-line, 0f), Size(line, area.height.toPx()))
                }
            }
        }
    }

    private fun raisedKey(key: DpRect) {
        val corner = minOf(15.dp, key.height / 3)
        inside(key) {
            drawKeyGap(corner)
            rounded(corner) { drawKeyFace(KeyTone.Neutral, pressed = false, corner) }
        }
        label(key, WheelColors.Accent, WheelColors.Ink, LargeKeyText.copy(fontSize = 20.sp))
    }

    private fun triangle(key: DpRect) {
        inside(key) { drawStopTriangle(pressed = false) }
        with(draw) {
            val unit = key.width.toPx() / 128f
            val dim = Color.White.copy(alpha = if (state.isSaving) 0.45f else 1f)
            val size = (18f * key.width.value / 128f).sp
            val name = listOf(if (state.isSaving) "Saving" else "Stop trip", if (state.isSaving) "Saving" else "Stop")
                .map { text(it, WheelType.BodyBold.copy(fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold)) }
                .firstOrNull { it.size.width <= 84 * unit }
                ?.takeIf { size.value >= 11f }
            val sign = (if (name != null) 20f else 28f) * unit
            val x = (key.left + key.width / 2).toPx()
            val y = key.top.toPx() + (if (name != null) 32f else 42f) * unit
            drawRect(dim, Offset(x - sign / 2f, y), Size(sign, sign))
            if (name != null) show(name, dim, x - name.size.width / 2f, key.top.toPx() + 72f * unit - name.size.height / 2f)
        }
    }

    /** The sign and the name of the key in one line. Leaves out what does not fit. */
    private fun label(key: DpRect, signColor: Color, textColor: Color, style: TextStyle, signSize: Dp = 22.dp) = with(draw) {
        val dim = if (state.isSaving) 0.45f else 1f
        val names = when {
            state.isSaving -> listOf("Saving trip", "Saving")
            state.isRecording -> listOf("Stop trip", "Stop")
            else -> listOf("Start trip", "Start")
        }
        val outlined = signColor == NeedleRed
        val sign = when {
            state.isActive -> if (outlined) WheelIcons.StopOutlined else WheelIcons.Stop
            else -> if (outlined) WheelIcons.PlayOutlined else WheelIcons.Play
        }
        val side = minOf(signSize, key.height * 0.6f).toPx()
        val gap = 9.dp.toPx()
        val room = (key.width - 16.dp).toPx() - side - gap
        val small = style.copy(fontSize = 16.sp)
        val name = listOf(names[0] to style, names[0] to small, names[1] to style, names[1] to small)
            .map { (name, look) -> text(name, look) }
            .firstOrNull { it.size.width <= room && it.size.height <= key.height.toPx() }
        val width = side + if (name != null) gap + name.size.width else 0f
        val x = (key.left + key.width / 2).toPx() - width / 2f
        val y = (key.top + key.height / 2).toPx()
        icon(sign, signColor.copy(alpha = dim), x, y - side / 2f, side)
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

private val ClusterDesign.panel: Int
    get() = when (this) {
        ClusterDesign.W201 -> R.drawable.widget_panel
        ClusterDesign.W204 -> R.drawable.widget_panel_w204
        ClusterDesign.W206 -> R.drawable.widget_panel_w206
        ClusterDesign.W220 -> R.drawable.widget_panel_w220
        ClusterDesign.LIGHT_BLUE -> R.drawable.widget_panel_light_blue
        ClusterDesign.DARK_GREEN -> R.drawable.widget_panel_dark_green
    }

private fun ClusterDesign.dial(isRecording: Boolean): Int = when (this) {
    ClusterDesign.W201 -> if (isRecording) R.drawable.widget_dial_recording else R.drawable.widget_dial_idle
    ClusterDesign.W204 -> if (isRecording) R.drawable.widget_dial_recording_w204 else R.drawable.widget_dial_idle_w204
    ClusterDesign.W206 -> if (isRecording) R.drawable.widget_dial_recording_w206 else R.drawable.widget_dial_idle_w206
    ClusterDesign.W220 -> if (isRecording) R.drawable.widget_dial_recording_w220 else R.drawable.widget_dial_idle_w220
    ClusterDesign.LIGHT_BLUE -> if (isRecording) R.drawable.widget_dial_recording_light_blue else R.drawable.widget_dial_idle_light_blue
    ClusterDesign.DARK_GREEN -> if (isRecording) R.drawable.widget_dial_recording_dark_green else R.drawable.widget_dial_idle_dark_green
}
