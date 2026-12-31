package com.shennarwp.wheel.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.DialFont
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.ScreenFont
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.delay

/** What the W212 design prints on silver, and its red lights. */
internal object W212Colors {
    val Ink = Color(0xFF24282B)
    val Muted = Color(0xFF4A5152)
    /** Red print on silver keys and white rows. */
    val RedInk = Color(0xFFA3120B)
    val Line = Color(0xFFFF3427)
    val Unlit = Color(0xFF34393D)
}

// Surfaces

/** The finest lines of brushed metal, which run from top to bottom. */
private val BrushedLines by lazy {
    val pixels = intArrayOf(0x10FFFFFF, 0x10FFFFFF, 0x0A000000, 0x0A000000, 0, 0)
    ShaderBrush(ImageShader(Bitmap.createBitmap(pixels, pixels.size, 1, Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** Dark plastic with light on its upper edge. Below that it has one colour, which the rows of a list can match. */
internal fun DrawScope.drawW212Panel() {
    drawRect(WheelColors.Background)
    val lit = 110.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2B2F33), WheelColors.Background), endY = lit), size = Size(size.width, lit))
}

/** It only changes sideways, so that the lines of a long list share one frame. */
private val ChromeFrame = Brush.horizontalGradient(
    0f to Color(0xFFD9DDE0), 0.12f to Color(0xFF8D9296), 0.3f to Color(0xFFF6F8F9), 0.46f to Color(0xFF6A6F73), 0.62f to Color(0xFFDCE0E2), 0.82f to Color(0xFF777C80), 1f to Color(0xFFC9CDD0),
)

/** The chrome edge and the black one inside of it. */
private val FrameWidth = 5.dp
internal val W212CardShape = RoundedCornerShape(17.dp)

/** A screen behind black glass in a chrome frame. The lines of a long list open it at the top or at the bottom, where the next one goes on. */
internal fun Modifier.glassScreen(opensUp: Boolean = false, opensDown: Boolean = false, corner: Dp = 17.dp): Modifier {
    val top = if (opensUp) 0.dp else corner - FrameWidth
    val bottom = if (opensDown) 0.dp else corner - FrameWidth
    return drawBehind { drawGlassScreen(corner, opensUp, opensDown) }
        .padding(start = FrameWidth, end = FrameWidth, top = if (opensUp) 0.dp else FrameWidth, bottom = if (opensDown) 0.dp else FrameWidth)
        .clip(RoundedCornerShape(top, top, bottom, bottom))
}

internal fun DrawScope.drawGlassScreen(corner: Dp, opensUp: Boolean = false, opensDown: Boolean = false) {
    val beyond = corner.toPx() * 2
    val top = if (opensUp) -beyond else 0f
    val bottom = size.height + if (opensDown) beyond else 0f
    fun plate(inset: Float, brush: Brush, alpha: Float = 1f) =
        drawRoundRect(brush, Offset(inset, top + inset), Size(size.width - 2 * inset, bottom - top - 2 * inset), CornerRadius(corner.toPx() - inset), alpha = alpha)

    val reach = 12.dp.toPx()
    clipRect(-reach, if (opensUp) 0f else -reach, size.width + reach, if (opensDown) size.height else size.height + reach) {
        if (!ClusterStyle.isSimple) translate(top = 4.dp.toPx()) { for (layer in 1..4) plate(-layer * 1.3f.dp.toPx(), SolidColor(Color.Black), 0.2f) }
        plate(-1.dp.toPx(), SolidColor(Color.Black))
        plate(0f, ChromeFrame)
        plate(2.dp.toPx(), SolidColor(Color(0xFF0A0B0C)))
        plate(FrameWidth.toPx(), SolidColor(WheelColors.Panel))
        // Light on the glass.
        if (!opensUp && !opensDown) {
            val end = Offset(size.width * 0.62f, size.width * 0.34f)
            plate(FrameWidth.toPx(), Brush.linearGradient(0f to Color.White.copy(alpha = 0.10f), 0.62f to Color.White.copy(alpha = 0.035f), 0.63f to Color.Transparent, start = Offset.Zero, end = end))
        }
    }
}

private val BarFace = arrayOf(
    0f to Color(0xFFE4EAE8), 0.07f to Color(0xFFA6B0AE), 0.45f to Color(0xFF697371), 0.48f to Color(0xFF15181A), 0.8f to Color(0xFF060707), 1f to Color(0xFF1F2324),
)

