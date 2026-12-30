package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SyncFileTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var main: TripStore
    private lateinit var viewer: TripStore

    @Before
    fun setUp() {
        main = newStore("main")
        viewer = newStore("viewer")
    }

    private fun newStore(name: String): TripStore = File(temp.root, name).let { TripStore(it, JdbcSqliteConnection(File(it, "wheel.db")), { 60 }) }

    private fun trip(id: String, start: Double = 1_700_000_000.0) = Trip(
        id = id,
        title = "Trip $id",
        startUtcMs = (start * 1_000).toLong(),
        segments = listOf(TrackSegment(listOf(point(start), point(start + 1.0, eastMeters = 10.0), point(start + 2.0, eastMeters = 20.0)))),
    )

    private fun export(): File = File(temp.root, SyncFile.NAME).also { main.exportBackup(it) }

    private fun TripStore.titles() = listTripSummaries().associate { it.id to it.title }

    @Test
    fun followsTheMainPhone() {
        main.saveVehicles(listOf(Vehicle(id = "car", make = "VW", odometerKm = 100.0, tankLiters = 66.5)))
        main.saveVehiclePhoto("car", byteArrayOf(1, 2, 3))
        main.saveCost(Cost(id = "c", vehicleId = "car", epochDay = 1, kind = CostKind.entries.first(), amount = 5.0), isReading = false)
        listOf("a", "b", "c").forEach { main.saveTrip(trip(it)) }
        viewer.saveTrip(trip("own"))
        viewer.saveVehicles(listOf(Vehicle(id = "old")))

        assertEquals(SyncResult(trips = 3, tripsChanged = 3, tripsDeleted = 1), viewer.importSynced(export()))
        assertEquals(main.titles(), viewer.titles())
        assertEquals(main.loadTrip("a")!!.allPoints.map { it.timestampMs }, viewer.loadTrip("a")!!.allPoints.map { it.timestampMs })
        assertEquals(main.loadVehicles(), viewer.loadVehicles())
        assertEquals(listOf("c"), viewer.loadFuelingsAndCosts("car"))
        assertEquals(listOf<Byte>(1, 2, 3), viewer.vehiclePhoto("car")!!.readBytes().toList())
        assertEquals(SyncResult(trips = 3, tripsChanged = 0, tripsDeleted = 0), viewer.importSynced(export()))

        // Only what changed is read again.
        main.saveTrip(main.loadTrip("a")!!.copy(title = "Home"))
        main.setStarred("b", true)
        main.deleteTrip("c")
        main.saveTrip(trip("d"))
        main.deleteVehiclePhoto("car")
        assertEquals(SyncResult(trips = 3, tripsChanged = 3, tripsDeleted = 1), viewer.importSynced(export()))
        assertEquals(mapOf("a" to "Home", "b" to "Trip b", "d" to "Trip d"), viewer.titles())
        assertTrue(viewer.loadTrip("b")!!.isStarred)
        assertNull(viewer.vehiclePhoto("car"))
        assertEquals(emptyList(), viewer.listChanges())
    }

    @Test
    fun readsAllTripsWhenAsked() {
        main.saveTrip(trip("a"))
        viewer.importSynced(export())
        // Edited while the device was not a viewer.
        viewer.saveTrip(viewer.loadTrip("a")!!.copy(title = "Edited"))
        assertEquals(0, viewer.importSynced(export()).tripsChanged)
        assertEquals("Edited", viewer.loadTrip("a")!!.title)
        assertEquals(1, viewer.importSynced(export(), readsAll = true).tripsChanged)
        assertEquals("Trip a", viewer.loadTrip("a")!!.title)
    }

    @Test
    fun keepsTheSettingsOfTheDevice() {
        val places = listOf(NamedPlace("home", "Home", GeoPoint(50.0, 8.0)))
        main.saveTrip(trip("a"))
        main.saveSettings(
            AppSettings(
                design = ClusterDesign.W204,
                triggers = TriggerSettings(androidAutoEnabled = true),
                weather = true,
                defaultVehicleId = "car",
                places = places,
                speedThresholds = SpeedThresholds(listOf(20.0, 40.0)),
            ),
        )
        val own = AppSettings(design = ClusterDesign.DARK_GREEN, simpleGraphics = true)
        viewer.saveSettings(own)
        viewer.importSynced(export())
        assertEquals(own.copy(defaultVehicleId = "car", places = places, speedThresholds = SpeedThresholds(listOf(20.0, 40.0))), viewer.loadSettings())
    }

    @Test
    fun keepsTheTripsWhenTheFileIsOfNoUse() {
        viewer.saveTrip(trip("own"))
        assertFailsWith<WheelFormatException> { viewer.importSynced(export()) }
        main.saveTrip(trip("a"))
        val whole = export().readBytes()
        for (size in listOf(0, 10, whole.size / 2, whole.size - 1)) {
            val half = File(temp.root, "half.zip").apply { writeBytes(whole.copyOf(size)) }
            assertFailsWith<WheelFormatException> { viewer.importSynced(half) }
        }
        assertEquals(setOf("own"), viewer.titles().keys)
        // Without any trips on either side there is nothing to lose.
        assertEquals(0, newStore("empty").importSynced(File(temp.root, "none.zip").also { newStore("new").exportBackup(it) }).trips)
    }

    @Test
    fun hasAFingerprintOfItsContent() {
        fun fingerprint() = SyncFile.open(export()).use { it.fingerprint() }
        main.saveTrip(trip("a"))
        val before = fingerprint()
        Thread.sleep(1_100)
        assertEquals(before, fingerprint())
        main.setStarred("a", true)
        assertNotEquals(before, fingerprint())
    }

    private fun TripStore.loadFuelingsAndCosts(vehicleId: String): List<String> =
        loadFuelings(vehicleId).map { it.id } + loadCosts(vehicleId, LocalDate.ofEpochDay(1)).map { it.id }
}
