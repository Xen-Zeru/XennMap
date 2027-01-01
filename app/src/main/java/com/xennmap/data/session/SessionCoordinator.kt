package com.xennmap.data.session

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.xennmap.data.local.SessionStore
import com.xennmap.data.local.entity.SessionEntity
import com.xennmap.di.ApplicationScope
import com.xennmap.domain.model.*
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.domain.repository.PreferencesRepository
import com.xennmap.domain.repository.TrackRepository
import com.xennmap.domain.usecase.PlanNavigationUseCase
import com.xennmap.domain.usecase.TrackPointFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Durable, serialized authority for both features. Activities only observe and issue commands. */
@Singleton
class SessionCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SessionStore,
    private val locations: LocationRepository,
    private val preferences: PreferencesRepository,
    private val tracks: TrackRepository,
    private val planner: PlanNavigationUseCase,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutableGuidance = MutableStateFlow(NavigationSessionState())
    val guidance: StateFlow<NavigationSessionState> = mutableGuidance.asStateFlow()
    private val mutableRecording = MutableStateFlow<RuntimeRecording?>(null)
    val recording: StateFlow<RuntimeRecording?> = mutableRecording.asStateFlow()
    private val mutablePlan = MutableStateFlow<NavigationPlan?>(null)
    val plan: StateFlow<NavigationPlan?> = mutablePlan.asStateFlow()
    private val mutableStatus = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = mutableStatus.asStateFlow()
    private val mutableRecovery = MutableStateFlow(false)
    val recoveryRequired: StateFlow<Boolean> = mutableRecovery.asStateFlow()
    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val fixPending = AtomicBoolean(false)
    private var session = SessionEntity()
    private var initialized = false
    private var operationError: String? = null
    private var destination: SavedPlace? = null
    private var track: Track? = null
    private var lastPoint: TrackPoint? = null
    private var lastObservedTimestamp = 0L
    private var lastObservedNanos = 0L
    private var lastObservedLossGeneration = 0L
    private var lastFreshFixTimestamp = 0L
    private var lastFreshFixNanos = 0L
    private var lastPointNanos = 0L
    private var recordingAdmissionNanos = 0L
    private var recordingAdmissionTimestamp = 0L
    private var gapPending = false
    /** GPS went quiet or stale; joined to the line if the next fix is plausible within [JOIN_GAP_MS]. */
    private var lossPending = false
    private val trackFilter = TrackPointFilter()
    @Volatile private var service: SessionForegroundService? = null
    private var serviceRequested = false
    @Volatile private var appVisible = false
    private var guidanceNonce = UUID.randomUUID().toString()
    @Volatile private var notificationTokens: Map<SessionCommand, String> = emptyMap()

    init {
        (context.applicationContext as Application).registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private val resumed = mutableSetOf<Activity>()
            override fun onActivityResumed(activity: Activity) { resumed.add(activity); appVisible = true }
            override fun onActivityPaused(activity: Activity) { resumed.remove(activity); appVisible = resumed.isNotEmpty() }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) { resumed.remove(activity) }
        })
        scope.launch {
            try { initialize(); initialized = true
            } catch (error: CancellationException) { throw error
            } catch (error: Exception) {
                operationError = "Unable to restore session: ${error.message}"
                mutableStatus.value = operationError
            }
            for (command in commands) {
                try {
                    // A failed load must never allow a start to overwrite saved work
                    // using the default empty session. Retry restoration first.
                    if (!initialized) { initialize(); initialized = true; operationError = null }
                    command()
                } catch (error: CancellationException) { throw error
                } catch (error: Exception) {
                    operationError = "Session could not be updated: ${error.message}"
                    if (lastPoint != null) gapPending = true
                    mutableStatus.value = operationError
                    // Storage failures also need to reach the ongoing background
                    // notification; publishing is read-only with respect to Room.
                    try { publish()
                    } catch (publishError: CancellationException) { throw publishError
                    } catch (_: Exception) { /* Keep the error flow available if rendering also fails. */ }
                }
            }
        }
        scope.launch {
            locations.gpsState.collect {
                // Only one queued sample: Room back pressure never accumulates GPS writes.
                if (fixPending.compareAndSet(false, true)) submit {
                    fixPending.set(false)
                    onGps(locations.gpsState.value)
                }
            }
        }
    }

    fun setAppVisible(visible: Boolean) { appVisible = visible }
    fun refreshPermissions() { locations.refresh(); submit { publish() } }
    fun startGuidance(place: SavedPlace) = userCommand {
        persist(session.copy(guidanceJson = encode(place), guidancePhase = ACTIVE))
        destination = place
        guidanceNonce = UUID.randomUUID().toString()
        ensureService(); publish()
    }
    fun pauseGuidance() = command(SessionCommand.PAUSE_GUIDANCE)
    fun resumeGuidance() = command(SessionCommand.RESUME_GUIDANCE)
    fun endGuidance() = command(SessionCommand.STOP_GUIDANCE)
    fun startRecording() = userCommand {
        if (session.trackId != null) return@userCommand
        beginRecording(LinkedSession.freeTripName(System.currentTimeMillis()), destination = null, linked = false)
        ensureService(); publish()
    }

    /**
     * Navigate Record: guidance plus a linked recording, started together. A running free trip is
     * adopted (renamed and linked) instead of starting a second recording; a record already linked to
     * another destination is saved first and a new one begins.
     */
    fun startNavigation(place: SavedPlace) = userCommand {
        val target = TrackDestination.of(place)
        val name = LinkedSession.recordName(place.name, System.currentTimeMillis())
        if (session.trackId != null && session.linked) applyCommand(SessionCommand.STOP_RECORDING, allowed = true)
        persist(session.copy(guidanceJson = encode(place), guidancePhase = ACTIVE))
        destination = place
        guidanceNonce = UUID.randomUUID().toString()
        if (session.trackId == null) {
            beginRecording(name, target, linked = true)
        } else {
            session = store.adoptRecording(name, target, session)
            track = session.trackId?.let { tracks.byIdOrNull(it) } ?: track
            if (session.recordingPhase != ACTIVE) applyCommand(SessionCommand.RESUME_RECORDING, allowed = true)
        }
        ensureService(); publish()
    }

    private suspend fun beginRecording(name: String, destination: TrackDestination?, linked: Boolean) {
        val created = store.createRecording(name, session.copy(ownerToken = service?.sessionOwnerToken), destination, linked)
        session = created
        admitRecordingFromNow()
        track = created.trackId?.let { tracks.byIdOrNull(it) }
        lastPoint = null; gapPending = false; lossPending = false; lastObservedTimestamp = 0; lastObservedNanos = 0; lastFreshFixTimestamp = 0; lastFreshFixNanos = 0; lastPointNanos = 0
    }
    fun pauseRecording() = command(SessionCommand.PAUSE_RECORDING)
    fun resumeRecording() = command(SessionCommand.RESUME_RECORDING)
    fun endRecording() = command(SessionCommand.STOP_RECORDING)
    /** Explicit Resume after process death; never invoked by initialization or Activity recreation. */
    fun recover() = userCommand {
        val guidanceInterrupted = session.guidancePhase == INTERRUPTED
        val recordingInterrupted = session.recordingPhase == INTERRUPTED
        persist(session.copy(guidancePhase = if (session.guidancePhase == INTERRUPTED) ACTIVE else session.guidancePhase,
            recordingPhase = if (session.recordingPhase == INTERRUPTED) ACTIVE else session.recordingPhase,
            segment = session.segment + if (recordingInterrupted) 1 else 0))
        if (recordingInterrupted) {
            admitRecordingFromNow()
            lastPoint = null; gapPending = false; lossPending = false
        }
        if (guidanceInterrupted) guidanceNonce = UUID.randomUUID().toString()
        ensureService(); publish()
    }

    /** Token is supplied by notifications; UI commands intentionally omit it. */
    fun command(command: SessionCommand, expectedToken: String? = null) {
        val allowed = appVisible || service != null
        submit {
            // Validate inside the actor: a queued replacement/stop may have changed
            // feature identity since the notification action was delivered.
            if (expectedToken != null) {
                val accepted = expectedToken == currentNotificationToken(command)
                Log.d("XennMapSession", "Notification command $command accepted=$accepted")
                if (!accepted) return@submit
            }
            operationError = null
            LinkedSession.targets(command, session.linked).forEach { applyCommand(it, allowed) }
            publish()
        }
    }

    private suspend fun applyCommand(command: SessionCommand, allowed: Boolean) {
        when (command) {
            SessionCommand.PAUSE_GUIDANCE -> if (session.guidancePhase == ACTIVE) persist(session.copy(guidancePhase = PAUSED))
            SessionCommand.RESUME_GUIDANCE -> if (destination != null && allowed) {
                val interrupted = session.guidancePhase == INTERRUPTED
                persist(session.copy(guidancePhase = ACTIVE))
                if (interrupted) guidanceNonce = UUID.randomUUID().toString()
                ensureService()
            }
            SessionCommand.STOP_GUIDANCE -> { persist(session.copy(guidanceJson = null, guidancePhase = IDLE, linked = false)); destination = null }
            SessionCommand.PAUSE_RECORDING -> if (session.recordingPhase == ACTIVE) {
                persist(session.copy(recordingPhase = PAUSED)); lastPoint = null; gapPending = false; lossPending = false
            }
            SessionCommand.RESUME_RECORDING -> if (session.trackId != null && allowed && session.recordingPhase != ACTIVE) {
                persist(session.copy(recordingPhase = ACTIVE, segment = session.segment + 1))
                admitRecordingFromNow()
                lastPoint = null; gapPending = false; lossPending = false; ensureService()
            }
            SessionCommand.STOP_RECORDING -> session.trackId?.let { id ->
                val now = System.currentTimeMillis()
                val change = ActiveTime.transition(session, session.copy(trackId = null, recordingPhase = IDLE, segment = 0, linked = false), now)
                val next = stamped(change.next)
                store.finalizeTrack(id, now, next, change.bankMillis)
                session = next; track = null; lastPoint = null; gapPending = false; lossPending = false
            }
        }
    }

    /** Read-only snapshot published together with the notification's feature state. */
    internal fun notificationToken(command: SessionCommand): String? = notificationTokens[command]

    /** Immutable map reference: a notification must capture the entire generation once. */
    internal fun notificationTokensSnapshot(): Map<SessionCommand, String> = notificationTokens

    /** Actor-only validation uses current authority, even if notification rendering failed. */
    private fun currentNotificationToken(command: SessionCommand): String? {
        val owner = service ?: return null
        if (!hasLiveSessions()) return null
        return when (command) {
            SessionCommand.PAUSE_GUIDANCE, SessionCommand.RESUME_GUIDANCE, SessionCommand.STOP_GUIDANCE ->
                if (session.guidancePhase != IDLE) "${owner.sessionOwnerToken}:guidance:$guidanceNonce" else null
            SessionCommand.PAUSE_RECORDING, SessionCommand.RESUME_RECORDING, SessionCommand.STOP_RECORDING ->
                session.trackId?.let { "${owner.sessionOwnerToken}:recording:$it" }
        }
    }

    internal fun startupFailed() = submit {
        serviceRequested = false
        persist(session.copy(ownerToken = null,
            guidancePhase = if (session.guidancePhase != IDLE) INTERRUPTED else IDLE,
            recordingPhase = if (session.recordingPhase != IDLE) INTERRUPTED else IDLE))
        publish()
        mutableStatus.value = "Session start was blocked. Open the app and tap Resume."
    }

    internal fun attach(owner: SessionForegroundService) = submit {
        serviceRequested = false
        // Commit ownership before allowing the service to consume location or write points.
        try {
            if (hasLiveSessions()) persist(session.copy(ownerToken = owner.sessionOwnerToken))
        } catch (error: Exception) {
            service = null
            serviceRequested = false
            locations.release(LOCATION_OWNER)
            notificationTokens = emptyMap()
            // This runtime interruption is safe even when the database is unavailable.
            // Derive the checkpoint from the last committed session so destination,
            // track identity, segment and already committed recording totals survive.
            val change = ActiveTime.transition(session, session.copy(ownerToken = null,
                guidancePhase = if (session.guidancePhase != IDLE) INTERRUPTED else IDLE,
                recordingPhase = if (session.recordingPhase != IDLE) INTERRUPTED else IDLE), System.currentTimeMillis())
            val interrupted = stamped(change.next)
            val bankTrack = change.bankTrackId
            session = interrupted
            lastPoint = null
            try {
                withContext(NonCancellable + Dispatchers.Main.immediate) { owner.finishSessionService() }
            } catch (_: Exception) { /* finishSessionService always attempts stopSelf. */ }
            if (error is CancellationException) throw error
            try {
                if (bankTrack != null && change.bankMillis > 0) store.saveBanking(interrupted, bankTrack, change.bankMillis)
                else store.save(interrupted)
            } catch (checkpointError: CancellationException) { throw checkpointError
            } catch (_: Exception) { /* Retain the last good durable data and show runtime interruption. */ }
            throw error // The actor publishes interruption plus the original failure.
        }
        service = owner
        publish()
    }
    internal fun detach(owner: SessionForegroundService) = submit {
        if (service !== owner) return@submit
        service = null; serviceRequested = false
        locations.release(LOCATION_OWNER)
        if (hasSessions()) {
            persist(session.copy(ownerToken = null,
                guidancePhase = if (session.guidancePhase != IDLE) INTERRUPTED else IDLE,
                recordingPhase = if (session.recordingPhase != IDLE) INTERRUPTED else IDLE))
            lastPoint = null
        }
        publish()
    }

    private fun submit(block: suspend () -> Unit) { commands.trySend(block) }
    private fun userCommand(block: suspend () -> Unit) {
        val visibleAtRequest = appVisible
        submit {
            if (!visibleAtRequest) { mutableStatus.value = "Open the app to start or resume a session"; return@submit }
            if (!hasPermission()) { mutableStatus.value = "Allow location permission to start or resume"; return@submit }
            operationError = null
            block()
        }
    }

    private suspend fun initialize() {
        session = store.load()
        destination = session.guidanceJson?.let { runCatching { decode(it) }.getOrNull() }
        if (destination == null && session.guidancePhase != IDLE) session = session.copy(guidanceJson = null, guidancePhase = IDLE)
        track = session.trackId?.let { id -> tracks.byIdOrNull(id)?.takeIf { it.endedAt == 0L } }
        if (session.trackId != null && track == null) session = session.copy(trackId = null, recordingPhase = IDLE, linked = false)
        if (hasSessions()) {
            // After process death the last durable write (each breadcrumb stamps it) is the
            // best estimate of when recording actually stopped.
            val lastAlive = session.updatedAt.takeIf { it >= session.activeSince && it > 0 } ?: System.currentTimeMillis()
            persist(session.copy(ownerToken = null,
                guidancePhase = if (session.guidancePhase != IDLE) INTERRUPTED else IDLE,
                recordingPhase = if (session.recordingPhase != IDLE) INTERRUPTED else IDLE), now = lastAlive)
        }
        publish()
    }

    private suspend fun ensureService() {
        if (!hasLiveSessions() || service != null || serviceRequested) return
        try {
            withContext(Dispatchers.Main.immediate) {
                ContextCompat.startForegroundService(context, Intent(context, SessionForegroundService::class.java))
            }
            serviceRequested = true
        } catch (error: Exception) {
            persist(session.copy(ownerToken = null,
                guidancePhase = if (session.guidancePhase != IDLE) INTERRUPTED else IDLE,
                recordingPhase = if (session.recordingPhase != IDLE) INTERRUPTED else IDLE))
            mutableStatus.value = "Session start was blocked. Open the app and tap Resume."
        }
    }

    private suspend fun persist(next: SessionEntity, now: Long = System.currentTimeMillis()) {
        val change = ActiveTime.transition(session, next, now)
        val stamped = stamped(change.next)
        val bankTrack = change.bankTrackId
        if (bankTrack != null && change.bankMillis > 0) {
            val updated = store.saveBanking(stamped, bankTrack, change.bankMillis)
            if (updated != null && updated.id == stamped.trackId) track = updated
        } else store.save(stamped)
        session = stamped
    }
    private fun stamped(next: SessionEntity) = next.copy(updatedAt = System.currentTimeMillis(),
        ownerToken = if (next.guidancePhase == IDLE && next.recordingPhase == IDLE) null else next.ownerToken)
    private fun hasSessions() = session.guidancePhase != IDLE || session.recordingPhase != IDLE
    private fun hasLiveSessions() = session.guidancePhase in setOf(ACTIVE, PAUSED) || session.recordingPhase in setOf(ACTIVE, PAUSED)
    private fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private suspend fun publish() {
        val interrupted = session.guidancePhase == INTERRUPTED || session.recordingPhase == INTERRUPTED
        mutableRecovery.value = interrupted
        mutableGuidance.value = NavigationSessionState(destination, when (session.guidancePhase) {
            ACTIVE -> NavPhase.ACTIVE; IDLE -> NavPhase.IDLE; else -> NavPhase.PAUSED },
            interrupted = session.guidancePhase == INTERRUPTED)
        mutableRecording.value = session.trackId?.let { id -> RuntimeRecording(id, track?.startedAt ?: session.updatedAt,
            session.recordingPhase != ACTIVE, track?.pointCount ?: 0, track?.distanceMeters ?: 0.0,
            session.recordingPhase == INTERRUPTED, track?.activeMillis ?: 0, session.activeSince,
            linked = session.linked, destinationName = track?.destination?.name) }
        val active = session.guidancePhase == ACTIVE || session.recordingPhase == ACTIVE
        if (service != null && active) locations.acquire(LOCATION_OWNER) else locations.release(LOCATION_OWNER)
        val gps = locations.gpsState.value
        mutablePlan.value = if (session.guidancePhase == ACTIVE && service != null && gps.hasFix && gps.fix?.fresh() == true)
            destination?.let { planner(gps.fix, it) } else null
        mutableStatus.value = when {
            operationError != null -> operationError
            interrupted -> "Session interrupted. Tap Resume to continue."
            active && gps.permissionDenied -> "Location permission is required"
            active && gps.providerDisabled -> "Enable device location to continue"
            active && gps.error != null -> gps.error
            active && (gps.fix == null || gps.fix?.fresh() != true) -> "Waiting for a fresh location fix"
            hasSessions() && !notificationsAllowed() -> "Notifications are disabled. Enable them to see session controls."
            else -> null
        }
        val owner = service
        notificationTokens = buildMap {
            SessionCommand.entries.forEach { command ->
                currentNotificationToken(command)?.let { token -> put(command, token) }
            }
        }
        if (owner != null) {
            val stop = !hasLiveSessions()
            if (stop) { service = null; serviceRequested = false }
            withContext(Dispatchers.Main.immediate) {
                if (stop) owner.finishSessionService()
                else owner.render(mutableGuidance.value, mutableRecording.value)
            }
        }
    }

    private suspend fun onGps(gps: GpsState) {
        // The latest valid fix still carries any loss that occurred while this
        // actor was awaiting Room and its single pending sample was coalesced.
        if (gps.lossGeneration != lastObservedLossGeneration) {
            if (lastPoint != null) lossPending = true
            lastObservedLossGeneration = gps.lossGeneration
        }
        val fix = gps.fix
        if (fix == null || !gps.hasFix || !fix.fresh()) {
            // A dropout (canopy, pocket, one bad fix) is joined back to the line when the
            // next fix is plausible; otherwise it starts a new segment. See JOIN_GAP_MS.
            if (lastPoint != null) lossPending = true
            mutablePlan.value = null
            publish(); return
        }
        val newer = if (fix.elapsedRealtimeNanos > 0) fix.elapsedRealtimeNanos > lastObservedNanos
            else fix.timestamp > lastObservedTimestamp
        if (session.recordingPhase == ACTIVE && service != null && newer && fix.admittedToRecording()) {
            if (lastObservedTimestamp > 0 && fix.timestamp <= lastObservedTimestamp) gapPending = true
            lastObservedTimestamp = fix.timestamp
            lastObservedNanos = fix.elapsedRealtimeNanos
            val interval = preferences.settingsState.value.trackingIntervalSec.coerceAtLeast(1) * 1_000L
            val maximumGap = maxOf(15_000L, 3 * interval)
            val fixGap = if (fix.elapsedRealtimeNanos > 0 && lastFreshFixNanos > 0)
                (fix.elapsedRealtimeNanos - lastFreshFixNanos) / 1_000_000 else fix.timestamp - lastFreshFixTimestamp
            if (lastFreshFixTimestamp > 0 && fixGap > maximumGap) lossPending = true
            lastFreshFixTimestamp = fix.timestamp
            lastFreshFixNanos = fix.elapsedRealtimeNanos
            // Hard gaps (pause, restore, storage failure, clock regression) never bridge.
            // A GPS dropout is joined when the boat could really have covered the
            // distance in the elapsed time; otherwise it starts a new segment.
            val sinceLast = if (fix.elapsedRealtimeNanos > 0 && lastPointNanos > 0)
                (fix.elapsedRealtimeNanos - lastPointNanos) / 1_000_000 else fix.timestamp - (lastPoint?.timestamp ?: 0)
            val joinLoss = !gapPending && lossPending && lastPoint != null && sinceLast in 0..JOIN_GAP_MS
            val split = gapPending || (lossPending && !joinLoss)
            val previous = if (split) null else lastPoint
            val sample = TrackPointFilter.Sample(fix.latitude, fix.longitude, fix.accuracyMeters, fix.speedMps)
            var decision = trackFilter.evaluate(
                previous?.let { TrackPointFilter.Sample(it.latitude, it.longitude, it.accuracyMeters) },
                sample, sinceLast, if (lossPending) 0L else interval,
            )
            var restarted = false
            if (joinLoss && decision == TrackPointFilter.Decision.Reject(TrackPointFilter.Reason.IMPLAUSIBLE_JUMP)) {
                // Impossible to have sailed there: the path during the dropout is unknown.
                decision = trackFilter.evaluate(null, sample, sinceLast, 0L)
                restarted = true
            }
            // Back within the accuracy circle of the last point: the line never really broke.
            if (joinLoss && decision == TrackPointFilter.Decision.Reject(TrackPointFilter.Reason.TOO_CLOSE)) lossPending = false
            if (decision is TrackPointFilter.Decision.Accept) {
                val newSegment = split || restarted || decision.newSegment
                val next = stamped(session.copy(segment = session.segment + if (newSegment) 1 else 0))
                val id = next.trackId ?: return
                val point = TrackPoint(trackId = id, latitude = fix.latitude, longitude = fix.longitude,
                    speedMps = fix.speedMps, bearingDeg = fix.bearingDeg ?: 0f, accuracyMeters = fix.accuracyMeters,
                    timestamp = fix.timestamp, segmentId = next.segment)
                track = store.append(point, decision.distanceDelta, next)
                session = next; lastPoint = point; lastPointNanos = fix.elapsedRealtimeNanos; gapPending = false; lossPending = false
            }
        }
        publish()
    }

    /** Providers may replay a fresh cached fix sampled before Start/Resume. */
    private fun admitRecordingFromNow() {
        recordingAdmissionNanos = SystemClock.elapsedRealtimeNanos()
        recordingAdmissionTimestamp = System.currentTimeMillis()
    }

    private fun GpsFix.admittedToRecording(): Boolean =
        if (elapsedRealtimeNanos > 0) elapsedRealtimeNanos >= recordingAdmissionNanos
        else timestamp >= recordingAdmissionTimestamp

    private fun GpsFix.fresh(): Boolean {
        val age = if (elapsedRealtimeNanos > 0) (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000
            else System.currentTimeMillis() - timestamp
        return age in 0..15_000
    }
    private fun notificationsAllowed() = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context,
        Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun encode(place: SavedPlace): String = JSONObject().put("id", place.id).put("name", place.name)
        .put("latitude", place.latitude).put("longitude", place.longitude).put("category", place.category.name)
        .put("note", place.note).put("isFavorite", place.isFavorite).put("isNotify", place.isNotify)
        .put("createdAt", place.createdAt).put("updatedAt", place.updatedAt).toString()
    private fun decode(json: String): SavedPlace = JSONObject(json).let { SavedPlace(id = it.getLong("id"),
        name = it.getString("name"), latitude = it.getDouble("latitude"), longitude = it.getDouble("longitude"),
        category = PlaceCategory.valueOf(it.getString("category")), note = it.optString("note"),
        isFavorite = it.optBoolean("isFavorite"), isNotify = it.optBoolean("isNotify"),
        createdAt = it.getLong("createdAt"), updatedAt = it.getLong("updatedAt")) }

    companion object {
        /** GPS dropouts up to this long are joined to the line when the next fix is plausible. */
        const val JOIN_GAP_MS = 60_000L
        private const val IDLE = "IDLE"
        private const val ACTIVE = "ACTIVE"
        private const val PAUSED = "PAUSED"
        private const val INTERRUPTED = "INTERRUPTED"
        private const val LOCATION_OWNER = "foreground-session"
    }
}
