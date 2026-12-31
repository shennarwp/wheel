package com.shennarwp.wheel.ui.theme

import android.view.Window
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.shennarwp.wheel.R

/** Colours of the designs. The instrument clusters are dark only, like the dashboards they are modelled on. */
object WheelColors {
    val Background by ByDesign(Color(0xFF0C0D0E), Color(0xFF1C1E20), Color(0xFF040A17), Color(0xFF1E1F20), Color(0xFFFFFBF5), Color(0xFF0B0D0E), Color(0xFF000000), r50 = Color(0xFF151617), w212 = Color(0xFF101214))
    val Panel by ByDesign(Color(0xFF131516), Color(0xFF202326), Color(0xFF0A1328), Color(0xFF1C1D1E), Color(0xFFFFFEFB), Color(0xFF16191A), Color(0xFF171717), r50 = Color(0xFF1B1D1E), w212 = Color(0xFF060708))
    val PanelBorder by ByDesign(Color(0xFF34383A), Color(0xFF3A3E41), Color(0xFF2C3850), Color(0xFF414345), Color(0xFFE3E7EF), Color(0xFF2B3031), Color(0xFF171717), r50 = Color(0xFF3A3D40), w212 = Color(0xFF3A3F43))
    val Tile by ByDesign(Color(0xFF17191B), Color(0xFF0A0B0C), Color(0xFF06112A), Color(0xFF2C3030), Color(0xFFF2EFE7), Color(0xFF23292A), Color(0xFF15191D), r50 = Color(0xFF232527), w212 = Color(0xFF0D0F11))
    val Well by ByDesign(Color(0xFF030404), Color(0xFF050506), Color(0xFF03060C), Color(0xFF080808), Color(0xFFEDF1F8), Color(0xFF1F2425), Color(0xFF262628), r50 = Color(0xFF0B0C0D), w212 = Color(0xFF030304))
    val WellBorder by ByDesign(Color(0xFF6A6F72), Color(0xFF5A5F63), Color(0xFF4A566A), Color(0xFF56585A), Color(0xFFB4BFD3), Color(0xFF4A5355), Color(0xFF48484A), r50 = Color(0xFF55585B), w212 = Color(0xFF5B6064))
    val Divider by ByDesign(Color(0xFF2A2D2F), Color(0xFF35383B), Color(0xFF2A3B57), Color(0xFF343536), Color(0xFFE3E7EF), Color(0xFF2B3031), Color(0xFF303032), r50 = Color(0xFF2C2E30), w212 = Color(0xFF26292C))
    val Track by ByDesign(Color(0xFF1B1E20), Color(0xFF2C3033), Color(0xFF1B2C4A), Color(0xFF3A3C3E), Color(0xFFDCE5F2), Color(0xFF2C3233), Color(0xFF303032), r50 = Color(0xFF303234), w212 = Color(0xFF2A2F33))
    val Hub = Color(0xFF2B2E30)
    val HubBorder = Color(0xFF3E4244)

    val Ink by ByDesign(Color(0xFFF4F3EE), Color(0xFFF2F2EE), Color(0xFFFFFFFF), Color(0xFFFBF0D9), Color(0xFF0B1530), Color(0xFFF2F2EA), Color(0xFFFAFAFA), r50 = Color(0xFFF1F1EE), w212 = Color(0xFFFFFFFF))
    val Muted by ByDesign(Color(0xFFA9ADAC), Color(0xFFA7AAAC), Color(0xFFAAB8CC), Color(0xFFB3AFA8), Color(0xFF55607A), Color(0xFFAEB4B1), Color(0xFF98989D), r50 = Color(0xFFA9ACAE), w212 = Color(0xFFAAB1B4))
    val WheelInk by ByDesign(Color(0xFFC9CDCC), Color(0xFFC9CDCC), Color(0xFFC9CDCC), Color(0xFFDDD6C8), Color(0xFF55607A), Color(0xFFAEB4B1), Color(0xFF98989D), r50 = Color(0xFFD9DBDD), w212 = Color(0xFFD5DADD))
    val Placeholder by ByDesign(Color(0xFF7D8280), Color(0xFF7D8280), Color(0xFF7D8280), Color(0xFF85817A), Color(0xFF6A748C), Color(0xFF8D9491), Color(0xFF8A8A8F), r50 = Color(0xFF85898C), w212 = Color(0xFF868C90))

