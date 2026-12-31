package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

/** What a whole list comes to, as labels and values. */
@Composable
internal fun EntryTotals(figures: List<Pair<String, String>>) {
    if (ClusterStyle.isModern) {
        TonalStrip(*figures.toTypedArray(), modifier = Modifier.padding(top = 6.dp))
        return
    }
    val face = if (LocalOnScreen.current) {
        Modifier.background(ScreenColors.Row).padding(horizontal = 12.dp, vertical = 6.dp)
    } else {
        Modifier.padding(top = 4.dp, bottom = 8.dp)
    }
    Row(Modifier.fillMaxWidth().then(face), Arrangement.spacedBy(12.dp)) {
        figures.forEach { (label, value) -> LabeledFigure(label, value, Modifier.weight(1f)) }
    }
}

/** Ends a list that can take in a file from Spritmonitor. The list of the W220 is on a screen, so there it comes after that. */
@Composable
internal fun ImportRow(onClick: () -> Unit) {
    if (LocalIsViewer.current) return
    Group(Modifier.padding(top = if (ClusterStyle.isModern) 8.dp else 0.dp)) {
        LinkRow("Import from Spritmonitor", "Adds what is new in a CSV file", onClick, divider = false, icon = WheelIcons.Download)
    }
}

private val EntryCard = RoundedCornerShape(18.dp)

/** A row of a [MonthList] with small [lines] and [below] under its title, and [figure] on the right. With [onlyEdits], it opens for editing, which a viewer cannot do. */
@Composable
internal fun EntryRow(
    title: String,
    lines: List<String>,
    onClick: () -> Unit,
    modifier: Modifier,
    divider: Boolean,
    titleLines: Int = 1,
    onlyEdits: Boolean = true,
    below: @Composable () -> Unit = {},
    figure: @Composable () -> Unit,
) {
    val openable = if (onlyEdits && LocalIsViewer.current) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    val face = when {
        ClusterStyle.sharesCards -> {
            val inset = if (ClusterStyle.isR50) 16.dp else if (ClusterStyle.isW212) 12.dp else 24.dp
            modifier.background(WheelColors.Panel).bottomDivider(divider, start = inset, end = inset).then(openable).padding(horizontal = inset)
        }
        ClusterStyle.isModern -> modifier.card(EntryCard).then(openable).padding(horizontal = 14.dp)
        ClusterStyle.isW220 ->
            modifier.background(ScreenColors.Row).bottomDivider(divider).then(openable).padding(horizontal = 12.dp)
        else -> modifier.then(rowBackground()).bottomDivider(divider).then(openable)
    }
    Row(face.fillMaxWidth().heightIn(min = 82.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = WheelType.BodyBold.onSurface(), maxLines = titleLines, overflow = TextOverflow.Ellipsis)
            lines.forEach { EntryLine(it) }
            below()
        }
        figure()
    }
}

/** A small line of an [EntryRow]. */
@Composable
internal fun EntryLine(text: String, color: Color? = null, maxLines: Int = 1) {
    if (text.isEmpty()) return
    Text(
        text,
        style = WheelType.Caption.onSurface(),
        color = color ?: if (LocalOnScreen.current) ScreenColors.Muted else WheelColors.Muted,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
