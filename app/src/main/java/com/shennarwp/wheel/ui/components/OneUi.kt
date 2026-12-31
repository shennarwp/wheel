package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.roundToInt

/** Colours that only the One UI design has. */
internal object OneUiColors {
    /** Sheets and dialogs, which are above the page. */
    val Floating = Color(0xFF1F1F21)

    /** A card on a sheet. */
    val Inner = Color(0xFF141416)
    val RouteTile = Color(0xFF26282C)
    val Unlit = Color(0xFF3A3A3C)
    val Average = Color(0xFFE5564C)

    val Blue = Color(0xFF387AFF)
    val LightBlue = Color(0xFF4AA8FF)
    val Teal = Color(0xFF1DCFB5)
    val LightGreen = Color(0xFF52D860)
    val Amber = Color(0xFFFFBF2E)
    val Red = Color(0xFFE5443B)

    private val SpeedScale = listOf(Blue, Teal, LightGreen, Amber, Red)

    /** From blue at the start of a dial, a [part] of 0, to red at its end. */
    fun speed(part: Float): Color {
        val position = part.coerceIn(0f, 1f) * SpeedScale.lastIndex
        val index = position.toInt().coerceAtMost(SpeedScale.lastIndex - 1)
        return lerp(SpeedScale[index], SpeedScale[index + 1], position - index)
    }

    /** Each symbol in a list always has the same colour. */
    fun square(icon: ImageVector): Color = when (icon) {
        WheelIcons.Automatic, WheelIcons.Bluetooth, WheelIcons.Home -> Color(0xFF4E6BD6)
        WheelIcons.Gps, WheelIcons.Cloud, WheelIcons.Map, WheelIcons.Navigation -> Color(0xFF3F8FE6)
        WheelIcons.Pin, WheelIcons.Place, WheelIcons.Check -> Color(0xFF20998F)
        WheelIcons.Car, WheelIcons.Camera -> Color(0xFFD9675E)
        WheelIcons.Fuel, WheelIcons.Bell, WheelIcons.Star -> Color(0xFFD9782B)
        WheelIcons.Receipt, WheelIcons.Calendar, WheelIcons.List -> Color(0xFF239A6B)
        WheelIcons.Chart, WheelIcons.Dial -> Color(0xFF387AFF)
        WheelIcons.Moon, WheelIcons.Upload, WheelIcons.Download -> Color(0xFF7D6BDB)
        else -> Color(0xFF6B7280)
    }
}

/** False inside of sheets and cards, where a card keeps to the margins. */
internal val LocalWideCards = compositionLocalOf { true }

/** A card that reaches over the margins of an upright page in the One UI design. */
@Composable
internal fun Modifier.wideCard(shape: Shape = CardShape): Modifier = if (hasWideCards()) overMargins().card(shape) else card(shape)

@Composable
internal fun hasWideCards(): Boolean = ClusterStyle.isOneUi && LocalWideCards.current && !isLandscape()

/** One line of a card that consists of several rows of a long list. */
@Composable
internal fun Modifier.cardLine(isFirst: Boolean, isLast: Boolean): Modifier {
    if (ClusterStyle.isW212) return fillMaxWidth().glassScreen(opensUp = !isFirst, opensDown = !isLast)
    val corner = if (ClusterStyle.isR50) 16.dp else 26.dp
    val top = if (isFirst) corner else 0.dp
    val bottom = if (isLast) corner else 0.dp
    val shape = RoundedCornerShape(top, top, bottom, bottom)
    return fillMaxWidth().then(if (hasWideCards()) Modifier.overMargins() else Modifier).card(shape, isLine = true)
}

// Text

/** The units of a [value] such as "14.2 km" or "8 h 47 min" are smaller than its numbers. */
internal fun withSmallUnits(value: String): AnnotatedString = buildAnnotatedString {
    value.split(' ').forEachIndexed { index, word ->
        if (index > 0) append(' ')
        if (word.any { it.isDigit() } || word == "–") append(word) else withStyle(SpanStyle(fontSize = 0.68.em)) { append(word) }
    }
}

internal val OneUiFigure get() = WheelType.Figure.copy(fontSize = 26.sp, lineHeight = 32.sp)

