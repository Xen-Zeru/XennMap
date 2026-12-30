package com.xennmap.domain.repository

import com.xennmap.domain.model.CompassHeading
import com.xennmap.domain.model.GpsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Access to the device GPS. Works fully offline; network connectivity is never
 * required for position fixes.
 */
interface LocationRepository {

    /** Hot stream of the current GPS situation. */
    val gpsState: StateFlow<GpsState>

    /**
     * Smoothed true compass heading, published at most ~4×/s and only on a ≥2° change.
     * Kept separate from [gpsState] so sensor noise never re-triggers GPS consumers.
     * Runs only while the app UI is visible.
     */
    val compassHeading: StateFlow<CompassHeading?> get() = NO_HEADING

    /** Idempotent owner leases, shared by UI and the foreground session. */
    fun acquire(owner: String)
    fun release(owner: String)

    /** Re-evaluate permission and provider availability after settings change. */
    fun refresh()

    /** Start producing fixes. Safe to call multiple times (ref-counted). */
    fun start()

    /** Signal that one consumer stopped. Stops the engine when the count reaches zero. */
    fun stop()

    companion object {
        /** Lease held by the visible activity; also gates the compass sensor. */
        const val UI_OWNER = "foreground-ui"
        private val NO_HEADING: StateFlow<CompassHeading?> = MutableStateFlow(null)
    }
}
