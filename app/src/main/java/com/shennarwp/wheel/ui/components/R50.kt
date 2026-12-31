package com.shennarwp.wheel.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.R
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.widget.drawIcon
import java.util.Locale
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Colours that only the R50 design has. */
internal object R50Colors {
    /** Print on the silver dials and discs. */
    val Ink = Color(0xFF2B2D30)
    val Route = Color(0xFFC2410C)

    /** Everything that is lit after sunset. */
    val NightInk = Color(0xFFFF5A26)
    val FarInk = Color(0xFFB8300F)
    val HotInk = Color(0xFFFF9A4E)
    val LitWords = Color(0xFFFFB27A)
    val Digits = Color(0xFFFF5A2A)
    val NightDigits = Color(0xFFFFD49A)
    val HighBeam = Color(0xFF5A8CFF)
}

internal val R50Card = Brush.verticalGradient(listOf(Color(0xFF1F2123), Color(0xFF161718)))

private val SilverFace = Brush.radialGradient(listOf(Color(0xFFE3E5E6), Color(0xFFAEB2B4)))

/** Dark plastic, a little lighter at the top. The rest has one colour, so that the rows of a list match it. */
internal fun DrawScope.drawR50Panel() {
    drawRect(WheelColors.Background)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF25272A), WheelColors.Background), endY = size.height * 0.2f), size = Size(size.width, size.height * 0.2f))
}

/** A round plate of brushed metal in a thin ring, behind a symbol or a route. After sunset it is dark, and lit in red. */
@Composable
internal fun SilverDisc(diameter: Dp, content: @Composable BoxScope.() -> Unit) {
    val night = LocalBacklight.current
    Box(
        Modifier
            .size(diameter)
            .border(1.dp, lerp(Color(0xFFD8DADB), Color(0xFF5C5653), night), CircleShape)
            .padding(1.dp)
            .border(1.5.dp, lerp(Color(0xFF55585B), Color(0xFF141212), night), CircleShape)
            .padding(1.5.dp)
            .drawBehind {
                drawCircle(SilverFace)
                if (night == 0f) return@drawBehind
                drawCircle(Color(0xFF1E0C09), alpha = night)
                val glow = Brush.radialGradient(0f to Color(0xFFB02C0C), 0.6f to Color(0xFF4E1408), 1f to Color(0x001E0C09), center = Offset(size.width * 0.38f, size.height), radius = size.width)
                drawCircle(glow, alpha = night)
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** What is printed on a disc in the colour [day], which glows after sunset. */
@Composable
internal fun discInk(day: Color): Color = lerp(day, R50Colors.HotInk, LocalBacklight.current)

// Keys

/** The dark gap around a key, and the thin edge of the panel around that. */
internal fun Modifier.keyRim(shape: Shape): Modifier = border(1.dp, Color(0xFF46494C), shape).padding(1.dp).background(Color(0xFF08090A), shape).padding(2.dp)

internal fun DrawScope.drawR50Key(face: KeyFace, press: Float) {
    drawRect(Brush.verticalGradient(0f to face.top, 0.45f to face.upper, 0.52f to face.lower, 1f to face.bottom))
    val edge = 2.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f * (1 - press)), Color.Transparent), endY = edge), size = Size(size.width, edge))
    if (press > 0f) drawRect(Brush.verticalGradient(listOf(face.pressedTop, face.pressedBottom)), alpha = press)
}

/** The symbol of the button for the hazard lights, two red triangles inside each other. At [night] they shine. In a square of [side]. */
internal fun DrawScope.drawRedLines(at: Offset, side: Float, alpha: Float = 1f, night: Float = 0f, color: Color = lerp(Color(0xFFF0523F), Color(0xFFFF2B3A), night)) = translate(at.x, at.y) {
    scale(side / 36f, Offset.Zero) {
        val middle = Offset(18f, 22f)
        // This one is only lit at night.
        if (!ClusterStyle.isSimple) drawHazardGlow(Offset(18f, 20f), 27f, night * alpha)
        drawPath(trianglePath(middle, 8.4f), color, alpha, Stroke(2.4f, join = StrokeJoin.Miter))
        drawPath(trianglePath(middle, 4.3f), color, alpha, Stroke(2.1f, join = StrokeJoin.Miter))
    }
}

/** A round button in a tall collar, like those beside the speedometer, with its [label] underneath. At night its symbol is lit. */
@Composable
internal fun RoundButton(label: String, icon: ImageVector, onClick: () -> Unit, diameter: Dp, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val night = LocalBacklight.current
    Column(
        Modifier
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .widthIn(min = diameter + 32.dp)
            .dimmed(!enabled),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(diameter, diameter * 1.18f)) {
            val middle = drawRoundButton(pressed)
            val side = size.width * 0.36f
            val at = middle - Offset(side / 2f, side / 2f)
            if (icon == WheelIcons.Stop) {
                drawRedLines(at, side, night = night)
            } else {
                if (!ClusterStyle.isSimple && night > 0f) {
                    drawCircle(Brush.radialGradient(listOf(R50Colors.NightInk.copy(alpha = 0.4f), Color.Transparent), middle, side), side, middle, night)
                }
                drawIcon(icon, lerp(WheelColors.Ink, R50Colors.NightInk, night), at.x, at.y, side)
            }
        }
        Text(label, Modifier.padding(top = 5.dp), style = WheelType.BodyBold, maxLines = 1)
    }
}

/** Seen from a little above, so that the collar shows below the cap. Returns the middle of the cap. */
private fun DrawScope.drawRoundButton(pressed: Boolean): Offset {
    val unit = size.width / 100f
    fun at(y: Float) = Offset(50f, y) * unit
    fun shade(top: Color, middle: Color, bottom: Color, y: Float, radius: Float) =
        Brush.verticalGradient(listOf(top, middle, bottom), (y - radius) * unit, (y + radius) * unit)
    // The edge of the hole in the dashboard, which catches the light at the bottom.
    drawCircle(shade(Color(0xFF08090A), Color(0xFF15171A), Color(0xFF4A4E53), 68f, 50f), 50f * unit, at(68f))
    drawCircle(Color(0xFF060708), 48f * unit, at(67f))
    // The side of the collar rises out of it.
    val steps = if (ClusterStyle.isSimple) 4 else 16
    for (step in 0..steps) {
        val height = step / steps.toFloat()
        drawCircle(lerp(Color(0xFF08090A), Color(0xFF1E2124), height), 45f * unit, at(64f - 18f * height))
    }
    drawCircle(shade(Color(0xFF2B2E32), Color(0xFF383C41), Color(0xFF666B71), 46f, 45f), 45f * unit, at(46f))
    drawCircle(shade(Color(0xFF3F4348), Color(0xFF2E3135), Color(0xFF3C4045), 46f, 42f), 42.5f * unit, at(45.5f))
    // The gap around the cap.
    drawCircle(Color(0xFF050506), 37f * unit, at(45f))
    val y = if (pressed) 46f else 44.5f
    val radius = if (pressed) 34f else 35f
    val dim = if (pressed) 0.45f else 0f
    drawCircle(
        shade(lerp(Color(0xFF3E4247), Color.Black, dim), lerp(Color(0xFF292C30), Color.Black, dim), lerp(Color(0xFF1F2225), Color.Black, dim), y, radius),
        radius * unit,
        at(y),
    )
    if (!pressed && !ClusterStyle.isSimple) {
        // The cap is slightly domed.
        val light = Offset(38f, 28f) * unit
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.13f), Color.Transparent), light, 34f * unit), radius * unit, at(y))
        drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.Transparent), (y - radius) * unit, (y - radius * 0.4f) * unit), (radius - 0.5f) * unit, at(y), style = Stroke(1f * unit))
    }
    return at(y)
}

