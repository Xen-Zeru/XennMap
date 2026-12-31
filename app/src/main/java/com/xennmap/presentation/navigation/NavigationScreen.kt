package com.xennmap.presentation.navigation

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn

import com.xennmap.presentation.common.FeatureAvailability
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.SegmentedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xennmap.domain.model.NavPhase
import com.xennmap.domain.model.SavedPlace
import com.xennmap.ui.components.EmptyState
import com.xennmap.ui.theme.XennThemeExtended
import com.xennmap.utils.FormatUtils
import com.xennmap.utils.GeoUtils

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NavigationScreen(
    onGoToMap: () -> Unit,
    initialTab: NavigateTab = NavigateTab.GO,
    vm: NavigationViewModel = hiltViewModel(),
    recordsVm: com.xennmap.presentation.tracks.TracksViewModel = hiltViewModel(),
) {
    var tab by androidx.compose.runtime.saveable.rememberSaveable(initialTab) { androidx.compose.runtime.mutableStateOf(initialTab) }
    val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val recording by vm.recording.collectAsStateWithLifecycle()
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val selectedDepth by vm.selectedDepth.collectAsStateWithLifecycle()
    val sessionDepth by vm.sessionDestinationDepth.collectAsStateWithLifecycle()
    val notifyIds by vm.notifyIds.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Navigate", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Follow the bearing to a saved place. Every trip is recorded to Records.",
            style = MaterialTheme.typography.bodyMedium,
            color = XennThemeExtended.colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            NavigateTab.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = tab == option,
                    onClick = { tab = option },
                    shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(index, NavigateTab.entries.size),
                ) { Text(option.label) }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (tab == NavigateTab.RECORDS) {
            com.xennmap.presentation.tracks.RecordsList(vm = recordsVm, onGoToMap = onGoToMap, modifier = Modifier.weight(1f))
            return@Column
        }
        com.xennmap.ui.components.Disclaimer()
        Spacer(Modifier.height(12.dp))
        com.xennmap.ui.components.SearchField(
            query = ui.query,
            onQueryChange = vm::setQuery,
            placeholder = "Search saved places",
        )
        Spacer(Modifier.height(12.dp))

        val session = ui.session
        if (session.isRunning && session.destination != null) {
            ActiveSessionCard(
                viewModel = vm,
                recording = recording as? com.xennmap.data.tracking.TrackingController.State.Recording,
                onEnded = { scope.launch { snackbar.showSnackbar("Saved to Records") } },
                plan = ui.active,
                speed = ui.gps.fix?.let { FormatUtils.speed(it.speedMps, ui.settings.speedUnit) },
                distanceUnit = ui.settings.distanceUnit,
                destinationDepth = sessionDepth,
                depthUnit = ui.settings.depthUnit,
                isNotify = session.destination?.let { dest -> notifyIds.contains(dest.id) } == true,
                onGoToMap = onGoToMap,
            )
            Spacer(Modifier.height(12.dp))
        } else {
            // No navigation: free-trip recording (Record trip / live stats).
            com.xennmap.presentation.tracks.FreeTripCard(recordsVm)
            Spacer(Modifier.height(12.dp))
        }

        Text("Choose destination", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))

        if (ui.places.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Place,
                title = if (ui.query.isBlank()) "No saved places yet" else "No matching places",
                message = if (ui.query.isBlank()) "Save places from the map or Locations tab, then navigate back to them here."
                    else "Try another search.",
            )
            if (ui.query.isBlank()) {
                OutlinedButton(onClick = onGoToMap, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Open map to save a place")
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
            ) {
                items(ui.places, key = { it.id }) { place ->
                    DestinationCard(
                        place = place,
                        selected = ui.selected?.id == place.id,
                        preview = if (ui.selected?.id == place.id) ui.preview else null,
                        depthMeters = if (ui.selected?.id == place.id) selectedDepth else null,
                        distanceUnit = ui.settings.distanceUnit,
                        depthUnit = ui.settings.depthUnit,
                        isNotify = place.id in notifyIds,
                        onToggleNotify = { vm.toggleNotify(place) },
                        onSelect = { vm.select(place) },
                        onStart = {
                            vm.startNavigation(place)
                            onGoToMap()
                        },
                    )
                }
            }
        }
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        androidx.compose.material3.SnackbarHost(hostState = snackbar, modifier = Modifier.padding(16.dp))
    }
}

/** Within this distance the destination counts as reached (nothing stops automatically). */
internal const val ARRIVAL_RADIUS_METERS = 50.0

/** The two halves of the Navigate tab. */
enum class NavigateTab(val label: String) { GO("Go"), RECORDS("Records") }

