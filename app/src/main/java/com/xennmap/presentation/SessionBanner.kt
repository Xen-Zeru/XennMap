package com.xennmap.presentation

import android.content.Intent
import android.net.Uri
import android.provider.Settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Shared recovery controls remain accessible from every tab. */
@Composable
fun SessionBanner(
    viewModel: AppViewModel,
    notificationPermissionGranted: Boolean,
    locationPermissionGranted: Boolean,
    onRequestLocationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val context = LocalContext.current
    val guidance by viewModel.guidance.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val status by viewModel.sessionStatus.collectAsStateWithLifecycle()
    val recoveryRequired by viewModel.recoveryRequired.collectAsStateWithLifecycle()
    val liveSession = guidance.isRunning || recording != null
    val notificationWarning = liveSession && !notificationPermissionGranted
    val permissionWarning = status != null && !locationPermissionGranted
    if (status == null && !recoveryRequired && !notificationWarning) return

    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            // A Navigate Record pauses/ends both together, so it gets one row instead of two.
            val linked = recording?.linked == true && guidance.isRunning
            if (linked && (guidance.interrupted || recording?.interrupted == true)) {
                Text("Navigation interrupted · ${guidance.destination?.name.orEmpty()}. Resume to keep recording this trip.", style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton(onClick = viewModel::resumeGuidance) { Text("Resume navigation") }
                    TextButton(onClick = viewModel::endGuidance) { Text("End navigation") }
                }
            } else if (guidance.interrupted) {
                Text("Guidance interrupted · ${guidance.destination?.name.orEmpty()}", style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton(onClick = viewModel::resumeGuidance) { Text("Resume guidance") }
                    TextButton(onClick = viewModel::endGuidance) { Text("End guidance") }
                }
            }
            if (!linked && recording?.interrupted == true) {
                Text("Recording interrupted. Resume to continue this track.", style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton(onClick = viewModel::resumeRecording) { Text("Resume recording") }
                    TextButton(onClick = viewModel::endRecording) { Text("End recording") }
                }
            }
            if (permissionWarning) {
                Row {
                    TextButton(onClick = onRequestLocationPermission) { Text("Allow location") }
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                    }) { Text("App settings") }
                }
            }
            if (status?.contains("Enable device location", ignoreCase = true) == true) {
                TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) { Text("Location settings") }
            }
            if (notificationWarning) {
                Text("Notifications are disabled. Background sessions continue; enable notifications to see session controls.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onOpenNotificationSettings) { Text("Notification settings") }
            }
        }
    }
}
