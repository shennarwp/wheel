package com.shennarwp.wheel.core.model

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.serialization.Serializable

@Serializable
enum class CostKind {
    MAINTENANCE, REPAIR, OIL_CHANGE, TIRES, SPARE_PARTS, ACCESSORIES, CARE, INSPECTION, TUNING, INSURANCE, TAX, REGISTRATION,
    FINANCING, PAYMENT, PURCHASE, PARKING, TOLL, FINE, CHARGING_FEE, DIGITAL_SERVICES, REFUND, GHG_BONUS, OTHER;

    /** Whether it is money that the owner gets. */
    val isIncome: Boolean get() = this == REFUND || this == GHG_BONUS
}

/** What a vehicle cost, apart from fuel. */
@Serializable
data class Cost(
    val id: String,
    val vehicleId: String,
    val epochDay: Long,
    val kind: CostKind,
    /** Below zero for money that came back. */
    val amount: Double,
    val currency: String = "EUR",
    val odometerKm: Double? = null,
    val note: String = "",
    /** After how many months the same is due again, or 0. Only the latest of a series repeats. */
    val repeatMonths: Int = 0,
    /** The day of the month on which a series is due. Null if it is the one of this cost, which can be earlier in a short month. */
    val repeatDay: Int? = null,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(epochDay)

    /** When it is due again. */
    val nextDate: LocalDate?
        get() {
            if (repeatMonths <= 0) return null
            val month = YearMonth.from(date).plusMonths(repeatMonths.toLong())
            return month.atDay(minOf(repeatDay ?: date.dayOfMonth, month.lengthOfMonth()))
        }

    /** This cost and those of its series that have come due up to [today]. The last one repeats instead of this one. */
    fun withDue(today: LocalDate): List<Cost> {
        val series = mutableListOf(this)
        while (true) {
            val last = series.last()
            val next = last.nextDate?.takeIf { it <= today } ?: return series
            series[series.lastIndex] = last.copy(repeatMonths = 0, repeatDay = null)
            series += last.copy(id = "$id-$next", epochDay = next.toEpochDay(), odometerKm = null, repeatDay = last.repeatDay ?: last.date.dayOfMonth)
        }
    }
}
