package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Cards and rows

internal val CardShape get() = if (ClusterStyle.isOneUi) OneUiCardShape else if (ClusterStyle.isR50) R50CardShape else if (ClusterStyle.isW212) W212CardShape else ModernCardShape

private val ModernCardShape = RoundedCornerShape(20.dp)
private val OneUiCardShape = RoundedCornerShape(26.dp)
private val R50CardShape = RoundedCornerShape(16.dp)

internal fun Modifier.card(shape: Shape = CardShape, isLine: Boolean = false): Modifier = if (ClusterStyle.isW212) glassScreen() else this
    .clip(shape)
    .then(if (ClusterStyle.isR50 && !isLine) Modifier.background(R50Card) else Modifier.background(WheelColors.Panel))
    // It would cover the lines between the rows of a list.
    .then(if (ClusterStyle.isOneUi || isLine) Modifier else Modifier.border(1.dp, WheelColors.PanelBorder, shape))

private val RowPadding get() = if (ClusterStyle.isOneUi) PaddingValues(horizontal = 24.dp, vertical = 6.dp) else if (ClusterStyle.isW212) PaddingValues(horizontal = 12.dp) else PaddingValues(horizontal = 14.dp, vertical = 2.dp)

/** Puts rows on a card in the modern designs. The others leave them on the page. */
@Composable
fun Group(modifier: Modifier = Modifier, padding: PaddingValues = RowPadding, content: @Composable () -> Unit) {
    if (ClusterStyle.isModern) {
        Column(modifier.fillMaxWidth().wideCard().padding(padding)) { content() }
    } else {
        content()
    }
}

/**
 * A title with what belongs to it. In the modern designs the content is on a card, below its title or, if
 * [titleOnCard], together with it. Those on a card are on a screen in the W220 design. In the W212 design all are, with the title in a bar. [titleModifier] is for the space around a title on the page.
 */
@Composable
fun Section(title: String, titleModifier: Modifier = Modifier, titleOnCard: Boolean = false, content: @Composable () -> Unit) {
    if (ClusterStyle.isW220 && titleOnCard) {
        ScreenSection(title, Modifier.padding(top = 14.dp)) { content() }
    } else if (ClusterStyle.isW212) {
        TitledScreen(title, if (titleOnCard) Modifier.padding(top = 14.dp) else titleModifier, if (titleOnCard) PaddingValues(12.dp) else RowPadding) { content() }
    } else if (!ClusterStyle.isModern) {
        SectionTitle(title, titleModifier)
        content()
    } else if (titleOnCard && ClusterStyle.isOneUi) {
        Column(Modifier.padding(top = 12.dp).fillMaxWidth().wideCard().padding(horizontal = 24.dp, vertical = 18.dp)) {
            SectionTitle(title, Modifier.padding(bottom = 10.dp))
            content()
        }
    } else if (titleOnCard) {
        Column(Modifier.padding(top = 10.dp).fillMaxWidth().card().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
            SectionTitle(title, Modifier.padding(bottom = 6.dp))
            content()
        }
    } else {
        SectionTitle(title, if (ClusterStyle.isOneUi) titleModifier.padding(start = 4.dp) else titleModifier)
        Group(Modifier.padding(top = 6.dp), content = content)
    }
}

/** The symbol at the start of a row. */
@Composable
internal fun IconSquare(icon: ImageVector) {
    if (ClusterStyle.isW212) {
        Box(Modifier.size(30.dp), Alignment.Center) { Icon(icon, contentDescription = null, Modifier.size(25.dp), WheelColors.WheelInk) }
        return
    }
    if (ClusterStyle.isR50) {
        SilverDisc(38.dp) { Icon(icon, contentDescription = null, Modifier.size(21.dp), discInk(R50Colors.Ink)) }
        return
    }
    if (ClusterStyle.isOneUi) {
        Box(Modifier.size(36.dp).background(OneUiColors.square(icon), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, Modifier.size(20.dp), Color.White)
        }
        return
    }
    Box(Modifier.size(40.dp).background(ModernColors.Tonal, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, Modifier.size(22.dp), WheelColors.Accent)
    }
}

