package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.recording.TripEnricher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeTransport(
    private val handler: (HttpRequest) -> HttpResponse,
) : HttpTransport {
    val requests = mutableListOf<HttpRequest>()

    override fun execute(request: HttpRequest): HttpResponse {
        requests.add(request)
        return handler(request)
    }
}

class GoogleRoutesProviderTest {
    private val origin = GeoPoint(52.52, 13.405)
    private val destination = GeoPoint(52.515, 13.410)

    @Test
    fun computesEtaWithTrafficAwareRouteAndFutureDepartureTime(): Unit = runBlocking {
        val transport = FakeTransport {
            HttpResponse(200, """{"routes":[{"duration":"402.4s","distanceMeters":1197}]}""")
        }
        val now = 1_700_000_000_000L
        val provider = GoogleRoutesProvider(
            apiKey = "test-key",
            endpointUrl = "https://routes.test/computeRoutes",
            transport = transport,
            nowProvider = { now },
        )

        val eta = provider.estimateEta(origin, destination, departureUtcMs = now + 60_000)

        val estimate = assertNotNull(eta)
        assertEquals(403, estimate.durationSeconds)
        assertEquals(1197.0, estimate.distanceMeters)
        assertEquals(GOOGLE_ROUTES_SOURCE, estimate.source)

        val request = transport.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://routes.test/computeRoutes", request.url)
        assertEquals("test-key", request.headers["X-Goog-Api-Key"])
        assertEquals("routes.duration,routes.distanceMeters", request.headers["X-Goog-FieldMask"])
        val body = Json.parseToJsonElement(request.body!!) as JsonObject
        assertEquals("\"DRIVE\"", body["travelMode"].toString())
        assertEquals("\"TRAFFIC_AWARE\"", body["routingPreference"].toString())
        assertEquals("2023-11-14T22:14:20Z", body["departureTime"]!!.jsonPrimitive.content)
    }

    @Test
    fun findsTheWayWithoutTraffic() {
        val transport = FakeTransport { HttpResponse(200, """{"routes":[{"duration":"360s","distanceMeters":2100}]}""") }
        val way = assertNotNull(GoogleRoutesProvider(apiKey = "test-key", transport = transport).way(origin, destination))
        assertEquals(2100.0, way.distanceMeters)
        assertEquals(360, way.durationSeconds)
        val body = Json.parseToJsonElement(transport.requests.single().body!!) as JsonObject
        assertEquals("TRAFFIC_UNAWARE", body["routingPreference"]!!.jsonPrimitive.content)
        assertEquals(null, body["departureTime"])
    }

    @Test
    fun asksForTheSameTimeOfTheWeekForOlderTrips(): Unit = runBlocking {
        val transport = FakeTransport { HttpResponse(200, """{"routes":[{"duration":"60s"}]}""") }
        val provider = GoogleRoutesProvider(
            apiKey = "test-key",
            endpointUrl = "https://routes.test/computeRoutes",
            transport = transport,
            nowProvider = { Instant.parse("2026-12-23T19:00:00Z").toEpochMilli() },
            zone = ZoneId.of("Europe/Berlin"),
        )
        suspend fun departureFor(start: String): String {
            provider.estimateEta(origin, destination, Instant.parse(start).toEpochMilli())
            val body = Json.parseToJsonElement(transport.requests.last().body!!) as JsonObject
            return body["departureTime"]!!.jsonPrimitive.content
        }

        // A Tuesday at 16:07 in winter, and one at the same local time in summer.
        assertEquals("2026-12-29T15:07:02Z", departureFor("2026-03-24T15:07:02Z"))
        assertEquals("2026-12-29T15:07:02Z", departureFor("2026-06-23T14:07:02Z"))
        assertEquals("2026-12-23T19:30:00Z", departureFor("2026-12-16T19:30:00Z"))
    }

    @Test
    fun omitsPastDepartureTimeForDriveRoutes(): Unit = runBlocking {
        val transport = FakeTransport { HttpResponse(200, """{"routes":[{"duration":"60s"}]}""") }
        val now = 1_700_000_000_000L
        val provider = GoogleRoutesProvider(
            apiKey = "test-key",
            endpointUrl = "https://routes.test/computeRoutes",
            transport = transport,
            nowProvider = { now },
        )

        provider.estimateEta(origin, destination, departureUtcMs = now - 60_000)

        val body = Json.parseToJsonElement(transport.requests.single().body!!) as JsonObject
        assertFalse(body.containsKey("departureTime"))
    }

