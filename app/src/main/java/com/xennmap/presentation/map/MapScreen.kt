package com.xennmap.presentation.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xennmap.data.maps.basemap.BasemapStatus
import com.xennmap.domain.model.AppSettings
import com.xennmap.domain.model.ThemeMode
import com.xennmap.presentation.common.MapCommand
import com.xennmap.ui.components.ConfirmDialog
import com.xennmap.ui.components.GlassPanel
import com.xennmap.ui.components.PlaceEditorSheet
import com.xennmap.ui.theme.XennThemeExtended
import kotlin.math.hypot
import kotlinx.coroutines.launch

@Composable
fun MapScreen(
    onOpenLocations: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenProfile: () -> Unit,
    vm: MapViewModel = hiltViewModel(),
) {
    var readerGeneration by remember { mutableStateOf(0) }
    var recreateReader by remember { mutableStateOf(false) }
    val mapStatus by vm.basemapStatus.collectAsStateWithLifecycle()
    LaunchedEffect(mapStatus, recreateReader) {
        if (recreateReader && mapStatus is BasemapStatus.Ready) {
            recreateReader = false
            readerGeneration++
        }
    }
    androidx.compose.runtime.key(readerGeneration) {
        // A new NativeMap must not reacquire the shared file source until the
        // old native readers have closed and replacement is complete.
        MapScreenContent(onOpenLocations, onOpenDashboard, onOpenProfile, vm) { recreateReader = true }
    }
}