    val Accent by ByDesign(Color(0xFFFF9F1C), Color(0xFFFF8A1E), Color(0xFF4C9DFF), Color(0xFFFF9417), Color(0xFF0B57F5), Color(0xFF96CF86), Color(0xFF4AA8FF), r50 = Color(0xFFFF8A35), w212 = Color(0xFFFF5243))
    /** Something is missing or needs attention. */
    val Warning by ByDesign(Color(0xFFFF9F1C), Color(0xFFFF8A1E), Color(0xFFFFB340), Color(0xFFFFAE4A), Color(0xFF8A4B00), Color(0xFFFFC266), Color(0xFFFF9F2E), r50 = Color(0xFFFFB21A), w212 = Color(0xFFFFB020))

    /** Routes on maps, and lines in charts. */
    val Route by ByDesign(Color(0xFFFF9F1C), Color(0xFFFF8A1E), Color(0xFF8CC2FF), Color(0xFFEA4A3C), Color(0xFF0B57F5), Color(0xFF96CF86), Color(0xFF387AFF), r50 = Color(0xFFFF8A35), w212 = Color(0xFFFF4A3A))
    /** Roads on a map that were driven for the first time, next to those in [Route]. */
    val NewRoute by ByDesign(Color(0xFF6CCBFF), Color(0xFF6CCBFF), Color(0xFFFFB340), Color(0xFF7FD0EE), Color(0xFFD9480F), Color(0xFFFFC266), Color(0xFFFFBF2E), r50 = Color(0xFF7FD0EE), w212 = Color(0xFF6CCBFF))
    val OnAccent by ByDesign(Color(0xFF171003), Color(0xFF171003), Color.White, Color(0xFF171003), Color.White, r50 = Color(0xFF1A0B02), w212 = Color(0xFFFFFFFF))
    val Green by ByDesign(Color(0xFF7FD08A), Color(0xFF6FD08A), Color(0xFF4BE05A), Color(0xFF5FD16F), Color(0xFF146C2E), Color(0xFF96CF86), Color(0xFF45D060), r50 = Color(0xFF6FD08A), w212 = Color(0xFF3FE070))
    val GreenDim by ByDesign(Color(0xFF10231A), Color.Transparent, Color.Transparent, Color.Transparent, Color(0xFFDDF3E0), Color(0xFF1F2E22), Color(0xFF12301A), r50 = Color(0xFF16281C), w212 = Color(0xFF0F2A18))
    val Red by ByDesign(Color(0xFFFF6B52), Color(0xFFFF5A4A), Color(0xFFFF6079), Color(0xFFFF4136), Color(0xFFC5221F), Color(0xFFFF8A80), Color(0xFFE5443B), r50 = Color(0xFFEE4A3A), w212 = Color(0xFFFF5243))
    val RedInk by ByDesign(Color(0xFFFF7A63), Color(0xFFFF5A4A), Color(0xFFFF6079), Color(0xFFFF7A6E), Color(0xFFC5221F), Color(0xFFFF8A80), Color(0xFFFF6B60), r50 = Color(0xFFFF7A63), w212 = Color(0xFFFF7A6E))
    val RedZone = Color(0xFFE5482F)
    val Yellow by ByDesign(Color(0xFFF2C62E), Color(0xFFFF8A1E), Color(0xFFFF3355), Color(0xFFFF9417), Color(0xFF0B57F5), Color(0xFF96CF86), Color(0xFF4AA8FF), r50 = Color(0xFFFF8A35), w212 = Color(0xFFFF5243))
}

/** Colours that only the modern designs have, with the W212 and the R50 among them. */
internal object ModernColors {
    private fun byPalette(lightBlue: Long, darkGreen: Long, oneUi: Long, r50: Long, w212: Long) =
        Color(lightBlue).let { ByDesign(it, it, it, it, it, Color(darkGreen), Color(oneUi), Color(r50), Color(w212)) }

    /** Behind white text: the main keys and the selected part of a selector. */
    val Filled by byPalette(0xFF0B57F5, 0xFF50744B, 0xFF387AFF, 0xFFF3701A, 0xFFD9281C)
    val Tonal by byPalette(0xFFDFEAFE, 0xFF26352A, 0xFF303032, 0xFF2B2D30, 0xFF23272A)
    val TonalPanel by byPalette(0xFFDFEAFE, 0xFF1E2223, 0xFF171717, 0xFF1B1D1E, 0xFF0B0C0E)

