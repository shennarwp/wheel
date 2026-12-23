package com.shennarwp.wheel.core.model

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LinkedCarTest {
    private val settings = AppSettings(
        defaultVehicleId = "default",
        triggers = TriggerSettings(carBluetoothDeviceIds = listOf("AA:01"))
            .withCar("AA:02", LinkedCar("MB Audio", "benz")),
    )

    @Test
    fun aConnectedDeviceDecidesTheVehicle() {
        assertEquals("default", settings.vehicleFor(emptySet()))
        assertEquals("default", settings.vehicleFor(setOf("AA:01")))
        assertEquals("benz", settings.vehicleFor(setOf("AA:01", "aa:02")))
    }

    @Test
    fun linksChangeWithoutDuplicates() {
        val renamed = settings.triggers.withCar("aa:02", LinkedCar("Benz", "benz"))
        assertEquals(listOf("AA:01", "AA:02"), renamed.carBluetoothDeviceIds)
        assertEquals("Benz", renamed.car("AA:02").name)
        assertEquals(1, renamed.carBluetoothCars.size)
        assertEquals(LinkedCar("Benz"), renamed.withoutVehicle("benz").car("AA:02"))
        val removed = renamed.withoutCar("AA:02")
        assertTrue(!removed.isLinked("AA:02") && removed.carBluetoothCars.isEmpty())
    }
}
