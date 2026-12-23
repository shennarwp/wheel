package com.shennarwp.wheel

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.shennarwp.wheel.core.geo.CountryPolygons
import com.shennarwp.wheel.data.AutoBackup
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.triggers.AndroidAutoMonitor
import com.shennarwp.wheel.triggers.AutomationEvents
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.widget.WheelWidget
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WheelApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var startedActivities = 0

    /** Whether a page of the app is on screen, when Android allows more than in the background. */
    val isVisible: Boolean get() = startedActivities > 0

    lateinit var repository: WheelRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = WheelRepository(
            rootDir = File(filesDir, "wheel"),
            countryPolygonsProvider = {
                assets.open("countries.json").use { CountryPolygons.load(it) }
            },
        )
        AutoBackup.load(this)
        AutomationEvents.load(this)
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    startedActivities++
                }

                override fun onActivityStopped(activity: Activity) {
                    startedActivities--
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
        AndroidAutoMonitor.start(this)
        appScope.launch {
            // Restoring a backup can change the design too, and counts as a data change.
            repository.dataVersion.collect {
                ClusterStyle.design = runCatching { repository.loadSettings().design }
                    .onFailure { Log.w(TAG, "Could not load the design", it) }
                    .getOrDefault(ClusterStyle.design)
            }
        }
        appScope.launch { WheelWidget.keepUpdated(this@WheelApplication) }
        appScope.launch {
            try {
                repository.enrichPendingTrips()
            } catch (error: Exception) {
                Log.w(TAG, "Pending trip enrichment failed", error)
            }
        }
    }

    private companion object {
        const val TAG = "WheelApplication"
    }
}
