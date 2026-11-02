package com.xennmap.presentation.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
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
import com.xennmap.domain.model.ChartDepth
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
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val trackPoints by vm.trackPoints.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val darkMap = when (ui.settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val engine = remember { MapEngine(context, { camera -> vm.onCameraChanged(camera) }, ui.settings.tileStyleUrl) }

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
        if (grants.values.any { it }) vm.onPermissionGranted()
    }
    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) {
            vm.onPermissionGranted()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }
    DisposableEffect(ui.hasLocationPermission) {
        if (ui.hasLocationPermission) vm.onScreenStart()
        onDispose { vm.onScreenStop() }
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

    val places by rememberUpdatedState(ui.places)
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

    LaunchedEffect(Unit) {
        vm.commandBus.commands.collect { command ->
            when (command) {
                is MapCommand.FlyToPlace -> {
                    engine.flyTo(command.place.latitude, command.place.longitude, 13.0)
                    vm.selectPlace(command.place.id)
                }
                is MapCommand.FlyTo -> engine.flyTo(command.latitude, command.longitude, command.zoom)
                is MapCommand.CenterOnMe -> {
                    val fix = ui.gps.fix
                    if (fix != null) engine.flyTo(fix.latitude, fix.longitude, 14.5)
                }
                is MapCommand.ShowTrack -> vm.showTrack(command.trackId)
                else -> Unit
            }
        }
    }

    LaunchedEffect(ui, trackPoints, darkMap) {
        engine.renderer.apply(
            MapRenderState(
                dark = darkMap,
                coastlineJson = ui.coastline,
                layers = ui.settings.layers,
                places = ui.places,
                selectedPlaceId = ui.selectedPlace?.id,
                fix = ui.gps.fix,
                trackPoints = trackPoints,
                navDestination = ui.navState.destination,
                navActive = ui.navState.isActive,
                selectedPoint = ui.selectedPoint?.let { it.latitude to it.longitude },
                presetOutline = ui.presetOutline,
                bathymetryRegionId = if (ui.depthDownloaded) "gebco2024_ph_whole" else null,
            )
        )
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

        if (!ui.hasLocationPermission) {
            PermissionCard(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                onEnable = {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                },
            )
        }

        MapTopBar(
            online = ui.online,
            gps = ui.gps,
            onSearch = onOpenLocations,
            onOpenDashboard = onOpenDashboard,
            onOpenSettings = onOpenProfile,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth(),
        )

        MapControls(
            bearing = ui.camera.bearing,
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
            onZoomIn = { engine.zoomIn() },
            onZoomOut = { engine.zoomOut() },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp, bottom = 240.dp),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
        ) {
            if (ui.navState.isRunning) {
                NavigationCard(
                    plan = ui.navPlan,
                    phase = ui.navState.phase,
                    distanceUnit = ui.settings.distanceUnit,
                    speedUnit = ui.settings.speedUnit,
                    depthUnit = ui.settings.depthUnit,
                    destinationDepth = ui.navDestinationDepth,
                    liveDepth = ui.depthMeters?.let { ChartDepth(it, ui.depthDownloaded) },
                    onPauseResume = {
                        if (ui.navState.isActive) vm.pauseNavigation() else vm.resumeNavigation()
                    },
                    onEnd = { vm.endNavigation() },
                )
            } else {
                LocationCard(
                    gps = ui.gps,
                    distanceUnit = ui.settings.distanceUnit,
                    speedUnit = ui.settings.speedUnit,
                    depthMeters = ui.depthMeters,
                    depthDownloaded = ui.depthDownloaded,
                    depthUnit = ui.settings.depthUnit,
                    collapsed = ui.cardCollapsed,
                    onToggleCollapse = { vm.setCardCollapsed(!ui.cardCollapsed) },
                    onMarkLocation = { vm.openMarkSheet() },
                )
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 190.dp),
        )
    }

    // ----------------------------------------------------------------- sheets
    if (ui.layersSheetVisible) {
        LayersSheet(
            layers = ui.settings.layers,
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
            onSave = { name, category, note -> vm.savePlace(name, category, note) },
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
            title = "Edit Place",
            estimatedDepth = ui.markDepth,
            depthUnit = ui.settings.depthUnit,
            onSave = { name, category, note -> vm.savePlace(name, category, note) },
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
