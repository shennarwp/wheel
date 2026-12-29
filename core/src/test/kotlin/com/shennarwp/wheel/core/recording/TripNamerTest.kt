package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.at
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TripNamerTest {
    private val start = GeoPoint(48.1, 11.5)
    private val end = GeoPoint(48.2, 11.6)

    private fun name(from: String?, to: String?, vararg places: NamedPlace): String? =
        TripNamer.name(Trip(id = "a", startUtcMs = 0, startAddress = from, endAddress = to), start, end, places.toList())

    @Test
    fun namesTripsByHowFarApartTheirEndsAre() {
        val munich = "Leopoldstraße 12, 80802 München, Germany"
        assertEquals("Leopoldstraße → Karlsplatz", name(munich, "Karlsplatz 3a, 80335 München, Germany"))
        assertEquals("München → Augsburg", name(munich, "Bahnhofstraße 1-3, 86150 Augsburg, Germany"))
        assertEquals("München, DE → Salzburg, AT", name(munich, "Getreidegasse 9, 5020 Salzburg, Austria"))
        assertNull(name(munich, null))
    }

    @Test
    fun putsNamedPlacesFirst() {
        val munich = "Leopoldstraße 12, 80802 München, Germany"
        // About 45 and 60 metres north of the start.
        val home = NamedPlace("1", "Home", GeoPoint(48.10040, 11.5))
        val far = NamedPlace("2", "Garage", GeoPoint(48.10054, 11.5))
        assertEquals("Home → Salzburg, AT", name(munich, "Getreidegasse 9, 5020 Salzburg, Austria", far, home))
        assertEquals("Leopoldstraße → Leopoldstraße", name(munich, munich, far))
        assertEquals("Garage", listOf(far.copy(radiusMeters = 100)).at(start)?.name)
        assertEquals("Home → Work", name(null, null, home, NamedPlace("3", "Work", end)))
    }

    @Test
    fun keepsStreetsAndPlacesOutOfPublicNames() {
        val munich = "Leopoldstraße 12, 80802 München, Germany"
        fun name(title: String, to: String?) = TripNamer.publicName(Trip(id = "a", startUtcMs = 0, title = title, startAddress = munich, endAddress = to))
        assertEquals("München", name("Leopoldstraße → Karlsplatz", "Karlsplatz 3a, 80335 München, Germany"))
        assertEquals("München → Augsburg", name("Home → Augsburg", "Bahnhofstraße 1-3, 86150 Augsburg, Germany"))
        assertEquals("München, DE → Salzburg, AT", name("", "Getreidegasse 9, 5020 Salzburg, Austria"))
        assertEquals("Ski trip", name("Ski trip", "Getreidegasse 9, 5020 Salzburg, Austria"))
        assertNull(name("Home → Work", null))
    }

    @Test
    fun namesOnlyUntitledTrips() {
        val trip = Trip(id = "a", startUtcMs = 0, startAddress = "A-Weg 1, 80802 München, Germany", endAddress = "B-Weg 1, 80802 München, Germany")
        assertEquals("A-Weg → B-Weg", TripNamer.nameUntitled(trip, emptyList()).title)
        assertEquals("Holiday", TripNamer.nameUntitled(trip.copy(title = "Holiday"), emptyList()).title)
        assertEquals("", TripNamer.nameUntitled(trip.copy(endAddress = null), emptyList()).title)
    }

    @Test
    fun readsAddressesOfManyCountries() {
        fun check(address: String, street: String?, city: String?, country: String?) =
            assertEquals(AddressParts(street, city, country), AddressParts.of(address), address)
        check("Rosa-Luxemburg-Straße 41, 10178 Berlin, Germany", "Rosa-Luxemburg-Straße", "Berlin", "DE")
        check("Str. des 17. Juni 135, 10623 Berlin, Germany", "Str. des 17. Juni", "Berlin", "DE")
        check("Hauptstr. 12 b, 60311 Frankfurt am Main, Germany", "Hauptstr.", "Frankfurt am Main", "DE")
        check("Q7 24, 68161 Mannheim, Germany", "Q7 24", "Mannheim", "DE")
        check("A 8, 85258 Weichs, Germany", "A 8", "Weichs", "DE")
        check("12 Rue de Rivoli, 75004 Paris, France", "Rue de Rivoli", "Paris", "FR")
        check("Jl. Pemuda No.33, Embong Kaliasin, Kec. Genteng, Kota SBY, Jawa Timur 60271, Indonesia", "Jl. Pemuda No.33", "Surabaya", "ID")
        check("Jl. Raya 5, Kec. Lawang, Kabupaten Malang, Jawa Timur, 65211, Indonesia", "Jl. Raya", "Malang", "ID")
        check("Jl. Raya 5, Surabaya, East Java, Indonesia", "Jl. Raya", "Surabaya", "ID")
        check("Damrak 1, 1012 LG Amsterdam, Netherlands", "Damrak", "Amsterdam", "NL")
        check("Via del Corso 18, 00186 Roma RM, Italy", "Via del Corso", "Roma", "IT")
        check("Bahnhofstrasse 1, 8001 Zürich, Switzerland", "Bahnhofstrasse", "Zürich", "CH")
        check("Carrer de Mallorca, 401, 08013 Barcelona, Spain", "Carrer de Mallorca", "Barcelona", "ES")
        check("Karlova 1, 110 00 Praha, Czechia", "Karlova", "Praha", "CZ")
        check("Marszałkowska 1, 00-624 Warszawa, Poland", "Marszałkowska", "Warszawa", "PL")
        check("10 Downing St, London SW1A 2AA, UK", "Downing St", "London", "GB")
        check("1600 Amphitheatre Pkwy, Mountain View, CA 94043, USA", "Amphitheatre Pkwy", "Mountain View", "US")
        check("4HXG+2V Munich, Germany", null, "Munich", "DE")
        check("80331 Munich, Germany", null, "Munich", "DE")
        check("Home", null, "Home", null)
    }
}
