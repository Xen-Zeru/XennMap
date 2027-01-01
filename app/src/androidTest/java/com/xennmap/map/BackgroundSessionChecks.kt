package com.xennmap.map

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.Instrumentation
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.xennmap.MainActivity
import com.xennmap.data.local.SessionStore
import com.xennmap.data.session.SessionCoordinator
import com.xennmap.domain.model.SavedPlace
import com.xennmap.domain.model.GpsFix
import com.xennmap.domain.model.GpsSignalState
import com.xennmap.domain.model.GpsState
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.domain.repository.TrackRepository
import com.xennmap.domain.repository.PreferencesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED

/**
 * End-to-end checks for the dedicated disposable debug AVD. No fake repository, service,
 * or clock is installed. The host must continuously send varying `adb emu geo fix`
 * positions (for example around 123.86,11.19), including while Home and the display are off.
 * Run interrupt-start, kill the target process on the host, then recover to test real death.
 * background-fix-policy is a separately labelled coordinator-state fixture: its explicitly
 * named owned trip receives a few synthetic states through the real serialized actor. It
 * does not claim those callbacks came from the Android provider. All other stages use only
 * real provider GPS callbacks.
 * These stages keep only their explicitly named trips and never clear/delete existing data.
 */
class BackgroundSessionChecks(private val runner: Instrumentation) {
    private lateinit var activity: MainActivity
    private lateinit var sessions: SessionCoordinator
    private lateinit var locations: LocationRepository
    private lateinit var store: SessionStore
    private lateinit var tracks: TrackRepository
    private val owned = mutableSetOf<Long>()
    private var leaveLive = false
    private var ownsGuidance = false
    private var baseline: JSONObject? = null
    private var notificationAskedBefore: Pair<Boolean, Boolean>? = null
    private val context get() = runner.targetContext
    private val proof get() = File(context.cacheDir, "background-session-proof.json")
    private val interruptionProof get() = File(context.cacheDir, "background-interrupt-proof.json")

