package com.xennmap.presentation.map

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import com.xennmap.data.maps.bathymetry.source.BundledBathymetryAssets
import com.xennmap.presentation.common.FeatureAvailability
import com.xennmap.domain.model.GpsFix
import com.xennmap.domain.model.MapLayers
import com.xennmap.domain.model.PlaceCategory
import com.xennmap.domain.model.SavedPlace
import com.xennmap.domain.model.TrackPoint
import com.xennmap.ui.theme.Danger
import com.xennmap.ui.theme.Primary
import com.xennmap.ui.theme.Secondary
import com.xennmap.ui.theme.Warning
import com.xennmap.utils.GeoJsonBuilder
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** Outline of a download area being previewed from the Offline screen. */
data class PresetOutline(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
    val name: String,
)

/** Everything the renderer needs for one frame of map data. */
data class MapRenderState(
    val dark: Boolean,
    val coastlineJson: String?,
    val layers: MapLayers,
    val places: List<SavedPlace>,
    val selectedPlaceId: Long?,
    val fix: GpsFix?,
    /** Vessel heading for the marker arrow: GPS course while moving, compass otherwise. */
    val heading: Float? = null,
    val trackPoints: List<TrackPoint>,
    val navDestination: SavedPlace?,
    val navActive: Boolean,
    /** Coordinate the user picked by tapping/long-pressing the map (lat to lng). */
    val selectedPoint: Pair<Double, Double>? = null,
    val presetOutline: PresetOutline? = null,
    /** ID of the downloaded bathymetry region for real depth rendering */
    val bathymetryRegionId: String? = null,
)

/**
 * Installs saved places, tracks, guidance and GPS above the vector base style.
 * These GeoJSON updates are local; base-map resources still need online or
 * previously cached data. Retained bathymetry rendering follows availability.
 */
class MapRenderer(private val context: Context) {

    private var style: org.maplibre.android.maps.Style? = null
    private var depthSamples: List<DepthLabelSample> = emptyList()
    private var depthUnit = com.xennmap.domain.model.DepthUnit.METERS
    private var depthDark = false
    private var depthImageIds: Set<String> = emptySet()
    fun labelObstacles(): List<Pair<Double,Double>> = latest?.let { state ->
        listOfNotNull(state.fix?.let { it.latitude to it.longitude }, state.navDestination?.takeIf { state.navActive }?.let { it.latitude to it.longitude }, state.selectedPoint) +
            (if(state.layers.savedPlacesVisible) state.places.take(509).map { it.latitude to it.longitude } else emptyList())
    } ?: emptyList()

    fun applyDepthLabels(samples: List<DepthLabelSample>, unit: com.xennmap.domain.model.DepthUnit) {
        depthSamples = samples; depthUnit = unit
        val features = org.json.JSONArray()
        samples.forEach { sample -> features.put(org.json.JSONObject().put("type","Feature").put("id",sample.id)
            .put("geometry",org.json.JSONObject().put("type","Point").put("coordinates",org.json.JSONArray().put(sample.longitude).put(sample.latitude)))
            .put("properties",org.json.JSONObject().put("elevation",sample.elevation).put("label",com.xennmap.utils.FormatUtils.depth(-sample.elevation,unit)))) }
        style?.let { active ->
            // Only visible, unique formatted values occupy the style's image atlas.
            // A unit change reformats cached source samples without another grid read.
            val desired = samples.map { com.xennmap.utils.FormatUtils.depth(-it.elevation, unit) }.toSet()
            (desired - depthImageIds).forEach { label ->
                val bitmap = MapTextBitmapFactory.depth(context, label, depthDark)
                try { active.addImage(depthImageId(label), bitmap) } finally { bitmap.recycle() }
            }
            setGeoJson(active,"xenn-depth-labels",org.json.JSONObject().put("type","FeatureCollection").put("features",features).toString())
            (depthImageIds - desired).forEach { active.removeImage(depthImageId(it)) }
            depthImageIds = desired
        }
    }

    private fun depthImageId(label: String) = "xenn-depth-text:$label"