/** The options side by side in one oval recess. The selected one is raised and lit. */
@Composable
internal fun <T> R50Selector(options: List<Pair<T, String>>, selected: Set<T>, role: Role, onSelect: (T) -> Unit, modifier: Modifier, height: Dp) {
    Row(modifier.keyRim(CircleShape).background(WheelColors.Well, CircleShape).padding(2.dp).selectableGroup()) {
        options.forEach { (value, label) ->
            val isSelected = value in selected
            Box(
                Modifier
                    .weight(1f)
                    .height(height - 6.dp)
                    .clip(CircleShape)
                    .then(if (isSelected) Modifier.keyFace(KeyTone.Neutral, false) else Modifier)
                    .selectable(isSelected, role = role) { onSelect(value) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = WheelType.RowBold.copy(fontSize = 15.sp),
                    color = if (isSelected) WheelColors.Accent else WheelColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// Toggle switches

/** The width of the picture of a switch, in parts of its height. Next to each other, the pictures make up one bar. */
private const val TOGGLE_ASPECT = 73.2f / 76f

@Composable
private fun Toggle(on: Boolean, modifier: Modifier) =
    Image(painterResource(if (on) R.drawable.toggle_on_r50 else R.drawable.toggle_off_r50), contentDescription = null, modifier, contentScale = ContentScale.FillBounds)

/** A switch on its own, without the guards that separate it from others. */
@Composable
private fun SingleToggle(on: Boolean, modifier: Modifier) =
    Image(painterResource(if (on) R.drawable.toggle_single_on_r50 else R.drawable.toggle_single_off_r50), contentDescription = null, modifier.aspectRatio(TOGGLE_ASPECT), contentScale = ContentScale.FillBounds)

/** The panel behind the switches, with a bright edge towards the page. */
internal fun Modifier.togglePanel(sideways: Boolean = false): Modifier = drawBehind {
    val stops = arrayOf(0f to Color(0xFF5B5D60), 0.012f to Color(0xFF2B2C2E), 0.07f to Color(0xFF1D1E1F), 0.08f to Color(0xFF101112), 0.09f to Color(0xFF2B2C2E), 0.17f to Color(0xFF26272A), 0.8f to Color(0xFF242527), 1f to Color(0xFF0C0D0D))
    if (!sideways) {
        drawRect(Brush.verticalGradient(*stops))
        return@drawBehind
    }
    // It reaches into the space beside a camera cutout.
    val cutout = 100.dp.toPx()
    drawRect(Brush.horizontalGradient(0f to Color(0xFF262729), 0.3f to Color(0xFF353535), 0.8f to Color(0xFF313233), 0.985f to Color(0xFF1D1E1F), 1f to Color(0xFF5B5D60), startX = 0f, endX = size.width), Offset(-cutout, 0f), Size(size.width + cutout, size.height))
}

/** On a wide screen, the picture of the switches ends within the bar, so its ends fade out. */
@Composable
internal fun Modifier.fadedEnds(): Modifier {
    if (LocalConfiguration.current.screenWidthDp <= 460) return this
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        val fade = 14.dp.toPx() / size.width
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, fade to Color.Black, 1f - fade to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }
}

/** A tab with its toggle switch, which points down while it is open. The symbol is above the switch, or beside it in a column of tabs. */
@Composable
internal fun ToggleTab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val ink = if (selected) WheelColors.Accent else WheelColors.Ink
    BoxWithConstraints(modifier.selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)) {
        if (constraints.hasFixedHeight) {
            val switchHeight = minOf(46.dp, maxHeight)
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                SingleToggle(selected, Modifier.height(switchHeight))
                Icon(icon, label, Modifier.size(24.dp).seenFromDriver(), ink)
            }
            return@BoxWithConstraints
        }
        Toggle(selected, Modifier.padding(top = 25.dp).fillMaxWidth().aspectRatio(TOGGLE_ASPECT))
        Icon(icon, label, Modifier.align(Alignment.TopCenter).padding(top = 18.dp).size(25.dp).seenFromDriver(), ink)
    }
}

/** Turned like the guards between the switches, which the driver sees from above and from the left. */
private fun Modifier.seenFromDriver(): Modifier = graphicsLayer(rotationX = -18f, rotationY = 27f, cameraDistance = 8f)

/** A switch at the end of a row. */
@Composable
internal fun ToggleSwitch(checked: Boolean) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(if (checked) "On" else "Off", style = WheelType.RowBold, color = if (checked) WheelColors.Accent else WheelColors.Muted)
    val shape = RoundedCornerShape(10.dp)
    SingleToggle(checked, Modifier.height(50.dp).clip(shape).background(Color(0xFF353535)).border(1.dp, WheelColors.PanelBorder, shape))
}

// Indicator lights

/** Lamps side by side in a plate like the face of a dial. Those without a meaning here are off. */
@Composable
internal fun R50LampStrip(tellTales: List<TellTale>, modifier: Modifier = Modifier) {
    val labels = remember { TellTaleLabels() }
    val night = LocalBacklight.current
    Row(
        modifier.fillMaxWidth().height(70.dp).drawBehind { drawLampPlate(night) }.padding(horizontal = 8.dp),
        Arrangement.SpaceEvenly,
        Alignment.CenterVertically,
    ) {
        tellTales.forEachIndexed { index, tellTale ->
            val spot = when (tellTale.light) {
                null, TellTaleLight.White -> null
                TellTaleLight.Red -> ModernColors.RedLamp.second
                TellTaleLight.Green -> ModernColors.GreenLamp.second
                else -> ModernColors.YellowLamp.second
            }
            TellTaleKey(tellTale, index, labels, Modifier.size(48.dp).drawBehind { drawIndicator(spot, night) }, labelGap = 4.dp) {
                Icon(flatSymbol(tellTale.icon), contentDescription = null, Modifier.size(21.dp), if (spot != null) Color(0xFF1C0F04) else Color(0xFF6B6F73))
            }
        }
    }
}