    @Test
    fun returnsNullWhenNoRouteAndThrowsOnErrors(): Unit = runBlocking {
        val emptyProvider = GoogleRoutesProvider(
            apiKey = "k",
            endpointUrl = "https://routes.test/computeRoutes",
            transport = FakeTransport { HttpResponse(200, """{"routes":[]}""") },
        )
        assertNull(emptyProvider.estimateEta(origin, destination, 0L))

        val errorProvider = GoogleRoutesProvider(
            apiKey = "k",
            endpointUrl = "https://routes.test/computeRoutes",
            transport = FakeTransport { HttpResponse(403, """{"error":{"message":"blocked"}}""") },
        )
        assertFailsWith<MapsProviderException> {
            errorProvider.estimateEta(origin, destination, 0L)
        }

        val badJsonProvider = GoogleRoutesProvider(
            apiKey = "k",
            endpointUrl = "https://routes.test/computeRoutes",
            transport = FakeTransport { HttpResponse(200, "not json") },
        )
        assertFailsWith<MapsProviderException> {
            badJsonProvider.estimateEta(origin, destination, 0L)
        }
    }
}

class GoogleGeocodingProviderTest {
    private val point = GeoPoint(52.52, 13.405)

    @Test
    fun reverseGeocodesAddressAndCountry(): Unit = runBlocking {
        val transport = FakeTransport {
            HttpResponse(
                200,
                """
                {
                  "status": "OK",
                  "results": [
                    {
                      "formatted_address": "Rosa-Luxemburg-Straße 41, 10178 Berlin, Germany",
                      "address_components": [
                        {"short_name": "Berlin", "long_name": "Berlin", "types": ["locality"]},
                        {"short_name": "DE", "long_name": "Germany", "types": ["country", "political"]}
                      ]
                    }
                  ]
                }
                """.trimIndent(),
            )
        }
        val provider = GoogleGeocodingProvider(
            apiKey = "geo-key",
            endpointUrl = "https://geo.test/json",
            transport = transport,
        )

        val result = assertNotNull(provider.reverseGeocode(point))

        assertEquals("Rosa-Luxemburg-Straße 41, 10178 Berlin, Germany", result.address)
        assertEquals("DE", result.countryCode)
        val request = transport.requests.single()
        assertEquals("GET", request.method)
        assertTrue(request.url.startsWith("https://geo.test/json?latlng=52.5200000,13.4050000"))
        assertTrue(request.url.contains("key=geo-key"))
        assertNull(request.body)
    }

    @Test
    fun handlesZeroResultsAndApiErrors(): Unit = runBlocking {
        val zero = GoogleGeocodingProvider(
            apiKey = "k",
            endpointUrl = "https://geo.test/json",
            transport = FakeTransport { HttpResponse(200, """{"status":"ZERO_RESULTS","results":[]}""") },
        )
        assertNull(zero.reverseGeocode(point))

        val denied = GoogleGeocodingProvider(
            apiKey = "k",
            endpointUrl = "https://geo.test/json",
            transport = FakeTransport {
                HttpResponse(200, """{"status":"REQUEST_DENIED","error_message":"nope"}""")
            },
        )
        assertFailsWith<MapsProviderException> { denied.reverseGeocode(point) }

        val httpError = GoogleGeocodingProvider(
            apiKey = "k",
            endpointUrl = "https://geo.test/json",
            transport = FakeTransport { HttpResponse(500, "oops") },
        )
        assertFailsWith<MapsProviderException> { httpError.reverseGeocode(point) }
    }
}

private class FakeGeocoder(
    private val result: ReverseGeocodeResult? = null,
    private val error: Throwable? = null,
) : GeocodingProvider {
    val calls = mutableListOf<GeoPoint>()

    override suspend fun reverseGeocode(point: GeoPoint): ReverseGeocodeResult? {
        calls.add(point)
        if (error != null) throw error
        return result
    }
}

private class FakeRouter(
    private val eta: EtaEstimate? = null,
    private val error: Throwable? = null,
) : RoutingProvider {
    val calls = mutableListOf<Triple<GeoPoint, GeoPoint, Long>>()

    override suspend fun estimateEta(origin: GeoPoint, destination: GeoPoint, departureUtcMs: Long): EtaEstimate? {
        calls.add(Triple(origin, destination, departureUtcMs))
        if (error != null) throw error
        return eta
    }
}

class TripEnricherTest {
    private val startPoint = point(1_700_000_000.0, eastMeters = 0.0, provider = null)
    private val endPoint = point(1_700_000_600.0, eastMeters = 5_000.0, provider = null)

