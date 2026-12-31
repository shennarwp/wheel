package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.theme.ByDesign
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

/** The face of a key from top to bottom, and the darker face it shows while held in. */
class KeyFace(
    val top: Color,
    val upper: Color,
    val lower: Color,
    val bottom: Color,
    val pressedTop: Color,
    val pressedBottom: Color,
)

private val DarkFace = KeyFace(
    Color(0xFF3A3F43), Color(0xFF2C3033), Color(0xFF212527), Color(0xFF282C2F),
    Color(0xFF0E1011), Color(0xFF1D2022),
)

/** W204 keys are all dark. Only their symbols are coloured. */
private val W204Face = KeyFace(
    Color(0xFF393D41), Color(0xFF2B2F32), Color(0xFF232629), Color(0xFF1C1F21),
    Color(0xFF0B0C0D), Color(0xFF191B1D),
)

/** Black glass with a reflection on its upper half. Keys light up blue while held. */
private val W206Face = KeyFace(
    Color(0xFF2A2F38), Color(0xFF12151B), Color(0xFF050609), Color(0xFF0B0D12),
    Color(0xFF123A75), Color(0xFF1B56A8),
)
private val W206PrimaryFace = KeyFace(
    Color(0xFF5FA8F5), Color(0xFF2E7BDB), Color(0xFF1D62BC), Color(0xFF1653A6),
    Color(0xFF123A75), Color(0xFF1B56A8),
)

private val W220Face = KeyFace(
    Color(0xFF47494B), Color(0xFF26282A), Color(0xFF1A1B1C), Color(0xFF101112),
    Color(0xFF08090A), Color(0xFF17181A),
)

/** The oval keys of the R50, which have a bright upper edge. */
private val R50Face = KeyFace(
    Color(0xFF3B3D40), Color(0xFF242628), Color(0xFF232527), Color(0xFF17181A),
    Color(0xFF0E0F10), Color(0xFF1D1F21),
)
private val R50PrimaryFace = KeyFace(
    Color(0xFFFF9A3D), Color(0xFFF3721C), Color(0xFFF3701A), Color(0xFFD95508),
    Color(0xFFB34506), Color(0xFFD95508),
)
private val R50DangerFace = KeyFace(
    Color(0xFFEE4A3A), Color(0xFFC92418), Color(0xFFC92317), Color(0xFFA5150C),
    Color(0xFF7C0E07), Color(0xFFA5150C),
)

/** The flat keys of the modern designs. Only the ripple shows that they are held. */
private fun flatFace(color: Color) = KeyFace(color, color, color, color, color, color)

/** True for keys that lie on a photo or a map, where a tonal face would be hard to see. */
internal val LocalKeysOnPicture = compositionLocalOf { false }

enum class KeyTone(private val w201Face: KeyFace) {
    Neutral(DarkFace),
    Primary(
        KeyFace(
            Color(0xFFFFB23F), Color(0xFFFF9F1C), Color(0xFFF29111), Color(0xFFF79A1A),
            Color(0xFFB06A0A), Color(0xFFCC7E12),
        ),
    ),
    Danger(
        KeyFace(
            Color(0xFFDB3A20), Color(0xFFD3341B), Color(0xFFBF2C15), Color(0xFFC63018),
            Color(0xFF64160A), Color(0xFF86200F),
        ),
    ),
    ;

    val face: KeyFace
        get() = when (ClusterStyle.design) {
            ClusterDesign.W201 -> w201Face
            ClusterDesign.W204 -> W204Face
            ClusterDesign.W206 -> if (this == Primary) W206PrimaryFace else W206Face
            ClusterDesign.W220 -> W220Face
            ClusterDesign.R50 -> if (this == Primary) R50PrimaryFace else if (this == Danger) R50DangerFace else R50Face
            // Those of the W212 are all silver, see drawSilverKey.
            ClusterDesign.W212, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> flatFace(
                when (this) {
                    Neutral -> ModernColors.Tonal
                    Primary -> ModernColors.Filled
                    Danger -> WheelColors.Red
                },
            )
        }

