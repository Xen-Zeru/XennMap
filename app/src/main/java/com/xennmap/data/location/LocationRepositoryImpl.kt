package com.xennmap.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.xennmap.data.local.dao.UserLocationDao
import com.xennmap.data.local.entity.UserLocationEntity
import com.xennmap.di.ApplicationScope
import com.xennmap.domain.model.GpsFix
import com.xennmap.domain.model.GpsSignalState
import com.xennmap.domain.model.GpsState
import com.xennmap.domain.repository.LocationRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Exactly one provider subscription, regardless of the number of UI/service owners. */
@Singleton
class LocationRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fusedLocationDataSource: FusedLocationDataSource,
    private val aospLocationDataSource: AospLocationDataSource,
    private val compassDataSource: CompassDataSource,
    private val userLocationDao: UserLocationDao,
    @ApplicationScope private val scope: CoroutineScope,
) : LocationRepository {
    private val mutableGps = MutableStateFlow(GpsState())
    override val gpsState: StateFlow<GpsState> = mutableGps.asStateFlow()
    private val owners = mutableSetOf<String>()
    private var legacyConsumers = 0
    private val engineMutex = Mutex()
    private var collectJob: Job? = null
    private var monitorJob: Job? = null
    private var lastHistoryWrite = 0L
    private var lastFixNanos = 0L
    private var lastFixTimestamp = 0L

    override fun acquire(owner: String) { synchronized(owners) { owners.add(owner) }; refresh() }
    override fun release(owner: String) { synchronized(owners) { owners.remove(owner) }; refresh() }
    override fun start() { synchronized(owners) { legacyConsumers++ }; refresh() }
    override fun stop() { synchronized(owners) { legacyConsumers = (legacyConsumers - 1).coerceAtLeast(0) }; refresh() }
    private fun wanted() = synchronized(owners) { owners.isNotEmpty() || legacyConsumers > 0 }

    override fun refresh() {
        scope.launch {
            engineMutex.withLock {
                if (!wanted()) {
                    monitorJob?.cancel(); monitorJob = null
                    collectJob?.cancelAndJoin(); collectJob = null
                    invalidateFix { GpsState(permissionDenied = !hasPermission()) }
                    return@withLock
                }
                if (monitorJob?.isActive != true) monitorJob = scope.launch {
                    while (true) {
                        delay(1_000)
                        invalidateFix { state ->
                            if (state.fix?.isFresh() == false) state.copy(fix = null, signal = GpsSignalState.ACQUIRING)
                            else state
                        }
                        refresh()
                    }
                }
                val permitted = hasPermission()
                val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val fusedAvailable = playServicesAvailable(context)
                val enabled = LocationManagerCompat.isLocationEnabled(manager) && (fusedAvailable ||
                    runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false))
                if (!permitted || !enabled) {
                    collectJob?.cancelAndJoin(); collectJob = null
                    invalidateFix { GpsState(permissionDenied = !permitted, providerDisabled = !enabled,
                        error = if (!permitted) "Location permission is required" else "Enable device location") }
                    return@withLock
                }
                if (collectJob?.isActive == true) return@withLock
                mutableGps.update { it.copy(isStarted = true, permissionDenied = false, providerDisabled = false,
                    error = null, signal = GpsSignalState.ACQUIRING) }
                val source = if (fusedAvailable) fusedLocationDataSource else aospLocationDataSource
                collectJob = scope.launch {
                    try {
                        supervisorScope {
                            val compass = launch {
                                try {
                                    compassDataSource.headings().collect { heading ->
                                        mutableGps.update { state ->
                                            val fix = state.fix ?: return@update state
                                            if (fix.speedMps >= 0.6f) state else state.copy(fix = fix.copy(bearingDeg = heading))
                                        }
                                    }
                                } catch (error: CancellationException) { throw error } catch (_: Exception) { /* GPS still works. */ }
                            }
                            try { source.fixes().collect { onRawFix(it) } } finally { compass.cancel() }
                        }
                        invalidateFix { it.copy(fix = null, signal = GpsSignalState.NO_FIX,
                            isStarted = false, error = "Location provider stopped; retrying") }
                    } catch (error: CancellationException) { throw error
                    } catch (error: Exception) {
                        invalidateFix { it.copy(fix = null, signal = GpsSignalState.NO_FIX,
                            isStarted = false, permissionDenied = !hasPermission(), error = "Location unavailable; retrying") }
                    }
                }
            }
        }
    }

    /** Increment in the same CAS update that clears the fix; never reset on restart.
     * Fresh fixes and compass copies retain this generation, even when consumers
     * conflate away the intermediate unavailable state while a Room write runs.
     */
    private inline fun invalidateFix(transform: (GpsState) -> GpsState) {
        mutableGps.update { before ->
            val after = transform(before)
            after.copy(lossGeneration = before.lossGeneration + if (before.fix != null && after.fix == null) 1L else 0L)
        }
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private suspend fun onRawFix(raw: RawFix) {
        if (!raw.latitude.isFinite() || !raw.longitude.isFinite() || raw.latitude !in -90.0..90.0 ||
            raw.longitude !in -180.0..180.0 || !raw.accuracyMeters.isFinite() || raw.accuracyMeters <= 0) return
        val fix = GpsFix(raw.latitude, raw.longitude, raw.accuracyMeters, if (raw.speedMps.isFinite()) raw.speedMps.coerceAtLeast(0f) else 0f,
            raw.bearingDeg?.takeIf { it.isFinite() }, raw.timestamp, raw.elapsedRealtimeNanos)
        val newer = if (raw.elapsedRealtimeNanos > 0) raw.elapsedRealtimeNanos > lastFixNanos
            else raw.timestamp > lastFixTimestamp
        if (!fix.isFresh() || !newer) return
        lastFixTimestamp = raw.timestamp
        lastFixNanos = raw.elapsedRealtimeNanos
        mutableGps.update { it.copy(fix = fix, isStarted = true, permissionDenied = false, error = null,
            satelliteCount = raw.satelliteCount ?: it.satelliteCount,
            signal = when { raw.accuracyMeters <= 12 -> GpsSignalState.GOOD
                raw.accuracyMeters <= 35 -> GpsSignalState.FAIR; else -> GpsSignalState.POOR }) }
        // Bounded, awaited writes: a slow disk cannot create an unbounded queue of jobs.
        if (raw.timestamp - lastHistoryWrite >= 60_000) {
            lastHistoryWrite = raw.timestamp
            try { userLocationDao.insert(UserLocationEntity(latitude = fix.latitude, longitude = fix.longitude,
                accuracyMeters = fix.accuracyMeters, timestamp = fix.timestamp))
            } catch (error: CancellationException) { throw error } catch (_: Exception) { /* History is optional. */ }
        }
    }

    private fun GpsFix.isFresh(): Boolean {
        val age = if (elapsedRealtimeNanos > 0) (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000
            else System.currentTimeMillis() - timestamp
        return age in 0..15_000
    }
}
