package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons

/** A parking sign with an arrow, which opens where the car is. */
@Composable
internal fun ParkingKey(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Where the car is parked" }
            .padding(start = 8.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(32.dp)) { drawParkingSign(size.width) }
        Icon(WheelIcons.Chevron, contentDescription = null, Modifier.size(20.dp), WheelColors.Muted)
    }
}

/** The parking sign as a pin, whose tip is at the bottom in the middle. */
@Composable
internal fun ParkingPin() {
    Canvas(Modifier.size(38.dp, 47.dp)) {
        val middle = size.width / 2f
        fun tip(halfWidth: Float, end: Float) = Path().apply {
            moveTo(middle - halfWidth, size.width - 2.dp.toPx())
            lineTo(middle + halfWidth, size.width - 2.dp.toPx())
            lineTo(middle, end)
            close()
        }
        drawPath(tip(9.dp.toPx(), size.height), Color.White)
        // A white rim keeps the sign apart from every map.
        drawRoundRect(Color.White, size = Size(size.width, size.width), cornerRadius = CornerRadius(8.dp.toPx()))
        val rim = 1.5.dp.toPx()
        translate(rim, rim) { drawParkingSign(size.width - 2 * rim, isPin = true) }
        drawPath(tip(6.5.dp.toPx(), size.height - 2.5.dp.toPx()), SignBlue)
    }
}

/** The letter, in a square of 24. */
private val Letter = PathParser()
    .parsePathString("M7.500 4.500h5.700a4.700 4.700 0 0 1 0 9.400h-2.600v5.600h-3.100zM10.600 7.200v4h2.400a2 2 0 0 0 0-4z")
    .toPath()
    .apply { fillType = PathFillType.EvenOdd }

private val SignBlue = Color(0xFF1262C4)

/** A square sign with sides of [side]. It is enamelled metal in the clusters, and flat in the modern designs or as a pin. */
internal fun DrawScope.drawParkingSign(side: Float, isPin: Boolean = false) {
    val flat = ClusterStyle.isModern || isPin
    val square = Size(side, side)
    val corner = CornerRadius(side * 0.18f)
    if (!flat) {
        // The shadow falls down, as it does below the keys.
        val layers = if (ClusterStyle.isSimple) 1 else 3
        repeat(layers) { drawRoundRect(Color.Black.copy(alpha = 0.55f / layers), Offset(0f, (it + 1) * 1.dp.toPx()), square, corner) }
    }
    val face = if (flat) SolidColor(SignBlue) else Brush.verticalGradient(0f to Color(0xFF2F86EA), 0.5f to SignBlue, 1f to Color(0xFF0B4590), endY = side)
    drawRoundRect(face, size = square, cornerRadius = corner)
    if (!isPin) {
        val inset = side * 0.07f
        val line = side * 0.045f
        drawRoundRect(
            Color.White,
            Offset(inset, inset),
            Size(side - 2 * inset, side - 2 * inset),
            CornerRadius(corner.x - inset),
            style = Stroke(line),
        )
    }
    scale(side / 24f, Offset.Zero) { drawPath(Letter, Color.White) }
}
