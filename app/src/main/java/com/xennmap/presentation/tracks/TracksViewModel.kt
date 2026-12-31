package com.xennmap.presentation.tracks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xennmap.data.tracking.TrackingController
import com.xennmap.domain.model.DistanceUnit
import com.xennmap.domain.model.Track
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.domain.repository.PreferencesRepository
import com.xennmap.domain.repository.TrackRepository
import com.xennmap.presentation.common.MapCommand
import com.xennmap.presentation.common.MapCommandBus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

@HiltViewModel
class TracksViewModel @Inject constructor(
    private val trackRepository: TrackRepository,
    private val trackingController: TrackingController,
    private val locationRepository: LocationRepository,
    preferencesRepository: PreferencesRepository,
    val commandBus: MapCommandBus,
) : ViewModel() {

    data class UiState(
        val tracks: List<Track> = emptyList(),
        val tracking: TrackingController.State = TrackingController.State.Idle,
        val distanceUnit: DistanceUnit = DistanceUnit.KILOMETERS,
        val message: String? = null,
        val deleteCandidate: Track? = null,
        val isDeleting: Boolean = false,
        val deleteError: String? = null,
    )

    private val message = MutableStateFlow<String?>(null)
    private data class Deletion(
        val candidate: Track? = null,
        val inProgress: Boolean = false,
        val error: String? = null,
    )
    private val deletion = MutableStateFlow(Deletion())

    val uiState: StateFlow<UiState> = combine(
        trackRepository.observeTracks(),
        trackingController.state,
        preferencesRepository.settings,
        message,
        deletion,
    ) { tracks, tracking, settings, msg, deleting ->
        UiState(
            tracks = tracks,
            tracking = tracking,
            distanceUnit = settings.distanceUnit,
            message = msg,
            deleteCandidate = deleting.candidate,
            isDeleting = deleting.inProgress,
            deleteError = deleting.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** Live GPS speed in the user's unit, for the recording card. */
    val speedText: StateFlow<String?> = combine(locationRepository.gpsState, preferencesRepository.settings) { gps, settings ->
        gps.fix?.let { com.xennmap.utils.FormatUtils.speed(it.speedMps, settings.speedUnit) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun startTracking() = trackingController.start()

    fun pauseTracking() = trackingController.pause()

    fun resumeTracking() = trackingController.resume()

    fun stopTracking() = trackingController.stop()

    fun viewOnMap(track: Track) {
        commandBus.send(MapCommand.ShowTrack(track.id))
    }

    fun clearTrackView() {
        commandBus.send(MapCommand.ShowTrack(null))
    }

    private fun isActiveTrack(id: Long): Boolean =
        (trackingController.state.value as? TrackingController.State.Recording)?.trackId == id

    fun requestDelete(track: Track) {
        if (deletion.value.candidate != null) return
        if (isActiveTrack(track.id)) {
            message.value = "Stop recording before deleting this track."
            return
        }
        deletion.value = Deletion(candidate = track)
    }

    fun dismissDelete() {
        if (!deletion.value.inProgress) deletion.value = Deletion()
    }

    fun confirmDelete() {
        val pending = deletion.value
        val track = pending.candidate ?: return
        if (pending.inProgress) return
        // Recheck the live controller, including paused recordings, at confirmation.
        if (isActiveTrack(track.id)) {
            deletion.value = Deletion()
            message.value = "Stop recording before deleting this track."
            return
        }
        // Claim the operation before launching, so repeated taps cannot queue deletes.
        if (!deletion.compareAndSet(pending, pending.copy(inProgress = true, error = null))) return
        viewModelScope.launch {
            try {
                if (trackRepository.deleteTrack(track.id)) {
                    deletion.value = Deletion()
                    message.value = "\"${track.name}\" deleted"
                } else {
                    deletion.value = pending.copy(error = "This track could not be found. It may already have been deleted.")
                }
            } catch (cancelled: CancellationException) {
                deletion.value = pending
                throw cancelled
            } catch (_: Exception) {
                deletion.value = pending.copy(error = "Could not delete this track. Please try again.")
            }
        }
    }

    fun consumeMessage() {
        message.value = null
    }
}
