package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons

/** Opens the fuel prices. In the clusters it is the pump of the fuel gauge, with the arrow to the side of the filler cap. It turns amber once the fuel [isLow]. */
@Composable
internal fun FuelKey(onClick: () -> Unit, isLow: Boolean = false) {
    val description = if (isLow) "Fuel prices, the tank is nearly empty" else "Fuel prices"
    if (ClusterStyle.isModern) {
        // The colour for warnings in writing is too brown for a symbol on a light key.
        val lowColor = if (ClusterStyle.isLight) Color(0xFFD96200) else WheelColors.Warning
        IconKeyTray { IconKey(WheelIcons.Fuel, description, onClick, contentColor = if (isLow) lowColor else KeyTone.Neutral.content) }
        return
    }
    val simple = ClusterStyle.isSimple
    Spacer(
        Modifier
            // The tip of the arrow lines up with the page, and the space around it can be tapped too.
            .offset(x = 7.dp)
            .size(52.dp, 48.dp)
            .drawWithCache {
                val symbol = when {
                    ClusterStyle.isW201 -> LitSymbol(PaintedPump, if (isLow) TellTaleLight.Amber.colors else PaintedLamp, simple)
                    ClusterStyle.isW206 -> LitSymbol(PaintedPump, if (isLow) FlatAmberLamp else FlatLamp, simple = true)
                    else -> LitSymbol(OutlinedPump, (if (isLow) TellTaleLight.Amber else TellTaleLight.White).colors, simple)
                }
                onDrawBehind { with(symbol) { draw(size.center, 38.dp.toPx()) } }
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    )
}

/** Paint with a little light behind it, as on the dials of the W201. */
private val PaintedLamp = LampColors(Color(0xFFF4F4F0), Color(0x80FFF5DC), Color(0x14FFF5DC))

/** Without any glow, as on the screens of the W206. */
private val FlatLamp = LampColors(Color(0xFFF1EFEA), Color.Transparent, Color.Transparent)
private val FlatAmberLamp = LampColors(Color(0xFFFFCB2E), Color.Transparent, Color.Transparent)

private const val ARROW = "M24.300 7.900L29.700 12.200 24.300 16.500z"

/** Filled, as printed on a dial. */
private val PaintedPump = pump(
    filled = "M4.200 5.500a2 2 0 0 1 2-2h6.300a2 2 0 0 1 2 2V18.700H4.200zM6.300 5.800v4.700h6.100V5.800zM3 19.300h12.700v1.900H3z",
    line = "M14.500 12.300h.9a1.500 1.500 0 0 1 1.500 1.500V16.300a1.550 1.550 0 0 0 3.100 0V8.600L16.900 5.400",
    width = 1.5f,
)

/** Thin lines, as on a lamp. */
private val OutlinedPump = pump(
    line = "M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M3.500 20h12M7.500 7.500h4v4h-4zM14 12h1.500a1.500 1.500 0 0 1 1.500 1.500V16a1.500 1.500 0 0 0 3 0V8.500L17 5.500",
    width = 1.8f,
)

private fun pump(line: String, width: Float, filled: String = ""): ImageVector {
    val black = SolidColor(Color.Black)
    return ImageVector.Builder(defaultWidth = 30.dp, defaultHeight = 24.dp, viewportWidth = 30f, viewportHeight = 24f)
        .addPath(addPathNodes(line), stroke = black, strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes(filled + ARROW), PathFillType.EvenOdd, fill = black)
        .build()
}
