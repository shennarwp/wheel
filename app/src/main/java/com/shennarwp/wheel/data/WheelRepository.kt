package com.shennarwp.wheel.data

import android.util.Log
import com.shennarwp.wheel.BuildConfig
import com.shennarwp.wheel.core.geo.CountryOutline
import com.shennarwp.wheel.core.geo.CountryPolygons
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.FuelSearch
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.Reminder
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.at
import com.shennarwp.wheel.core.provider.GoogleGeocodingProvider
import com.shennarwp.wheel.core.provider.GoogleRoutesProvider
import com.shennarwp.wheel.core.provider.LuxembourgFuelProvider
import com.shennarwp.wheel.core.recording.CountryDetector
import com.shennarwp.wheel.core.recording.TripNamer
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.stats.FuelUse
import com.shennarwp.wheel.core.stats.LOW_TANK
import com.shennarwp.wheel.core.stats.RoadMap
import com.shennarwp.wheel.core.stats.RoadMapBuilder
import com.shennarwp.wheel.core.stats.Town
import com.shennarwp.wheel.core.stats.VisitedTowns
import com.shennarwp.wheel.core.stats.isUpToDate
import com.shennarwp.wheel.core.stats.tankLeft
import com.shennarwp.wheel.core.stats.usualUse
import com.shennarwp.wheel.core.storage.BackupExportResult
import com.shennarwp.wheel.core.storage.BackupImportMode
import com.shennarwp.wheel.core.storage.BackupImportResult
import com.shennarwp.wheel.core.storage.CsvImportResult
import com.shennarwp.wheel.core.storage.FuelioImportResult
import com.shennarwp.wheel.core.storage.GpxImportResult
import com.shennarwp.wheel.core.storage.RecordingCheckpointStore
import com.shennarwp.wheel.core.storage.SyncResult
import com.shennarwp.wheel.core.storage.TripChangeRecord
import com.shennarwp.wheel.core.storage.TripStore
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Of the trips that were renamed, [unknown] ones lack an address and keep their name. */
data class RenameResult(val named: Int, val unknown: Int)

/** The roads of [done] out of [total] trips, and the points of them that a map opens on. */
class DrivenRoads(val map: RoadMap?, val focus: List<TrackPoint>, val done: Int, val total: Int) {
    companion object {
        val Failed = DrivenRoads(null, emptyList(), 0, 0)
    }
}

/** Meters on roads that no earlier trip used, by the id of the trip, and those roads of the last 30 days. */
data class NewRoadFigures(val metersByTrip: Map<String, Double> = emptyMap(), val recent: List<List<GeoPoint>> = emptyList())

/** The countries and towns of some trips. */
data class VisitedPlaces(val countries: List<CountryOutline>, val towns: List<Town>)

/** Where the car of the latest trip has stood [sinceUtcMs]. The [place] is one of the user's own or a street, if it is known. */
data class ParkedCar(val point: GeoPoint, val sinceUtcMs: Long, val place: String?, val vehicleId: String? = null)

/** The fuel of the default vehicle, how much it takes and uses, and how much of the tank is left, as far as that is known. */
data class UsualFuel(val grade: FuelGrade, val use: FuelUse? = null, val vehicleId: String? = null, val tankLeft: Double? = null) {
    val isLow: Boolean get() = tankLeft != null && tankLeft <= LOW_TANK
}

