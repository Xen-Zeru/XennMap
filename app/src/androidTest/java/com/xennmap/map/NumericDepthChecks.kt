package com.xennmap.map

import android.app.Instrumentation
import android.app.Activity
import android.os.Bundle
import com.xennmap.presentation.map.ChartedDepthQuery
import com.xennmap.presentation.map.ChartedDepthState
import com.xennmap.presentation.common.FeatureAvailability
import com.xennmap.domain.model.*
import com.xennmap.data.maps.bathymetry.source.BathymetryBinaryGridReader
import com.xennmap.data.maps.bathymetry.source.BathymetryTile
import com.xennmap.data.maps.bathymetry.model.DepthResult as GridResult
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicInteger

class NumericDepthChecks(private val runner: Instrumentation) {
 fun run() {
  try { runBlocking {
   check(FeatureAvailability.numericDepthEnabled && !FeatureAvailability.bathymetryControlsEnabled)
   val visible=FeatureAvailability.visibleLayers(MapLayers(true,true,true))
   check(!visible.bathymetryEnabled && visible.depthLabelsEnabled && visible.savedPlacesVisible)
   check(ChartedDepthState.from(DepthResult.Land(0.0)).label(DepthUnit.METERS).contains("Land"))
   check(ChartedDepthState.from(DepthResult.NoData()).label(DepthUnit.METERS).contains("No data"))
   val md=BathymetryMetadata("GEBCO", "2024", 15, 450, "MSL", "WGS84", "GEBCO", "test")
   val water=ChartedDepthState.from(DepthResult.Success(-107.0,TerrainType.SEA,md))
   check(water.label(DepthUnit.METERS)=="Charted depth: 107 m")
   check(water.label(DepthUnit.FEET)=="Charted depth: 351 ft")
   check(water.label(DepthUnit.FATHOMS)=="Charted depth: 58.5 fm")
   for (invalid in listOf(0.0, 36.0, Double.NaN, Double.POSITIVE_INFINITY)) {
    check(ChartedDepthState.from(DepthResult.Success(invalid,TerrainType.SEA,md)).meters == null)
   }
   check(ChartedDepthState.from(DepthResult.NoCoverage()).status.contains("Outside"))
   check(ChartedDepthState.from(DepthResult.Error("isolated failure")).status.contains("failed"))
   // No in-coverage NoData cell exists in the bundle: use an isolated signed-int16 fixture.
   val bytes=ByteArray(BathymetryBinaryGridReader.TILE_BYTES)
   bytes[1]=0x80.toByte()
   val tile=BathymetryTile("numeric-nodata-fixture",bytes)
   val reader=BathymetryBinaryGridReader(runner.targetContext)
   check(reader.classifyElevation(tile.readDepthMeters(0,0)) is GridResult.NoData)
   check(reader.classifyElevation(tile.readDepthMeters(1,0)) is GridResult.Land)
   check(com.xennmap.presentation.map.ParDepthCoverage.contains(5.0,115.0))
   check(com.xennmap.presentation.map.ParDepthCoverage.contains(21.2,120.2))
   check(!com.xennmap.presentation.map.ParDepthCoverage.contains(20.0,116.0))
   check(!com.xennmap.presentation.map.ParDepthCoverage.contains(4.9,123.0))
   var labelReads=0
   val labels=com.xennmap.presentation.map.DepthLabelSamples {lat,lon ->
    labelReads++
    when(val r=reader.depthAt(lat,lon)) {
     is GridResult.Success -> DepthResult.Success(r.meters,r.terrain,r.metadata)
     else -> DepthResult.NoData()
    }
   }
   val viewport=com.xennmap.presentation.map.DepthLabelViewport(10.8,123.2,11.5,124.0,10.0)
   val sampled=labels.generate(viewport)
   check(sampled.isNotEmpty() && sampled.size<=128 && labelReads<=512)
   for(s in sampled) {
    check(com.xennmap.presentation.map.ParDepthCoverage.contains(s.latitude,s.longitude))
    check((reader.depthAt(s.latitude,s.longitude) as GridResult.Success).meters==s.elevation)
   }
   val reads=labelReads;check(labels.generate(viewport)==sampled && labelReads==reads)
   check(labels.generate(viewport.copy(zoom=6.0)).isEmpty())
   check(labels.generate(viewport.copy(south=4.1,north=4.9)).isEmpty())
   check(labels.generate(viewport.copy(south=19.0,north=20.0,west=116.0,east=117.0)).isEmpty())
   val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
   val old=CompletableDeferred<Unit>()
   val entered=CompletableDeferred<Unit>()
   val calls=AtomicInteger()
   val q=ChartedDepthQuery(scope) { lat,_ ->
    calls.incrementAndGet()
    if(lat==1.0) withContext(NonCancellable){entered.complete(Unit);old.await()}
    DepthResult.Success(-lat,TerrainType.SEA,md)
   }
   q.submit(1.0,120.0)
   withTimeout(5000){entered.await()}
   q.submit(2.0,120.0)
   check(q.state.value.status=="Loading charted depth…" && q.state.value.meters==null)
   withTimeout(5000){q.state.first{it.meters==2.0}}
   old.complete(Unit);delay(200)
   check(q.state.value.meters==2.0)
   val n=calls.get();q.submit(2.0,120.0);delay(200);check(calls.get()==n)
   q.submit(null,null);check(q.state.value.status.contains("GPS") && q.state.value.meters==null)
   val failing=ChartedDepthQuery(scope){_,_->throw java.io.IOException("isolated test")}
   failing.submit(11.0,123.0)
   withTimeout(5000){failing.state.first{it.status.contains("failed")}}
   check(failing.state.value.meters==null)
   scope.cancel()
  };runner.finish(Activity.RESULT_OK,Bundle().apply{putString("stream","Numeric depth regressions passed\n")})
  } catch(e:Throwable){runner.finish(Activity.RESULT_CANCELED,Bundle().apply{putString("stream","FAILED: ${e.stackTraceToString()}\n")})}
 }
}
