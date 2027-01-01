package com.shennarwp.wheel.data

import android.os.SystemClock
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
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.at
import com.shennarwp.wheel.core.overspeed.LiveSpeedLimit
import com.shennarwp.wheel.core.overspeed.OverspeedAnalyzer
import com.shennarwp.wheel.core.overspeed.RoadSpeedIndex
import com.shennarwp.wheel.core.provider.GoogleGeocodingProvider
import com.shennarwp.wheel.core.provider.GoogleRoutesProvider
import com.shennarwp.wheel.core.provider.LuxembourgFuelProvider
import com.shennarwp.wheel.core.provider.OpenMeteoProvider
import com.shennarwp.wheel.core.provider.WeatherLimitException
import com.shennarwp.wheel.core.recording.CountryDetector
import com.shennarwp.wheel.core.recording.LookupTries
import com.shennarwp.wheel.core.recording.TripEnricher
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
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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

/** Progress of looking up what [total] trips are missing. */
data class TripLookup(val total: Int, val done: Int = 0, val changed: Int = 0, val isRunning: Boolean = true)

enum class WeatherStop { NO_CONNECTION, LIMIT }

/** Progress of looking up the weather of past trips. With [stop], it ended early. */
data class WeatherLookup(val total: Int, val done: Int = 0, val added: Int = 0, val isRunning: Boolean = true, val stop: WeatherStop? = null)