/** Large figures side by side on a tonal panel, each below its label. */
@Composable
internal fun TonalStrip(vararg figures: Pair<String, String>, modifier: Modifier = Modifier, isOnCard: Boolean = false) {
    if (ClusterStyle.isW212) {
        ScreenFigures(figures, modifier, isOnCard)
        return
    }
    if (ClusterStyle.isR50) {
        DisplayStrip(figures, modifier)
        return
    }
    val oneUi = ClusterStyle.isOneUi
    val face = if (oneUi && isOnCard) Modifier else if (oneUi) Modifier.wideCard() else Modifier.background(ModernColors.TonalPanel, CardShape)
    Row(modifier.fillMaxWidth().then(face).padding(vertical = if (oneUi && !isOnCard) 16.dp else if (oneUi) 4.dp else 12.dp).height(IntrinsicSize.Min)) {
        figures.forEachIndexed { index, (label, value) ->
            if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(ModernColors.TonalTrack))
            val padding = if (oneUi) PaddingValues(start = if (index > 0) 16.dp else if (isOnCard) 0.dp else 24.dp, end = 4.dp) else if (figures.size > 2) PaddingValues(start = 10.dp, end = 2.dp) else PaddingValues(start = 18.dp, end = 6.dp)
            Column(Modifier.weight(1f).padding(padding).semantics(mergeDescendants = true) {}) {
                Caption(label)
                Text(if (oneUi) withSmallUnits(value) else AnnotatedString(value), style = WheelType.Figure, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun ModernSwitch(checked: Boolean) {
    if (ClusterStyle.isOneUi) {
        OneUiSwitch(checked)
        return
    }
    Switch(
        checked = checked,
        onCheckedChange = null,
        thumbContent = if (checked) {
            { Icon(WheelIcons.Check, contentDescription = null, Modifier.size(16.dp)) }
        } else {
            null
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = ModernColors.Filled,
            checkedBorderColor = ModernColors.Filled,
            checkedIconColor = ModernColors.Filled,
            uncheckedThumbColor = WheelColors.Muted,
            uncheckedTrackColor = WheelColors.Track,
            uncheckedBorderColor = WheelColors.Muted,
        ),
    )
}

/** A row whose value opens a menu with the other choices. */
@Composable
internal fun <T> MenuRow(label: String, options: List<T>, selected: T, text: (T) -> String, divider: Boolean = true, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).bottomDivider(divider),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = WheelType.BodyBold)
        val ink = if (ClusterStyle.isW212) W212Colors.Ink else WheelColors.Accent
        Box {
            Row(
                Modifier
                    .height(if (ClusterStyle.isW212) 48.dp else 44.dp)
                    .then(if (ClusterStyle.isW212) Modifier.silverSlot(corner = 10.dp, padding = 3.dp).clip(KeyShape).drawBehind { drawSilverKey(0f) } else Modifier.clip(CircleShape).background(ModernColors.Tonal))
                    .clickable(role = Role.DropdownList) { expanded = true }
                    .semantics { contentDescription = "$label: ${text(selected)}" }
                    .padding(start = 16.dp, end = 12.dp),
                Arrangement.spacedBy(6.dp),
                Alignment.CenterVertically,
            ) {
                Text(text(selected), style = WheelType.BodyBold, color = ink)
                Icon(WheelIcons.Expand, contentDescription = null, Modifier.size(18.dp), ink)
            }
            ChoiceMenu(expanded, options, selected, text, onDismiss = { expanded = false }, onSelect)
        }
    }
}

/** The [options] below the row or the key that opened them. */
@Composable
internal fun <T> ChoiceMenu(expanded: Boolean, options: List<T>, selected: T, text: (T) -> String, onDismiss: () -> Unit, onSelect: (T) -> Unit) {
    DropdownMenu(expanded, onDismiss, shape = CardShape, containerColor = WheelColors.Panel) {
        options.forEach { option ->
            val isSelected = option == selected
            DropdownMenuItem(
                text = {
                    Text(
                        text(option),
                        style = if (isSelected) WheelType.BodyBold else WheelType.Body,
                        color = if (isSelected) WheelColors.Accent else WheelColors.Ink,
                    )
                },
                onClick = {
                    onDismiss()
                    onSelect(option)
                },
                modifier = Modifier.semantics { if (isSelected) stateDescription = "Selected" },
            )
        }
    }
}

// Keys

/** The options side by side in one pill, with the selected one filled. */
@Composable
internal fun <T> PillSelector(options: List<Pair<T, String>>, selected: Set<T>, role: Role, onSelect: (T) -> Unit, modifier: Modifier, height: Dp) {
    if (ClusterStyle.isOneUi) {
        OneUiSelector(options, selected, role, onSelect, modifier, minOf(height, 44.dp))
        return
    }
    Row(modifier.background(ModernColors.Tonal, CircleShape).padding(4.dp).selectableGroup()) {
        options.forEach { (value, label) ->
            val isSelected = value in selected
            Box(
                Modifier
                    .weight(1f)
                    .height(height - 4.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) ModernColors.Filled else Color.Transparent)
                    .selectable(isSelected, role = role) { onSelect(value) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = WheelType.RowBold.copy(fontSize = 15.sp),
                    color = if (isSelected) WheelColors.OnAccent else WheelColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The options as pills of their own, with the selected one in white. */
@Composable
private fun <T> OneUiSelector(options: List<Pair<T, String>>, selected: Set<T>, role: Role, onSelect: (T) -> Unit, modifier: Modifier, height: Dp) {
    Row(modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value in selected
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .clip(CircleShape)
                    .background(if (isSelected) WheelColors.Ink else WheelColors.Well)
                    .selectable(isSelected, role = role) { onSelect(value) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = WheelType.RowBold, color = if (isSelected) Color.Black else WheelColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun PillTab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val oneUi = ClusterStyle.isOneUi
    // Five names side by side have no room for the largest text sizes of the phone.
    val tooLarge = (LocalDensity.current.fontScale / 1.15f).coerceAtLeast(1f)
    val ink = if (oneUi) { if (selected) WheelColors.Ink else WheelColors.Muted } else if (selected) WheelColors.Accent else WheelColors.Ink
    Column(
        modifier
            .clip(CardShape)
            .background(if (selected && !oneUi) ModernColors.Tonal else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(25.dp), ink)
        Text(
            label,
            style = if (oneUi) WheelType.Lamp.copy(fontSize = WheelType.Lamp.fontSize / tooLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) else WheelType.Caption.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = ink,
            maxLines = 1,
        )
    }
}

// Dials

/** Zero stands at this angle and the end of the scale at its mirror image. */
internal const val SCALE_START = -126f

private fun scaleAngle(value: Double, end: Double): Float =
    (SCALE_START - 2 * SCALE_START * (value / end).coerceIn(0.0, 1.0)).toFloat()

private const val SPEED_END = 240.0

internal fun openDialAngle(kmh: Double) = scaleAngle(kmh, SPEED_END)

internal fun InstrumentScope.arc(c: Float, radius: Float, width: Float, from: Float, to: Float, color: Color) {
    if (to - from < 0.5f) return
    draw.drawArc(
        color,
        from - 90f,
        to - from,
        useCenter = false,
        topLeft = Offset((c - radius) * unit, (c - radius) * unit),
        size = Size(2 * radius * unit, 2 * radius * unit),
        style = Stroke(width * unit, cap = StrokeCap.Round),
    )
}

/** An open dial with [c] as its centre and half of its width: a ring that arcs are drawn on, with a scale inside. In the One UI design, the ring consists of ticks that light up. */
internal class OpenDial(private val scope: InstrumentScope, private val c: Float) {
    private val ringWidth = c * 0.072f
    private val ringRadius = c - ringWidth / 2f - c * 0.006f

    fun ring() {
        if (ClusterStyle.isOneUi) {
            ticksTo(-SCALE_START) { OneUiColors.Unlit }
            return
        }
        scope.draw.drawCircle(WheelColors.Track, ringRadius * scope.unit, Offset(c * scope.unit, c * scope.unit), style = Stroke(ringWidth * scope.unit))
    }

    fun arcTo(angle: Float, color: Color) {
        if (ClusterStyle.isOneUi) {
            // The second of two values stays in the background.
            ticksTo(angle) { if (color == WheelColors.Accent) OneUiColors.speed(it) else WheelColors.Muted }
        } else {
            scope.arc(c, ringRadius, ringWidth, SCALE_START, angle, color)
        }
    }

    private fun ticksTo(angle: Float, color: (part: Float) -> Color) {
        val count = if (c > 100f) 80 else 48
        for (tick in 0..count) {
            val part = tick / count.toFloat()
            val at = SCALE_START - 2 * SCALE_START * part
            // The first one is lit only if there is something to show.
            if (at > angle || (tick == 0 && angle <= SCALE_START)) return
            scope.draw.drawLine(color(part), scope.polar(c, c, c * 0.985f, at), scope.polar(c, c, c * 0.885f, at), c * 0.017f * scope.unit, StrokeCap.Round)
        }
    }

    fun dot(angle: Float, color: Color) {
        if (!ClusterStyle.isOneUi) scope.draw.drawCircle(color, c * 0.0197f * scope.unit, scope.polar(c, c, ringRadius, angle))
    }

    /** A bar across the ring, for the speed limit. */
    fun bar(angle: Float, color: Color) =
        scope.tick(c, c, ringRadius + ringWidth / 2f, ringWidth * 1.5f, angle, c * 0.028f, color)

    fun scale(steps: Int, majorEvery: Int, textSize: Float, numbersAt: Float, number: (Int) -> String?) {
        val oneUi = ClusterStyle.isOneUi
        for (step in 0..steps) {
            val angle = SCALE_START - 2 * SCALE_START * step / steps
            val outer = c * 0.862f
            if (step % majorEvery == 0) {
                if (!oneUi) scope.tick(c, c, outer, c * 0.067f, angle, 2.6f.coerceAtMost(c * 0.03f))
                val text = number(step) ?: continue
                val centre = scope.polar(c, c, c * numbersAt, angle)
                scope.label(
                    text,
                    centre.x / scope.unit,
                    centre.y / scope.unit + textSize * 0.36f,
                    textSize,
                    color = if (oneUi) WheelColors.Muted else scope.ink,
                    weight = if (oneUi) FontWeight.Normal else FontWeight.SemiBold,
                )
            } else if (!oneUi) {
                scope.tick(c, c, outer, c * 0.038f, angle, 1.3f, WheelColors.Muted.copy(alpha = 0.6f))
            }
        }
    }

    fun needle(angle: Float, color: Color, isMain: Boolean = true) {
        // The lit ticks end where it would point.
        if (ClusterStyle.isOneUi) return
        val centre = Offset(c * scope.unit, c * scope.unit)
        val base = c * (if (isMain) 0.04f else 0.028f) * scope.unit
        val tip = 1.2f * scope.unit
        val top = centre.y - c * 0.584f * scope.unit
        val shape = Path().apply {
            moveTo(centre.x - base, centre.y)
            lineTo(centre.x - tip, top + 2 * tip)
            quadraticTo(centre.x, top - tip, centre.x + tip, top + 2 * tip)
            lineTo(centre.x + base, centre.y)
            close()
        }
        scope.draw.rotate(angle, centre) { drawPath(shape, color) }
        if (isMain) scope.draw.drawCircle(color, c * 0.072f * scope.unit, centre)
    }
}

/** The speed on a large dial. The dots on its ring are the thresholds from Settings, the red bar is the speed limit. */
@Composable
internal fun ModernSpeedometer(speedKmh: Double, thresholdsKmh: List<Double>, limitKmh: Int?, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(openDialAngle(speedKmh), SCALE_START, full = -SCALE_START)
    val text = speedKmh.roundToInt().toString()
    val limit = limitKmh?.let { ". Speed limit $it km/h" }.orEmpty()
    val face = Still {
        with(OpenDial(this, 173f)) {
            ring()
            scale(steps = 48, majorEvery = 4, textSize = 17f, numbersAt = 0.67f) { (it * 5).toString() }
        }
    }
    Instrument(346f, "Speedometer, $text km/h$limit", modifier, face = face) {
        with(OpenDial(this, 173f)) {
            arcTo(needle.value, WheelColors.Accent)
            thresholdsKmh.filter { it in 1.0..<SPEED_END }.forEach {
                val angle = openDialAngle(it)
                dot(angle, if (angle < needle.value) WheelColors.Background else WheelColors.Muted)
            }
            limitKmh?.let { bar(openDialAngle(it.toDouble()), WheelColors.Red) }
            needle(needle.value, WheelColors.Accent)
        }
        label(text, 173f, 265f, 58f, weight = FontWeight.Bold)
        label("km/h", 173f, 289f, 17f, color = WheelColors.Muted, weight = FontWeight.SemiBold)
        limitKmh?.let { modernLimitSign(173f, 312f, 16f, it) }
    }
}

internal fun InstrumentScope.modernLimitSign(x: Float, y: Float, radius: Float, limitKmh: Int) {
    val centre = Offset(x * unit, y * unit)
    draw.drawCircle(Color.White, radius * unit, centre)
    draw.drawCircle(Color(0xFFC5221F), radius * 0.86f * unit, centre, style = Stroke(radius * 0.26f * unit))
    val text = limitKmh.toString()
    val size = radius * if (text.length > 2) 0.72f else 0.95f
    label(text, x, y + size * 0.36f, size, color = Color(0xFF0B1530), weight = FontWeight.Bold)
}

@Composable
internal fun ModernLimitSign(limitKmh: Int) =
    Instrument(44f, "Speed limit $limitKmh km/h", Modifier.size(44.dp)) { modernLimitSign(22f, 22f, 21f, limitKmh) }

/** The small dial beside the figures below the live map. */
@Composable
internal fun ModernCompactSpeedometer(speedKmh: Double, limitKmh: Int?, modifier: Modifier = Modifier) {
    if (ClusterStyle.isOneUi) {
        OneUiCompactSpeedometer(speedKmh, limitKmh, modifier)
        return
    }
    val needle = rememberNeedle(openDialAngle(speedKmh), SCALE_START, full = -SCALE_START)
    val face = Still {
        with(OpenDial(this, 68f)) {
            ring()
            scale(steps = 24, majorEvery = 4, textSize = 11f, numbersAt = 0.6f) { if (it % 8 == 0) (it * 10).toString() else null }
        }
    }
    Instrument(136f, "Speedometer, ${speedKmh.roundToInt()} km/h", modifier, face = face) {
        with(OpenDial(this, 68f)) {
            arcTo(needle.value, WheelColors.Accent)
            limitKmh?.let { bar(openDialAngle(it.toDouble()), WheelColors.Red) }
            needle(needle.value, WheelColors.Accent)
        }
    }
}

/** Average and maximum speed of a period, above its distance and number of trips. */
@Composable
internal fun ModernPeriodSpeeds(
    averageKmh: Double,
    maximumKmh: Double,
    totalMeters: Double,
    trips: Int,
    thresholdsKmh: List<Double>,
    modifier: Modifier,
) {
    val average = rememberNeedle(openDialAngle(averageKmh), SCALE_START)
    val maximum = rememberNeedle(openDialAngle(maximumKmh), SCALE_START)
    val averageText = averageKmh.roundToInt().toString()
    val maximumText = maximumKmh.roundToInt().toString()
    Column(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Instrument(
            300f,
            "Average speed $averageText km/h, maximum speed $maximumText km/h",
            Modifier.widthIn(max = 320.dp).fillMaxWidth(0.86f),
            // There is nothing in the gap of the scale.
            aspectRatio = if (ClusterStyle.isOneUi) 300f / 254f else 1f,
            face = Still {
                with(OpenDial(this, 150f)) {
                    ring()
                    scale(steps = 48, majorEvery = 4, textSize = 15f, numbersAt = 0.67f) { (it * 5).toString() }
                }
            },
        ) {
            with(OpenDial(this, 150f)) {
                arcTo(maximum.value, ModernColors.Second)
                arcTo(average.value, WheelColors.Accent)
                thresholdsKmh.filter { it in 1.0..<SPEED_END }.map(::openDialAngle).filter { it > maximum.value }.forEach {
                    dot(it, WheelColors.Muted)
                }
                needle(maximum.value, WheelColors.Muted, isMain = false)
                needle(average.value, WheelColors.Accent)
            }
            if (ClusterStyle.isOneUi) {
                label(averageText, 150f, 150f, 62f, weight = FontWeight.Bold)
                label("km/h on average", 150f, 175f, 14f, color = WheelColors.Muted)
                label("$maximumText maximum", 150f, 206f, 15f, weight = FontWeight.SemiBold)
                return@Instrument
            }
            label(averageText, 116f, 210f, 30f, color = WheelColors.Accent, weight = FontWeight.Bold)
            label(maximumText, 184f, 210f, 30f, weight = FontWeight.Bold)
            label("average", 115f, 231f, 14f, color = WheelColors.Muted, weight = FontWeight.Medium)
            label("maximum", 185f, 231f, 14f, color = WheelColors.Muted, weight = FontWeight.Medium)
            label("km/h", 150f, 258f, 14f, color = WheelColors.Muted, weight = FontWeight.SemiBold)
        }
        TonalStrip("Distance" to kilometres(totalMeters), "Trips" to trips.toString())
    }
}

private fun kilometres(meters: Double) = String.format(Locale.ROOT, "%.1f km", meters / 1_000.0)

@Composable
internal fun ModernTripSpeedDial(scale: Int, averageKmh: Double, maximumKmh: Double, replayKmh: Double?, description: String, modifier: Modifier) {
    fun angle(kmh: Double) = scaleAngle(kmh, scale.toDouble())
    val maximum = rememberNeedle(angle(maximumKmh), SCALE_START)
    // During a replay, the needle of the average follows it.
    val main = rememberNeedle(angle(replayKmh ?: averageKmh), SCALE_START)
    val face = Still(scale) {
        with(OpenDial(this, 67f)) {
            ring()
            scale(steps = 12, majorEvery = 3, textSize = 13f, numbersAt = 0.6f) { (scale * it / 12).toString() }
        }
    }
    Instrument(134f, description, modifier, face = face) {
        with(OpenDial(this, 67f)) {
            if (replayKmh == null) arcTo(maximum.value, ModernColors.Second)
            arcTo(main.value, WheelColors.Accent)
            if (replayKmh == null) needle(maximum.value, WheelColors.Muted, isMain = false)
            needle(main.value, WheelColors.Accent)
        }
        if (ClusterStyle.isOneUi) {
            label((replayKmh ?: averageKmh).roundToInt().toString(), 67f, 76f, 28f, weight = FontWeight.Bold)
            label("km/h", 67f, 91f, 11f, color = WheelColors.Muted)
        }
    }
}

/** Trips by start hour as rays around a disc, with midnight at the top. */
@Composable
internal fun ModernStartHourDial(tripsByHour: List<Int>, busiest: Int, description: String, modifier: Modifier) {
    val max = tripsByHour.max().coerceAtLeast(1)
    Instrument(136f, description, modifier) {
        val disc = if (ClusterStyle.isLight) ModernColors.Tonal.copy(alpha = 0.6f) else ModernColors.Tonal
        draw.drawCircle(disc, 67f * unit, Offset(68f * unit, 68f * unit))
        tripsByHour.forEachIndexed { hour, count ->
            val length = 1f + 27f * count / max
            val color = if (hour == busiest) WheelColors.Accent else if (count > 0) ModernColors.Second else ModernColors.TonalTrack
            draw.drawLine(
                color,
                polar(68f, 68f, 21f, hour * 15f),
                polar(68f, 68f, 21f + length, hour * 15f),
                5f * unit,
                StrokeCap.Round,
            )
        }
        for (hour in listOf(0, 6, 12, 18)) {
            val centre = polar(68f, 68f, 56f, hour * 15f)
            label(hour.toString(), centre.x / unit, centre.y / unit + 4.7f, 13f, weight = FontWeight.SemiBold)
        }
    }
}

/** The distance of the last 30 days on an arc, and the totals beside it. */
@Composable
internal fun ModernTotals(recentMeters: Double, recentTrips: String, allMeters: Double, allTrips: String, modifier: Modifier) {
    val km = recentMeters / 1_000.0
    val scale = roundScale(km)
    val end = rememberNeedle(scaleAngle(km, scale), SCALE_START)
    val text = String.format(Locale.ROOT, "%.1f", km)
    Row(
        modifier.background(ModernColors.TonalPanel, RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
        Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        Instrument(
            170f,
            "$text km in the last 30 days, on a scale to ${scale.roundToInt()}",
            Modifier.weight(1f, fill = false).widthIn(max = 200.dp),
            aspectRatio = 170f / 164f,
        ) {
            arc(85f, 78f, 13f, SCALE_START, -SCALE_START, ModernColors.TonalTrack)
            arc(85f, 78f, 13f, SCALE_START, end.value, WheelColors.Accent)
            label(text, 85f, 89f, if (text.length > 6) 29f else 36f, weight = FontWeight.Bold)
            label("km", 85f, 112f, 16f, weight = FontWeight.Medium)
            label("0", 35f, 157f, 13f, color = WheelColors.Muted, weight = FontWeight.Medium)
            label(scale.roundToInt().toString(), 129f, 157f, 13f, color = WheelColors.Muted, weight = FontWeight.Medium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val figure = WheelType.Figure.copy(fontSize = 23.sp, lineHeight = 29.sp)
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Caption("Last 30 days")
                Text(recentTrips, style = figure, maxLines = 1)
            }
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Caption("All time")
                Text(kilometres(allMeters), style = figure, maxLines = 1)
                Text(allTrips, style = WheelType.Row.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium))
            }
        }
    }
}

/** A figure beside a small ring that is filled up to [fraction]. */
@Composable
internal fun RowScope.RingCard(fraction: Float, icon: ImageVector, value: String, label: String) {
    val narrow = hasNarrowColumns()
    val scale = if (narrow) 0.75f else 1f
    Row(
        Modifier.weight(1f).card().semantics(mergeDescendants = true) {}.padding(start = if (narrow) 9.dp else 12.dp, end = if (narrow) 6.dp else 10.dp, top = 14.dp, bottom = 14.dp),
        Arrangement.spacedBy(if (narrow) 8.dp else 10.dp),
        Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(48.dp * scale)) {
                val stroke = Stroke(6.dp.toPx() * scale, cap = StrokeCap.Round)
                drawCircle(WheelColors.Track, 20.dp.toPx() * scale, style = stroke)
                if (fraction > 0f) {
                    val inset = 4.dp.toPx() * scale
                    drawArc(
                        WheelColors.Accent,
                        -90f,
                        360f * fraction.coerceAtMost(1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(40.dp.toPx() * scale, 40.dp.toPx() * scale),
                        style = stroke,
                    )
                }
            }
            Icon(icon, contentDescription = null, Modifier.size(22.dp * scale), WheelColors.Accent)
        }
        Column {
            Text(value, style = if (narrow) WheelType.Figure.copy(fontSize = 17.sp) else WheelType.Figure, maxLines = 1)
            Text(label, style = WheelType.Caption, color = WheelColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// Charts

/** A bar filled up to [fraction]. */
@Composable
internal fun PillBar(fraction: Float, modifier: Modifier = Modifier) {
    if (ClusterStyle.isOneUi) {
        GradientBar(fraction, listOf(OneUiColors.LightBlue, OneUiColors.Blue), modifier)
        return
    }
    Canvas(modifier.height(12.dp)) {
        val radius = size.height / 2f
        val middle = size.height / 2f
        fun line(to: Float, color: Color) = drawLine(color, Offset(radius, middle), Offset(to, middle), size.height, StrokeCap.Round)
        line(size.width - radius, WheelColors.Track)
        if (fraction > 0f) line(radius + (size.width - 2 * radius) * fraction, WheelColors.Accent)
    }
}

/** A bar with a round top. */
internal fun InstrumentScope.roundBar(center: Float, top: Float, bottom: Float, width: Float, color: Color) {
    val left = (center - width / 2f) * unit
    val right = (center + width / 2f) * unit
    val radius = minOf(if (ClusterStyle.isOneUi) 14f else 6f, width / 2f, bottom - top) * unit
    draw.drawPath(
        Path().apply {
            moveTo(left, bottom * unit)
            lineTo(left, top * unit + radius)
            quadraticTo(left, top * unit, left + radius, top * unit)
            lineTo(right - radius, top * unit)
            quadraticTo(right, top * unit, right, top * unit + radius)
            lineTo(right, bottom * unit)
            close()
        },
        color,
    )
}

/** The slider of the replay: a thick track with a gap around its handle. */
internal fun DrawScope.drawGapSlider(inset: Float, span: Float, fraction: Float) {
    if (ClusterStyle.isOneUi) {
        drawRoundSlider(inset, span, fraction)
        return
    }
    val y = size.height / 2f
    val x = inset + span * fraction
    val gap = 8.dp.toPx()
    val width = 8.dp.toPx()
    val cap = width / 2f
    if (x - gap > inset + cap) drawLine(WheelColors.Accent, Offset(inset + cap, y), Offset(x - gap, y), width, StrokeCap.Round)
    if (x + gap < inset + span - cap) {
        drawLine(ModernColors.TonalTrack, Offset(x + gap, y), Offset(inset + span - cap, y), width, StrokeCap.Round)
    }
    drawLine(WheelColors.Accent, Offset(x, y - 11.dp.toPx()), Offset(x, y + 11.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
}

/** The speed ranges as one bar in the colours from slow to fast. Its handles are the thresholds between them. */
@Composable
internal fun ThresholdBar(thresholds: List<Double>, text: (Double) -> String, step: (List<Double>, Int, Int) -> List<Double>, onStep: (Int, Int) -> Unit) {
    // Not while dragging, or the handle would run away from the finger.
    val fitting = if (thresholds.last() > 145.0) 250.0 else 150.0
    var draggedEnd by remember { mutableStateOf<Double?>(null) }
    val end = draggedEnd ?: fitting
    val currentThresholds by rememberUpdatedState(thresholds)
    val currentFitting by rememberUpdatedState(fitting)
    val currentStep by rememberUpdatedState(step)
    val currentOnStep by rememberUpdatedState(onStep)
    val haptics = LocalHapticFeedback.current

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(66.dp)
            .pointerInput(Unit) {
                val inset = 10.dp.toPx()
                var index = -1
                var finger = 0.0
                var shown = emptyList<Double>()
                fun scale() = (draggedEnd ?: currentFitting) / (size.width - 2 * inset)
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        shown = currentThresholds
                        draggedEnd = currentFitting
                        val touched = (start.x - inset) * scale()
                        index = shown.indices.minBy { abs(shown[it] - touched) }
                        finger = shown[index]
                    },
                    onDragEnd = { draggedEnd = null },
                    onDragCancel = { draggedEnd = null },
                ) { change, amount ->
                    change.consume()
                    finger += amount * scale()
                    while (abs(finger - shown[index]) >= 2.5) {
                        val direction = if (finger > shown[index]) 1 else -1
                        val next = currentStep(shown, index, direction)
                        if (next[index] == shown[index]) break
                        shown = next
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnStep(index, direction)
                        // A threshold that is not a multiple of 5 can come out just past the finger.
                        if ((finger - shown[index]) * direction < 0) break
                    }
                }
            },
    ) {
        val inset = 10.dp
        val perKmh = (maxWidth - inset * 2) / end.toFloat()
        fun x(kmh: Double): Dp = inset + perKmh * kmh.coerceAtMost(end).toFloat()
        Canvas(Modifier.matchParentSize()) {
            val y = 48.dp.toPx()
            val edges = listOf(0.0) + thresholds + end
            edges.zipWithNext().forEachIndexed { index, (from, to) ->
                val start = x(from).toPx() + if (index == 0) 0f else 9.dp.toPx()
                val stop = x(to).toPx() - if (index == thresholds.size) 0f else 9.dp.toPx()
                val color = ModernColors.Speeds[(index * ModernColors.Speeds.lastIndex.toFloat() / thresholds.size).roundToInt()]
                if (stop > start) drawLine(color, Offset(start, y), Offset(stop, y), 12.dp.toPx(), StrokeCap.Round)
            }
            thresholds.forEach {
                drawLine(WheelColors.Accent, Offset(x(it).toPx(), 35.dp.toPx()), Offset(x(it).toPx(), 61.dp.toPx()), 5.dp.toPx(), StrokeCap.Round)
            }
        }
        thresholds.forEachIndexed { index, kmh ->
            Box(
                Modifier.offset(x(kmh) - 24.dp).size(48.dp, 66.dp).semantics {
                    contentDescription = "Speed threshold ${index + 1}, km/h"
                    stateDescription = text(kmh)
                    progressBarRangeInfo = ProgressBarRangeInfo(kmh.toFloat(), 0f..end.toFloat())
                    setProgress { target ->
                        if (target.toDouble() == kmh) return@setProgress false
                        currentOnStep(index, if (target > kmh) 1 else -1)
                        true
                    }
                },
                contentAlignment = Alignment.TopCenter,
            ) {
                Text(text(kmh), Modifier.padding(top = 4.dp), style = WheelType.Section.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
            }
        }
    }
}

// Maps

/** A route on a small tile in the colour of the map, from its start to a pin at its end. */
internal fun DrawScope.drawRouteTile(lines: List<List<Offset>>, place: (Offset) -> Offset) {
    val start = lines.firstOrNull()?.firstOrNull()?.let(place)
    lines.forEach { line ->
        val path = Path()
        line.forEachIndexed { index, point -> place(point).let { if (index == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
        drawPath(path, WheelColors.Route, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    drawStartDot(start ?: center)
    val end = lines.lastOrNull()?.lastOrNull()?.let(place) ?: return
    drawPin(end, 0.62f)
}

private fun DrawScope.drawStartDot(center: Offset) {
    drawCircle(WheelColors.Background, 5.7.dp.toPx(), center)
    drawCircle(WheelColors.Accent, 3.3.dp.toPx(), center)
}

/** A map pin whose tip is at [tip]. At a [scale] of 1 it is 30 dp tall. */
internal fun DrawScope.drawPin(tip: Offset, scale: Float) {
    val unit = scale * 1.dp.toPx()
    val pin = Path().apply {
        moveTo(0f, 0f)
        cubicTo(-7f * unit, -8f * unit, -11f * unit, -13f * unit, -11f * unit, -19f * unit)
        cubicTo(-11f * unit, -33.6f * unit, 11f * unit, -33.6f * unit, 11f * unit, -19f * unit)
        cubicTo(11f * unit, -13f * unit, 7f * unit, -8f * unit, 0f, 0f)
        close()
    }
    translate(tip.x, tip.y) {
        drawPath(pin, WheelColors.Background, style = Stroke(2.4f * unit, join = StrokeJoin.Round))
        drawPath(pin, WheelColors.Accent)
        drawCircle(WheelColors.Background, 4.5f * unit, Offset(0f, -19f * unit))
    }
}

/** The car on the live map, pointing up. */
internal fun DrawScope.drawPositionDot() {
    val unit = size.width / 44f
    drawCircle(WheelColors.Accent.copy(alpha = 0.25f))
    drawCircle(Color.White, 15.5f * unit)
    drawCircle(ModernColors.Filled, 12.5f * unit)
    val arrow = Path().apply {
        moveTo(22f * unit, 14f * unit)
        lineTo(27.5f * unit, 28f * unit)
        lineTo(22f * unit, 25f * unit)
        lineTo(16.5f * unit, 28f * unit)
        close()
    }
    drawPath(arrow, Color.White)
}