    /** Tracks and lines on tonal surfaces. */
    val TonalTrack by byPalette(0xFFC5D9FD, 0xFF33483A, 0xFF3A3A3C, 0xFF45484B, 0xFF3A3F43)

    /** The second of two values, beside the accent. */
    val Second by byPalette(0xFF86AFFB, 0xFF64935A, 0xFF1DCFB5, 0xFF4F84AB, 0xFF7FB4D6)
    val Bar by byPalette(0xFF86AFFB, 0xFF4B7343, 0xFF2B5FC2, 0xFF7E8488, 0xFF8E989D)
    val OnDanger by byPalette(0xFFFFFFFF, 0xFF2D0A07, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF)

    /** The symbol of each lamp and the spot behind it. */
    val RedLamp by lamp(0xFFB3141F, 0xFFFFDAD6, 0xFFFFB4AB, 0xFF541B1A, 0xFFFFFFFF, 0xFFE5443B, 0xFF260203, 0xFFFF3A22, 0xFFFF5A48, 0xFF1A0605)
    val YellowLamp by lamp(0xFF664900, 0xFFFFE59A, 0xFFFFD95C, 0xFF4B3B00, 0xFF201200, 0xFFFF9F2E, 0xFF2A1400, 0xFFFFB21A, 0xFFFFB020, 0xFF1A1003)
    val GreenLamp by lamp(0xFF146C2E, 0xFFDDF3E0, 0xFF9BDD8C, 0xFF1F3F25, 0xFFFFFFFF, 0xFF387AFF, 0xFF021A09, 0xFF5FCB74, 0xFF4BE878, 0xFF05170B)
    val PlainLamp by lamp(0xFF0B1530, 0xFFDCE5F2, 0xFFF2F2EA, 0xFF2F3637, 0xFFFAFAFA, 0xFF3A3A3C, 0xFF17181A, 0xFFCDD1D3, 0xFFDDE2E4, 0xFF141618)

    private fun lamp(blueInk: Long, blueSpot: Long, greenInk: Long, greenSpot: Long, oneUiInk: Long, oneUiSpot: Long, r50Ink: Long, r50Spot: Long, w212Ink: Long, w212Spot: Long) =
        (Color(blueInk) to Color(blueSpot)).let { ByDesign(it, it, it, it, it, Color(greenInk) to Color(greenSpot), Color(oneUiInk) to Color(oneUiSpot), Color(r50Ink) to Color(r50Spot), Color(w212Ink) to Color(w212Spot)) }

    private val blueScale = colors(0xFFB4CEFD, 0xFF86AFFB, 0xFF5A90F9, 0xFF3372F7, 0xFF0B57F5)
    private val greenScale = colors(0xFF36532F, 0xFF4B7343, 0xFF64935A, 0xFF7EB470, 0xFFA5DE94)
    private val r50Scale = colors(0xFF7FA6BC, 0xFFE6DCC0, 0xFFFFB21A, 0xFFFF7A22, 0xFFE8301C)
    private val w212Scale = colors(0xFF5A9BD0, 0xFFC9D6DC, 0xFFFFC24A, 0xFFFF7A2A, 0xFFF0281C)
    private val oneUiScale = colors(0xFF387AFF, 0xFF2AA6E8, 0xFF1DCFB5, 0xFF52D860, 0xFFFFBF2E)

    /** From the lowest speed range to the highest. */
    val Speeds by ByDesign(blueScale, blueScale, blueScale, blueScale, blueScale, greenScale, oneUiScale, r50Scale, w212Scale)

    private val blueHeat = colors(0xFFEDF1F8, 0xFFCFE0FE, 0xFFB4CEFD, 0xFF86AFFB, 0xFF5A90F9, 0xFF0B57F5)
    private val greenHeat = colors(0xFF1F2425, 0xFF2A3C2B, 0xFF36532F, 0xFF4B7343, 0xFF64935A, 0xFF96CF86)
    private val r50Heat = colors(0xFF2A2C2E, 0xFF4A2A16, 0xFF7A3E17, 0xFFA95218, 0xFFD96A1E, 0xFFFF9A4A)
    private val w212Heat = colors(0xFF2A2C2E, 0xFF4A1F1B, 0xFF7A2720, 0xFFA92E24, 0xFFDB3829, 0xFFFF6A58)
    private val oneUiHeat = colors(0xFF303032, 0xFF28416F, 0xFF2A519B, 0xFF2F66CC, 0xFF387AFF, 0xFF7DB2FF)