    val content: Color
        get() = if (ClusterStyle.isW212) { if (this == Danger) W212Colors.RedInk else W212Colors.Ink } else when (this) {
            Neutral -> if (ClusterStyle.isModern && !ClusterStyle.isOneUi && !ClusterStyle.isR50) WheelColors.Accent else WheelColors.Ink
            Primary -> when {
                ClusterStyle.isW204 -> WheelColors.Accent
                ClusterStyle.isW220 -> WheelColors.Warning
                else -> WheelColors.OnAccent
            }
            Danger -> when {
                ClusterStyle.isW201 -> Color.White
                ClusterStyle.isModern -> ModernColors.OnDanger
                ClusterStyle.isW220 -> WheelColors.RedInk
                else -> WheelColors.Red
            }
        }
}

internal val KeyShape: Shape by ByDesign(RoundedCornerShape(9.dp), RectangleShape, RectangleShape, RaisedKeyShape, CircleShape, w212 = RoundedCornerShape(7.dp))
private val TrayShape: Shape by ByDesign(
    RoundedCornerShape(13.dp),
    RoundedCornerShape(4.dp),
    RoundedCornerShape(14.dp),
    RoundedCornerShape(9.dp),
    RoundedCornerShape(14.dp),
)

/** The dark recess that keys sit in. A card in the modern designs. */
fun Modifier.well(shape: Shape = TrayShape): Modifier = if (ClusterStyle.isOneUi) clip(shape).background(WheelColors.Well) else if (ClusterStyle.isModern && !ClusterStyle.hasRaisedKeys) card(shape) else this
    .clip(shape)
    .background(WheelColors.Well)
    .drawBehind {
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = 6.dp.toPx()))
    }
    .border(1.dp, WheelColors.WellBorder, shape)

/** Only W220 keys show the [corner], where their upper edge catches the light. */
internal fun Modifier.keyFace(tone: KeyTone, press: State<Float>, corner: Dp = 15.dp): Modifier =
    drawBehind { drawKeyFace(tone, press.value, corner) }

/** The face of a key that stays in while [pressed]. */
internal fun Modifier.keyFace(tone: KeyTone, pressed: Boolean): Modifier =
    drawBehind { drawKeyFace(tone, if (pressed) 1f else 0f) }

/** W206, W212, W220 and R50 keys go in by degrees, as far as [press]. */
internal fun DrawScope.drawKeyFace(tone: KeyTone, press: Float = 0f, corner: Dp = 15.dp) {
    if (ClusterStyle.isW220) {
        drawW220Key(press, corner.toPx())
    } else if (ClusterStyle.isW212) {
        drawSilverKey(press)
    } else if (ClusterStyle.isR50) {
        drawR50Key(tone.face, press)
    } else if (ClusterStyle.isModern) {
        drawRect(tone.face.top)
    } else if (ClusterStyle.isW206) {
        val face = tone.face
        drawRect(Brush.verticalGradient(0f to face.top, 0.42f to face.upper, 0.44f to face.lower, 1f to face.bottom))
        if (press > 0f) drawRect(Brush.verticalGradient(listOf(face.pressedTop, face.pressedBottom)), alpha = press)
    } else if (press >= 0.5f) {
        drawRect(Brush.verticalGradient(listOf(tone.face.pressedTop, tone.face.pressedBottom)))
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = 7.dp.toPx()))
    } else {
        drawRect(
            Brush.verticalGradient(
                0f to tone.face.top,
                0.49f to tone.face.upper,
                0.51f to tone.face.lower,
                1f to tone.face.bottom,
            ),
        )
        drawRect(Color.White.copy(alpha = 0.22f), size = Size(size.width, 1.dp.toPx()))
        val shade = 3.dp.toPx()
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                startY = size.height - shade,
                endY = size.height,
            ),
            topLeft = Offset(0f, size.height - shade),
            size = Size(size.width, shade),
        )
    }
}

private fun Modifier.keyTray(): Modifier = when (ClusterStyle.design) {
    ClusterDesign.W201 -> well().padding(4.dp)
    ClusterDesign.W204 -> chromeBar()
    ClusterDesign.W206 -> glassBar()
    ClusterDesign.W212, ClusterDesign.W220, ClusterDesign.R50, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> this
}

/** A tray for keys above each other. The keys share its height. */
@Composable
fun KeyColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val w206 = ClusterStyle.isW206
    if (ClusterStyle.isModern || ClusterStyle.isW220) {
        Column(modifier, Arrangement.spacedBy(9.dp), content = content)
        return
    }
    Column(
        modifier.then(if (w206) Modifier.glassBar() else Modifier.well().padding(4.dp)),
        Arrangement.spacedBy(if (w206) 1.dp else 4.dp),
        content = content,
    )
}

