package com.shennarwp.wheel.data

import android.os.SystemClock
import android.util.Log
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.FuelStation
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.provider.EtaEstimate
import com.shennarwp.wheel.core.provider.FoundPlace
import com.shennarwp.wheel.core.provider.FrenchFuelProvider
import com.shennarwp.wheel.core.provider.FuelPriceException
import com.shennarwp.wheel.core.provider.GoogleGeocodingProvider
import com.shennarwp.wheel.core.provider.GoogleRoutesProvider
import com.shennarwp.wheel.core.provider.LuxembourgFuelProvider
import com.shennarwp.wheel.core.provider.MapsProviderException
import com.shennarwp.wheel.core.provider.TankerkoenigProvider
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The stations around a place, what the user should know about them, and when the oldest of them were looked up, apart from maximum prices, which apply for days. */
data class FoundStations(val stations: List<FuelStation>, val notes: List<String>, val loadedUtcMs: Long?)

/**
 * Looks up fuel prices in Germany, France and Luxembourg, only when the user asks for them. What was found is kept for a few
 * minutes, so that going back to the page or to a smaller radius needs no new request.
 */
class FuelPriceFinder(
    private val countriesAround: suspend (GeoPoint, Int) -> Set<String>,
    tankerkoenigKey: String,
    luxembourg: LuxembourgFuelProvider,
    private val geocoder: GoogleGeocodingProvider?,
    private val routes: GoogleRoutesProvider?,
) {
    private val ways = ConcurrentHashMap<Pair<GeoPoint, GeoPoint>, EtaEstimate>()

    private val german = tankerkoenigKey.takeIf { it.isNotBlank() }?.let(::TankerkoenigProvider)
    private val french = FrenchFuelProvider()
    private val germany = Source("Germany") { point, radiusKm -> german!!.stationsAround(point, radiusKm) }
    private val france = Source("France", request = french::stationsAround)
    private val luxembourg = Source("Luxembourg", isLive = false, luxembourg::stationsAround)

    /** With [isRefresh], only prices of the last minute are not looked up again. The German service allows one request a minute. */
    suspend fun find(point: GeoPoint, radiusKm: Int, isRefresh: Boolean): FoundStations = withContext(Dispatchers.IO) {
        coroutineScope {
            val countries = countriesAround(point, radiusKm)
            val sources = listOfNotNull(germany.takeIf { "DE" in countries && german != null }, france.takeIf { "FR" in countries }, luxembourg.takeIf { "LU" in countries })
            val answers = sources.map { async { it.stations(point, radiusKm, if (isRefresh) REFRESH_MS else KEEP_MS) } }.map { it.await() }
            val notes = buildList {
                if ("DE" in countries && german == null) add("This version of Wheel has no key for the prices in Germany.")
                addAll(answers.mapNotNull { it.problem })
                if (countries.none { it in Covered }) add("Prices are only available in Germany, France and Luxembourg.")
            }
            FoundStations(answers.flatMap { it.stations }, notes, answers.mapNotNull { it.loadedUtcMs }.minOrNull())
        }
    }

    /** Null if there is no such place. Fails without a connection. */
    suspend fun place(text: String): FoundPlace? = withContext(Dispatchers.IO) {
        checkNotNull(geocoder) { "No key for the search" }.find(text)
    }

    /** The way by road, asked for once. Null without a connection or a key, or once the daily limit of the key is reached. */
    suspend fun way(from: GeoPoint, to: GeoPoint): EtaEstimate? = withContext(Dispatchers.IO) {
        ways[from to to] ?: try {
            routes?.way(from, to)?.takeIf { it.distanceMeters != null }?.also { ways[from to to] = it }
        } catch (error: MapsProviderException) {
            Log.w("FuelPriceFinder", "Could not look up the way to a station", error)
            null
        }
    }

    private class Answer(val stations: List<FuelStation>, val loadedUtcMs: Long? = null, val problem: String? = null)

    /** One of the services, with its last answer. */
    private class Source(private val country: String, private val isLive: Boolean = true, private val request: (GeoPoint, Int) -> List<FuelStation>) {
        private class Loaded(val point: GeoPoint, val radiusKm: Int, val atMs: Long, val answer: Answer)

        private val mutex = Mutex()
        private var last: Loaded? = null

        suspend fun stations(point: GeoPoint, radiusKm: Int, maxAgeMs: Long): Answer = mutex.withLock {
            val now = SystemClock.elapsedRealtime()
            last?.takeIf { now - it.atMs < maxAgeMs && covers(it, point, radiusKm) }?.let { return it.answer }
            // Larger than needed, so that the next step up needs no new request.
            val radius = maxOf(radiusKm, MIN_RADIUS_KM)
            try {
                val answer = Answer(request(point, radius), if (isLive) System.currentTimeMillis() else null)
                last = Loaded(point, radius, now, answer)
                answer
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // The message of a failed connection can contain the address with the key.
                Log.w("FuelPriceFinder", "No prices for $country: ${error.javaClass.simpleName}")
                val reason = if (error is FuelPriceException) "The service says: ${error.message}" else "Check your internet connection."
                Answer(emptyList(), problem = "Could not get the prices for $country. $reason")
            }
        }

        private fun covers(loaded: Loaded, point: GeoPoint, radiusKm: Int): Boolean {
            val distance = Geodesic.distanceMeters(loaded.point, point)
            return distance < SAME_PLACE_METERS && radiusKm <= loaded.radiusKm || distance / 1_000 + radiusKm <= loaded.radiusKm
        }
    }

    private companion object {
        const val REFRESH_MS = 60_000L
        const val KEEP_MS = 5 * 60_000L
        const val MIN_RADIUS_KM = 10
        const val SAME_PLACE_METERS = 300.0
        val Covered = setOf("DE", "FR", "LU")
    }
}
