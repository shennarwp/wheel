package com.shennarwp.wheel.data

import android.util.Log
import com.shennarwp.wheel.BuildConfig
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.overspeed.OverspeedAnalyzer
import com.shennarwp.wheel.core.overspeed.RoadSpeedIndex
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
    private val roadSpeedIndexProvider: () -> RoadSpeedIndex? = { null },
) {
    private val store = TripStore(rootDir)
    private val checkpoints = RecordingCheckpointStore(rootDir)
    private val roadSpeedIndex: RoadSpeedIndex? by lazy {
        runCatching { roadSpeedIndexProvider() }
            .onFailure { Log.w(TAG, "Could not load offline maxspeed index", it) }
            .getOrNull()
    }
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

    suspend fun enrichTrip(trip: Trip): Trip {
        val enriched = enricher?.enrich(trip) ?: trip
        return analyzeOverspeed(enriched)
    }

    private suspend fun analyzeOverspeed(trip: Trip): Trip {
        if (trip.segments.isEmpty() || trip.overspeed != null) return trip
        val index = roadSpeedIndex ?: return trip
        return withContext(Dispatchers.Default) {
            trip.copy(overspeed = OverspeedAnalyzer.analyze(trip.segments, index))
        }
    }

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
        val trips = listTrips()
        if (trips.isEmpty()) return
        for (trip in trips) {
            if (trip.allPoints.isEmpty()) continue
            val needsMeta = enricher != null &&
                (trip.etaSeconds == null || trip.startAddress == null || trip.endAddress == null)
            val needsOverspeed = trip.overspeed == null
            if (!needsMeta && !needsOverspeed) continue
            val enriched = if (needsMeta) enricher?.enrich(trip) ?: trip else trip
            val withOverspeed = if (needsOverspeed) analyzeOverspeed(enriched) else enriched
            if (withOverspeed != trip) {
                withContext(Dispatchers.IO) { store.saveTrip(withOverspeed) }
            }
        }
    }

    private companion object {
        const val TAG = "WheelRepository"
    }
}
