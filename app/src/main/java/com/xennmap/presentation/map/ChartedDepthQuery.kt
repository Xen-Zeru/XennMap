package com.xennmap.presentation.map

import com.xennmap.domain.model.DepthResult
import com.xennmap.domain.model.DepthUnit
import com.xennmap.utils.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Coordinate-bound UI state. Signed source elevations never become fabricated water depths. */
data class ChartedDepthState(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val status: String = "GPS position unavailable",
    val meters: Double? = null,
) {
    fun label(unit: DepthUnit): String = meters?.let { "Charted depth: ${FormatUtils.depth(it, unit)}" } ?: status
    companion object {
        fun from(result: DepthResult): ChartedDepthState = when (result) {
            is DepthResult.Success -> if (result.meters.isFinite() && result.meters < 0)
                ChartedDepthState(status = "", meters = -result.meters)
            else ChartedDepthState(status = "Invalid water-depth result")
            is DepthResult.Land -> ChartedDepthState(status = "Land / zero elevation — no water depth")
            is DepthResult.NoCoverage -> ChartedDepthState(status = "Outside chart coverage")
            is DepthResult.NoData -> ChartedDepthState(status = "No data at this point")
            is DepthResult.Error -> ChartedDepthState(status = "Depth query failed — move or reselect to retry")
        }
    }
}

/** Latest request wins even when a reader cannot cooperatively cancel an in-flight read. */
class ChartedDepthQuery(
    private val scope: CoroutineScope,
    private val query: suspend (Double, Double) -> DepthResult,
) {
    private val mutable = MutableStateFlow(ChartedDepthState())
    val state = mutable.asStateFlow()
    private var generation = 0L
    private var position: Pair<Double, Double>? = null
    private var job: Job? = null
    fun submit(latitude: Double?, longitude: Double?) {
        val next = if (latitude != null && longitude != null) latitude to longitude else null
        if (next == position) return
        position = next
        val request = ++generation
        job?.cancel()
        val previous = mutable.value
        val nearby = next != null && previous.meters != null && previous.latitude != null && previous.longitude != null &&
            com.xennmap.utils.GeoUtils.distanceMeters(previous.latitude, previous.longitude, next.first, next.second) < KEEP_WITHIN_METERS
        // Small GPS moves stay inside the same ~450 m GEBCO cell: keep showing the reading
        // instead of flashing "Loading…" on every fix; the fresh result replaces it shortly.
        mutable.value = if (nearby) previous.copy(latitude = next!!.first, longitude = next.second)
            else ChartedDepthState(latitude, longitude, if (next == null) "GPS position unavailable" else "Loading charted depth…")
        if (next == null) return
        job = scope.launch {
            delay(150) // Coalesce fast GPS updates; unchanged coordinates reuse the existing result.
            val result = try { withContext(Dispatchers.IO) { query(next.first, next.second) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { DepthResult.Error("Query failed") }
            ensureActive()
            if (request == generation) mutable.value = ChartedDepthState.from(result).copy(latitude = next.first, longitude = next.second)
        }
    }

    private companion object {
        const val KEEP_WITHIN_METERS = 100.0
    }
}