    private var measurement=Measurement()
    fun applyMeasurement(value: Measurement) {
        measurement=value
        val features=org.json.JSONArray()
        if(value.active) listOf("A — Start" to value.a,"B — End" to value.b).forEach { (name,p) ->
            if(p!=null) features.put(org.json.JSONObject().put("type","Feature").put("geometry",org.json.JSONObject().put("type","Point").put("coordinates",org.json.JSONArray().put(p.longitude).put(p.latitude))).put("properties",org.json.JSONObject().put("name",name)))
        }
        val lines=org.json.JSONArray()
        if(value.active && value.a!=null && value.b!=null) measurementSegments(value.a,value.b).forEach { segment ->
            val coords=org.json.JSONArray();segment.forEach { coords.put(org.json.JSONArray().put(it.longitude).put(it.latitude)) }
            lines.put(org.json.JSONObject().put("type","Feature").put("geometry",org.json.JSONObject().put("type","LineString").put("coordinates",coords)))
        }
        style?.let {
            setGeoJson(it,"xenn-measure-points",org.json.JSONObject().put("type","FeatureCollection").put("features",features).toString())
            setGeoJson(it,"xenn-measure-line",org.json.JSONObject().put("type","FeatureCollection").put("features",lines).toString())
        }
    }

    private var latest: MapRenderState? = null

    fun onStyleLoaded(style: org.maplibre.android.maps.Style, dark: Boolean) {
        this.style = style
        pushedGeoJson.clear()
        pushedVisibility.clear()
        depthDark = dark
        depthImageIds = emptySet()
        install(style, dark)
        applyDepthLabels(depthSamples, depthUnit)
        applyMeasurement(measurement)
        latest?.let { apply(it) }
    }

    /** Called before a style (re)load starts: the old style must not be touched. */
    fun invalidateStyle() {
        style = null
        pushedGeoJson.clear()
        pushedVisibility.clear()
    }

    fun apply(state: MapRenderState) {
        latest = state
        val style = style ?: return

        // Add real bathymetry RasterSource if region is available
        if (FeatureAvailability.bathymetryControlsEnabled && state.bathymetryRegionId != null) {
            addRealBathymetrySource(style, state.bathymetryRegionId!!)
        }

        runCatching {
            updateSources(style, state)
            updateVisibility(style, state)
        }.onFailure { android.util.Log.e("XennMap", "map apply failed", it) }
    }

    // ------------------------------------------------------------------ setup

    private fun install(style: org.maplibre.android.maps.Style, dark: Boolean) {
        addImages(style, dark)
        emptySources(style)
        addLayers(style, dark)
        style.addSource(GeoJsonSource("xenn-depth-labels", EMPTY_COLLECTION))
        val labels = SymbolLayer("xenn-depth-labels", "xenn-depth-labels").withProperties(
            PropertyFactory.iconImage(Expression.concat(Expression.literal("xenn-depth-text:"), Expression.get("label"))),
            PropertyFactory.iconPadding(12f),
            PropertyFactory.iconAllowOverlap(false), PropertyFactory.iconIgnorePlacement(false)
        ).apply { minZoom = 9f }
        style.addSource(GeoJsonSource("xenn-measure-points", EMPTY_COLLECTION))
        style.addSource(GeoJsonSource("xenn-measure-line", EMPTY_COLLECTION))
        style.addLayer(LineLayer("xenn-measure-line","xenn-measure-line").withProperties(PropertyFactory.lineColor(if(dark) "#ffd166" else "#8a4b00"),PropertyFactory.lineWidth(3f)))
        style.addLayer(SymbolLayer("xenn-measure-points","xenn-measure-points").withProperties(PropertyFactory.iconImage(Expression.match(Expression.get("name"),Expression.literal("xenn-measure-B"),Expression.stop("A — Start","xenn-measure-A"))),PropertyFactory.iconAllowOverlap(true),PropertyFactory.iconIgnorePlacement(false)))
        style.addLayer(SymbolLayer("xenn-measure-names","xenn-measure-points").withProperties(
            PropertyFactory.iconImage(Expression.match(Expression.get("name"),Expression.literal("xenn-measure-name-B"),Expression.stop("A — Start","xenn-measure-name-A"))),
            PropertyFactory.iconOffset(arrayOf(0f,-22f)),PropertyFactory.iconAllowOverlap(true)
        ))
        val firstSymbol = style.layers.firstOrNull { it is SymbolLayer }
        if(firstSymbol != null) style.addLayerBelow(labels,firstSymbol.id) else style.addLayer(labels)
    }