    fun run(stage: String) {
        try {
            check(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) { "Debug builds only" }
            check(Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk") || Build.HARDWARE in setOf("ranchu", "goldfish")) {
                "Background lifecycle checks are restricted to a disposable emulator"
            }
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            activity = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            sessions = activity.sessions
            locations = activity.locations
            store = field(sessions, "store") as SessionStore
            tracks = field(sessions, "tracks") as TrackRepository
            runBlocking {
                await("coordinator initialization") { field(sessions, "initialized") == true }
                await("visible Activity") { field(sessions, "appVisible") == true }
                when (stage) {
                    "background-run", "background-notifications-denied" -> lifecycle(stage)
                    "background-linked" -> linkedNavigation()
                    "background-interrupt-start" -> interruptStart()
                    "background-interrupt-live" -> { interruptStart(); kotlinx.coroutines.awaitCancellation() }
                    "background-recover" -> recover()
                    "background-persisted" -> persisted()
                    "background-permission-denied" -> permissionDenied()
                    "background-task-dismiss" -> taskDismiss()
                    "background-locked" -> lockedSession()
                    "background-offline-extended" -> lockedSession(300_000L)
                    "background-stale-actions" -> staleActions()
                    "background-fix-policy" -> fixPolicy()
                    "background-storage-failure" -> storageFailure()
                    else -> error("Unknown background stage: $stage")
                }
            }
            restorePermissionPreference()
            runner.finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "$stage passed\n") })
        } catch (error: Throwable) {
            if (::sessions.isInitialized && (owned.isNotEmpty() || ownsGuidance)) runBlocking {
                // Only stop a recording which this run created/adopted from its own proof.
                if (sessions.recording.value?.trackId in owned) sessions.endRecording()
                if (ownsGuidance) sessions.endGuidance()
                runCatching { await("failure cleanup", 10_000) { service() == null } }
            }
            restorePermissionPreference()
            runner.finish(Activity.RESULT_CANCELED, Bundle().apply { putString("stream", "$stage failed: ${error.stackTraceToString()}\n") })
        } finally {
            restorePermissionPreference()
            if (!leaveLive) runCatching { shell("input keyevent KEYCODE_WAKEUP"); shell("wm dismiss-keyguard") }
        }
    }

    private suspend fun requireIdle() {
        val saved = store.load()
        check(saved.guidancePhase == "IDLE" && saved.recordingPhase == "IDLE" && saved.trackId == null) {
            "Existing session present; refusing to alter it: $saved"
        }
        baseline = snapshot()
    }

    private suspend fun lockedSession(holdMillis: Long = 0) {
        requireIdle()
        val keyguard=context.getSystemService(android.app.KeyguardManager::class.java)
        check(keyguard.isDeviceSecure) { "Host must provision a temporary PIN on the isolated test AVD" }
        startGuidance();val id=startRecording("secure-lock")
        background();screenOff()
        await("secure keyguard locked") { keyguard.isKeyguardLocked }
        movingPlan("secure-keyguard-guidance");morePoints(id,"secure-keyguard-recording")
        if (holdMillis > 0) {
            val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
            check(manager.activeNetwork == null) { "Offline extended check requires no Android default network" }
            val before = tracks.points(id).size
            val started = SystemClock.elapsedRealtime()
            val startWall = System.currentTimeMillis()
            log("READY offline secure lock hold=${holdMillis}ms track=$id points=$before; keep sending movement")
            delay(holdMillis)
            val actual = tracks.points(id)
            val after = actual.size
            check(manager.activeNetwork == null && after >= before + 20)
            val added = actual.drop(before)
            check(added.first().timestamp in startWall..(startWall + 20_000L))
            check(System.currentTimeMillis() - added.last().timestamp in 0..15_000L)
            val largestGap = added.zipWithNext().maxOfOrNull { (a, b) -> b.timestamp - a.timestamp } ?: 0L
            check(largestGap <= 20_000L) { "Screen-off provider gap: $largestGap ms" }
            log("Offline lock source timestamps span=${added.last().timestamp-added.first().timestamp}ms; largestGap=${largestGap}ms; lastFixAge=${System.currentTimeMillis()-added.last().timestamp}ms")
            check(sessions.plan.value != null && !sessions.recoveryRequired.value)
            log("Offline secure lock elapsed=${SystemClock.elapsedRealtime()-started}ms; points=$before->$after; latest=${tracks.points(id).last()}")
        }
        check(keyguard.isKeyguardLocked && !context.getSystemService(android.os.PowerManager::class.java).isInteractive)
        sessions.endGuidance();sessions.endRecording();awaitStopped()
        finishProof(File(context.cacheDir,"background-secure-lock-proof.json"))
        log("Actual PIN-secure keyguard/display-off: guidance changed, Room points accumulated, cleanup passed")
    }

    private suspend fun taskDismiss() {
        requireIdle();startGuidance();awaitOwnedService()
        val token=store.load().ownerToken
        background()
        runner.runOnMainSync { activity.finishAndRemoveTask() }
        await("Activity removed from Recents") { context.getSystemService(android.app.ActivityManager::class.java).appTasks.isEmpty() }
        check(service()!=null && store.load().ownerToken==token && !sessions.recoveryRequired.value)
        movingPlan("task-dismissed-guidance")
        // Start a real new Activity after task removal; the Application/service remains alive.
        activity=runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        await("reopened Activity visible") { field(sessions,"appVisible")==true }
        check(activity.sessions===sessions && store.load().ownerToken==token && !sessions.recoveryRequired.value)
        shell("cmd statusbar expand-notifications");delay(500)
        runner.uiAutomation.takeScreenshot()?.let { bitmap -> File(context.cacheDir,"background-task-notification.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle() }
        shell("cmd statusbar collapse")
        sessions.endGuidance();background();awaitStopped();verifyBaseline()
        log("Removing task kept FGS and changing guidance; reopening reconnected to same service owner; final cleanup passed")
    }

    private suspend fun lifecycle(stage: String) {
        requireIdle()
        val notifications = notificationsAllowed()
        if (stage == "background-notifications-denied") check(!notifications) { "Host must deny notification permission first" }
        if (!notifications) {
            // Keep the host-controlled denial stable: an automatic first-use dialog would
            // foreground the permission controller during the Home/display-off assertions.
            val permissionPrefs = context.getSharedPreferences("session-permissions", android.content.Context.MODE_PRIVATE)
            notificationAskedBefore = permissionPrefs.contains("notification-asked") to permissionPrefs.getBoolean("notification-asked", false)
            check(permissionPrefs.edit().putBoolean("notification-asked", true).commit())
        }
        check(hasLocationPermission()) { "Host must grant fine/coarse location before background-run" }

        // Guidance alone must keep the real provider/plan alive after Home and screen-off.
        startGuidance()
        awaitOwnedService()
        if (!notifications) await("disabled notification explanation") { sessions.status.value.orEmpty().contains("Notifications are disabled") }
        check(sessions.recording.value == null)
        val stableNotificationPostTime = if (notifications) {
            await("initial fresh guidance before notification baseline") { sessions.plan.value != null && sessions.status.value == null }
            await("fresh notification content rendered") { context.getSystemService(NotificationManager::class.java).activeNotifications.firstOrNull { it.id==1001 }?.notification?.extras?.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()=="Tap to open XennMap" }
            notificationPendingIntent("Pause guidance")
            delay(700) // Initial startForeground/onStartCommand promotion may both post.
            activeNotificationPostTime()
        } else null
        background()
        movingPlan("guidance-only-home")
        screenOff()
        movingPlan("guidance-only-screen-off")
        if (notifications) {
            check(activeNotificationPostTime() == stableNotificationPostTime) {
                "GPS/compass-only updates reposted unchanged notification: ${notificationSummary()}"
            }
            log("Notification postTime stayed $stableNotificationPostTime through Home/screen-off GPS and compass updates")
            notificationAction("Pause guidance")
            await("notification pause guidance") { sessions.guidance.value.isPaused && sessions.plan.value == null }
            notificationAction("Resume guidance")
            await("notification resume guidance") { sessions.guidance.value.isActive }
            notificationAction("Stop guidance")
        } else sessions.endGuidance()
        awaitStopped()
        verifyBaseline()
        foreground()

        // Recording alone accumulates real provider fixes in Room in both background states.
        val first = startRecording("recording-only")
        check(!sessions.guidance.value.isRunning)
        background()
        morePoints(first, "recording-only-home")
        screenOff()
        morePoints(first, "recording-only-screen-off")
        if (notifications) notificationAction("Pause recording") else sessions.pauseRecording()
        await("record-only pause releases GPS but keeps FGS") { sessions.recording.value?.isPaused==true && !locations.gpsState.value.isStarted && service()!=null }
        val alonePaused=tracks.points(first).size;delay(1500);check(tracks.points(first).size==alonePaused)
        if (notifications) notificationAction("Resume recording") else sessions.resumeRecording()
        morePoints(first,"recording-only-resumed")
        check(tracks.points(first).map { it.segmentId }.distinct().size>=2)
        if (notifications) notificationAction("Stop recording") else sessions.endRecording()
        await("recording-only finalized") { tracks.observeTracks().first().single { it.id == first }.endedAt > 0 }
        awaitStopped()
        foreground()

        startGuidance()
        val both = startRecording("guidance-and-recording")
        await("both active") { sessions.guidance.value.isActive && sessions.recording.value?.isPaused == false }
        recreate()
        background()
        morePoints(both, "both-home")
        movingPlan("both-home")
        screenOff()
        morePoints(both, "both-screen-off")
        movingPlan("both-screen-off")

        if (notifications) notificationAction("Pause recording") else sessions.pauseRecording()
        await("recording paused") { sessions.recording.value?.isPaused == true }
        // A queue barrier: PAUSED is persisted before the point count is captured.
        val paused = tracks.points(both).size
        movingPlan("recording-paused-guidance-live")
        check(tracks.points(both).size == paused) { "Recording appended while paused" }
        assertLocationOwner()
        check(sessions.guidance.value.isActive)
        if (notifications) notificationAction("Resume recording") else sessions.resumeRecording()
        await("recording resumed") { sessions.recording.value?.isPaused == false }
        morePoints(both, "recording-resumed")
        check(tracks.points(both).map { it.segmentId }.distinct().size >= 2) { "Pause/resume did not create a segment" }

        // Stop recording keeps guidance, its plan and the shared location lease alive.
        if (notifications) notificationAction("Stop recording") else sessions.endRecording()
        await("independent stop recording") { sessions.recording.value == null }
        check(sessions.guidance.value.isActive && service() != null)
        movingPlan("stop-recording-preserves-guidance")
        foreground()
        val last = startRecording("stop-guidance-preserves-recording")
        background()
        if (notifications) notificationAction("Stop guidance") else sessions.endGuidance()
        await("independent stop guidance") { !sessions.guidance.value.isRunning && sessions.plan.value == null }
        check(sessions.recording.value?.trackId == last && service() != null)
        morePoints(last, "stop-guidance-preserves-recording")
        providerLoss(last)
        if (notifications) notificationAction("Stop recording") else sessions.endRecording()
        awaitStopped()
        finishProof(proof)
        log("Real FGS guidance-only/recording-only/both, Home/display-off, recreation, independent controls, GPS-off and cleanup passed")
    }

    /**
     * Navigate Record (v1.0.7): startNavigation starts guidance and a linked recording together;
     * the linked notification's Pause/Resume/End act on both, and End saves a track with its destination.
     */
    private suspend fun linkedNavigation() {
        requireIdle()
        check(hasLocationPermission()) { "Host must grant fine/coarse location before background-linked" }
        val notifications = notificationsAllowed()
        ownsGuidance = true
        val place = destination()
        sessions.startNavigation(place)
        await("linked navigation started") {
            sessions.guidance.value.isActive && sessions.recording.value?.linked == true && sessions.recording.value?.isPaused == false
        }
        val id = requireNotNull(sessions.recording.value).trackId
        check(owned.add(id))
        awaitOwnedService()
        check(store.load().linked) { "Session must persist the link" }
        check(tracks.byIdOrNull(id)?.destination?.name == place.name) { "Record must carry its destination" }
        background()
        morePoints(id, "linked-home")
        movingPlan("linked-home")

        if (notifications) notificationAction("Pause navigation") else sessions.pauseGuidance()
        await("linked pause pauses both") { sessions.guidance.value.isPaused && sessions.recording.value?.isPaused == true }
        val paused = tracks.points(id).size; delay(1500); check(tracks.points(id).size == paused) { "Appended while paused" }
        if (notifications) notificationAction("Resume navigation") else sessions.resumeRecording()
        await("linked resume resumes both") { sessions.guidance.value.isActive && sessions.recording.value?.isPaused == false }
        morePoints(id, "linked-resumed")

        if (notifications) notificationAction("End navigation") else sessions.endRecording()
        await("linked end ends both") { !sessions.guidance.value.isRunning && sessions.recording.value == null }
        ownsGuidance = false
        val saved = requireNotNull(tracks.byIdOrNull(id))
        check(saved.endedAt > 0 && saved.destination?.name == place.name && saved.name.startsWith("To ${place.name}")) { "Record not finalized: $saved" }
        check(!store.load().linked)
        awaitStopped()
        foreground()

        // A free trip in progress is adopted by navigation instead of starting a second recording.
        val free = startRecording("linked-adopt")
        check(sessions.recording.value?.linked == false)
        ownsGuidance = true
        sessions.startNavigation(place)
        await("free trip adopted") { sessions.guidance.value.isActive && sessions.recording.value?.trackId == free && sessions.recording.value?.linked == true }
        check(tracks.byIdOrNull(free)?.destination?.name == place.name)
        sessions.endGuidance()
        await("adopted record ended with guidance") { !sessions.guidance.value.isRunning && sessions.recording.value == null }
        check(tracks.byIdOrNull(free)?.endedAt?.let { it > 0 } == true)
        ownsGuidance = false
        background() // The visible UI legitimately holds GPS; the lease check needs Home.
        awaitStopped()
        log("Linked Navigate Record: start, notification pause/resume/end on both, destination snapshot and free-trip adoption passed")
    }

    private suspend fun interruptStart() {
        requireIdle()
        startGuidance()
        val id = startRecording("process-death-recovery")
        background()
        morePoints(id, "interrupt-start")
        val saved = store.load()
        check(saved.guidancePhase == "ACTIVE" && saved.recordingPhase == "ACTIVE" && saved.ownerToken != null)
        interruptionProof.writeText(JSONObject().put("id", id).put("baseline", baseline)
            .put("beforeSegment", saved.segment).put("beforePoints", pointsJson(id))
            .put("oldOwner", saved.ownerToken).toString())
        leaveLive = true
        log("READY background-interrupt-kill id=$id owner=${saved.ownerToken}; host must kill target process then run background-recover")
    }

    private suspend fun recover() {
        val expected = JSONObject(interruptionProof.readText())
        val id = expected.getLong("id")
        baseline = expected.getJSONObject("baseline")
        owned.add(id)
        await("persisted interrupted session after real process death") {
            val saved = store.load()
            saved.guidancePhase == "INTERRUPTED" && saved.recordingPhase == "INTERRUPTED"
        }
        val saved = store.load()
        check(saved.trackId == id && saved.ownerToken == null)
        ownsGuidance = true
        check(sessions.recording.value?.interrupted == true && sessions.guidance.value.interrupted && sessions.recoveryRequired.value)
        check(service() == null && sessions.plan.value == null) { "Recovery automatically restarted foreground work" }
        check(pointsJson(id).toString() == expected.getJSONArray("beforePoints").toString()) { "Points changed while interrupted" }
        background()
        await("no background provider before explicit recovery") { !locations.gpsState.value.isStarted }
        delay(1_500)
        check(service() == null && store.load().ownerToken == null)
        foreground()

        // Resume each session independently, including a paused/interrupted other feature.
        sessions.resumeGuidance()
        awaitOwnedService()
        check(sessions.recording.value?.interrupted == true)
        background()
        movingPlan("recover-guidance-only")
        check(pointsJson(id).toString() == expected.getJSONArray("beforePoints").toString())
        foreground()
        sessions.resumeRecording()
        await("recover same recording") { sessions.recording.value?.let { it.trackId == id && !it.isPaused && !it.interrupted } == true }
        check(store.load().segment > expected.getInt("beforeSegment"))
        check(store.load().ownerToken != expected.getString("oldOwner"))
        recreate()
        background()
        morePoints(id, "recover-same-track-new-segment")
        val points = tracks.points(id)
        check(points.any { it.segmentId > expected.getInt("beforeSegment") })
        sessions.endGuidance()
        sessions.endRecording()
        awaitStopped()
        finishProof(proof)
        log("Actual process death restored INTERRUPTED without auto-FGS; explicit independent resume retained track and created a new segment")
    }

    private suspend fun persisted() {
        val expected = JSONObject(proof.readText())
        baseline = expected.getJSONObject("baseline")
        val ids = expected.getJSONArray("owned")
        for (i in 0 until ids.length()) owned.add(ids.getLong(i))
        val completed = expected.getJSONObject("completed")
        owned.forEach { id ->
            val track = tracks.observeTracks().first().single { it.id == id }
            val row = completed.getJSONObject(id.toString())
            check(track.endedAt > 0 && track.name == row.getString("name"))
            check(pointsJson(id).toString() == row.getJSONArray("points").toString())
            check(track.pointCount == tracks.points(id).size && abs(track.distanceMeters - row.getDouble("distance")) < 0.001)
        }
        check(store.load().trackId == null && !sessions.guidance.value.isRunning && service() == null)
        verifyBaseline(allowLaterTrips = true)
        log("Across-process finalized track totals/coordinates/segments and original data preservation passed")
    }

    private suspend fun permissionDenied() {
        requireIdle()
        check(!hasLocationPermission()) { "Host must revoke both location permissions before this stage" }
        startGuidance()
        sessions.startRecording()
        await("location denial message") { sessions.status.value.orEmpty().contains("Allow location permission") }
        check(store.load().trackId == null && store.load().guidancePhase == "IDLE")
        check(service() == null && sessions.recording.value == null && !sessions.guidance.value.isRunning)
        verifyBaseline()
        log("Permission-denied start is rejected without service or track creation")
    }

    /** Real notification identities; no coordinator command or token is forged here. */
    private suspend fun staleActions() {
        requireIdle()
        check(notificationsAllowed()) { "Grant notifications before background-stale-actions" }
        val samePlace = destination()
        ownsGuidance = true
        sessions.startGuidance(samePlace)
        awaitOwnedService()
        val oldGuidanceStop = notificationPendingIntent("Stop guidance")
        sessions.startGuidance(samePlace)
        // Identical destination values must still rotate the guidance command identity.
        await("new same-place guidance notification identity") {
            context.getSystemService(NotificationManager::class.java).activeNotifications
                .singleOrNull { it.id == 1001 }?.notification?.actions
                ?.singleOrNull { it.title.toString() == "Stop guidance" }?.actionIntent?.let { it != oldGuidanceStop } == true
        }
        oldGuidanceStop.send()
        delay(800)
        serialized { check(sessions.guidance.value.isActive && store.load().guidancePhase == "ACTIVE") }
        log("Stale actual Stop guidance PendingIntent rejected after same-place replacement")

        val oldId = startRecording("stale-action-old-track")
        val oldRecordingStop = notificationPendingIntent("Stop recording")
        oldRecordingStop.send()
        await("old recording finalized") { sessions.recording.value == null && tracks.observeTracks().first().single { it.id == oldId }.endedAt > 0 }
        val newId = startRecording("stale-action-new-track")
        await("new recording notification identity") {
            context.getSystemService(NotificationManager::class.java).activeNotifications
                .singleOrNull { it.id == 1001 }?.notification?.actions
                ?.singleOrNull { it.title.toString() == "Stop recording" }?.actionIntent?.let { it != oldRecordingStop } == true
        }
        oldRecordingStop.send()
        delay(800)
        serialized {
            check(sessions.recording.value?.trackId == newId && store.load().recordingPhase == "ACTIVE")
            check(tracks.observeTracks().first().single { it.id == newId }.endedAt == 0L)
        }
        log("Stale actual Stop recording PendingIntent rejected for replacement track $newId")
        background()
        notificationAction("Stop recording")
        await("current recording stop still works") { sessions.recording.value == null }
        notificationAction("Stop guidance")
        awaitStopped()
        verifyBaseline()
        File(context.cacheDir, "background-stale-actions-proof.json").writeText(JSONObject()
            .put("baseline", baseline).put("owned", JSONArray(owned.toList()))
            .put("samePlaceGuidanceReplacementRejectedOldAction", true)
            .put("newTrackRejectedOldAction", true).toString())
    }

    /** Actual Room failures and real provider callbacks, limited to this run's owned trip. */
    private suspend fun storageFailure() {
        requireIdle()
        check(notificationsAllowed()) { "Grant notifications before background-storage-failure" }
        val suffix = SystemClock.elapsedRealtimeNanos().toString()
        val attachTrigger = "background_attach_failure_$suffix"
        val appendTrigger = "background_append_failure_$suffix"
        var id: Long? = null
        try {
            testSql("""CREATE TRIGGER $attachTrigger BEFORE INSERT ON session_state
                WHEN NEW.ownerToken IS NOT NULL
                BEGIN SELECT RAISE(ABORT, 'isolated attach failure'); END""".trimIndent())
            sessions.startRecording()
            await("owned recording created before injected attach failure") { sessions.recording.value != null }
            val ownedId = requireNotNull(sessions.recording.value).trackId
            id = ownedId
            check(owned.add(ownedId))
            val track = tracks.observeTracks().first().single { it.id == ownedId }
            tracks.updateTrack(track.copy(name = "XennMap background validation isolated storage failure ${System.currentTimeMillis()}"))
            await("failed FGS owner persistence interrupts same recording") {
                sessions.recording.value?.let { it.trackId == ownedId && it.interrupted } == true && service() == null
            }
            background()
            await("failed attach releases service location lease") {
                "foreground-session" !in locationOwners() && !locations.gpsState.value.isStarted
            }
            await("failed attach removes orphan foreground notification") {
                context.getSystemService(NotificationManager::class.java).activeNotifications.none { it.id == 1001 }
            }
            delay(500) // Cover any second attachment queued by onStartCommand promotion.
            val interrupted = store.load()
            check(interrupted.trackId == ownedId && interrupted.recordingPhase == "INTERRUPTED" && interrupted.ownerToken == null)
            check(service() == null && sessions.recoveryRequired.value && tracks.points(ownedId).isEmpty())
            check(sessions.status.value.orEmpty().contains("isolated attach failure"))
            log("Injected Room owner-save failure retained track $ownedId as INTERRUPTED and removed FGS, notification and GPS lease")
            testSql("DROP TRIGGER IF EXISTS $attachTrigger")

            foreground()
            sessions.resumeRecording()
            await("explicit resume after attach write failure") {
                sessions.recording.value?.let { it.trackId == ownedId && !it.interrupted && !it.isPaused } == true
            }
            awaitOwnedService()
            background()
            morePoints(ownedId, "storage-attach-failure-resumed")
            check(store.load().segment > interrupted.segment)

            var beforePoints = emptyList<com.xennmap.domain.model.TrackPoint>()
            var beforeTrack: com.xennmap.domain.model.Track? = null
            serialized {
                // Install and snapshot together so no provider append can slip between them.
                testSql("""CREATE TRIGGER $appendTrigger BEFORE INSERT ON track_points
                    WHEN NEW.trackId = $ownedId
                    BEGIN SELECT RAISE(ABORT, 'isolated append failure'); END""".trimIndent())
                beforePoints = tracks.points(ownedId)
                beforeTrack = tracks.observeTracks().first().single { it.id == ownedId }
            }
            val prior = requireNotNull(beforeTrack)
            log("READY background-storage-append-failure id=$ownedId; keep sending varying real GPS fixes")
            await("Room append failure status reaches application state") {
                sessions.status.value.orEmpty().contains("isolated append failure")
            }
            await("Room append failure reaches actual foreground notification") {
                context.getSystemService(NotificationManager::class.java).activeNotifications
                    .singleOrNull { it.id == 1001 }?.notification?.extras
                    ?.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
                    ?.contains("isolated append failure") == true
            }
            delay(1_500) // More real fixes must continue to fail without partial writes.
            serialized {
                check(tracks.points(ownedId) == beforePoints) { "Failed Room append changed persisted point rows" }
                val failedTrack = tracks.observeTracks().first().single { it.id == ownedId }
                check(failedTrack == prior) { "Failed Room append changed track totals or identity" }
                check(store.load().trackId == ownedId && store.load().segment == beforePoints.last().segmentId)
                check(field(sessions, "gapPending") == true)
                testSql("DROP TRIGGER IF EXISTS $appendTrigger")
            }
            log("READY background-storage-append-restored id=$ownedId; next real fix must start a segment without a bridge")
            await("first real point after Room append failure") { tracks.points(ownedId).size > beforePoints.size }
            serialized {
                val recovered = tracks.points(ownedId)
                val added = recovered.drop(beforePoints.size)
                check(added.isNotEmpty() && added.first().segmentId == beforePoints.last().segmentId + 1)
                // Polling can observe several provider fixes on a busy emulator. Sum only
                // edges inside each segment: the first recovered fix contributes zero.
                val legitimateDistance = (listOf(beforePoints.last()) + added).zipWithNext().sumOf { (a, b) ->
                    if (a.segmentId == b.segmentId) com.xennmap.utils.GeoUtils.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                    else 0.0
                }
                val recoveredTrack = tracks.observeTracks().first().single { it.id == ownedId }
                check(recoveredTrack.pointCount == prior.pointCount + added.size)
                check(abs(recoveredTrack.distanceMeters - prior.distanceMeters - legitimateDistance) < 0.01) {
                    "Room failure recovery added a bridge across the failed-write gap"
                }
                log("Real provider recovered after append rollback: ${added.size} new points; first segment=${added.first().segmentId}; first-point distance delta=0")
            }
            sessions.endRecording()
            awaitStopped()
            finishProof(File(context.cacheDir, "background-storage-failure-proof.json"))
        } finally {
            // These unique triggers are this test's only schema artifacts. Never delete rows.
            try { testSql("DROP TRIGGER IF EXISTS $appendTrigger") }
            finally { testSql("DROP TRIGGER IF EXISTS $attachTrigger") }
            if (id != null && sessions.recording.value?.trackId == id) {
                sessions.endRecording()
                await("storage failure fixture recording finalized") { sessions.recording.value == null }
            }
        }
    }

    private fun testSql(statement: String) {
        SQLiteDatabase.openDatabase(context.getDatabasePath("xennmap.db").path, null, SQLiteDatabase.OPEN_READWRITE)
            .use { it.execSQL(statement) }
    }

    /**
     * A serialized state fixture on a separately named, owned Room trip. Provider lifecycle
     * coverage belongs to background-run; this stage tests only coordinator fix decisions.
     * Hold the host emulator at one coordinate throughout this stage.
     */
    private suspend fun fixPolicy() {
        requireIdle()
        val preferences = field(sessions, "preferences") as PreferencesRepository
        val originalInterval = preferences.settingsState.value.trackingIntervalSec
        var id: Long? = null
        try {
            preferences.setTrackingInterval(10)
            await("fixture tracking interval") { preferences.settingsState.value.trackingIntervalSec == 10 }
            id = startRecording("STATE FIXTURE policy synthetic callbacks")
            val ownedId = requireNotNull(id)
            background()
            log("READY background-fix-policy id=$ownedId; hold real emulator GPS at one fixed coordinate")
            await("first real provider point before policy fixture") { tracks.points(ownedId).isNotEmpty() }
            var coalescedCount=0
            var coalescedSegment=0
            var coalescedDistance=0.0
            serialized {
                val initial = tracks.points(ownedId)
                check(initial.size == 1) { "Hold GPS stationary for policy fixture; got ${initial.size} initial points" }
                val first = initial.single()
                val firstNanos = field(sessions, "lastPointNanos") as Long
                val initialDistance = tracks.observeTracks().first().single { it.id == ownedId }.distanceMeters
                check(firstNanos > 0)
                val duplicate = GpsFix(first.latitude, first.longitude, first.accuracyMeters.coerceAtLeast(1f), first.speedMps,
                    first.bearingDeg, first.timestamp, firstNanos)
                fixtureGps(duplicate)
                fixtureGps(duplicate.copy(bearingDeg = (first.bearingDeg + 90f) % 360f))
                check(tracks.points(ownedId).size == initial.size) { "Duplicate/compass-only fix appended" }

                // Exercise the distance filter after the interval has actually elapsed,
                // using real wall/monotonic time rather than future-dated samples.
                val remainingMillis = 10_100L - (SystemClock.elapsedRealtimeNanos() - firstNanos) / 1_000_000L
                if (remainingMillis > 0) delay(remainingMillis)
                fun fresh(lat: Double = first.latitude, lon: Double = first.longitude): GpsFix =
                    GpsFix(lat, lon, 4f, 0f, 90f, System.currentTimeMillis(), SystemClock.elapsedRealtimeNanos())
                val stationary = fresh()
                fixtureGps(stationary)
                check((field(sessions, "lastObservedNanos") as Long) == stationary.elapsedRealtimeNanos)
                check((field(sessions, "lastFreshFixNanos") as Long) == stationary.elapsedRealtimeNanos)
                check(tracks.points(ownedId).size == initial.size) { "Fresh stationary fix appended after tracking interval" }

                delay(2) // Keep positive monotonic and wall timestamps strictly ordered.
                val baselineFix = fresh(first.latitude + 0.001)
                fixtureGps(baselineFix)
                val beforeGap = tracks.points(ownedId)
                check(beforeGap.size == initial.size + 1) { "Moved fixture point after interval was not accepted" }
                val distanceBeforeGap = tracks.observeTracks().first().single { it.id == ownedId }.distanceMeters
                check(distanceBeforeGap > initialDistance)
                val lastSegment = beforeGap.last().segmentId
                val stale = fresh().copy(timestamp = System.currentTimeMillis() - 16_000,
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - 16_000_000_000L)
                check(stale.elapsedRealtimeNanos > 0) { "Policy fixture requires emulator uptime above sixteen seconds" }
                fixtureGps(stale)
                check(tracks.points(ownedId).size == beforeGap.size && field(sessions, "lossPending") == true)
                delay(2)
                val resumed = fresh(first.latitude + 0.002)
                check((resumed.elapsedRealtimeNanos - baselineFix.elapsedRealtimeNanos) in 1..9_999_999_999L)
                fixtureGps(resumed)
                val afterGap = tracks.points(ownedId)
                check(afterGap.size == beforeGap.size + 1) { "Fresh fix following stale gap must bypass 10s interval" }
                check(afterGap.last().segmentId == lastSegment + 1) { "Stale fix did not create exactly one segment" }
                check(tracks.observeTracks().first().single { it.id == ownedId }.distanceMeters == distanceBeforeGap) {
                    "Gap recovery added a synthetic bridge to distance"
                }
                log("STATE FIXTURE: duplicate/compass suppressed; stationary accepted as fresh without append; 16s stale rejected; implausible jump after dropout starts new segment with zero distance delta")
                // Blocked actor: StateFlow collectors enqueue only the latest sample.
                // Preserve the loss generation even if no-fix itself is never processed.
                @Suppress("UNCHECKED_CAST")
                val source=field(locations,"mutableGps") as kotlinx.coroutines.flow.MutableStateFlow<GpsState>
                val saved=source.value
                val lost=saved.copy(fix=null,signal=GpsSignalState.NO_FIX,lossGeneration=saved.lossGeneration+1)
                source.value=lost;delay(30)
                source.value=lost.copy(fix=fresh(first.latitude+0.003),signal=GpsSignalState.GOOD,isStarted=true)
                delay(30)
                coalescedCount=afterGap.size+1
                coalescedSegment=afterGap.last().segmentId+1
                coalescedDistance=distanceBeforeGap
            }
            await("coalesced confirmed loss records first point") { tracks.points(ownedId).size>=coalescedCount }
            serialized {
                check(tracks.points(ownedId).last().segmentId==coalescedSegment)
                check(tracks.observeTracks().first().single { it.id==ownedId }.distanceMeters==coalescedDistance)
            }
            log("STATE FIXTURE: lost→fresh while actor blocked preserved generation and split segment without bridge")
            // v1.0.8: a short dropout followed by a fix the boat could really reach joins the line.
            var joinCount=0
            var joinSegment=0
            var joinDistance=0.0
            serialized {
                val before=tracks.points(ownedId)
                val last=before.last()
                joinCount=before.size+1
                joinSegment=last.segmentId
                joinDistance=tracks.observeTracks().first().single { it.id==ownedId }.distanceMeters
                delay(2_000) // 20 m in 2 s = 10 m/s: plausible for a boat.
                @Suppress("UNCHECKED_CAST")
                val source=field(locations,"mutableGps") as kotlinx.coroutines.flow.MutableStateFlow<GpsState>
                val saved=source.value
                val lost=saved.copy(fix=null,signal=GpsSignalState.NO_FIX,lossGeneration=saved.lossGeneration+1)
                source.value=lost;delay(30)
                source.value=lost.copy(fix=GpsFix(last.latitude+0.00018,last.longitude,4f,10f,0f,
                    System.currentTimeMillis(),SystemClock.elapsedRealtimeNanos()),signal=GpsSignalState.GOOD,isStarted=true)
                delay(30)
            }
            await("plausible fix after dropout records a point") { tracks.points(ownedId).size>=joinCount }
            serialized {
                check(tracks.points(ownedId).last().segmentId==joinSegment) { "Short plausible dropout split the segment" }
                val added=tracks.observeTracks().first().single { it.id==ownedId }.distanceMeters-joinDistance
                check(added in 15.0..25.0) { "Joined dropout should add ~20 m, added $added" }
                check(field(sessions,"lossPending")==false)
            }
            log("STATE FIXTURE: short dropout + plausible fix joined the same segment and counted its distance")
            sessions.pauseRecording()
            await("policy pause drained provider") { sessions.recording.value?.isPaused==true && !locations.gpsState.value.isStarted }
            val cached=GpsFix(11.3,123.9,4f,0f,0f,System.currentTimeMillis(),SystemClock.elapsedRealtimeNanos())
            delay(10)
            val cachedChecked=CompletableDeferred<Unit>()
            serialized {
                // Enqueue both while GPS is paused: a newly registered provider callback
                // cannot slip between Resume and the cached-sample assertion.
                sessions.resumeRecording()
                @Suppress("UNCHECKED_CAST")
                val queue=field(sessions,"commands") as Channel<suspend () -> Unit>
                queue.send {
                    try {
                        check(store.load().recordingPhase=="ACTIVE")
                        check(field(sessions,"lastPoint")==null)
                        check(cached.elapsedRealtimeNanos>(field(sessions,"lastObservedNanos") as Long))
                        val before=tracks.points(ownedId).size
                        fixtureGps(cached)
                        check(tracks.points(ownedId).size==before) { "Cached pre-Resume fix was recorded" }
                        cachedChecked.complete(Unit)
                    } catch(error:Throwable) { cachedChecked.completeExceptionally(error) }
                }
            }
            withTimeout(10000) { cachedChecked.await() }
            log("STATE FIXTURE: ordinarily fresh cached fix sampled before Resume rejected before recording filters")
            sessions.endRecording()
            awaitStopped()
            finishProof(File(context.cacheDir, "background-fix-policy-proof.json"))
        } finally {
            if (id != null && sessions.recording.value?.trackId == id) {
                sessions.endRecording()
                await("policy fixture finalized before restoring interval") { sessions.recording.value == null }
            }
            preferences.setTrackingInterval(originalInterval)
            await("original tracking interval restored") { preferences.settingsState.value.trackingIntervalSec == originalInterval }
        }
    }

    /** Execute fixture assertions on the same actor as production commands and GPS. */
    private suspend fun serialized(block: suspend () -> Unit) {
        @Suppress("UNCHECKED_CAST")
        val channel = field(sessions, "commands") as Channel<suspend () -> Unit>
        val completed = CompletableDeferred<Unit>()
        channel.send {
            try { block(); completed.complete(Unit) }
            catch (error: Throwable) { completed.completeExceptionally(error) }
        }
        withTimeout(30_000) { completed.await() }
    }

    private suspend fun fixtureGps(fix: GpsFix) {
        val method = SessionCoordinator::class.java.getDeclaredMethod("onGps", GpsState::class.java, Continuation::class.java)
            .apply { isAccessible = true }
        val state = GpsState(fix = fix, signal = GpsSignalState.GOOD, isStarted = true, lossGeneration=locations.gpsState.value.lossGeneration)
        suspendCoroutine<Unit> { continuation ->
            try {
                if (method.invoke(sessions, state, continuation) !== COROUTINE_SUSPENDED) continuation.resume(Unit)
            } catch (error: Throwable) { continuation.resumeWithException(error.cause ?: error) }
        }
    }

    private suspend fun providerLoss(id: Long) {
        val wasEnabled = shell("cmd location is-location-enabled").trim()
        check(wasEnabled == "true") { "Expected enabled device GPS; cmd location returned $wasEnabled" }
        try {
            shell("cmd location set-location-enabled false")
            locations.refresh()
            await("device GPS disabled status") { locations.gpsState.value.providerDisabled }
            val count = tracks.points(id).size
            delay(2_000)
            check(tracks.points(id).size == count && service() != null)
            check(sessions.status.value.orEmpty().contains("location", ignoreCase = true))
        } finally {
            shell("cmd location set-location-enabled true")
            locations.refresh()
        }
        morePoints(id, "provider-restored")
        check(tracks.points(id).map { it.segmentId }.distinct().size >= 2) { "Provider loss must create a gap segment" }
    }

    private suspend fun startRecording(label: String): Long {
        sessions.startRecording()
        await("new $label recording") { sessions.recording.value != null }
        val id = requireNotNull(sessions.recording.value).trackId
        check(owned.add(id)) { "Expected a new track for $label" }
        awaitOwnedService()
        val track = tracks.observeTracks().first().single { it.id == id }
        tracks.updateTrack(track.copy(name = "XennMap background validation $label ${System.currentTimeMillis()}"))
        return id
    }

    private suspend fun morePoints(id: Long, marker: String) {
        val before = tracks.points(id).size
        log("READY background-$marker id=$id points=$before; send varying real emulator GPS fixes")
        await("new real GPS points at $marker") { tracks.points(id).size >= before + 2 }
        val points = tracks.points(id)
        check(points.takeLast(2).map { it.latitude to it.longitude }.distinct().size == 2) { "Host must vary coordinates" }
        check(points.all { it.timestamp > 0 })
        assertLocationOwner()
        log("background-$marker: ${points.size} points, gpsMonotonicNanos=${locations.gpsState.value.fix?.elapsedRealtimeNanos}")
    }

    private suspend fun movingPlan(marker: String) {
        log("READY background-$marker plan; send varying real emulator GPS fixes")
        await("initial plan at $marker") { sessions.plan.value != null }
        val before = requireNotNull(sessions.plan.value)
        val nanos = locations.gpsState.value.fix?.elapsedRealtimeNanos ?: 0L
        await("changing background guidance plan at $marker") {
            val next = sessions.plan.value
            next != null && abs(next.distanceMeters - before.distanceMeters) > 1.0 &&
                next.bearingDeg.isFinite() && abs(next.bearingDeg - before.bearingDeg) > .001 &&
                (locations.gpsState.value.fix?.elapsedRealtimeNanos ?: 0) > nanos
        }
        assertLocationOwner()
        log("background-$marker plan changed ${before.distanceMeters} -> ${sessions.plan.value?.distanceMeters} m; true bearing ${before.bearingDeg} -> ${sessions.plan.value?.bearingDeg} degrees")
    }

    private suspend fun recreate() {
        val oldActivity = activity
        val owner = store.load().ownerToken
        val before = store.load()
        val replacement = java.util.concurrent.atomic.AtomicReference<MainActivity?>()
        val app = context.applicationContext as Application
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { if (a is MainActivity && a !== oldActivity) replacement.set(a) }
            override fun onActivityCreated(a: Activity, state: Bundle?) = Unit
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        }
        app.registerActivityLifecycleCallbacks(callbacks)
        try {
            runner.runOnMainSync { oldActivity.recreate() }
            await("Activity recreation") { replacement.get() != null }
            activity = requireNotNull(replacement.get())
            check(activity.sessions === sessions && activity.locations === locations)
            val after = store.load()
            check(after.ownerToken == owner && after.trackId == before.trackId && after.guidancePhase == before.guidancePhase && after.recordingPhase == before.recordingPhase)
            check(!sessions.recoveryRequired.value && service() != null) { "Activity recreation falsely interrupted a live service" }
            log("Activity recreation retained the application coordinator, FGS owner and live session")
        } finally {
            app.unregisterActivityLifecycleCallbacks(callbacks)
        }
    }

    private suspend fun background() {
        shell("input keyevent KEYCODE_HOME")
        await("Home background") { field(sessions, "appVisible") == false }
    }

    private suspend fun screenOff() {
        shell("input keyevent KEYCODE_SLEEP")
        delay(500)
        val power = context.getSystemService(android.os.PowerManager::class.java)
        check(!power.isInteractive) { "Display did not turn off" }
        check(field(sessions, "appVisible") == false)
    }

    private suspend fun foreground() {
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        runner.runOnMainSync {
            activity.startActivity(Intent(activity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
        await("foreground app") { field(sessions, "appVisible") == true }
    }

    private fun activeNotificationPostTime(): Long = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.single { it.id == 1001 }.postTime

    private fun notificationSummary(): String = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.joinToString { posted ->
            "id=${posted.id} postTime=${posted.postTime} title=${posted.notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)} actions=${posted.notification.actions?.joinToString { it.title.toString() }}"
        }

    private suspend fun notificationPendingIntent(title: String): PendingIntent {
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            await("notification action $title") {
                manager.activeNotifications.any { it.id == 1001 && it.notification.actions?.any { action -> action.title.toString() == title } == true }
            }
        } catch (error: Throwable) {
            throw AssertionError("Notification action $title unavailable; actual=${notificationSummary()}", error)
        }
        val action = manager.activeNotifications.single { it.id == 1001 }.notification.actions.single { it.title.toString() == title }
        check(action.actionIntent.creatorPackage == context.packageName)
        return action.actionIntent
    }

    private suspend fun notificationAction(title: String) {
        notificationPendingIntent(title).send()
        log("Sent actual service notification PendingIntent: $title")
    }

    private suspend fun awaitOwnedService() {
        await("real foreground service ownership") { service() != null && store.load().ownerToken != null }
        assertLocationOwner()
    }

    private suspend fun awaitStopped() {
        await("all sessions and service stopped") {
            val saved = store.load()
            saved.guidancePhase == "IDLE" && saved.recordingPhase == "IDLE" && saved.ownerToken == null && service() == null
        }
        await("location lease released in background") { !locations.gpsState.value.isStarted && locations.gpsState.value.fix == null }
        check("foreground-session" !in locationOwners())
        check("foreground-ui" !in locationOwners())
        await("foreground notification removed") { context.getSystemService(NotificationManager::class.java).activeNotifications.none { it.id == 1001 } }
    }

    private suspend fun assertLocationOwner() {
        await("shared service GPS owner") { "foreground-session" in locationOwners() && locations.gpsState.value.isStarted }
        val fix = locations.gpsState.value.fix
        if (fix != null) check(fix.elapsedRealtimeNanos > 0 && SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos in 0..15_000_000_000L)
    }

    private fun locationOwners(): Set<String> {
        @Suppress("UNCHECKED_CAST")
        val owners = field(locations, "owners") as MutableSet<String>
        return synchronized(owners) { owners.toSet() }
    }

    private suspend fun finishProof(file: File) {
        val completed = JSONObject()
        owned.forEach { id ->
            val track = tracks.observeTracks().first().single { it.id == id }
            val points = tracks.points(id)
            check(track.endedAt > 0 && track.pointCount == points.size && points.size >= 2 && track.distanceMeters > 0)
            completed.put(id.toString(), JSONObject().put("name", track.name).put("distance", track.distanceMeters).put("points", pointsJson(id)))
        }
        verifyBaseline()
        file.writeText(JSONObject().put("baseline", baseline).put("owned", JSONArray(owned.toList())).put("completed", completed).toString())
        log("Proof ${file.name}; owned tracks=$owned; existing tracks/points/places/offline regions/history rows preserved")
    }

    private suspend fun pointsJson(id: Long) = JSONArray().apply {
        tracks.points(id).forEach { p -> put(JSONObject().put("id", p.id).put("latitude", p.latitude).put("longitude", p.longitude)
            .put("speed", p.speedMps).put("bearing", p.bearingDeg).put("accuracy", p.accuracyMeters).put("timestamp", p.timestamp).put("segment", p.segmentId)) }
    }

    private fun snapshot(): JSONObject = SQLiteDatabase.openDatabase(context.getDatabasePath("xennmap.db").path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        JSONObject().apply {
            listOf("tracks", "track_points", "saved_places", "offline_regions", "user_locations").forEach { table ->
                put(table, JSONArray().apply {
                    db.rawQuery("SELECT * FROM $table ORDER BY id", null).use { cursor ->
                        while (cursor.moveToNext()) put(JSONArray().apply {
                            for (i in 0 until cursor.columnCount) put(if (cursor.isNull(i)) JSONObject.NULL else cursor.getString(i))
                        })
                    }
                })
            }
        }
    }

    private fun verifyBaseline(allowLaterTrips: Boolean = false) {
        val before = requireNotNull(baseline)
        val after = snapshot()
        for (table in listOf("tracks", "track_points", "saved_places", "offline_regions", "user_locations")) {
            val original = before.getJSONArray(table)
            val originalIds = (0 until original.length()).map { original.getJSONArray(it).getString(0) }.toSet()
            val actual = after.getJSONArray(table)
            val kept = JSONArray()
            for (i in 0 until actual.length()) {
                val row = actual.getJSONArray(i)
                if (row.getString(0) in originalIds) kept.put(row)
                else when (table) {
                    "tracks" -> check(allowLaterTrips || row.getLong(0) in owned) { "Unexpected new track" }
                    "track_points" -> check(allowLaterTrips || row.getLong(1) in owned) { "Unexpected points on an unowned track" }
                    "user_locations" -> Unit // Real provider is allowed to append its bounded location history.
                    else -> error("Unexpected new $table row")
                }
            }
            check(kept.toString() == original.toString()) { "Existing $table data changed" }
        }
    }

    private fun restorePermissionPreference() {
        notificationAskedBefore?.let { (present, value) ->
            val edit = context.getSharedPreferences("session-permissions", android.content.Context.MODE_PRIVATE).edit()
            if (present) edit.putBoolean("notification-asked", value) else edit.remove("notification-asked")
            check(edit.commit()) { "Unable to restore notification prompt preference" }
            notificationAskedBefore = null
        }
    }

    private fun startGuidance() { ownsGuidance = true; sessions.startGuidance(destination()) }
    private fun destination() = SavedPlace(name = "Background validation destination", latitude = 11.28, longitude = 123.95,
        createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
    private fun service(): Any? = field(sessions, "service")
    private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
    private fun notificationsAllowed() = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    private fun hasLocationPermission() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    private suspend fun await(label: String, timeout: Long = 90_000, predicate: suspend () -> Boolean) {
        try { withTimeout(timeout) { while (!predicate()) delay(150) } }
        catch (error: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("Timed out: $label; status=${sessions.status.value}; gps=${locations.gpsState.value}; recording=${sessions.recording.value}; guidance=${sessions.guidance.value}", error) }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    private fun log(message: String) = runner.sendStatus(0, Bundle().apply { putString("stream", "$message\n") })
}
