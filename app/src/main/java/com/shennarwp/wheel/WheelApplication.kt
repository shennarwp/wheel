package com.shennarwp.wheel

import android.app.Application
import android.util.Log
import com.shennarwp.wheel.core.geo.CountryPolygons
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.triggers.AndroidAutoMonitor
import com.shennarwp.wheel.widget.WheelWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class WheelApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        AndroidAutoMonitor.start(this)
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