/** Silver paint in a chrome edge, which is lit in red after sunset. */
private fun DrawScope.drawLampPlate(night: Float) {
    fun plate(inset: Dp, brush: Brush, alpha: Float = 1f) = inset.toPx().let {
        drawRoundRect(brush, Offset(it, it), Size(size.width - 2 * it, size.height - 2 * it), CornerRadius(16.dp.toPx() - it), alpha = alpha)
    }
    fun mix(day: Long, dark: Long) = lerp(Color(day), Color(dark), night)
    plate(0.dp, Brush.linearGradient(listOf(mix(0xFFFDFDFD, 0xFF55504E), mix(0xFF75787C, 0xFF2A2625), mix(0xFFECEDED, 0xFF45403E), mix(0xFF66696D, 0xFF242020))))
    plate(2.dp, SolidColor(Color(0xFF0A0A0A)))
    plate(3.dp, Brush.verticalGradient(listOf(mix(0xFFB4B9BB, 0xFF2A2322), mix(0xFFD0D4D5, 0xFF4A160C))))
    if (night > 0f) {
        for ((x, power) in listOf(0.12f to 0.9f, 0.58f to 0.5f, 0.9f to 0.8f)) {
            plate(3.dp, Brush.radialGradient(0f to Color(0xB3F2340E), 0.5f to Color(0x59C4260A), 1f to Color(0x008C1A06), center = Offset(size.width * x, size.height), radius = size.width * 0.24f), power * night)
        }
    }
    if (ClusterStyle.isSimple) return
    plate(3.dp, ShaderBrush(ImageShader(Grain, TileMode.Repeated, TileMode.Repeated)), 1f - 0.4f * night)
    // In the shade of its upper edge.
    plate(3.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), endY = 9.dp.toPx()))
}

/** A round lamp in the colour of its [spot], brightest in front of its bulb. Without one it is a dark hole. */
private fun DrawScope.drawIndicator(spot: Color?, night: Float) {
    val radius = 18.dp.toPx()
    if (spot != null && !ClusterStyle.isSimple) {
        val halo = radius * 1.75f
        drawCircle(Brush.radialGradient(0.5f to spot.copy(alpha = 0.5f + 0.25f * night), 1f to Color.Transparent, center = center, radius = halo), halo)
    }
    drawCircle(Color(0xFF0B0B0C), radius)
    val glass = if (spot == null) {
        Brush.radialGradient(listOf(Color(0xFF2A2B2D), Color(0xFF17181A)), center, radius)
    } else {
        Brush.radialGradient(0f to lerp(spot, Color.White, 0.55f), 0.45f to lerp(spot, Color.White, 0.12f), 0.8f to spot, 1f to lerp(spot, Color.Black, 0.45f), center = center - Offset(0f, radius * 0.12f), radius = radius)
    }
    drawCircle(glass, radius - 1.5.dp.toPx())
}

// Displays

/** The digits of the displays, which are brighter after sunset. */
@Composable
internal fun displayInk(): Color = lerp(R50Colors.Digits, R50Colors.NightDigits, LocalBacklight.current)

/** A display like that of the radio: nearly black by day, and red after sunset. */
@Composable
internal fun RedDisplay(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val night = LocalBacklight.current
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind {
                fun plate(inset: Dp, brush: Brush) = inset.toPx().let {
                    drawRoundRect(brush, Offset(it, it), Size(size.width - 2 * it, size.height - 2 * it), CornerRadius(14.dp.toPx() - it))
                }
                plate(0.dp, SolidColor(lerp(Color(0xFF46494C), Color(0xFF3A2A26), night)))
                plate(1.dp, SolidColor(Color(0xFF0A0A0A)))
                plate(3.dp, Brush.verticalGradient(listOf(lerp(Color(0xFF1C0503), Color(0xFF4A0C03), night), lerp(Color(0xFF2A0805), Color(0xFF7E1A07), night))))
                if (night > 0f && !ClusterStyle.isSimple) {
                    // Two bulbs light it unevenly.
                    for ((x, power) in listOf(0.24f to 0.75f, 0.83f to 0.4f)) {
                        val glow = Brush.radialGradient(0f to Color(0xFFE8380F), 0.5f to Color(0x66C82A0A), 1f to Color(0x00A02008), center = Offset(size.width * x, size.height * 0.85f), radius = size.width * 0.36f)
                        drawRoundRect(glow, Offset(3.dp.toPx(), 3.dp.toPx()), Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()), CornerRadius(11.dp.toPx()), alpha = power * night)
                    }
                }
                // In the shade of its upper edge.
                plate(3.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent), endY = 10.dp.toPx()))
            },
        content = content,
    )
}

@Composable
internal fun DisplayWord(text: String, size: TextUnit, modifier: Modifier = Modifier) {
    val ink = displayInk()
    val glow = with(LocalDensity.current) { Shadow(ink.copy(alpha = 0.55f), blurRadius = 7.dp.toPx()) }
    Text(
        displayString(text),
        modifier,
        style = TextStyle(fontFamily = DisplayFont, fontSize = size, lineHeight = size * 1.15f, fontFeatureSettings = "\"kern\" 0", shadow = glow.takeUnless { ClusterStyle.isSimple }),
        color = ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Large figures side by side on a display, each below its label. */
@Composable
internal fun DisplayStrip(figures: Array<out Pair<String, String>>, modifier: Modifier) = RedDisplay(modifier) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 11.dp, bottom = 11.dp), Arrangement.spacedBy(12.dp)) {
        figures.forEach { (label, value) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(3.dp)) {
                DisplayWord(label, 13.sp)
                DisplayWord(value, if (figures.size > 2 || hasNarrowColumns()) 17.sp else 23.sp)
            }
        }
    }
}

/** The heading of a month in a list. The rows scroll away behind it. */
@Composable
internal fun MonthDisplay(month: String, summary: String) = Box(Modifier.fillMaxWidth().then(rowBackground()).padding(top = 10.dp, bottom = 8.dp)) {
    RedDisplay {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            DisplayWord(month, 21.sp, Modifier.weight(1f).semantics { heading() })
            DisplayWord(summary, 14.sp)
        }
    }
}

// Dials

/** A dial with its ring is this many units wide. The face has a radius of 100. */
private const val DIAL_UNITS = 222f
private const val CENTRE = DIAL_UNITS / 2
private const val R50_START = -110f

private fun dialAngle(value: Double, end: Double) = (R50_START - 2 * R50_START * (value / end).coerceIn(0.0, 1.0)).toFloat()

/** Digits after those on the speedometer of the car: their width, and their outline in a box that is 1 high. */
private class Digit(val width: Float, outline: String) {
    val path = PathParser().parsePathString(outline).toPath().apply { fillType = PathFillType.EvenOdd }
}

private const val SIX = "M.42 .31V.12Q.42 0 .30 0H.12Q0 0 0 .12V.88Q0 1 .12 1H.30Q.42 1 .42 .88V.53Q.42 .41 .30 .41H.19Q.16 .41 .145 .43V.145Q.145 .10 .19 .10H.23Q.275 .10 .275 .145V.31Z" +
    "M.145 .545Q.145 .50 .19 .50H.23Q.275 .50 .275 .545V.855Q.275 .90 .23 .90H.19Q.145 .90 .145 .855Z"
private const val NINE = "M0 .69V.88Q0 1 .12 1H.30Q.42 1 .42 .88V.12Q.42 0 .30 0H.12Q0 0 0 .12V.47Q0 .59 .12 .59H.23Q.26 .59 .275 .57V.855Q.275 .90 .23 .90H.19Q.145 .90 .145 .855V.69Z" +
    "M.275 .455Q.275 .50 .23 .50H.19Q.145 .50 .145 .455V.145Q.145 .10 .19 .10H.23Q.275 .10 .275 .145Z"