/** A glossy bar of the menus. With [isLit], a red line glows at its lower edge. */
internal fun DrawScope.drawGlossBar(isLit: Boolean = true) {
    drawRect(Brush.verticalGradient(*BarFace))
    if (!isLit) return
    val line = 2.dp.toPx()
    val glow = 9.dp.toPx()
    if (!ClusterStyle.isSimple) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99E1251B)), size.height - glow, size.height), Offset(0f, size.height - glow), Size(size.width, glow))
    drawRect(W212Colors.Line, Offset(0f, size.height - line), Size(size.width, line))
}

/** The title of a screen in a glossy bar, with [trailing] at its end. */
@Composable
internal fun ScreenBar(title: String, modifier: Modifier = Modifier, isLow: Boolean = false, trailing: @Composable RowScope.() -> Unit = {}) = Row(
    modifier.fillMaxWidth().heightIn(min = if (isLow) 34.dp else 40.dp).drawBehind { drawGlossBar() }.padding(start = 12.dp, end = 12.dp, top = if (isLow) 4.dp else 7.dp, bottom = if (isLow) 6.dp else 9.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically,
) {
    Text(title, Modifier.weight(1f).semantics { heading() }, style = barText().copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
    trailing()
}

/** What stands on a glossy bar, which is grey behind its upper half. */
@Composable
internal fun barText(): TextStyle = WheelType.Section.copy(fontWeight = FontWeight.Medium, shadow = Shadow(Color.Black, Offset(0f, 2f), 4f))

/** A screen with its [title] in a bar. */
@Composable
internal fun TitledScreen(title: String, modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(0.dp), isLow: Boolean = false, trailing: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().glassScreen()) {
        ScreenBar(title, isLow = isLow, trailing = trailing)
        Column(Modifier.padding(padding), content = content)
    }

/** The row that the red cursor is on. */
private val WhiteRow = Brush.verticalGradient(0f to Color.White, 0.12f to Color(0xFFF1F5F4), 0.6f to Color(0xFFCCD4D2), 1f to Color(0xFFB4BEBC))

internal fun Modifier.selectedRow(): Modifier = drawBehind {
    drawRect(WhiteRow)
    val line = 3.dp.toPx()
    drawRect(W212Colors.Line, Offset(0f, size.height - line), Size(size.width, line))
}

/** The heading of a month, which is the upper end of the screen with its rows. They scroll away behind it. */
@Composable
internal fun MonthScreenBar(month: String, summary: String) = Box(Modifier.fillMaxWidth().then(rowBackground()).padding(top = 10.dp).glassScreen(opensDown = true)) {
    ScreenBar(month) { Text(summary, style = TextStyle(fontFamily = DialFont, fontSize = 15.sp, lineHeight = 20.sp, shadow = Shadow(Color.Black, Offset(0f, 2f), 4f)), maxLines = 1) }
}

/** Figures side by side on a screen, each below its label. On a card there is no frame. */
@Composable
internal fun ScreenFigures(figures: Array<out Pair<String, String>>, modifier: Modifier, isOnCard: Boolean) = Row(
    modifier.fillMaxWidth().then(if (isOnCard) Modifier else Modifier.glassScreen().padding(vertical = 9.dp)).height(IntrinsicSize.Min),
) {
    figures.forEachIndexed { index, (label, value) ->
        if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().drawBehind { drawRect(ModernColors.TonalTrack) })
        val start = if (isOnCard && index == 0) 0.dp else 12.dp
        Column(Modifier.weight(1f).padding(start = start, end = 4.dp).semantics(mergeDescendants = true) {}) {
            Caption(label)
            Text(value, style = WheelType.Figure, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// Keys

/** True for keys that share a [silverSlot], which have no gap of their own around them. */
internal val LocalInSlot = compositionLocalOf { false }

private val SilverFace = Brush.verticalGradient(
    0f to Color.White, 0.07f to Color(0xFFEEF1F3), 0.2f to Color(0xFFCFD5D8), 0.48f to Color(0xFFAEB5B9), 0.66f to Color(0xFFC3C9CD), 0.84f to Color(0xFFA2A9AD), 0.93f to Color(0xFF6C7276), 1f to Color(0xFF4A4F53),
)
private val PressedFace = Brush.verticalGradient(0f to Color(0xFF6D7377), 0.16f to Color(0xFF969DA1), 0.6f to Color(0xFFAAB1B5), 1f to Color(0xFFBCC2C6))

/** A key of brushed metal with round edges, which is in the shade while it is held in. */
internal fun DrawScope.drawSilverKey(press: Float) {
    drawRect(SilverFace)
    if (press > 0f) drawRect(PressedFace, alpha = press)
    if (!ClusterStyle.isSimple) drawRect(BrushedLines)
    val edge = 3.dp.toPx()
    drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.Transparent), endX = edge), size = Size(edge, size.height), alpha = 1f - press)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)), startX = size.width - edge, endX = size.width), Offset(size.width - edge, 0f), Size(edge, size.height))
    if (press > 0f) {
        val shade = 8.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent), endY = shade), size = Size(size.width, shade), alpha = press)
    }
}

