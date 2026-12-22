package com.shennarwp.wheel

import android.app.Application
import android.util.Log
import com.shennarwp.wheel.core.overspeed.RoadSpeedIndex
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.triggers.AndroidAutoMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.InputStream

class WheelApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var repository: WheelRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = WheelRepository(
            rootDir = File(filesDir, "wheel"),
            roadSpeedIndexProvider = {
                openMaxspeedAsset().use { RoadSpeedIndex.load(it) }
            },
        )
        AndroidAutoMonitor.start(this)
        appScope.launch {
            try {
                repository.enrichPendingTrips()
            } catch (error: Exception) {
                Log.w(TAG, "Pending trip enrichment failed", error)
            }
        }
    }

    private fun openMaxspeedAsset(): InputStream {
        return try {
            assets.open("wheel_maxspeed_de.idx")
        } catch (_: IOException) {
            assets.open("wheel_maxspeed_de.idx.gz")
        }
    }

    private companion object {
        const val TAG = "WheelApplication"
    }
}
