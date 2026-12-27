package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.DrivingStyle
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.RoadKind
import com.shennarwp.wheel.core.model.Tires
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Reads the lists that Spritmonitor.de exports. Its numbers have a decimal comma. */
object SpritmonitorImporter {
    /** The [entries] of a list. Lines that make no sense are [unreadable]. */
    class Parsed<T>(val entries: List<T>, val unreadable: Int)

    private class Row(private val columns: Map<String, Int>, private val fields: List<String>) {
        fun text(column: String) = columns[column]?.let(fields::getOrNull)?.trim().orEmpty()

        fun number(column: String) = text(column).replace(".", "").replace(',', '.').toDoubleOrNull()

        fun positive(column: String) = number(column)?.takeIf { it > 0.0 }

        val date = runCatching { LocalDate.parse(text("Date"), DateFormat) }.getOrNull()

        val currency get() = text("Currency").ifEmpty { "EUR" }
    }

    /**
     * Turns the lines with these [required] columns into entries. The id that [read] gets is always the same for the same
     * line, so that a file can be imported again after more was added to it.
     */
    private fun <T> parse(csv: String, vehicleId: String, required: List<String>, wrongList: (Set<String>) -> String, read: (Row, () -> String) -> T?): Parsed<T> {
        val lines = Csv.parse(csv, ';').filter { line -> line.any { it.isNotBlank() } }
        val columns = lines.firstOrNull().orEmpty().withIndex().associate { (index, name) -> name.trim() to index }
        if (!columns.keys.containsAll(required)) throw WheelFormatException(wrongList(columns.keys))
        val copies = mutableMapOf<String, Int>()
        val entries = lines.drop(1).mapNotNull { fields ->
            val row = Row(columns, fields)
            read(row) {
                val content = required.joinToString("|", prefix = "$vehicleId|") { row.text(it) }
                "sm-" + UUID.nameUUIDFromBytes("$content|${copies.merge(content, 1, Int::plus)}".toByteArray())
            }
        }
        return Parsed(entries, unreadable = lines.size - 1 - entries.size)
    }

    fun parseFuelings(csv: String, vehicleId: String): Parsed<Fueling> = parse(
        csv,
        vehicleId,
        listOf("Date", "Odometer", "Trip", "Quantity", "Total price", "Type"),
        wrongList = { if ("Cost type" in it) "This is the list of costs. Choose the one of fuelings" else "This is not a list of fuelings from Spritmonitor" },
    ) { row, id ->
        val liters = row.positive("Quantity")
        if (row.date == null || liters == null || row.text("Fuel") == ELECTRICITY) return@parse null
        Fueling(
            id = id(),
            vehicleId = vehicleId,
            epochDay = row.date.toEpochDay(),
            liters = liters,
            odometerKm = row.positive("Odometer"),
            tripKm = row.positive("Trip"),
            price = row.positive("Total price"),
            currency = row.currency,
            isFull = row.text("Type") != PARTIAL,
            // Neither the first fill-up nor an invalid one says how much fuel was used before it.
            isStart = row.text("Type") != FULL && row.text("Type") != PARTIAL,
            fuel = Grades[row.text("Fuel")],
            tires = Tires.entries.getOrNull((row.text("Tires").toIntOrNull() ?: 0) - 1),
            roads = (row.text("Roads").toIntOrNull() ?: 0).let { flags -> RoadFlags.filterValues { flags and it != 0 }.keys },
            style = DrivingStyle.entries.getOrNull((row.text("Driving style").toIntOrNull() ?: 0) - 1),
            station = listOf(row.text("Company"), row.text("Location")).filter { it.isNotEmpty() }.joinToString(", "),
            note = row.text("Note"),
        )
    }

    // Its interval isn't part of the id, because it moves on to the next cost of a series.
    fun parseCosts(csv: String, vehicleId: String): Parsed<Cost> = parse(
        csv,
        vehicleId,
        listOf("Date", "Odometer", "Cost type", "Total price", "Note"),
        wrongList = { if ("Quantity" in it) "This is the list of fuelings. Choose the one of costs" else "This is not a list of costs from Spritmonitor" },
    ) { row, id ->
        val amount = row.number("Total price")
        if (row.date == null || amount == null) return@parse null
        val name = row.text("Cost type")
        val kind = Kinds[name.lowercase(Locale.ROOT)]
        Cost(
            id = id(),
            vehicleId = vehicleId,
            epochDay = row.date.toEpochDay(),
            kind = kind ?: CostKind.OTHER,
            amount = if (kind?.isIncome == true) -abs(amount) else amount,
            currency = row.currency,
            odometerKm = row.positive("Odometer"),
            note = listOfNotNull(name.takeIf { kind == null }, row.text("Note")).filter { it.isNotEmpty() }.joinToString(": "),
            repeatMonths = row.text("Repetition").toIntOrNull()?.coerceAtLeast(0) ?: 0,
        )
    }

    private const val FULL = "1"
    private const val PARTIAL = "2"
    private const val ELECTRICITY = "19"
    private val DateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val RoadFlags = mapOf(RoadKind.MOTORWAY to 2, RoadKind.CITY to 4, RoadKind.COUNTRY to 8)

    /** Spritmonitor has no public list of its numbers. Others are left open. */
    private val Grades = mapOf("1" to FuelGrade.DIESEL, "8" to FuelGrade.SUPER_98, "9" to FuelGrade.E10, "18" to FuelGrade.SUPER_95)

    /** Other kinds become [CostKind.OTHER] and keep their name in the note. */
    private val Kinds = mapOf(
        "maintenance" to CostKind.MAINTENANCE,
        "repair" to CostKind.REPAIR,
        "change tires" to CostKind.TIRES,
        "change oil" to CostKind.OIL_CHANGE,
        "insurance" to CostKind.INSURANCE,
        "tax" to CostKind.TAX,
        "vehicle inspection" to CostKind.INSPECTION,
        "tuning" to CostKind.TUNING,
        "accessories" to CostKind.ACCESSORIES,
        "purchase price" to CostKind.PURCHASE,
        "miscellaneous" to CostKind.OTHER,
        "care" to CostKind.CARE,
        "payment" to CostKind.PAYMENT,
        "registration" to CostKind.REGISTRATION,
        "financing" to CostKind.FINANCING,
        "refund" to CostKind.REFUND,
        "fine" to CostKind.FINE,
        "parking tax" to CostKind.PARKING,
        "toll" to CostKind.TOLL,
        "spare parts" to CostKind.SPARE_PARTS,
        "basic charging fee" to CostKind.CHARGING_FEE,
        "digital services" to CostKind.DIGITAL_SERVICES,
        "ghg bonus" to CostKind.GHG_BONUS,
    )
}
