package com.xennmap.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.xennmap.data.local.dao.UserLocationDao
import com.xennmap.data.local.entity.UserLocationEntity
import com.xennmap.di.ApplicationScope
import com.xennmap.domain.model.CompassHeading
import com.xennmap.domain.model.GpsFix
import com.xennmap.domain.model.GpsSignalState
import com.xennmap.domain.model.GpsState
import com.xennmap.domain.model.LocationAccuracyMode
import com.xennmap.domain.repository.PreferencesRepository
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.domain.usecase.CompassMath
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
    private val preferences: PreferencesRepository,
    @ApplicationScope private val scope: CoroutineScope,
) : LocationRepository {
    init {
        // Re-subscribe the provider when the user switches High accuracy / Battery saver.
        scope.launch {
            var previous: LocationAccuracyMode? = null
            preferences.settingsState.collect { settings ->
                val mode = settings.accuracyMode
                if (previous != null && mode != previous) restartProvider()
                previous = mode
            }
        }
    }

    private fun restartProvider() {
        scope.launch {
            engineMutex.withLock { collectJob?.cancelAndJoin(); collectJob = null }
            refresh()
        }
    }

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
    private val mutableHeading = MutableStateFlow<CompassHeading?>(null)
    override val compassHeading: StateFlow<CompassHeading?> = mutableHeading.asStateFlow()
    private var compassJob: Job? = null
    /** Play Services availability does not change while the process runs; the lookup is a binder call. */
    private val fusedAvailable: Boolean by lazy { playServicesAvailable(context) }
    private var declinationKey: Pair<Int, Int>? = null
    private var declinationDeg = 0.0

    // Leases are idempotent: re-acquiring an existing owner (done on every session publish)
    // must not schedule another engine evaluation.
    override fun acquire(owner: String) { if (synchronized(owners) { owners.add(owner) }) refresh() }
    override fun release(owner: String) { if (synchronized(owners) { owners.remove(owner) }) refresh() }
    override fun start() { synchronized(owners) { legacyConsumers++ }; refresh() }
    override fun stop() { synchronized(owners) { legacyConsumers = (legacyConsumers - 1).coerceAtLeast(0) }; refresh() }
    private fun wanted() = synchronized(owners) { owners.isNotEmpty() || legacyConsumers > 0 }

    override fun refresh() {
        scope.launch {
            engineMutex.withLock {
                updateCompass()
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
                            val saver = preferences.settingsState.value.accuracyMode == LocationAccuracyMode.BALANCED
                            source.fixes(saver).collect { onRawFix(it) }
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

    /** The compass runs only while the UI is visible and the engine is wanted. */
    private fun updateCompass() {
        val visible = synchronized(owners) { LocationRepository.UI_OWNER in owners }
        if (!visible) {
            compassJob?.cancel(); compassJob = null
            mutableHeading.value = null
            return
        }
        if (compassJob?.isActive == true) return
        compassJob = scope.launch {
            val smoother = CompassMath.Smoother()
            var lastPublished = 0L
            try {
                compassDataSource.headings().collect { sample ->
                    val trueDeg = CompassMath.magneticToTrue(sample.magneticDeg.toDouble(), declination(mutableGps.value.fix))
                    val smooth = smoother.update(trueDeg, sample.timestampMillis)
                    val current = mutableHeading.value
                    val reliabilityChanged = current?.unreliable != sample.unreliable
                    if (sample.timestampMillis - lastPublished >= HEADING_MIN_INTERVAL_MS &&
                        (reliabilityChanged || CompassMath.shouldPublish(current?.trueDeg?.toDouble(), smooth))) {
                        lastPublished = sample.timestampMillis
                        mutableHeading.value = CompassHeading(smooth.toFloat(), sample.unreliable)
                    }
                }
            } catch (error: CancellationException) { throw error } catch (_: Exception) { /* GPS still works. */ }
        }
    }

    /** Magnetic declination at the last fix (≈1–2.5° E in the Philippines), cached per 1° cell. */
    private fun declination(fix: GpsFix?): Double {
        fix ?: return declinationDeg
        val key = fix.latitude.toInt() to fix.longitude.toInt()
        if (key != declinationKey) {
            declinationKey = key
            declinationDeg = runCatching {
                GeomagneticField(fix.latitude.toFloat(), fix.longitude.toFloat(), 0f, System.currentTimeMillis()).declination.toDouble()
            }.getOrDefault(0.0)
        }
        return declinationDeg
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

    private companion object {
        const val HEADING_MIN_INTERVAL_MS = 250L
    }
}
