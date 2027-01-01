package com.xennmap.presentation.map

import android.content.Context
import android.graphics.PointF
import com.xennmap.data.maps.basemap.BasemapStatus
import com.xennmap.data.maps.basemap.BasemapReaderCoordinator
import com.xennmap.domain.model.AppSettings
import java.io.File
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import com.xennmap.domain.model.DepthUnit
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max

/** Camera snapshot used for the scale bar, compass and persistence. */
data class MapCamera(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val zoom: Double = 0.0,
    val bearing: Double = 0.0,
)

/**
 * Compose-facing wrapper around a MapLibre MapView.
 * Owns the lifecycle-dependent pieces and delegates rendering updates to [MapRenderer].
 */
class MapEngine(
    private val context: Context,
    private val onCameraChanged: (MapCamera) -> Unit,
    private val styleUrl: String,
    private val basemapStatus: StateFlow<BasemapStatus>,
    private val basemapFile: () -> File?,
    private val basemapReaders: BasemapReaderCoordinator = BasemapReaderCoordinator(),
    private val onNativeReaderReleased: () -> Unit = {},
) {
    companion object {
        /** Furthest zoom-out for the bundled Philippine overview; closer zoom remains available. */
        const val MIN_BUNDLED_ZOOM = 3.6257

        /** Camera lock: the map centre stays inside the PAGASA PAR box
         *  (5°N–25°N, 115°E–135°E), so dragging can't leave the Philippine area. */
        val PAR_CAMERA_BOUNDS: LatLngBounds = LatLngBounds.from(25.0, 135.0, 5.0, 115.0)
    }

    private val localBasemap = styleUrl == AppSettings.DEFAULT_STYLE_URL
    private fun constrainedZoom(zoom: Double): Double =
        if (localBasemap) zoom.coerceAtLeast(MIN_BUNDLED_ZOOM) else zoom

    val mapView: MapView = MapView(context)
    val renderer = MapRenderer(context)

    private var mapLibre: MapLibreMap? = null
    private var mapLibreReady = false
    private var currentDark: Boolean? = null
    private var pendingCamera: MapCamera? = null
    private var styleGeneration = 0
    private var styleReady = false
    private var destroyed = false

    private val labelScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val basemapScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gridReader = com.xennmap.data.maps.bathymetry.source.BathymetryBinaryGridReader(context)
    private val labelGenerator = DepthLabelSamples { lat,lon ->
        when(val result=gridReader.depthAt(lat,lon)) {
            is com.xennmap.data.maps.bathymetry.model.DepthResult.Success -> com.xennmap.domain.model.DepthResult.Success(result.meters,result.terrain,result.metadata)
            is com.xennmap.data.maps.bathymetry.model.DepthResult.Error -> com.xennmap.domain.model.DepthResult.Error("Grid read failed")
            else -> com.xennmap.domain.model.DepthResult.NoData()
        }
    }
    private var labelJob: Job? = null
    private var labelGeneration=0L
    private var labelTop=120*context.resources.displayMetrics.density
    fun setLabelTop(windowY: Float?) {
        val offset=IntArray(2);mapView.getLocationInWindow(offset)
        val next=windowY?.minus(offset[1]) ?: (120*context.resources.displayMetrics.density)
        if(next==labelTop) return
        labelTop=next
        refreshLabelObstacles()
    }
    private var labelBottom = Float.POSITIVE_INFINITY
    fun setLabelBottom(windowY: Float) {
        val offset=IntArray(2); mapView.getLocationInWindow(offset)
        val next=windowY-offset[1]
        if(next==labelBottom) return
        labelBottom=next; refreshLabelObstacles()
    }
    private var labelsEnabled=false
    private var labelUnit=DepthUnit.METERS
    private var currentSamples: List<DepthLabelSample> = emptyList()
    private var labelsCleared=false
    fun setDepthLabels(enabled: Boolean, unit: DepthUnit) {
        val changed=labelsEnabled!=enabled
        labelsEnabled=enabled; labelUnit=unit
        if(!enabled) { labelGeneration++; labelJob?.cancel(); currentSamples=emptyList() }
        refreshLabelObstacles()
        if(changed && enabled) refreshDepthLabels()
    }
    /** Marker-only refresh: bounded projection work, no feature queries or grid reads. */
    fun refreshLabelObstacles() {
        val map=mapLibre ?: return
        if(currentSamples.isEmpty()) {
            // Labels off/none: push the empty set once, not on every layout pass or GPS fix.
            if(!labelsCleared) { renderer.applyDepthLabels(emptyList(),labelUnit); labelsCleared=true }
            return
        }
        labelsCleared=false
        val obstacles=renderer.labelObstacles().map { map.projection.toScreenLocation(LatLng(it.first,it.second)) }
        val radius=48*context.resources.displayMetrics.density
        val visible=currentSamples.filter { sample ->
            val screen=map.projection.toScreenLocation(LatLng(sample.latitude,sample.longitude))
            screen.y > labelTop && screen.y < labelBottom &&
            !(screen.x > mapView.width-80*context.resources.displayMetrics.density && screen.y < mapView.height*.55) &&
            obstacles.none { kotlin.math.hypot((it.x-screen.x).toDouble(),(it.y-screen.y).toDouble())<radius }
        }
        renderer.applyDepthLabels(visible,labelUnit)
    }
    private fun refreshDepthLabels() {
        val map=mapLibre ?: return
        labelJob?.cancel(); val generation=++labelGeneration
        if(!labelsEnabled) return
        val bounds=map.projection.visibleRegion.latLngBounds
        val viewport=DepthLabelViewport(bounds.latitudeSouth,bounds.longitudeWest,bounds.latitudeNorth,bounds.longitudeEast,map.cameraPosition.zoom, mapView.width.toDouble()/context.resources.displayMetrics.density, mapView.height.toDouble()/context.resources.displayMetrics.density)
        labelJob=labelScope.launch {
            delay(200)
            val started=android.os.SystemClock.elapsedRealtime()
            val samples=withContext(Dispatchers.IO) { labelGenerator.generate(viewport) }
            ensureActive()
            if(generation!=labelGeneration || !labelsEnabled) return@launch
            currentSamples=samples
            refreshLabelObstacles()
            android.util.Log.d("XennMap/DepthLabels","candidates=${labelGenerator.lastCandidates} labels=${currentSamples.size} elapsedMs=${android.os.SystemClock.elapsedRealtime()-started}")
        }
    }

    private var measurement=Measurement()
    var onMeasurementPlace: ((MeasurePoint)->Unit)? = null
    var onMeasurementMove: ((Int,MeasurePoint)->Unit)? = null
    fun setMeasurement(value: Measurement) { measurement=value; renderer.applyMeasurement(value) }
    private var capturedMarker: Int? = null
    private var dragX=0f; private var dragY=0f; private var dragged=false
    private var multiTouchDrag=false
    private fun measureTouch(event: android.view.MotionEvent): Boolean {
        val map=mapLibre ?: return false
        if(event.actionMasked==android.view.MotionEvent.ACTION_DOWN && measurement.active) {
            val radius=24*context.resources.displayMetrics.density
            capturedMarker=listOf(1 to measurement.b,0 to measurement.a).firstOrNull { (_,p) ->
                p!=null && map.projection.toScreenLocation(LatLng(p.latitude,p.longitude)).let { kotlin.math.hypot((it.x-event.x).toDouble(),(it.y-event.y).toDouble())<=radius }
            }?.first
            dragX=event.x;dragY=event.y;dragged=false;multiTouchDrag=false
        }
        val index=capturedMarker ?: return false
        when(event.actionMasked) {
            android.view.MotionEvent.ACTION_MOVE -> if(measurement.active && event.pointerCount==1 && !multiTouchDrag) {
                if(kotlin.math.hypot((event.x-dragX).toDouble(),(event.y-dragY).toDouble())>android.view.ViewConfiguration.get(context).scaledTouchSlop) dragged=true
                if(dragged) { val p=map.projection.fromScreenLocation(PointF(event.x,event.y));onMeasurementMove?.invoke(index,MeasurePoint(p.latitude,((p.longitude+540)%360)-180)) }
            }
            android.view.MotionEvent.ACTION_UP -> {
                if(measurement.active && !dragged && measurement.b==null && measurement.a!=null) onMeasurementPlace?.invoke(measurement.a!!)
                capturedMarker=null
            }
            android.view.MotionEvent.ACTION_CANCEL -> capturedMarker=null
            android.view.MotionEvent.ACTION_POINTER_DOWN -> {dragged=true;multiTouchDrag=true}
        }
        return true
    }

    /** Set by the screen: resolves a tap at screen coordinates to a place id (or null). */
    var placeTapResolver: ((x: Float, y: Float) -> Long?)? = null

    var onPlaceTapped: ((placeId: Long) -> Unit)? = null
    var onMapTapped: ((latitude: Double, longitude: Double) -> Unit)? = null
    var onMapLongTapped: ((latitude: Double, longitude: Double) -> Unit)? = null

    init {
        if (localBasemap) {
            basemapReaders.register(this) { releaseLocalStyle() }
            basemapScope.launch {
                basemapStatus.collect { status ->
                    if (status is BasemapStatus.Ready) {
                        maybeLoadLocalStyle()
                    }
                }
            }
        }
        mapView.onCreate(null)
        mapView.setOnTouchListener { _,event -> measureTouch(event) }
        mapView.getMapAsync { map ->
            mapLibre = map
            mapLibreReady = true
            map.uiSettings.isLogoEnabled = false
            map.setLatLngBoundsForCameraTarget(PAR_CAMERA_BOUNDS)
            if (localBasemap) {
                map.setMinZoomPreference(MIN_BUNDLED_ZOOM)
                // MBTiles metadata has plain-text credits; the SDK menu only
                // parses HTML links, so supply the bundled map's credit menu.
                map.uiSettings.setAttributionDialogManager(OfflineMapAttribution(context, map))
            }
            // Jump straight to the saved camera before the style loads so the
            // map never shows a world-view flash on open.
            pendingCamera?.let { camera ->
                map.setCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(camera.latitude, camera.longitude))
                        .zoom(constrainedZoom(camera.zoom))
                        .bearing(camera.bearing)
                        .build()
                )
                pendingCamera = null
            }
            map.addOnCameraMoveStartedListener {
                labelGeneration++; labelJob?.cancel(); currentSamples=emptyList()
                renderer.applyDepthLabels(emptyList(),labelUnit)
            }
            map.addOnCameraIdleListener {
                refreshDepthLabels()
                val position = map.cameraPosition
                val target = position.target
                onCameraChanged(
                    MapCamera(
                        latitude = target?.latitude ?: 0.0,
                        longitude = target?.longitude ?: 0.0,
                        zoom = position.zoom,
                        bearing = position.bearing,
                    )
                )
            }
            map.addOnMapClickListener { point ->
                if(measurement.active) {
                    onMeasurementPlace?.invoke(MeasurePoint(point.latitude,((point.longitude+540)%360)-180))
                    return@addOnMapClickListener true
                }
                val screen = map.projection.toScreenLocation(point)
                val placeId = placeTapResolver?.invoke(screen.x, screen.y)
                if (placeId != null) {
                    onPlaceTapped?.invoke(placeId)
                    true
                } else {
                    onMapTapped?.invoke(point.latitude, point.longitude)
                    false
                }
            }
            map.addOnMapLongClickListener { point ->
                if(measurement.active) return@addOnMapLongClickListener true
                onMapLongTapped?.invoke(point.latitude, point.longitude)
                true
            }
            // Load with the theme resolved so far; setDark() drives any reload
            // afterwards. Exactly ONE load starts here — a second racing this
            // one invalidates it mid-flight and breaks rendering. The bundled
            // base map waits for content validation/recovery to reach Ready.
            if (localBasemap) maybeLoadLocalStyle() else loadStyle(currentDark ?: false)
        }
    }

    private fun maybeLoadLocalStyle() {
        if (!localBasemap || !mapLibreReady || styleReady) return
        if (basemapStatus.value !is BasemapStatus.Ready) return
        loadStyle(currentDark ?: false)
    }

    private suspend fun releaseLocalStyle() {
        if (destroyed || !styleReady) return
        // MBTiles connections survive a style swap in MapLibre 11.5.1. Destroy
        // the native view; Compose recreates it with ViewModel-owned map state.
        mapView.onPause()
        mapView.onStop()
        onDestroy()
        android.util.Log.i("XennMap/Basemap", "Native local map view destroyed for recovery")
        onNativeReaderReleased()
    }

    /** Switches the whole style (dark ocean / light nautical). */
    fun setDark(dark: Boolean) {
        if (currentDark == dark) return
        currentDark = dark
        if (!localBasemap || basemapStatus.value is BasemapStatus.Ready) loadStyle(dark)
    }

    private fun loadStyle(dark: Boolean) {
        val map = mapLibre ?: return // setDark can arrive before getMapAsync.
        if (localBasemap && basemapStatus.value !is BasemapStatus.Ready) return
        val builder = if (localBasemap) {
            // Styles, glyphs, sprites and notices are APK assets; only the
            // validated SQLite database is copied to private storage for the native reader.
            val database = basemapFile() ?: return
            val asset = if (dark) "basemap/styles/dark.json" else "basemap/styles/light.json"
            val json = context.assets.open(asset).bufferedReader().use { it.readText() }
            val uri = "mbtiles://${database.absolutePath}"
            Style.Builder().fromJson(json.replace("\"__XENNMAP_MBTILES__\"", org.json.JSONObject.quote(uri)))
        } else Style.Builder().fromUrl(styleUrl)
        styleReady = true
        val generation = ++styleGeneration
        // The currently loaded style becomes invalid as soon as a newer load
        // starts — drop it so pending render updates never touch it.
        renderer.invalidateStyle()
        android.util.Log.i("XennMap/Basemap", "Loading validated local style: $localBasemap")
        map.setStyle(
            builder,
            object : Style.OnStyleLoaded {
                override fun onStyleLoaded(style: Style) {
                    if (generation != styleGeneration) return
                    renderer.onStyleLoaded(style, dark)
                    refreshDepthLabels()
                }
            },
        )
    }

    fun flyTo(latitude: Double, longitude: Double, zoom: Double? = null) {
        val map = mapLibre ?: run {
            pendingCamera = MapCamera(latitude, longitude, constrainedZoom(zoom ?: 12.0), 0.0)
            return
        }
        val currentZoom = map.cameraPosition?.zoom ?: 12.0
        val builder = CameraPosition.Builder().target(LatLng(latitude, longitude))
        builder.zoom(constrainedZoom(zoom ?: currentZoom))
        map.animateCamera(CameraUpdateFactory.newCameraPosition(builder.build()))
    }

    /** Zooms so the given bounding box fits the viewport. */
    fun fitBounds(south: Double, west: Double, north: Double, east: Double) {
        val map = mapLibre ?: run {
            pendingCamera = MapCamera((north + south) / 2.0, (east + west) / 2.0, 10.0, 0.0)
            return
        }
        val w = mapView.width.takeIf { it > 0 }
            ?: mapView.resources.displayMetrics.widthPixels
        val h = mapView.height.takeIf { it > 0 }
            ?: mapView.resources.displayMetrics.heightPixels
        val latSpan = max(north - south, 0.005)
        val lonSpan = max(east - west, 0.005)
        val centerLat = (north + south) / 2.0
        val mppLat = latSpan * 111_320.0 / h
        val mppLon = lonSpan * 111_320.0 * cos(Math.toRadians(centerLat)) / w
        val requiredMpp = max(mppLat, mppLon).coerceAtLeast(1e-6)
        val zoom = (log2(156_543.03392 * cos(Math.toRadians(centerLat)) / requiredMpp) - 0.4)
            .coerceIn(if (localBasemap) MIN_BUNDLED_ZOOM else 3.0, 16.0)
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(centerLat, (east + west) / 2.0))
                    .zoom(zoom)
                    .build()
            )
        )
    }

    fun zoomIn() {
        mapLibre?.animateCamera(CameraUpdateFactory.zoomIn())
    }

    fun zoomOut() {
        mapLibre?.animateCamera(CameraUpdateFactory.zoomOut())
    }

    fun resetNorth() {
        val map = mapLibre ?: return
        val target = map.cameraPosition.target ?: return
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(target).bearing(0.0).build()
            )
        )
    }

    fun screenFor(latitude: Double, longitude: Double): PointF? {
        val map = mapLibre ?: return null
        return map.projection.toScreenLocation(LatLng(latitude, longitude))
    }

    fun onDestroy() {
        if (destroyed) return
        destroyed = true
        styleReady = false
        styleGeneration++
        renderer.invalidateStyle()
        basemapReaders.unregister(this)
        labelScope.cancel()
        basemapScope.cancel()
        mapView.onDestroy()
    }
}
