package com.shennarwp.wheel.data

import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.storage.RecordingCheckpointStore
import com.shennarwp.wheel.core.storage.TripStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class WheelRepository(rootDir: File) {
    private val store = TripStore(rootDir)
    private val checkpoints = RecordingCheckpointStore(rootDir)

    suspend fun listTrips(): List<Trip> = withContext(Dispatchers.IO) { store.listTrips() }

    suspend fun loadTrip(id: String): Trip? = withContext(Dispatchers.IO) { store.loadTrip(id) }

    suspend fun listVehicles(): List<Vehicle> = withContext(Dispatchers.IO) { store.loadVehicles() }

    suspend fun loadSettings(): AppSettings = withContext(Dispatchers.IO) { store.loadSettings() }

    suspend fun saveSettings(settings: AppSettings) = withContext(Dispatchers.IO) {
        store.saveSettings(settings)
    }

    fun tripStore(): TripStore = store

    fun recordingCheckpointStore(): RecordingCheckpointStore = checkpoints
}
