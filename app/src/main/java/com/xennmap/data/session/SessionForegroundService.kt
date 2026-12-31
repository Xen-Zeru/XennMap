package com.xennmap.data.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.xennmap.MainActivity
import com.xennmap.R
import com.xennmap.domain.model.NavigationSessionState
import com.xennmap.domain.model.NavPhase
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import javax.inject.Inject

/** Started only by an explicit visible-app start/resume; never restarted after process death. */
@AndroidEntryPoint
class SessionForegroundService : Service() {
    @Inject lateinit var coordinator: SessionCoordinator
    private var attached = false
    internal val sessionOwnerToken: String = UUID.randomUUID().toString()
    private var lastNotificationKey: NotificationKey? = null

    /** Position, compass and recording totals do not change notification content. */
    private data class NotificationKey(
        val guidancePhase: NavPhase,
        val guidanceInterrupted: Boolean,
        val recordingId: Long?,
        val recordingPaused: Boolean?,
        val recordingInterrupted: Boolean?,
        val actionTokens: Map<SessionCommand, String>,
        val status: String?,
        val linked: Boolean = false,
    )

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Guidance and recording", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Controls for your active guidance and breadcrumb recording"
                setShowBadge(false)
            },
        )
        try {
            promoteForeground(NavigationSessionState(), null)
            attached = true
            coordinator.attach(this)
        } catch (_: Exception) {
            coordinator.startupFailed()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || !attached) { stopSelf(); return START_NOT_STICKY }
        // A rapid Stop then Start may reach this instance before destruction. Refresh
        // the foreground deadline and reattach for the newest explicit start request.
        if (intent.action != ACTION_COMMAND) {
            try {
                promoteForeground(coordinator.guidance.value, coordinator.recording.value)
                coordinator.attach(this)
            } catch (_: Exception) { coordinator.startupFailed(); stopSelf() }
        }
        if (intent.action == ACTION_COMMAND) {
            val command = intent.getStringExtra(EXTRA_COMMAND)?.let { value -> SessionCommand.entries.firstOrNull { it.name == value } }
            val token = intent.getStringExtra(EXTRA_TOKEN)
            if (command != null && token != null) coordinator.command(command, expectedToken = token)
        }
        return START_NOT_STICKY
    }

    internal fun render(guidance: NavigationSessionState, recording: RuntimeRecording?) {
        val key = notificationKey(guidance, recording)
        if (key == lastNotificationKey) return
        // Reposting for every compass/fix exceeds Android's notification enqueue
        // quota and can drop the final Pause/Resume controls after GPS stops.
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(key))
        lastNotificationKey = key
    }

    private fun promoteForeground(guidance: NavigationSessionState, recording: RuntimeRecording?) {
        // Foreground promotion is required even when a rapidly reused service has
        // identical content; it is separate from deduplicated notification updates.
        val key = notificationKey(guidance, recording)
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(key),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        lastNotificationKey = key
    }

    private fun notificationKey(guidance: NavigationSessionState, recording: RuntimeRecording?) = NotificationKey(
        guidance.phase, guidance.interrupted, recording?.trackId, recording?.isPaused, recording?.interrupted,
        coordinator.notificationTokensSnapshot(), coordinator.status.value,
        linked = recording?.linked == true && guidance.phase != NavPhase.IDLE,
    )

    internal fun finishSessionService() {
        lastNotificationKey = null
        // Removal must never be gated by the notification content/update quota.
        try { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        finally { stopSelf() }
    }

    override fun onDestroy() {
        if (attached) coordinator.detach(this)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(key: NotificationKey): Notification {
        val opening = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val hasGuidance = key.guidancePhase != NavPhase.IDLE
        val guidancePaused = key.guidancePhase == NavPhase.PAUSED
        val hasRecording = key.recordingId != null
        val both = hasGuidance && hasRecording
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(when {
                key.linked -> if (guidancePaused) "Navigation paused · recording" else "Navigating · recording"
                both -> "Guidance and recording"
                hasRecording -> if (key.recordingPaused == true) "Recording paused" else "Recording trip"
                hasGuidance -> if (guidancePaused) "Guidance paused" else "Guidance active"
                else -> "Starting session"
            })
            .setContentText(key.status ?: "Tap to open XennMap")
            .setContentIntent(opening)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        if (key.linked) {
            // A Navigate Record: one control set acts on guidance and recording together.
            builder.addAction(0, if (guidancePaused) "Resume navigation" else "Pause navigation",
                action(if (guidancePaused) SessionCommand.RESUME_GUIDANCE else SessionCommand.PAUSE_GUIDANCE, key))
            builder.addAction(0, "End navigation", action(SessionCommand.STOP_GUIDANCE, key))
            return builder.build()
        }
        if (hasRecording) {
            builder.addAction(0, if (key.recordingPaused == true) "Resume recording" else "Pause recording",
                action(if (key.recordingPaused == true) SessionCommand.RESUME_RECORDING else SessionCommand.PAUSE_RECORDING, key))
            builder.addAction(0, "Stop recording", action(SessionCommand.STOP_RECORDING, key))
        } else if (hasGuidance) {
            builder.addAction(0, if (guidancePaused) "Resume guidance" else "Pause guidance",
                action(if (guidancePaused) SessionCommand.RESUME_GUIDANCE else SessionCommand.PAUSE_GUIDANCE, key))
        }
        if (hasGuidance) builder.addAction(0, "Stop guidance", action(SessionCommand.STOP_GUIDANCE, key))
        return builder.build()
    }

    private fun action(command: SessionCommand, key: NotificationKey): PendingIntent {
        val token = key.actionTokens[command] ?: "inactive:$sessionOwnerToken"
        val identity = Uri.Builder().scheme("xennmap").authority("session-action")
            .appendPath(command.name).appendPath(token).build()
        return PendingIntent.getService(this, command.ordinal + 1,
            Intent(this, SessionForegroundService::class.java).setAction(ACTION_COMMAND).setData(identity)
                .putExtra(EXTRA_COMMAND, command.name).putExtra(EXTRA_TOKEN, token),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        private const val CHANNEL_ID = "active_sessions"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_COMMAND = "com.xennmap.session.COMMAND"
        private const val EXTRA_COMMAND = "command"
        private const val EXTRA_TOKEN = "session_token"
    }
}