@Composable
fun KeyTray(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    if (ClusterStyle.isW212) {
        SilverKeys(modifier, content)
        return
    }
    Row(
        modifier = modifier.keyTray(),
        horizontalArrangement = Arrangement.spacedBy(
            when {
                ClusterStyle.isModern -> 12.dp
                ClusterStyle.isW220 -> 10.dp
                ClusterStyle.isW206 -> 1.dp
                else -> 3.dp
            },
        ),
        content = content,
    )
}

/** Holds [IconKey]s: a tray in the W201 design, or else loose buttons. */
@Composable
fun IconKeyTray(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    if (ClusterStyle.isW201) {
        KeyTray(modifier, content)
    } else {
        Row(modifier, Arrangement.spacedBy(if (ClusterStyle.isOneUi && !LocalKeysOnPicture.current) 0.dp else if (ClusterStyle.isModern) 8.dp else 10.dp), content = content)
    }
}

@Composable
fun Key(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: KeyTone = KeyTone.Neutral,
    contentColor: Color = tone.content,
    enabled: Boolean = true,
    description: String? = null,
    shape: Shape = KeyShape,
    outlined: Boolean = false,
    isRocker: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    val corner = if (shape === FrameKeyShape) 5.dp else 15.dp
    Row(
        modifier = modifier
            .then(if (ClusterStyle.isW220) Modifier.raisedKey(corner) else if (ClusterStyle.isW212 && !LocalInSlot.current) Modifier.silverSlot(corner = 10.dp, padding = 3.dp) else if (ClusterStyle.isR50) Modifier.keyRim(shape) else Modifier)
            .clip(shape)
            .then(
                when {
                    isRocker -> Modifier.drawBehind { drawHazardRocker(press.value) }
                    outlined -> Modifier.outlinedFace(shape, press)
                    else -> Modifier.keyFace(tone, press, corner)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { if (description != null) contentDescription = description }
            .dimmed(!enabled)
            .sinking(press),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (ClusterStyle.isW212) inkOnSilver(contentColor) else contentColor) { content() }
    }
}

/** A key with an optional icon beside its label. */
@Composable
fun LabelKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tone: KeyTone = KeyTone.Neutral,
    contentColor: Color = tone.content,
    height: Dp = 56.dp,
    textStyle: TextStyle = WheelType.BodyBold,
    enabled: Boolean = true,
) {
    if (ClusterStyle.isW201 && icon == WheelIcons.Stop) {
        Key(onClick, modifier.height(height), tone, contentColor, enabled, isRocker = true) {
            // One on each half of the rocker.
            Box(Modifier.weight(1f), Alignment.Center) { HazardLines(Modifier.size(34.dp)) }
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), Alignment.Center) { KeyLabel(label, textStyle) }
        }
        return
    }
    // Only the symbol of the key for stopping is red.
    val isHazard = ClusterStyle.isModern && icon == WheelIcons.Stop
    val shownTone = if (isHazard) KeyTone.Neutral else tone
    Key(onClick, modifier.height(height), shownTone, if (isHazard) shownTone.content else contentColor, enabled) {
        Spacer(Modifier.width(12.dp))
        if (isHazard) {
            HazardSign(Modifier.size(28.dp))
            Spacer(Modifier.width(9.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        KeyLabel(label, textStyle, Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(12.dp))
    }
}

/** A single small key, such as one at the end of a row. A pill in the W206 and modern designs. */
@Composable
fun SmallKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    contentColor: Color = KeyTone.Neutral.content,
    height: Dp = 40.dp,
    enabled: Boolean = true,
) {
    if (ClusterStyle.isW220) {
        Key(onClick, modifier.height(44.dp), contentColor = contentColor, enabled = enabled, shape = FrameKeyShape) {
            Spacer(Modifier.width(14.dp))
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(7.dp))
            }
            KeyLabel(label, WheelType.BodyBold)
            Spacer(Modifier.width(15.dp))
        }
        return
    }
    val w206 = ClusterStyle.isW206
    if (!w206 && !ClusterStyle.isModern) {
        KeyTray(modifier) { LabelKey(label, onClick, icon = icon, contentColor = contentColor, height = height, enabled = enabled) }
        return
    }
    Key(onClick, modifier.height(44.dp), contentColor = contentColor, enabled = enabled, shape = if (w206) CircleShape else KeyShape, outlined = w206) {
        Spacer(Modifier.width(if (icon == null) 18.dp else 13.dp))
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        KeyLabel(label, if (w206) WheelType.Body.copy(fontWeight = FontWeight.Medium) else WheelType.BodyBold)
        Spacer(Modifier.width(18.dp))
    }
}

