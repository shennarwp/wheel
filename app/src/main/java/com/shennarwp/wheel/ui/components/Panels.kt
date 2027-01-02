package com.shennarwp.wheel.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.theme.ByDesign
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.SystemBarIcons
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

/** True when the window is wider than tall. Pages then split into two columns about as wide as an upright phone. */
@Composable
@ReadOnlyComposable
fun isLandscape(): Boolean = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

/** True on a tablet, held either way. */
@Composable
@ReadOnlyComposable
fun isLargeScreen(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600

@Composable
@ReadOnlyComposable
internal fun isSidewaysPhone(): Boolean = isLandscape() && !isLargeScreen()

/** Whether the two columns of a sideways page are narrower than an upright page. */
@Composable
internal fun hasNarrowColumns(): Boolean = isLandscape() && LocalConfiguration.current.screenWidthDp < 740

/** The panel behind every page: one colour, grey fading down in the W204 design, or the night sky of the W206. */
@Composable
fun Modifier.pageBackground(): Modifier = when (ClusterStyle.design) {
    ClusterDesign.W201 -> background(WheelColors.Background)
    ClusterDesign.W204 -> drawBehind { drawRect(W204Panel) }
    ClusterDesign.W206 -> nightBackground()
    ClusterDesign.W220 -> drawBehind { drawRect(W220Panel) }
    ClusterDesign.W212 -> drawBehind { drawW212Panel() }
    ClusterDesign.R50 -> drawBehind { drawR50Panel() }
    ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> background(WheelColors.Background)
}

internal val W220Panel = Brush.verticalGradient(
    0f to Color(0xFF2A2B2C),
    0.4f to Color(0xFF1E1F20),
    1f to Color(0xFF161718),
)

internal val W204Panel = Brush.verticalGradient(
    0f to Color(0xFF26282B),
    0.45f to Color(0xFF1C1E20),
    1f to Color(0xFF17191B),
)

/** Stretches a bar over the page [margin] to both edges of the screen, as in the W204 design held upright. */
@Composable
fun Modifier.edgeToEdge(margin: Dp = 20.dp): Modifier =
    if (!ClusterStyle.isW204 || isLandscape()) this else overMargins(margin)

/** Makes the content wider than the space it is given by [margin] on both sides. */
internal fun Modifier.overMargins(margin: Dp = 20.dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val bar = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, bar.height) { bar.place(-extra, 0) }
}

/** Moves content up by [distance], over what is above it, and gives that space to what follows. */
internal fun Modifier.raised(distance: Dp) = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    val shift = distance.roundToPx()
    layout(content.width, (content.height - shift).coerceAtLeast(0)) { content.place(0, -shift) }
}

/**
 * Standard page: a fixed header, content and an optional footer that stays above the system bars.
 * [second] continues the content below it, or in landscape in its own column on the right.
 * Both columns scroll together, or each by itself with [scrollsApart], for columns of very different length. The content scrolls unless [scrolls] is false, in which case it has to fit the space it is given.
 * A [hero] is a picture at the very top of an upright page that scrolls along. The header floats over it, and gets a
 * background once [coversHero] is true.
 * With [holdsContent], the content of a sideways page stays in place and gets the full height, and only [second] scrolls.
 * On a tablet held sideways, and above content that stays, the header spans both columns, so that they start at the same height.
 */
