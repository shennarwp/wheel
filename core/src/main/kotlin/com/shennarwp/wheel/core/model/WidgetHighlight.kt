package com.shennarwp.wheel.core.model

import kotlinx.serialization.Serializable

/** What the overview widget shows between the month and the parked car. */
@Serializable
enum class WidgetHighlight {
    /** A new record, a trip that has just ended, or else another figure every hour. */
    DEFAULT,
    LAST_TRIP,
    LONGEST_TRIP,
    LONGEST_DAY,
    LONGEST_WEEK,
    LONGEST_DRIVE,
    MOST_COUNTRIES,
    COLDEST_TRIP,
    HOTTEST_TRIP,
    WINDIEST_TRIP,
    MONTH_COMPARISON,
    NEW_ROADS,
    NEXT_MILESTONE,
    NIGHT_DRIVING,
    STANDING_STILL,
    LAST_TANK,
    FUEL_COST,
    NEXT_FILL_UP,
    ON_THIS_DAY,
}
