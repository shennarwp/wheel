package com.shennarwp.wheel.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.data.ParkedCar
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.ScreenColors
import com.shennarwp.wheel.ui.components.bottomDivider
import com.shennarwp.wheel.ui.components.card
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.screenDivider
import com.shennarwp.wheel.ui.formatAgo
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlinx.coroutines.delay

/** Where the last trip ended. In the W220 design it is the last line of the screen with the trips. */
@Composable
internal fun ParkedCarRow(car: ParkedCar, onWalk: () -> Unit, modifier: Modifier = Modifier) {
    val now by produceState(System.currentTimeMillis(), car) {
        while (true) {
            value = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val face = when {
        ClusterStyle.isModern -> modifier.fillMaxWidth().heightIn(min = 48.dp).card()
        ClusterStyle.isW220 -> modifier.fillMaxWidth().heightIn(min = 44.dp).screenDivider()
        else -> modifier.fillMaxWidth().heightIn(min = 48.dp).bottomDivider(true)
    }
    val padding = if (ClusterStyle.isModern || ClusterStyle.isW220) PaddingValues(horizontal = 12.dp) else PaddingValues()
    Row(
        face.clickable(onClickLabel = "Walk there in Google Maps", role = Role.Button, onClick = onWalk).padding(padding),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        val accent = if (ClusterStyle.isW220) ScreenColors.Blue else WheelColors.Accent
        Icon(WheelIcons.Pin, contentDescription = null, Modifier.size(22.dp), accent)
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(car.place ?: "Where I parked", style = WheelType.RowBold.onSurface(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Caption("Parked ${formatAgo(car.sinceUtcMs, now)}")
        }
        Icon(WheelIcons.Navigation, contentDescription = null, Modifier.size(20.dp), accent)
    }
}

/** Shows the way on foot to [point] in Google Maps, or in the browser on a phone without it. */
internal fun walkTo(context: Context, point: GeoPoint) {
    val uri = "https://www.google.com/maps/dir/?api=1&destination=${point.lat},${point.lng}&travelmode=walking".toUri()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can show the way", Toast.LENGTH_LONG).show()
    }
}
