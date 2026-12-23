package com.shennarwp.wheel.ui.screens

import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.recording.AutomationEvent
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.triggers.AutomationEvents
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.RowDivider
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.formatMoment
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType

/** One thing automatic recording needs. */
internal enum class SetupItem(val title: String, val help: String) {
    Trigger("Something starts a trip", "Link your car or turn on Android Auto."),
    BluetoothOn("Bluetooth is on", "Turn on Bluetooth so your car can connect."),
    Bluetooth("Nearby devices", "Allow nearby devices so Wheel notices your car."),
    Location("Location", "Allow location to record trips."),
    AlwaysOn("Location all the time", "Choose “Allow all the time” so trips can start in the background."),
    Battery("Unrestricted battery", "Otherwise Android may stop a recording."),
    Alerts("Notifications", "Allow them to see and stop a recording."),
}

/** What automatic recording needs with these settings, and whether each is in place. */
internal fun checkSetup(context: Context, triggers: TriggerSettings, missing: List<PermissionLamp>): Map<SetupItem, Boolean> {
    val usesBluetooth = triggers.carBluetoothEnabled && triggers.carBluetoothDeviceIds.isNotEmpty()
    return buildMap {
        put(SetupItem.Trigger, usesBluetooth || triggers.androidAutoEnabled)
        if (usesBluetooth) {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            put(SetupItem.BluetoothOn, adapter?.isEnabled == true)
            put(SetupItem.Bluetooth, PermissionLamp.Bluetooth !in missing)
        }
        put(SetupItem.Location, PermissionLamp.Location !in missing)
        put(SetupItem.AlwaysOn, PermissionLamp.AlwaysOn !in missing)
        put(SetupItem.Battery, PermissionLamp.Battery !in missing)
        put(SetupItem.Alerts, PermissionLamp.Alerts !in missing)
    }
}

internal fun setupSummary(checks: Map<SetupItem, Boolean>): String =
    when (val open = checks.values.count { !it }) {
        0 -> "Everything is ready"
        1 -> "1 thing to fix"
        else -> "$open things to fix"
    }

@Composable
fun SetupCheckScreen(repository: WheelRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val permissions = rememberPermissionRequests()
    val events by AutomationEvents.events.collectAsStateWithLifecycle()
    var triggers by remember { mutableStateOf<TriggerSettings?>(null) }
    var resumes by remember { mutableStateOf(0) }
    LaunchedEffect(repository) { triggers = repository.loadSettings().triggers }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    val current = triggers ?: return
    val checks = remember(current, permissions.missing, resumes) { checkSetup(context, current, permissions.missing) }

    SetupCheckContent(
        checks = checks,
        events = events,
        onFix = { item ->
            when (item) {
                SetupItem.Trigger -> onBack()
                SetupItem.BluetoothOn -> try {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                }
                SetupItem.Bluetooth -> permissions.request(PermissionLamp.Bluetooth)
                SetupItem.Location -> permissions.request(PermissionLamp.Location)
                SetupItem.AlwaysOn -> permissions.request(PermissionLamp.AlwaysOn)
                SetupItem.Battery -> permissions.request(PermissionLamp.Battery)
                SetupItem.Alerts -> permissions.request(PermissionLamp.Alerts)
            }
        },
        onBack = onBack,
    )
}

@Composable
internal fun SetupCheckContent(
    checks: Map<SetupItem, Boolean>,
    events: List<AutomationEvent>,
    onFix: (SetupItem) -> Unit,
    onBack: () -> Unit,
) {
    WheelPage(
        header = { BackHeader("Setup check", onBack) },
        second = {
            SectionTitle("Lately", Modifier.padding(top = 18.dp, bottom = 4.dp))
            if (events.isEmpty()) Caption("Connections, starts and stops appear here.")
            if (events.isNotEmpty()) {
                Group {
                    events.forEachIndexed { index, event ->
                        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 8.dp)) {
                            Text(event.text, style = WheelType.Row, color = if (event.isProblem) WheelColors.RedInk else WheelColors.Ink)
                            Caption(formatMoment(event.atUtcMs))
                        }
                        if (index < events.lastIndex) RowDivider()
                    }
                }
            }
        },
    ) {
        SectionTitle(setupSummary(checks), Modifier.padding(top = 18.dp, bottom = 4.dp))
        Group {
            checks.entries.forEachIndexed { index, (item, isReady) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp),
                    Arrangement.spacedBy(14.dp),
                    Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title)
                        if (!isReady) Caption(item.help)
                    }
                    if (isReady) {
                        Icon(WheelIcons.Check, contentDescription = "Ready", Modifier.size(24.dp), WheelColors.Green)
                    } else {
                        SmallKey("Fix", { onFix(item) }, contentColor = WheelColors.Accent)
                    }
                }
                if (index < checks.size - 1) RowDivider()
            }
        }
    }
}
