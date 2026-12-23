package com.shennarwp.wheel.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.R

/** Colours of the instrument clusters. All designs are dark only, like the dashboards they are modelled on. */
object WheelColors {
    val Background by ByDesign(Color(0xFF0C0D0E), Color(0xFF1C1E20), Color(0xFF040A17))
    val Panel by ByDesign(Color(0xFF131516), Color(0xFF202326), Color(0xFF0A1328))
    val PanelBorder by ByDesign(Color(0xFF34383A), Color(0xFF3A3E41), Color(0xFF2C3850))
    val Tile by ByDesign(Color(0xFF17191B), Color(0xFF0A0B0C), Color(0xFF06112A))
    val Well by ByDesign(Color(0xFF030404), Color(0xFF050506), Color(0xFF03060C))
    val WellBorder by ByDesign(Color(0xFF6A6F72), Color(0xFF5A5F63), Color(0xFF4A566A))
    val Strip by ByDesign(Color(0xFF050606), Color(0xFF070809), Color(0xFF03060C))
    val Divider by ByDesign(Color(0xFF2A2D2F), Color(0xFF35383B), Color(0xFF2A3B57))
    val Lamp by ByDesign(Color(0xFF191B1D), Color.Transparent, Color.Transparent)
    val Track by ByDesign(Color(0xFF1B1E20), Color(0xFF2C3033), Color(0xFF1B2C4A))
    val Hub = Color(0xFF2B2E30)
    val HubBorder = Color(0xFF3E4244)

    val Ink by ByDesign(Color(0xFFF4F3EE), Color(0xFFF2F2EE), Color(0xFFFFFFFF))
    val Muted by ByDesign(Color(0xFFA9ADAC), Color(0xFFA7AAAC), Color(0xFFAAB8CC))
    val WheelInk = Color(0xFFC9CDCC)

    val Accent by ByDesign(Color(0xFFFF9F1C), Color(0xFFFF8A1E), Color(0xFF4C9DFF))
    val WarningDim by ByDesign(Color(0xFF2A1E0B), Color.Transparent, Color.Transparent)
    /** Something is missing or needs attention. */
    val Warning by ByDesign(Color(0xFFFF9F1C), Color(0xFFFF8A1E), Color(0xFFFFB340))

    /** Routes on maps, and lines in charts. */
    val Route by ByDesign(Color(0xFFFF9F1C), Color(0xFFFF8A1E), Color(0xFF8CC2FF))
    val OnAccent by ByDesign(Color(0xFF171003), Color(0xFF171003), Color.White)
    val Green by ByDesign(Color(0xFF7FD08A), Color(0xFF6FD08A), Color(0xFF4BE05A))
    val GreenDim by ByDesign(Color(0xFF10231A), Color.Transparent, Color.Transparent)
    val Red by ByDesign(Color(0xFFFF6B52), Color(0xFFFF5A4A), Color(0xFFFF6079))
    val RedDim by ByDesign(Color(0xFF2B100B), Color.Transparent, Color.Transparent)
    val RedInk by ByDesign(Color(0xFFFF7A63), Color(0xFFFF5A4A), Color(0xFFFF6079))
    val RedZone = Color(0xFFE5482F)
    val Yellow by ByDesign(Color(0xFFF2C62E), Color(0xFFFF8A1E), Color(0xFFFF3355))
}

val Arimo = FontFamily(
    Font(R.font.arimo_regular, FontWeight.Normal),
    Font(R.font.arimo_bold, FontWeight.Bold),
)

/** Lettering of the dials and odometer drums, after old Mercedes instrument clusters. It has a single weight. */
val GaugeFont = FontFamily(Font(R.font.accidental_presidency))

private val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_semibold, FontWeight.Bold),
)

/** Lettering of the W204 dials. */
val DialFont = FontFamily(Font(R.font.barlow_semi_condensed_medium_italic))
val DialUnitFont = FontFamily(Font(R.font.barlow_semi_condensed_medium))

/** Lettering of the W204 display. */
val DisplayFont = FontFamily(Font(R.font.dotgothic16))

private val Saira = FontFamily(
    Font(R.font.saira_regular, FontWeight.Normal),
    Font(R.font.saira_medium, FontWeight.Medium),
    Font(R.font.saira_semibold, FontWeight.Bold),
)

/** The wide slanted figures of the W206. */
val FigureFont = FontFamily(Font(R.font.saira_expanded_medium_italic))

val TextFont by ByDesign(Arimo, Barlow, Saira)

object WheelType {
    private val styles by ByDesign(WheelTextStyles(Arimo), WheelTextStyles(Barlow), WheelTextStyles(Saira, FontWeight.Medium))

    val PageTitle get() = styles.pageTitle
    val TripTitle get() = styles.tripTitle
    val ScreenTitle get() = styles.screenTitle
    val Figure get() = styles.figure
    val Section get() = styles.section
    val Body get() = styles.body
    val BodyBold get() = styles.bodyBold
    val Row get() = styles.row
    val RowBold get() = styles.rowBold
    val Caption get() = styles.caption
    val Lamp get() = styles.lamp
}

private class WheelTextStyles(private val family: FontFamily, titleWeight: FontWeight = FontWeight.Bold) {
    private fun style(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = family,
        fontSize = size,
        lineHeight = line,
        fontWeight = weight,
        fontFeatureSettings = "tnum",
    )

    val pageTitle = style(28.sp, 48.sp, titleWeight).copy(letterSpacing = (-0.3).sp)
    val tripTitle = style(26.sp, 32.sp, titleWeight)
    val screenTitle = style(24.sp, 32.sp, titleWeight)
    val figure = style(22.sp, 28.sp, titleWeight)
    val section = style(16.sp, 24.sp, FontWeight.Bold)
    val body = style(16.sp, 22.sp)
    val bodyBold = style(16.sp, 22.sp, FontWeight.Bold)
    val row = style(15.sp, 20.sp)
    val rowBold = style(15.sp, 20.sp, FontWeight.Bold)
    val caption = style(14.sp, 20.sp)
    val lamp = style(13.sp, 16.sp)
}

private fun clusterColorScheme() = darkColorScheme(
    primary = WheelColors.Accent,
    onPrimary = WheelColors.OnAccent,
    secondary = WheelColors.Accent,
    onSecondary = WheelColors.OnAccent,
    background = WheelColors.Background,
    onBackground = WheelColors.Ink,
    surface = WheelColors.Panel,
    onSurface = WheelColors.Ink,
    onSurfaceVariant = WheelColors.Muted,
    outline = WheelColors.WellBorder,
    outlineVariant = WheelColors.Divider,
    error = WheelColors.RedInk,
)

private fun clusterTypography() = Typography(
    bodyLarge = WheelType.Body,
    bodyMedium = WheelType.Row,
    bodySmall = WheelType.Caption,
)

@Composable
fun WheelTheme(content: @Composable () -> Unit) {
    val design = ClusterStyle.design
    MaterialTheme(remember(design) { clusterColorScheme() }, typography = remember(design) { clusterTypography() }) {
        CompositionLocalProvider(LocalContentColor provides WheelColors.Ink) {
            ProvideTextStyle(WheelType.Body, content)
        }
    }
}
