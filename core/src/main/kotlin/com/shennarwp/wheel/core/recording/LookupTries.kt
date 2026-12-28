package com.shennarwp.wheel.core.recording

/**
 * Counts how often the daily lookup found nothing for a trip. Some places have no address and some trips no ETA, so it gives up
 * after [MAX] times instead of asking every day. The counts are kept with [load] and [save].
 */
class LookupTries(private val load: (key: String) -> Int, private val save: (key: String, count: Int) -> Unit) {
    enum class Kind { DETAILS, WEATHER }

    fun isWorthIt(kind: Kind, tripId: String): Boolean = load(key(kind, tripId)) < MAX

    fun foundNothing(kind: Kind, tripId: String) = save(key(kind, tripId), load(key(kind, tripId)) + 1)

    /** There may be more to find. */
    fun foundSomething(kind: Kind, tripId: String) {
        if (load(key(kind, tripId)) > 0) save(key(kind, tripId), 0)
    }

    private fun key(kind: Kind, tripId: String) = "${kind.name}-$tripId"

    companion object {
        const val MAX = 5
    }
}