@Composable
private fun MapScreenContent(
    onOpenLocations: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenProfile: () -> Unit,
    vm: MapViewModel,
    onNativeReaderReleased: () -> Unit,
) {
    val measurement by vm.measurement.collectAsStateWithLifecycle()
    BackHandler(enabled=measurement.active) { vm.closeMeasurement() }
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val basemapStatus by vm.basemapStatus.collectAsStateWithLifecycle()
    val trackPoints by vm.trackPoints.collectAsStateWithLifecycle()
    val fix = ui.gps.fix?.takeIf { ui.gps.hasFix && ui.gps.isStarted }
    val gpsDepthReading = if (fix == null) {
        ChartedDepthState()
    } else {
        ui.gpsChartedDepth.takeIf { it.latitude == fix.latitude && it.longitude == fix.longitude }
            ?: ChartedDepthState(status = "Loading charted depth…")
    }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var bottomPanelPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current

    val darkMap = ui.settings.themeMode.isDark(isSystemInDarkTheme())

    val engine = remember {
        MapEngine(
            context,
            { camera -> vm.onCameraChanged(camera) },
            ui.settings.tileStyleUrl,
            vm.basemapStatus,
            vm::basemapFileForRendering,
            vm.basemapReaders,
            onNativeReaderReleased,
        )
    }

    // ------------------------------------------------------------- lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> engine.mapView.onStart()
                Lifecycle.Event.ON_RESUME -> engine.mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> engine.mapView.onPause()
                Lifecycle.Event.ON_STOP -> engine.mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        onDispose { engine.onDestroy() }
    }

    // ------------------------------------------------------------ permissions
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        vm.onPermissionChanged(grants.values.any { it })
    }
    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) {
            vm.onPermissionChanged(true)
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onPermissionChanged(hasLocationPermission(context))
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ----------------------------------------------------------------- engine
    LaunchedEffect(darkMap) { engine.setDark(darkMap) }

    // Preferences may arrive after the first composition; apply the initial camera once.
    var initialCameraApplied by remember { mutableStateOf(false) }
    LaunchedEffect(ui.camera) {
        val camera = ui.camera
        if (!initialCameraApplied && (camera.latitude != 0.0 || camera.longitude != 0.0)) {
            initialCameraApplied = true
            engine.flyTo(camera.latitude, camera.longitude, camera.zoom)
        }
    }

    // Hidden markers must not intercept taps intended for coordinate inspection.
    val places by rememberUpdatedState(ui.places.takeIf { ui.settings.layers.savedPlacesVisible }.orEmpty())
    LaunchedEffect(Unit) {
        engine.placeTapResolver = { x, y ->
            var best: Long? = null
            var bestDistance = 52f
            places.forEach { place ->
                val screen = engine.screenFor(place.latitude, place.longitude) ?: return@forEach
                val distance = hypot(screen.x - x, screen.y - y)
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = place.id
                }
            }
            best
        }
        engine.onPlaceTapped = { id -> vm.selectPlace(id) }
        engine.onMapTapped = { lat, lng -> vm.onMapTapped(lat, lng) }
        engine.onMapLongTapped = { lat, lng -> vm.selectPoint(lat, lng) }
    }

    val latestFix = rememberUpdatedState(ui.gps.fix)
    LaunchedEffect(Unit) {
        vm.commandBus.commands.collect { command ->
            when (command) {
                is MapCommand.FlyToPlace -> {
                    engine.flyTo(command.place.latitude, command.place.longitude, 13.0)
                    if (command.openSheet) vm.selectPlace(command.place.id)
                }
                is MapCommand.FlyTo -> engine.flyTo(command.latitude, command.longitude, command.zoom)
                is MapCommand.CenterOnMe -> {
                    val fix = latestFix.value
                    if (fix != null) engine.flyTo(fix.latitude, fix.longitude, 14.5)
                }
                is MapCommand.ShowTrack -> vm.showTrack(command.trackId)
                else -> Unit
            }
        }
    }

    LaunchedEffect(ui.settings.layers.depthLabelsEnabled, ui.settings.depthUnit) {
        engine.setDepthLabels(ui.settings.layers.depthLabelsEnabled, ui.settings.depthUnit)
    }
    // Keyed on the render inputs only: snackbars, sheets, depth text, camera saves and
    // other UI-state churn no longer rebuild every map source.
    val renderState = MapRenderState(
                dark = darkMap,
                coastlineJson = null,
                layers = ui.settings.layers,
                places = ui.places,
                selectedPlaceId = ui.selectedPlace?.id,
                fix = ui.gps.fix,
                heading = com.xennmap.domain.model.displayHeading(ui.gps.fix, ui.compass, ui.lastCourseDeg),
                trackPoints = trackPoints,
                navDestination = ui.navState.destination,
                navActive = ui.navState.isActive,
                selectedPoint = ui.selectedPoint?.let { it.latitude to it.longitude },
                presetOutline = ui.presetOutline,
                bathymetryRegionId = if (ui.depthDownloaded) "gebco2024_ph_whole" else null,
            )
    LaunchedEffect(renderState) { engine.renderer.apply(renderState) }

    LaunchedEffect(ui.gps.fix?.latitude, ui.gps.fix?.longitude, ui.places, ui.navState.destination, ui.settings.layers.savedPlacesVisible) {
        engine.refreshLabelObstacles()
    }
    LaunchedEffect(measurement) { engine.setMeasurement(measurement) }
    LaunchedEffect(Unit) {
        engine.onMeasurementPlace=vm::placeMeasurement
        engine.onMeasurementMove=vm::moveMeasurement
    }
    LaunchedEffect(ui.message) {
        ui.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    // ------------------------------------------------------------------ layout
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(factory = { engine.mapView }, modifier = Modifier.fillMaxSize())
        if (ui.settings.themeMode == ThemeMode.NIGHT) {
            // Night vision: dim the dark chart and wash out its blues. Not clickable, so
            // touches still reach the map underneath.
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x8C1A0000)))
        }

        // One centred stack, so the first-launch status and the permission prompt never overlap.
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ui.settings.tileStyleUrl == AppSettings.DEFAULT_STYLE_URL) {
                BasemapStatusCard(status = basemapStatus, onRetry = vm::retryBasemap)
            }
            if (!ui.hasLocationPermission) {
                PermissionCard(
                    onEnable = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    },
                )
            }
        }

        MapControls(
            bearing = ui.camera.bearing,
            measuring = measurement.active,
            onMeasure = { if(!measurement.active) vm.startMeasurement() },
            onLayers = { vm.setLayersSheetVisible(true) },
            onMyLocation = {
                val fix = ui.gps.fix
                if (fix != null) {
                    engine.flyTo(fix.latitude, fix.longitude, 14.5)
                } else {
                    scope.launch { snackbar.showSnackbar("Waiting for a GPS fix…") }
                }
            },
            onCompass = { engine.resetNorth() },
            modifier = (if(measurement.active) Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top=124.dp,end=12.dp)
                // The top bar is gone, so the buttons sit top-right, clear of the taller bottom cards.
                else Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top=12.dp,end=12.dp))
                .onGloballyPositioned { engine.setLabelTop(if(measurement.active) it.positionInWindow().y+it.size.height else null) },
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .then(if(measurement.active) Modifier.imePadding() else Modifier)
                .padding(horizontal = com.xennmap.ui.theme.XennSpacing.float)
                .padding(bottom = com.xennmap.ui.theme.XennSpacing.float)
                .onGloballyPositioned {
                    engine.setLabelBottom(it.positionInWindow().y)
                    bottomPanelPx = it.size.height
                },
        ) {
            if(measurement.active) {
                MeasurementCard(measurement.copy(speedUnit=ui.settings.speedUnit),ui.settings.distanceUnit,vm::measurementSpeed,vm::swapMeasurement,vm::resetMeasurement,vm::closeMeasurement,vm::moveMeasurement)
            }
            if(measurement.active && ui.navState.isRunning) {
                GlassPanel { Row(Modifier.fillMaxWidth().padding(8.dp)) {
                    Text("${ui.navPlan?.destination?.name ?: "Guidance"} · ${ui.navPlan?.bearingDeg?.let { com.xennmap.utils.GeoUtils.formatBearing(it) } ?: "—"}",modifier=Modifier.weight(1f),style=MaterialTheme.typography.labelSmall)
                    TextButton(onClick={if(ui.navState.isActive) vm.pauseNavigation() else vm.resumeNavigation()}) { Text(if(ui.navState.isActive) "Pause" else "Resume") }
                    TextButton(onClick=vm::endNavigation) { Text("End") }
                } }
            } else if (ui.navState.isRunning) {
                NavigationCard(
                    plan = ui.navPlan,
                    phase = ui.navState.phase,
                    interrupted = ui.navState.interrupted,
                    distanceUnit = ui.settings.distanceUnit,
                    speedUnit = ui.settings.speedUnit,
                    depthUnit = ui.settings.depthUnit,
                    destinationDepth = ui.navDestinationDepth,
                    reading = gpsDepthReading,
                    onPauseResume = {
                        if (ui.navState.isActive) vm.pauseNavigation() else vm.resumeNavigation()
                    },
                    onEnd = { vm.endNavigation() },
                    recording = ui.tracking as? com.xennmap.data.tracking.TrackingController.State.Recording,
                    speedMps = ui.gps.fix?.speedMps,
                    // The dial follows the phone like a handheld compass; GPS course only without a magnetometer.
                    headingDeg = ui.compass?.trueDeg ?: com.xennmap.domain.model.displayHeading(ui.gps.fix, ui.compass, ui.lastCourseDeg),
                    compassUnreliable = ui.compass?.unreliable == true,
                )
            } else if(!measurement.active) {
                LocationCard(
                    gps = ui.gps,
                    heading = com.xennmap.domain.model.displayHeading(ui.gps.fix, ui.compass, ui.lastCourseDeg),
                    dialHeadingDeg = ui.compass?.trueDeg ?: com.xennmap.domain.model.displayHeading(ui.gps.fix, ui.compass, ui.lastCourseDeg),
                    compassUnreliable = ui.compass?.unreliable == true,
                    distanceUnit = ui.settings.distanceUnit,
                    speedUnit = ui.settings.speedUnit,
                    reading = gpsDepthReading,
                    depthUnit = ui.settings.depthUnit,
                    collapsed = ui.cardCollapsed,
                    onToggleCollapse = { vm.setCardCollapsed(!ui.cardCollapsed) },
                    onMarkLocation = { vm.openMarkSheet() },
                    recording = ui.tracking as? com.xennmap.data.tracking.TrackingController.State.Recording,
                )
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = with(density) { bottomPanelPx.toDp() } + 20.dp),
        )
    }

    // ----------------------------------------------------------------- sheets
    if (ui.layersSheetVisible) {
        LayersSheet(
            layers = ui.settings.layers,
            depthUnit = ui.settings.depthUnit,
            bathymetry = ui.bathymetry,
            dark = darkMap,
            onToggleBathymetry = { vm.setLayers(ui.settings.layers.copy(bathymetryEnabled = it)) },
            onToggleDepthLabels = { vm.setLayers(ui.settings.layers.copy(depthLabelsEnabled = it)) },
            onTogglePlaces = { vm.setLayers(ui.settings.layers.copy(savedPlacesVisible = it)) },
            onDismiss = { vm.setLayersSheetVisible(false) },
        )
    }

    val selected = ui.selectedPlace
    if (ui.placeSheetVisible && selected != null) {
        PlaceSheet(
            place = selected,
            onNavigate = { vm.startNavigation(selected) },
            onOpenOnMap = {
                vm.commandBus.send(MapCommand.FlyTo(selected.latitude, selected.longitude, 14.0))
                vm.dismissPlaceSheet()
            },
            onEdit = { vm.startEdit(selected) },
            onToggleFavorite = { vm.toggleFavorite(selected) },
            onDelete = { vm.requestDelete(selected) },
            onDismiss = { vm.dismissPlaceSheet() },
        )
    }

    ui.selectedPoint?.let { point ->
        SelectedPointSheet(
            point = point,
            reading = ui.inspectedChartedDepth,
            depthUnit = ui.settings.depthUnit,
            onSave = { vm.saveSelectedPoint() },
            onNavigate = { vm.navigateToPoint() },
            onCancel = { vm.dismissSelectedPoint() },
        )
    }

    ui.markTarget?.let { target ->
        PlaceEditorSheet(
            latitude = target.latitude,
            longitude = target.longitude,
            title = "Save Location",
            estimatedDepth = ui.markDepth,
            depthUnit = ui.settings.depthUnit,
            onSave = { name, category, note, savedAt -> vm.savePlace(name, category, note, savedAt) },
            onDismiss = { vm.dismissMarkSheet() },
        )
    }

    ui.editingPlace?.let { editing ->
        PlaceEditorSheet(
            latitude = editing.latitude,
            longitude = editing.longitude,
            initialName = editing.name,
            initialCategory = editing.category,
            initialNote = editing.note,
            createdAt = editing.createdAt,
            updatedAt = editing.updatedAt,
            title = "Edit Place",
            estimatedDepth = ui.markDepth,
            depthUnit = ui.settings.depthUnit,
            onSave = { name, category, note, savedAt -> vm.savePlace(name, category, note, savedAt) },
            onDismiss = { vm.dismissMarkSheet() },
        )
    }

    ui.deleteCandidate?.let { candidate ->
        ConfirmDialog(
            title = "Delete place?",
            message = "\"${candidate.name}\" will be removed from this device. This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = { vm.confirmDelete() },
            onDismiss = { vm.dismissDelete() },
        )
    }
}

@Composable
private fun BasemapStatusCard(
    status: BasemapStatus,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (status is BasemapStatus.Ready) return
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (status is BasemapStatus.Failed) {
                Text("Offline map unavailable", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    status.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = XennThemeExtended.colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onRetry) { Text("Retry preparation") }
            } else {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                Spacer(Modifier.height(10.dp))
                Text("Preparing offline map…", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "First launch copies the bundled Philippines base map into private storage. This happens once and needs no network.",
                    style = MaterialTheme.typography.bodySmall,
                    color = XennThemeExtended.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    modifier: Modifier = Modifier,
    onEnable: () -> Unit,
) {
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Location permission needed", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "XennMap uses location for your position, destination guidance and trip recording. Location history is stored locally and may be included in Android backup or device transfer. Online maps contact the map provider.",
                style = MaterialTheme.typography.bodyMedium,
                color = XennThemeExtended.colors.textSecondary,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onEnable) { Text("Enable location") }
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