/** A key with its icon above the label. */
@Composable
fun StackedKey(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 84.dp,
    iconSize: Dp = 28.dp,
    gap: Dp = 8.dp,
    tone: KeyTone = KeyTone.Neutral,
    textStyle: TextStyle = WheelType.RowBold,
    enabled: Boolean = true,
) {
    Key(onClick, modifier.height(height), tone, enabled = enabled, shape = if (ClusterStyle.isModern && !ClusterStyle.isW212) CardShape else KeyShape) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
            KeyLabel(label, textStyle)
        }
    }
}

@Composable
fun IconKey(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 52.dp,
    height: Dp = 44.dp,
    tone: KeyTone = KeyTone.Neutral,
    contentColor: Color = tone.content,
    enabled: Boolean = true,
) {
    if (ClusterStyle.hasRaisedKeys) {
        Key(onClick, modifier.size(50.dp, 48.dp), tone, contentColor, enabled, description) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(23.dp))
        }
        return
    }
    if (ClusterStyle.isModern) {
        val face = when {
            LocalKeysOnPicture.current -> if (ClusterStyle.isOneUi) OneUiColors.Floating else WheelColors.Panel
            // Symbols without a face, unless they stand out.
            ClusterStyle.isOneUi && tone == KeyTone.Neutral -> Color.Transparent
            else -> tone.face.top
        }
        ModernIconKey(icon, description, onClick, modifier, face, contentColor, enabled)
        return
    }
    val frame = when (ClusterStyle.design) {
        ClusterDesign.W201 -> modifier.size(width, height)
        ClusterDesign.W204 -> modifier.size(50.dp).roundKeyFrame()
        ClusterDesign.W220 -> modifier.size(46.dp, 48.dp)
        else -> modifier.size(46.dp)
    }
    val shape = if (ClusterStyle.isW201 || ClusterStyle.isW220) KeyShape else CircleShape
    if (ClusterStyle.isW201 && icon == WheelIcons.Stop) {
        // Too small for the rocker.
        Key(onClick, frame, tone, contentColor, enabled, description) {
            HazardLines(Modifier.padding(bottom = 4.dp).size(32.dp))
        }
        return
    }
    Key(onClick, frame, tone, contentColor, enabled, description, shape, outlined = ClusterStyle.isW206) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun ModernIconKey(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
    face: Color,
    contentColor: Color,
    enabled: Boolean = true,
    shape: Shape = if (ClusterStyle.isOneUi) CircleShape else RoundedCornerShape(16.dp),
) {
    Box(
        modifier
            .size(if (ClusterStyle.isOneUi && LocalKeysOnPicture.current) 44.dp else 48.dp)
            .clip(shape)
            .background(face)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .dimmed(!enabled),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(23.dp), contentColor)
    }
}

/** Always a layer, unlike alpha(): without one, the clipped face of a key can vanish when the key becomes enabled. */
internal fun Modifier.dimmed(dim: Boolean): Modifier = graphicsLayer { alpha = if (dim) 0.45f else 1f }

