package com.xennmap.map

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import android.os.Bundle
import android.view.View
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import com.xennmap.presentation.common.FeatureAvailability
import com.xennmap.domain.model.MapLayers
import com.xennmap.presentation.map.ParDepthCoverage
import com.xennmap.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import androidx.lifecycle.findViewTreeLifecycleOwner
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
            if (stage == "pinch-isolated") {
                runOnMainSync {
                    val standalone=MapView(activity)
                    standalone.onCreate(null);standalone.onStart();standalone.onResume()
                    standalone.getMapAsync { it.setStyle(org.maplibre.android.maps.Style.Builder().fromJson("""{"version":8,"sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"#d5e5f5"}}]}""")) }
                    (activity as ComponentActivity).setContent { androidx.compose.ui.viewinterop.AndroidView(factory={standalone}) }
                }
                awaitStyle(); refinementChecks(); return
            }
            if (mapView() == null) click("OPEN MAP")
            awaitStyle()
            val originalCamera = onMap { map, _ -> map.cameraPosition }
            if (stage == "basemap-live" || stage == "basemap-cold") { basemapLiveRecovery(); return }
            if (stage == "refine") { refinementChecks(); return }
            if (stage == "overview") { overviewChecks(); return }
            if (stage == "attribution") {
                val original = onMap { map, _ -> map.cameraPosition }
                for (theme in listOf("Light", "Dark")) {
                    click("Settings"); click(theme); click("Map"); awaitStyle()
                    click("Attribution icon. Activate to show attribution dialog.")
                    check(windowText().contains("OpenStreetMap contributors") && windowText().contains("ODbL 1.0"))
                    runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); Thread.sleep(400)
                    onMap { map, _ -> check(map.cameraPosition == original) }
                }
                click("Settings"); click("System"); click("Map"); awaitStyle()
                runner.finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "Native attribution links and actual dialog passed in both themes\n") })
                return
            }
            if (stage == "measure-gestures") { measurementChecks(); return }
            if (stage == "labels") { labelChecks(); return }
            if (stage.startsWith("numeric-map")) { numericMapChecks(); return }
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
                check(!effective.bathymetryEnabled && effective.depthLabelsEnabled && !effective.savedPlacesVisible)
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
                click("Settings"); click(theme); click("Map")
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

    private fun overviewChecks() {
        val minimum = com.xennmap.presentation.map.MapEngine.MIN_BUNDLED_ZOOM
        val rootVm = AtomicReference<AppViewModel>()
        runOnMainSync { rootVm.set(ViewModelProvider(activity as ComponentActivity)[AppViewModel::class.java]) }
        val field = AppViewModel::class.java.getDeclaredField("preferencesRepository").apply { isAccessible = true }
        val preferences = field.get(rootVm.get()) as com.xennmap.domain.repository.PreferencesRepository
        val original = preferences.settingsState.value
        val camera = onMap { map, _ -> map.cameraPosition }
        fun emit(message: String) { runner.sendStatus(0, Bundle().apply { putString("stream", "$message\n") }) }
        fun vm() = onMap { _, view -> ViewModelProvider(
            checkNotNull(view.findViewTreeLifecycleOwner()) as androidx.lifecycle.ViewModelStoreOwner
        )[com.xennmap.presentation.map.MapViewModel::class.java] }
        fun atFloor() = onMap { map, _ ->
            check(kotlin.math.abs(map.minZoomLevel - minimum) < .00001)
            check(kotlin.math.abs(map.cameraPosition.zoom - minimum) < .001) { "Zoom ${map.cameraPosition.zoom} is not at $minimum" }
        }
        fun pose(zoom: Double) {
            onMap { map, _ -> map.cancelTransitions(); map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(10.2957467391, 120.3703708509)).zoom(zoom).build() }
            Thread.sleep(800); awaitStyle()
        }
        fun pinch(expand: Boolean): Pair<Double, Double> {
            val dimensions = onMap { _, view ->
                val offset = IntArray(2); view.getLocationOnScreen(offset)
                floatArrayOf(offset[0] + view.width * .43f, offset[1] + view.height * .42f, view.width.toFloat())
            }
            val before = onMap { map, _ -> map.cameraPosition.zoom }
            val down = android.os.SystemClock.uptimeMillis()
            val small = dimensions[2] * .065f; val large = dimensions[2] * .30f
            fun event(action: Int, half: Float, one: Boolean = false) {
                val props = Array(if (one) 1 else 2) { id -> android.view.MotionEvent.PointerProperties().apply {
                    this.id = id; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER
                } }
                val coords = Array(props.size) { id -> android.view.MotionEvent.PointerCoords().apply {
                    x = dimensions[0] + if (id == 0) -half else half
                    y = dimensions[1]; pressure = 1f; size = 1f
                } }
                val motion = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action,
                    props.size, props, coords, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
                check(uiAutomation.injectInputEvent(motion, false)); motion.recycle()
            }
            val start = if (expand) small else large; val end = if (expand) large else small
            event(0, start, true); Thread.sleep(60); event(5 or (1 shl 8), start)
            repeat(12) { index -> Thread.sleep(8); event(2, start + (end - start) * (index + 1) / 12) }
            event(6 or (1 shl 8), end); event(1, end, true); Thread.sleep(1200)
            val after = onMap { map, _ -> map.cameraPosition.zoom }
            emit("$stage ${if (expand) "spread" else "pinch"}: $before -> $after")
            return before to after
        }
        try {
            if (windowText().contains("Collapse location card")) click("Collapse location card")
            pose(1.0); atFloor() // Direct native camera operations cannot bypass the preference.
            val mapVm = vm()
            runOnMainSync { mapVm.commandBus.send(com.xennmap.presentation.common.MapCommand.FlyTo(10.2957467391, 120.3703708509, 1.0)) }
            Thread.sleep(1500); atFloor()
            for (measuring in listOf(false, true)) {
                if (measuring) { click("Measure distance"); runOnMainSync {
                    mapVm.placeMeasurement(com.xennmap.presentation.map.MeasurePoint(11.0, 120.0))
                    mapVm.placeMeasurement(com.xennmap.presentation.map.MeasurePoint(14.0, 123.0))
                }; Thread.sleep(500) }
                pose(minimum)
                if (measuring) repeat(2) { index ->
                    val before = mapVm.measurement.value
                    val selected = checkNotNull(if (index == 0) before.a else before.b)
                    val point = onMap { map, view ->
                        val offset = IntArray(2); view.getLocationOnScreen(offset)
                        map.projection.toScreenLocation(LatLng(selected.latitude, selected.longitude)).apply {
                            x += offset[0]; y += offset[1]
                        }
                    }
                    val time = android.os.SystemClock.uptimeMillis()
                    fun dragMarker(action: Int, fraction: Float) {
                        val event = android.view.MotionEvent.obtain(time, android.os.SystemClock.uptimeMillis(), action,
                            point.x - 80 * fraction, point.y - 50 * fraction, 0)
                        runner.sendPointerSync(event); event.recycle()
                    }
                    dragMarker(0, 0f); repeat(10) { Thread.sleep(20); dragMarker(2, (it + 1) / 10f) }; dragMarker(1, 1f)
                    Thread.sleep(500)
                    val after = mapVm.measurement.value
                    check(if (index == 0) after.a != before.a && after.b == before.b else after.b != before.b && after.a == before.a)
                    check(!windowText().contains("Selected Location"))
                    emit("$stage marker ${if (index == 0) "A" else "B"}: only selected endpoint moved")
                }
                val endpoints = vm().measurement.value
                val inward = pinch(true); check(inward.second > inward.first + .3) { "Zoom-in gesture was ignored" }
                repeat(2) { pinch(false) }; atFloor()
                check(vm().measurement.value == endpoints) { "Pinch changed measurement endpoints" }
                val prior = onMap { map, _ -> map.cameraPosition.target }
                val point = onMap { _, view -> val offset = IntArray(2); view.getLocationOnScreen(offset)
                    PointF(offset[0] + view.width * .25f, offset[1] + view.height * .42f) }
                val time = android.os.SystemClock.uptimeMillis()
                fun drag(action: Int, dx: Float) { val event = android.view.MotionEvent.obtain(time,
                    android.os.SystemClock.uptimeMillis(), action, point.x + dx, point.y, 0)
                    runner.sendPointerSync(event); event.recycle() }
                drag(0, 0f); repeat(8) { Thread.sleep(20); drag(2, (it + 1) * 8f) }; drag(1, 64f); Thread.sleep(800)
                check(onMap { map, _ -> map.cameraPosition.target } != prior)
                check(vm().measurement.value == endpoints)
                emit("$stage measuring=$measuring: floor, zoom-in, pan and endpoint invariance passed")
                if (measuring) click("Close")
            }
            pose(minimum)
            val sources = sourceSnapshot()
            for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                kotlinx.coroutines.runBlocking { preferences.setThemeMode(theme) }; Thread.sleep(1500); awaitStyle(); atFloor()
                check(sourceSnapshot() == sources)
                onMap { map, _ -> check(map.style!!.getLayer("coverage-land") != null)
                    check(map.style!!.getLayer("xenn-l-bathy-raster") == null) }
                uiAutomation.takeScreenshot()?.let { bitmap -> File(output, "$theme-overview.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle() }
            }
            Thread.sleep(1500) // Let earlier camera-save jobs settle before the legacy fixture.
            kotlinx.coroutines.runBlocking { preferences.saveCamera(10.2957467391, 120.3703708509, 1.0) }
            runOnMainSync { activity.finish() }; Thread.sleep(600)
            activity = runner.startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Thread.sleep(1500); if (mapView() == null) click("OPEN MAP"); awaitStyle(); atFloor()
            emit("$stage stored legacy zoom=1.0 restored at $minimum in a new Activity/MapEngine")
        } finally {
            val currentVm = vm()
            runOnMainSync { currentVm.closeMeasurement() }
            kotlinx.coroutines.runBlocking { preferences.setThemeMode(original.themeMode) }
            onMap { map, _ -> map.cameraPosition = camera }; Thread.sleep(1500)
            kotlinx.coroutines.runBlocking { preferences.saveCamera(original.lastCameraLat, original.lastCameraLng, original.lastCameraZoom) }
        }
        runner.finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "Overview minimum, actual pinch/pan, theme and legacy-camera checks passed\n") })
    }

    private fun refinementChecks() {
        // SDK 11.5.1 rejects span speeds below 0.6 dp/ms. The old 18px/30ms
        // injection is below that at 420dpi; use real, faster multi-touch input.
        val original=onMap { map,_ -> map.cameraPosition }
        var phase="normal"
        fun capture(name:String) { uiAutomation.takeScreenshot()?.let { bitmap ->
            File(output,"$phase-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
        } }
        fun emit(message:String) { runner.sendStatus(0,Bundle().apply { putString("stream",message+"\n") }) }
        fun pose() { onMap { map,_ -> map.cancelTransitions();map.cameraPosition=CameraPosition.Builder().target(LatLng(11.19,123.86)).zoom(10.0).build() };Thread.sleep(700) }
        fun pinch(expand:Boolean,slow:Boolean=false):Pair<Double,Double> {
            val before=onMap { map,_ ->
                check(map.uiSettings.isZoomGesturesEnabled)
                check(map.minZoomLevel<10 && map.maxZoomLevel>12)
                map.cameraPosition.zoom
            }
            if(!slow) capture(if(expand) "spread-before" else "pinch-before")
            val down=android.os.SystemClock.uptimeMillis()
            fun event(action:Int,half:Float,one:Boolean=false) {
                val props=(0 until if(one) 1 else 2).map { pointerId -> android.view.MotionEvent.PointerProperties().apply { id=pointerId;toolType=android.view.MotionEvent.TOOL_TYPE_FINGER } }.toTypedArray()
                val coords=props.indices.map { index -> android.view.MotionEvent.PointerCoords().apply { x=500f+(if(index==0) -half else half);y=1050f;pressure=1f;size=1f } }.toTypedArray()
                check(coords.all { it.x in 100f..900f && it.y in 600f..1200f })
                val e=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,props.size,props,coords,0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                check(uiAutomation.injectInputEvent(e,false));e.recycle()
            }
            val start=if(expand) 80f else 320f
            event(0,start,true);Thread.sleep(60);event(5 or (1 shl 8),start)
            val steps=if(slow) 20 else 12
            repeat(steps) { i -> Thread.sleep(if(slow) 30 else 8);event(2,start+(if(expand) 1 else -1)*(i+1)*(if(slow) 9 else 20)) }
            val end=start+(if(expand) 1 else -1)*steps*(if(slow) 9 else 20)
            event(6 or (1 shl 8),end);event(1,end,true);Thread.sleep(1800)
            val after=onMap { map,_ -> map.cameraPosition.zoom }
            if(!slow) capture(if(expand) "spread-after" else "pinch-after")
            emit("$stage $phase ${if(expand) "spread/zoom-in" else "pinch/zoom-out"} slow=$slow zoom=$before -> $after")
            return before to after
        }
        pose()
        val slow=pinch(true,true)
        check(kotlin.math.abs(slow.second-slow.first)<.05) { "Expected prior subthreshold gesture to be ignored" }
        pose()
        val spread=pinch(true);check(spread.second>spread.first+.3)
        val close=pinch(false);check(close.second<close.first-.3)
        if(stage!="pinch-isolated") {
            check(!windowText().contains("Selected Location"))
            // A background one-finger drag must pan normally.
            val priorCamera=onMap { map,_ -> map.cameraPosition.target }
            val down=android.os.SystemClock.uptimeMillis()
            fun dragEvent(action:Int,x:Float,y:Float) { val e=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,x,y,0);runner.sendPointerSync(e);e.recycle() }
            dragEvent(0,350f,1000f)
            repeat(10) { i -> Thread.sleep(20);dragEvent(2,350f+(i+1)*8,1000f-(i+1)*10) }
            dragEvent(1,430f,900f);Thread.sleep(1000)
            check(onMap { map,_ -> map.cameraPosition.target }!=priorCamera)
            emit("Normal Map one-finger pan passed")
            pose();click("Measure distance");Thread.sleep(500);phase="measurement"
            fun endpoints()=onMap { map,_ -> (map.style!!.getSource("xenn-measure-points") as GeoJsonSource).querySourceFeatures(null).distinctBy { it.getStringProperty("name") }.sortedBy { it.getStringProperty("name") }.map { it.geometry()!!.toJson() } }
            fun tap(x:Float,y:Float) { val time=android.os.SystemClock.uptimeMillis();runner.sendPointerSync(android.view.MotionEvent.obtain(time,time,0,x,y,0));runner.sendPointerSync(android.view.MotionEvent.obtain(time,android.os.SystemClock.uptimeMillis(),1,x,y,0));Thread.sleep(500) }
            tap(260f,550f);tap(580f,800f)
            val savedEndpoints=endpoints();check(savedEndpoints.size==2)
            fun measurementState()=onMap { _,view ->
                val owner=checkNotNull(view.findViewTreeLifecycleOwner()) as androidx.lifecycle.ViewModelStoreOwner
                ViewModelProvider(owner)[com.xennmap.presentation.map.MapViewModel::class.java].measurement.value.also { check(it.active && it.a!=null && it.b!=null) }
            }
            val originalMeasurement=measurementState()

            val spreadMeasure=pinch(true);check(spreadMeasure.second>spreadMeasure.first+.3)
            val closeMeasure=pinch(false);check(closeMeasure.second<closeMeasure.first-.3)
            check(measurementState()==originalMeasurement) { "Pinching changed the measurement model" }
            emit("Exact A/B model coordinates unchanged through pinch; native source coordinates $savedEndpoints -> ${endpoints()}")
            check(!windowText().contains("GPS position ·") && !windowText().contains("Zoom in"))
            click("Close");click("Map layers");check(windowText().contains("Depth labels"));runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);Thread.sleep(700)
            check(windowText().contains("CURRENT LOCATION")) { windowText() }
        }
        if(stage!="pinch-isolated") { onMap { map,_ -> map.cameraPosition=original };Thread.sleep(500) }
        runner.finish(Activity.RESULT_OK,Bundle().apply { putString("stream","Slow injection rejected; real two-finger spread/pinch passed $stage\n") })
    }

    private fun measurementChecks() {
        onMap { map,_ ->map.cameraPosition=CameraPosition.Builder().target(LatLng(11.19,123.86)).zoom(10.0).build() }
        click("Measure distance");Thread.sleep(500)
        fun points()=onMap { map,_ ->(map.style!!.getSource("xenn-measure-points") as GeoJsonSource).querySourceFeatures(null).distinctBy { it.getStringProperty("name") }.sortedBy { it.getStringProperty("name") } }
        fun event(x:Float,y:Float,action:Int) { val now=android.os.SystemClock.uptimeMillis();runner.sendPointerSync(android.view.MotionEvent.obtain(now,now,action,x,y,0)) }
        fun screen(f:org.maplibre.geojson.Feature): android.graphics.PointF = onMap { map,view ->
            val p=f.geometry() as org.maplibre.geojson.Point;val offset=IntArray(2);view.getLocationOnScreen(offset)
            map.projection.toScreenLocation(LatLng(p.latitude(),p.longitude())).apply{x+=offset[0];y+=offset[1]}
        }
        fun tap(x:Float,y:Float) {event(x,y,0);event(x,y,1);Thread.sleep(500)}
        fun drag(x:Float,y:Float,dx:Float,dy:Float) {event(x,y,0);repeat(10){i->Thread.sleep(30);event(x+dx*(i+1)/10,y+dy*(i+1)/10,2)};event(x+dx,y+dy,1);Thread.sleep(600)}
        tap(260f,550f);tap(580f,850f)
        val placedModel = onMap { _, v -> ViewModelProvider(checkNotNull(v.findViewTreeLifecycleOwner()) as androidx.lifecycle.ViewModelStoreOwner)[com.xennmap.presentation.map.MapViewModel::class.java].measurement.value }
        runner.sendStatus(0,Bundle().apply { putString("stream","Measurement placement: model=$placedModel; loaded source points=${points().size}\n") })
        uiAutomation.takeScreenshot()?.let { bitmap -> File(output,"placed-markers.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle() }
        check(placedModel.a != null && placedModel.b != null)
        check(points().size==2) { "Placed endpoints are not renderable in the source" }
        val before=points().map{it.geometry()!!.toJson()}
        for(index in 0..1) {val prior=points().map{it.geometry()!!.toJson()};val p=screen(points()[index]);drag(p.x,p.y,100f,60f);check(points()[index].geometry()!!.toJson()!=prior[index]);check(points()[1-index].geometry()!!.toJson()==prior[1-index])}
        check(!windowText().contains("Selected Location"))
        val endpoints=points().map{it.geometry()!!.toJson()};val camera=onMap{map,_->map.cameraPosition}
        drag(130f,700f,70f,-100f);check(points().map{it.geometry()!!.toJson()}==endpoints)
        check(onMap{map,_->map.cameraPosition.target}!=camera.target)
        fun editable(node:AccessibilityNodeInfo?):AccessibilityNodeInfo? {if(node==null)return null;if(node.isEditable)return node;for(i in 0 until node.childCount) editable(node.getChild(i))?.let{return it};return null}
        check(editable(uiAutomation.rootInActiveWindow)!!.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply{putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"5")}))
        Thread.sleep(1500)
        uiAutomation.takeScreenshot()?.let{b->File(output,"speed.png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)};b.recycle()}
        check(!windowText().contains("Enter a valid speed")) { windowText() }
        click("Swap A/B");check(points().map{it.geometry()!!.toJson()}==endpoints.reversed())
        val vm=AtomicReference<AppViewModel>();runOnMainSync{vm.set(ViewModelProvider(activity as ComponentActivity)[AppViewModel::class.java])}
        val original=vm.get().settings.value.themeMode
        try {for(theme in listOf(ThemeMode.LIGHT,ThemeMode.DARK)) {
            runOnMainSync{vm.get().setThemeMode(theme)};Thread.sleep(1500);awaitStyle()
            check(points().map{it.geometry()!!.toJson()}==endpoints.reversed())
            uiAutomation.takeScreenshot()?.let{b->File(output,"$theme-measure.png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)};b.recycle()}
        }} finally{runOnMainSync{vm.get().setThemeMode(original)}}
        click("Edit A — Start");check(windowText().contains("Latitude (degrees)"))
        fun fields(node:AccessibilityNodeInfo?):List<AccessibilityNodeInfo> {
            if(node==null)return emptyList()
            if(node.isEditable)return listOf(node)
            return (0 until node.childCount).flatMap{fields(node.getChild(it))}
        }
        if(android.os.Build.VERSION.SDK_INT>=33) uiAutomation.clearCache()
        val inputs=fields(uiAutomation.rootInActiveWindow)
        check(inputs.size==2)
        inputs.zip(listOf("11.2","123.9")).forEach{(node,text)->check(node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply{putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text)}))}
        Thread.sleep(500);click("Apply");Thread.sleep(500)
        val edited=points()[0].geometry() as org.maplibre.geojson.Point
        check(kotlin.math.abs(edited.latitude()-11.2)<.0001 && kotlin.math.abs(edited.longitude()-123.9)<.0001)
        click("Edit B — End");click("Cancel")
        click("Reset");check(points().isEmpty());check(windowText().contains("Enter a valid speed"))
        tap(260f,550f);tap(580f,850f);click("Close");check(points().isEmpty())
        runner.finish(Activity.RESULT_OK,Bundle().apply{putString("stream","Measurement placement/both drags/panning/speed/swap/theme/editor/reset/close passed\n")})
    }

    private fun labelChecks() {
        val appVm=AtomicReference<AppViewModel>()
        runOnMainSync { appVm.set(ViewModelProvider(activity as ComponentActivity)[AppViewModel::class.java]) }
        val field=AppViewModel::class.java.getDeclaredField("preferencesRepository").apply { isAccessible=true }
        val prefs=field.get(appVm.get()) as com.xennmap.domain.repository.PreferencesRepository
        val original=prefs.settingsState.value
        val reader=com.xennmap.data.maps.bathymetry.source.BathymetryBinaryGridReader(targetContext)
        fun features()=onMap { map,_ ->
            (map.style!!.getSource("xenn-depth-labels") as GeoJsonSource).querySourceFeatures(null).distinctBy { it.id() }
        }
        try {
            kotlinx.coroutines.runBlocking { prefs.setDepthLabels(true) }
            for(theme in listOf(ThemeMode.LIGHT,ThemeMode.DARK)) {
                runOnMainSync { appVm.get().setThemeMode(theme) }; Thread.sleep(1600); awaitStyle()
                for((name,lat,lon) in listOf(Triple("bantayan",11.19,123.86),Triple("outside-par",2.0,123.0),Triple("outside-grid",23.0,130.0),Triple("northwest",20.0,116.5))) {
                    for(zoom in listOf(6.0,9.0,12.0,15.0)) {
                        val targetLat=if(name=="outside-par" && zoom>=12) 4.5 else lat
                        onMap { map,_ ->map.cameraPosition=CameraPosition.Builder().target(LatLng(targetLat,lon)).zoom(zoom).build() }
                        Thread.sleep(2200)
                        val samples=features()
                        if(name!="bantayan" || zoom<9) check(samples.isEmpty()) { "$name $zoom had ${samples.size}" }
                        else check(samples.isNotEmpty()) { "No labels at $zoom" }
                        for(f in samples) {
                            val p=f.geometry() as org.maplibre.geojson.Point
                            check(ParDepthCoverage.contains(p.latitude(),p.longitude()))
                            val r=kotlinx.coroutines.runBlocking { reader.depthAt(p.latitude(),p.longitude()) }
                            check(r is com.xennmap.data.maps.bathymetry.model.DepthResult.Success && r.meters==f.getNumberProperty("elevation").toDouble())
                        }
                        onMap { map,_ ->check(map.style!!.getLayer("xenn-l-bathy-raster")==null) }
                        if(name=="bantayan") uiAutomation.takeScreenshot()?.let { bitmap ->
                            File(output,"$theme-$name-$zoom.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
                        }
                        runner.sendStatus(0,Bundle().apply { putString("stream","$theme $name z$zoom features=${samples.size} source cells verified\n") })
                    }
                }
            }
            onMap { map,_ ->map.cameraPosition=CameraPosition.Builder().target(LatLng(11.19,123.86)).zoom(12.0).build() };Thread.sleep(2200)
            for(unit in com.xennmap.domain.model.DepthUnit.entries) {
                kotlinx.coroutines.runBlocking { prefs.setDepthUnit(unit) };Thread.sleep(700)
                check(features().all { f -> f.getStringProperty("label")==com.xennmap.utils.FormatUtils.depth(-f.getNumberProperty("elevation").toDouble(),unit) })
            }
            repeat(12) { i -> onMap { map,_ ->map.cameraPosition=CameraPosition.Builder().target(LatLng(11.0+i*.02,123.7)).zoom(10.0+i%5).build() };Thread.sleep(40) }
            kotlinx.coroutines.runBlocking { prefs.setDepthLabels(false) };Thread.sleep(700);check(features().isEmpty())
        } finally { kotlinx.coroutines.runBlocking { prefs.setLayers(original.layers);prefs.setDepthUnit(original.depthUnit);prefs.setThemeMode(original.themeMode) } }
        runner.finish(Activity.RESULT_OK,Bundle().apply { putString("stream","Label coverage/themes/units/pan/toggle checks passed\n") })
    }

    private fun numericMapChecks() {
        val appVm = AtomicReference<AppViewModel>()
        runOnMainSync { appVm.set(ViewModelProvider(activity as ComponentActivity)[AppViewModel::class.java]) }
        // Exercise genuine legacy ON preferences, restoring the original values in finally.
        val field = AppViewModel::class.java.getDeclaredField("preferencesRepository").apply { isAccessible = true }
        val preferences = field.get(appVm.get()) as com.xennmap.domain.repository.PreferencesRepository
        val original = preferences.settingsState.value
        if (stage == "numeric-map-legacy") {
            check(original.layers.bathymetryEnabled && original.layers.depthLabelsEnabled) { "Legacy ON preferences were not loaded from disk" }
        }
        try {
            // Coordinate probes must reach Selected Location rather than a saved
            // marker at the same point. Restore the user's visibility afterward.
            kotlinx.coroutines.runBlocking { preferences.setLayers(MapLayers(true, true, false)) }
            for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val camera = onMap { map, _ -> map.cameraPosition }
                val view = mapView()
                runOnMainSync { appVm.get().setThemeMode(theme) }
                Thread.sleep(1800); awaitStyle()
                check(mapView() === view) { "Theme recreated the MapView" }
                onMap { map, _ ->
                    check(kotlin.math.abs(map.cameraPosition.target!!.latitude - camera.target!!.latitude) < .00001)
                    check(kotlin.math.abs(map.cameraPosition.target!!.longitude - camera.target!!.longitude) < .00001)
                    check(kotlin.math.abs(map.cameraPosition.zoom - camera.zoom) < .001)
                    // Light's low-zoom Natural Earth base raster is unrelated to GEBCO.
                    check(map.style!!.layers.filterIsInstance<org.maplibre.android.style.layers.RasterLayer>()
                        .all { it.id == "natural_earth" }) { "Unexpected overlay raster" }
                    File(output, "${theme.name}-style.json").writeText(map.style!!.json)
                }
                for ((lat, lon, label) in listOf(
                    Triple(11.189583333333333,123.86041666666667,"107 m"), Triple(12.502083333333333,121.50208333333333,"57 m"),
                    Triple(11.502083333333333,123.50208333333333,"32 m"), Triple(21.197916666666668,120.20208333333333,"2620 m"),
                    Triple(10.314583333333333,123.88541666666667,"Land / zero elevation"), Triple(0.0,0.0,"Outside chart coverage")
                )) {
                    onMap { map, _ ->
                        map.cameraPosition = CameraPosition.Builder().target(LatLng(lat,lon)).zoom(10.0).build()
                        check(map.style!!.getLayer("xenn-l-bathy-raster") == null)
                        check(map.style!!.getLayer("xenn-l-land") == null)
                    }
                    Thread.sleep(700)
                    val location = onMap { map, view ->
                        check(map.style!!.getLayer("xenn-l-places")!!.visibility.value == "none") {
                            "Saved-place coordinate probe layer is still visible"
                        }
                        val point = map.projection.toScreenLocation(LatLng(lat,lon))
                        val offset = IntArray(2); view.getLocationOnScreen(offset)
                        point.apply { x += offset[0]; y += offset[1] }
                    }
                    val now = android.os.SystemClock.uptimeMillis()
                    runner.sendPointerSync(android.view.MotionEvent.obtain(now,now,android.view.MotionEvent.ACTION_DOWN,location.x,location.y,0))
                    runner.sendPointerSync(android.view.MotionEvent.obtain(now,now+80,android.view.MotionEvent.ACTION_UP,location.x,location.y,0))
                    Thread.sleep(1300)
                    val text = windowText()
                    check(text.contains("GEBCO chart data") && text.contains(label)) { "Expected $label at $lat,$lon: $text" }
                    check(!text.contains("Offline Maps") && !text.contains("Download Maps"))
                    uiAutomation.takeScreenshot().let { bitmap ->
                        checkNotNull(bitmap)
                        File(output,"${theme.name}-$lat-$lon.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
                        bitmap.recycle()
                    }
                    runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); Thread.sleep(400)
                    runner.sendStatus(0,Bundle().apply { putString("stream","${theme.name}: selected $lat,$lon = $label; no raster\n") })
                }
            }
        } finally {
            kotlinx.coroutines.runBlocking { preferences.setLayers(original.layers); preferences.setThemeMode(original.themeMode) }
        }
        runner.finish(Activity.RESULT_OK,Bundle().apply { putString("stream","Numeric map: 12 real coordinate/theme UI checks passed; legacy ON values did not restore raster\n") })
    }

    private fun windowText(): String {
        if(android.os.Build.VERSION.SDK_INT>=33) uiAutomation.clearCache()
        return accessibilityText(uiAutomation.rootInActiveWindow)
    }

    private fun accessibilityText(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""
        return buildString {
            append(node.text ?: ""); append(' '); append(node.contentDescription ?: "")
            for (index in 0 until node.childCount) { append(' '); append(accessibilityText(node.getChild(index))) }
        }
    }

    private fun sourceSnapshot(): Map<String, String> = onMap { map, _ ->
        listOf("xenn-places", "xenn-location", "xenn-nav", "xenn-track").associateWith { id ->
            val source = map.style!!.getSource(id) as GeoJsonSource
            source.querySourceFeatures(null).map { it.toJson() }.distinct().sorted().joinToString("\n")
        }
    }

    private fun basemapLiveRecovery() {
        val provisioner = dagger.hilt.android.EntryPointAccessors.fromApplication(
            targetContext.applicationContext, com.xennmap.XennMapApplication.ProvisionerEntryPoint::class.java,
        ).basemapProvisioner()
        if (stage == "basemap-cold") {
            check(provisioner.status.value is com.xennmap.data.maps.basemap.BasemapStatus.Ready)
            val digest = provisioner.installedFile.inputStream().use { com.xennmap.data.maps.basemap.BundledBasemapAssets.digest(it) }
            check(digest == "f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11")
            val camera = onMap { map, _ -> map.cameraPosition }
            check(kotlin.math.abs(camera.target!!.latitude - 11.19) < 0.0001)
            check(kotlin.math.abs(camera.target!!.longitude - 123.86) < 0.0001)
            check(kotlin.math.abs(camera.zoom - 12.0) < 0.001)
            runner.finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "Cold recovery after blocked live replacement passed; source checksum and camera preserved\n") })
            return
        }
        onMap { map, _ -> map.cameraPosition = CameraPosition.Builder().target(LatLng(11.19, 123.86)).zoom(12.0).build() }
        Thread.sleep(2500)
        val originalView = mapView()
        val file = provisioner.installedFile
        fun descriptors(): Int = File("/proc/self/fd").listFiles()!!.count {
            try { android.system.Os.readlink(it.path) == file.canonicalPath } catch (_: Exception) { false }
        }
        check(descriptors() > 0) { "No native MBTiles reader opened; cannot prove live recovery" }
        val before = descriptors()
        java.io.RandomAccessFile(file, "rw").use {
            it.seek(file.length() - 1); val value = it.read(); it.seek(file.length() - 1); it.write(value xor 0xA5)
        }
        val copiesBefore = provisioner.copyCount
        check(!kotlinx.coroutines.runBlocking { provisioner.provision() }) { "Live replacement bypassed the native descriptor barrier" }
        val status = provisioner.status.value
        check(status is com.xennmap.data.maps.basemap.BasemapStatus.Failed && status.message.contains("Restart XennMap"))
        check(provisioner.copyCount == copiesBefore) { "Blocked replacement copied a database" }
        check(mapView() === originalView) { "A new native reader was constructed before recovery" }
        val digest = file.inputStream().use { com.xennmap.data.maps.basemap.BundledBasemapAssets.digest(it) }
        check(digest != "f00666d6bfaa0ff539109c2af34add0cf866d6d126443ae341d373cf56534c11")
        runner.finish(Activity.RESULT_OK, Bundle().apply {
            putString("stream", "Live native reader barrier passed; $before descriptors before release, replacement blocked without copying; cold recovery required\n")
        })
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
        var result: Result<T>? = null
        runOnMainSync { result = runCatching { block(checkNotNull(map.get()), mapView) } }
        return checkNotNull(result).getOrThrow()
    }

    private fun awaitStyle() {
        // Cold content validation of the 563 MB package took ~32 s on API 26.
        // Keep the integrity gate; allow enough time before asserting style load.
        repeat(450) {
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
            if(android.os.Build.VERSION.SDK_INT>=33) uiAutomation.clearCache()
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