    private fun sampleTrip(
        startAddress: String? = null,
        endAddress: String? = null,
        etaSeconds: Int? = null,
        segments: List<TrackSegment> = listOf(TrackSegment(listOf(startPoint, endPoint))),
    ) = Trip(
        id = "enrich-1",
        startUtcMs = 1_700_000_000_000L,
        segments = segments,
        startAddress = startAddress,
        endAddress = endAddress,
        etaSeconds = etaSeconds,
    )

    @Test
    fun fillsAddressesCountriesAndEta() = runBlocking {
        val geocoder = FakeGeocoder(ReverseGeocodeResult("Berlin", "DE"))
        val router = FakeRouter(EtaEstimate(600, 5000.0, GOOGLE_ROUTES_SOURCE))
        val enricher = TripEnricher(router, geocoder)

        val enriched = enricher.enrich(sampleTrip())

        assertEquals("Berlin", enriched.startAddress)
        assertEquals("Berlin", enriched.endAddress)
        assertEquals(listOf("DE"), enriched.countries)
        assertEquals(600, enriched.etaSeconds)
        assertEquals(GOOGLE_ROUTES_SOURCE, enriched.etaSource)
        assertEquals(2, geocoder.calls.size)
        val routeCall = router.calls.single()
        assertEquals(startPoint.geoPoint, routeCall.first)
        assertEquals(endPoint.geoPoint, routeCall.second)
        assertEquals(1_700_000_000_000L, routeCall.third)
    }

    @Test
    fun geocodesDistinctStartAndEndAndDedupesCountries() = runBlocking {
        var call = 0
        val geocoder = object : GeocodingProvider {
            override suspend fun reverseGeocode(point: GeoPoint): ReverseGeocodeResult {
                call++
                return if (call == 1) {
                    ReverseGeocodeResult("Start DE", "DE")
                } else {
                    ReverseGeocodeResult("End AT", "AT")
                }
            }
        }
        val enricher = TripEnricher(routingProvider = null, geocodingProvider = geocoder)

        val enriched = enricher.enrich(sampleTrip())

        assertEquals("Start DE", enriched.startAddress)
        assertEquals("End AT", enriched.endAddress)
        assertEquals(listOf("DE", "AT"), enriched.countries)
        assertEquals(2, call)
        assertNull(enriched.etaSeconds)
    }

    @Test
    fun skipsAlreadyPopulatedFieldsAndSwallowsProviderErrors() = runBlocking {
        val geocoder = FakeGeocoder(error = RuntimeException("offline"))
        val router = FakeRouter(error = RuntimeException("offline"))
        val enricher = TripEnricher(router, geocoder)

        val unchanged = enricher.enrich(sampleTrip())
        assertNull(unchanged.startAddress)
        assertNull(unchanged.etaSeconds)
        assertEquals(2, geocoder.calls.size)
        assertEquals(1, router.calls.size)

        val already = sampleTrip(startAddress = "A", endAddress = "B", etaSeconds = 123)
            .copy(countries = listOf("DE"))
        val populatedGeocoder = FakeGeocoder(ReverseGeocodeResult("Other", "FR"))
        val populatedRouter = FakeRouter(EtaEstimate(999))
        val populatedEnricher = TripEnricher(populatedRouter, populatedGeocoder)

        val unchangedAlready = populatedEnricher.enrich(already)
        assertEquals(already, unchangedAlready)
        assertTrue(populatedGeocoder.calls.isEmpty())
        assertTrue(populatedRouter.calls.isEmpty())
    }

    @Test
    fun emptyTripIsReturnedWithoutProviderCalls() = runBlocking {
        val geocoder = FakeGeocoder(ReverseGeocodeResult("x", "DE"))
        val router = FakeRouter(EtaEstimate(1))
        val enricher = TripEnricher(router, geocoder)

        val trip = sampleTrip(segments = emptyList())
        assertEquals(trip, enricher.enrich(trip))
        assertTrue(geocoder.calls.isEmpty())
        assertTrue(router.calls.isEmpty())
    }

    @Test
    fun sameStartAndEndPointReusesStartAddress() = runBlocking {
        val geocoder = FakeGeocoder(ReverseGeocodeResult("Berlin", "DE"))
        val enricher = TripEnricher(null, geocoder)
        val samePlaceTrip = Trip(
            id = "same",
            startUtcMs = 1_700_000_000_000L,
            segments = listOf(TrackSegment(listOf(startPoint, startPoint))),
        )

        val enriched = enricher.enrich(samePlaceTrip)

        assertEquals("Berlin", enriched.startAddress)
        assertEquals("Berlin", enriched.endAddress)
        assertEquals(listOf("DE"), enriched.countries)
        assertEquals(1, geocoder.calls.size)
        assertEquals(0.0, Geodesic.distanceMeters(startPoint.geoPoint, startPoint.geoPoint), 1e-9)
    }
}
