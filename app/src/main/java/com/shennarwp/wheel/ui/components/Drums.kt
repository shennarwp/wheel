package com.shennarwp.wheel.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Cell sizes of the odometer drums used across the app. */
enum class DrumSize(val cellWidth: Dp, val cellHeight: Dp, val textSize: Float) {
    Small(17.dp, 25.dp, 18f),
    Medium(22.dp, 34.dp, 24f),
    Large(28.dp, 42.dp, 30f),
    Huge(56.dp, 74.dp, 54f),
}

/** Kilometres with one decimal; the white drum shows the tenths. The W204 shows them on a small display. */
@Composable
fun DistanceDrums(meters: Double, digits: Int, size: DrumSize, modifier: Modifier = Modifier) {
    val tenths = (meters / 100.0).roundToLong().coerceAtLeast(0L)
    val description = String.format(Locale.ROOT, "%.1f km", tenths / 10.0)
    if (ClusterStyle.isW204) {
        Readout(description, if (size == DrumSize.Small) 18f else 24f, description, modifier)
        return
    }
    if (ClusterStyle.isW220) {
        MatrixReadout(description, if (size == DrumSize.Small) 20f else 24f, modifier.padding(2.dp))
        return
    }
    if (ClusterStyle.isW206) {
        WideFigure(description, if (size == DrumSize.Small) 17f else 24f, modifier)
        return
    }
    if (ClusterStyle.isModern) {
        val style = if (size == DrumSize.Small) WheelType.BodyBold else WheelType.Figure.copy(fontSize = 24.sp, lineHeight = 30.sp)
        Text(description, modifier, style = style, maxLines = 1)
        return
    }
    Drums(
        text = tenths.toString().padStart(digits, '0'),
        lastIsTenths = true,
        size = size,
        description = description,
        modifier = modifier,
    )
}

@Composable
fun CountDrums(count: Long, size: DrumSize, description: String, modifier: Modifier = Modifier, digits: Int = 1) {
    Drums(count.coerceAtLeast(0L).toString().padStart(digits, '0'), false, size, description, modifier)
}

@Composable
private fun Drums(text: String, lastIsTenths: Boolean, size: DrumSize, description: String, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val rim = drumRim(size.cellHeight.value)
    val width = size.cellWidth * text.length + 1.5.dp * (text.length - 1) + (rim * 2).dp
    Canvas(
        modifier
            .size(width, size.cellHeight + (rim * 2).dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        // Shrinks the drums where the full width does not fit.
        val instrument = InstrumentScope(this, measurer, this.size.width / width.value, Lettering.Gauge)
        instrument.drums(text, lastIsTenths, rim, rim, size.cellWidth.value, size.cellHeight.value, size.textSize)
    }
}

/** Width of the wall around the drums, which sit below the panel. */
private fun drumRim(cellHeight: Float) = (cellHeight * 0.09f).coerceAtMost(5f)

/** Odometer drums behind a window cut into the panel. [left] and [top] are the corner of the first drum. */
internal fun InstrumentScope.drums(
    text: String,
    lastIsTenths: Boolean,
    left: Float,
    top: Float,
    cellWidth: Float = DrumSize.Small.cellWidth.value,
    cellHeight: Float = DrumSize.Small.cellHeight.value,
    textSize: Float = DrumSize.Small.textSize,
) {
    val rim = drumRim(cellHeight)
    val width = text.length * (cellWidth + 1.5f) - 1.5f
    val window = Offset((left - rim) * unit, (top - rim) * unit)
    val windowSize = Size((width + 2 * rim) * unit, (cellHeight + 2 * rim) * unit)
    val corner = CornerRadius(rim * 0.9f * unit)
    // The wall is in shade at the top and catches the light at the bottom, like the wall around the dials.
    draw.drawRoundRect(
        Brush.verticalGradient(
            0f to Color(0xFF020303),
            0.6f to Color(0xFF141718),
            1f to Color(0xFF565C5F),
            startY = window.y,
            endY = window.y + windowSize.height,
        ),
        window,
        windowSize,
        corner,
    )
    val opening = Offset(left * unit, top * unit)
    val openingSize = Size(width * unit, cellHeight * unit)
    draw.drawRect(Color.Black, opening, openingSize)

    text.forEachIndexed { index, digit ->
        val x = left + index * (cellWidth + 1.5f)
        val light = lastIsTenths && index == text.lastIndex
        val topLeft = Offset(x * unit, top * unit)
        val cell = Size(cellWidth * unit, cellHeight * unit)
        val middle = if (light) WheelColors.Ink else Color(0xFF1D2022)
        val edge = if (light) Color(0xFF8E8D88) else Color(0xFF060707)
        // Lighter in the middle, where the drum bulges towards you.
        draw.drawRect(
            Brush.verticalGradient(
                0f to edge,
                0.35f to middle,
                0.7f to middle,
                1f to edge,
                startY = topLeft.y,
                endY = topLeft.y + cell.height,
            ),
            topLeft,
            cell,
        )
        label(
            text = digit.toString(),
            x = x + cellWidth / 2f,
            baseline = top + cellHeight / 2f + textSize * digitCentre,
            size = textSize,
            bold = true,
            color = if (light) WheelColors.Background else WheelColors.Ink,
        )
    }

    // The shadow of the upper edge falls across the digits.
    draw.drawRect(
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.85f),
            0.4f to Color.Black.copy(alpha = 0.35f),
            1f to Color.Transparent,
            startY = opening.y,
            endY = opening.y + openingSize.height * 0.42f,
        ),
        opening,
        Size(openingSize.width, openingSize.height * 0.42f),
    )
}

