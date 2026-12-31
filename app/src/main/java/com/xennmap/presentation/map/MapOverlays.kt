package com.xennmap.presentation.map

import com.xennmap.ui.icons.XennIcons
import androidx.compose.foundation.Canvas
import com.xennmap.ui.theme.XennSpacing
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.xennmap.domain.model.BathymetryData
import com.xennmap.domain.model.ChartDepth
import com.xennmap.presentation.common.DownloadBounds
import com.xennmap.domain.model.DepthUnit
import com.xennmap.domain.model.DistanceUnit
import com.xennmap.domain.model.GpsState
import com.xennmap.domain.model.MapLayers
import com.xennmap.domain.model.NavPhase
import com.xennmap.domain.model.NavigationPlan
import com.xennmap.domain.model.SavedPlace
import com.xennmap.domain.model.SpeedUnit
import com.xennmap.presentation.common.FeatureAvailability
import com.xennmap.ui.components.GlassPanel
import com.xennmap.ui.components.StatusChip
import com.xennmap.ui.components.StatusTone
import com.xennmap.ui.components.categoryColor
import com.xennmap.ui.theme.XennThemeExtended
import com.xennmap.utils.FormatUtils
import com.xennmap.utils.GeoUtils
import kotlin.math.roundToInt

// ------------------------------------------------------------------ controls

@Composable
fun MapControls(
    bearing: Double,
    measuring: Boolean = false,
    onMeasure: () -> Unit,
    onLayers: () -> Unit,
    onMyLocation: () -> Unit,
    onCompass: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buttons: @Composable () -> Unit = {
        if(!measuring) RoundControlButton(icon = XennIcons.Straighten, description = "Measure distance", onClick = onMeasure)
        RoundControlButton(icon = XennIcons.Layers, description = "Map layers", onClick = onLayers)
        RoundControlButton(icon = XennIcons.MyLocation, description = "Center on me", onClick = onMyLocation)
        RoundControlButton(
            icon = XennIcons.Explore,
            description = "Compass — reset north",
            onClick = onCompass,
            badge = if (bearing % 360.0 == 0.0) null else "${bearing.roundToInt().mod(360)}°",
        )
    }
    if(measuring) Row(modifier,horizontalArrangement=Arrangement.spacedBy(8.dp)) { buttons() }
    else Column(modifier,verticalArrangement=Arrangement.spacedBy(XennSpacing.xs)) { buttons() }

}

