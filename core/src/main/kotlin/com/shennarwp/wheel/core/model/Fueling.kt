package com.shennarwp.wheel.core.model

import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class FuelGrade { E10, SUPER_95, SUPER_98, PREMIUM_100, DIESEL, PREMIUM_DIESEL, LPG }

@Serializable
enum class Tires { SUMMER, WINTER, ALL_SEASON }

@Serializable
enum class RoadKind { MOTORWAY, CITY, COUNTRY }

@Serializable
enum class DrivingStyle { CALM, NORMAL, FAST }

/** One stop at a filling station. */
@Serializable
data class Fueling(
    val id: String,
    val vehicleId: String,
    val epochDay: Long,
    val liters: Double,
    val odometerKm: Double? = null,
    /** The distance since the fill-up before this one. Null to take it from the odometer. */
    val tripKm: Double? = null,
    /** What all of it cost. */
    val price: Double? = null,
    val currency: String = "EUR",
    /** Whether the tank was full afterwards. Only then is it known how much fuel the car has used. */
    val isFull: Boolean = true,
    /** Whether this is the first fill-up on record, or the one before it is missing. Consumption counts from here. */
    val isStart: Boolean = false,
    val fuel: FuelGrade? = null,
    val tires: Tires? = null,
    val roads: Set<RoadKind> = emptySet(),
    val style: DrivingStyle? = null,
    val station: String = "",
    val note: String = "",
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(epochDay)

    val pricePerLiter: Double? get() = price?.takeIf { liters > 0.0 }?.div(liters)
}