@Composable
fun WheelPage(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    scrolls: Boolean = true,
    hero: (@Composable () -> Unit)? = null,
    coversHero: Boolean = false,
    holdsContent: Boolean = false,
    scrollsApart: Boolean = false,
    second: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val twoColumns = second != null && isLandscape()
    val spansColumns = twoColumns && (isLargeScreen() || holdsContent)
    val contentScroll = rememberScrollState()
    val columns = rememberColumnScroll(scrollState)
    val shownHero = hero.takeIf { !isLandscape() }
    // A footer stays above a floating bar. Without one, the page scrolls behind it.
    val floatingBar = LocalFloatingBar.current
    val endsAbove = footer != null || !scrolls
    val covered = if (endsAbove) 0.dp else floatingBar

    fun Modifier.scrolling(column: Int = 0) = when {
        !scrolls -> this
        twoColumns && holdsContent -> if (column == 0) padding(bottom = 8.dp + covered) else verticalScroll(scrollState).padding(bottom = 20.dp + covered)
        twoColumns && scrollsApart -> verticalScroll(if (column == 0) contentScroll else scrollState).padding(bottom = 20.dp + covered)
        twoColumns -> scrollsWith(columns, column).padding(bottom = 20.dp + covered)
        else -> verticalScroll(scrollState).padding(bottom = 20.dp + covered)
    }
    // The horizon behind a W206 dial reaches up under the header.
    val topHeader = @Composable { Box(Modifier.zIndex(if (ClusterStyle.isW206) 1f else 0f).padding(top = 8.dp)) { header() } }
    val body = @Composable { bodyModifier: Modifier ->
        Row(bodyModifier, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (shownHero != null) {
                    Box(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxSize().scrolling()) {
                            Box(Modifier.overMargins()) { shownHero() }
                            content()
                            second?.invoke(this)
                        }
                        Box(
                            Modifier
                                .overMargins()
                                .then(if (coversHero) Modifier.pageBackground() else Modifier)
                                .statusBarsPadding()
                                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
                        ) { header() }
                    }
                } else {
                    if (!spansColumns) topHeader()
                    Column(Modifier.weight(1f).fillMaxWidth().scrolling()) {
                        content()
                        if (second != null && !twoColumns) second()
                    }
                }
                if (footer != null) {
                    val console = if (ClusterStyle.isW220 && !isLandscape()) {
                        Modifier.overMargins().padding(top = 11.dp).woodConsole(below = navigationBarHeight()).padding(horizontal = 20.dp, vertical = 6.dp)
                    } else {
                        Modifier
                    }
                    Box(console.padding(top = 8.dp, bottom = 12.dp)) { footer() }
                }
            }
            if (second != null && twoColumns) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().scrolling(column = 1).padding(top = if (spansColumns) 0.dp else 8.dp),
                    content = second,
                )
            }
        }
    }
    Column(
        modifier
            .fillMaxSize()
            .pageBackground()
            .then(if (shownHero == null) Modifier.statusBarsPadding() else Modifier)
            .navigationBarsPadding()
            .then(if (endsAbove) Modifier.padding(bottom = floatingBar).consumeWindowInsets(PaddingValues(bottom = floatingBar)) else Modifier)
            .imePadding()
            .padding(horizontal = 20.dp),
    ) {
        if (spansColumns) topHeader()
        body(Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
fun PageTitle(title: String, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = WheelType.PageTitle, modifier = Modifier.padding(start = if (ClusterStyle.isOneUi) 4.dp else 0.dp).semantics { heading() })
        action?.invoke()
    }
}

@Composable
fun BackKey(onBack: () -> Unit) {
    if (ClusterStyle.isModern && !ClusterStyle.hasRaisedKeys) {
        // Without a face, the arrow lines up with the text below it.
        val onPicture = LocalKeysOnPicture.current
        val face = if (!onPicture) Color.Transparent else if (ClusterStyle.isOneUi) OneUiColors.Floating else WheelColors.Panel
        ModernIconKey(if (ClusterStyle.isOneUi) WheelIcons.ChevronBack else WheelIcons.Back, "Back", onBack, Modifier.offset(x = if (onPicture) 0.dp else (-12).dp), face, WheelColors.Ink)
        return
    }
    IconKeyTray { IconKey(WheelIcons.Back, "Back", onBack, width = 48.dp) }
}

@Composable
fun BackHeader(title: String, onBack: () -> Unit, style: TextStyle = WheelType.ScreenTitle, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern && !ClusterStyle.hasRaisedKeys) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackKey(onBack)
        Text(
            title,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing?.invoke()
    }
}

/** A [SectionTitle] on the page itself, above what belongs to it. */
@Composable
internal fun PageSection(text: String, modifier: Modifier = Modifier) = SectionTitle(text, modifier.pageInset())

/** What stands on the page itself starts where the text on the cards of the One UI design does. */
internal fun Modifier.pageInset(): Modifier = if (ClusterStyle.isOneUi) padding(start = 4.dp) else this

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = WheelType.Section, modifier = modifier.semantics { heading() })
}