private val Digits = listOf(
    Digit(
        0.42f,
        "M0 .12Q0 0 .12 0H.30Q.42 0 .42 .12V.88Q.42 1 .30 1H.12Q0 1 0 .88ZM.145 .145Q.145 .10 .19 .10H.23Q.275 .10 .275 .145V.855Q.275 .90 .23 .90H.19Q.145 .90 .145 .855Z",
    ),
    Digit(0.25f, "M.25 0V1H.105V.20H0V.11Q.10 .10 .125 0Z"),
    Digit(0.42f, "M0 .31V.12Q0 0 .12 0H.30Q.42 0 .42 .12V.33Q.42 .42 .385 .50L.165 .895H.42V1H0V.90L.25 .45Q.275 .39 .275 .33V.145Q.275 .10 .23 .10H.19Q.145 .10 .145 .145V.31Z"),
    Digit(
        0.42f,
        "M0 .31V.12Q0 0 .12 0H.30Q.42 0 .42 .12V.38Q.42 .47 .345 .485Q.42 .50 .42 .60V.88Q.42 1 .30 1H.12Q0 1 0 .88V.68H.145V.855Q.145 .90 .19 .90H.23Q.275 .90 .275 .855V.58" +
            "Q.275 .535 .23 .535H.14V.44H.23Q.275 .44 .275 .395V.145Q.275 .10 .23 .10H.19Q.145 .10 .145 .145V.31Z",
    ),
    Digit(0.43f, "M.19 0H.355V.70H.43V.80H.355V1H.215V.80H0V.70ZM.215 .20V.70H.112Z"),
    Digit(
        0.42f,
        "M.02 0H.40V.11H.15V.36Q.17 .345 .21 .345H.30Q.42 .345 .42 .465V.88Q.42 1 .30 1H.12Q0 1 0 .88V.70H.145V.855Q.145 .90 .19 .90H.23Q.275 .90 .275 .855V.49Q.275 .445 .23 .445H.19Q.15 .445 .145 .49V.52H.01Z",
    ),
    Digit(0.42f, SIX),
    Digit(0.42f, "M0 0H.42V.11L.22 1H.07L.265 .115H0Z"),
    Digit(
        0.42f,
        "M.12 0H.30Q.41 0 .41 .12V.38Q.41 .455 .355 .475Q.42 .50 .42 .59V.88Q.42 1 .30 1H.12Q0 1 0 .88V.59Q0 .50 .065 .475Q.01 .455 .01 .38V.12Q.01 0 .12 0Z" +
            "M.145 .145Q.145 .10 .19 .10H.23Q.275 .10 .275 .145V.385Q.275 .43 .23 .43H.19Q.145 .43 .145 .385ZM.145 .575Q.145 .53 .19 .53H.23Q.275 .53 .275 .575V.855Q.275 .90 .23 .90H.19Q.145 .90 .145 .855Z",
    ),
    Digit(0.42f, NINE),
)

private const val DIGIT_GAP = 0.06f

private fun ring(vararg colors: Long) = arrayOf(0f, 0.06f, 0.13f, 0.20f, 0.27f, 0.35f, 0.43f, 0.50f, 0.57f, 0.64f, 0.72f, 0.80f, 0.88f, 0.94f, 1f).zip(colors.map { Color(it) }).toTypedArray()

private val OuterRing = ring(
    0xFFFFFFFF, 0xFF8B8E92, 0xFFF6F7F8, 0xFF4D5053, 0xFFD9DBDD, 0xFFFDFDFD, 0xFF75787C, 0xFFE7E8EA, 0xFF2F3133, 0xFFC4C7CA, 0xFFFFFFFF, 0xFF66696D, 0xFFECEDED, 0xFF97999D, 0xFFFFFFFF,
)
private val InnerRing = ring(
    0xFFFFFFFF, 0xFF8B8E92, 0xFFF6F7F8, 0xFF3D4043, 0xFFD9DBDD, 0xFFFDFDFD, 0xFF55585C, 0xFFE7E8EA, 0xFF2F3133, 0xFFC4C7CA, 0xFFFFFFFF, 0xFF56595D, 0xFFECEDED, 0xFF97999D, 0xFFFFFFFF,
)

