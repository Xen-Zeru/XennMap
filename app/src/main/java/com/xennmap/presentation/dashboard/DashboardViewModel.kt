package com.xennmap.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xennmap.domain.model.DistanceUnit
import com.xennmap.domain.model.GpsState
import com.xennmap.domain.model.Track
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.domain.repository.OfflineRegionRepository
import com.xennmap.domain.repository.PreferencesRepository
import com.xennmap.domain.repository.SavedPlaceRepository
import com.xennmap.domain.repository.TrackRepository
import com.xennmap.presentation.common.MapCommandBus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val savedPlaceRepository: SavedPlaceRepository,
    offlineRegionRepository: OfflineRegionRepository,
    trackRepository: TrackRepository,
    preferencesRepository: PreferencesRepository,
    private val locationRepository: LocationRepository,
    private val commandBus: MapCommandBus,
) : ViewModel() {

    data class UiState(
        val gps: GpsState = GpsState(),
        val placeCount: Int = 0,
        val regionCount: Int = 0,
        val lastTrip: Track? = null,
        val distanceUnit: DistanceUnit = DistanceUnit.KILOMETERS,
    )

    val uiState: StateFlow<UiState> = combine(
        locationRepository.gpsState,
        savedPlaceRepository.observeCount(),
        offlineRegionRepository.observeCompletedCount(),
        trackRepository.observeLatestTrack(),
        preferencesRepository.settings,
    ) { gps, places, regions, lastTrack, settings ->
        UiState(
            gps = gps,
            placeCount = places,
            regionCount = regions,
            lastTrip = lastTrack,
            distanceUnit = settings.distanceUnit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())
}
