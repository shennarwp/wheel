package com.shennarwp.wheel

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.shennarwp.wheel.core.model.ClusterDesign

/** The icon of the app on the home screen, with the shortcuts it shows when held. The manifest has one for each design. */
internal object AppIcon {
    fun show(context: Context, design: ClusterDesign) {
        val packages = context.packageManager
        val changes = ClusterDesign.entries.associate { it.iconName(context) to (it == design) }
            .filter { (name, on) -> packages.isOn(name) != on }
        if (changes.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packages.setComponentEnabledSettings(
                changes.map { (name, on) -> PackageManager.ComponentEnabledSetting(name, stateFor(on), PackageManager.DONT_KILL_APP) },
            )
        } else {
            // The new icon first, so that the app is never without one.
            changes.entries.sortedByDescending { it.value }.forEach { (name, on) ->
                packages.setComponentEnabledSetting(name, stateFor(on), PackageManager.DONT_KILL_APP)
            }
        }
    }

    private fun stateFor(on: Boolean) =
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    private fun PackageManager.isOn(name: ComponentName) = when (getComponentEnabledSetting(name)) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> name.shortClassName == ".MainActivity"
        else -> false
    }

    private fun ClusterDesign.iconName(context: Context) = ComponentName(
        context.packageName,
        "com.shennarwp.wheel." + when (this) {
            ClusterDesign.W201 -> "MainActivity"
            ClusterDesign.W204 -> "IconW204"
            ClusterDesign.W206 -> "IconW206"
            ClusterDesign.W212 -> "IconW212"
            ClusterDesign.W220 -> "IconW220"
            ClusterDesign.R50 -> "IconR50"
            ClusterDesign.LIGHT_BLUE -> "IconLightBlue"
            ClusterDesign.DARK_GREEN -> "IconDarkGreen"
            ClusterDesign.ONE_UI_DARK -> "IconOneUi"
        },
    )
}