/**
 * A knurled thumbwheel that rolls to its value. Drag it, or tap its upper or lower part, to move one step. [previous] and [next] are
 * the neighbouring values, null at either end of the range. In the W204 design it is a rotary knob [knobSize] wide,
 * whose mark stands at [position] between 0 and 1. It is turned at its rim, with [knobSteps] steps from one end of its
 * scale to the other, and its left and right halves can be tapped.
 * The W206 and modern designs have arrows instead: up for the next value and down for the previous one.
 * The W220 design has them side by side: the right half raises the value and the left half lowers it.
 * On a shared panel, the W212 has the switches of its air conditioning.
 */
@Composable
fun Thumbwheel(
    description: String,
    previous: String?,
    current: String,
    next: String?,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 80.dp,
    height: Dp = 92.dp,
    textSize: Float = 24f,
    sideTextSize: Float = 16f,
    position: Float = 0f,
    knobSize: Dp = 82.dp,
    knobSteps: Int = 10,
) {
    val w204 = ClusterStyle.isW204
    val w220 = ClusterStyle.isW220
    val besideEachOther = w204 || w220
    val hasArrows = ClusterStyle.isW206 || ClusterStyle.isModern
    val isFramed = !LocalSharedWheelPanel.current
    val isClimate = ClusterStyle.isW212 && !isFramed
    val measurer: TextMeasurer = rememberTextMeasurer()
    val haptics = LocalHapticFeedback.current
    val currentPrevious by rememberUpdatedState(previous)
    val currentNext by rememberUpdatedState(next)
    val currentOnStep by rememberUpdatedState(onStep)

    val scope = rememberCoroutineScope()
    val lights = rememberArrowLights()
    val mark by animateFloatAsState(position, if (ClusterStyle.isSimple) snap() else tween(120), label = "knob")
    val roll = remember { WheelRoll(scope, previous, current, next) }
    SideEffect { roll.show(previous, current, next) }

    fun canStep(direction: Int) = (if (direction > 0) currentNext else currentPrevious) != null

    fun step(direction: Int) {
        if (!canStep(direction)) return
        lights.flash(direction)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        currentOnStep(direction)
    }

    Canvas(
        modifier
            .then(if (w204) Modifier.size(knobSize) else Modifier.size(width, height))
            .pointerInput(w204, knobSteps) {
                if (w204) {
                    detectTurns(KNOB_SWEEP / knobSteps.coerceAtLeast(1), ::canStep, ::step)
                    return@pointerInput
                }
                val stepPx = 26.dp.toPx()
                var travelled = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        travelled = 0f
                        roll.isHeld = true
                    },
                    onDragEnd = roll::letGo,
                    onDragCancel = roll::letGo,
                ) { change, amount ->
                    change.consume()
                    travelled += amount
                    roll.drag(amount / stepPx)
                    while (travelled <= -stepPx) {
                        travelled += stepPx
                        step(1)
                    }
                    while (travelled >= stepPx) {
                        travelled -= stepPx
                        step(-1)
                    }
                }
            }
            .pointerInput(besideEachOther, hasArrows, isClimate) {
                fun directionAt(touch: Offset): Int {
                    val before = when {
                        besideEachOther -> touch.x < size.width / 2f
                        isClimate -> isClimateDown(touch.y / 1.dp.toPx())
                        hasArrows -> touch.y > size.height / 2f
                        else -> touch.y < size.height / 2f
                    }
                    return if (before) -1 else 1
                }
                detectTapGestures(
                    onPress = { touch -> directionAt(touch).let { if (canStep(it)) lights.follow(this, it) } },
                    onTap = { step(directionAt(it)) },
                )
            }
            .clearAndSetSemantics {
                contentDescription = description
                stateDescription = current
                role = Role.ValuePicker
                onClick(label = "Next value") {
                    step(1)
                    true
                }
                customActions = listOf(
                    CustomAccessibilityAction("Next value") {
                        step(1)
                        true
                    },
                    CustomAccessibilityAction("Previous value") {
                        step(-1)
                        true
                    },
                )
            },
    ) {
        if (w204) {
            // The space can be wider than the knob, which stays round in its middle.
            val side = size.minDimension / 1.dp.toPx()
            inset((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f) {
                InstrumentScope(this, measurer, 1.dp.toPx()).rotaryKnob(side, current, side * 0.25f, mark)
            }
            return@Canvas
        }
        if (w220) {
            InstrumentScope(this, measurer, 1.dp.toPx()).arrowKeys(
                size.width / 1.dp.toPx(),
                size.height / 1.dp.toPx(),
                current,
                textSize * 1.15f,
                canRaise = next != null,
                canLower = previous != null,
                isFramed,
                lights,
            )
            return@Canvas
        }
        if (isClimate) {
            InstrumentScope(this, measurer, 1.dp.toPx()).climateSwitch(size.width / 1.dp.toPx(), current, textSize, canRaise = next != null, canLower = previous != null, lights)
            return@Canvas
        }
        if (hasArrows) {
            InstrumentScope(this, measurer, 1.dp.toPx()).arrowStepper(
                size.width / 1.dp.toPx(),
                size.height / 1.dp.toPx(),
                current,
                textSize,
                canRaise = next != null,
                canLower = previous != null,
                isFramed,
                lights,
            )
            return@Canvas
        }
        InstrumentScope(this, measurer, 1.dp.toPx())
            .thumbwheel(size.width / 1.dp.toPx(), height.value, roll, textSize, sideTextSize)
    }
}

