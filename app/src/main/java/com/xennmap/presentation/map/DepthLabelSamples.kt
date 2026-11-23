package com.xennmap.presentation.map

import com.xennmap.domain.model.DepthResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.*

/** PAGASA PAR vertices (lat,lon); edges are rhumb lines, straight in Mercator.
 * https://www.pagasa.dost.gov.ph/learning-tools/philippine-area-of-responsibility
 * Meteorological responsibility, NOT territorial waters. No depth data supplied by PAGASA.
 */
object ParDepthCoverage {
    private fun y(lat: Double) = ln(tan(Math.PI / 4 + Math.toRadians(lat) / 2))
    fun contains(lat: Double, lon: Double): Boolean {
        if (lat !in 5.0..25.0 || lon !in 115.0..135.0) return false
        val west = when { lat <= 15 -> 115.0; lat >= 21 -> 120.0
            else -> 115 + 5 * (y(lat)-y(15.0))/(y(21.0)-y(15.0)) }
        return lon >= west
    }
}

data class DepthLabelSample(val row: Int, val column: Int, val elevation: Double) {
    val latitude get() = (row + .5) / 240
    val longitude get() = (column + .5) / 240
    val id get() = "$row:$column"
}
data class DepthLabelViewport(val south: Double, val west: Double, val north: Double, val east: Double, val zoom: Double, val widthDp: Double = 411.0, val heightDp: Double = 914.0)

/** Cache source samples only: units and styling never cause a grid read. Call on IO. */
class DepthLabelSamples(private val query: suspend (Double,Double)->DepthResult) {
    companion object {
    private val cache = object : LinkedHashMap<List<Int>,List<DepthLabelSample>>(8,.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<Int>,List<DepthLabelSample>>?) = size > 8
    }
    }
    var lastCandidates = 0; private set
    suspend fun generate(v: DepthLabelViewport): List<DepthLabelSample> {
        lastCandidates=0
        if (v.zoom < 9 || v.north < 5 || v.south >= 21.5 || v.east < 116 || v.west >= 127) return emptyList()
        var stride = 1 shl (14-floor(v.zoom).toInt()).coerceIn(0,8)
        val required = max((v.east-v.west)*240/v.widthDp.coerceAtLeast(1.0), (v.north-v.south)*240/v.heightDp.coerceAtLeast(1.0))*96
        while(stride < required) stride*=2
        val a = ceil(max(v.south,5.0)*240-.5).toInt(); val b = floor(min(v.north,21.5)*240-.5).toInt()
        val c = ceil(max(v.west,116.0)*240-.5).toInt(); val d = floor(min(v.east,127.0)*240-.5).toInt()
        fun count() = ((b-a).coerceAtLeast(0)/stride+2).toLong()*((d-c).coerceAtLeast(0)/stride+2)
        while(count()>128) stride*=2
        val firstRow = ((a+stride-1)/stride)*stride; val firstCol = ((c+stride-1)/stride)*stride
        val key = listOf(firstRow,b,firstCol,d,stride)
        synchronized(cache) { cache[key] }?.let { lastCandidates=0; return it }
        val samples = mutableListOf<DepthLabelSample>(); var cacheable=true
        for(row in firstRow..b step stride) for(col in firstCol..d step stride) {
            currentCoroutineContext().ensureActive()
            val lat=(row+.5)/240; val lon=(col+.5)/240
            if(lat>=21.5 || lon>=127 || !ParDepthCoverage.contains(lat,lon)) continue
            lastCandidates++
            val result=query(lat,lon)
            if(result is DepthResult.Error) cacheable=false
            if(result is DepthResult.Success && result.meters.isFinite() && result.meters<0)
                samples+=DepthLabelSample(row,col,result.meters)
        }
        val bounded=samples.toList()
        if(cacheable) synchronized(cache) { cache[key]=bounded }
        return bounded
    }
}
