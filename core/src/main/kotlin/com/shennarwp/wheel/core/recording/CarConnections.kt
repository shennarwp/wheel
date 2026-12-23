package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.model.TriggerSource

/**
 * Tracks how the phone is connected to the car, to tell when an automatic trip has lost its last connection.
 * [restored] holds the connections from before the app was restarted.
 */
class CarConnections(restored: Set<TriggerSource> = emptySet()) {
    private val connected = restored.toMutableSet()

    val sources: Set<TriggerSource> get() = connected.toSet()

    fun connect(source: TriggerSource) {
        connected.add(source)
    }

    /** Forgets a source that was switched off, without ending the trip. */
    fun forget(source: TriggerSource) {
        connected.remove(source)
    }

    /**
     * Returns whether to start the auto-stop countdown for the current trip, started by [tripSource].
     *
     * Android Auto also reports "not connected" when the app starts, so a source that was not connected only
     * counts if it started the trip, which may have been before the app restarted.
     */
    fun disconnect(source: TriggerSource, tripSource: TriggerSource?): Boolean {
        val wasConnected = connected.remove(source)
        return (wasConnected || source == tripSource) && canStop(tripSource)
    }

    /** Whether the trip was started by a car connection and none is left. */
    fun canStop(tripSource: TriggerSource?): Boolean =
        (tripSource == TriggerSource.CAR_BLUETOOTH || tripSource == TriggerSource.ANDROID_AUTO) && connected.isEmpty()
}