@Composable
private fun KeyLabel(label: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(label, modifier, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Interlocked keys: the selected one stays pressed in with its lamp lit. */
@Composable
fun <T> SelectorKeys(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
) = SelectorKeys(options, setOf(selected), Role.RadioButton, onSelect, modifier, height)

@Composable
private fun <T> SelectorKeys(options: List<Pair<T, String>>, selected: Set<T>, role: Role, onSelect: (T) -> Unit, modifier: Modifier, height: Dp) {
    if (ClusterStyle.isW206) {
        StarSelector(options, selected, role, onSelect, modifier, height - 6.dp)
        return
    }
    if (ClusterStyle.isW212) {
        SilverSelector(options, selected, role, onSelect, modifier, height)
        return
    }
    if (ClusterStyle.isR50) {
        R50Selector(options, selected, role, onSelect, modifier, height)
        return
    }
    if (ClusterStyle.isModern) {
        PillSelector(options, selected, role, onSelect, modifier, height)
        return
    }
    if (ClusterStyle.isW220) {
        LampSelector(options, selected, role, onSelect, modifier, height)
        return
    }
    KeyTray(modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            val isSelected = value in selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .clip(KeyShape)
                    .keyFace(KeyTone.Neutral, isSelected)
                    .selectable(isSelected, role = role) { onSelect(value) }
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
            ) {
                if (ClusterStyle.isW204) KeyLamp(isSelected)
                Text(
                    label,
                    style = if (isSelected) WheelType.RowBold else WheelType.Row,
                    color = selectableInk(isSelected),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!ClusterStyle.isW204) KeyLamp(isSelected)
            }
        }
    }
}

/** A switch as one of several keys in a W204 [KeyTray]. It stays pressed in with its lamp lit while on. */
@Composable
fun RowScope.SwitchKey(label: String, icon: ImageVector, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .height(72.dp)
            .keyFace(KeyTone.Neutral, checked)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        val ink = selectableInk(checked)
        KeyLamp(checked)
        Icon(icon, contentDescription = null, Modifier.size(24.dp), ink)
        Text(label, style = if (checked) WheelType.RowBold else WheelType.Row, color = ink, maxLines = 1)
    }
}

/** A key for one of the app's tabs. Like a switch in Settings, it stays pressed in with its lamp lit while open. */
@Composable
fun TabKey(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (ClusterStyle.isW206) {
        BallTab(label, icon, selected, onClick, modifier)
        return
    }
    if (ClusterStyle.isW212) {
        SilverTab(label, icon, selected, onClick, modifier)
        return
    }
    if (ClusterStyle.isR50) {
        ToggleTab(label, icon, selected, onClick, modifier)
        return
    }
    if (ClusterStyle.isModern) {
        PillTab(label, icon, selected, onClick, modifier)
        return
    }
    if (ClusterStyle.isW220) {
        LampKey(label, icon, selected, onClick, modifier)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        modifier = modifier
            .clip(KeyShape)
            .keyFace(KeyTone.Neutral, selected || pressed)
            .selectable(selected, interaction, ripple(), role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        val w204 = ClusterStyle.isW204
        val ink = selectableInk(selected)
        if (w204) KeyLamp(selected)
        Icon(icon, contentDescription = null, Modifier.size(24.dp), if (w204) ink else LocalContentColor.current)
        Text(label, style = if (selected) SmallKeyText else WheelType.Lamp, color = ink, maxLines = 1)
        if (!w204) KeyLamp(selected)
    }
}

/** Label of a key that stays pressed in while selected. W204 keys leave the amber to the lamp. */
private fun selectableInk(selected: Boolean): Color = when {
    ClusterStyle.isW204 -> if (selected) WheelColors.Ink else WheelColors.Muted
    else -> if (selected) WheelColors.Accent else WheelColors.Ink
}

private val UnlitLamp by ByDesign(Color(0xFF0A0B0C), Color(0xFF45494C), Color(0xFF2C3850), Color(0xFF5B5650), Color(0xFFDCE5F2), Color(0xFF2C3233))

@Composable
internal fun KeyLamp(lit: Boolean) {
    Box(
        Modifier
            .size(if (ClusterStyle.isW204) 20.dp else 16.dp, 4.dp)
            .drawBehind {
                if (lit) {
                    val glow = 6.dp.toPx()
                    drawRoundRect(
                        color = WheelColors.Accent.copy(alpha = 0.18f),
                        topLeft = Offset(-glow / 2, -glow / 2),
                        size = Size(size.width + glow, size.height + glow),
                        cornerRadius = CornerRadius(glow),
                    )
                }
                drawRoundRect(
                    color = if (lit) WheelColors.Accent else UnlitLamp,
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            },
    )
}

internal val ModernKeyText get() = WheelType.BodyBold.copy(fontSize = 17.sp, lineHeight = 22.sp)
val LargeKeyText get() = WheelType.BodyBold.copy(fontSize = 18.sp)
val SmallKeyText get() = WheelType.Lamp.copy(fontWeight = FontWeight.Bold)
