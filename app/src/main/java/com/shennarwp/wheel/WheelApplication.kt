package com.shennarwp.wheel

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import com.shennarwp.wheel.core.geo.CountryPolygons
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.provider.LuxembourgFuelProvider
import com.shennarwp.wheel.data.AutoBackup
import com.shennarwp.wheel.data.DailyLookup
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.data.MilestoneNotices
import com.shennarwp.wheel.data.MonthlySummary
import com.shennarwp.wheel.data.ReminderNotices
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.triggers.AndroidAutoMonitor
import com.shennarwp.wheel.triggers.AutomationEvents
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.widget.OverviewWidget
import com.shennarwp.wheel.widget.WheelWidget
import com.shennarwp.wheel.widget.WidgetLight
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WheelApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var startedActivities = 0

    /** Whether a page of the app is on screen, when Android allows more than in the background. */
    val isVisible: Boolean get() = startedActivities > 0

    /** Whether the user left for a page that the app opened itself, and will come back from it. */
    @Volatile
    var isOtherPageOpen = false

    lateinit var repository: WheelRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = WheelRepository(
            rootDir = File(filesDir, "wheel"),
            countryPolygonsProvider = {
                assets.open("countries.json").use { CountryPolygons.load(it) }
            },
            luxembourgFuel = LuxembourgFuelProvider({ assets.open("luxembourg-stations.tsv").bufferedReader().use { it.readText() } }, File(cacheDir, "luxembourg-prices.txt")),
        )
        AutoBackup.load(this)
        DeviceSync.load(this)
        AutomationEvents.load(this)
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    startedActivities++
                    if (startedActivities == 1) appScope.launch { bringUpToDate() }
                }

                override fun onActivityStopped(activity: Activity) {
                    startedActivities--
                    if (!activity.isChangingConfigurations) appScope.launch { updateIcon() }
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
                runCatching { repository.loadSettings() }
                    .onSuccess {
                        ClusterStyle.isSimple = it.simpleGraphics
                        ClusterStyle.dimsAtNight = it.nightDimming
                        ClusterStyle.design = it.design
                    }
                    .onFailure {
                        Log.w(TAG, "Could not load the design", it)
                        ClusterStyle.design = ClusterStyle.design
                    }
            }
        }
        appScope.launch { MonthlySummary.schedule(this@WheelApplication) }
        appScope.launch {
            repository.dataVersion.collectLatest {
                // An import or a trip changes the data several times.
                delay(2_000)
                runCatching { ReminderNotices.update(this@WheelApplication, repository, isLooking = isVisible) }
                    .onFailure { error -> if (error is CancellationException) throw error else Log.w(TAG, "Could not look for due reminders", error) }
                runCatching { MilestoneNotices.update(this@WheelApplication, repository) }
                    .onFailure { error -> if (error is CancellationException) throw error else Log.w(TAG, "Could not look for milestones", error) }
            }
        }
        // The first version is what was there at the start of the app, and not a change.
        appScope.launch { repository.dataVersion.drop(1).collect { DeviceSync.saveSoon(this@WheelApplication) } }
        appScope.launch { WidgetLight.keepUpdated(this@WheelApplication, repository) }
        appScope.launch { WheelWidget.keepUpdated(this@WheelApplication) }
        OverviewWidget.changeWithUnlocking(this)
        appScope.launch { OverviewWidget.keepUpdated(this@WheelApplication, repository) }
        appScope.launch {
            RecordingController.status.map { it.isRecording || it.isFinalizing }.distinctUntilChanged().drop(1).collect { updateIcon() }
        }
    }

    /** A viewer gets everything from the main phone. */
    private suspend fun bringUpToDate() {
        if (DeviceSync.isViewer) {
            DeviceSync.load(this, repository)
            return
        }
        runCatching { DailyLookup.run(this, repository) }
            .onFailure { if (it is CancellationException) throw it else Log.w(TAG, "Could not look up what trips are missing", it) }
    }

    /** Android closes the app when its icon changes, so this waits until the app is neither open nor in use. */
    private suspend fun updateIcon() {
        // The next page of the app can start a moment after the last one has stopped.
        delay(1_000)
        val status = RecordingController.status.value
        val isScreenOn = getSystemService(PowerManager::class.java).isInteractive
        if (isVisible || isOtherPageOpen || !isScreenOn || status.isRecording || status.isFinalizing) return
        runCatching {
            val settings = repository.loadSettings()
            AppIcon.show(this, if (settings.iconFollowsDesign) settings.design else ClusterDesign.W201)
        }.onFailure { Log.w(TAG, "Could not change the app icon", it) }
    }

    private companion object {
        const val TAG = "WheelApplication"
    }
}
