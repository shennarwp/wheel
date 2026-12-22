package com.shennarwp.wheel.data

import com.shennarwp.wheel.BuildConfig
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.provider.GoogleGeocodingProvider
import com.shennarwp.wheel.core.provider.GoogleRoutesProvider
import com.shennarwp.wheel.core.recording.TripEnricher
import com.shennarwp.wheel.core.storage.BackupExportResult
import com.shennarwp.wheel.core.storage.BackupImportMode
import com.shennarwp.wheel.core.storage.BackupImportResult
import com.shennarwp.wheel.core.storage.GpxImportResult
import com.shennarwp.wheel.core.storage.RecordingCheckpointStore
import com.shennarwp.wheel.core.storage.TripStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class WheelRepository(
    rootDir: File,
    mapsApiKey: String = BuildConfig.MAPS_API_KEY,
) {
    private val store = TripStore(rootDir)
    private val checkpoints = RecordingCheckpointStore(rootDir)
    private val enricher: TripEnricher? = if (mapsApiKey.isNotBlank()) {
        TripEnricher(
            routingProvider = GoogleRoutesProvider(mapsApiKey),
            geocodingProvider = GoogleGeocodingProvider(mapsApiKey),
        )
    } else {
        null
    }

    suspend fun listTrips(): List<Trip> = withContext(Dispatchers.IO) { store.listTrips() }

    suspend fun loadTrip(id: String): Trip? = withContext(Dispatchers.IO) { store.loadTrip(id) }

    suspend fun listVehicles(): List<Vehicle> = withContext(Dispatchers.IO) { store.loadVehicles() }

    suspend fun loadSettings(): AppSettings = withContext(Dispatchers.IO) { store.loadSettings() }

    suspend fun saveSettings(settings: AppSettings) = withContext(Dispatchers.IO) {
        store.saveSettings(settings)
    }

    suspend fun saveTrip(trip: Trip): Trip = withContext(Dispatchers.IO) {
        store.saveTrip(trip)
    }

    suspend fun saveVehicles(vehicles: List<Vehicle>) = withContext(Dispatchers.IO) {
        store.saveVehicles(vehicles)
    }

    suspend fun deleteVehicle(vehicleId: String) = withContext(Dispatchers.IO) {
        store.saveVehicles(store.loadVehicles().filterNot { it.id == vehicleId })
        val settings = store.loadSettings()
        if (settings.defaultVehicleId == vehicleId) {
            store.saveSettings(settings.copy(defaultVehicleId = null))
        }
    }

    suspend fun setDefaultVehicle(vehicleId: String?) = withContext(Dispatchers.IO) {
        val settings = store.loadSettings()
        store.saveSettings(settings.copy(defaultVehicleId = vehicleId))
    }

    fun tripStore(): TripStore = store

    fun recordingCheckpointStore(): RecordingCheckpointStore = checkpoints

    suspend fun enrichTrip(trip: Trip): Trip = enricher?.enrich(trip) ?: trip

    suspend fun exportBackup(file: File): BackupExportResult = withContext(Dispatchers.IO) {
        store.exportBackup(file)
    }

    suspend fun importBackup(file: File, mode: BackupImportMode): BackupImportResult = withContext(Dispatchers.IO) {
        store.importBackup(file, mode)
    }

    suspend fun importGpxFiles(files: List<File>): GpxImportResult = withContext(Dispatchers.IO) {
        store.importGpxFiles(files)
    }

    suspend fun enrichPendingTrips() {
        val activeEnricher = enricher ?: return
        val trips = listTrips()
        for (trip in trips) {
            if (trip.allPoints.isEmpty()) continue
            if (trip.etaSeconds != null && trip.startAddress != null && trip.endAddress != null) continue
            val enriched = activeEnricher.enrich(trip)
            if (enriched != trip) {
                withContext(Dispatchers.IO) { store.saveTrip(enriched) }
            }
        }
    }
}
