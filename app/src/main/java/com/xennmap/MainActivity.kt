package com.xennmap

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.xennmap.ui.theme.palette
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.xennmap.data.session.SessionCoordinator
import com.xennmap.domain.model.ThemeMode
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.presentation.AppViewModel
import com.xennmap.presentation.XennApp
import com.xennmap.ui.theme.XennTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()
    @Inject lateinit var sessions: SessionCoordinator
    @Inject lateinit var locations: LocationRepository
    private var notificationPermissionGranted by mutableStateOf(true)
    private var locationPermissionGranted by mutableStateOf(false)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshPermissions()
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        notificationPermissionGranted = hasNotificationPermission()
        locationPermissionGranted = hasLocationPermission()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                combine(sessions.guidance, sessions.recording) { guidance, recording ->
                    guidance.isActive || recording?.let { !it.isPaused && !it.interrupted } == true
                }.collect { live ->
                    if (live && Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission()) {
                        val preferences = getSharedPreferences("session-permissions", MODE_PRIVATE)
                        if (!preferences.getBoolean("notification-asked", false)) {
                            // Persist before launch: recreation must not trigger another dialog.
                            preferences.edit().putBoolean("notification-asked", true).apply()
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
            }
        }
        val initialThemeMode = appViewModel.settings.value.themeMode
        setContent {
            // Only the theme matters here; camera saves and other settings must not recompose the root.
            val themeMode by remember { appViewModel.settings.map { it.themeMode }.distinctUntilChanged() }
                .collectAsStateWithLifecycle(initialThemeMode)
            // Sail Mode: keep the screen on while XennMap is in front. The window flag is
            // dropped automatically when the app is closed; the power button still sleeps.
            val sailMode by remember { appViewModel.settings.map { it.sailMode }.distinctUntilChanged() }
                .collectAsStateWithLifecycle(appViewModel.settings.value.sailMode)
            // Keyed on the value so the flag is re-applied whenever the setting changes.
            DisposableEffect(sailMode) {
                val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (sailMode) window.addFlags(flag) else window.clearFlags(flag)
                onDispose { window.clearFlags(flag) }
            }
            val systemDark = isSystemInDarkTheme()
            val palette = themeMode.palette(systemDark)
            val darkTheme = palette.isDark
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            XennTheme(palette = palette) {
                XennApp(
                    viewModel = appViewModel,
                    notificationPermissionGranted = notificationPermissionGranted,
                    locationPermissionGranted = locationPermissionGranted,
                    onRequestLocationPermission = {
                        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    },
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        sessions.setAppVisible(true)
        locations.acquire(FOREGROUND_UI_OWNER)
        refreshPermissions()
    }

    override fun onPause() {
        locations.release(FOREGROUND_UI_OWNER)
        sessions.setAppVisible(false)
        super.onPause()
    }

    private fun refreshPermissions() {
        notificationPermissionGranted = hasNotificationPermission()
        locationPermissionGranted = hasLocationPermission()
        locations.refresh()
        sessions.refreshPermissions()
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun hasNotificationPermission(): Boolean = NotificationManagerCompat.from(this).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private companion object {
        const val FOREGROUND_UI_OWNER = LocationRepository.UI_OWNER
    }
}