/** The colour of print on a silver key that would be [color] on a dark one. */
internal fun inkOnSilver(color: Color): Color = when (color) {
    WheelColors.Ink -> W212Colors.Ink
    WheelColors.Accent, WheelColors.Red, WheelColors.RedInk -> W212Colors.RedInk
    WheelColors.Warning -> Color(0xFF8A4600)
    else -> color
}

/** The black opening that silver keys sit in, with the bright edge of the panel around it. */
internal fun Modifier.silverSlot(corner: Dp = 11.dp, padding: Dp = 4.dp): Modifier = drawBehind { drawSilverSlot(corner) }.padding(start = padding, end = padding, top = padding, bottom = padding + 1.dp)

internal fun DrawScope.drawSilverSlot(corner: Dp) {
    fun plate(inset: Dp, brush: Brush) = inset.toPx().let {
        drawRoundRect(brush, Offset(it, it), Size(size.width - 2 * it, size.height - 2 * it), CornerRadius((corner.toPx() - it).coerceAtLeast(0f)))
    }
    plate(0.dp, Brush.verticalGradient(listOf(Color(0xFF3C4043), Color(0xFF7D8387))))
    plate(1.dp, SolidColor(Color(0xFF020203)))
}

/** A row of silver keys in one opening. */
@Composable
internal fun SilverKeys(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.silverSlot(), Arrangement.spacedBy(3.dp)) {
    CompositionLocalProvider(LocalInSlot provides true) { content() }
}

/** The small light of a silver key, a slit that is dark while it is off. */
@Composable
internal fun SlitLamp(lit: Boolean, color: Color = W212Colors.Line, modifier: Modifier = Modifier) = Canvas(modifier.size(20.dp, 4.dp)) {
    val corner = CornerRadius(size.height / 2)
    if (!lit) {
        drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(0f, 1.dp.toPx()), cornerRadius = corner)
        drawRoundRect(Color(0xFF3B3F43), cornerRadius = corner)
        return@Canvas
    }
    if (!ClusterStyle.isSimple) for (layer in 1..5) {
        val spread = layer * 1.6f.dp.toPx()
        drawRoundRect(color.copy(alpha = 0.16f), Offset(-spread, -spread), Size(size.width + 2 * spread, size.height + 2 * spread), CornerRadius(corner.x + spread))
    }
    drawRoundRect(color, Offset(-1.dp.toPx(), -1.dp.toPx()), Size(size.width + 2.dp.toPx(), size.height + 2.dp.toPx()), CornerRadius(corner.x + 1.dp.toPx()), alpha = 0.8f)
    drawRoundRect(Color(0xFFFFF4F0), cornerRadius = corner)
}

