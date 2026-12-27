package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.DrivingStyle
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.RoadKind
import com.shennarwp.wheel.core.model.Tires
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Reads the lists that Spritmonitor.de exports. Its numbers have a decimal comma. */
object SpritmonitorImporter {
    class Fuelings(val fuelings: List<Fueling>, val unreadable: Int)

    /** The same line always gets the same id, so that a file can be imported again after more was added to it. */
    fun parseFuelings(csv: String, vehicleId: String): Fuelings {
        val rows = Csv.parse(csv, ';').filter { row -> row.any { it.isNotBlank() } }
        val columns = rows.firstOrNull().orEmpty().withIndex().associate { (index, name) -> name.trim() to index }
        if (!columns.keys.containsAll(REQUIRED)) {
            throw WheelFormatException(
                if ("Cost type" in columns) "This is the list of costs. Choose the one of fuelings" else "This is not a list of fuelings from Spritmonitor",
            )
        }
        val copies = mutableMapOf<String, Int>()
        val fuelings = rows.drop(1).mapNotNull { row ->
            fun text(column: String) = columns[column]?.let(row::getOrNull)?.trim().orEmpty()
            fun number(column: String) = text(column).replace(".", "").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
            val date = runCatching { LocalDate.parse(text("Date"), DateFormat) }.getOrNull()
            val liters = number("Quantity")
            if (date == null || liters == null || text("Fuel") == ELECTRICITY) return@mapNotNull null
            val content = REQUIRED.joinToString("|", prefix = "$vehicleId|") { text(it) }
            val copy = copies.merge(content, 1, Int::plus)
            Fueling(
                id = "sm-" + UUID.nameUUIDFromBytes("$content|$copy".toByteArray()),
                vehicleId = vehicleId,
                epochDay = date.toEpochDay(),
                liters = liters,
                odometerKm = number("Odometer"),
                tripKm = number("Trip"),
                price = number("Total price"),
                currency = text("Currency").ifEmpty { "EUR" },
                isFull = text("Type") != PARTIAL,
                // Neither the first fill-up nor an invalid one says how much fuel was used before it.
                isStart = text("Type") != FULL && text("Type") != PARTIAL,
                fuel = Grades[text("Fuel")],
                tires = Tires.entries.getOrNull((text("Tires").toIntOrNull() ?: 0) - 1),
                roads = (text("Roads").toIntOrNull() ?: 0).let { flags -> RoadFlags.filterValues { flags and it != 0 }.keys },
                style = DrivingStyle.entries.getOrNull((text("Driving style").toIntOrNull() ?: 0) - 1),
                station = listOf(text("Company"), text("Location")).filter { it.isNotEmpty() }.joinToString(", "),
                note = text("Note"),
            )
        }
        return Fuelings(fuelings, unreadable = rows.size - 1 - fuelings.size)
    }

    private const val FULL = "1"
    private const val PARTIAL = "2"
    private const val ELECTRICITY = "19"
    private val REQUIRED = listOf("Date", "Odometer", "Trip", "Quantity", "Total price", "Type")
    private val DateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val RoadFlags = mapOf(RoadKind.MOTORWAY to 2, RoadKind.CITY to 4, RoadKind.COUNTRY to 8)

    /** Spritmonitor has no public list of its numbers. Others are left open. */
    private val Grades = mapOf("1" to FuelGrade.DIESEL, "8" to FuelGrade.SUPER_98, "9" to FuelGrade.E10, "18" to FuelGrade.SUPER_95)
}
