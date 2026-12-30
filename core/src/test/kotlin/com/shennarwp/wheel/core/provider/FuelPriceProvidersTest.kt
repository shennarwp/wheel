package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.FuelPrice
import com.shennarwp.wheel.core.model.GeoPoint
import java.io.File
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class FuelPriceProvidersTest {
    private val requests = mutableListOf<String>()

    private fun transport(body: String, status: Int = 200) = HttpTransport {
        requests += it.url
        HttpResponse(status, body)
    }

    private fun ms(time: String) = Instant.parse(time).toEpochMilli()

    @Test
    fun readsGermanStations() {
        val body = """{"ok":true,"license":"CC BY 4.0","status":"ok","stations":[
            {"id":"a","name":"Aral Tankstelle","brand":"ARAL","street":"Ring","place":"Leipzig","lat":51.3,"lng":12.4,"dist":1,
             "diesel":1.999,"e5":1.779,"e10":false,"isOpen":true,"houseNumber":"7","postCode":4103},
            {"id":"b","name":"OEL Schneider","brand":"","street":"Weg 3","place":"Leipzig","lat":51.31,"lng":12.41,"dist":2.5,
             "diesel":null,"e5":1.759,"e10":null,"isOpen":false,"houseNumber":"","postCode":4109}]}"""
        val (aral, other) = TankerkoenigProvider("my key", transport(body)).stationsAround(GeoPoint(51.34567, 12.39999), 40)
        assertEquals("https://creativecommons.tankerkoenig.de/json/list.php?lat=51.346&lng=12.400&rad=25&type=all&sort=dist&apikey=my+key", requests.single())
        assertEquals("ARAL", aral.name)
        assertEquals("Ring 7", aral.street)
        assertEquals("04103 Leipzig", aral.town)
        assertEquals(mapOf(FuelGrade.SUPER_95 to FuelPrice(1.779), FuelGrade.DIESEL to FuelPrice(1.999)), aral.prices)
        assertEquals("OEL Schneider", other.name)
        assertEquals("Weg 3", other.street)
        assertEquals(setOf(FuelGrade.SUPER_95), other.prices.keys)
        assertEquals(false, other.isOpen)
    }

    @Test
    fun passesOnWhatTankerkoenigComplainsAbout() {
        val point = GeoPoint(51.3, 12.4)
        fun problem(body: String, status: Int) =
            assertFailsWith<FuelPriceException> { TankerkoenigProvider("k", transport(body, status)).stationsAround(point, 5) }.message
        assertEquals("apikey nicht angegeben", problem("""{"ok":false,"message":"apikey nicht angegeben"}""", 200))
        assertEquals("HTTP 503", problem("<html>", 503))
    }

    private fun frenchStation(hours: String?, since: String = "2026-12-29T17:18:00+00:00") =
        """{"id":57350004,"geom":{"lon":6.95,"lat":49.2},"adresse":"3 Rue Nationale","cp":"57350","ville":"Spicheren",
           "horaires":${hours?.let { "\"" + it.replace("\"", "\\\"") + "\"" }},"gazole_prix":1.919,"gazole_maj":"2026-10-01T08:00:00+00:00",
           "sp95_prix":null,"sp95_maj":null,"sp98_prix":2.037,"sp98_maj":"$since","e10_prix":1.937,"e10_maj":"$since"}"""

    private fun french(hours: String?, now: String = "2026-12-29T18:00:00Z") =
        FrenchFuelProvider(transport("[${frenchStation(hours)}]")) { ms(now) }.stationsAround(GeoPoint(49.2, 6.9), 10)

    @Test
    fun readsFrenchStationsWithLocalTimesAndWithoutOldPrices() {
        val station = french(null).single()
        assertTrue("where=within_distance%28geom%2C+geom%27POINT%286.900+49.200%29%27%2C+10km%29&select=id,geom," in requests.single(), requests.single())
        assertEquals("", station.name)
        assertEquals("57350 Spicheren", station.town)
        val since = ms("2026-12-29T16:18:00Z")
        assertEquals(mapOf(FuelGrade.SUPER_98 to FuelPrice(2.037, since), FuelGrade.E10 to FuelPrice(1.937, since)), station.prices)
        assertNull(station.isOpen)
        assertTrue(french(null, now = "2027-02-10T12:00:00Z").isEmpty())
    }

    @Test
    fun knowsWhenFrenchStationsAreOpen() {
        // The 29th is a Tuesday. In Paris it is an hour later than here.
        fun week(tuesday: String, automatic: String = "") =
            """{"@automate-24-24":"$automatic","jour":[{"@id":"1","@ferme":""},{"@id":"2",$tuesday}]}"""
        val split = """"@ferme":"","horaire":[{"@ouverture":"07.00","@fermeture":"12.00"},{"@ouverture":"13.30","@fermeture":"19.00"}]"""
        val wholeDay = """"@ferme":"","horaire":{"@ouverture":"00.00","@fermeture":"23.59"}"""
        assertEquals(true, french(week(split), "2026-12-29T17:59:00Z").single().isOpen)
        assertEquals(false, french(week(split), "2026-12-29T18:00:00Z").single().isOpen)
        assertEquals(false, french(week(split), "2026-12-29T11:15:00Z").single().isOpen)
        assertEquals(true, french(week(wholeDay), "2026-12-29T22:59:30Z").single().isOpen)
        assertEquals(false, french(week(""""@ferme":"1"""")).single().isOpen)
        assertEquals(true, french(week(""""@ferme":"1"""", automatic = "1")).single().isOpen)
        assertNull(french(week(""""@ferme":""""")).single().isOpen)
        assertNull(french("""{"@automate-24-24":"","jour":[{"@id":"1","@ferme":"1"},{"@id":"2","@ferme":"1"}]}""").single().isOpen)
    }

    @Test
    fun findsAPlaceByItsName() {
        val body = """{"status":"OK","results":[{"formatted_address":"66111 Saarbrücken, Germany","geometry":{"location":{"lat":49.23,"lng":6.99}}}]}"""
        val place = GoogleGeocodingProvider("k", transport = transport(body)).find("66111 Saarbrücken")!!
        assertEquals(FoundPlace("66111 Saarbrücken, Germany", GeoPoint(49.23, 6.99)), place)
        assertTrue("?address=66111+Saarbr%C3%BCcken&region=de&language=en&key=k" in requests.single(), requests.single())
        assertNull(GoogleGeocodingProvider("k", transport = transport("""{"status":"ZERO_RESULTS","results":[]}""")).find("xyz"))
    }

    private val stationList = """# id, latitude, longitude, name, street, town, hours
n1\t49.47959\t6.36620\tShell\tSchengerwis 1\t5439 Remerschen\t
n2\t49.55000\t6.36500\tAral\t\tRemich\t360-1320,360-1320,360-1320,360-1320,360-1320,closed,420-1320
n3\t50.18197\t6.02242\tQ8\t\tHuldange\t0-1440
""".replace("\\t", "\t")

    private fun pricePage(vararg rows: String) = "<table><thead><tr>" +
        listOf("date", "super-98", "super-95", "diesel", "heating-oil", "heating-oil-ls", "vat").joinToString("") { "<th class=\"prices__$it\">\n $it </th>" } +
        "</tr></thead><tbody>" + rows.joinToString("") { row -> "<tr>\n" + row.split(' ').joinToString("\n") { "<td>$it</td>" } + "\n</tr>" } + "</tbody></table>"

    private val pricesOfDecember = pricePage(
        "31/12/2026 1.800 1.700 1.900 - 1.3 TVAC",
        "31/12/2026 1.5385 1.4530 1.6239 - 1.1 HTVA",
        "22/12/2026 1.702 1.583 1.745 - 1.234 TVAC",
        "22/12/2026 1.4547 1.3530 1.4915 - 1.0825 HTVA",
        "19/12/2026 1.677 1.558 1.745 - 1.234 TVAC",
    )

    private fun luxembourg(now: String, page: String = pricesOfDecember, cache: File? = null) =
        LuxembourgFuelProvider({ stationList }, cache, transport(page)) { ms(now) }.stationsAround(GeoPoint(49.5, 6.36), 10)

    @Test
    fun givesTheStationsInLuxembourgTheMaximumPricesOfTheDay() {
        val (shell, aral) = luxembourg("2026-12-30T12:00:00Z")
        val since = ms("2026-12-21T23:00:00Z")
        assertEquals(
            mapOf(FuelGrade.SUPER_98 to FuelPrice(1.702, since, true), FuelGrade.E10 to FuelPrice(1.583, since, true), FuelGrade.DIESEL to FuelPrice(1.745, since, true)),
            shell.prices,
        )
        assertEquals(listOf("lu-n1", "Shell", "Schengerwis 1", "5439 Remerschen"), listOf(shell.id, shell.name, shell.street, shell.town))
        assertNull(shell.isOpen)
        assertEquals(true, aral.isOpen)
        // The new prices apply from midnight in Luxembourg, which is an hour earlier here. The station has closed by then.
        val (_, later) = luxembourg("2026-12-30T23:00:00Z")
        assertEquals(1.7, later.prices.getValue(FuelGrade.E10).perLiter)
        assertEquals(false, later.isOpen)
        assertEquals(false, luxembourg("2027-01-02T12:00:00Z")[1].isOpen)
    }

    @Test
    fun loadsTheMaximumPricesOnceADayAndOnlyNearLuxembourg() {
        val cache = File.createTempFile("prices", ".txt").apply { deleteOnExit() }
        val first = luxembourg("2026-12-30T12:00:00Z", cache = cache)
        assertEquals(first, luxembourg("2026-12-30T12:00:00Z", cache = cache))
        assertEquals(1, requests.size)
        assertEquals(1.7, luxembourg("2026-12-31T12:00:00Z", cache = cache)[0].prices.getValue(FuelGrade.E10).perLiter)
        assertEquals(2, requests.size)
        assertTrue(LuxembourgFuelProvider({ stationList }, null, transport("")).stationsAround(GeoPoint(49.24, 6.99), 25).isEmpty())
        assertEquals(2, requests.size)
    }

    @Test
    fun showsNoMaximumPricesFromAPageThatHasChanged() {
        val now = "2026-12-30T12:00:00Z"
        for (page in listOf("<html></html>", pricesOfDecember.replace("prices__super-95", "prices__other"), pricePage("22/12/2026 170.2 158.3 174.5 - 123.4 TVAC"))) {
            assertFailsWith<FuelPriceException> { luxembourg(now, page) }
        }
    }
}