@Composable
private fun RoundControlButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    badge: String? = null,
) {
    GlassPanel {
        Box(contentAlignment = Alignment.Center) {
            IconButton(onClick = onClick, modifier = Modifier.size(XennSpacing.touchTarget)) {
                Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
            }
            if (badge != null) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------- location card

@Composable
fun LocationCard(
    gps: GpsState,
    heading: Float? = gps.fix?.bearingDeg,
    compassUnreliable: Boolean = false,
    /** Drives the compass dial: the phone's compass, so it turns as the phone turns. */
    dialHeadingDeg: Float? = heading,
    distanceUnit: DistanceUnit,
    speedUnit: SpeedUnit,
    reading: ChartedDepthState,
    depthUnit: DepthUnit,
    /** Compact (the default) keeps the map visible: speed, heading, a small dial and Mark Location. */
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onMarkLocation: () -> Unit,
    modifier: Modifier = Modifier,
    recording: com.xennmap.data.tracking.TrackingController.State.Recording? = null,
) {
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = XennSpacing.card).padding(bottom = XennSpacing.card)) {
            MapCardHeader(
                expanded = !collapsed,
                expandLabel = "Expand location card",
                collapseLabel = "Collapse location card",
                onToggle = onToggleCollapse,
            ) {
                Text(
                    text = "CURRENT LOCATION",
                    style = MaterialTheme.typography.labelLarge,
                    color = XennThemeExtended.colors.textSecondary,
                )
            }
            val fix = gps.fix
            if (fix == null) {
                Text(
                    text = if (gps.isStarted) "Waiting for GPS fix…" else "Location is off",
                    style = MaterialTheme.typography.bodyLarge,
                    color = XennThemeExtended.colors.textSecondary,
                )
                if (!collapsed && FeatureAvailability.numericDepthEnabled) {
                    Spacer(Modifier.height(XennSpacing.sm))
                    CompactDepthRow(reading, depthUnit)
                }
            } else {
                // Helm readouts: speed and heading are what a skipper glances at.
                val headingText = heading?.let {
                    GeoUtils.formatBearing(it.toDouble()) + if (compassUnreliable) " ⚠" else ""
                } ?: "—"
                val headingLabel = if (compassUnreliable) "Heading · calibrate" else "Heading"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (collapsed) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(XennSpacing.lg)) {
                            com.xennmap.ui.components.HelmValue(
                                value = FormatUtils.speed(fix.speedMps, speedUnit), label = "Speed", primary = true, compact = true,
                            )
                            com.xennmap.ui.components.HelmValue(value = headingText, label = headingLabel, compact = true)
                        }
                        com.xennmap.ui.components.CompassDial(
                            headingDeg = dialHeadingDeg, unreliable = compassUnreliable, size = 76.dp,
                        )
                    } else {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(XennSpacing.xs)) {
                            com.xennmap.ui.components.HelmValue(
                                value = FormatUtils.speed(fix.speedMps, speedUnit), label = "Speed", primary = true,
                            )
                            com.xennmap.ui.components.HelmValue(value = headingText, label = headingLabel)
                        }
                        Spacer(Modifier.width(XennSpacing.xs))
                        com.xennmap.ui.components.CompassDial(
                            headingDeg = dialHeadingDeg, unreliable = compassUnreliable, size = 116.dp,
                        )
                    }
                }
                if (recording != null) {
                    Spacer(Modifier.height(XennSpacing.xs))
                    com.xennmap.presentation.navigation.RecordingLine(recording, distanceUnit)
                }
                if (!collapsed) {
                    Spacer(Modifier.height(XennSpacing.sm))
                    Text(
                        GeoUtils.formatCoordinate(fix.latitude, fix.longitude),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(XennSpacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(XennSpacing.lg)) {
                        com.xennmap.ui.components.StatValue("±${fix.accuracyMeters.roundToInt()} m", "Accuracy")
                        gps.satelliteCount?.let { sats ->
                            com.xennmap.ui.components.StatValue("$sats", "Satellites")
                        }
                    }
                    if (FeatureAvailability.numericDepthEnabled) {
                        Spacer(Modifier.height(XennSpacing.sm))
                        CompactDepthRow(reading, depthUnit)
                    }
                }
                Spacer(Modifier.height(XennSpacing.sm))
                Button(
                    onClick = onMarkLocation,
                    modifier = Modifier.fillMaxWidth().heightIn(min = XennSpacing.touchTarget),
                    contentPadding = PaddingValues(horizontal = XennSpacing.md),
                ) {
                    Icon(XennIcons.NearMe, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(XennSpacing.xs))
                    Text("Mark Location", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * Header of a floating map card: a grab handle, a title row and an expand/collapse chevron.
 * The whole row toggles, so a thumb can hit it anywhere.
 */
@Composable
private fun MapCardHeader(
    expanded: Boolean,
    expandLabel: String,
    collapseLabel: String,
    onToggle: () -> Unit,
    title: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (expanded) collapseLabel else expandLabel, onClick = onToggle),
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .align(Alignment.CenterHorizontally)
                .size(width = 32.dp, height = 4.dp)
                .background(XennThemeExtended.colors.textSecondary.copy(alpha = 0.35f), CircleShape),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = title)
            IconButton(onClick = onToggle, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = if (expanded) XennIcons.ExpandMore else XennIcons.ExpandLess,
                    contentDescription = if (expanded) collapseLabel else expandLabel,
                    tint = XennThemeExtended.colors.textSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** Presentation only: the caller supplies the existing coordinate-validated query state. */
@Composable
private fun CompactDepthRow(reading: ChartedDepthState, unit: DepthUnit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(XennIcons.Water, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
        if (reading.meters != null) {
            Text(FormatUtils.depth(reading.meters, unit), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.secondary)
        }
        Column(Modifier.weight(1f)) {
            Text("Depth", style = MaterialTheme.typography.labelMedium)
            if (reading.meters == null) Text(reading.status, style = MaterialTheme.typography.bodyMedium)
            Text("GEBCO chart data", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
        }
    }

}

// ------------------------------------------------------- selected point

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectedPointSheet(
    reading: ChartedDepthState = ChartedDepthState(),
    point: MapViewModel.SelectedPoint,
    depthUnit: DepthUnit,
    onSave: () -> Unit,
    onNavigate: () -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Selected Location", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = XennIcons.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    GeoUtils.formatCoordinate(point.latitude, point.longitude),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (FeatureAvailability.numericDepthEnabled) {
                val current = reading.takeIf { it.latitude == point.latitude && it.longitude == point.longitude }
                    ?: ChartedDepthState(status = "Loading charted depth…")
                CompactDepthRow(current, depthUnit)
            }
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(onClick = onSave, modifier = Modifier.weight(1.2f)) {
                    Icon(XennIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", maxLines = 1)
                }
                OutlinedButton(onClick = onNavigate, modifier = Modifier.weight(1.2f)) {
                    Icon(XennIcons.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Navigate", maxLines = 1)
                }
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(0.6f)) {
                    Icon(
                        XennIcons.Close,
                        contentDescription = "Cancel",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = "You can save places anywhere — even far from your boat. Saved locations are stored locally.",
                style = MaterialTheme.typography.bodySmall,
                color = XennThemeExtended.colors.textSecondary,
            )
        }
    }
}

// ------------------------------------------------------ custom area picker

/** Fixed screen-space frame the user sizes by panning/zooming the map. */
@Composable
fun FrameReticle(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.tertiary
    val stroke = 3.dp
    val cornerLen = 26.dp
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cl = cornerLen.toPx()
        val sw = stroke.toPx()
        // top-left
        drawLine(color, Offset(0f, cl), Offset(0f, 0f), sw)
        drawLine(color, Offset(0f, 0f), Offset(cl, 0f), sw)
        // top-right
        drawLine(color, Offset(w - cl, 0f), Offset(w, 0f), sw)
        drawLine(color, Offset(w, 0f), Offset(w, cl), sw)
        // bottom-left
        drawLine(color, Offset(0f, h - cl), Offset(0f, h), sw)
        drawLine(color, Offset(0f, h), Offset(cl, h), sw)
        // bottom-right
        drawLine(color, Offset(w - cl, h), Offset(w, h), sw)
        drawLine(color, Offset(w, h - cl), Offset(w, h), sw)
    }
}

/** Live stats + actions for the framed custom download area. */
@Composable
fun AreaPickerOverlay(
    bounds: DownloadBounds,
    onCancel: () -> Unit,
    onDownload: (DownloadBounds) -> Unit,
    modifier: Modifier = Modifier,
) {
    val estMb = (bounds.areaKm2 * 0.02).toInt().coerceIn(20, 4_000)
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Custom download area", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pan and zoom — the frame on screen is your selection.",
                style = MaterialTheme.typography.bodySmall,
                color = XennThemeExtended.colors.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column {
                    Text("≈ $estMb MB", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                    Text("Estimated download", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                }
                Column {
                    Text("${bounds.areaKm2.roundToInt()} km²", style = MaterialTheme.typography.titleMedium)
                    Text("Area", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                }
                Column {
                    Text("6–11", style = MaterialTheme.typography.titleMedium)
                    Text("Zoom range", style = MaterialTheme.typography.labelSmall, color = XennThemeExtended.colors.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (FeatureAvailability.offlineDownloadsEnabled) "Downloading uses mobile data or Wi-Fi. Depth inside the frame will be marked as downloaded."
                else FeatureAvailability.unavailableMessage,
                style = MaterialTheme.typography.bodySmall,
                color = XennThemeExtended.colors.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { if (FeatureAvailability.offlineDownloadsEnabled) onDownload(bounds) },
                    enabled = FeatureAvailability.offlineDownloadsEnabled,
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text("Download area", maxLines = 1)
                }
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(0.8f)) {
                    Text("Cancel", maxLines = 1)
                }
            }
        }
    }
}

// ------------------------------------------------------------------- nav card

@Composable
fun NavigationCard(
    plan: NavigationPlan?,
    phase: NavPhase,
    interrupted: Boolean = false,
    distanceUnit: DistanceUnit,
    speedUnit: SpeedUnit,
    depthUnit: DepthUnit,
    destinationDepth: ChartDepth?,
    liveDepth: ChartDepth?,
    onPauseResume: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
    recording: com.xennmap.data.tracking.TrackingController.State.Recording? = null,
    speedMps: Float? = null,
    headingDeg: Float? = null,
    compassUnreliable: Boolean = false,
) {
    // Compact by default so the route stays visible; expand for speed, ETA and the trip record.
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val recordingLinked = recording != null && recording.linked
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = XennSpacing.card).padding(bottom = XennSpacing.card)) {
            MapCardHeader(
                expanded = expanded,
                expandLabel = "Expand navigation card",
                collapseLabel = "Collapse navigation card",
                onToggle = { expanded = !expanded },
            ) {
                Icon(
                    imageVector = XennIcons.Navigation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(XennSpacing.xs))
                Text(
                    text = plan?.destination?.name?.uppercase() ?: "NAVIGATION",
                    style = MaterialTheme.typography.labelLarge,
                    color = XennThemeExtended.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (recordingLinked && !expanded) {
                    Text(
                        "● REC",
                        style = MaterialTheme.typography.labelMedium,
                        color = XennThemeExtended.colors.danger,
                        modifier = Modifier.padding(horizontal = XennSpacing.xs),
                    )
                }
                StatusChip(
                    label = when (phase) {
                        NavPhase.ACTIVE -> "Navigating"
                        NavPhase.PAUSED -> if (interrupted) "Interrupted" else "Paused"
                        NavPhase.IDLE -> "Ready"
                    },
                    tone = if (phase == NavPhase.ACTIVE) StatusTone.SAFE else StatusTone.WARNING,
                )
            }
            if (plan == null) {
                Text(
                    text = if (interrupted) "Guidance interrupted. Resume when ready." else if (phase == NavPhase.PAUSED) "Guidance paused" else "Waiting for GPS fix…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = XennThemeExtended.colors.textSecondary,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val distance = FormatUtils.distance(plan.distanceMeters, distanceUnit)
                    val bearing = "${GeoUtils.directionArrow(plan.bearingDeg)} ${GeoUtils.formatBearing(plan.bearingDeg)}"
                    if (expanded) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(XennSpacing.xs)) {
                            com.xennmap.ui.components.HelmValue(value = distance, label = "Distance", primary = true)
                            com.xennmap.ui.components.HelmValue(value = bearing, label = "Bearing")
                        }
                    } else {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(XennSpacing.lg)) {
                            com.xennmap.ui.components.HelmValue(value = distance, label = "Distance", primary = true, compact = true)
                            com.xennmap.ui.components.HelmValue(value = bearing, label = "Bearing", compact = true)
                        }
                    }
                    Spacer(Modifier.width(XennSpacing.xs))
                    com.xennmap.ui.components.CompassDial(
                        headingDeg = headingDeg,
                        targetBearingDeg = plan.bearingDeg.toFloat(),
                        unreliable = compassUnreliable,
                        size = if (expanded) 116.dp else 84.dp,
                    )
                }
                if (expanded) {
                    Spacer(Modifier.height(XennSpacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(XennSpacing.lg)) {
                        com.xennmap.ui.components.StatValue(
                            value = speedMps?.let { FormatUtils.speed(it, speedUnit) } ?: "—",
                            label = "Speed",
                        )
                        com.xennmap.ui.components.StatValue(
                            value = FormatUtils.eta(plan.etaMinutes, plan.etaAssumed),
                            label = "Est. travel time",
                        )
                        com.xennmap.ui.components.StatValue(
                            value = GeoUtils.compassLabel(plan.bearingDeg),
                            label = "Direction",
                        )
                        if (FeatureAvailability.bathymetryControlsEnabled) {
                            com.xennmap.ui.components.StatValue(
                                value = destinationDepth?.let { FormatUtils.depth(it.meters, depthUnit) } ?: "—",
                                label = if (destinationDepth?.downloaded == true) "Destination (downloaded)" else "Destination (chart)",
                            )
                            if (liveDepth != null) {
                                com.xennmap.ui.components.StatValue(
                                    value = FormatUtils.depth(liveDepth.meters, depthUnit),
                                    label = if (liveDepth.downloaded) "Here (downloaded)" else "Here (chart)",
                                )
                            }
                        }
                    }
                    if (recordingLinked) {
                        Spacer(Modifier.height(XennSpacing.xs))
                        com.xennmap.presentation.navigation.RecordingLine(recording!!, distanceUnit)
                    }
                }
                if (plan.distanceMeters <= com.xennmap.presentation.navigation.ARRIVAL_RADIUS_METERS) {
                    Spacer(Modifier.height(XennSpacing.xs))
                    Text(
                        "Arrived — tap End to save this record",
                        style = MaterialTheme.typography.titleSmall,
                        color = XennThemeExtended.colors.safe,
                    )
                }
                Spacer(Modifier.height(XennSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(XennSpacing.xs)) {
                    OutlinedButton(onClick = onPauseResume, modifier = Modifier.weight(1f).heightIn(min = XennSpacing.touchTarget)) {
                        Icon(
                            imageVector = if (phase == NavPhase.ACTIVE) XennIcons.Pause else XennIcons.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (phase == NavPhase.ACTIVE) "Pause" else "Resume")
                    }
                    OutlinedButton(onClick = onEnd, modifier = Modifier.weight(1f).heightIn(min = XennSpacing.touchTarget)) {
                        Icon(XennIcons.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("End")
                    }
                }
            }
        }
    }
}


