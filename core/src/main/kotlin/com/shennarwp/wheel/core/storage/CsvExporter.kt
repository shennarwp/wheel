package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.stats.FuelLog
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Lists for a spreadsheet, with the separators and dates that Spritmonitor.de uses too. Wheel itself doesn't read them. */
internal object CsvExporter {
    private val DateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val UnsafeInNames = Regex("[^\\p{L}\\p{N}._-]+")

    fun fuelings(fuelings: List<Fueling>): String = table(
        listOf(
            "Date", "Odometer", "Distance", "Litres", "Total price", "Currency", "Price per litre", "l/100 km", "Tank",
            "Fuel", "Tyres", "Roads", "Driving style", "Station", "Note",
        ),
        FuelLog(fuelings).entries.map { entry ->
            val fueling = entry.fueling
            listOf(
                date(fueling.date),
                number(fueling.odometerKm, 1),
                number(entry.km, 1),
                number(fueling.liters, 2),
                number(fueling.price, 2),
                fueling.currency,
                number(fueling.pricePerLiter, 3),
                number(entry.litersPer100Km, 2),
                if (fueling.isFull) "Full" else "Partial",
                fueling.fuel?.let(::fuelName).orEmpty(),
                fueling.tires?.let(::words).orEmpty(),
                fueling.roads.sorted().joinToString(", ", transform = ::words),
                fueling.style?.let(::words).orEmpty(),
                fueling.station,
                fueling.note,
            )
        },
    )

    fun costs(costs: List<Cost>): String = table(
        listOf("Date", "Odometer", "Kind", "Total price", "Currency", "Note", "Repeats every … months"),
        costs.sortedWith(compareBy(Cost::epochDay, Cost::id)).map { cost ->
            listOf(
                date(cost.date),
                number(cost.odometerKm, 1),
                if (cost.kind == CostKind.GHG_BONUS) "GHG bonus" else words(cost.kind),
                number(cost.amount, 2),
                cost.currency,
                cost.note,
                cost.repeatMonths.takeIf { it > 0 }?.toString().orEmpty(),
            )
        },
    )

    /** A different name for each of the [vehicles] that every computer accepts, by their ids. */
    fun fileNames(vehicles: List<Vehicle>): Map<String, String> {
        val used = mutableSetOf<String>()
        return vehicles.associate { vehicle ->
            val name = vehicle.nickname.ifBlank { "${vehicle.make} ${vehicle.model}" }
                .replace(UnsafeInNames, " ").trim(' ', '.').take(60).ifEmpty { "Vehicle" }
            val names = sequenceOf(name) + generateSequence(2) { it + 1 }.map { "$name $it" }
            vehicle.id to names.first { used.add(it.lowercase(Locale.ROOT)) }
        }
    }

    /** Without the mark at the start, Excel shows umlauts and the euro sign wrong. */
    private fun table(header: List<String>, rows: List<List<String>>): String =
        (listOf(header) + rows).joinToString("", prefix = "\uFEFF") { row -> row.joinToString(";", postfix = "\r\n", transform = ::quoted) }

    private fun quoted(field: String): String =
        if (field.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\"" else field

    private fun date(date: LocalDate): String = date.format(DateFormat)

    private fun number(value: Double?, decimals: Int): String =
        value?.let { BigDecimal.valueOf(it).setScale(decimals, RoundingMode.HALF_UP).toPlainString().replace('.', ',') }.orEmpty()

    private fun words(value: Enum<*>): String = value.name.lowercase(Locale.ROOT).replace('_', ' ').replaceFirstChar { it.uppercase(Locale.ROOT) }

    private fun fuelName(fuel: FuelGrade): String = when (fuel) {
        FuelGrade.E10 -> "Super E10"
        FuelGrade.SUPER_95 -> "Super E5"
        FuelGrade.LPG -> "LPG"
        else -> words(fuel)
    }
}