/** The rough paint of the dials. */
private val Grain: ImageBitmap by lazy {
    val side = 128
    val random = Random(4)
    val pixels = IntArray(side * side) { (random.nextFloat() * random.nextFloat() * 90).toInt() shl 24 }
    Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** A bulb behind a dial, which lights what is within its [reach]. Positions are from the centre. */
private class DialBulb(val x: Float, val y: Float, val reach: Float, val power: Float)

/** They are as uneven as in the car: strong on the left, at the upper right and at the bottom, and weak in between. */
private val DialBulbs = listOf(
    DialBulb(-74f, -30f, 34f, 1f),
    DialBulb(-26f, -78f, 24f, 0.55f),
    DialBulb(42f, -66f, 32f, 0.95f),
    DialBulb(84f, 2f, 24f, 0.6f),
    DialBulb(-72f, 40f, 24f, 0.7f),
    DialBulb(-34f, 84f, 30f, 0.9f),
    DialBulb(42f, 80f, 30f, 1f),
)

/** What the dials of this design consist of. By day they are printed on silver, and after sunset they glow in red. Positions are from the centre. */
private class R50Dial(private val scope: InstrumentScope) {
    private val unit = scope.unit
    private val night = scope.backlight
    private val centre = Offset(CENTRE * unit, CENTRE * unit)
    private val glows = night > 0f && !ClusterStyle.isSimple
    val ink = lerp(R50Colors.Ink, R50Colors.NightInk, night)

    private fun mix(day: Long, dark: Long) = lerp(Color(day), Color(dark), night)

    private fun at(x: Float, y: Float) = centre + Offset(x, y) * unit

    private fun point(radius: Float, angle: Float): Offset {
        val radians = Math.toRadians(angle.toDouble())
        return Offset(radius * sin(radians).toFloat(), -radius * cos(radians).toFloat())
    }

    /** How strongly the bulbs light a place, from 0 to 1. */
    private fun light(x: Float, y: Float): Float = DialBulbs.maxOf { bulb ->
        val distance = ((x - bulb.x).pow(2) + (y - bulb.y).pow(2)) / bulb.reach.pow(2)
        bulb.power * exp(-distance)
    }

    /** The colour of print at a place: after sunset it is deep red between the bulbs, and hot orange in front of them. */
    fun inkAt(x: Float, y: Float): Color {
        if (!glows) return ink
        val light = light(x, y)
        val lit = if (light < 0.5f) lerp(R50Colors.FarInk, R50Colors.NightInk, light * 2) else lerp(R50Colors.NightInk, R50Colors.HotInk, light * 2 - 1)
        return lerp(R50Colors.Ink, lit, night)
    }

    private fun inkAt(place: Offset) = ((place - centre) / unit).let { inkAt(it.x, it.y) }

    /** The chrome ring with the empty face in it. */
    fun housing() = with(scope.draw) {
        if (!ClusterStyle.isSimple) {
            for (layer in 1..4) drawCircle(Color.Black.copy(alpha = 0.14f), (CENTRE + layer * 1.2f) * unit, centre + Offset(0f, 4f * unit))
        }
        rotate(-70f, centre) { drawCircle(Brush.sweepGradient(*OuterRing, center = centre), CENTRE * unit) }
        drawCircle(Color.Black.copy(alpha = 0.55f), CENTRE * 0.974f * unit, style = Stroke(1.1f * unit), center = centre)
        rotate(110f, centre) { drawCircle(Brush.sweepGradient(*InnerRing, center = centre), CENTRE * 0.968f * unit) }
        if (night > 0f) drawCircle(Color.Black.copy(alpha = 0.76f * night), CENTRE * unit, centre)
        drawCircle(Color(0xFF050505), 101f * unit, centre)
        val face = Brush.linearGradient(0f to mix(0xFFAEB3B5, 0xFF2C2B2B), 0.45f to mix(0xFFC9CDCF, 0xFF2A2423), 1f to mix(0xFFD3D6D7, 0xFF40150C), start = at(-100f, -100f), end = at(-50f, 100f))
        drawCircle(face, 100f * unit, centre)
        if (night > 0f) {
            // The bulbs are at the bottom.
            val red = Brush.radialGradient(
                0f to Color(0xC8F2340E), 0.3f to Color(0x80C4260A), 0.62f to Color(0x338C1A06), 1f to Color(0x005A1004),
                center = at(0f, 104f),
                radius = 156f * unit,
            )
            drawCircle(red, 100f * unit, centre, alpha = night)
            if (glows) clipPath(facePath()) {
                for (bulb in DialBulbs) {
                    val place = at(bulb.x, bulb.y)
                    val radius = bulb.reach * 1.5f * unit
                    val glow = Brush.radialGradient(0f to Color(0x8CFF4A1A), 0.45f to Color(0x47E0300C), 1f to Color(0x00A01C06), center = place, radius = radius)
                    drawCircle(glow, radius, place, alpha = night * bulb.power)
                }
            }
        }
        if (!ClusterStyle.isSimple) drawCircle(ShaderBrush(ImageShader(Grain, TileMode.Repeated, TileMode.Repeated)), 100f * unit, centre, alpha = 1f - 0.4f * night)
    }

    /** Printed by day and lit after sunset. */
    private fun mark(radius: Float, angle: Float, length: Float, width: Float, color: Color? = null, x: Float = 0f, y: Float = 0f) {
        val from = at(x, y) + point(radius, angle) * unit
        val to = at(x, y) + point(radius + length, angle) * unit
        val brush = Brush.linearGradient(listOf(color ?: inkAt(from), color ?: inkAt(to)), from, to)
        if (glows) for (spread in listOf(1.6f, 3.4f)) scope.draw.drawLine(brush, from, to, (width + spread) * unit, alpha = 0.2f * night)
        scope.draw.drawLine(brush, from, to, width * unit)
    }

    private fun number(text: String, radius: Float, angle: Float, height: Float) {
        val digits = text.map { Digits[it.digitToInt()] }
        val width = digits.sumOf { it.width.toDouble() }.toFloat() + DIGIT_GAP * (digits.size - 1)
        val middle = centre + point(radius, angle) * unit
        scope.draw.withTransform({
            translate(middle.x, middle.y)
            rotate(angle, Offset.Zero)
            scale(height * unit, height * unit, Offset.Zero)
            translate(-width / 2, -0.5f)
        }) {
            var x = 0f
            digits.forEach { digit ->
                // The light changes across each digit.
                fun inkOf(edge: Float) = point(1f, angle + 90f).let { along -> inkAt(middle + along * ((x + edge - width / 2) * height * unit)) }
                val brush = Brush.horizontalGradient(listOf(inkOf(0f), inkOf(digit.width)), 0f, digit.width)
                translate(left = x) {
                    if (glows) for (spread in listOf(0.1f, 0.24f)) drawPath(digit.path, brush, alpha = 0.17f * night, style = Stroke(spread))
                    drawPath(digit.path, brush)
                }
                x += digit.width + DIGIT_GAP
            }
        }
    }

    /** A scale up to [end] with a long mark for each of its [steps] and a short one between them. Every [largeEvery]th number is large, and the others are small or, if [isCoarse], left out. */
    fun scale(end: Int, steps: Int, isCoarse: Boolean = false, largeEvery: Int = 2, skipsTop: Boolean = false) = scope.draw.clipPath(facePath()) {
        for (half in 0..2 * steps) {
            val angle = R50_START - R50_START * half / steps
            if (half == steps && skipsTop) {
                mark(79.5f, angle, 2f, 4.4f)
            } else if (half % 2 == 0) {
                mark(if (isCoarse) 82f else 79f, angle, 24f, if (isCoarse) 3.8f else 2.7f)
            } else {
                mark(if (isCoarse) 86f else 81.5f, angle, 8f, if (isCoarse) 3f else 3f)
            }
            if (half % 2 != 0 || half == 0) continue
            val step = half / 2
            val text = (end / steps * step).toString()
            if (step % largeEvery == 0) {
                if (isCoarse) number(text, 62f, angle, 24f) else number(text, 68.8f, angle, if (text.length > 3) 13f else 15.8f)
            } else if (!isCoarse && end < 1_000) {
                number(text, 70f, angle, 11.2f)
            }
        }
        // The zero is only an outline, and lies flat.
        val zero = centre + point(if (isCoarse) 66f else 72f, R50_START) * unit
        val size = if (isCoarse) Size(20f, 9f) else Size(15f, 6f)
        rotate(-20f, zero) {
            drawRoundRect(inkAt(zero), zero - Offset(size.width, size.height) * (unit / 2), size * unit, CornerRadius(2f * unit), style = Stroke((if (isCoarse) 2.6f else 1.8f) * unit))
        }
    }

    private fun facePath() = Path().apply { addOval(Rect(centre, 100f * unit)) }

    /** Small words, which are bright everywhere after sunset, so that they can be read on the red at the bottom. */
    fun words(text: String, x: Float, y: Float, size: Float) {
        val color = lerp(R50Colors.Ink, R50Colors.LitWords, night)
        scope.label(text, CENTRE + x, CENTRE + y, size, color = color, lettering = Lettering.Narrow, glow = glow(R50Colors.FarInk))
    }

    private fun glow(color: Color) = if (glows) Shadow(color.copy(alpha = 0.7f * night), blurRadius = 4f * unit) else null

    fun icon(icon: ImageVector, x: Float, y: Float, side: Float, color: Color = inkAt(x, y)) = at(x, y).let {
        scope.draw.drawIcon(icon, color, it.x - side * unit / 2, it.y - side * unit / 2, side * unit)
    }

    /** A lamp, which is a dark hole while it is off. */
    fun lamp(x: Float, y: Float, radius: Float, icon: ImageVector? = null, light: TellTaleLight? = null) {
        val spot = when (light) {
            null -> mix(0xFF2A2B2D, 0xFF0D0908)
            TellTaleLight.Red -> ModernColors.RedLamp.second
            TellTaleLight.Green -> ModernColors.GreenLamp.second
            else -> ModernColors.YellowLamp.second
        }
        if (light != null && !ClusterStyle.isSimple) {
            scope.draw.drawCircle(Brush.radialGradient(0.45f to spot.copy(alpha = 0.6f), 1f to Color.Transparent, center = at(x, y), radius = radius * 2f * unit), radius * 2f * unit, at(x, y))
        }
        scope.draw.drawCircle(spot, radius * unit, at(x, y))
        if (icon != null) icon(icon, x, y, radius * 1.6f, if (light != null) Color(0xFF2A0D02) else mix(0xFF45484B, 0xFF241A17))
    }

    /** The empty display below the hub. */
    fun display(height: Float = 21.5f, y: Float = 20.5f) = with(scope.draw) {
        val corner = height * 0.34f
        val left = -39.5f
        val right = 39.5f
        val bottom = y + height
        val shape = Path().apply {
            fun to(x: Float, y: Float) = at(x, y)
            fun curve(x1: Float, y1: Float, x2: Float, y2: Float) = quadraticTo(to(x1, y1).x, to(x1, y1).y, to(x2, y2).x, to(x2, y2).y)
            moveTo(to(left + corner, y).x, to(left + corner, y).y)
            curve(0f, y - height * 0.05f, right - corner, y)
            curve(right, y, right + height * 0.03f, y + height / 2)
            curve(right, bottom, right - corner, bottom)
            curve(0f, bottom + height * 0.05f, left + corner, bottom)
            curve(left, bottom, left - height * 0.03f, y + height / 2)
            curve(left, y, left + corner, y)
            close()
        }
        if (glows) for (spread in listOf(3f, 7f)) drawPath(shape, Color(0xFFFF3A10).copy(alpha = 0.22f * night), style = Stroke(spread * unit))
        if (!glows) {
            drawPath(shape, Brush.verticalGradient(listOf(mix(0xFF1A0705, 0xFFB81F08), mix(0xFF2A0B07, 0xFFEC3A10)), at(0f, y).y, at(0f, bottom).y))
            return@with
        }
        drawPath(shape, Brush.verticalGradient(listOf(mix(0xFF1A0705, 0xFF8E1706), mix(0xFF2A0B07, 0xFFC02A0A)), at(0f, y).y, at(0f, bottom).y))
        // Its own bulb is left of the middle.
        val spot = at(-11f, y + height * 0.72f)
        drawPath(shape, Brush.radialGradient(0f to Color(0xFFFF4E1C), 0.5f to Color(0x8CF03C12), 1f to Color(0x00D02C0A), center = spot, radius = 44f * unit), alpha = night)
    }

    /** Text on the display. [align] is 0 for left, 0.5 for centred and 1 for right. */
    fun digits(text: String, x: Float, y: Float, size: Float, align: Float) {
        val color = lerp(R50Colors.Digits, R50Colors.NightDigits, night)
        val light = Shadow(color.copy(alpha = 0.6f), blurRadius = 2.6f * unit)
        scope.label(text, CENTRE + x, CENTRE + y, size, color = color, align = align, lettering = Lettering.Display, glow = light)
    }

    /** A small gauge at the bottom, on the left or right [side]. Its needle turns away from the red mark as [value] goes from 0 to 1. */
    fun smallGauge(side: Int, icon: ImageVector) = scope.draw.clipPath(facePath()) {
        SmallMarks.forEachIndexed { index, mark ->
            val isRed = index == if (side < 0) 0 else SmallMarks.lastIndex
            val color = if (isRed) mix(0xFFB4453F, 0xFFFF2A10) else null
            mark(38.5f - mark.length / 2, if (side < 0) mark.angle else -mark.angle, mark.length, mark.width, color, side * 53f, 98f)
        }
        icon(icon, side * 40f + (if (side > 0) 1.5f else 0f), if (side > 0) 77.5f else 74.5f, 13f)
    }

    fun smallNeedle(side: Int, value: Float) = scope.draw.clipPath(facePath()) {
        val pivot = at(side * 53f, 98f)
        val tip = pivot + point(36f, (if (side < 0) -12f else -87f) + 99f * value) * unit
        if (!ClusterStyle.isSimple) drawLine(Color.Black.copy(alpha = 0.25f), pivot + Offset(1f, 2.2f) * unit, tip + Offset(1f, 2.2f) * unit, 2.6f * unit)
        if (glows) drawLine(Color(0xFFFF5A26).copy(alpha = 0.3f * night), pivot, tip, 4.4f * unit)
        drawLine(mix(0xFFE8792A, 0xFFFF7A3C), pivot, tip, 2f * unit)
    }

    fun knob() = with(scope.draw) {
        if (!ClusterStyle.isSimple) for (layer in 0..2) drawCircle(Color.Black.copy(alpha = 0.18f), (4.4f + layer * 0.7f) * unit, at(62f, 47f))
        drawCircle(Color(0xFF0C0C0D), 4.8f * unit, at(60f, 44f))
        drawCircle(Color(0xFF2C2D2F), 3.4f * unit, at(59.2f, 43f))
        drawCircle(Color(0xFF77797B), 1.2f * unit, at(58.5f, 42f))
    }

    /** The shade of the ring on the face, and the reflection on the glass. */
    fun depth() = with(scope.draw) {
        val dark = 0.55f + 0.2f * night
        val shade = Brush.radialGradient(
            0f to Color.Transparent, 0.915f / 1.1f to Color.Transparent, 0.965f / 1.1f to Color.Black.copy(alpha = dark * 0.45f), 1.02f / 1.1f to Color.Black.copy(alpha = dark), 1f to Color.Black.copy(alpha = dark),
            center = at(2f, 4.5f),
            radius = 110f * unit,
        )
        drawCircle(shade, 100f * unit, centre)
        val shine = Path().apply {
            arcTo(Rect(centre, 95f * unit), -157f, 88f, forceMoveTo = true)
            quadraticTo(at(-34f, -62f).x, at(-34f, -62f).y, at(-87.4f, -37.1f).x, at(-87.4f, -37.1f).y)
            close()
        }
        drawPath(shine, Color.White, alpha = 0.10f - 0.075f * night)
    }

    /** A thin needle behind the main one, for the second of two values. */
    fun secondNeedle(angle: Float) = scope.draw.rotate(angle, centre) {
        drawLine(ModernColors.Second, centre, at(0f, -78f), 2.6f * unit)
    }

    fun needle(angle: Float) = with(scope.draw) {
        val pointer = outline("M-2.4 0L-.7 -80H.7L2.4 0Z")
        val sleeve = outline("M-6.2 -4L-3.4 -18.5Q0 -20 3.4 -18.5L6.2 -4Z")
        val tail = outline("M-5 3Q-5.5 10 -1.2 20.5Q0 22.2 1.2 20.5Q5.5 10 5 3Q0 -1.5 -5 3Z")
        val drop = Offset(2f, 3.5f) * unit
        for (blur in ShadowLayers) {
            val shade = ShadowLayer.copy(alpha = 0.13f)
            val spread = blur.toPx()
            translate(drop.x, drop.y) {
                rotate(angle, centre) {
                    listOf(pointer, sleeve, tail).forEach { path ->
                        drawPath(path, shade)
                        if (spread > 0f) drawPath(path, shade, style = Stroke(spread))
                    }
                }
                drawCircle(shade, 10.8f * unit + spread / 2, centre)
            }
        }
        fun across(half: Float, colors: List<Color>) = Brush.horizontalGradient(colors, at(-half, 0f).x, at(half, 0f).x)
        val metal = listOf(mix(0xFFECEEEF, 0xFF6E6561), mix(0xFFA2A6A9, 0xFF3B3533), mix(0xFF6B7073, 0xFF1C1615))
        rotate(angle, centre) {
            if (glows) for (spread in listOf(2.4f, 5f)) drawPath(pointer, Color(0xFFFF5A26).copy(alpha = 0.22f * night), style = Stroke(spread * unit))
            drawPath(pointer, across(2.4f, listOf(mix(0xFFD9691F, 0xFFFF4A18), mix(0xFFF39A4A, 0xFFFFA468), mix(0xFFC95812, 0xFFFF4A18))))
            // It is lit from the hub.
            if (glows) drawPath(pointer, Brush.verticalGradient(0f to Color(0xFF8E1C06), 0.75f to Color(0x008E1C06), startY = at(0f, -80f).y, endY = centre.y), alpha = 0.6f * night)
            drawPath(sleeve, across(6.2f, metal))
        }
        val hub = Brush.radialGradient(
            0f to mix(0xFFF4F5F6, 0xFF8D8480), 0.4f to mix(0xFFB3B7BA, 0xFF4A4340), 0.8f to mix(0xFF7A7F82, 0xFF241C1A), 1f to mix(0xFF5C6063, 0xFF3A120A),
            center = at(-3f, -5.2f),
            radius = 17.3f * unit,
        )
        drawCircle(hub, 10.8f * unit, centre)
        rotate(angle, centre) { drawPath(tail, across(5f, metal)) }
    }

    /** A path in units from the centre. */
    private fun outline(data: String): Path = PathParser().parsePathString(data).toPath().apply {
        transform(Matrix().apply {
            translate(centre.x, centre.y)
            scale(unit, unit)
        })
    }

    private class SmallMark(val angle: Float, val width: Float, val length: Float)

    private companion object {
        val SmallMarks = listOf(SmallMark(-12f, 3.6f, 7.5f), SmallMark(13f, 2.6f, 5f), SmallMark(38f, 3.8f, 7.5f), SmallMark(62f, 2.6f, 5f), SmallMark(87f, 3.6f, 6f))
    }
}

@Composable
private fun R50Instrument(description: String, modifier: Modifier, face: Still, onDraw: R50Dial.() -> Unit) =
    InstrumentCanvas(description, modifier.aspectRatio(1f), { size.width / DIAL_UNITS }, Lettering.Narrow, LocalBacklight.current, face = face) { R50Dial(this).onDraw() }

private const val R50_SPEED_END = 240

/** The end of a scale of twelve round steps for a [value]. */
private fun twelveSteps(value: Double): Int {
    if (value <= 60.0) return 60
    val magnitude = 10.0.pow(floor(log10(value / 12)))
    return (listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it * 12 >= value && it % 1.0 == 0.0 } * 12).roundToInt()
}

