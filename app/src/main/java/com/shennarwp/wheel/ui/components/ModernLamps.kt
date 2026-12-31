package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors

/** The lamps of the modern designs: symbols on round tinted spots. Those that are off are left out. [raised] is for lamps on a map. */
@Composable
internal fun ModernLamps(
    tellTales: List<TellTale>,
    arrangement: Arrangement.Horizontal = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    raised: Boolean = false,
) {
    val labels = remember { TellTaleLabels() }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), arrangement) {
        tellTales.forEachIndexed { index, tellTale ->
            val light = tellTale.light ?: return@forEachIndexed
            val (ink, spot) = if (ClusterStyle.isOneUi && raised) mapLampColor(light) to OneUiColors.Floating else if (ClusterStyle.isOneUi) lampColors(light) else when (light) {
                TellTaleLight.Red -> ModernColors.RedLamp
                TellTaleLight.Amber -> ModernColors.YellowLamp
                TellTaleLight.Green -> ModernColors.GreenLamp
                TellTaleLight.Neutral if ClusterStyle.isR50 -> light.ink to light.near
                TellTaleLight.Neutral, TellTaleLight.White -> ModernColors.PlainLamp
            }
            val shape = if (raised) Modifier.shadow(2.dp, CircleShape) else Modifier
            TellTaleKey(tellTale, index, labels, shape.size(44.dp).background(spot, CircleShape), labelGap = 6.dp) {
                Icon(flatSymbol(tellTale.icon), contentDescription = null, Modifier.size(24.dp), ink)
            }
        }
    }
}
