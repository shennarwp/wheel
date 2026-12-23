package com.shennarwp.wheel.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.R

/** Colours of the instrument cluster. The design is dark only, like the dashboard it is modelled on. */
object WheelColors {
    val Background = Color(0xFF0C0D0E)
    val Panel = Color(0xFF131516)
    val PanelBorder = Color(0xFF34383A)
    val Tile = Color(0xFF17191B)
    val Well = Color(0xFF030404)
    val WellBorder = Color(0xFF6A6F72)
    val Strip = Color(0xFF050606)
    val Divider = Color(0xFF2A2D2F)
    val Lamp = Color(0xFF191B1D)
    val Track = Color(0xFF1B1E20)
    val DrumBorder = Color(0xFF3A3E40)
    val Hub = Color(0xFF2B2E30)
    val HubBorder = Color(0xFF3E4244)

    val Ink = Color(0xFFF4F3EE)
    val Muted = Color(0xFFA9ADAC)
    val WheelInk = Color(0xFFC9CDCC)

    val Amber = Color(0xFFFF9F1C)
    val AmberDim = Color(0xFF2A1E0B)
    val OnAmber = Color(0xFF171003)
    val Green = Color(0xFF7FD08A)
    val GreenDim = Color(0xFF10231A)
    val Red = Color(0xFFFF6B52)
    val RedDim = Color(0xFF2B100B)
    val RedInk = Color(0xFFFF7A63)
    val RedZone = Color(0xFFE5482F)
    val Yellow = Color(0xFFF2C62E)
}

val Arimo = FontFamily(
    Font(R.font.arimo_regular, FontWeight.Normal),
    Font(R.font.arimo_bold, FontWeight.Bold),
)

/** Lettering of the dials and odometer drums, after old Mercedes instrument clusters. It has a single weight. */
val GaugeFont = FontFamily(Font(R.font.accidental_presidency))

object WheelType {
    private fun style(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = Arimo,
        fontSize = size,
        lineHeight = line,
        fontWeight = weight,
        fontFeatureSettings = "tnum",
    )

    val PageTitle = style(28.sp, 48.sp, FontWeight.Bold).copy(letterSpacing = (-0.3).sp)
    val TripTitle = style(26.sp, 32.sp, FontWeight.Bold)
    val ScreenTitle = style(24.sp, 32.sp, FontWeight.Bold)
    val Figure = style(22.sp, 28.sp, FontWeight.Bold)
    val Section = style(16.sp, 24.sp, FontWeight.Bold)
    val Body = style(16.sp, 22.sp)
    val BodyBold = style(16.sp, 22.sp, FontWeight.Bold)
    val Row = style(15.sp, 20.sp)
    val RowBold = style(15.sp, 20.sp, FontWeight.Bold)
    val Caption = style(14.sp, 20.sp)
    val Lamp = style(13.sp, 16.sp)
}

private val ClusterColorScheme = darkColorScheme(
    primary = WheelColors.Amber,
    onPrimary = WheelColors.OnAmber,
    secondary = WheelColors.Amber,
    onSecondary = WheelColors.OnAmber,
    background = WheelColors.Background,
    onBackground = WheelColors.Ink,
    surface = WheelColors.Panel,
    onSurface = WheelColors.Ink,
    onSurfaceVariant = WheelColors.Muted,
    outline = WheelColors.WellBorder,
    outlineVariant = WheelColors.Divider,
    error = WheelColors.RedInk,
)

private val ClusterTypography = Typography(
    bodyLarge = WheelType.Body,
    bodyMedium = WheelType.Row,
    bodySmall = WheelType.Caption,
)

@Composable
fun WheelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ClusterColorScheme, typography = ClusterTypography) {
        CompositionLocalProvider(LocalContentColor provides WheelColors.Ink) {
            ProvideTextStyle(WheelType.Body, content)
        }
    }
}