/** The distance of the last 30 days, with the totals below its display. */
@Composable
internal fun R50DistanceDial(recentMeters: Double, recentTrips: Int, allMeters: Double, modifier: Modifier = Modifier) {
    val km = recentMeters / 1_000.0
    val end = twelveSteps(km)
    val needle = rememberNeedle(dialAngle(km, end.toDouble()), R50_START)
    val text = (if (km < 100.0) String.format(Locale.ROOT, "%.1f", km) else km.roundToInt().toString()) + " km"
    val recent = "Last 30 days, ${formatCount(recentTrips, "trip")}"
    val all = String.format(Locale.ROOT, "All time %,d km", (allMeters / 1_000.0).toLong())
    val face = Still(end, text, recent, all) {
        with(R50Dial(this)) {
            housing()
            scale(end, steps = 12)
            words("km", -64.5f, 44.5f, 12.5f)
            display()
            digits(text, 0f, 38.4f, 18f, 0.5f)
            words(recent.uppercase(Locale.ROOT), 0f, 60f, 12.2f)
            words(all.uppercase(Locale.ROOT), 0f, 73f, 12.2f)
            depth()
        }
    }
    R50Instrument("$text. $recent. $all", modifier, face) { needle(needle.value) }
}

/** What the speedometer shows of a trip besides the speed. Without a [tankLeft], from 0 to 1, there is no fuel gauge. */
internal class R50Drive(val elapsedSeconds: Long, val meters: Double, val accuracyMeters: Double?, val tankLeft: Double?)

