package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.Vehicle

private const val ODOMETER_READ_KEY = "odometer_read_at:"

/** What recorded trips add to the odometers of their vehicles. */
internal class Odometer(private val db: SqliteConnection, private val tables: StoreTables, private val clock: () -> Long) {
    class CountedDistance(val vehicleId: String?, val meters: Double)

    /** What a trip recorded by Wheel has added to an odometer. Null for imported trips and those from before Wheel kept track. */
    fun counted(tripId: String): CountedDistance? =
        db.query("SELECT vehicle_id, odometer_meters FROM trips WHERE id = ?", listOf(tripId)).firstOrNull()
            ?.let { row -> row.doubleOrNull("odometer_meters")?.let { CountedDistance(row.str("vehicle_id"), it) } }

    /** Changes the odometer of a vehicle. One without a reading is shown as zero, and starts counting from there. */
    fun add(vehicleId: String?, meters: Double) {
        if (vehicleId == null || meters == 0.0) return
        db.prepare(
            "UPDATE vehicles SET odometer_km = MAX(0.0, COALESCE(odometer_km, 0.0) + ?) WHERE id = ?",
        ).use { st ->
            st.bind(1, meters / 1_000.0)
            st.bind(2, vehicleId)
            st.executeUpdate()
        }
    }

    /** Changes the odometer for a trip that ended at [tripEndMs], unless the car's own odometer was read since. */
    fun correct(vehicleId: String?, meters: Double, tripEndMs: Long) {
        if (vehicleId == null) return
        val readAt = tables.metadata(ODOMETER_READ_KEY + vehicleId)?.toLongOrNull()
        if (readAt == null || readAt < tripEndMs) add(vehicleId, meters)
    }

    fun markRead(vehicle: Vehicle) = tables.setMetadata(ODOMETER_READ_KEY + vehicle.id, clock().toString())
}