    private fun addImages(style: org.maplibre.android.maps.Style, dark: Boolean) {
        for(letter in listOf("A","B")) {
            val size=(28*context.resources.displayMetrics.density).toInt()
            val bitmap=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888)
            val canvas=android.graphics.Canvas(bitmap)
            val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color=android.graphics.Color.WHITE;canvas.drawCircle(size/2f,size/2f,size/2f,paint)
            paint.color=android.graphics.Color.parseColor(if(letter=="A") "#087e79" else "#965200");canvas.drawCircle(size/2f,size/2f,size*.43f,paint)
            paint.color=android.graphics.Color.WHITE;paint.textSize=size*.52f;paint.textAlign=android.graphics.Paint.Align.CENTER;paint.typeface=android.graphics.Typeface.DEFAULT_BOLD
            canvas.drawText(letter,size/2f,size/2f-(paint.ascent()+paint.descent())/2,paint)
            style.addImage("xenn-measure-$letter",bitmap)
            val name = MapTextBitmapFactory.measurement(context, if (letter == "A") "A — Start" else "B — End", dark)
            try { style.addImage("xenn-measure-name-$letter", name) } finally { name.recycle() }
        }

        style.addImage(ICON_ARROW, MarkerBitmapFactory.headingArrow(context))
        style.addImage(ICON_CROSSHAIR, MarkerBitmapFactory.crosshair(context))
        PlaceCategory.entries.forEach { category ->
            style.addImage(iconNameFor(category), MarkerBitmapFactory.placeIcon(context, category))
        }
    }

    private fun emptySources(style: org.maplibre.android.maps.Style) {
        listOf(
            SRC_PLACES, SRC_PLACE_SELECTED, SRC_TRACK, SRC_TRACK_GAP, SRC_TRACK_POINTS,
            SRC_NAV, SRC_HEADING, SRC_ACCURACY, SRC_LOCATION, SRC_SELECTED, SRC_PRESET,
        ).forEach { id ->
            runCatching { style.addSource(GeoJsonSource(id, EMPTY_COLLECTION)) }
        }
    }

    private fun addLayers(style: org.maplibre.android.maps.Style, dark: Boolean) {
        val primary = Primary.toArgb()
        val secondary = Secondary.toArgb()
        val warning = Warning.toArgb()
        val white = android.graphics.Color.WHITE

        // The vector base style owns coastlines and land. A simplified opaque
        // GeoJSON fill here would cover its islands, roads and place labels.

        // Download-area preview outline (amber, high visibility over any theme).
        style.addLayer(
            FillLayer(L_PRESET_FILL, SRC_PRESET).apply {
                setProperties(
                    PropertyFactory.fillColor(Warning.toArgb()),
                    PropertyFactory.fillOpacity(0.12f),
                )
            }
        )
        style.addLayer(
            LineLayer(L_PRESET_LINE, SRC_PRESET).apply {
                setProperties(
                    PropertyFactory.lineColor(Warning.toArgb()),
                    PropertyFactory.lineWidth(2.5f),
                    PropertyFactory.lineDasharray(arrayOf(2f, 1.5f)),
                )
            }
        )
        // Where GPS was lost or recording paused: dotted, so the trip reads as one path
        // without pretending the boat's exact route there is known.
        style.addLayer(
            LineLayer(L_TRACK_GAP, SRC_TRACK_GAP).apply {
                setProperties(
                    PropertyFactory.lineColor(secondary),
                    PropertyFactory.lineWidth(2f),
                    PropertyFactory.lineDasharray(arrayOf(0.5f, 2f)),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineOpacity(0.7f),
                )
            }
        )
        style.addLayer(
            LineLayer(L_TRACK, SRC_TRACK).apply {
                setProperties(
                    PropertyFactory.lineColor(secondary),
                    PropertyFactory.lineWidth(3f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    PropertyFactory.lineOpacity(0.9f),
                )
            }
        )
        style.addLayer(
            CircleLayer(L_TRACK_POINTS, SRC_TRACK_POINTS).apply {
                setProperties(
                    PropertyFactory.circleRadius(2.2f),
                    PropertyFactory.circleColor(white),
                    PropertyFactory.circleOpacity(0.55f),
                )
            }
        )
        style.addLayer(
            LineLayer(L_NAV, SRC_NAV).apply {
                setProperties(
                    PropertyFactory.lineColor(warning),
                    PropertyFactory.lineWidth(4f),
                    PropertyFactory.lineDasharray(arrayOf(2.2f, 1.6f)),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    PropertyFactory.lineOpacity(0.95f),
                )
            }
        )
        style.addLayer(
            SymbolLayer(L_SELECTED, SRC_SELECTED).apply {
                setProperties(
                    PropertyFactory.iconImage(ICON_CROSSHAIR),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(1f),
                )
            }
        )
        style.addLayer(
            SymbolLayer(L_PLACES, SRC_PLACES).apply {
                setProperties(
                    PropertyFactory.iconImage(Expression.raw("[\"get\", \"icon\"]")),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(1f),
                )
            }
        )
        style.addLayer(
            CircleLayer(L_PLACE_SELECTED, SRC_PLACE_SELECTED).apply {
                setProperties(
                    PropertyFactory.circleRadius(15f),
                    PropertyFactory.circleColor(android.graphics.Color.TRANSPARENT),
                    PropertyFactory.circleStrokeColor(white),
                    PropertyFactory.circleStrokeWidth(2.4f),
                )
            }
        )
        // Heading line: where the bow points, drawn under the position arrow.
        style.addLayer(
            LineLayer(L_HEADING, SRC_HEADING).apply {
                setProperties(
                    PropertyFactory.lineColor(Danger.toArgb()),
                    PropertyFactory.lineWidth(3f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    PropertyFactory.lineOpacity(0.9f),
                )
            }
        )
        style.addLayer(
            FillLayer(L_ACCURACY, SRC_ACCURACY).apply {
                setProperties(
                    PropertyFactory.fillColor(Primary.toArgb()),
                    PropertyFactory.fillOpacity(0.16f),
                )
            }
        )
        style.addLayer(
            CircleLayer(L_LOC_DOT, SRC_LOCATION).apply {
                setProperties(
                    PropertyFactory.circleRadius(5.5f),
                    PropertyFactory.circleColor(Primary.toArgb()),
                    PropertyFactory.circleStrokeColor(white),
                    PropertyFactory.circleStrokeWidth(2f),
                )
            }
        )
        style.addLayer(
            SymbolLayer(L_LOC_ARROW, SRC_LOCATION).apply {
                setProperties(
                    PropertyFactory.iconImage(ICON_ARROW),
                    PropertyFactory.iconRotate(Expression.raw("[\"get\", \"heading\"]")),
                    PropertyFactory.iconSize(1.05f),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                )
                setFilter(Expression.has("heading"))
            }
        )
    }

    // ------------------------------------------------------------------ raster bathymetry

    /** Add real bathymetry RasterSource from downloaded MBTiles. */
    private fun addRealBathymetrySource(style: org.maplibre.android.maps.Style, regionId: String) {
        val bundledPath = BundledBathymetryAssets.installedFile(context, "bathymetry/mbtiles/$regionId.mbtiles")
        val path = bundledPath.takeIf { it.isFile }
            ?: File(context.filesDir, "bathymetry/mbtiles/$regionId.mbtiles")
        if (!path.exists()) {
            android.util.Log.w("XennMap", "GEBCO MBTiles unavailable")
            return
        }

        // Check if source already exists and is valid
        val existingSource = style.getSource(SRC_BATHY_RASTER)
        if (existingSource != null) {
            return
        }

        val uri = "mbtiles://${path.absolutePath}"
        val rasterSource = RasterSource(SRC_BATHY_RASTER, uri, 256)
        style.addSource(rasterSource)

        // Add RasterLayer with baked bathymetry colors (no color ramp needed - colors are baked into RGBA tiles)
        if (style.getLayer(L_BATHY_RASTER) == null) {
            val rasterLayer = RasterLayer(L_BATHY_RASTER, SRC_BATHY_RASTER).apply {
                setProperties(
                    // Fade in from country to regional zoom so the rectangular edge of the
                    // GEBCO grid never shows as a block when the whole archipelago is in view.
                    PropertyFactory.rasterOpacity(
                        Expression.interpolate(
                            Expression.linear(), Expression.zoom(),
                            Expression.stop(5f, 0f), Expression.stop(7f, 0.55f),
                        )
                    ),
                )
                minZoom = 0f
                maxZoom = 13f
            }
            // Keep future enabled bathymetry below roads and labels, above base water.
            if (style.getLayer("water") != null) style.addLayerAbove(rasterLayer, "water")
            else style.addLayerBelow(rasterLayer, style.layers.first().id)
        }
    }

    // ----------------------------------------------------------------- update

    private fun updateSources(style: org.maplibre.android.maps.Style, state: MapRenderState) {
        setGeoJson(style, SRC_PLACES, placesCollection(state.places))
        // The ringed indicator sits on the tap-selected place, or on the active
        // navigation destination when a steering session is running.
        val ringedPoint: Pair<Double, Double>? = when {
            state.navActive && state.navDestination != null ->
                state.navDestination.latitude to state.navDestination.longitude
            state.selectedPlaceId != null ->
                state.places.firstOrNull { it.id == state.selectedPlaceId }?.let { it.latitude to it.longitude }
            else -> null
        }
        setGeoJson(
            style, SRC_PLACE_SELECTED,
            ringedPoint?.let { (lat, lng) ->
                GeoJsonBuilder.collection(
                    listOf(GeoJsonBuilder.point(lng, lat, GeoJsonBuilder.props()))
                )
            },
        )
        if (state.trackPoints !== trackJsonFor) {
            trackJsonFor = state.trackPoints
            trackLineJson = trackLine(state.trackPoints)
            trackGapJson = trackGaps(state.trackPoints)
            trackPointsJson = trackPoints(thinned(state.trackPoints))
        }
        setGeoJson(style, SRC_TRACK, trackLineJson)
        setGeoJson(style, SRC_TRACK_GAP, trackGapJson)
        setGeoJson(style, SRC_TRACK_POINTS, trackPointsJson)
        setGeoJson(style, SRC_NAV, navLine(state))
        setGeoJson(style, SRC_HEADING, headingLine(state.fix, state.heading))
        setGeoJson(style, SRC_ACCURACY, accuracyPolygon(state.fix))
        setGeoJson(style, SRC_LOCATION, locationPoint(state.fix, state.heading))
        setGeoJson(
            style, SRC_SELECTED,
            state.selectedPoint?.let { (lat, lng) ->
                GeoJsonBuilder.collection(
                    listOf(GeoJsonBuilder.point(lng, lat, GeoJsonBuilder.props()))
                )
            },
        )
        setGeoJson(
            style, SRC_PRESET,
            state.presetOutline?.let { o ->
                GeoJsonBuilder.collection(
                    listOf(
                        GeoJsonBuilder.polygon(
                            listOf(
                                o.west to o.south, o.east to o.south,
                                o.east to o.north, o.west to o.north, o.west to o.south,
                            ),
                            GeoJsonBuilder.props(),
                        )
                    )
                )
            },
        )
    }

    private fun updateVisibility(style: org.maplibre.android.maps.Style, state: MapRenderState) {
        // Bathymetry raster visibility
        val hasRealBathy = state.bathymetryRegionId != null
        val bathyEnabled = FeatureAvailability.visibleLayers(state.layers).bathymetryEnabled

        setVisible(style, L_BATHY_RASTER, bathyEnabled && hasRealBathy)
        setVisible(style, L_PLACES, state.layers.savedPlacesVisible)
        setVisible(style, L_PLACE_SELECTED, state.selectedPlaceId != null || state.navActive)
        setVisible(style, L_TRACK, state.trackPoints.isNotEmpty())
        setVisible(style, L_TRACK_GAP, state.trackPoints.size > 1)
        setVisible(style, L_TRACK_POINTS, state.trackPoints.size > 1)
        setVisible(style, L_NAV, state.navActive && state.navDestination != null)
        setVisible(style, L_SELECTED, state.selectedPoint != null)
        setVisible(style, L_PRESET_FILL, FeatureAvailability.offlineDownloadsEnabled && state.presetOutline != null)
        setVisible(style, L_PRESET_LINE, FeatureAvailability.offlineDownloadsEnabled && state.presetOutline != null)
    }

    /** Last payload pushed per source; MapLibre re-parses and re-tiles on every setGeoJson. */
    private val pushedGeoJson = HashMap<String, String>()
    private val pushedVisibility = HashMap<String, Boolean>()

    private fun setGeoJson(style: org.maplibre.android.maps.Style, sourceId: String, json: String?) {
        val payload = json ?: EMPTY_COLLECTION
        if (pushedGeoJson[sourceId] == payload) return
        val source = style.getSource(sourceId) as? GeoJsonSource
        if (source == null) {
            android.util.Log.w("XennMap", "setGeoJson: source $sourceId missing from style")
            return
        }
        runCatching { source.setGeoJson(payload); pushedGeoJson[sourceId] = payload }
            .onFailure { android.util.Log.e("XennMap", "setGeoJson $sourceId failed", it) }
    }

    private fun setVisible(style: org.maplibre.android.maps.Style, layerId: String, visible: Boolean) {
        if (pushedVisibility[layerId] == visible) return
        val layer = style.getLayer(layerId) ?: return
        pushedVisibility[layerId] = visible
        layer.setProperties(
            PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE)
        )
    }

    // ----------------------------------------------------------- geo builders

    private fun placesCollection(places: List<SavedPlace>): String =
        GeoJsonBuilder.collection(
            places.map { place ->
                GeoJsonBuilder.point(
                    place.longitude,
                    place.latitude,
                    GeoJsonBuilder.props(
                        "pid" to place.id.toString(),
                        "icon" to GeoJsonBuilder.str(iconNameFor(place.category)),
                    ),
                )
            }
        )

    private fun trackLine(points: List<TrackPoint>): String {
        val segments = mutableListOf<MutableList<TrackPoint>>()
        points.forEach { point ->
            if (segments.lastOrNull()?.lastOrNull()?.segmentId != point.segmentId) {
                segments.add(mutableListOf())
            }
            segments.last().add(point)
        }
        return GeoJsonBuilder.collection(segments.filter { it.size >= 2 }.map { segment ->
            GeoJsonBuilder.lineString(
                segment.map { it.longitude to it.latitude },
                GeoJsonBuilder.props(),
            )
        })
    }

    /** Dotted connectors from the end of each segment to the start of the next. */
    private fun trackGaps(points: List<TrackPoint>): String =
        GeoJsonBuilder.collection(points.zipWithNext().filter { (a, b) -> a.segmentId != b.segmentId }.map { (a, b) ->
            GeoJsonBuilder.lineString(listOf(a.longitude to a.latitude, b.longitude to b.latitude), GeoJsonBuilder.props())
        })

    private fun trackPoints(points: List<TrackPoint>): String =
        GeoJsonBuilder.collection(
            points.map { point ->
                GeoJsonBuilder.point(
                    point.longitude,
                    point.latitude,
                    GeoJsonBuilder.props(),
                )
            }
        )

    private fun navLine(state: MapRenderState): String {
        val fix = state.fix ?: return EMPTY_COLLECTION
        val destination = state.navDestination ?: return EMPTY_COLLECTION
        if (!state.navActive) return EMPTY_COLLECTION
        return GeoJsonBuilder.collection(
            listOf(
                GeoJsonBuilder.lineString(
                    listOf(fix.longitude to fix.latitude, destination.longitude to destination.latitude),
                    GeoJsonBuilder.props(),
                )
            )
        )
    }

    // Track JSON is rebuilt only when the breadcrumb list itself changes, not on every GPS tick.
    private var trackJsonFor: List<TrackPoint>? = null
    private var trackLineJson: String = EMPTY_COLLECTION
    private var trackGapJson: String = EMPTY_COLLECTION
    private var trackPointsJson: String = EMPTY_COLLECTION

    /** Breadcrumb dots are decoration: cap them so long trips stay cheap to draw. */
    private fun thinned(points: List<TrackPoint>): List<TrackPoint> {
        if (points.size <= MAX_TRACK_DOTS) return points
        val step = (points.size + MAX_TRACK_DOTS - 1) / MAX_TRACK_DOTS
        return points.filterIndexed { i, _ -> i % step == 0 || i == points.lastIndex }
    }

    /** Great-circle line from the fix along [heading], [HEADING_LINE_METERS] long. */
    private fun headingLine(fix: GpsFix?, heading: Float?): String {
        fix ?: return EMPTY_COLLECTION
        heading ?: return EMPTY_COLLECTION
        // Round so tiny heading jitter does not re-tile the source on every compass tick.
        val bearing = Math.round(heading * 2.0) / 2.0
        val points = (0..HEADING_LINE_SEGMENTS).map { i ->
            val (lat, lng) = com.xennmap.utils.GeoUtils.destinationPoint(
                fix.latitude, fix.longitude, bearing, HEADING_LINE_METERS * i / HEADING_LINE_SEGMENTS,
            )
            lng to lat
        }
        return GeoJsonBuilder.collection(listOf(GeoJsonBuilder.lineString(points, GeoJsonBuilder.props())))
    }

    private fun locationPoint(fix: GpsFix?, heading: Float?): String {
        fix ?: return EMPTY_COLLECTION
        val props = if (heading != null) {
            GeoJsonBuilder.props("heading" to GeoJsonBuilder.num(heading.toDouble()))
        } else {
            GeoJsonBuilder.props()
        }
        return GeoJsonBuilder.collection(listOf(GeoJsonBuilder.point(fix.longitude, fix.latitude, props)))
    }

    private fun accuracyPolygon(fix: GpsFix?): String {
        fix ?: return EMPTY_COLLECTION
        val radiusMeters = fix.accuracyMeters.coerceAtLeast(3f).toDouble()
        val latDelta = radiusMeters / 111_320.0
        val lonDelta = radiusMeters / (111_320.0 * cos(Math.toRadians(fix.latitude)).coerceAtLeast(0.05))
        val ring = ArrayList<Pair<Double, Double>>(65)
        for (i in 0 until ACCURACY_SEGMENTS) {
            val angle = 2 * Math.PI * i / ACCURACY_SEGMENTS
            ring.add(
                fix.longitude + lonDelta * cos(angle) to fix.latitude + latDelta * sin(angle)
            )
        }
        ring.add(ring.first())
        return GeoJsonBuilder.collection(
            listOf(GeoJsonBuilder.polygon(ring, GeoJsonBuilder.props()))
        )
    }

    // ---------------------------------------------------------------- helpers

    private fun iconNameFor(category: PlaceCategory): String = "pin-" + category.name.lowercase()

    private fun bandLabel(band: Int): String {
        val breaks = listOf(5, 10, 20, 50, 100, 200)
        return when {
            band == 0 -> "0–5 m"
            band < breaks.size -> "${breaks[band - 1]}–${breaks[band]} m"
            else -> "200 m+"
        }
    }

    private fun hex(color: androidx.compose.ui.graphics.Color): String {
        val argb = color.toArgb()
        return String.format("#%06X", argb and 0xFFFFFF)
    }

    companion object {
        private const val MAX_TRACK_DOTS = 400
        const val SRC_LAND = "xenn-land"
        const val SRC_PLACES = "xenn-places"
        const val SRC_PLACE_SELECTED = "xenn-place-selected"
        const val SRC_TRACK = "xenn-track"
        const val SRC_TRACK_GAP = "xenn-track-gap"
        const val SRC_TRACK_POINTS = "xenn-track-points"
        const val SRC_NAV = "xenn-nav"
        const val SRC_HEADING = "xenn-heading"
        const val SRC_ACCURACY = "xenn-accuracy"
        const val SRC_LOCATION = "xenn-location"
        const val SRC_SELECTED = "xenn-selected"
        const val SRC_PRESET = "xenn-preset"
        const val SRC_BATHY_RASTER = "xenn-bathy-raster"

        const val L_LAND = "xenn-l-land"
        const val L_BATHY_RASTER = "xenn-l-bathy-raster"
        const val L_PRESET_FILL = "xenn-l-preset-fill"
        const val L_PRESET_LINE = "xenn-l-preset-line"
        const val L_TRACK = "xenn-l-track"
        const val L_TRACK_GAP = "xenn-l-track-gap"
        const val L_TRACK_POINTS = "xenn-l-track-points"
        const val L_NAV = "xenn-l-nav"
        const val L_HEADING = "xenn-l-heading"
        const val HEADING_LINE_METERS = 200_000.0
        const val HEADING_LINE_SEGMENTS = 32
        const val L_PLACES = "xenn-l-places"
        const val L_PLACE_SELECTED = "xenn-l-place-selected"
        const val L_ACCURACY = "xenn-l-accuracy"
        const val L_LOC_DOT = "xenn-l-loc-dot"
        const val L_LOC_ARROW = "xenn-l-loc-arrow"
        const val L_SELECTED = "xenn-l-selected"
        const val L_PRESET = "xenn-l-preset"

        const val ICON_ARROW = "xenn-arrow"
        const val ICON_CROSSHAIR = "xenn-crosshair"

        const val EMPTY_COLLECTION = """{"type":"FeatureCollection","features":[]}"""
        private const val ACCURACY_SEGMENTS = 48
    }
}
