package com.shennarwp.wheel.data

import android.os.SystemClock
import android.util.Log
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.provider.GoogleGeocodingProvider
import com.shennarwp.wheel.core.provider.GoogleRoutesProvider
import com.shennarwp.wheel.core.provider.OpenMeteoProvider
import com.shennarwp.wheel.core.provider.WeatherLimitException
import com.shennarwp.wheel.core.recording.CountryDetector
import com.shennarwp.wheel.core.recording.LookupTries
import com.shennarwp.wheel.core.recording.TripEnricher
import com.shennarwp.wheel.core.recording.TripNamer
import com.shennarwp.wheel.core.storage.TripStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

/** Looks up addresses, ETAs, countries, speed limits and the weather of trips. */
class TripLookups(
    private val repository: WheelRepository,
    private val store: TripStore,
    private val speedLimits: SpeedLimits,
    mapsApiKey: String,
    private val countries: () -> CountryDetector?,
) {
    private val countryDetector get() = countries()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val missingMutex = Mutex()
    private val enricher: TripEnricher? = if (mapsApiKey.isNotBlank()) {
        TripEnricher(
            routingProvider = GoogleRoutesProvider(mapsApiKey),
            geocodingProvider = GoogleGeocodingProvider(mapsApiKey),
        )
    } else {
        null
    }

    /** Whether addresses and ETAs can be looked up. */
    val isAvailable: Boolean get() = enricher != null

    private val _details = MutableStateFlow<TripLookup?>(null)

    /** The lookup that is running or ran last since the app started. */
    val details: StateFlow<TripLookup?> = _details.asStateFlow()
    private val weatherProvider = OpenMeteoProvider()
    private val _weather = MutableStateFlow<WeatherLookup?>(null)

    /** The lookup of missing weather that is running or ran last since the app started. */
    val weather: StateFlow<WeatherLookup?> = _weather.asStateFlow()
    private val _isRunning = MutableStateFlow(false)

    /** Whether [lookUpMissing] is at work, with [details] first and [weather] after that. */
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lookingUp = MutableStateFlow(emptySet<String>())

    /** The ids of recorded trips whose details are being looked up. */
    val lookingUp: StateFlow<Set<String>> = _lookingUp.asStateFlow()

    /** Looks up the details of a trip that was just recorded, and names it after its route. Returns whether nothing is missing. */
    suspend fun lookUpRecordedTrip(id: String): Boolean = withContext(Dispatchers.IO) {
        _lookingUp.update { it + id }
        try {
            val trip = repository.loadTrip(id) ?: return@withContext true
            if (enrichPendingTrip(trip)) repository.notifyDataChanged()
            val weatherAdded = addWeatherIfWanted(id)
            if (weatherAdded == true) repository.notifyDataChanged()
            weatherAdded != null && repository.loadTrip(id)?.let(::isIncomplete) != true
        } finally {
            _lookingUp.update { it - id }
        }
    }

    /** Looks up the addresses, speed limits and weather of trips that were cut or joined. Goes on when the calling screen closes. */
    fun lookUpChanged(trips: List<Trip>) {
        scope.launch {
            runCatching { if (trips.count { enrichPendingTrip(it, names = it.title.isBlank()) } > 0) repository.notifyDataChanged() }
                .onFailure { Log.w(TAG, "Could not look up the changed trips", it) }
            if (trips.count { addWeatherIfWanted(it.id) == true } > 0) repository.notifyDataChanged()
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

    /** Checks every trip that was not checked yet against the speed limits, after they were downloaded. */
    suspend fun analyzePendingOverspeed() {
        if (!speedLimits.isDownloaded()) return
        val summaries = repository.listTripSummaries()
        var changed = false
        for (summary in summaries) {
            if (summary.overspeed != null) continue
            val trip = repository.loadTrip(summary.id) ?: continue
            if (trip.segments.isEmpty()) continue
            val updated = speedLimits.analyze(trip)
            if (updated != trip && saveLookup(trip, updated)) changed = true
        }
        if (changed) repository.notifyDataChanged()
    }

    private suspend fun saveLookup(before: Trip, updated: Trip): Boolean =
        withContext(Dispatchers.IO) { store.saveIfUnchanged(before, updated) }

    /** How many trips lack an address, an ETA or anything else that can be looked up. */
    suspend fun countIncompleteTrips(): Int = withContext(Dispatchers.IO) { repository.listTripSummaries().count(::isIncomplete) }

    /** Looks up what trips are missing, and their weather if wanted. Goes on when the calling screen closes, because many trips can take minutes. */
    fun lookUpMissing() {
        scope.launch { lookUpMissing(null) }
    }

    /** Like [lookUpMissing], but quietly and without the trips that were tried in vain. Returns whether the connection lasted. */
    suspend fun lookUpMissingDaily(automatic: AutomaticLookup): Boolean = withContext(Dispatchers.IO) {
        lookUpMissing(automatic).also {
            if (!missingMutex.isLocked) {
                _details.value = null
                _weather.value = null
            }
        }
    }

    private suspend fun lookUpMissing(automatic: AutomaticLookup?): Boolean = missingMutex.withLock {
        _isRunning.value = true
        try {
            // The recorder looks up its last trip itself.
            fun trips(all: List<Trip>, kind: LookupTries.Kind, isMissing: (Trip) -> Boolean) =
                all.filter { isMissing(it) && it.id !in _lookingUp.value && automatic?.tries?.isWorthIt(kind, it.id) != false }
            _weather.value = null
            var isDone = lookUpDetails(trips(repository.listTripSummaries(), LookupTries.Kind.DETAILS, ::isIncomplete), automatic)
            if (isDone && repository.loadSettings().weather) {
                isDone = addPastWeather(trips(repository.listTripSummaries(), LookupTries.Kind.WEATHER, ::lacksWeather), automatic?.tries)
            }
            isDone
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not look up what trips are missing", error)
            _details.update { it?.copy(isRunning = false) }
            _weather.update { it?.copy(isRunning = false) }
            false
        } finally {
            _isRunning.value = false
        }
    }

    /** Returns false if an [automatic] lookup ended early without a connection. */
    private suspend fun lookUpDetails(trips: List<Trip>, automatic: AutomaticLookup?): Boolean {
        var lookup = TripLookup(total = trips.size)
        var isOnline = true
        var isShown = true
        var shownAt = SystemClock.elapsedRealtime()
        for (trip in trips) {
            _details.value = lookup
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
                repository.notifyDataChanged()
                isShown = true
                shownAt = SystemClock.elapsedRealtime()
            }
        }
        if (!isShown) repository.notifyDataChanged()
        _details.value = lookup.copy(isRunning = false)
        return isOnline
    }

    /** Whether the weather of a new trip was added, or null if the lookup failed and can be tried again. */
    private suspend fun addWeatherIfWanted(id: String): Boolean? {
        if (!repository.loadSettings().weather) return false
        return runCatching { addWeather(id) }.onFailure { Log.w(TAG, "Could not look up the weather", it) }.getOrNull()
    }

    private suspend fun addWeather(id: String): Boolean {
        val trip = repository.loadTrip(id) ?: return false
        if (trip.weather != null) return false
        return withContext(Dispatchers.IO) { weatherProvider.weatherOf(trip)?.let { store.saveWeather(trip, it) } == true }
    }

    private fun lacksWeather(summary: Trip) = summary.weather == null && (summary.stats?.pointCount ?: 0) > 0

    suspend fun countTripsWithoutWeather(): Int = withContext(Dispatchers.IO) { repository.listTripSummaries().count(::lacksWeather) }

    /** Returns false if it ended early without a connection. */
    private suspend fun addPastWeather(trips: List<Trip>, tries: LookupTries?): Boolean {
        var lookup = WeatherLookup(total = trips.size)
        var failuresInARow = 0
        var isShown = true
        var shownAt = SystemClock.elapsedRealtime()
        for (trip in trips) {
            _weather.value = lookup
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
                repository.notifyDataChanged()
                isShown = true
                shownAt = SystemClock.elapsedRealtime()
            }
            delay(WEATHER_PAUSE_MS)
        }
        if (!isShown) repository.notifyDataChanged()
        _weather.value = lookup.copy(isRunning = false)
        return lookup.stop != WeatherStop.NO_CONNECTION
    }

    private fun lacksPlaces(summary: Trip) = enricher != null &&
        (summary.etaSeconds == null || summary.startAddress == null || summary.endAddress == null)

    private fun lacksCountries(summary: Trip) = countryDetector != null && summary.countries.isEmpty()

    private fun isIncomplete(summary: Trip) =
        lacksPlaces(summary) || lacksCountries(summary) || (summary.overspeed == null && speedLimits.isDownloaded())

    /** Looks up what [summary] is missing. With [names], it also gets a name if it has none. Returns whether the trip changed. */
    private suspend fun enrichPendingTrip(
        summary: Trip,
        names: Boolean = summary.title.isBlank() && summary.triggerSource != TriggerSource.IMPORT,
    ): Boolean {
        val needsMeta = enricher != null && lacksPlaces(summary)
        val needsOverspeed = summary.overspeed == null
        val needsCountries = lacksCountries(summary)
        if (!needsMeta && !needsOverspeed && !needsCountries && !names) return false
        val trip = repository.loadTrip(summary.id) ?: return false
        if (trip.segments.isEmpty() || trip.allPoints.isEmpty()) return false
        var updated = if (needsMeta) enricher.enrich(trip) else trip
        if (needsCountries) updated = applyCountryDetection(updated)
        if (needsOverspeed) updated = speedLimits.analyze(updated)
        if (names) updated = TripNamer.nameUntitled(updated, repository.loadSettings().places)
        return updated != trip && saveLookup(trip, updated)
    }

    private companion object {
        /** Keeps the up to three places of each trip below the 600 a minute that Open-Meteo allows. */
        const val WEATHER_PAUSE_MS = 350L
        const val TAG = "TripLookups"
    }
}
