package com.xennmap.map
import android.app.*
import android.os.Bundle
import com.xennmap.presentation.map.*
import com.xennmap.utils.GeoUtils
import kotlin.math.abs
class MeasurementChecks(private val runner: Instrumentation) {
 fun run() { try {
  fun near(a:Double,b:Double,t:Double=.01) { check(abs(a-b)<t){"$a != $b"} }
  val m=Measurement(true,MeasurePoint(0.0,0.0),MeasurePoint(0.0,1.0),"10")
  near(m.distance!!,111195.08023);near(m.bearing!!,90.0);near(m.swap().bearing!!,270.0)
  near(Measurement(true,MeasurePoint(0.0,179.9),MeasurePoint(0.0,-179.9)).distance!!,22239.016,.02)
  near(m.copy(b=MeasurePoint(1.0,0.0)).bearing!!,0.0)
  near(m.copy(b=MeasurePoint(-1.0,0.0)).bearing!!,180.0)
  check(Measurement(true,MeasurePoint(10.0,0.0),MeasurePoint(-10.0,-180.0)).bearing==null)
  check(Measurement(true,MeasurePoint(90.0,0.0),MeasurePoint(-90.0,45.0)).bearing==null)
  near(m.durationMillis!!.toDouble(),40030228.0,2.0)
  val tenKm=Measurement(true,MeasurePoint(0.0,0.0),MeasurePoint(0.0,Math.toDegrees(10000.0/6371008.8)),"20")
  near(tenKm.distance!!,10000.0)
  near(tenKm.durationMillis!!.toDouble(),1800000.0,1.0)
  check(com.xennmap.utils.FormatUtils.duration(tenKm.durationMillis!!)=="30 min")
  check(m.copy(b=m.a).bearing==null && m.copy(b=m.a).distance==0.0)
  check(m.copy(b=MeasurePoint(0.0,180.0)).bearing==null)
  for(s in listOf("","0","-1","NaN","Infinity","abc","-0")) check(m.copy(speed=s).durationMillis==null)
  check(m.copy(speed="1e-308").durationMillis==null)
  check(GeoUtils.formatBearing(359.9)=="0°")
  val segments=measurementSegments(MeasurePoint(0.0,179.9),MeasurePoint(0.0,-179.9))
  check(segments.size==2 && segments.all { line -> line.zipWithNext().all { abs(it.first.longitude-it.second.longitude)<=180 } })
  check(Measurement(true).place(m.a!!).place(m.b!!).a==m.a)
  runner.finish(Activity.RESULT_OK,Bundle().apply { putString("stream","Measurement calculation checks passed\n") })
 } catch(e:Throwable) {runner.finish(Activity.RESULT_CANCELED,Bundle().apply{putString("stream",e.stackTraceToString())})} }
}
