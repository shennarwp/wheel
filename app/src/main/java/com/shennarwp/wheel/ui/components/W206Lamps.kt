package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.WheelIcons

private val PanelShape = RoundedCornerShape(10.dp)
private val PanelSky = Brush.verticalGradient(0f to Color(0xFF0A1124), 0.55f to Color(0xFF03060D), 1f to Color(0xFF0B1730))

/** The lamps of the W206 design on one panel. Those that are off can't be seen. */
@Composable
internal fun W206LampPanel(tellTales: List<TellTale>, labels: TellTaleLabels, modifier: Modifier) {
    Row(modifier.fillMaxWidth().height(54.dp).background(PanelSky, PanelShape).border(1.dp, Color(0xFF46587A), PanelShape)) {
        tellTales.forEachIndexed { index, tellTale ->
            W206Lamp(tellTale, index, labels, Modifier.weight(1f).fillMaxHeight(), labelGap = (-3).dp)
        }
    }
}

/** A flat bright symbol, as on a screen. Nothing shows while it is off. */
@Composable
internal fun W206Lamp(
    tellTale: TellTale,
    index: Int,
    labels: TellTaleLabels,
    modifier: Modifier,
    size: Dp = 28.dp,
    labelGap: Dp = 2.dp,
    labelAbove: Boolean = false,
) {
    val color = when (tellTale.light ?: return Spacer(modifier)) {
        TellTaleLight.Red -> Color(0xFFFF2036)
        TellTaleLight.Amber -> Color(0xFFFFCB2E)
        TellTaleLight.Green -> Color(0xFF2FD84A)
        TellTaleLight.Neutral, TellTaleLight.White -> Color(0xFFF1EFEA)
    }
    TellTaleKey(tellTale, index, labels, modifier, labelGap, labelAbove) {
        Icon(flatSymbol(tellTale.icon), contentDescription = null, Modifier.size(size), color)
    }
}

/** The bolder and mostly filled symbol for [icon], for the lamps of the W206 and modern designs. */
internal fun flatSymbol(icon: ImageVector) = FlatSymbols[icon] ?: icon

private val FlatSymbols = mapOf(
    WheelIcons.RecordLamp to symbol(
        line = "M12 2.700a9.300 9.300 0 1 0 0 18.600 9.300 9.300 0 0 0 0-18.600z",
        filled = "M12 6.400a5.600 5.600 0 1 0 0 11.200 5.600 5.600 0 0 0 0-11.200z",
    ),
    WheelIcons.Gps to symbol(
        line = "M12 6.400a5.600 5.600 0 1 0 0 11.200 5.600 5.600 0 0 0 0-11.200zM12 2.600v3.800M12 17.600v3.800M2.600 12h3.800M17.600 12h3.800",
        filled = "M12 10.300a1.700 1.700 0 1 0 0 3.400 1.700 1.700 0 0 0 0-3.400z",
    ),
    WheelIcons.Key to symbol(
        filled = "M7 6.600a5.400 5.400 0 1 0 5.100 7.200h3.100v2.900h2.500v-2.900h1.600v3.900h2.900v-7.500H12.100A5.400 5.400 0 0 0 7 6.600z" +
            "m-.700 3.300a2.100 2.100 0 1 1 0 4.200 2.100 2.100 0 0 1 0-4.200z",
    ),
    WheelIcons.Navigation to symbol(line = "M12 3l7.500 18L12 17 4.500 21z", width = 1.4f, filled = "M12 3l7.500 18L12 17 4.500 21z"),
    WheelIcons.LowBeamLamp to symbol(
        line = "M13.300 5.300C18.700 5.300 22.400 8.300 22.400 12s-3.700 6.700-9.100 6.700c-1.300-4.100-1.300-9.300 0-13.400z" +
            "M1.900 7.300L9.200 6M1.900 11.100L8.700 9.900M1.900 14.900L8.700 13.900M1.900 18.700L9.200 17.800",
        width = 1.9f,
    ),
    WheelIcons.Bell to symbol(
        line = "M6.200 16.500V11a5.800 5.800 0 0 1 11.600 0v5.500zM3.800 17h16.400M10.300 20.600h3.400",
        filled = "M6.200 16.500V11a5.800 5.800 0 0 1 11.600 0v5.500z",
    ),
    WheelIcons.Place to symbol(
        filled = "M12 2.200a7.800 7.800 0 0 0-7.800 7.800c0 3.700 2.600 6.700 7.800 12 5.200-5.300 7.800-8.300 7.800-12A7.800 7.800 0 0 0 12 2.200z" +
            "M11 6h2v3.700l2.300 1.400-1 1.700L11 10.900z",
    ),
    WheelIcons.Battery to symbol(
        filled = "M6 4.500h4V7h4V4.500h4V7h3v12.500H3V7h3zM5.800 12v2h4.200v-2zM15 10.900V12h-1.100v2H15v1.100h2V14h1.100v-2H17v-1.100z",
    ),
)

private fun symbol(line: String? = null, width: Float = 2.1f, filled: String? = null): ImageVector {
    val black = SolidColor(Color.Black)
    val builder = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    if (line != null) {
        builder.addPath(
            addPathNodes(line),
            stroke = black,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    if (filled != null) builder.addPath(addPathNodes(filled), PathFillType.EvenOdd, fill = black)
    return builder.build()
}