/** The options as silver keys in one opening. The selected one stays in, with its light on. */
@Composable
internal fun <T> SilverSelector(options: List<Pair<T, String>>, selected: Set<T>, role: Role, onSelect: (T) -> Unit, modifier: Modifier, height: Dp) =
    Row(modifier.silverSlot().selectableGroup(), Arrangement.spacedBy(3.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value in selected
            Column(
                Modifier
                    .weight(1f)
                    .height(height - 5.dp)
                    .clip(KeyShape)
                    .drawBehind { drawSilverKey(if (isSelected) 1f else 0f) }
                    .selectable(isSelected, role = role) { onSelect(value) }
                    .padding(start = 4.dp, end = 4.dp, top = if (isSelected) 2.dp else 0.dp),
                Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                SlitLamp(isSelected)
                Text(label, style = WheelType.RowBold.copy(fontSize = 15.sp), color = W212Colors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

/** A silver key for a tab with a red light. It has no name on it, as there are only a few. */
@Composable
internal fun SilverTab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val isIn = selected || pressed
    Column(
        modifier.clip(KeyShape).drawBehind { drawSilverKey(if (isIn) 1f else 0f) }.selectable(selected, interaction, indication = null, role = Role.Tab, onClick = onClick).padding(top = if (isIn) 2.dp else 0.dp),
        Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        SlitLamp(selected)
        Icon(icon, label, Modifier.size(24.dp), if (selected) Color(0xFF0E1011) else Color(0xFF3A3E42))
    }
}

/** A silver key at the end of a row, which stays in with a green light while on. */
@Composable
internal fun SilverSwitch(checked: Boolean, press: State<Float>) = Column(
    Modifier.silverSlot(corner = 9.dp, padding = 3.dp).size(56.dp, 36.dp).clip(RoundedCornerShape(6.dp)).drawBehind { drawSilverKey(if (checked) 1f else press.value) }.padding(top = if (checked) 2.dp else 0.dp),
    Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    SlitLamp(checked, Color(0xFF26E05C))
    Text(if (checked) "ON" else "OFF", style = TextStyle(fontFamily = ScreenFont, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold), color = W212Colors.Ink)
}

/** The symbol of the key for the hazard lights, in a square of [side]. */
internal fun DrawScope.drawHazardTriangle(at: Offset, side: Float, alpha: Float = 1f, night: Float = 0f) = translate(at.x, at.y) {
    scale(side / 36f, Offset.Zero) {
        fun triangle(top: Float, bottom: Float, half: Float) = Path().apply {
            moveTo(18f, top)
            lineTo(18f + half, bottom)
            lineTo(18f - half, bottom)
            close()
        }
        drawHazardGlow(Offset(18f, 20f), 27f, hazardGlow(night) * alpha)
        val outer = triangle(4f, 31f, 15.5f)
        val round = Stroke(2.4f, join = StrokeJoin.Round)
        drawPath(outer, Color(0xFFC8160E), alpha)
        drawPath(outer, Color(0xFF7C0B07), alpha, round)
        drawPath(triangle(11f, 27.5f, 9.5f), Color(0xFFFFD9D4), alpha, Stroke(1.9f, join = StrokeJoin.Round))
        drawPath(triangle(17f, 24.8f, 4.5f), Color(0xFFFFD9D4), alpha, Stroke(1.7f, join = StrokeJoin.Round))
    }
}

/** The plate of brushed metal behind the tabs, whose upper edge is a little curved. Beside the page it is the right edge. */
@Composable
internal fun Modifier.metalPlate(sideways: Boolean = false): Modifier {
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    return drawBehind { drawMetalPlate(sideways, statusBar.toFloat()) }
}

private fun DrawScope.drawMetalPlate(sideways: Boolean, statusBar: Float) {
    if (sideways) {
        // It reaches into the space beside a camera cutout.
        val cutout = 100.dp.toPx()
        val face = Brush.horizontalGradient(0f to Color(0xFF7D8387), 0.35f to Color(0xFFB9BFC3), 0.75f to Color(0xFFD3D8DB), 0.93f to Color(0xFFA9AFB3), 0.985f to Color(0xFFF4F6F7), 1f to Color(0xFF3A3D40), startX = 0f, endX = size.width)
        drawRect(face, Offset(-cutout, 0f), Size(size.width + cutout, size.height))
        // The symbols of the status bar are white.
        drawRect(Brush.verticalGradient(0f to Color(0xE6101214), 0.7f to Color(0xCC101214), 1f to Color.Transparent, endY = statusBar * 1.3f), Offset(-cutout, 0f), Size(size.width + cutout, statusBar * 1.3f))
        return
    }
    val curve = 11.dp.toPx()
    val plate = Path().apply {
        moveTo(0f, curve)
        quadraticTo(size.width / 2, -curve, size.width, curve)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    if (!ClusterStyle.isSimple) for (layer in 1..4) translate(top = -layer * 1.5f.dp.toPx()) { drawPath(plate, Color.Black.copy(alpha = 0.2f)) }
    drawPath(plate, Brush.verticalGradient(0f to Color.White, 0.05f to Color(0xFFE2E6E8), 0.14f to Color(0xFFA9AFB3), 0.36f to Color(0xFFD3D8DB), 0.68f to Color(0xFF959BA0), 1f to Color(0xFF5D6266)))
    clipPath(plate) {
        if (!ClusterStyle.isSimple) drawRect(BrushedLines)
        drawPath(plate, Color.White.copy(alpha = 0.9f), style = Stroke(2.dp.toPx()))
    }
}

// Lamps

/** Symbols that glow on black gloss. Those without a meaning here are dark. */
@Composable
internal fun GlossLampStrip(tellTales: List<TellTale>, modifier: Modifier = Modifier) {
    val labels = remember { TellTaleLabels() }
    val simple = ClusterStyle.isSimple
    Row(modifier.fillMaxWidth().height(60.dp).drawBehind { drawGlossPlate() }.padding(horizontal = 8.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        tellTales.forEachIndexed { index, tellTale -> TellTaleKey(tellTale, index, labels, Modifier.size(48.dp).glowing(tellTale, simple), labelGap = 4.dp) }
    }
}

private val DarkSymbol = LampColors(Color(0xFF4A5054), Color.Transparent, Color.Transparent)

/** The symbol of a lamp with its light. */
internal fun Modifier.glowing(tellTale: TellTale, simple: Boolean): Modifier = drawWithCache {
    val light = tellTale.light
    val symbol = LitSymbol(tellTale.icon, if (light == null || light == TellTaleLight.White) DarkSymbol else light.colors, simple)
    onDrawBehind { with(symbol) { draw(size.center, 27.dp.toPx()) } }
}

internal fun DrawScope.drawGlossPlate(corner: Dp = 12.dp) {
    val round = CornerRadius(corner.toPx())
    drawRoundRect(Color(0xFF4A4F53), cornerRadius = round)
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.linearGradient(0f to Color(0xFF25282C), 0.4f to Color(0xFF08090A), 1f to Color(0xFF030304), end = Offset(size.width * 0.5f, size.height)),
        Offset(0f, line),
        Size(size.width, size.height - line),
        round,
    )
}

// Clock

/** The time of day, which changes with every minute. */
@Composable
internal fun rememberMinute(): State<LocalTime> = produceState(LocalTime.now()) {
    while (true) {
        value = LocalTime.now()
        delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
    }
}

/** The square analog clock on the dashboard. */
@Composable
internal fun SquareClock(modifier: Modifier = Modifier) {
    val time by rememberMinute()
    val measurer = rememberTextMeasurer()
    val description = String.format(Locale.ROOT, "Clock, %d:%02d", time.hour, time.minute)
    // On a layer of its own, as a needle can move beside it.
    Canvas(modifier.graphicsLayer().clearAndSetSemantics { contentDescription = description }) {
        val unit = size.minDimension / 120f
        fun plate(half: Float, corner: Float, brush: Brush, alpha: Float = 1f, y: Float = 0f) =
            drawRoundRect(brush, Offset(60f - half, 60f - half + y) * unit, Size(2 * half * unit, 2 * half * unit), CornerRadius(corner * unit), alpha = alpha)

        fun across(half: Float, vararg stops: Pair<Float, Color>) = Brush.linearGradient(*stops, start = Offset(60f - half, 60f - half) * unit, end = Offset(60f + half, 60f + half) * unit)
        if (!ClusterStyle.isSimple) for (layer in 1..4) plate(57f + layer * 1.6f, 16f + layer * 1.6f, SolidColor(Color.Black), 0.2f, 4f)
        plate(58f, 15f, across(58f, 0f to Color(0xFFFDFDFE), 0.3f to Color(0xFF8F9397), 0.6f to Color(0xFFD9DBDE), 1f to Color(0xFF6C7074)))
        plate(49f, 9f, SolidColor(Color(0xFF2C2D2F)))
        plate(47f, 8f, across(47f, 0f to Color(0xFFEFECE4), 1f to Color(0xFFCFCABF)))
        val centre = Offset(60f, 60f) * unit
        val mark = Color(0xFF4B4640)
        for (hour in 0 until 12) if (hour % 3 != 0) {
            val angle = Math.toRadians(hour * 30.0)
            val direction = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
            val reach = 1f / maxOf(abs(direction.x), abs(direction.y))
            drawLine(mark, centre + direction * (reach * 40f * unit), centre + direction * (reach * 28f * unit), 1.7f * unit)
        }
        val style = TextStyle(fontFamily = ScreenFont, fontSize = (18f * unit).toSp(), color = Color(0xFF39352F))
        for ((text, x, y) in listOf(Triple("12", 0f, -33f), Triple("3", 35f, 0f), Triple("6", 0f, 34f), Triple("9", -35f, 0f))) {
            val number = measurer.measure(text, style)
            drawText(number, topLeft = centre + Offset(x, y) * unit - Offset(number.size.width / 2f, number.size.height / 2f))
        }
        // The dial is lower than its frame, which casts a shadow on it.
        val dial = Path().apply { addRoundRect(RoundRect(Rect(centre, 47f * unit), CornerRadius(8f * unit))) }
        clipPath(dial) {
            val shade = listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)
            drawRect(Brush.verticalGradient(shade, 13f * unit, 24f * unit))
            drawRect(Brush.horizontalGradient(shade, 13f * unit, 24f * unit))
        }
        fun hand(length: Float, half: Float) = Path().apply {
            moveTo(-half * unit, 5 * unit)
            lineTo(-half * 1.25f * unit, -length * 0.35f * unit)
            lineTo(0f, -length * unit)
            lineTo(half * 1.25f * unit, -length * 0.35f * unit)
            lineTo(half * unit, 5 * unit)
            close()
        }
        val hands = listOf(hand(25f, 2.8f) to time.hour % 12 * 30f + time.minute / 2f, hand(38f, 2.1f) to time.minute * 6f)
        for ((path, angle) in hands) translate(centre.x + 2 * unit, centre.y + 3.5f * unit) { rotate(angle, Offset.Zero) { drawPath(path, Color.Black.copy(alpha = 0.3f)) } }
        val steel = Brush.horizontalGradient(0f to Color.White, 0.5f to Color(0xFFCFD2D5), 0.51f to Color(0xFF6F7377), startX = -3 * unit, endX = 3 * unit)
        for ((path, angle) in hands) translate(centre.x, centre.y) {
            rotate(angle, Offset.Zero) {
                drawPath(path, steel)
                drawPath(path, Color(0xFF5A5D60), style = Stroke(0.7f * unit))
            }
        }
        drawCircle(Color(0xFF666666), 3f * unit, centre)
        drawCircle(Color(0xFFE8EAEC), 2.4f * unit, centre)
        // Light on the glass.
        val shine = Path().apply {
            moveTo(13 * unit, 13 * unit)
            lineTo(90 * unit, 13 * unit)
            lineTo(13 * unit, 100 * unit)
            close()
        }
        clipPath(dial) { drawPath(shine, Color.White.copy(alpha = 0.13f)) }
    }
}

// Slider

private const val ROLLER_BLOCKS = 9

/** Where the lit blocks of a roller begin, from either end. */
internal val RollerInset = 34.dp

/** The ribbed roller of an air vent, lying on its side. Its blocks light up to the [fraction], and its ribs roll along with that. */
internal fun DrawScope.drawRoller(fraction: Float) {
    fun plate(x: Dp, y: Dp, corner: Dp, brush: Brush) =
        drawRoundRect(brush, Offset(x.toPx(), y.toPx()), Size(size.width - 2 * x.toPx(), size.height - 2 * y.toPx()), CornerRadius(corner.toPx()))

    val middle = size.height / 2
    plate(0.dp, 0.dp, 9.dp, Brush.verticalGradient(0f to Color(0xFF7C8185), 0.5f to Color(0xFFD3D7DA), 1f to Color(0xFFFBFCFD)))
    plate(1.5.dp, 1.5.dp, 7.5.dp, SolidColor(Color(0xFF3B3F42)))
    plate(8.dp, 3.dp, 6.dp, SolidColor(Color(0xFF050506)))
    plate(11.dp, 5.dp, 4.dp, Brush.horizontalGradient(0f to Color(0xFF4D5155), 0.25f to Color(0xFFC3C8CB), 0.45f to Color(0xFFFDFEFF), 0.7f to Color(0xFFAAB0B4), 1f to Color(0xFF3D4144)))
    val channel = 18.dp.toPx()
    val left = 11.dp.toPx()
    drawRect(Color(0xFF0B0C0D), Offset(left, middle - channel / 2), Size(size.width - 2 * left, channel))

    val inset = RollerInset.toPx()
    val span = size.width - 2 * inset
    val radius = size.width / 2 - left - 2.dp.toPx()
    val step = 2.6f
    // In front, the ribs move as far as the finger does.
    val turn = Math.toDegrees((span * fraction / radius).toDouble()).toFloat()
    val shift = turn - floor(turn / step) * step
    val rowY = (5.dp.toPx() + middle - channel / 2) / 2
    var angle = -88f + shift
    while (angle < 88f) {
        val radians = Math.toRadians(angle.toDouble())
        val x = size.width / 2 + radius * sin(radians).toFloat()
        val half = (0.45f + 1.5f * cos(radians).toFloat()).dp.toPx()
        val tall = 2.7f.dp.toPx()
        for (y in listOf(rowY, size.height - rowY)) {
            drawOval(Color(0xFF4A4E52), Offset(x - half, y - tall), Size(2 * half, 2 * tall))
            drawOval(Color(0xFFC6CBCE), Offset(x - half * 0.9f, y - tall * 0.95f), Size(1.5f * half, 1.4f * tall))
            drawOval(Color.White, Offset(x - half * 0.6f, y - tall * 0.75f), Size(0.8f * half, 0.7f * tall))
        }
        angle += step
    }
    drawBlocks(fraction, Offset(inset, middle - 5.5f.dp.toPx()), Size(span, 11.dp.toPx()), 5.dp.toPx(), glows = true)
    for (side in listOf(-1f, 1f)) {
        val tip = size.width / 2 + side * (size.width / 2 - 18.dp.toPx())
        val arrow = Path().apply {
            moveTo(tip, middle)
            lineTo(tip - side * 7.dp.toPx(), middle - 4.dp.toPx())
            lineTo(tip - side * 7.dp.toPx(), middle + 4.dp.toPx())
            close()
        }
        drawPath(arrow, Color(0xFF9AA0A4))
    }
    // It turns away towards its ends.
    plate(11.dp, 5.dp, 4.dp, Brush.horizontalGradient(0f to Color(0xD9000000), 0.16f to Color.Transparent, 0.84f to Color.Transparent, 1f to Color(0xD9000000)))
}

private fun DrawScope.drawBlocks(fraction: Float, at: Offset, area: Size, gap: Float, glows: Boolean, color: Color = Color(0xFFF4F8FA)) {
    val width = (area.width - gap * (ROLLER_BLOCKS - 1)) / ROLLER_BLOCKS
    val corner = CornerRadius(1.5.dp.toPx())
    for (index in 0 until ROLLER_BLOCKS) {
        val place = at + Offset(index * (width + gap), 0f)
        drawRoundRect(W212Colors.Unlit, place, Size(width, area.height), corner)
        // The blocks and the gaps between them stand for the same stretch, so that the light ends below the finger.
        val lit = ((fraction * area.width - index * (width + gap)) / width).coerceIn(0f, 1f) * width
        if (lit <= 0f) continue
        if (glows && !ClusterStyle.isSimple) for (layer in 1..3) {
            val spread = layer * 1.2f.dp.toPx()
            drawRoundRect(Color(0x26D9ECFF), place - Offset(spread, spread), Size(lit + 2 * spread, area.height + 2 * spread), CornerRadius(corner.x + spread))
        }
        drawRoundRect(color, place, Size(lit, area.height), corner)
    }
}

/** A row of blocks that are lit up to the [fraction]. */
@Composable
internal fun LitBlocks(fraction: Float, modifier: Modifier, color: Color) = Canvas(modifier.height(12.dp)) { drawBlocks(fraction, Offset.Zero, size, 3.dp.toPx(), glows = false, color = color) }

/** A dark hall with light on the ground, for a car. */
internal fun DrawScope.drawStage() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF050506), Color(0xFF0B0D0F), Color.Transparent)))
    val centre = Offset(size.width / 2, size.height * 0.8f)
    // The light ends above the lower edge.
    scale(1f, minOf(0.42f, size.height * 0.2f / (size.width * 0.52f)), centre) { drawCircle(Brush.radialGradient(listOf(Color(0x80AEBCC6), Color.Transparent), centre, size.width * 0.52f), size.width * 0.52f, centre) }
}