/** The lamps on the speedometer, from left to right and down. */
internal class R50Lamps(val start: TellTale, val recording: TellTale, val gps: TellTale, val beam: TellTale, val battery: TellTale)

private const val LAMP_RADIUS = 38.5f
private const val LAMP_STEP = 28f

/**
 * The speed over the trip, the GPS signal and the tank. The black knob, which runs [onKnob], switches the display between the
 * trip and the [clock]. The [lamps] are off before a trip.
 */
@Composable
internal fun R50Speedometer(speedKmh: Double, drive: R50Drive, lamps: R50Lamps?, clock: String?, onKnob: () -> Unit, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(dialAngle(speedKmh, R50_SPEED_END.toDouble()), R50_START, full = -R50_START)
    // Full at 0 m and empty from 50 m.
    val signal = drive.accuracyMeters?.let { (1.0 - it / 50.0).coerceIn(0.0, 1.0).toFloat() } ?: 0f
    val signalNeedle = rememberNeedle(signal, 0f, full = 1f)
    val tankNeedle = rememberNeedle(drive.tankLeft?.toFloat() ?: 0f, 0f, full = 1f)
    val hasTank = drive.tankLeft != null
    val beam = lamps?.beam?.light != null
    val time = formatDuration(drive.elapsedSeconds.toDouble())
    val km = String.format(Locale.ROOT, "%.1f", drive.meters / 1_000.0)
    val shown = if (clock != null) "Time $clock" else "Elapsed $time, trip $km km"
    val tank = drive.tankLeft?.let { ". Tank about ${aboutPercent(it)}% full" }.orEmpty()
    val face = Still(beam, hasTank) {
        with(R50Dial(this)) {
            housing()
            scale(R50_SPEED_END, steps = 12, skipsTop = true)
            words("km/h", -64.5f, 44.5f, 12.5f)
            icon(WheelIcons.LowBeamLamp, 0f, -92.5f, 14f, if (beam) R50Colors.HighBeam else inkAt(0f, -92.5f))
            smallGauge(-1, WheelIcons.Signal)
            if (hasTank) smallGauge(1, GaugePump)
            icon(WheelIcons.Clock, 47.5f, 44.5f, 12f)
            // Some lamps of the car have nothing to show here.
            for (slot in listOf(0, 1, 5, 6)) slotOf(slot).let { lamp(it.x, it.y, 6.6f) }
            lamp(0f, 62f, 2.7f)
            lamp(17.5f, 62.5f, 6.4f)
            lamp(0f, 76.5f, 5.4f)
            lamp(0f, 89.2f, 5.4f)
            display()
            knob()
            depth()
        }
    }
    Box(modifier.aspectRatio(1f)) {
        R50Instrument("Speedometer, ${speedKmh.roundToInt()} km/h. $shown$tank", Modifier.fillMaxSize(), face) {
            listOf(2 to lamps?.start, 3 to lamps?.recording, 4 to lamps?.gps).forEach { (slot, lamp) ->
                slotOf(slot).let { lamp(it.x, it.y, 6.6f, lamp?.icon, lamp?.light) }
            }
            lamp(-17.5f, 62.5f, 6.4f, WheelIcons.Battery, lamps?.battery?.light)
            if (clock != null) {
                digits(clock, 0f, 38f, 18f, 0.5f)
            } else {
                // Long times leave less room for the distance.
                val size = (13.4f * 9 / (time.length + km.length)).coerceAtMost(13.4f)
                digits(time, -35f, 34.8f, size, 0f)
                digits(km, 35f, 34.8f, size, 1f)
                digits("km", 34.5f, 40.6f, 6.6f, 1f)
            }
            smallNeedle(-1, signalNeedle.value)
            if (hasTank) smallNeedle(1, tankNeedle.value)
            needle(needle.value)
        }
        BoxWithConstraints(Modifier.matchParentSize()) {
            val unit = maxWidth / DIAL_UNITS
            fun Modifier.touch(x: Float, y: Float, side: Dp) = offset(unit * (CENTRE + x) - side / 2, unit * (CENTRE + y) - side / 2).size(side)
            if (lamps != null) {
                val labels = remember { TellTaleLabels() }
                val places = listOf(lamps.start to slotOf(2), lamps.recording to slotOf(3), lamps.gps to slotOf(4), lamps.beam to Offset(0f, -92.5f), lamps.battery to Offset(-17.5f, 62.5f))
                places.forEachIndexed { index, (lamp, place) ->
                    TellTaleKey(lamp, index, labels, Modifier.touch(place.x, place.y, 34.dp), labelGap = 0.dp)
                }
            }
            Box(
                Modifier.touch(55f, 44f, 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onKnob).semantics {
                    contentDescription = "Switch the small display"
                    stateDescription = if (clock != null) "Time of day" else "Trip"
                },
            )
        }
    }
}