    /** From no trips to the most. */
    val Heat by ByDesign(blueHeat, blueHeat, blueHeat, blueHeat, blueHeat, greenHeat, oneUiHeat, r50Heat, w212Heat)

    private fun colors(vararg values: Long) = values.map { Color(it) }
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

/** Lettering of the W204 and W212 dials. */
val DialFont = FontFamily(Font(R.font.barlow_semi_condensed_medium_italic))
val DialUnitFont = FontFamily(Font(R.font.barlow_semi_condensed_medium))

/** Lettering of the displays in the W204 and the R50. */
val DisplayFont = FontFamily(Font(R.font.dotgothic16))

private val Saira = FontFamily(
    Font(R.font.saira_regular, FontWeight.Normal),
    Font(R.font.saira_medium, FontWeight.Medium),
    Font(R.font.saira_semibold, FontWeight.Bold),
)

/** Lettering of the screens in the W204 and W206, on the home screen. */
@OptIn(ExperimentalTextApi::class)
val ScreenFont = FontFamily(
    Font(R.font.source_sans_3, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(480))),
    Font(R.font.source_sans_3, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(680))),
)

/** The same letters for the pages of the W212. */
@OptIn(ExperimentalTextApi::class)
private val SourceSans = FontFamily(
    listOf(FontWeight.Normal to 430, FontWeight.Medium to 540, FontWeight.Bold to 640).map { (weight, value) ->
        Font(R.font.source_sans_3, weight, variationSettings = FontVariation.Settings(FontVariation.weight(value)))
    },
)

/** The wide slanted figures of the W206. */
val FigureFont = FontFamily(Font(R.font.saira_expanded_medium_italic))

private val Jost = FontFamily(
    Font(R.font.jost_regular, FontWeight.Normal),
    Font(R.font.jost_medium, FontWeight.Medium),
    Font(R.font.jost_semibold, FontWeight.Bold),
)

/** The narrow titles of the R50, and the words on its dials. */
val NarrowFont = FontFamily(Font(R.font.league_gothic))

private val GoogleSans = FontFamily(
    Font(R.font.google_sans_regular, FontWeight.Normal),
    Font(R.font.google_sans_medium, FontWeight.Medium),
    Font(R.font.google_sans_semibold, FontWeight.SemiBold),
    Font(R.font.google_sans_bold, FontWeight.Bold),
)

/** The One UI design has the font of the phone, as the user has set it. */
val TextFont by ByDesign(Arimo, Barlow, Saira, Jost, GoogleSans, oneUi = FontFamily.Default, r50 = Barlow, w212 = SourceSans)

object WheelType {
    private val styles by ByDesign(
        WheelTextStyles(Arimo),
        WheelTextStyles(Barlow),
        WheelTextStyles(Saira, FontWeight.Medium),
        JostTextStyles,
        ModernTextStyles,
        oneUi = OneUiTextStyles,
        r50 = R50TextStyles,
        w212 = W212TextStyles,
    )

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

private open class WheelTextStyles(private val family: FontFamily, titleWeight: FontWeight = FontWeight.Bold) {
    protected fun style(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = family,
        fontSize = size,
        lineHeight = line,
        fontWeight = weight,
        fontFeatureSettings = "tnum",
    )