@Composable
internal fun BigFigure(label: String, value: String, modifier: Modifier = Modifier, style: TextStyle = OneUiFigure, alignment: Alignment.Horizontal = Alignment.Start) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = alignment) {
        if (label.isNotEmpty()) Caption(label)
        Text(withSmallUnits(value), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// Controls

@Composable
internal fun OneUiSwitch(checked: Boolean) = Canvas(Modifier.size(46.dp, 26.dp)) {
    val radius = size.height / 2f
    drawRoundRect(if (checked) OneUiColors.Blue else Color(0xFF5A5A5E), cornerRadius = CornerRadius(radius))
    drawCircle(WheelColors.Ink, radius - 3.dp.toPx(), Offset(if (checked) size.width - radius else radius, radius))
}

// Dials

/** A bar for each of the last days around the distance of all of them, clockwise from the top, with today as the last one. */
@Composable
internal fun DayRing(metersByDay: List<Double>, trips: String, time: String, modifier: Modifier = Modifier) {
    val km = metersByDay.sum() / 1_000.0
    val text = if (km < 100.0) String.format(Locale.ROOT, "%.1f", km) else km.roundToInt().toString()
    val today = String.format(Locale.ROOT, "%.1f", metersByDay.last() / 1_000.0)
    val description = "$text km in the last ${metersByDay.size} days, $trips, $time. Today $today km. A bar for each day"
    Instrument(320f, description, modifier) {
        draw.drawCircle(Color(0xFF121214), 99f * unit, Offset(160f * unit, 160f * unit))
        val most = metersByDay.max().coerceAtLeast(1.0)
        val step = 360f / metersByDay.size
        metersByDay.forEachIndexed { index, meters ->
            val angle = step * (index + 0.5f)
            val isToday = index == metersByDay.lastIndex
            if (meters <= 0.0) {
                draw.drawCircle(if (isToday) WheelColors.Ink else OneUiColors.Unlit, 4.5f * unit, polar(160f, 160f, 113f, angle))
                return@forEachIndexed
            }
            val part = index / metersByDay.lastIndex.toFloat()
            val color = if (part < 0.5f) lerp(OneUiColors.Blue, OneUiColors.Teal, part * 2) else lerp(OneUiColors.Teal, OneUiColors.LightGreen, part * 2 - 1)
            val length = 3f + 38f * (meters / most).toFloat()
            draw.drawLine(if (isToday) WheelColors.Ink else color, polar(160f, 160f, 113f, angle), polar(160f, 160f, 113f + length, angle), 9f * unit, StrokeCap.Round)
        }
        label("Last ${metersByDay.size} days", 160f, 118f, 13.5f, color = WheelColors.Muted)
        label(text, 160f, 176f, fitTextSize(text, 58f, 160f), weight = FontWeight.Bold)
        label("km", 160f, 200f, 17f, weight = FontWeight.Bold)
        label(trips, 160f, 224f, 13.5f)
        label(time, 160f, 241f, 13.5f, color = WheelColors.Muted)
    }
}

/** The speed on ticks that light up, like on a watch. The left arc is full with the best GPS [accuracyMeters], the right one goes once around in an hour. */
@Composable
internal fun OneUiSpeedometer(speedKmh: Double, limitKmh: Int?, accuracyMeters: Double?, elapsedSeconds: Long, modifier: Modifier = Modifier, isReplay: Boolean = false) {
    val needle = rememberNeedle(openDialAngle(speedKmh), SCALE_START, full = -SCALE_START)
    val text = speedKmh.roundToInt().toString()
    val limit = limitKmh?.let { ". Speed limit $it km/h" }.orEmpty()
    // Full at 0 m and empty from 50 m.
    val accuracy = if (accuracyMeters == null) 0f else (1.0 - accuracyMeters / 50.0).coerceIn(0.0, 1.0).toFloat()
    val face = Still {
        with(OpenDial(this, 173f)) {
            ring()
            scale(steps = 24, majorEvery = 4, textSize = 14f, numbersAt = 0.8f) { (it * 10).toString() }
        }
        innerArc(-1f, 1f, OneUiColors.Teal.copy(alpha = 0.25f))
        innerArc(1f, 1f, OneUiColors.LightBlue.copy(alpha = 0.25f))
    }
    // In a replay, an unknown accuracy does not mean that there was no signal.
    val gps = if (accuracyMeters != null) "GPS ± ${accuracyMeters.roundToInt()} m" else if (isReplay) null else "No GPS"
    val time = "${elapsedSeconds / 60} min"
    Instrument(346f, listOfNotNull("Speedometer, $text km/h$limit", gps).joinToString(". "), modifier, face = face) {
        with(OpenDial(this, 173f)) {
            arcTo(needle.value, WheelColors.Accent)
            limitKmh?.let { bar(openDialAngle(it.toDouble()), OneUiColors.Red) }
        }
        innerArc(-1f, accuracy, OneUiColors.Teal)
        innerArc(1f, elapsedSeconds % 3_600 / 3_600f, OneUiColors.LightBlue)
        limitKmh?.let { modernLimitSign(173f, 95f, 23f, it) }
        label(text, 173f, 207f, 92f, weight = FontWeight.Bold)
        label("km/h", 173f, 233f, 17f, color = WheelColors.Muted)
        fun legend(text: String, x: Float, color: Color) {
            val start = x - (textWidth(text, 13.5f) + 12f) / 2f
            draw.drawCircle(color, 4f * unit, Offset((start + 4f) * unit, 318f * unit))
            label(text, start + 13f, 322.5f, 13.5f, align = 0f)
        }
        if (gps != null) legend(gps, 122f, if (accuracyMeters == null) OneUiColors.Unlit else OneUiColors.Teal)
        legend(time, if (gps != null) 230f else 173f, OneUiColors.LightBlue)
    }
}

/**
 * An arc inside the ticks, on the left with a [side] of -1 or on the right with 1. It is filled from the bottom, where it
 * begins at the angle of the first or the last tick, and ends just before the top.
 */
private fun InstrumentScope.innerArc(side: Float, fraction: Float, color: Color) {
    if (fraction <= 0f) return
    // The round end reaches 2 degrees further.
    val start = -SCALE_START - 2f
    val sweep = (start - 5f) * fraction
    val from = if (side < 0f) -start else start - sweep
    arc(173f, 112f, 8f, from, from + sweep, color)
}

/** The small dial beside the figures on the map, with the speed in its middle. */
@Composable
internal fun OneUiCompactSpeedometer(speedKmh: Double, limitKmh: Int?, modifier: Modifier = Modifier) {
    val needle = rememberNeedle(openDialAngle(speedKmh), SCALE_START, full = -SCALE_START)
    val text = speedKmh.roundToInt().toString()
    Instrument(136f, "Speedometer, $text km/h", modifier, face = Still { OpenDial(this, 68f).ring() }) {
        with(OpenDial(this, 68f)) {
            arcTo(needle.value, WheelColors.Accent)
            limitKmh?.let { bar(openDialAngle(it.toDouble()), OneUiColors.Red) }
        }
        label(text, 68f, 81f, 42f, weight = FontWeight.Bold)
        label("km/h", 68f, 99f, 14f, color = WheelColors.Muted)
    }
}

// Bars

/** A part of a [SegmentBar]. */
internal class BarPart(val label: String, val amount: Double, val text: String, val color: Color)

/** The [parts] of a whole in one bar, and below it what they mean. */
@Composable
internal fun SegmentBar(parts: List<BarPart>, modifier: Modifier = Modifier) {
    val whole = parts.sumOf { it.amount }
    if (whole <= 0.0) return
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(28.dp).clip(CircleShape)) {
            var x = 0f
            parts.forEach {
                val width = size.width * (it.amount / whole).toFloat()
                drawRect(it.color, Offset(x, 0f), Size(width, size.height))
                x += width
            }
        }
        Column(Modifier.padding(top = 10.dp)) {
            parts.forEach {
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(it.color, CircleShape))
                    Text(it.label, Modifier.weight(1f), style = WheelType.Row)
                    Text(it.text, style = WheelType.RowBold)
                }
            }
        }
    }
}