/**
 * Calls [onStep] for every [degreesPerStep] that a finger turns the round knob in the middle, so that its mark keeps up
 * with the finger. Only its rim can be taken hold of. Elsewhere, the page scrolls.
 */
private suspend fun PointerInputScope.detectTurns(degreesPerStep: Float, canStep: (Int) -> Boolean, onStep: (Int) -> Unit) = awaitEachGesture {
    val radius = minOf(size.width, size.height) / 2f
    fun arm(at: Offset) = at - Offset(size.width / 2f, size.height / 2f)
    fun degrees(at: Offset) = Math.toDegrees(atan2(arm(at).y, arm(at).x).toDouble()).toFloat()

    // The taps on the halves of the knob see the finger first.
    val down = awaitFirstDown(requireUnconsumed = false)
    if (arm(down.position).getDistance() !in radius * 0.4f..radius * 1.1f) return@awaitEachGesture
    var last = degrees(down.position)
    var turned = 0f
    fun turn(change: PointerInputChange) {
        change.consume()
        // Close to the middle, a small movement would be a large turn.
        if (arm(change.position).getDistance() < radius * 0.2f) return
        val now = degrees(change.position)
        turned += (now - last + 540f) % 360f - 180f
        last = now
        for (direction in listOf(1, -1)) {
            while (turned * direction >= degreesPerStep && canStep(direction)) {
                turned -= direction * degreesPerStep
                onStep(direction)
            }
            // At the end of the range, turning back works at once.
            if (!canStep(direction)) turned = if (direction > 0) turned.coerceAtMost(0f) else turned.coerceAtLeast(0f)
        }
    }
    val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> turn(change) } ?: return@awaitEachGesture
    drag(start.id, ::turn)
}

/**
 * How a W201 thumbwheel stands. It follows the finger and then rolls on until a value lies in the window.
 * The values may arrive later than the step to them, so the wheel only turns its numbers on when they do.
 */
private class WheelRoll(private val scope: CoroutineScope, previous: String?, current: String, next: String?) {
    /** How far the values stand below their places, counted in values. */
    var offset by mutableFloatStateOf(0f)
        private set

    /** The values from two before the current one to two after it. The outer ones only show while they roll away. */
    var values by mutableStateOf(listOf(null, previous, current, next, null))
        private set
    var isHeld = false
    private var rolling: Job? = null

