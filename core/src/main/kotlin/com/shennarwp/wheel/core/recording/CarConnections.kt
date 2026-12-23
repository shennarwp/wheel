package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.model.TriggerSource

/**
 * Tracks how the phone is connected to the car, to tell when an automatic trip has lost its last connection.
 * [restored] and [restoredDevices] hold the connections from before the app was restarted.
 *
 * It also remembers that a trip was stopped by hand. Until the car has been away for a while, its connections then
 * start no new trip. All times are milliseconds of [clock].
 */
class CarConnections(
    restored: Set<TriggerSource> = emptySet(),
    restoredDevices: Set<String> = emptySet(),
    stoppedByHandAt: Long? = null,
    disconnectedAt: Long? = null,
    private val clock: () -> Long = { 0L },
) {
    /** When a trip was stopped by hand, for as long as that keeps the car from starting another one. */
    var stoppedByHandAt: Long? = stoppedByHandAt
        private set

    /** When the last connection was lost. */
    var disconnectedAt: Long? = disconnectedAt
        private set

    private val connected = restored.toMutableSet()

    private val connectedDevices = restoredDevices.toMutableSet()

    val sources: Set<TriggerSource> get() = connected.toSet()

    /** Addresses of the connected Bluetooth devices, the longest connected one first. */
    val devices: Set<String> get() = connectedDevices.toSet()

    /** [awayMs] is how long the car has to be away before it counts as a new drive. */
    fun connect(source: TriggerSource, awayMs: Long = 0L) {
        val wasAway = disconnectedAt.let { it == null || clock() - it >= awayMs }
        if (connected.isEmpty() && wasAway) stoppedByHandAt = null
        connected.add(source)
    }

    fun onStoppedByHand() {
        stoppedByHandAt = clock()
    }

    /** Forgets a source that was switched off, without ending the trip. */
    fun forget(source: TriggerSource) {
        connected.remove(source)
        if (source == TriggerSource.CAR_BLUETOOTH) connectedDevices.clear()
        if (connected.isEmpty()) {
            stoppedByHandAt = null
            disconnectedAt = null
        }
    }

    fun connectDevice(address: String, awayMs: Long = 0L) {
        connectedDevices.add(address)
        connect(TriggerSource.CAR_BLUETOOTH, awayMs)
    }

    /** As [disconnect], for one Bluetooth device. The car stays connected while another linked device is. */
    fun disconnectDevice(address: String, tripSource: TriggerSource?): Boolean {
        connectedDevices.remove(address)
        return connectedDevices.isEmpty() && disconnect(TriggerSource.CAR_BLUETOOTH, tripSource)
    }

    /** Forgets a device that is no longer linked, without ending the trip. */
    fun forgetDevice(address: String) {
        if (connectedDevices.remove(address) && connectedDevices.isEmpty()) forget(TriggerSource.CAR_BLUETOOTH)
    }

    /**
     * Returns whether to start the auto-stop countdown for the current trip, started by [tripSource].
     *
     * Android Auto also reports "not connected" when the app starts, so a source that was not connected only
     * counts if it started the trip, which may have been before the app restarted.
     */
    fun disconnect(source: TriggerSource, tripSource: TriggerSource?): Boolean {
        val wasConnected = connected.remove(source)
        if (wasConnected && connected.isEmpty()) disconnectedAt = clock()
        return (wasConnected || source == tripSource) && canStop(tripSource)
    }

    /** Whether the trip was started by a car connection and none is left. */
    fun canStop(tripSource: TriggerSource?): Boolean =
        (tripSource == TriggerSource.CAR_BLUETOOTH || tripSource == TriggerSource.ANDROID_AUTO) && connected.isEmpty()
}
