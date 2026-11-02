package com.xennmap.map

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Bundle
import android.view.View
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import com.xennmap.presentation.common.FeatureAvailability
import com.xennmap.domain.model.MapLayers
import com.xennmap.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import androidx.lifecycle.ViewModelProvider
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.xennmap.presentation.XennApp
import com.xennmap.presentation.Routes
import com.xennmap.ui.theme.XennTheme
import com.xennmap.presentation.AppViewModel
import com.xennmap.domain.model.ThemeMode
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** Runs the real Compose app/MapLibre view using platform APIs, without test dependencies. */
class MapRenderingChecks(private val runner: Instrumentation) {
    private val targetContext get() = runner.targetContext
    private val uiAutomation get() = runner.uiAutomation
    private fun runOnMainSync(block: () -> Unit) = runner.runOnMainSync(block)
    private lateinit var activity: Activity
    private lateinit var output: File
    private var stage = "after"
    private val results = JSONArray()

    fun run(stage: String) {
        this.stage = stage
        output = File(targetContext.cacheDir, "map-verification-$stage").apply { mkdirs() }
        try {
            activity = runner.startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Thread.sleep(2000)
            if (stage == "route") {
                val controller = AtomicReference<NavHostController>()
                runOnMainSync {
                    (activity as ComponentActivity).setContent {
                        val nav = rememberNavController()
                        controller.set(nav)
                        XennTheme(darkTheme = true) { XennApp(nav) }
                    }
                }
                Thread.sleep(1000)
                runOnMainSync { controller.get().navigate(Routes.OFFLINE) }
                Thread.sleep(1000)
                runOnMainSync {
                    check(controller.get().currentDestination?.route == Routes.MAP)
                    check(controller.get().previousBackStackEntry?.destination?.route != Routes.OFFLINE)
                }
                File(output, "retired-route-check.txt").writeText("Retired offline route redirects to Map and is removed from back stack.")
                runner.finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "Retired offline route passed\n") })
                return
            }
            if (mapView() == null) click("OPEN MAP")
            awaitStyle()
            val originalCamera = onMap { map, _ -> map.cameraPosition }
            if (stage == "lifecycle") {
                click("Navigate"); click("Home Dock"); click("Start")
                awaitStyle(); Thread.sleep(1500)
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK) // Dismiss the place details opened by FlyToPlace.
                Thread.sleep(500)
                onMap { map, _ -> map.cameraPosition = CameraPosition.Builder().target(LatLng(11.19, 123.86)).zoom(9.0).build() }
                Thread.sleep(1000)
            }
            if (stage == "after") {
                val effective = FeatureAvailability.visibleLayers(MapLayers(true, true, false))
                check(!effective.bathymetryEnabled && !effective.depthLabelsEnabled && !effective.savedPlacesVisible)
            }
            val poses = listOf(
                Triple("manila", 14.5995, 120.9842),
                Triple("cebu", 10.3157, 123.8854),
                Triple("bacolod", 10.6765, 122.9509),
                Triple("sipalay", 9.7502, 122.4030),
                Triple("negros-coast", 9.82, 122.35),
            )
            val themes = when (stage) {
                "lifecycle" -> emptyList()
                "offline" -> listOf("Light")
                else -> listOf("Light", "Dark")
            }
            val capturePoses = if (stage == "offline") listOf(
                Triple("cached-cebu", 10.3157, 123.8854),
                Triple("uncached-basco", 20.451, 121.969),
                Triple("uncached-dapa", 9.758, 126.051),
            ) else poses
            for (theme in themes) {
                val prior = onMap { map, _ -> map.cameraPosition }
                click("Profile"); click(theme); click("Map")
                awaitStyle()
                Thread.sleep(1000)
                if (stage == "after") onMap { map, _ ->
                    val actual = map.cameraPosition
                    check(kotlin.math.abs(actual.target!!.latitude - prior.target!!.latitude) < 0.00001)
                    check(kotlin.math.abs(actual.target!!.longitude - prior.target!!.longitude) < 0.00001)
                    check(kotlin.math.abs(actual.zoom - prior.zoom) < 0.001)
                    check(JSONObject(checkNotNull(map.style).json).getString("name").contains(theme))
                }
                File(output, "$theme-style.json").writeText(onMap { map, _ -> checkNotNull(map.style).json })
                for ((name, lat, lon) in capturePoses) {
                    for ((scale, zoom) in (if (stage == "offline") listOf("city" to 12.0, "street" to 16.0) else listOf("country" to 5.5, "regional" to 9.0, "city" to 12.0, "street" to 16.0))) {
                        onMap { map, _ -> map.cameraPosition = CameraPosition.Builder().target(LatLng(lat, lon)).zoom(zoom).build() }
                        Thread.sleep(1800)
                        val record = onMap { map, view ->
                            val style = checkNotNull(map.style)
                            val json = JSONObject(style.json)
                            val layers = json.getJSONArray("layers")
                            val ids = (0 until layers.length()).map { layers.getJSONObject(it) }
                                .filter { it.optString("source-layer") == "place" }.map { it.getString("id") }
                            val labels = map.queryRenderedFeatures(RectF(0f, 0f, view.width.toFloat(), view.height.toFloat()), *ids.toTypedArray())
                            if (stage == "after" || stage == "offline") {
                                check(style.getLayer("xenn-l-land") == null) { "Opaque custom land fill returned" }
                                check(style.getLayer("xenn-l-bathy-raster") == null) { "Unavailable raster returned" }
                            }
                            val roadIds = (0 until layers.length()).map { layers.getJSONObject(it) }
                                .filter { it.optString("source-layer").startsWith("transportation") }.map { it.getString("id") }
                            val roads = map.queryRenderedFeatures(RectF(0f, 0f, view.width.toFloat(), view.height.toFloat()), *roadIds.toTypedArray())
                            JSONObject().put("roadFeatures", roads.size).put("theme", theme).put("location", name).put("scale", scale)
                                .put("latitude", map.cameraPosition.target!!.latitude).put("longitude", map.cameraPosition.target!!.longitude)
                                .put("zoom", map.cameraPosition.zoom).put("labels", JSONArray(labels.map { JSONObject(it.properties().toString()) }))
                                .put("styleName", json.optString("name"))
                                .put("cityColor", (style.getLayer("label_city") as? SymbolLayer)?.textColor?.value)
                        }
                        val filename = "$theme-$name-$scale.png"
                        uiAutomation.takeScreenshot().let { bitmap ->
                            checkNotNull(bitmap) { "Screenshot unavailable" }
                            File(output, filename).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            bitmap.recycle()
                        }
                        results.put(record)
                        File(output, "results.json").writeText(results.toString(2))
                        runner.sendStatus(0, Bundle().apply { putString("stream", "$stage: $filename; labels=${record.getJSONArray("labels").length()}\n") })
                    }
                }
            }
            if (stage == "after" || stage == "lifecycle") {
                val sourcesBefore = sourceSnapshot()
                val before = onMap { map, _ -> map.cameraPosition }
                val appVm = AtomicReference<AppViewModel>()
                runOnMainSync { appVm.set(ViewModelProvider(activity as ComponentActivity)[AppViewModel::class.java]) }
                for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                    val originalView = mapView()
                    runOnMainSync { appVm.get().setThemeMode(mode) }
                    Thread.sleep(1500)
                    awaitStyle()
                    check(mapView() === originalView) { "Theme recreated the active map view" }
                    onMap { map, _ ->
                        check(kotlin.math.abs(map.cameraPosition.target!!.latitude - before.target!!.latitude) < 0.00001)
                        check(kotlin.math.abs(map.cameraPosition.target!!.longitude - before.target!!.longitude) < 0.00001)
                        check(kotlin.math.abs(map.cameraPosition.zoom - before.zoom) < 0.001)
                        check(map.style!!.getLayer("xenn-l-bathy-raster") == null)
                    }
                }
                check(sourceSnapshot() == sourcesBefore) { "Markers/GPS/navigation/track changed on theme reload" }
                if (stage == "lifecycle") {
                    check(sourcesBefore.getValue("xenn-nav").contains("LineString")) { "No active guidance line" }
                    check(sourcesBefore.getValue("xenn-location").contains("Point")) { "No GPS fix" }
                    check(sourcesBefore.getValue("xenn-places").contains("Point")) { "No saved markers" }
                    click("End")
                    Thread.sleep(500)
                }
                File(output, "live-theme-check.txt").writeText("Live Light/Dark reload kept the same MapView, camera and all marker/GPS/navigation/track sources; no bathymetry returned.")
            }
            onMap { map, _ -> map.cameraPosition = originalCamera }
            File(output, "style.json").writeText(onMap { map, _ -> checkNotNull(map.style).json })
            runner.finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "Captured ${results.length()} matching camera/theme views in ${output.absolutePath}\n") })
        } catch (error: Throwable) {
            File(output, "failure.txt").writeText(error.stackTraceToString())
            runner.finish(Activity.RESULT_CANCELED, Bundle().apply { putString("stream", error.stackTraceToString()) })
        }
    }

    private fun sourceSnapshot(): Map<String, String> = onMap { map, _ ->
        listOf("xenn-places", "xenn-location", "xenn-nav", "xenn-track").associateWith { id ->
            val source = map.style!!.getSource(id) as GeoJsonSource
            source.querySourceFeatures(null).map { it.toJson() }.distinct().sorted().joinToString("\n")
        }
    }

    private fun mapView(): MapView? {
        var found: MapView? = null
        fun visit(view: View) {
            if (view is MapView) found = view
            if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        runOnMainSync { visit(activity.window.decorView) }
        return found
    }

    private fun <T> onMap(block: (MapLibreMap, MapView) -> T): T {
        var view: MapView? = null
        repeat(100) { if (view == null) { view = mapView(); if (view == null) Thread.sleep(100) } }
        val mapView = checkNotNull(view) { "Map view not visible" }
        val map = AtomicReference<MapLibreMap>()
        runOnMainSync { mapView.getMapAsync { map.set(it) } }
        repeat(100) { if (map.get() == null) Thread.sleep(100) }
        var result: T? = null
        runOnMainSync { result = block(checkNotNull(map.get()), mapView) }
        @Suppress("UNCHECKED_CAST") return result as T
    }

    private fun awaitStyle() {
        repeat(150) {
            if (onMap { map, _ -> map.style?.isFullyLoaded == true }) return
            Thread.sleep(200)
        }
        error("Base style did not load")
    }

    private fun click(label: String) {
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (node.text?.toString() == label || node.contentDescription?.toString() == label) return node
            for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
            return null
        }
        repeat(100) {
            var node = find(uiAutomation.rootInActiveWindow)
            while (node != null) {
                if (node.isEnabled && node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    Thread.sleep(500)
                    return
                }
                node = node.parent
            }
            Thread.sleep(100)
        }
        error("Cannot click $label")
    }
}
