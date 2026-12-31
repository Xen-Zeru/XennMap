package com.xennmap.presentation.tracks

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xennmap.data.tracking.TrackingController
import com.xennmap.domain.model.Track
import com.xennmap.ui.components.EmptyState
import com.xennmap.ui.components.ConfirmDialog
import com.xennmap.ui.components.StatusChip
import com.xennmap.ui.components.StatusTone
import com.xennmap.ui.theme.XennThemeExtended
import com.xennmap.utils.FormatUtils

@Composable
fun TracksScreen(
    onGoToMap: () -> Unit,
    vm: TracksViewModel = hiltViewModel(),
) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(ui.message) {
        ui.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Tracks", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Record breadcrumb trails of your trips. Everything is stored offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = XennThemeExtended.colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))

        val speed by vm.speedText.collectAsStateWithLifecycle()
        TrackingControlCard(
            tracking = ui.tracking,
            distanceUnit = ui.distanceUnit,
            speed = speed,
            onStart = vm::startTracking,
            onPause = vm::pauseTracking,
            onResume = vm::resumeTracking,
            onStop = vm::stopTracking,
        )

        Spacer(Modifier.height(16.dp))
        Text("History", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        RecordsList(vm = vm, onGoToMap = onGoToMap, modifier = Modifier.weight(1f))
    }

    // Bottom-anchored like every other screen (it previously covered the title).
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        SnackbarHost(hostState = snackbar, modifier = Modifier.padding(16.dp))
    }
}

/**
 * Navigate Records: every recorded trip, newest first. Navigation records are titled by their
 * destination; trips recorded without one (and every trip before v1.0.7) are "Free trip".
 * Also owns the delete confirmation.
 */
@Composable
fun RecordsList(
    vm: TracksViewModel,
    onGoToMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    if (ui.tracks.isEmpty()) {
        Column(modifier) {
            EmptyState(
                icon = Icons.Rounded.Route,
                title = "No records yet",
                message = "Navigate to a saved place, or tap Record trip, and your trail is saved here.",
            )
        }
    } else {
        LazyColumn(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
        ) {
            items(ui.tracks, key = { it.id }) { track ->
                TrackCard(
                    track = track,
                    distanceUnit = ui.distanceUnit,
                    onViewOnMap = {
                        vm.viewOnMap(track)
                        onGoToMap()
                    },
                    canDelete = !ui.isDeleting &&
                        (ui.tracking as? TrackingController.State.Recording)?.trackId != track.id,
                    onDelete = { vm.requestDelete(track) },
                )
            }
        }
    }

    ui.deleteCandidate?.let { track ->
        ConfirmDialog(
            title = "Delete track?",
            message = "\"${track.name}\" and its recorded points will be permanently deleted. This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = vm::confirmDelete,
            onDismiss = vm::dismissDelete,
            isBusy = ui.isDeleting,
            errorMessage = ui.deleteError,
            dismissOnConfirm = false,
        )
    }
}

/** Free-trip controls (no destination): Record trip when idle, live stats with Pause/Stop while recording. */
@Composable
fun FreeTripCard(vm: TracksViewModel) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val speed by vm.speedText.collectAsStateWithLifecycle()
    TrackingControlCard(
        tracking = ui.tracking,
        distanceUnit = ui.distanceUnit,
        speed = speed,
        onStart = vm::startTracking,
        onPause = vm::pauseTracking,
        onResume = vm::resumeTracking,
        onStop = vm::stopTracking,
    )
}

@Composable
private fun TrackingControlCard(
    tracking: TrackingController.State,
    distanceUnit: com.xennmap.domain.model.DistanceUnit,
    speed: String? = null,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when (val state = tracking) {
                is TrackingController.State.Recording -> {
                    // Tick once a second so the duration keeps counting even when no new
                    // breadcrumb arrives (e.g. while anchored); it stops while paused.
                    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(state.isPaused, state.activeSince) {
                        while (!state.isPaused) { now = System.currentTimeMillis(); delay(1_000) }
                        now = System.currentTimeMillis()
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(state.destinationName?.let { "Recording · To $it" } ?: "Recording free trip", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusChip(
                            label = if (state.interrupted) "Interrupted" else if (state.isPaused) "Paused" else "Recording",
                            tone = if (state.interrupted || state.isPaused) StatusTone.WARNING else StatusTone.SAFE,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column {
                            Text(speed ?: "—", style = MaterialTheme.typography.titleMedium)
                            Text("Speed", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                        }
                        Column {
                            Text(FormatUtils.distance(state.distanceMeters, distanceUnit), style = MaterialTheme.typography.titleMedium)
                            Text("Distance", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                        }
                        Column {
                            Text(FormatUtils.duration(state.elapsedMillis(now)), style = MaterialTheme.typography.titleMedium)
                            Text("Duration", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                        }
                        Column {
                            Text("${state.pointCount}", style = MaterialTheme.typography.titleMedium)
                            Text("Points", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { if (state.isPaused) onResume() else onPause() }) {
                            Icon(
                                imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (state.isPaused) "Resume" else "Pause")
                        }
                        OutlinedButton(onClick = onStop) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    }
                }
                TrackingController.State.Idle -> {
                    Text("Free trip", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Record a trail without a destination. Navigating to a place records automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = XennThemeExtended.colors.textSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onStart) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Record trip")
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackCard(
    track: Track,
    distanceUnit: com.xennmap.domain.model.DistanceUnit,
    onViewOnMap: () -> Unit,
    canDelete: Boolean,
    onDelete: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        track.destination?.let { "To ${it.name}" } ?: "Free trip",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        FormatUtils.dateTime(track.startedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = XennThemeExtended.colors.textSecondary,
                    )
                }
                IconButton(onClick = onDelete, enabled = canDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Delete ${track.name}",
                        tint = XennThemeExtended.colors.danger,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column {
                    Text(FormatUtils.distance(track.distanceMeters, distanceUnit), style = MaterialTheme.typography.bodyLarge)
                    Text("Distance", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                }
                Column {
                    Text(FormatUtils.duration(track.durationMillis), style = MaterialTheme.typography.bodyLarge)
                    Text("Duration", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                }
                Column {
                    Text("${track.pointCount}", style = MaterialTheme.typography.bodyLarge)
                    Text("Points", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onViewOnMap) {
                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("View on Map")
            }
        }
    }
}