/** A thin bar that is filled up to [fraction]. */
@Composable
internal fun GradientBar(fraction: Float, colors: List<Color>, modifier: Modifier = Modifier) = Canvas(modifier.fillMaxWidth().height(9.dp).clip(CircleShape)) {
    drawRect(WheelColors.Track)
    clipRect(right = size.width * fraction.coerceIn(0f, 1f)) { drawRect(Brush.horizontalGradient(colors)) }
}

/** A label with its [icon], a figure with something [beside] it, and what a bar shows of it. */
@Composable
internal fun MeterRow(icon: ImageVector, label: String, value: String, beside: String, fraction: Float?, colors: List<Color>, divider: Boolean) {
    Column(Modifier.fillMaxWidth().bottomDivider(divider).semantics(mergeDescendants = true) {}.padding(vertical = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, Modifier.size(20.dp), WheelColors.Muted)
            Text(label, style = WheelType.Row, color = Color(0xFFC9C9CE), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
            Text(value, Modifier.weight(1f).alignByBaseline(), style = WheelType.Section.copy(fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(beside, Modifier.alignByBaseline(), style = WheelType.Row, maxLines = 1)
        }
        if (fraction != null) GradientBar(fraction, colors, Modifier.padding(top = 8.dp))
    }
}

// Lamps

/** The [lamps] with their names below them, like the switches of the quick panel. Those that are off stay visible. */
@Composable
internal fun OneUiLamps(lamps: List<Pair<TellTale, String>>, modifier: Modifier = Modifier) {
    val labels = remember { TellTaleLabels() }
    Row(modifier.fillMaxWidth(), Arrangement.SpaceAround) {
        lamps.forEachIndexed { index, (lamp, name) ->
            val (ink, spot) = lamp.light?.let(::lampColors) ?: (WheelColors.Muted to WheelColors.Well)
            Column(Modifier.width(76.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                TellTaleKey(lamp, index, labels, Modifier.size(46.dp).background(spot, CircleShape), labelGap = 6.dp, labelAbove = true) {
                    Icon(flatSymbol(lamp.icon), contentDescription = null, Modifier.size(24.dp), ink)
                }
                Text(name, style = WheelType.Lamp, color = if (lamp.light == null) WheelColors.Muted else WheelColors.Ink, maxLines = 1)
            }
        }
    }
}

internal fun lampColors(light: TellTaleLight): Pair<Color, Color> = when (light) {
    TellTaleLight.Red -> ModernColors.RedLamp
    TellTaleLight.Amber -> ModernColors.YellowLamp
    TellTaleLight.Green -> ModernColors.GreenLamp
    // On, so it is as blue as everything else that is on.
    TellTaleLight.Neutral -> ModernColors.GreenLamp
    TellTaleLight.White -> ModernColors.PlainLamp
}

/** On a map, the symbols alone are in the colour of the lamp. */
internal fun mapLampColor(light: TellTaleLight): Color = when (light) {
    TellTaleLight.Red -> WheelColors.RedInk
    TellTaleLight.Amber -> OneUiColors.Amber
    TellTaleLight.Green, TellTaleLight.Neutral -> OneUiColors.LightBlue
    TellTaleLight.White -> WheelColors.Ink
}

// Maps

private val SidePanelWidth = 340.dp

/** The distance of the keys on a map from the side of the screen, clear of a sheet at the side. */
@Composable
internal fun keysBesideSheet(): Dp = if (isLandscape()) SidePanelWidth + 26.dp else 16.dp

/** A map on the whole screen, with a [sheet] that floats over its lower end, or over its right side when held sideways. [corner] is at the top left. */
@Composable
internal fun MapWithSheet(corner: @Composable () -> Unit, map: @Composable (Modifier) -> Unit, sheet: @Composable ColumnScope.() -> Unit) {
    var sheetHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val isBeside = isLandscape()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + if (isBeside) 0.dp else 60.dp
    val space = MapSpace(
        free = if (isBeside) PaddingValues(top = top, end = SidePanelWidth + 80.dp) else PaddingValues(top = top, bottom = sheetHeight),
        cornerBottom = if (isBeside) 24.dp else sheetHeight,
    )
    Box(Modifier.fillMaxSize().background(WheelColors.Tile)) {
        // The map shows its whole route once, so it has to know its space from the start.
        if (sheetHeight > 0.dp) CompositionLocalProvider(LocalMapSpace provides space) { map(Modifier.matchParentSize()) }
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).padding(start = 14.dp, top = 8.dp)) {
            CompositionLocalProvider(LocalKeysOnPicture provides true, content = corner)
        }
        Column(
            Modifier
                .align(if (isBeside) Alignment.CenterEnd else Alignment.BottomCenter)
                .onSizeChanged { sheetHeight = with(density) { it.height.toDp() } }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                .then(if (isBeside) Modifier.width(SidePanelWidth) else Modifier.fillMaxWidth())
                .floating()
                // The map below gets no touches.
                .pointerInput(Unit) {},
        ) { CompositionLocalProvider(LocalWideCards provides false) { sheet() } }
    }
}

/** The face of a sheet over a map, which shows a little through it. */
internal fun Modifier.floating(): Modifier = clip(RoundedCornerShape(26.dp)).background(OneUiColors.Floating.copy(alpha = 0.98f))

/** The ends of a route: a dot in a white ring. */
@Composable
internal fun RouteEnd(color: Color) = Box(Modifier.size(18.dp).background(Color.White, CircleShape).padding(3.dp).background(color, CircleShape))

/** The [lines] of a route on a small tile. */
internal fun DrawScope.drawRouteLines(lines: List<List<Offset>>, width: Float, place: (Offset) -> Offset) = lines.forEach { line ->
    val path = Path()
    line.forEachIndexed { index, point -> place(point).let { if (index == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
    drawPath(path, OneUiColors.Teal, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The slider of the replay, with a round handle. */
internal fun DrawScope.drawRoundSlider(inset: Float, span: Float, fraction: Float) {
    val y = size.height / 2f
    val x = inset + span * fraction
    val width = 5.dp.toPx()
    drawLine(ModernColors.TonalTrack, Offset(inset + width / 2, y), Offset(inset + span - width / 2, y), width, StrokeCap.Round)
    drawLine(OneUiColors.Blue, Offset(inset + width / 2, y), Offset(x.coerceAtLeast(inset + width / 2), y), width, StrokeCap.Round)
    drawCircle(Color.White, 8.dp.toPx(), Offset(x.coerceIn(inset + 5.dp.toPx(), inset + span - 5.dp.toPx()), y))
}
