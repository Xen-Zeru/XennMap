package com.xennmap.map

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.xennmap.MainActivity
import com.xennmap.domain.model.DepthUnit
import com.xennmap.domain.model.ThemeMode
import com.xennmap.domain.repository.PreferencesRepository
import com.xennmap.presentation.map.MapViewModel
import com.xennmap.utils.FormatUtils
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** Real offline Map surface. Run on an isolated emulator with host-sent GPS fixes. */
class OfflineReadinessChecks(private val runner: Instrumentation) {
    private lateinit var activity: MainActivity
    private val context get() = runner.targetContext
    private val output get() = File(context.cacheDir, "offline-local").apply { mkdirs() }
    private fun log(message: String) = runner.sendStatus(0, Bundle().apply { putString("stream", "$message\n") })
    private fun await(label: String, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 25_000
        while (!condition()) { check(SystemClock.elapsedRealtime() < end) { "Timed out: $label" }; Thread.sleep(100) }
    }
    private fun root(): AccessibilityNodeInfo? { if (android.os.Build.VERSION.SDK_INT >= 33) runner.uiAutomation.clearCache(); return runner.uiAutomation.rootInActiveWindow }
    private fun nodes(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
        if (node == null) emptyList() else listOf(node) + (0 until node.childCount).flatMap { nodes(node.getChild(it)) }
    private fun click(label: String) {
        await("click $label") {
            var node = nodes(root()).firstOrNull { it.text?.toString() == label || it.contentDescription?.toString() == label }
            while (node != null) {
                if (node.isEnabled && node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { Thread.sleep(500); return@await true }
                node = node.parent
            }; false
        }
    }
    private fun view(): MapView? {
        fun find(v: View): MapView? = if (v is MapView) v else if (v is ViewGroup)
            (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) } else null
        var result: MapView? = null; runner.runOnMainSync { result = find(activity.window.decorView) }; return result
    }
    private fun <T> map(block: (MapLibreMap, MapView) -> T): T {
        lateinit var v: MapView; await("MapView") { view()?.also { v = it } != null }
        val ref = AtomicReference<MapLibreMap>(); runner.runOnMainSync { v.getMapAsync { ref.set(it) } }
        await("MapLibre") { ref.get() != null }
        var result: Result<T>? = null; runner.runOnMainSync { result = runCatching { block(ref.get(), v) } }
        return checkNotNull(result).getOrThrow()
    }
    private fun capture(name: String) { runner.uiAutomation.takeScreenshot()!!.let { b ->
        File(output, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
    } }
    fun run() {
        var preferences: PreferencesRepository? = null
        var original: com.xennmap.domain.model.AppSettings? = null
        var finishCode = Activity.RESULT_OK
        var finishMessage = "Offline numeric/GPS/unit/selected-point/theme and rendered-symbol checks passed\n"
        try {
            check(context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0)
            val manager = context.getSystemService(ConnectivityManager::class.java)
            check(manager.activeNetwork == null) { "An Android default network is still available" }
            activity = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            if (view() == null) click("OPEN MAP")
            await("style") { map { m, _ -> m.style?.isFullyLoaded == true } }
            val vm = map { _, v -> ViewModelProvider(checkNotNull(v.findViewTreeLifecycleOwner()) as ViewModelStoreOwner)[MapViewModel::class.java] }
            preferences = MapViewModel::class.java.getDeclaredField("preferencesRepository").apply { isAccessible = true }.get(vm) as PreferencesRepository
            original = preferences.settingsState.value
            await("offline state and current GPS") { !vm.uiState.value.online && vm.uiState.value.gps.hasFix && vm.uiState.value.gps.fix?.bearingDeg != null }
            val fix = checkNotNull(vm.uiState.value.gps.fix)
            check(fix.accuracyMeters > 0 && fix.speedMps.isFinite() && fix.bearingDeg?.isFinite() == true)
            log("Real Android provider offline fix: lat=${fix.latitude},lon=${fix.longitude},accuracy=${fix.accuracyMeters},speedMps=${fix.speedMps},bearing=${fix.bearingDeg},timestamp=${fix.timestamp},elapsedNanos=${fix.elapsedRealtimeNanos}")
            await("GPS 107 m") { vm.uiState.value.gpsChartedDepth.meters == 107.0 }
            check(nodes(root()).any { it.text?.toString() == "Offline" })
            for ((unit, formatted) in listOf(DepthUnit.METERS to "107 m", DepthUnit.FEET to "351 ft", DepthUnit.FATHOMS to "58.5 fm")) {
                runBlocking { preferences.setDepthUnit(unit) }
                await("unit $unit") { nodes(root()).any { it.text?.toString() == formatted } }
                check(FormatUtils.depth(107.0, unit) == formatted)
                log("Offline GPS conversion $unit=$formatted")
            }
            runner.runOnMainSync { vm.selectPoint(12.502083333333333, 121.50208333333333) }
            await("selected point 57 m") { vm.uiState.value.inspectedChartedDepth.meters == 57.0 }
            await("Selected Location UI") { nodes(root()).any { it.text?.toString() == "Selected Location" } }; Thread.sleep(400)
            capture("selected-point-offline")
            runner.runOnMainSync { vm.dismissSelectedPoint() }
            runBlocking { preferences.setDepthUnit(DepthUnit.METERS); preferences.setDepthLabels(true) }
            val rows = JSONArray()
            for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                runBlocking { preferences.setThemeMode(theme) }; Thread.sleep(1500)
                await("reloaded $theme style") { map { m, _ -> m.style?.let {
                    it.isFullyLoaded && JSONObject(it.json).optString("name").contains(if (theme == ThemeMode.LIGHT) "Light" else "Dark")
                } == true } }
                map { m, _ -> m.cameraPosition = CameraPosition.Builder().target(LatLng(11.19, 123.86)).zoom(12.0).build() }
                Thread.sleep(3000)
                val row = map { m, v ->
                    val style = checkNotNull(m.style)
                    check(style.getLayer("xenn-l-bathy-raster") == null)
                    check(style.layers.none { it.id.contains("contour", ignoreCase = true) })
                    val source = style.getSource("xenn-depth-labels") as GeoJsonSource
                    val samples = source.querySourceFeatures(null).distinctBy { it.id() }
                    // A source query returns loaded tiles only; missing glyphs can also leave it empty.
                    val rect = RectF(0f, 0f, v.width.toFloat(), v.height.toFloat())
                    val rendered = m.queryRenderedFeatures(rect, "xenn-depth-labels")
                    val gps = m.queryRenderedFeatures(rect, "xenn-l-loc-dot", "xenn-l-loc-arrow")
                    JSONObject().put("theme", theme.name).put("sourceLabels", samples.size).put("renderedLabels", rendered.size)
                        .put("renderedGps", gps.size).put("actualLayers", JSONArray(style.layers.map { it.id }))
                }
                rows.put(row); capture("${theme.name}-fresh-map")
                log("Offline render observation: $row")
                check(row.getInt("renderedGps") > 0) { "Local GPS marker did not render offline" }
                check(row.getInt("renderedLabels") > 0) { "Locally generated depth labels did not render offline" }
                var oldImages = emptySet<String>()
                for (unit in DepthUnit.entries) {
                    runBlocking { preferences.setDepthUnit(unit) }
                    await("rendered labels in $unit") { map { m, v ->
                        val features = m.queryRenderedFeatures(RectF(0f, 0f, v.width.toFloat(), v.height.toFloat()), "xenn-depth-labels")
                        features.isNotEmpty() && features.all { it.getStringProperty("label") == FormatUtils.depth(-it.getNumberProperty("elevation").toDouble(), unit) }
                    } }
                    val names = map { m, _ ->
                        val active = checkNotNull(m.style)
                        val source = active.getSource("xenn-depth-labels") as GeoJsonSource
                        val names = source.querySourceFeatures(null).map { "xenn-depth-text:" + it.getStringProperty("label") }.toSet()
                        check(names.size in 1..128)
                        names.forEach { checkNotNull(active.getImage(it)).recycle() }
                        (oldImages - names).forEach { check(active.getImage(it) == null) { "Stale unit image retained: $it" } }
                        names
                    }
                    oldImages = names
                    log("$theme $unit: rendered source-cell labels validated; ${names.size} active images; obsolete images removed")
                }
                val elapsed = map { m, _ ->
                    val source = m.style!!.getSource("xenn-depth-labels") as GeoJsonSource
                    val values = source.querySourceFeatures(null).map { it.getStringProperty("label") }.distinct()
                    val start = SystemClock.elapsedRealtimeNanos()
                    values.forEach { com.xennmap.presentation.map.MapTextBitmapFactory.depth(context, it, theme == ThemeMode.DARK).recycle() }
                    (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0 to values.size
                }
                log("$theme local text-image benchmark: ${elapsed.second} actual visible values in ${elapsed.first} ms on main thread; not native-map FPS")
                runBlocking { preferences.setDepthUnit(DepthUnit.METERS) }

            }
            File(output, "rendering.json").writeText(rows.toString(2))
            check(manager.activeNetwork == null)
        } catch (error: Throwable) {
            finishCode = Activity.RESULT_CANCELED
            finishMessage = "Offline check failed: ${error.stackTraceToString()}\n"
        } finally {
            original?.let { old -> runBlocking { preferences?.setLayers(old.layers); preferences?.setDepthUnit(old.depthUnit); preferences?.setThemeMode(old.themeMode) } }
        }
        // Finishing instrumentation may terminate the process; restore preferences first.
        runner.finish(finishCode, Bundle().apply { putString("stream", finishMessage) })
    }
}