// -------------------------------------------------------------- layers sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(
    layers: MapLayers,
    depthUnit: DepthUnit,
    bathymetry: BathymetryData?,
    dark: Boolean,
    onToggleBathymetry: (Boolean) -> Unit,
    onToggleDepthLabels: (Boolean) -> Unit,
    onTogglePlaces: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Map layers", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            LayerToggle(
                "Bathymetry",
                if (FeatureAvailability.bathymetryControlsEnabled) "Depth zones from available chart data"
                else FeatureAvailability.unavailableMessage,
                FeatureAvailability.visibleLayers(layers).bathymetryEnabled,
                onToggleBathymetry,
                enabled = FeatureAvailability.bathymetryControlsEnabled,
            )
            LayerToggle(
                "Depth labels",
                "GEBCO estimated depths · PAR ∩ bundled grids · ${depthUnit.label} (change in Profile)",
                FeatureAvailability.visibleLayers(layers).depthLabelsEnabled,
                onToggleDepthLabels,
                enabled = FeatureAvailability.depthLabelsEnabled,
            )
            LayerToggle("Saved places", "Your pins, docks and fishing spots", layers.savedPlacesVisible, onTogglePlaces)

            if (FeatureAvailability.bathymetryControlsEnabled) {
                Spacer(Modifier.height(8.dp))
                Text("DEPTH", style = MaterialTheme.typography.labelLarge, color = XennThemeExtended.colors.textSecondary)
                DepthLegend(bathymetry = bathymetry, dark = dark)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = bathymetry?.dataset?.let {
                        "Source: ${it.source}\nLicense: ${it.license}\nCoverage: ${it.coverageNote}"
                    } ?: "Depth data loads shortly after opening the map.",
                    style = MaterialTheme.typography.bodySmall,
                    color = XennThemeExtended.colors.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = XennIcons.Warning,
                        contentDescription = null,
                        tint = XennThemeExtended.colors.warning,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Depth layer shows chart data, not live measurements from your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = XennThemeExtended.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun LayerToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = XennThemeExtended.colors.textSecondary,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun DepthLegend(
    bathymetry: BathymetryData?,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val ramp = if (dark) com.xennmap.ui.theme.BathyDarkRamp else com.xennmap.ui.theme.BathyLightRamp
    val labels = listOf("0–5 m", "5–10 m", "10–20 m", "20–50 m", "50–100 m", "100–200 m", "200 m+")
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(ramp[index], RoundedCornerShape(4.dp))
                )
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ---------------------------------------------------------------- place sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceSheet(
    place: SavedPlace,
    onNavigate: () -> Unit,
    onOpenOnMap: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(categoryColor(place.category), CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(place.category.label, style = MaterialTheme.typography.labelLarge, color = XennThemeExtended.colors.textSecondary)
            }
            Text(place.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                GeoUtils.formatCoordinate(place.latitude, place.longitude),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (place.note.isNotBlank()) {
                Text(place.note, style = MaterialTheme.typography.bodyMedium, color = XennThemeExtended.colors.textSecondary)
            }
            Text(
                com.xennmap.ui.components.PlaceDefaults.savedLine(place.createdAt, place.updatedAt),
                style = MaterialTheme.typography.bodySmall,
                color = XennThemeExtended.colors.textSecondary,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onNavigate, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Icon(XennIcons.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Navigate", maxLines = 1)
                }
                OutlinedButton(onClick = onOpenOnMap, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text("Open on Map", maxLines = 1)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(XennIcons.Edit, contentDescription = "Edit place", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(onClick = onToggleFavorite, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(
                        imageVector = if (place.isFavorite) XennIcons.Star else XennIcons.StarBorder,
                        contentDescription = if (place.isFavorite) "Remove from favorites" else "Add to favorites",
                        tint = if (place.isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
                OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(
                        XennIcons.Delete,
                        contentDescription = "Delete place",
                        tint = XennThemeExtended.colors.danger,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