/** Sections that belong together below a common [title]. Without any of them the title is not shown either. */
@Composable
internal fun Category(title: String, content: @Composable ColumnScope.() -> Unit) = Layout({
    val margin = if (ClusterStyle.isOneUi) 4.dp else 0.dp
    Text(title, Modifier.padding(start = margin, top = 30.dp).semantics { heading() }, style = WheelType.PageTitle.copy(fontSize = if (ClusterStyle.isOneUi) 20.sp else if (ClusterStyle.isR50) 32.sp else 23.sp, lineHeight = if (ClusterStyle.isR50) 37.sp else 29.sp))
    Column(content = content)
}) { (heading, sections), constraints ->
    val below = sections.measure(constraints)
    val above = if (below.height > 0) heading.measure(constraints.copy(minWidth = 0, minHeight = 0)) else null
    layout(constraints.maxWidth, (above?.height ?: 0) + below.height) {
        above?.place(0, 0)
        below.place(0, above?.height ?: 0)
    }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = mutedInk()) {
    Text(text, style = WheelType.Caption.onSurface(), color = color, modifier = modifier)
}

@Composable
internal fun Modifier.bottomDivider(show: Boolean, start: Dp = 0.dp, end: Dp = 0.dp): Modifier {
    if (!show) return this
    val onScreen = LocalOnScreen.current
    return drawBehind {
        val y = size.height - 0.5.dp.toPx()
        drawLine(dividerBrush(onScreen), Offset(start.toPx(), y), Offset(size.width - end.toPx(), y), 1.dp.toPx())
    }
}

/** Where the line below a row with a symbol starts. */
private val rowInset get() = if (ClusterStyle.isOneUi) 52.dp else 0.dp

/** The colour of the lines between rows. In the W206 design they fade out towards both ends. */
internal fun DrawScope.dividerBrush(onScreen: Boolean = false): Brush = when {
    ClusterStyle.isW206 -> dividerBrush(size.width)
    onScreen -> SolidColor(ScreenColors.Divider)
    else -> SolidColor(WheelColors.Divider)
}

/** A line between rows. */
@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    val onScreen = LocalOnScreen.current
    Box(modifier.fillMaxWidth().height(1.dp).drawBehind { drawRect(dividerBrush(onScreen)) })
}

@Composable
fun ValueRow(label: String, value: String, divider: Boolean = true, marker: Color? = null, wrapsLabel: Boolean = false, onClick: (() -> Unit)? = null) =
    ValueRow(label, divider, marker, wrapsLabel, onClick) {
        Text(value, style = WheelType.RowBold.onSurface(), textAlign = TextAlign.End, modifier = if (wrapsLabel) Modifier else Modifier.weight(1f))
    }

/** A label with a [value] of any kind on the right. With [wrapsLabel] the value gets its room first, for names that can be long. */
@Composable
fun ValueRow(label: String, divider: Boolean = true, marker: Color? = null, wrapsLabel: Boolean = false, onClick: (() -> Unit)? = null, value: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .bottomDivider(divider)
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern) 7.dp else if (marker != null) 8.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (marker != null) {
            if (ClusterStyle.isModern) {
                Box(Modifier.size(10.dp).background(marker, CircleShape))
            } else {
                Box(Modifier.size(14.dp, 4.dp).background(marker, RoundedCornerShape(1.dp)))
            }
        }
        Box(if (wrapsLabel) Modifier.weight(1f) else Modifier) {
            if (onClick == null) {
                Text(label, style = WheelType.Row.onSurface(), color = mutedInk())
            } else {
                LinkLabel { Text(label, style = WheelType.Row.onSurface(), color = mutedInk()) }
            }
        }
        value()
    }
}

/** A label with an arrow, for a figure that opens something. */
@Composable
internal fun LinkLabel(label: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        label()
        Icon(WheelIcons.Chevron, contentDescription = null, Modifier.size(15.dp), WheelColors.Accent)
    }
}

@Composable
private fun RowScope.TitleAndSubtitle(title: String, subtitle: String, boldTitle: Boolean = false) {
    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
        Text(
            title,
            style = when {
                boldTitle -> WheelType.BodyBold.copy(fontWeight = FontWeight.Bold)
                ClusterStyle.isOneUi -> WheelType.Body
                ClusterStyle.isW206 -> WheelType.Body.copy(fontWeight = FontWeight.Medium)
                ClusterStyle.isModern || ClusterStyle.isW220 -> WheelType.BodyBold
                else -> WheelType.Body
            },
        )
        Caption(subtitle)
    }
}

