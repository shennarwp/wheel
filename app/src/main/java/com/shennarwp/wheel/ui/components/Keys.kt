package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType

/** The face of a key from top to bottom, and the darker face it shows while held in. */
enum class KeyTone(
    val top: Color,
    val upper: Color,
    val lower: Color,
    val bottom: Color,
    val pressedTop: Color,
    val pressedBottom: Color,
    val content: Color,
) {
    Neutral(
        Color(0xFF3A3F43), Color(0xFF2C3033), Color(0xFF212527), Color(0xFF282C2F),
        Color(0xFF0E1011), Color(0xFF1D2022), WheelColors.Ink,
    ),
    Primary(
        Color(0xFFFFB23F), Color(0xFFFF9F1C), Color(0xFFF29111), Color(0xFFF79A1A),
        Color(0xFFB06A0A), Color(0xFFCC7E12), WheelColors.OnAmber,
    ),
    Danger(
        Color(0xFFDB3A20), Color(0xFFD3341B), Color(0xFFBF2C15), Color(0xFFC63018),
        Color(0xFF64160A), Color(0xFF86200F), Color.White,
    ),
}

private val KeyShape = RoundedCornerShape(9.dp)
private val TrayShape = RoundedCornerShape(13.dp)

/** The dark recess that keys sit in. */
fun Modifier.well(shape: Shape = TrayShape): Modifier = this
    .clip(shape)
    .background(WheelColors.Well)
    .drawBehind {
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = 6.dp.toPx()))
    }
    .border(1.dp, WheelColors.WellBorder, shape)

internal fun Modifier.keyFace(tone: KeyTone, pressed: Boolean): Modifier = drawBehind {
    if (pressed) {
        drawRect(Brush.verticalGradient(listOf(tone.pressedTop, tone.pressedBottom)))
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = 7.dp.toPx()))
    } else {
        drawRect(
            Brush.verticalGradient(
                0f to tone.top,
                0.49f to tone.upper,
                0.51f to tone.lower,
                1f to tone.bottom,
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

@Composable
fun KeyTray(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.well().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        content = content,
    )
}

@Composable
fun Key(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: KeyTone = KeyTone.Neutral,
    contentColor: Color = tone.content,
    enabled: Boolean = true,
    description: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = modifier
            .clip(KeyShape)
            .keyFace(tone, pressed)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { if (description != null) contentDescription = description }
            .alpha(if (enabled) 1f else 0.45f),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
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
    Key(onClick, modifier.height(height), tone, contentColor, enabled) {
        Spacer(Modifier.width(12.dp))
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        KeyLabel(label, textStyle, Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(12.dp))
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
    Key(onClick, modifier.height(height), tone, enabled = enabled) {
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
    Key(onClick, modifier.size(width, height), tone, contentColor, enabled, description) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
    }
}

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
) {
    KeyTray(modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .clip(KeyShape)
                    .keyFace(KeyTone.Neutral, isSelected)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
            ) {
                Text(
                    label,
                    style = if (isSelected) WheelType.RowBold else WheelType.Row,
                    color = if (isSelected) WheelColors.Amber else WheelColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                KeyLamp(isSelected)
            }
        }
    }
}

/** A key for one of the app's tabs. Like a switch in Settings, it stays pressed in with its lamp lit while open. */
@Composable
fun TabKey(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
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
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(
            label,
            style = if (selected) SmallKeyText else WheelType.Lamp,
            color = if (selected) WheelColors.Amber else WheelColors.Ink,
            maxLines = 1,
        )
        KeyLamp(selected)
    }
}

@Composable
internal fun KeyLamp(lit: Boolean) {
    Box(
        Modifier
            .size(16.dp, 4.dp)
            .drawBehind {
                if (lit) {
                    val glow = 6.dp.toPx()
                    drawRoundRect(
                        color = WheelColors.Amber.copy(alpha = 0.18f),
                        topLeft = Offset(-glow / 2, -glow / 2),
                        size = Size(size.width + glow, size.height + glow),
                        cornerRadius = CornerRadius(glow),
                    )
                }
                drawRoundRect(
                    color = if (lit) WheelColors.Amber else Color(0xFF0A0B0C),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            },
    )
}

val LargeKeyText = WheelType.BodyBold.copy(fontSize = 18.sp)
val SmallKeyText = WheelType.Lamp.copy(fontWeight = FontWeight.Bold)