/** What the lookup needs to know if nobody asked for it. */
class AutomaticLookup(val tries: LookupTries, val isOnline: () -> Boolean)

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
    private val maxspeedIndexFile = File(rootDir, "maxspeed/wheel_maxspeed_de.idx.gz")
    private val settingsDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val settingsScope = CoroutineScope(SupervisorJob() + settingsDispatcher)
    private val lookupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexMutex = Mutex()
    private val missingMutex = Mutex()
    private var cachedIndex: RoadSpeedIndex? = null
    private var indexLoaded = false
    private val _dataVersion = MutableStateFlow(0L)
    val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()
    private val _tripLookup = MutableStateFlow<TripLookup?>(null)

    /** The lookup that is running or ran last since the app started. */
    val tripLookup: StateFlow<TripLookup?> = _tripLookup.asStateFlow()
    private val weatherProvider = OpenMeteoProvider()
    private val _weatherLookup = MutableStateFlow<WeatherLookup?>(null)

    /** The lookup of missing weather that is running or ran last since the app started. */
    val weatherLookup: StateFlow<WeatherLookup?> = _weatherLookup.asStateFlow()
    private val _isLookingUpMissing = MutableStateFlow(false)

    /** Whether [lookUpMissing] is at work, with [tripLookup] first and [weatherLookup] after that. */
    val isLookingUpMissing: StateFlow<Boolean> = _isLookingUpMissing.asStateFlow()
    private val figuresMutex = Mutex()
    private val withoutDriveFigures = mutableSetOf<String>()
    private val _driveFigures = MutableStateFlow<TripLookup?>(null)

    /** The progress of [workOutFigures] with what only needs the trip itself, or null. */
    val driveFigures: StateFlow<TripLookup?> = _driveFigures.asStateFlow()
    private val _roadFigures = MutableStateFlow<TripLookup?>(null)

    /** The progress of [workOutFigures] with new roads, or null. */
    val roadFigures: StateFlow<TripLookup?> = _roadFigures.asStateFlow()
    private val _lookingUp = MutableStateFlow(emptySet<String>())

    /** The ids of recorded trips whose details are being looked up. */
    val lookingUp: StateFlow<Set<String>> = _lookingUp.asStateFlow()
    @Volatile
    private var cachedSummaries: List<Trip>? = null
    private val tripCache = ConcurrentHashMap<String, Trip>()
    private val routePreviews = ConcurrentHashMap<String, List<TrackSegment>>()
    private val drivenRoads = ConcurrentHashMap<List<Any>, DrivenRoads>()

    private fun notifyDataChanged() {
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
    private val enricher: TripEnricher? = if (mapsApiKey.isNotBlank()) {
        TripEnricher(
            routingProvider = GoogleRoutesProvider(mapsApiKey),
            geocodingProvider = GoogleGeocodingProvider(mapsApiKey),
        )
    } else {
        null
    }

    /** Whether addresses and ETAs can be looked up. */
    val hasLookup: Boolean get() = enricher != null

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
        lookupScope.launch {
            runCatching { if (renamed.count { enrichPendingTrip(it, names = it.title.isBlank()) } > 0) notifyDataChanged() }
                .onFailure { Log.w(TAG, "Could not look up the changed trips", it) }
            if (renamed.count { addWeatherIfWanted(it.id) == true } > 0) notifyDataChanged()
        }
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
        lookupScope.launch {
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

    /** Looks up the details of a trip that was just recorded, and names it after its route. Returns whether nothing is missing. */
    suspend fun lookUpRecordedTrip(id: String): Boolean = withContext(Dispatchers.IO) {
        _lookingUp.update { it + id }
        try {
            val trip = loadTrip(id) ?: return@withContext true
            if (enrichPendingTrip(trip)) notifyDataChanged()
            val weatherAdded = addWeatherIfWanted(id)
            if (weatherAdded == true) notifyDataChanged()
            weatherAdded != null && loadTrip(id)?.let(::isIncomplete) != true
        } finally {
            _lookingUp.update { it - id }
        }
    }

    private fun applyCountryDetection(
        trip: Trip,
        detector: CountryDetector? = countryDetector,
    ): Trip {
        if (trip.segments.isEmpty() || detector == null) return trip
        val detected = detector.detect(trip.segments)
        if (detected.isEmpty()) return trip
        val merged = (detected + trip.countries).distinct()
        return if (merged == trip.countries) trip else trip.copy(countries = merged)
    }

    fun hasMaxspeedIndex(): Boolean = maxspeedIndexFile.exists() && maxspeedIndexFile.length() > 0L

    fun maxspeedIndexBytes(): Long = if (maxspeedIndexFile.exists()) maxspeedIndexFile.length() else 0L

    private suspend fun roadSpeedIndex(): RoadSpeedIndex? {
        if (!hasMaxspeedIndex()) return null
        return indexMutex.withLock {
            if (!indexLoaded) {
                cachedIndex = withContext(Dispatchers.IO) {
                    runCatching { RoadSpeedIndex.load(maxspeedIndexFile) }
                        .onFailure { Log.w(TAG, "Could not load offline maxspeed index", it) }
                        .getOrNull()
                }
                indexLoaded = true
            }
            cachedIndex
        }
    }

    /** The speed limits for a drive, or null without downloaded data. */
    suspend fun liveSpeedLimit(): LiveSpeedLimit? = roadSpeedIndex()?.let(::LiveSpeedLimit)

    private suspend fun invalidateIndexCache() {
        indexMutex.withLock {
            cachedIndex = null
            indexLoaded = false
        }
    }

    suspend fun downloadMaxspeedIndex(onProgress: (Float?) -> Unit = {}): Long = withContext(Dispatchers.IO) {
        val directory = maxspeedIndexFile.parentFile ?: throw IOException("Invalid maxspeed directory")
        directory.mkdirs()
        val tempFile = File(directory, "${maxspeedIndexFile.name}.part")
        tempFile.delete()
        val digest = MessageDigest.getInstance("SHA-256")

        var redirects = 0
        var currentUrl = MAXSPEED_INDEX_URL
        var connection: HttpURLConnection? = null
        while (connection == null) {
            if (redirects++ >= 6) throw IOException("Too many redirects while downloading maxspeed data")
            val candidate = URI(currentUrl).toURL().openConnection() as HttpURLConnection
            candidate.instanceFollowRedirects = false
            candidate.connectTimeout = 20_000
            candidate.readTimeout = 60_000
            candidate.setRequestProperty("Accept", "application/octet-stream")
            candidate.setRequestProperty("User-Agent", "Wheel-Android")
            val status = candidate.responseCode
            if (status in 300..399) {
                val location = candidate.getHeaderField("Location")
                candidate.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Maxspeed download redirect missing Location header")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
            } else {
                if (status !in 200..299) {
                    candidate.disconnect()
                    throw IOException("Maxspeed download failed: HTTP $status")
                }
                connection = candidate
            }
        }

        try {
            val activeConnection = connection
            val totalBytes = activeConnection.contentLengthLong
            activeConnection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReported = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 256 * 1024 ||
                            (totalBytes > 0 && downloaded >= totalBytes)
                        ) {
                            lastReported = downloaded
                            onProgress(
                                if (totalBytes > 0) {
                                    (downloaded.toDouble() / totalBytes).toFloat()
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    if (totalBytes > 0 && downloaded != totalBytes) {
                        throw IOException("Incomplete maxspeed download ($downloaded of $totalBytes bytes)")
                    }
                }
            }
        } catch (error: Exception) {
            tempFile.delete()
            throw error
        } finally {
            connection.disconnect()
        }

        val actualHash = digest.digest().joinToString("") { byte ->
            String.format(Locale.ROOT, "%02x", byte)
        }
        if (!actualHash.equals(MAXSPEED_INDEX_SHA256, ignoreCase = true)) {
            tempFile.delete()
            throw IOException("Maxspeed data checksum mismatch (got $actualHash)")
        }
        try {
            Files.move(
                tempFile.toPath(),
                maxspeedIndexFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tempFile.toPath(), maxspeedIndexFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        invalidateIndexCache()
        onProgress(1f)
        maxspeedIndexFile.length()
    }

    suspend fun deleteMaxspeedIndex() = withContext(Dispatchers.IO) {
        maxspeedIndexFile.delete()
        maxspeedIndexFile.parentFile?.let { dir ->
            File(dir, "${maxspeedIndexFile.name}.part").delete()
        }
        invalidateIndexCache()
    }

    suspend fun analyzePendingOverspeed() {
        if (!hasMaxspeedIndex()) return
        val summaries = listTripSummaries()
        var changed = false
        for (summary in summaries) {
            if (summary.overspeed != null) continue
            val trip = loadTrip(summary.id) ?: continue
            if (trip.segments.isEmpty()) continue
            val updated = analyzeOverspeed(trip)
            if (updated != trip && saveLookup(trip, updated)) changed = true
        }
        if (changed) notifyDataChanged()
    }

    private suspend fun saveLookup(before: Trip, updated: Trip): Boolean =
        withContext(Dispatchers.IO) { store.saveIfUnchanged(before, updated) }

    private suspend fun analyzeOverspeed(trip: Trip): Trip {
        if (trip.segments.isEmpty() || trip.overspeed != null) return trip
        val index = roadSpeedIndex() ?: return trip
        return withContext(Dispatchers.Default) {
            trip.copy(overspeed = OverspeedAnalyzer.analyze(trip.segments, index))
        }
    }

    suspend fun exportBackup(file: File): BackupExportResult = withContext(Dispatchers.IO) {
        store.exportBackup(file)
    }

    suspend fun importBackup(file: File, mode: BackupImportMode): BackupImportResult = withContext(Dispatchers.IO) {
        store.importBackup(file, mode).also {
            notifyDataChanged()
            lookUpMissing()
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
                lookUpMissing()
            }
        }
    }

    suspend fun importFuelioBackup(file: File): FuelioImportResult = withContext(Dispatchers.IO) {
        store.importFuelioBackup(file).also {
            if (it.importedTrips.isNotEmpty() || it.vehiclesAdded > 0 || it.vehiclesUpdated > 0) {
                notifyDataChanged()
                lookUpMissing()
            }
        }
    }

    /** How many trips lack an address, an ETA or anything else that can be looked up. */
    suspend fun countIncompleteTrips(): Int = withContext(Dispatchers.IO) { listTripSummaries().count(::isIncomplete) }

    /** Looks up what trips are missing, and their weather if wanted. Goes on when the calling screen closes, because many trips can take minutes. */
    fun lookUpMissing() {
        lookupScope.launch { lookUpMissing(null) }
    }

    /** Like [lookUpMissing], but quietly and without the trips that were tried in vain. Returns whether the connection lasted. */
    suspend fun lookUpMissingDaily(automatic: AutomaticLookup): Boolean = withContext(Dispatchers.IO) {
        lookUpMissing(automatic).also {
            if (!missingMutex.isLocked) {
                _tripLookup.value = null
                _weatherLookup.value = null
            }
        }
    }

    private suspend fun lookUpMissing(automatic: AutomaticLookup?): Boolean = missingMutex.withLock {
        _isLookingUpMissing.value = true
        try {
            // The recorder looks up its last trip itself.
            fun trips(all: List<Trip>, kind: LookupTries.Kind, isMissing: (Trip) -> Boolean) =
                all.filter { isMissing(it) && it.id !in _lookingUp.value && automatic?.tries?.isWorthIt(kind, it.id) != false }
            _weatherLookup.value = null
            var isDone = lookUpDetails(trips(listTripSummaries(), LookupTries.Kind.DETAILS, ::isIncomplete), automatic)
            if (isDone && loadSettings().weather) {
                isDone = addPastWeather(trips(listTripSummaries(), LookupTries.Kind.WEATHER, ::lacksWeather), automatic?.tries)
            }
            isDone
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not look up what trips are missing", error)
            _tripLookup.update { it?.copy(isRunning = false) }
            _weatherLookup.update { it?.copy(isRunning = false) }
            false
        } finally {
            _isLookingUpMissing.value = false
        }
    }

    /** Returns false if an [automatic] lookup ended early without a connection. */
    private suspend fun lookUpDetails(trips: List<Trip>, automatic: AutomaticLookup?): Boolean {
        var lookup = TripLookup(total = trips.size)
        var isOnline = true
        var isShown = true
        var shownAt = SystemClock.elapsedRealtime()
        for (trip in trips) {
            _tripLookup.value = lookup
            val isChanged = enrichPendingTrip(trip)
            lookup = lookup.copy(done = lookup.done + 1, changed = lookup.changed + if (isChanged) 1 else 0)
            if (isChanged) isShown = false
            if (automatic != null) {
                isOnline = automatic.isOnline()
                if (isChanged) {
                    automatic.tries.foundSomething(LookupTries.Kind.DETAILS, trip.id)
                } else if (isOnline) {
                    automatic.tries.foundNothing(LookupTries.Kind.DETAILS, trip.id)
                }
                if (!isOnline) break
            }
            // Results show up on the way, but not so often that the pages keep reloading.
            if (!isShown && SystemClock.elapsedRealtime() - shownAt > 5_000) {
                notifyDataChanged()
                isShown = true
                shownAt = SystemClock.elapsedRealtime()
            }
        }
        if (!isShown) notifyDataChanged()
        _tripLookup.value = lookup.copy(isRunning = false)
        return isOnline
    }

    /** Whether the weather of a new trip was added, or null if the lookup failed and can be tried again. */
    private suspend fun addWeatherIfWanted(id: String): Boolean? {
        if (!loadSettings().weather) return false
        return runCatching { addWeather(id) }.onFailure { Log.w(TAG, "Could not look up the weather", it) }.getOrNull()
    }

    private suspend fun addWeather(id: String): Boolean {
        val trip = loadTrip(id) ?: return false
        if (trip.weather != null) return false
        return withContext(Dispatchers.IO) { weatherProvider.weatherOf(trip)?.let { store.saveWeather(trip, it) } == true }
    }

    private fun lacksWeather(summary: Trip) = summary.weather == null && (summary.stats?.pointCount ?: 0) > 0

    suspend fun countTripsWithoutWeather(): Int = withContext(Dispatchers.IO) { listTripSummaries().count(::lacksWeather) }

    /** Returns false if it ended early without a connection. */
    private suspend fun addPastWeather(trips: List<Trip>, tries: LookupTries?): Boolean {
        var lookup = WeatherLookup(total = trips.size)
        var failuresInARow = 0
        var isShown = true
        var shownAt = SystemClock.elapsedRealtime()
        for (trip in trips) {
            _weatherLookup.value = lookup
            val result = runCatching { addWeather(trip.id) }
            val error = result.exceptionOrNull()
            if (error != null) Log.w(TAG, "Could not look up the weather of a past trip", error)
            failuresInARow = if (error == null) 0 else failuresInARow + 1
            val isAdded = result.getOrNull() == true
            lookup = lookup.copy(done = lookup.done + 1, added = lookup.added + if (isAdded) 1 else 0)
            if (isAdded) isShown = false
            if (error == null && !isAdded) tries?.foundNothing(LookupTries.Kind.WEATHER, trip.id)
            val stop = when {
                error is WeatherLimitException -> WeatherStop.LIMIT
                failuresInARow >= 3 || (error != null && lookup.done == trips.size && lookup.added == 0) -> WeatherStop.NO_CONNECTION
                else -> null
            }
            if (stop != null) {
                lookup = lookup.copy(stop = stop)
                break
            }
            // Results show up on the way, but not so often that the pages keep reloading.
            if (!isShown && SystemClock.elapsedRealtime() - shownAt > 5_000) {
                notifyDataChanged()
                isShown = true
                shownAt = SystemClock.elapsedRealtime()
            }
            delay(WEATHER_PAUSE_MS)
        }
        if (!isShown) notifyDataChanged()
        _weatherLookup.value = lookup.copy(isRunning = false)
        return lookup.stop != WeatherStop.NO_CONNECTION
    }

    private fun lacksPlaces(summary: Trip) = enricher != null &&
        (summary.etaSeconds == null || summary.startAddress == null || summary.endAddress == null)

    private fun lacksCountries(summary: Trip) = countryDetector != null && summary.countries.isEmpty()

    private fun isIncomplete(summary: Trip) =
        lacksPlaces(summary) || lacksCountries(summary) || (summary.overspeed == null && hasMaxspeedIndex())

    /** Looks up what [summary] is missing. With [names], it also gets a name if it has none. Returns whether the trip changed. */
    private suspend fun enrichPendingTrip(
        summary: Trip,
        names: Boolean = summary.title.isBlank() && summary.triggerSource != TriggerSource.IMPORT,
    ): Boolean {
        val needsMeta = enricher != null && lacksPlaces(summary)
        val needsOverspeed = summary.overspeed == null
        val needsCountries = lacksCountries(summary)
        if (!needsMeta && !needsOverspeed && !needsCountries && !names) return false
        val trip = loadTrip(summary.id) ?: return false
        if (trip.segments.isEmpty() || trip.allPoints.isEmpty()) return false
        var updated = if (needsMeta) enricher.enrich(trip) else trip
        if (needsCountries) updated = applyCountryDetection(updated)
        if (needsOverspeed) updated = analyzeOverspeed(updated)
        if (names) updated = TripNamer.nameUntitled(updated, loadSettings().places)
        return updated != trip && saveLookup(trip, updated)
    }

    private companion object {
        /** Trips for the first map of all roads. Each next one has three times as many. */
        const val FIRST_ROADS = 20

        /** For so long, the map of all roads shows a road as new. */
        const val RECENT_MS = 30L * 24 * 60 * 60 * 1_000

        /** Keeps the up to three places of each trip below the 600 a minute that Open-Meteo allows. */
        const val WEATHER_PAUSE_MS = 350L
        const val TAG = "WheelRepository"
        const val MAXSPEED_INDEX_URL =
            "https://github.com/shennarwp/wheel/releases/download/maxspeed-de-v1/wheel_maxspeed_de.idx.gz"
        const val MAXSPEED_INDEX_SHA256 =
            "e9d2b557a28924aa91ff0072f3b7fd7017d7115b3964be751399950c99ef7707"
    }
}
