package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors

/** The speedometer of the recording page as a small round dial that stands on a map. */
@Composable
internal fun MapSpeedometer(speedKmh: Double, tripMeters: Double, modifier: Modifier = Modifier) {
    when (ClusterStyle.design) {
        ClusterDesign.W201 -> CompactSpeedometer(speedKmh, modifier)
        ClusterDesign.W204 -> W204CompactSpeedometer(speedKmh, tripMeters, modifier)
        ClusterDesign.W206 -> W206CompactSpeedometer(speedKmh, modifier)
        ClusterDesign.W220 -> W220RoundSpeedometer(speedKmh, modifier)
        ClusterDesign.W212 -> W212CompactSpeedometer(speedKmh, modifier)
        ClusterDesign.R50 -> R50CompactSpeedometer(speedKmh, modifier)
        // The open dial has no face of its own.
        ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> ModernCompactSpeedometer(
            speedKmh,
            null,
            modifier.background(WheelColors.Background, CircleShape).border(1.dp, WheelColors.PanelBorder, CircleShape).padding(8.dp),
        )
    }
}