    fun show(previous: String?, current: String, next: String?) {
        val (_, before, now, after) = values
        if (current == now) {
            if (previous != before || next != after) values = listOf(null, previous, current, next, null)
            return
        }
        val direction = if (current == after) 1 else if (current == before) -1 else 0
        values = listOf(before.takeIf { direction > 0 }, previous, current, next, after.takeIf { direction < 0 })
        offset = if (direction == 0 || ClusterStyle.isSimple) 0f else (offset + direction).coerceIn(-1.5f, 1.5f)
        if (!isHeld) settle()
    }

    /** The wheel only gives a little at the ends of its range. */
    fun drag(steps: Float) {
        if (ClusterStyle.isSimple) return
        rolling?.cancel()
        offset = (offset + steps).coerceIn(if (values[3] == null) -0.2f else -1.5f, if (values[1] == null) 0.2f else 1.5f)
    }

    fun letGo() {
        isHeld = false
        settle()
    }

    private fun settle() {
        rolling?.cancel()
        if (offset != 0f) rolling = scope.launch { animate(offset, 0f, animationSpec = tween(240)) { value, _ -> offset = value } }
    }
}

private fun InstrumentScope.thumbwheel(
    width: Float,
    height: Float,
    roll: WheelRoll,
    textSize: Float,
    sideTextSize: Float,
) {
    val frame = CornerRadius(12f * unit)
    val frameSize = Size((width - 1f) * unit, (height - 1f) * unit)
    val frameOffset = Offset(0.5f * unit, 0.5f * unit)
    draw.drawRoundRect(WheelColors.Well, frameOffset, frameSize, frame)
    draw.drawRoundRect(WheelColors.WellBorder, frameOffset, frameSize, frame, style = Stroke(1f * unit))

    val faceTop = Offset(5f * unit, 5f * unit)
    val faceSize = Size((width - 10f) * unit, (height - 10f) * unit)
    val faceRadius = CornerRadius(6f * unit)
    draw.drawRoundRect(Color(0xFF1F2325), faceTop, faceSize, faceRadius)

    val radius = (height - 10f) / 2f
    val middle = height / 2f
    val ridges = (height / 4.6f).toInt()
    val windowHeight = textSize * 1.45f
    val edge = 5f + ((height - windowHeight) / 2f - 5f) / 2f
    val spacing = middle - edge
    // The ridges move with the values, and stand as before once the next value lies in the window.
    val turned = roll.offset * (spacing * ridges / (PI * radius)).roundToInt()
    val shift = turned - floor(turned)
    draw.clipRect(faceTop.x, faceTop.y, faceTop.x + faceSize.width, faceTop.y + faceSize.height) {
        for (index in 0 until ridges) {
            val y = (middle - cos(PI * (index + shift) / ridges).toFloat() * radius) * unit
            for (x in listOf(5f, width - 13f)) {
                drawLine(Color(0xFF5A6063), Offset(x * unit, y), Offset((x + 8f) * unit, y), 1.6f * unit)
            }
        }
    }

    val window = Rect(Offset(14f * unit, (middle - windowHeight / 2f) * unit), Size((width - 28f) * unit, windowHeight * unit))
    draw.drawRect(WheelColors.Ink, window.topLeft, window.size)
    // Values grow on their way into the window, and are dark in it.
    fun values(color: Color) = roll.values.forEachIndexed { index, value ->
        val place = index - 2 + roll.offset
        if (value == null || abs(place) > 1.6f) return@forEachIndexed
        val fitted = fitTextSize(value, textSize, width - 32f)
        val size = fitted + (sideTextSize - fitted) * abs(place).coerceAtMost(1f)
        val y = middle + spacing * place
        draw.scale(size / fitted, pivot = Offset(width / 2f * unit, y * unit)) {
            label(value, width / 2f, y + fitted * 0.36f, fitted, bold = abs(place) < 0.5f, color = color)
        }
    }
    draw.clipRect(window.left, window.top, window.right, window.bottom) { values(WheelColors.Background) }
    draw.drawRoundRect(
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.85f),
            0.32f to Color.Transparent,
            0.68f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.85f),
            startY = faceTop.y,
            endY = faceTop.y + faceSize.height,
        ),
        faceTop,
        faceSize,
        faceRadius,
    )
    draw.clipRect(faceTop.x, faceTop.y, faceTop.x + faceSize.width, faceTop.y + faceSize.height) {
        clipRect(0f, window.top, size.width, window.bottom, ClipOp.Difference) { values(WheelColors.WheelInk) }
    }
}