class WheelRepository(
    rootDir: File,
    mapsApiKey: String = BuildConfig.MAPS_API_KEY,
    tankerkoenigKey: String = BuildConfig.TANKERKOENIG_API_KEY,
    private val countryPolygonsProvider: () -> CountryPolygons? = { null },
    luxembourgFuel: LuxembourgFuelProvider = LuxembourgFuelProvider({ "" }),
) {
    private val database = AndroidSqliteConnection.open(rootDir)
    private val store = TripStore(rootDir, database)
    private val checkpoints = RecordingCheckpointStore(rootDir, database)
    private val settingsDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val settingsScope = CoroutineScope(SupervisorJob() + settingsDispatcher)
    private val figuresScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _dataVersion = MutableStateFlow(0L)
    val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()
    private val figuresMutex = Mutex()
    private val withoutDriveFigures = mutableSetOf<String>()
    private val _driveFigures = MutableStateFlow<TripLookup?>(null)

    /** The progress of [workOutFigures] with what only needs the trip itself, or null. */
    val driveFigures: StateFlow<TripLookup?> = _driveFigures.asStateFlow()
    private val _roadFigures = MutableStateFlow<TripLookup?>(null)

    /** The progress of [workOutFigures] with new roads, or null. */
    val roadFigures: StateFlow<TripLookup?> = _roadFigures.asStateFlow()
    @Volatile
    private var cachedSummaries: List<Trip>? = null
    private val tripCache = ConcurrentHashMap<String, Trip>()
    private val routePreviews = ConcurrentHashMap<String, List<TrackSegment>>()
    private val drivenRoads = ConcurrentHashMap<List<Any>, DrivenRoads>()

    internal fun notifyDataChanged() {
        cachedSummaries = null
        tripCache.clear()
        routePreviews.clear()
        _dataVersion.update { it + 1 }
    }

    private val countryDetector: CountryDetector? by lazy {
        runCatching { countryPolygonsProvider() }
            .onFailure { Log.w(TAG, "Could not load offline country polygons", it) }
            .getOrNull()
            ?.let { CountryDetector(it) }
    }

    /** The prices of petrol stations. */
    val fuelPrices = FuelPriceFinder(
        // Without the outlines, both services are asked.
        countriesAround = { point, radiusKm -> countryDetector?.around(point, radiusKm) ?: setOf("DE", "FR") },
        tankerkoenigKey = tankerkoenigKey,
        luxembourg = luxembourgFuel,
        geocoder = mapsApiKey.takeIf { it.isNotBlank() }?.let { GoogleGeocodingProvider(it) },
        routes = mapsApiKey.takeIf { it.isNotBlank() }?.let { GoogleRoutesProvider(it) },
    )

    /** The downloaded speed limits of Germany. */
    val speedLimits = SpeedLimits(rootDir)

    /** Looks up on the internet and in the downloaded data what trips are missing. */
    val lookups = TripLookups(this, store, speedLimits, mapsApiKey) { countryDetector }

    suspend fun listTrips(): List<Trip> = withContext(Dispatchers.IO) { store.listTrips() }

    suspend fun listTripSummaries(): List<Trip> = withContext(Dispatchers.IO) {
        cachedSummaries ?: store.listTripSummaries().also { cachedSummaries = it }
    }

    suspend fun loadTrip(id: String): Trip? = withContext(Dispatchers.IO) {
        tripCache[id] ?: store.loadTrip(id)?.also { tripCache[id] = it }
    }

    /** The shape of a route for lists, whose trip summaries carry no points. */
    suspend fun loadRoutePreview(id: String): List<TrackSegment> = withContext(Dispatchers.IO) {
        routePreviews[id] ?: store.loadRoutePreview(id).also { routePreviews[id] = it }
    }

    /** The points of [routes] in the country with the longest distance driven. */
    suspend fun pointsWhereMostDriven(routes: List<List<TrackSegment>>): List<TrackPoint> = withContext(Dispatchers.Default) {
        countryDetector?.pointsWhereMostDriven(routes).orEmpty()
    }

    /**
     * The roads of [trips], first of the newest ones and then of more and more, since reading every route takes a while.
     * The last results are kept for as long as the routes stay the same.
     */
    fun drivenRoads(trips: List<Trip>): Flow<DrivenRoads> = flow {
        val key = trips.map { Triple(it.id, it.trackHash, it.stats?.distanceMeters) }
        drivenRoads[key]?.let {
            emit(it)
            return@flow
        }
        val builder = RoadMapBuilder()
        var next = FIRST_ROADS
        trips.forEachIndexed { index, trip ->
            currentCoroutineContext().ensureActive()
            builder.add(store.loadRoutePositions(trip))
            val done = index + 1
            if (done < next && done < trips.size) return@forEachIndexed
            next *= 3
            val map = builder.build()
            val route = map.roads.map { road -> TrackSegment(road.points.map { TrackPoint(0L, it.lat, it.lng) }) }
            val result = DrivenRoads(map, countryDetector?.pointsWhereMostDriven(listOf(route)).orEmpty(), done, trips.size)
            if (done == trips.size) {
                if (drivenRoads.size >= 3) drivenRoads.clear()
                drivenRoads[key] = result
            }
            emit(result)
        }
    }.flowOn(Dispatchers.IO)

    /** The countries of [trips], and the towns in which they started or ended. */
    suspend fun visitedPlaces(trips: List<Trip>): VisitedPlaces = withContext(Dispatchers.IO) {
        val codes = trips.flatMap { it.countries }.distinct()
        VisitedPlaces(codes.mapNotNull { countryDetector?.outline(it) }, VisitedTowns.of(trips, store.loadTripEnds()))
    }

    suspend fun listVehicles(): List<Vehicle> = withContext(Dispatchers.IO) { store.loadVehicles() }

    suspend fun loadSettings(): AppSettings = withContext(settingsDispatcher) { store.loadSettings() }

    /**
     * Saves in call order without waiting, and finishes even if the calling screen closes. A later
     * [loadSettings] sees the result.
     */
    fun saveSettings(settings: AppSettings) {
        settingsScope.launch {
            runCatching { store.saveSettings(settings) }
                .onSuccess { notifyDataChanged() }
                .onFailure { Log.e(TAG, "Could not save settings", it) }
        }
    }

    suspend fun closeSpeedLimitHint() = withContext(settingsDispatcher) {
        store.saveSettings(store.loadSettings().copy(speedLimitHintClosed = true))
        notifyDataChanged()
    }

    fun saveFuelSearch(search: FuelSearch) {
        settingsScope.launch {
            runCatching { store.saveSettings(store.loadSettings().copy(fuelSearch = search)) }
                .onFailure { Log.e(TAG, "Could not save the fuel search", it) }
        }
    }

    /** What the default vehicle takes, as far as there are prices for it: E5, E10 or diesel. */
    suspend fun usualFuel(): UsualFuel {
        val vehicles = listVehicles()
        val id = loadSettings().defaultVehicleId
        val vehicle = vehicles.firstOrNull { it.id == id } ?: vehicles.singleOrNull() ?: return UsualFuel(FuelGrade.SUPER_95)
        val fuelings = listFuelings(vehicle.id)
        val last = fuelings.filter { it.fuel != null }.maxByOrNull { it.epochDay }?.fuel
        val grade = when {
            last == FuelGrade.DIESEL || last == FuelGrade.PREMIUM_DIESEL -> FuelGrade.DIESEL
            last == FuelGrade.E10 -> FuelGrade.E10
            last == null && vehicle.fuelType.contains("diesel", ignoreCase = true) -> FuelGrade.DIESEL
            else -> FuelGrade.SUPER_95
        }
        // There are no prices for LPG, of which a car needs more.
        val log = FuelLog(fuelings)
        val tankLeft = if (log.isUpToDate(LocalDate.now())) log.tankLeft(vehicle.odometerKm, vehicle.tankLiters) else null
        return UsualFuel(grade, if (last == FuelGrade.LPG) null else log.usualUse(), vehicle.id, tankLeft)
    }

    suspend fun vehiclePhoto(vehicleId: String): File? = withContext(Dispatchers.IO) { store.vehiclePhoto(vehicleId) }

    suspend fun saveVehiclePhoto(vehicleId: String, jpeg: ByteArray) = withContext(Dispatchers.IO) {
        store.saveVehiclePhoto(vehicleId, jpeg)
        notifyDataChanged()
    }

    suspend fun deleteVehiclePhoto(vehicleId: String) = withContext(Dispatchers.IO) {
        store.deleteVehiclePhoto(vehicleId)
        notifyDataChanged()
    }

    suspend fun saveTrip(trip: Trip): Trip = withContext(Dispatchers.IO) {
        store.saveTrip(trip).also { notifyDataChanged() }
    }

    /** Saves a trip that was just recorded, and adds it to the odometer of its vehicle. */
    suspend fun saveRecordedTrip(trip: Trip): Trip = withContext(Dispatchers.IO) {
        // Between two named places the name is known without a lookup.
        store.saveRecordedTrip(TripNamer.nameUntitled(trip, store.loadSettings().places)).also { notifyDataChanged() }
    }

    /** Puts cut or joined trips in the place of the originals, then looks up their addresses and speed limits. */
    suspend fun replaceTrips(originalIds: List<String>, results: List<Trip>): Long = withContext(Dispatchers.IO) {
        val places = store.loadSettings().places
        // A name after the route is wrong for a part of it.
        val routeNames = originalIds.mapNotNull { id -> store.loadTrip(id)?.let { TripNamer.name(it, places) } }
        val renamed = results.map { if (it.title in routeNames) it.copy(title = "") else it }
        val change = store.replaceTrips(originalIds, renamed)
        notifyDataChanged()
        lookups.lookUpChanged(renamed)
        change
    }

    suspend fun listTripChanges(): List<TripChangeRecord> = withContext(Dispatchers.IO) { store.listChanges() }

    /** Returns the ids of the trips that are back. */
    suspend fun undoTripChange(changeId: Long): List<String> = withContext(Dispatchers.IO) {
        store.undoChange(changeId).also { notifyDataChanged() }
    }

    /** Returns the change to undo, or null if there was no such trip. */
    suspend fun deleteTrip(tripId: String): Long? = withContext(Dispatchers.IO) {
        store.deleteTrip(tripId).also { notifyDataChanged() }
    }

    suspend fun saveVehicles(vehicles: List<Vehicle>) = withContext(Dispatchers.IO) {
        store.saveVehicles(vehicles)
        notifyDataChanged()
    }

    suspend fun deleteVehicle(vehicleId: String) = withContext(settingsDispatcher) {
        store.saveVehicles(store.loadVehicles().filterNot { it.id == vehicleId })
        store.deleteVehiclePhoto(vehicleId)
        val settings = store.loadSettings()
        val updated = settings.copy(
            defaultVehicleId = settings.defaultVehicleId.takeIf { it != vehicleId },
            triggers = settings.triggers.withoutVehicle(vehicleId),
        )
        if (updated != settings) store.saveSettings(updated)
        notifyDataChanged()
    }

    suspend fun listFuelings(vehicleId: String): List<Fueling> = withContext(Dispatchers.IO) { store.loadFuelings(vehicleId) }

    /** With [isReading], the odometer in it is what the car shows now. */
    suspend fun saveFueling(fueling: Fueling, isReading: Boolean) = withContext(Dispatchers.IO) {
        store.saveFueling(fueling, isReading)
        notifyDataChanged()
    }

    suspend fun deleteFueling(id: String) = withContext(Dispatchers.IO) {
        store.deleteFueling(id)
        notifyDataChanged()
    }

    suspend fun importFuelings(csv: File, vehicleId: String): CsvImportResult = withContext(Dispatchers.IO) {
        store.importSpritmonitorFuelings(csv, vehicleId).also { notifyDataChanged() }
    }

    /** The costs of a vehicle, with those of a series that have come due by now. */
    suspend fun listCosts(vehicleId: String): List<Cost> = withContext(Dispatchers.IO) { store.loadCosts(vehicleId, LocalDate.now()) }

    /** With [isReading], the odometer in it is what the car shows now. */
    suspend fun saveCost(cost: Cost, isReading: Boolean) = withContext(Dispatchers.IO) {
        store.saveCost(cost, isReading)
        notifyDataChanged()
    }

    suspend fun deleteCost(id: String) = withContext(Dispatchers.IO) {
        store.deleteCost(id)
        notifyDataChanged()
    }

    suspend fun listReminders(vehicleId: String): List<Reminder> = withContext(Dispatchers.IO) { store.loadReminders(vehicleId) }

    suspend fun saveReminder(reminder: Reminder) = withContext(Dispatchers.IO) {
        store.saveReminder(reminder)
        notifyDataChanged()
    }

    suspend fun deleteReminder(id: String) = withContext(Dispatchers.IO) {
        store.deleteReminder(id)
        notifyDataChanged()
    }

    suspend fun importCosts(csv: File, vehicleId: String): CsvImportResult = withContext(Dispatchers.IO) {
        store.importSpritmonitorCosts(csv, vehicleId, LocalDate.now()).also { notifyDataChanged() }
    }

    suspend fun setDefaultVehicle(vehicleId: String?) = withContext(settingsDispatcher) {
        val settings = store.loadSettings()
        store.saveSettings(settings.copy(defaultVehicleId = vehicleId))
        notifyDataChanged()
    }

    /** Names every trip after its route. Returns how many have a new name, and how many can't be named without an address. */
    suspend fun renameAllTrips(): RenameResult = withContext(Dispatchers.IO) {
        val trips = listTripSummaries()
        val names = routeNames(trips, loadSettings().places)
        rename(trips, names)
        RenameResult(named = names.size, unknown = trips.size - names.size)
    }

    /** Where the latest trip ended. The car is most likely still there. */
    suspend fun lastTripEnd(): GeoPoint? = withContext(Dispatchers.IO) {
        listTripSummaries().firstNotNullOfOrNull { loadRoutePreview(it.id).lastOrNull()?.points?.lastOrNull()?.geoPoint }
    }

    /** When a trip really ended, or null without a route. Its duration lacks the gaps. */
    suspend fun tripEndUtcMs(id: String): Long? = loadRoutePreview(id).lastOrNull()?.points?.lastOrNull()?.timestampMs

    /** Where the car is, going by the end of the latest trip. */
    suspend fun parkedCar(): ParkedCar? = withContext(Dispatchers.IO) {
        val trip = listTripSummaries().firstOrNull() ?: return@withContext null
        val end = loadRoutePreview(trip.id).lastOrNull()?.points?.lastOrNull() ?: return@withContext null
        val place = loadSettings().places.at(end.geoPoint)?.name ?: trip.endAddress?.substringBefore(',')?.ifBlank { null }
        ParkedCar(end.geoPoint, end.timestampMs, place, trip.vehicleId)
    }

    suspend fun setStarred(tripId: String, isStarred: Boolean) = withContext(Dispatchers.IO) {
        store.setStarred(tripId, isStarred)
        notifyDataChanged()
    }

    /**
     * Works out what trips from before Wheel had these figures lack: night driving, records and time standing still. Then
     * the new roads of each trip, also after earlier trips have changed. Goes on when the calling screen closes.
     */
    fun workOutFigures() {
        figuresScope.launch {
            figuresMutex.withLock {
                addDriveFigures()
                runCatching {
                    if (store.updateNewRoads { done, total -> _roadFigures.value = TripLookup(total, done) }) notifyDataChanged()
                }.onFailure { Log.w(TAG, "Could not work out the new roads", it) }
                _roadFigures.value = null
            }
        }
    }

    private suspend fun addDriveFigures() {
        val ids = listTripSummaries()
            .filter { trip -> trip.stats?.let { it.drive?.standingSeconds == null && it.pointCount > 0 } == true && trip.id !in withoutDriveFigures }
            .map { it.id }
        if (ids.isEmpty()) return
        var added = 0
        try {
            ids.forEachIndexed { index, id ->
                _driveFigures.value = TripLookup(total = ids.size, done = index)
                val isAdded = runCatching { store.addDriveFigures(id) }
                    .onFailure { Log.w(TAG, "Could not work out the figures of a trip", it) }
                    .getOrDefault(false)
                // Never tried again, or this would go on forever.
                if (isAdded) added++ else withoutDriveFigures += id
                tripCache.remove(id)
            }
            if (added > 0) notifyDataChanged()
        } finally {
            _driveFigures.value = null
        }
    }

    /** What [workOutFigures] has found out about new roads so far. */
    suspend fun newRoads(): NewRoadFigures = withContext(Dispatchers.IO) {
        val since = System.currentTimeMillis() - RECENT_MS
        NewRoadFigures(
            metersByTrip = store.newRoadMeters(),
            recent = listTripSummaries().filter { it.startUtcMs >= since }.flatMap { store.loadNewRoads(it.id) },
        )
    }

    /** How far each trip went on roads that no earlier trip used, as far as that is worked out. */
    suspend fun newRoadMeters(): Map<String, Double> = withContext(Dispatchers.IO) { store.newRoadMeters() }

    /** How far a trip went on roads that no earlier trip used, or null if that isn't worked out yet. */
    suspend fun newRoadMeters(tripId: String): Double? = withContext(Dispatchers.IO) { store.newRoadMeters()[tripId] }

    suspend fun savePlace(place: NamedPlace) = changePlaces { places ->
        if (places.any { it.id == place.id }) places.map { if (it.id == place.id) place else it } else places + place
    }

    suspend fun deletePlace(id: String) = changePlaces { places -> places.filterNot { it.id == id } }

    /** The names of the user's own places that trips start or end at, by the id of the trip. */
    suspend fun placesOfTrips(): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val places = loadSettings().places
        if (places.isEmpty()) return@withContext emptyMap()
        store.loadTripEnds().mapValues { (_, ends) -> ends.toList().mapNotNull { places.at(it)?.name }.distinct() }
    }

    /** Trips that are named after their route follow the change. Names that the user typed stay. */
    private suspend fun changePlaces(change: (List<NamedPlace>) -> List<NamedPlace>) = withContext(settingsDispatcher) {
        val settings = store.loadSettings()
        val updated = settings.copy(places = change(settings.places))
        store.saveSettings(updated)
        val trips = store.listTripSummaries()
        val before = routeNames(trips, settings.places)
        rename(trips, routeNames(trips.filter { it.title.isNotBlank() && it.title == before[it.id] }, updated.places))
        notifyDataChanged()
    }

    private fun routeNames(trips: List<Trip>, places: List<NamedPlace>): Map<String, String> {
        val ends = store.loadTripEnds()
        return trips.mapNotNull { trip ->
            TripNamer.name(trip, ends[trip.id]?.first, ends[trip.id]?.second, places)?.let { trip.id to it }
        }.toMap()
    }

    private fun rename(trips: List<Trip>, names: Map<String, String>) {
        val titles = trips.associate { it.id to it.title }
        val changed = names.filter { (id, name) -> titles[id] != name }
        if (changed.isEmpty()) return
        store.renameTrips(changed)
        notifyDataChanged()
    }

    fun tripStore(): TripStore = store

    fun recordingCheckpointStore(): RecordingCheckpointStore = checkpoints

    suspend fun exportBackup(file: File): BackupExportResult = withContext(Dispatchers.IO) {
        store.exportBackup(file)
    }

    suspend fun importBackup(file: File, mode: BackupImportMode): BackupImportResult = withContext(Dispatchers.IO) {
        store.importBackup(file, mode).also {
            notifyDataChanged()
            lookups.lookUpMissing()
        }
    }

    /** Takes over the data of the main phone. It looks up what is missing itself. */
    suspend fun importSynced(file: File, readsAll: Boolean): SyncResult = withContext(settingsDispatcher) {
        store.importSynced(file, readsAll).also { notifyDataChanged() }
    }

    suspend fun importGpxFiles(files: List<File>): GpxImportResult = withContext(Dispatchers.IO) {
        store.importGpxFiles(files).also {
            if (it.imported.isNotEmpty()) {
                notifyDataChanged()
                lookups.lookUpMissing()
            }
        }
    }

    suspend fun importFuelioBackup(file: File): FuelioImportResult = withContext(Dispatchers.IO) {
        store.importFuelioBackup(file).also {
            if (it.importedTrips.isNotEmpty() || it.vehiclesAdded > 0 || it.vehiclesUpdated > 0) {
                notifyDataChanged()
                lookups.lookUpMissing()
            }
        }
    }

    private companion object {
        /** Trips for the first map of all roads. Each next one has three times as many. */
        const val FIRST_ROADS = 20

        /** For so long, the map of all roads shows a road as new. */
        const val RECENT_MS = 30L * 24 * 60 * 60 * 1_000
        const val TAG = "WheelRepository"
    }
}
