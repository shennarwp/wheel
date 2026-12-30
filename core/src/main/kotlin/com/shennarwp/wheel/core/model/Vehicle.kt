package com.shennarwp.wheel.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Vehicle(
    val id: String,
    val make: String = "",
    val model: String = "",
    val year: Int? = null,
    val plate: String = "",
    val nickname: String = "",
    val fuelType: String = "",
    @SerialName("odometer")
    val odometerKm: Double? = null,
    val notes: String = "",
    val guid: String? = null,
    /** The size of the fuel tank. */
    val tankLiters: Double? = null,
)