    open val pageTitle = style(28.sp, 48.sp, titleWeight).copy(letterSpacing = (-0.3).sp)
    open val tripTitle = style(26.sp, 32.sp, titleWeight)
    open val screenTitle = style(24.sp, 32.sp, titleWeight)
    open val figure = style(22.sp, 28.sp, titleWeight)
    open val section = style(16.sp, 24.sp, FontWeight.Bold)
    open val body = style(16.sp, 22.sp)
    open val bodyBold = style(16.sp, 22.sp, FontWeight.Bold)
    open val row = style(15.sp, 20.sp)
    open val rowBold = style(15.sp, 20.sp, FontWeight.Bold)
    open val caption = style(14.sp, 20.sp)
    open val lamp = style(13.sp, 16.sp)
}

/** The W220 sets titles in a medium weight, which is also the bold of its rows. */
private object JostTextStyles : WheelTextStyles(Jost, FontWeight.Medium) {
    override val pageTitle = style(29.sp, 34.sp, FontWeight.Medium)
    override val tripTitle = style(25.sp, 30.sp, FontWeight.Medium)
    override val screenTitle = style(23.sp, 30.sp, FontWeight.Medium)
    override val section = style(18.sp, 26.sp, FontWeight.Medium)
    override val body = style(16.sp, 21.sp)
    override val bodyBold = style(16.sp, 21.sp, FontWeight.Medium)
    override val row = style(16.sp, 21.sp)
    override val rowBold = style(16.sp, 21.sp, FontWeight.Medium)
    override val caption = style(14.sp, 18.sp)
    override val lamp = style(14.sp, 16.sp)
}

private object ModernTextStyles : WheelTextStyles(GoogleSans, FontWeight.SemiBold) {
    override val pageTitle = style(27.sp, 34.sp, FontWeight.SemiBold)
    override val tripTitle = style(24.sp, 30.sp, FontWeight.SemiBold)
    override val screenTitle = style(22.sp, 28.sp, FontWeight.SemiBold)
    override val figure = style(20.sp, 26.sp, FontWeight.Bold)
    override val section = style(18.sp, 24.sp, FontWeight.SemiBold)
    override val bodyBold = style(16.sp, 21.sp, FontWeight.SemiBold)
    override val row = style(16.sp, 21.sp)
    override val rowBold = style(16.sp, 21.sp, FontWeight.SemiBold)
    override val caption = style(14.sp, 18.sp)
}

private object OneUiTextStyles : WheelTextStyles(FontFamily.Default) {
    override val pageTitle = style(22.sp, 30.sp, FontWeight.Bold)
    override val tripTitle = style(22.sp, 28.sp, FontWeight.Bold)
    override val screenTitle = style(20.sp, 26.sp, FontWeight.Bold)
    override val figure = style(22.sp, 28.sp, FontWeight.Bold)
    override val section = style(16.sp, 22.sp, FontWeight.Bold)
    override val bodyBold = style(16.sp, 21.sp, FontWeight.SemiBold)
    override val row = style(15.sp, 20.sp)
    override val rowBold = style(15.sp, 20.sp, FontWeight.SemiBold)
    override val caption = style(13.sp, 18.sp)
    override val lamp = style(12.sp, 15.sp)
}

/** Narrow titles over Barlow, as on the panels of a Mini. */
private object R50TextStyles : WheelTextStyles(Barlow) {
    private fun title(size: TextUnit, line: TextUnit) = TextStyle(fontFamily = NarrowFont, fontSize = size, lineHeight = line, letterSpacing = 0.4.sp)

    override val pageTitle = title(38.sp, 46.sp)
    override val tripTitle = title(31.sp, 35.sp)
    override val screenTitle = title(30.sp, 36.sp)
    override val section = title(24.sp, 29.sp)
    override val row = style(16.sp, 21.sp)
    override val rowBold = style(16.sp, 21.sp, FontWeight.Bold)
    override val caption = style(14.sp, 19.sp)
}

/** A little larger than the others, as the letters are small for their size. */
private object W212TextStyles : WheelTextStyles(SourceSans) {
    override val pageTitle = style(31.sp, 40.sp, FontWeight.Bold)
    override val tripTitle = style(27.sp, 32.sp, FontWeight.Bold)
    override val screenTitle = style(25.sp, 32.sp, FontWeight.Bold)
    override val figure = style(23.sp, 28.sp, FontWeight.Bold)
    override val section = style(18.sp, 23.sp, FontWeight.Bold)
    override val body = style(17.sp, 22.sp)
    override val bodyBold = style(17.sp, 22.sp, FontWeight.Bold)
    override val row = style(16.sp, 21.sp)
    override val rowBold = style(16.sp, 21.sp, FontWeight.Bold)
    override val caption = style(15.sp, 19.sp)
    override val lamp = style(14.sp, 17.sp)
}

private fun clusterColorScheme() = (if (ClusterStyle.isLight) lightColorScheme() else darkColorScheme()).copy(
    primary = WheelColors.Accent,
    surfaceTint = WheelColors.Accent,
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

/** Dark clock and battery symbols over a light page. The windows of dialogs need this as well. */
@Composable
fun SystemBarIcons(window: Window) {
    val view = LocalView.current
    val dark = ClusterStyle.isLight
    SideEffect {
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}
