package com.xennmap.presentation.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xennmap.data.connectivity.ConnectivityObserver
import com.xennmap.data.maps.basemap.BasemapAssetProvisioner
import com.xennmap.data.maps.basemap.BasemapStatus
import com.xennmap.data.maps.bathymetry.source.BathymetryAssetProvisioner
import com.xennmap.data.navigation.NavigationSession
import com.xennmap.data.tracking.TrackingController
import com.xennmap.domain.model.AppSettings
import com.xennmap.domain.model.BathymetryData
import com.xennmap.domain.model.BathymetryMetadata
import com.xennmap.domain.model.DepthResult
import com.xennmap.domain.model.GpsState
import com.xennmap.domain.model.MapLayers
import com.xennmap.domain.model.NavigationPlan
import com.xennmap.domain.model.NavigationSessionState
import com.xennmap.domain.model.PlaceCategory
import com.xennmap.domain.model.SavedPlace
import com.xennmap.domain.model.TerrainType
import com.xennmap.domain.model.ChartDepth
import com.xennmap.domain.model.TrackPoint
import com.xennmap.domain.repository.BathymetryRepository
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.domain.repository.PreferencesRepository
import com.xennmap.domain.repository.SavedPlaceRepository
import com.xennmap.domain.repository.TrackRepository
import com.xennmap.domain.usecase.GetDepthAtPositionUseCase
import com.xennmap.presentation.common.AreaPickerSession
import com.xennmap.presentation.common.AreaPickerState
import com.xennmap.presentation.common.FeatureAvailability
import com.xennmap.presentation.common.MapCommand
import com.xennmap.presentation.common.MapCommandBus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.xennmap.utils.GeoUtils
import java.io.File
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MapViewModel @Inject constructor(
    private val savedPlaceRepository: SavedPlaceRepository,
    private val trackRepository: TrackRepository,
    private val locationRepository: LocationRepository,
    private val preferencesRepository: PreferencesRepository,
    private val bathymetryRepository: BathymetryRepository,
    private val bathymetryAssetProvisioner: BathymetryAssetProvisioner,
    private val basemapAssetProvisioner: BasemapAssetProvisioner,
    private val connectivityObserver: ConnectivityObserver,
    private val navigationSession: NavigationSession,
    private val trackingController: TrackingController,
    val commandBus: MapCommandBus,
    private val getDepthAtPosition: GetDepthAtPositionUseCase,
) : ViewModel() {

    private val _measurement = MutableStateFlow(Measurement())
    val measurement = _measurement.asStateFlow()

    val basemapStatus: StateFlow<BasemapStatus> = basemapAssetProvisioner.status

    val basemapReaders get() = basemapAssetProvisioner.readers

    fun retryBasemap() {
        viewModelScope.launch(Dispatchers.IO) { basemapAssetProvisioner.provision() }
    }

    /** A file is handed to MapLibre only while the validated/ready state holds. */
    fun basemapFileForRendering(): File? =
        basemapAssetProvisioner.installedFile.takeIf { basemapStatus.value is BasemapStatus.Ready }
    fun startMeasurement() { dismissSelectedPoint(); dismissPlaceSheet(); _measurement.value=Measurement(active=true) }
    fun closeMeasurement() { _measurement.value=Measurement() }
    fun resetMeasurement() { _measurement.value=Measurement(active=true) }
    fun placeMeasurement(p: MeasurePoint) { _measurement.update { it.place(p) } }
    fun moveMeasurement(index: Int,p: MeasurePoint) { _measurement.update { it.move(index,p) } }
    fun swapMeasurement() { _measurement.update { it.swap() } }
    fun measurementSpeed(text: String) { _measurement.update { it.copy(speed=text) } }

    /** Framing session for the custom download area (drives the map overlay). */
    val areaPickerState: StateFlow<AreaPickerState?> = AreaPickerSession().state

    private val gpsDepth = ChartedDepthQuery(viewModelScope, bathymetryRepository::depthResultAt)
    private val inspectedDepth = ChartedDepthQuery(viewModelScope, bathymetryRepository::depthResultAt)

    data class MarkTarget(val latitude: Double, val longitude: Double)

    /**
     * A point the user picked by tapping/long-pressing the map — it does NOT
     * need to be anywhere near the boat. Terrain and chart depth are sampled
     * for the preview sheet.
     */
    data class SelectedPoint(
        val latitude: Double,
        val longitude: Double,
        val terrain: TerrainType? = null,
        val depthMeters: Double? = null,
        val depthMetadata: BathymetryMetadata? = null,
        val inDownloaded: Boolean = false,
    )

    data class UiState(
        val settings: AppSettings = AppSettings(),
        val gps: GpsState = GpsState(),
        /** Smoothed true compass heading (only while the UI is visible). */
        val compass: com.xennmap.domain.model.CompassHeading? = null,
        /** Last GPS course while moving; the heading fallback on phones without a compass. */
        val lastCourseDeg: Float? = null,
        val places: List<SavedPlace> = emptyList(),
        val selectedPlace: SavedPlace? = null,
        val placeSheetVisible: Boolean = false,
        val layersSheetVisible: Boolean = false,
        val markTarget: MarkTarget? = null,
        val editingPlace: SavedPlace? = null,
        val deleteCandidate: SavedPlace? = null,
        val cardCollapsed: Boolean = true,
        val camera: MapCamera = MapCamera(),
        val online: Boolean = true,
        val bathymetry: BathymetryData? = null,
        val coastline: String? = null,
        /** Chart-model depth (meters) at the vessel's current position, live while sailing. */
        val depthMeters: Double? = null,
        val gpsChartedDepth: ChartedDepthState = ChartedDepthState(),
        val inspectedChartedDepth: ChartedDepthState = ChartedDepthState(),
        /** Point picked by tapping/long-pressing the map, with sampled terrain + depth. */
        val selectedPoint: SelectedPoint? = null,
        /** Chart depth under the open mark-location editor (current or picked point). */
        val markDepth: ChartDepth? = null,
        /** Chart depth at the active navigation destination. */
        val navDestinationDepth: ChartDepth? = null,
        /** True when the sampled position sits inside a downloaded offline area. */
        val depthDownloaded: Boolean = false,
        /** Preset outline drawn on the map when previewing a download area. */
        val presetOutline: PresetOutline? = null,
        /** Custom-area framing mode is active. */
        val areaPickerActive: Boolean = false,
        val areaPickerName: String = "",
        val areaPickerEditingId: Long? = null,
        val navState: NavigationSessionState = NavigationSessionState(),
        val navPlan: NavigationPlan? = null,
        val tracking: TrackingController.State = TrackingController.State.Idle,
        val hasLocationPermission: Boolean = false,
        val message: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val viewedTrackId = MutableStateFlow<Long?>(null)

    /** Breadcrumbs of the live recording, or of the track selected for viewing. */
    val trackPoints: StateFlow<List<TrackPoint>> = trackingController.state
        // Recording state changes with every appended point; re-subscribing on each one made
        // breadcrumb loading O(n²) over a trip. Room already re-emits when points are added.
        .map { (it as? TrackingController.State.Recording)?.trackId }
        .distinctUntilChanged()
        .flatMapLatest { recordingId ->
            when (recordingId) {
                is Long ->
                    trackRepository.observeTrackPoints(recordingId)
                null ->
                    viewedTrackId.flatMapLatest { id ->
                        if (id == null) flowOf(emptyList())
                        else trackRepository.observeTrackPoints(id)
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var cameraSaveJob: Job? = null

    init {
        // Observe GEBCO asset provisioning state
        viewModelScope.launch {
            bathymetryAssetProvisioner.isProvisioned.collect { provisioned ->
                android.util.Log.i("XennMap", "GEBCO assets provisioned state changed: $provisioned")
                _uiState.update { it.copy(depthDownloaded = provisioned) }
            }
        }

        viewModelScope.launch {
            combine(
                preferencesRepository.settings,
                locationRepository.gpsState,
                savedPlaceRepository.observePlaces(),
                navigationSession.state,
                connectivityObserver.isOnline,
            ) { settings, gps, places, nav, online ->
                Inputs(settings, gps, places, nav, online)
            }.collect { input ->
                _uiState.update {
                    it.copy(
                        settings = input.settings.copy(layers = FeatureAvailability.visibleLayers(input.settings.layers)),
                        gps = input.gps,
                        places = input.places,
                        navState = input.nav,
                        online = input.online,
                    )
                }
            }
        }
        viewModelScope.launch {
            locationRepository.compassHeading.collect { heading -> _uiState.update { it.copy(compass = heading) } }
        }
        viewModelScope.launch {
            trackingController.state.collect { tracking ->
                _uiState.update { it.copy(tracking = tracking) }
            }
        }
        viewModelScope.launch {
            runCatching {
                // The 188 KB coastline GeoJSON is not rendered (the base map owns coastlines); skip loading it.
                val data = bathymetryRepository.data()
                _uiState.update { it.copy(bathymetry = data) }
            }.onFailure { error ->
                android.util.Log.e("XennMap", "bathymetry load failed", error)
            }
        }
        viewModelScope.launch {
            navigationSession.plan.collect { plan ->
                _uiState.update { it.copy(navPlan = plan) }
            }
        }
        viewModelScope.launch {
            navigationSession.state.map { it.destination }.distinctUntilChanged().collect { destination ->
                val depth = destination?.let { chartDepthAt(it.latitude, it.longitude) }
                _uiState.update { it.copy(navDestinationDepth = depth) }
            }
        }
        viewModelScope.launch {
            locationRepository.gpsState.collect { gps ->
                com.xennmap.domain.model.movingCourse(gps.fix)?.let { course ->
                    if (_uiState.value.lastCourseDeg != course) _uiState.update { it.copy(lastCourseDeg = course) }
                }
                val fix = gps.fix?.takeIf { gps.hasFix && gps.isStarted && FeatureAvailability.numericDepthEnabled }
                gpsDepth.submit(fix?.latitude, fix?.longitude)
            }
        }
        viewModelScope.launch { gpsDepth.state.collect { value -> _uiState.update { it.copy(gpsChartedDepth = value) } } }
        viewModelScope.launch { inspectedDepth.state.collect { value -> _uiState.update { it.copy(inspectedChartedDepth = value) } } }
        // Chart depth for the point being edited (current GPS or picked point).
        viewModelScope.launch {
            _uiState.map { it.markTarget }.distinctUntilChanged().collect { target ->
                val depth = target?.let { t -> chartDepthAt(t.latitude, t.longitude) }
                _uiState.update { it.copy(markDepth = depth) }
            }
        }
        // Restore last camera position once.
        viewModelScope.launch {
            val settings = preferencesRepository.settingsState.value
            _uiState.update {
                if (it.camera.latitude == 0.0 && it.camera.longitude == 0.0) {
                    it.copy(
                        camera = MapCamera(
                            latitude = settings.lastCameraLat,
                            longitude = settings.lastCameraLng,
                            zoom = settings.lastCameraZoom,
                        )
                    )
                } else it
            }
        }
    }

    // ------------------------------------------------------------ lifecycle

    fun onPermissionChanged(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        navigationSession.refreshPermissions()
        locationRepository.refresh()
    }

    // --------------------------------------------------------------- camera

    fun initialCamera(): MapCamera = _uiState.value.camera

    fun onCameraChanged(camera: MapCamera) {
        _uiState.update { it.copy(camera = camera) }
        cameraSaveJob?.cancel()
        cameraSaveJob = viewModelScope.launch {
            delay(1_200)
            runCatching {
                preferencesRepository.saveCamera(camera.latitude, camera.longitude, camera.zoom)
            }
        }
    }

    // --------------------------------------------------------------- places

    fun selectPlace(placeId: Long) {
        val place = _uiState.value.places.firstOrNull { it.id == placeId } ?: return
        _uiState.update { it.copy(selectedPlace = place, placeSheetVisible = true) }
    }

    fun dismissPlaceSheet() {
        _uiState.update { it.copy(placeSheetVisible = false, selectedPlace = null) }
    }

    fun toggleFavorite(place: SavedPlace) {
        viewModelScope.launch {
            savedPlaceRepository.setFavorite(place.id, !place.isFavorite)
        }
    }

    fun requestDelete(place: SavedPlace) {
        _uiState.update { it.copy(deleteCandidate = place) }
    }

    fun confirmDelete() {
        val place = _uiState.value.deleteCandidate ?: return
        viewModelScope.launch {
            savedPlaceRepository.delete(place.id)
            _uiState.update {
                it.copy(
                    deleteCandidate = null,
                    placeSheetVisible = false,
                    selectedPlace = null,
                    message = "\"${place.name}\" deleted",
                )
            }
        }
    }

    fun dismissDelete() {
        _uiState.update { it.copy(deleteCandidate = null) }
    }

    // ----------------------------------------------------------- mark place

    fun openMarkSheet() {
        val fix = _uiState.value.gps.fix ?: run {
            _uiState.update { it.copy(message = "No GPS fix yet — tap the map to pick a point instead") }
            return
        }
        _uiState.update { it.copy(markTarget = MarkTarget(fix.latitude, fix.longitude)) }
    }

    fun openMarkSheetAt(latitude: Double, longitude: Double) {
        _uiState.update { it.copy(markTarget = MarkTarget(latitude, longitude)) }
    }

    fun dismissMarkSheet() {
        _uiState.update { it.copy(markTarget = null, editingPlace = null, markDepth = null) }
    }

    fun startEdit(place: SavedPlace) {
        _uiState.update { it.copy(editingPlace = place, placeSheetVisible = false) }
    }

    fun savePlace(name: String, category: PlaceCategory, note: String, savedAt: Long = System.currentTimeMillis()) {
        val editing = _uiState.value.editingPlace
        val target = _uiState.value.markTarget
        viewModelScope.launch {
            if (editing != null) {
                savedPlaceRepository.save(
                    editing.copy(name = name, category = category, note = note)
                )
                _uiState.update { it.copy(message = "\"$name\" updated", editingPlace = null) }
            } else if (target != null) {
                val now = savedAt // the time shown in the sheet
                savedPlaceRepository.save(
                    SavedPlace(
                        name = name,
                        latitude = target.latitude,
                        longitude = target.longitude,
                        category = category,
                        note = note,
                        createdAt = now,
                        updatedAt = now,
                    )
                )
                // Duplicate-coordinate edge case: saving is allowed, but the
                // user is told that something already exists at this spot.
                val nearDuplicate = _uiState.value.places.any { existing ->
                    GeoUtils.distanceMeters(
                        target.latitude, target.longitude,
                        existing.latitude, existing.longitude,
                    ) <= DUPLICATE_RADIUS_METERS
                }
                _uiState.update {
                    it.copy(
                        message = "\"$name\" saved" +
                            if (nearDuplicate) " — another saved place is within 10 m of this point" else "",
                        markTarget = null,
                    )
                }
            }
        }
    }

    // ------------------------------------------------------- selected point

    /** Tap / long-press on open water or land: preview the point before saving. */
    fun selectPoint(latitude: Double, longitude: Double) {
        _uiState.update {
            it.copy(
                selectedPoint = MapViewModel.SelectedPoint(latitude, longitude),
                placeSheetVisible = false,
                selectedPlace = null,
            )
        }
        inspectedDepth.submit(latitude, longitude)
    }

    fun dismissSelectedPoint() {
        inspectedDepth.submit(null, null)
        _uiState.update { it.copy(selectedPoint = null) }
    }

    /** Opens the save form for the currently selected map point. */
    fun saveSelectedPoint() {
        val point = _uiState.value.selectedPoint ?: return
        inspectedDepth.submit(null, null)
        _uiState.update {
            it.copy(markTarget = MarkTarget(point.latitude, point.longitude), selectedPoint = null)
        }
    }

    /** Starts steering assistance toward the selected point without saving it first. */
    fun navigateToPoint() {
        val point = _uiState.value.selectedPoint ?: return
        inspectedDepth.submit(null, null)
        val now = System.currentTimeMillis()
        startNavigation(
            SavedPlace(
                id = -1,
                name = "Selected location",
                latitude = point.latitude,
                longitude = point.longitude,
                category = PlaceCategory.WAYPOINT,
                createdAt = now,
                updatedAt = now,
            )
        )
        _uiState.update { it.copy(selectedPoint = null) }
    }

    /** Tap on empty map: dismiss a place sheet if open, otherwise select the point. */
    fun onMapTapped(latitude: Double, longitude: Double) {
        if (_uiState.value.placeSheetVisible) dismissPlaceSheet()
        selectPoint(latitude, longitude)
    }

    /** Chart depth + whether the coordinate sits inside Philippine GEBCO coverage. */
    private suspend fun chartDepthAt(latitude: Double, longitude: Double): ChartDepth? {
        val depthResult = runCatching { bathymetryRepository.depthResultAt(latitude, longitude) }
            .getOrElse { DepthResult.Error(it.message ?: "Unknown error") }
        return when (depthResult) {
            // GEBCO elevation is negative under water; ChartDepth holds positive depth.
            is DepthResult.Success -> ChartDepth(
                -depthResult.meters,
                isInsidePhilippinesCoverage(latitude, longitude),
                depthResult.metadata,
            )
            is DepthResult.Land, is DepthResult.NoCoverage, is DepthResult.NoData, is DepthResult.Error -> null
        }
    }

    private fun isInsidePhilippinesCoverage(latitude: Double, longitude: Double): Boolean {
        // Philippine EEZ / GEBCO coverage: roughly 4°N-21.5°N, 116°E-127°E
        return latitude in 4.0..21.5 && longitude in 116.0..127.0
    }

    // --------------------------------------------------------------- layers

    fun setLayers(layers: MapLayers) {
        viewModelScope.launch {
            val current = preferencesRepository.settingsState.value.layers
            if (layers.bathymetryEnabled != current.bathymetryEnabled) preferencesRepository.setBathymetry(layers.bathymetryEnabled)
            if (layers.depthLabelsEnabled != current.depthLabelsEnabled) preferencesRepository.setDepthLabels(layers.depthLabelsEnabled)
            if (layers.savedPlacesVisible != current.savedPlacesVisible) preferencesRepository.setSavedPlacesVisible(layers.savedPlacesVisible)
        }
    }

    fun setLayersSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(layersSheetVisible = visible) }
    }

    fun setCardCollapsed(collapsed: Boolean) {
        _uiState.update { it.copy(cardCollapsed = collapsed) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    // ----------------------------------------------------------- navigation

    fun startNavigation(place: SavedPlace) {
        navigationSession.start(place)
        commandBus.send(MapCommand.FlyToPlace(place.id, place, openSheet = false))
        _uiState.update { it.copy(placeSheetVisible = false, selectedPlace = null) }
    }

    fun pauseNavigation() = navigationSession.pause()

    fun resumeNavigation() = navigationSession.resume()

    fun endNavigation() {
        val savesRecord = (_uiState.value.tracking as? TrackingController.State.Recording)?.linked == true
        navigationSession.end()
        if (savesRecord) _uiState.update { it.copy(message = "Saved to Records") }
    }

    // --------------------------------------------------------------- tracks

    fun showTrack(trackId: Long?) {
        viewedTrackId.value = trackId
        if (trackId != null) {
            viewModelScope.launch {
                val points = runCatching { trackRepository.points(trackId) }.getOrDefault(emptyList())
                points.lastOrNull()?.let { last ->
                    commandBus.send(MapCommand.FlyTo(last.latitude, last.longitude, 13.0))
                }
            }
        }
    }

    private data class Inputs(
        val settings: AppSettings,
        val gps: GpsState,
        val places: List<SavedPlace>,
        val nav: NavigationSessionState,
        val online: Boolean,
    )

    companion object {
        /** Two saved places closer than this count as duplicates (informational). */
        private const val DUPLICATE_RADIUS_METERS = 10.0
    }
}