/** A row that opens something. Only the modern designs show the [icon]. */
@Composable
fun LinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    divider: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    boldTitle: Boolean = false,
    endIcon: ImageVector = WheelIcons.Chevron,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .bottomDivider(divider, if (icon == null) 0.dp else rowInset)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isOneUi) 16.dp else if (ClusterStyle.isModern) 12.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && ClusterStyle.isModern) IconSquare(icon)
        TitleAndSubtitle(title, subtitle, boldTitle)
        Icon(endIcon, contentDescription = null, tint = WheelColors.Muted, modifier = Modifier.size(20.dp))
    }
}

/** A row with a rocker key on the right that stays in while on. */
@Composable
fun SwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    divider: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .bottomDivider(divider, rowInset)
            .toggleable(checked, interaction, LocalIndication.current, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isOneUi) 16.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ClusterStyle.isModern) {
            IconSquare(icon)
            TitleAndSubtitle(title, subtitle)
            when {
                ClusterStyle.isW212 -> SilverSwitch(checked, rememberPress(interaction))
                ClusterStyle.isR50 -> ToggleSwitch(checked)
                else -> ModernSwitch(checked)
            }
            return@Row
        }
        if (ClusterStyle.isW220) {
            TitleAndSubtitle(title, subtitle)
            Text(if (checked) "On" else "Off", color = if (checked) WheelColors.Accent else WheelColors.Muted)
            LampSwitch(icon, checked, rememberPress(interaction))
            return@Row
        }
        val w206 = ClusterStyle.isW206
        if (w206) Icon(icon, contentDescription = null, Modifier.size(24.dp), if (checked) WheelColors.Accent else WheelColors.WheelInk)
        TitleAndSubtitle(title, subtitle)
        Text(
            if (checked) "On" else "Off",
            style = WheelType.RowBold,
            color = if (!checked) WheelColors.Muted else if (w206) WheelColors.Ink else WheelColors.Accent,
        )
        if (w206) {
            PillSwitch(checked)
            return@Row
        }
        if (ClusterStyle.isW204) {
            Column(
                modifier = Modifier.chromeBar().size(62.dp, 44.dp).keyFace(KeyTone.Neutral, checked).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                KeyLamp(checked)
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            }
            return@Row
        }
        Box(Modifier.well(RoundedCornerShape(11.dp)).padding(3.dp)) {
            Column(
                modifier = Modifier
                    .size(46.dp, 42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .keyFace(KeyTone.Neutral, checked)
                    .padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                KeyLamp(checked)
            }
        }
    }
}

private val FieldShape by ByDesign(RoundedCornerShape(10.dp), RoundedCornerShape(4.dp), RoundedCornerShape(12.dp), FrameKeyShape, RoundedCornerShape(14.dp), w212 = RoundedCornerShape(9.dp))

@Composable
fun WheelTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    showsLabel: Boolean = true,
) {
    Column(modifier) {
        if (showsLabel) {
            Caption(label)
            Spacer(Modifier.height(6.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = WheelType.Body.copy(color = WheelColors.Ink),
            cursorBrush = SolidColor(WheelColors.Accent),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { field ->
                Box(
                    modifier = Modifier
                        .heightIn(min = if (ClusterStyle.isW220) 46.dp else 50.dp)
                        .well(FieldShape)
                        .padding(horizontal = 14.dp, vertical = if (ClusterStyle.isW220) 11.dp else 13.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = WheelColors.Placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
            },
        )
    }
}

/** The top edge of sheets in the modern designs. */
internal val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WheelSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = if (ClusterStyle.isModern) SheetShape else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        // The One UI sheet floats, with some space around it.
        containerColor = if (ClusterStyle.isOneUi) Color.Transparent else if (ClusterStyle.isModern) WheelColors.Background else WheelColors.Panel,
        contentColor = WheelColors.Ink,
        scrimColor = Color.Black.copy(alpha = if (ClusterStyle.isLight) 0.45f else 0.72f),
        dragHandle = null,
    ) {
        Column(
            modifier = (if (ClusterStyle.isOneUi) Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp).clip(CardShape).background(OneUiColors.Floating) else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
        ) {
            Text(title, style = WheelType.ScreenTitle, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(16.dp))
            CompositionLocalProvider(LocalWideCards provides false) { content() }
        }
    }
}

/**
 * A [WheelSheet], which on a tablet is a panel below the keys at the top right instead, close to the key that opened it.
 * If the keys are those of a list at the left, [start] is where that begins.
 */
@Composable
fun WheelPopup(title: String, onDismiss: () -> Unit, start: Dp? = null, content: @Composable ColumnScope.() -> Unit) {
    if (!isLargeScreen()) {
        WheelSheet(title, onDismiss, content)
        return
    }
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 28.dp else 18.dp)
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.let {
            SystemBarIcons(it.window)
            SideEffect { it.window.setDimAmount(if (ClusterStyle.isLight) 0.45f else 0.72f) }
        }
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }.safeDrawingPadding()) {
            Column(
                Modifier
                    .align(if (start == null) Alignment.TopEnd else Alignment.TopStart)
                    .padding(start = start ?: 20.dp, end = 20.dp, top = 72.dp, bottom = 20.dp)
                    .widthIn(max = 420.dp)
                    .clip(shape)
                    .background(if (ClusterStyle.isOneUi) OneUiColors.Floating else if (ClusterStyle.isModern) WheelColors.Background else WheelColors.Panel)
                    .border(1.dp, if (ClusterStyle.isModern) WheelColors.PanelBorder else WheelColors.WellBorder, shape)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides WheelColors.Ink, LocalWideCards provides false) {
                    Text(title, style = WheelType.ScreenTitle, modifier = Modifier.semantics { heading() })
                    Spacer(Modifier.height(16.dp))
                    content()
                }
            }
        }
    }
}

