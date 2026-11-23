package com.xennmap.data.tracking

import com.xennmap.data.session.SessionCoordinator
import com.xennmap.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** UI facade; persistence and location ownership live in SessionCoordinator. */
@Singleton
class TrackingController @Inject constructor(
    private val coordinator: SessionCoordinator,
    @ApplicationScope scope: CoroutineScope,
) {
    sealed interface State {
        data object Idle : State
        data class Recording(
            val trackId: Long,
            val startedAt: Long,
            val isPaused: Boolean,
            val pointCount: Int,
            val distanceMeters: Double,
            val interrupted: Boolean = false,
        ) : State
    }

    val state: StateFlow<State> = coordinator.recording.map { recording ->
        recording?.let {
            State.Recording(it.trackId, it.startedAt, it.isPaused, it.pointCount, it.distanceMeters, it.interrupted)
        } ?: State.Idle
    }.stateIn(scope, SharingStarted.Eagerly, State.Idle)

    fun start() = coordinator.startRecording()
    fun pause() = coordinator.pauseRecording()
    fun resume() = coordinator.resumeRecording()
    fun stop() = coordinator.endRecording()
}