/** Where one of the seven lamps in an arc above the hub is. */
private fun slotOf(index: Int): Offset {
    val radians = Math.toRadians(-84.0 + LAMP_STEP * index)
    return Offset(LAMP_RADIUS * sin(radians).toFloat(), -LAMP_RADIUS * cos(radians).toFloat())
}

/** An estimate in steps of 5. */
internal fun aboutPercent(part: Double) = (part * 20).roundToInt() * 5

/** The speed on a small dial, beside the live map or on the map of a replay. */
@Composable
internal fun R50CompactSpeedometer(speedKmh: Double, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(dialAngle(speedKmh, R50_SPEED_END.toDouble()), R50_START, full = -R50_START)
    val face = Still {
        with(R50Dial(this)) {
            housing()
            scale(R50_SPEED_END, steps = 6, isCoarse = true, largeEvery = 1)
            words("km/h", 0f, 56f, 19f)
            depth()
        }
    }
    R50Instrument("Speedometer, ${speedKmh.roundToInt()} km/h", modifier, face) { needle(needle.value) }
}

/** Average and maximum speed of a period, above its distance and number of trips. */
@Composable
internal fun R50PeriodSpeeds(averageKmh: Double, maximumKmh: Double, totalMeters: Double, trips: Int, modifier: Modifier) {
    val average = rememberNeedle(dialAngle(averageKmh, R50_SPEED_END.toDouble()), R50_START)
    val maximum = rememberNeedle(dialAngle(maximumKmh, R50_SPEED_END.toDouble()), R50_START)
    val averageText = averageKmh.roundToInt().toString()
    val maximumText = maximumKmh.roundToInt().toString()
    val face = Still(averageText, maximumText) {
        with(R50Dial(this)) {
            housing()
            scale(R50_SPEED_END, steps = 12)
            words("km/h", 0f, 80f, 12.5f)
            display()
            digits(averageText, -20f, 37.8f, 17f, 0.5f)
            digits(maximumText, 20f, 37.8f, 17f, 0.5f)
            words("AVERAGE", -20f, 57f, 11.5f)
            words("MAXIMUM", 20f, 57f, 11.5f)
            depth()
        }
    }
    Column(modifier, Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        R50Instrument("Average speed $averageText km/h, maximum speed $maximumText km/h", Modifier.widthIn(max = 330.dp).fillMaxWidth(0.9f), face) {
            secondNeedle(maximum.value)
            needle(average.value)
        }
        DisplayStrip(arrayOf("Distance" to String.format(Locale.ROOT, "%.1f km", totalMeters / 1_000.0), "Trips" to trips.toString()), Modifier)
    }
}

@Composable
internal fun R50TripSpeedDial(scale: Int, averageKmh: Double, maximumKmh: Double, replayKmh: Double?, description: String, modifier: Modifier) {
    val maximum = rememberNeedle(dialAngle(maximumKmh, scale.toDouble()), R50_START)
    // During a replay, the needle of the average follows it.
    val main = rememberNeedle(dialAngle(replayKmh ?: averageKmh, scale.toDouble()), R50_START)
    val face = Still(scale) {
        with(R50Dial(this)) {
            housing()
            scale(scale, steps = 4, isCoarse = true, largeEvery = 1)
            words("km/h", 0f, 56f, 19f)
            depth()
        }
    }
    R50Instrument(description, modifier, face) {
        if (replayKmh == null) secondNeedle(maximum.value)
        needle(main.value)
    }
}

/** Trips by start hour as rays on a silver dial, with midnight at the top. */
@Composable
internal fun R50StartHourDial(tripsByHour: List<Int>, busiest: Int, description: String, modifier: Modifier) {
    val max = tripsByHour.max().coerceAtLeast(1)
    val face = Still(tripsByHour, busiest) {
        val dial = R50Dial(this).also { it.housing() }
        val length = 48f
        tripsByHour.forEachIndexed { hour, count ->
            val angle = hour * 15f
            draw.drawLine(Color(0x332B2D30), polar(CENTRE, CENTRE, 22f, angle), polar(CENTRE, CENTRE, 22f + length, angle), 2f * unit)
            if (count > 0) {
                val color = if (hour == busiest) Color(0xFFE0641A) else R50Colors.Ink
                draw.drawLine(color, polar(CENTRE, CENTRE, 22f, angle), polar(CENTRE, CENTRE, 22f + (length * count / max).coerceAtLeast(3f), angle), 8f * unit)
            }
        }
        for (hour in listOf(0, 6, 12, 18)) polar(0f, 0f, 83f, hour * 15f).let { dial.words(hour.toString(), it.x / unit, it.y / unit + 8f, 23f) }
        dial.depth()
    }
    R50Instrument(description, modifier, face) {}
}