/** "● REC 2.3 km · 0:12:40": the live Navigate Record, ticking each second while active. */
@Composable
internal fun RecordingLine(
    recording: com.xennmap.data.tracking.TrackingController.State.Recording,
    distanceUnit: com.xennmap.domain.model.DistanceUnit,
) {
    var now by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(recording.isPaused, recording.activeSince) {
        while (!recording.isPaused) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1_000) }
        now = System.currentTimeMillis()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (recording.isPaused) "❚❚ REC" else "● REC",
            style = MaterialTheme.typography.labelLarge,
            color = if (recording.isPaused) XennThemeExtended.colors.warning else XennThemeExtended.colors.danger,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "${FormatUtils.distance(recording.distanceMeters, distanceUnit)} · ${FormatUtils.duration(recording.elapsedMillis(now))}",
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun DestinationCard(
    place: SavedPlace,
    selected: Boolean,
    preview: com.xennmap.domain.model.NavigationPlan?,
    distanceUnit: com.xennmap.domain.model.DistanceUnit,
    depthUnit: com.xennmap.domain.model.DepthUnit = com.xennmap.domain.model.DepthUnit.METERS,
    depthMeters: Double?,
    isNotify: Boolean,
    onToggleNotify: () -> Unit,
    onSelect: () -> Unit,
    onStart: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(place.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (place.isFavorite) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = "Favorite",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                GeoUtils.formatCoordinate(place.latitude, place.longitude),
                style = MaterialTheme.typography.bodySmall,
                color = XennThemeExtended.colors.textSecondary,
            )
            if (selected) {
                Spacer(Modifier.height(8.dp))
                if (preview != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        InfoCell(FormatUtils.distance(preview.distanceMeters, distanceUnit), "Distance")
                        InfoCell(FormatUtils.eta(preview.etaMinutes, preview.etaAssumed), "Est. time")
                        InfoCell(GeoUtils.formatBearing(preview.bearingDeg), "Bearing")
                    }
                } else {
                    Text(
                        "Waiting for GPS fix to compute distance…",
                        style = MaterialTheme.typography.bodySmall,
                        color = XennThemeExtended.colors.textSecondary,
                    )
                }
                if (FeatureAvailability.bathymetryControlsEnabled) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = depthMeters?.let { "Charted Depth: ${FormatUtils.depth(it, depthUnit)} (chart)" }
                            ?: "Charted Depth: unavailable (no chart data)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (depthMeters != null) MaterialTheme.colorScheme.secondary else XennThemeExtended.colors.textSecondary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onStart, enabled = preview != null, modifier = Modifier.weight(1.4f).heightIn(min = 52.dp)) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start", maxLines = 1)
                    }
                    OutlinedButton(onClick = onToggleNotify, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Icon(
                            Icons.Rounded.Notifications,
                            contentDescription = null,
                            tint = if (isNotify) MaterialTheme.colorScheme.secondary else LocalContentColor.current,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isNotify) "Notifying" else "Notify", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveSessionCard(
    viewModel: NavigationViewModel,
    recording: com.xennmap.data.tracking.TrackingController.State.Recording?,
    onEnded: () -> Unit,
    plan: com.xennmap.domain.model.NavigationPlan?,
    speed: String?,
    distanceUnit: com.xennmap.domain.model.DistanceUnit,
    destinationDepth: Double?,
    depthUnit: com.xennmap.domain.model.DepthUnit,
    isNotify: Boolean,
    onGoToMap: () -> Unit,
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val destination = session.destination ?: return
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Navigation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Heading to ${destination.name}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    when (session.phase) {
                        NavPhase.ACTIVE -> "Active"
                        NavPhase.PAUSED -> if (session.interrupted) "Interrupted" else "Paused"
                        NavPhase.IDLE -> ""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = XennThemeExtended.colors.textSecondary,
                )
            }
            Spacer(Modifier.height(10.dp))
            if (plan != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    com.xennmap.ui.components.HelmValue(
                        value = FormatUtils.distance(plan.distanceMeters, distanceUnit),
                        label = "Distance",
                        primary = true,
                    )
                    Spacer(Modifier.weight(1f))
                    com.xennmap.ui.components.HelmValue(
                        value = "${GeoUtils.directionArrow(plan.bearingDeg)} ${GeoUtils.formatBearing(plan.bearingDeg)}",
                        label = "Bearing",
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    com.xennmap.ui.components.StatValue(speed ?: "—", "Speed")
                    com.xennmap.ui.components.StatValue(FormatUtils.eta(plan.etaMinutes, plan.etaAssumed), "Est. travel time")
                    com.xennmap.ui.components.StatValue(GeoUtils.compassLabel(plan.bearingDeg), "Direction")
                }
            } else {
                Text(
                    "Waiting for GPS fix…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = XennThemeExtended.colors.textSecondary,
                )
            }
            if (recording != null && recording.linked) {
                Spacer(Modifier.height(8.dp))
                RecordingLine(recording, distanceUnit)
            }
            if (plan != null && plan.distanceMeters <= ARRIVAL_RADIUS_METERS) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Arrived — tap End to save this record",
                    style = MaterialTheme.typography.titleSmall,
                    color = XennThemeExtended.colors.safe,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (FeatureAvailability.bathymetryControlsEnabled) {
                Text(
                    text = destinationDepth?.let { "Charted Depth at destination: ${FormatUtils.depth(it, depthUnit)} (chart)" }
                        ?: "Charted Depth at destination: unavailable (no chart data)",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (destinationDepth != null) MaterialTheme.colorScheme.secondary else XennThemeExtended.colors.textSecondary,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { if (session.isActive) viewModel.pause() else viewModel.resume() }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(if (session.isActive) "Pause" else "Resume", maxLines = 1)
                }
                OutlinedButton(onClick = { val saved = recording?.linked == true; viewModel.end(); if (saved) onEnded() }, modifier = Modifier.weight(0.8f).heightIn(min = 52.dp)) { Text("End", maxLines = 1) }
                OutlinedButton(onClick = onGoToMap, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Map", maxLines = 1) }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { session.destination?.let { viewModel.toggleNotify(it) } }, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = if (isNotify) MaterialTheme.colorScheme.secondary else LocalContentColor.current,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isNotify) "Notifying — shown on Dashboard" else "Notify me about this destination",
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun InfoCell(value: String, label: String) {
    com.xennmap.ui.components.StatValue(value, label, valueStyle = MaterialTheme.typography.titleLarge)
}