/** A page over the current one, with nothing left of the page below. */
@Composable
fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) =
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.let { SystemBarIcons(it.window) }
        content()
    }

/** Confirmation for something that cannot be undone. */
@Composable
fun DeleteDialog(title: String, text: String, keepLabel: String, onDelete: () -> Unit, onDismiss: () -> Unit) =
    ConfirmDialog(title, text, keepLabel, "Delete", WheelIcons.Trash, KeyTone.Danger, onDelete, onDismiss)

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    cancelLabel: String,
    confirmLabel: String,
    icon: ImageVector,
    tone: KeyTone,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 28.dp else 18.dp)
    val border = if (ClusterStyle.isModern) WheelColors.PanelBorder else WheelColors.WellBorder
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(if (ClusterStyle.isOneUi) OneUiColors.Floating else WheelColors.Panel)
                .border(1.dp, border, shape)
                .padding(20.dp),
        ) {
            Text(title, style = WheelType.Figure, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(8.dp))
            Text(text, color = WheelColors.Muted)
            Spacer(Modifier.height(22.dp))
            KeyTray(Modifier.fillMaxWidth()) {
                LabelKey(cancelLabel, onDismiss, Modifier.weight(1f))
                LabelKey(confirmLabel, onConfirm, Modifier.weight(1f), icon, tone)
            }
        }
    }
}

/** Says what just happened, with a key to take it back. */
@Composable
internal fun NoticeBar(text: String, action: String, icon: ImageVector, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 28.dp else 18.dp)
    val border = if (ClusterStyle.isModern) WheelColors.PanelBorder else WheelColors.WellBorder
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (ClusterStyle.isOneUi) WheelColors.Well else WheelColors.Panel)
            .border(1.dp, border, shape)
            .padding(start = 18.dp, end = 10.dp)
            .padding(vertical = if (isLandscape()) 2.dp else 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = WheelType.BodyBold)
        SmallKey(action, onAction, icon = icon)
    }
}

@Composable
fun CancelAndSaveKeys(
    saveLabel: String,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    enabled: Boolean = true,
    height: Dp = 56.dp,
) {
    KeyTray(Modifier.fillMaxWidth()) {
        LabelKey("Cancel", onCancel, Modifier.weight(1f), height = height)
        LabelKey(
            saveLabel,
            onSave,
            Modifier.weight(1.7f),
            tone = KeyTone.Primary,
            height = height,
            textStyle = WheelType.BodyBold.copy(fontSize = 17.sp),
            enabled = enabled,
        )
    }
}

@Composable
fun LabeledFigure(label: String, value: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val clickable = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Column(modifier.then(clickable).semantics(mergeDescendants = true) {}) {
        if (onClick == null) Caption(label) else LinkLabel { Caption(label) }
        val style = if (LocalOnScreen.current) WheelType.Figure.onSurface().copy(fontSize = 18.sp, lineHeight = 24.sp) else WheelType.Figure
        Text(value, style = style, maxLines = 1)
    }
}
