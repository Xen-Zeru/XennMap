package com.xennmap.data.location

import android.annotation.SuppressLint
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Provider-independent GPS sample. */
data class RawFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDeg: Float?,
    val timestamp: Long,
    val satelliteCount: Int? = null,
    val elapsedRealtimeNanos: Long = 0,
)

/**
 * Abstraction over the location engine so the app works with or without
 * Google Play services. Both implementations use the on-device GPS and need
 * no internet connectivity.
 */
interface LocationDataSource {
    /**
     * @param batterySaver keeps satellite GPS (network-only positions are useless at sea)
     *   but requests fixes less often and only after a few metres of movement.
     */
    fun fixes(batterySaver: Boolean = false): Flow<RawFix>
}

internal const val NORMAL_INTERVAL_MS = 1_000L
internal const val SAVER_INTERVAL_MS = 3_000L
internal const val SAVER_MIN_DISTANCE_M = 5f

/** Google Play Services fused provider (preferred when available). */
class FusedLocationDataSource(context: Context) : LocationDataSource {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    override fun fixes(batterySaver: Boolean): Flow<RawFix> = callbackFlow {
        val request = if (batterySaver) {
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, SAVER_INTERVAL_MS)
                .setMinUpdateIntervalMillis(SAVER_INTERVAL_MS)
                .setMinUpdateDistanceMeters(SAVER_MIN_DISTANCE_M)
                .build()
        } else {
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, NORMAL_INTERVAL_MS)
                .setMinUpdateIntervalMillis(500L)
                .build()
        }
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { location -> trySend(location.toRawFix(null)) }
            }
        }
        // Some devices/providers throw SecurityException here even with the
        // manifest permission, e.g. when location is toggled off mid-session.
        runCatching { client.requestLocationUpdates(request, callback, Looper.getMainLooper()) }
            .onSuccess { task -> task.addOnFailureListener { close(it) } }
            .onFailure { close(it) }
        awaitClose { client.removeLocationUpdates(callback) }
    }
}

/** Plain AOSP LocationManager fallback (no Play Services required). */
class AospLocationDataSource(private val locationManager: LocationManager) : LocationDataSource {

    @SuppressLint("MissingPermission")
    override fun fixes(batterySaver: Boolean): Flow<RawFix> = callbackFlow {
        val mainHandler = Handler(Looper.getMainLooper())
        var satelliteCount: Int? = null

        val gnssCallback = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                satelliteCount = (0 until status.satelliteCount).count { status.usedInFix(it) }
            }
        }

        val listener = LocationListener { location ->
            trySend(location.toRawFix(satelliteCount))
        }

        // registerGnssStatusCallback requires ACCESS_FINE_LOCATION — a physical
        // device throws SecurityException if only coarse was granted.
        runCatching { locationManager.registerGnssStatusCallback(gnssCallback, mainHandler) }
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                if (batterySaver) SAVER_INTERVAL_MS else NORMAL_INTERVAL_MS,
                if (batterySaver) SAVER_MIN_DISTANCE_M else 0f,
                listener,
                Looper.getMainLooper(),
            )
        } catch (error: SecurityException) {
            close(error)
        } catch (error: IllegalArgumentException) {
            close(error)
        }
        awaitClose {
            locationManager.removeUpdates(listener)
            runCatching { locationManager.unregisterGnssStatusCallback(gnssCallback) }
        }
    }
}

private fun Location.toRawFix(satelliteCount: Int?): RawFix = RawFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracy,
    speedMps = speed,
    bearingDeg = if (hasBearing()) bearing else null,
    timestamp = time,
    satelliteCount = satelliteCount,
    elapsedRealtimeNanos = elapsedRealtimeNanos,
)

fun playServicesAvailable(context: Context): Boolean =
    GoogleApiAvailability.getInstance()
        .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
