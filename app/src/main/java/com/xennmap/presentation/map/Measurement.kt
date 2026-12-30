package com.xennmap.presentation.map

import com.xennmap.domain.model.SpeedUnit
import com.xennmap.utils.GeoUtils
import kotlin.math.*

data class MeasurePoint(val latitude: Double, val longitude: Double)
data class Measurement(val active: Boolean = false, val a: MeasurePoint? = null, val b: MeasurePoint? = null, val speed: String = "", val speedUnit: SpeedUnit = SpeedUnit.KILOMETERS_PER_HOUR) {
    fun place(p: MeasurePoint) = when { a==null -> copy(a=p); b==null -> copy(b=p); else -> this }
    fun move(index: Int,p: MeasurePoint) = if(index==0) copy(a=p) else copy(b=p)
    fun swap() = copy(a=b,b=a)
    val distance: Double? get() = a?.let { x -> b?.let { y -> GeoUtils.distanceMeters(x.latitude,x.longitude,y.latitude,y.longitude) } }
    val bearing: Double? get() {
        val d=distance ?: return null
        val delta=abs(((b!!.longitude-a!!.longitude+540)%360)-180)
        val antipodal=abs(a.latitude+b.latitude)<1e-9 && (abs(delta-180)<1e-9 || abs(abs(a.latitude)-90)<1e-9)
        if(d<.01 || antipodal) return null
        return GeoUtils.initialBearing(a!!.latitude,a.longitude,b!!.latitude,b.longitude)
    }
    /** Planned speed as typed, in [speedUnit]. */
    val speedValue: Double? get() = speed.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it>0 }
    val speedKmh: Double? get() = speedValue?.let { if(speedUnit==SpeedUnit.KNOTS) it*1.852 else it }
    val durationMillis: Long? get() {
        val d=distance ?: return null; val k=speedKmh ?: return null
        val ms=d/(k/3.6)*1000
        return ms.takeIf { it.isFinite() && it>=0 && it<Long.MAX_VALUE.toDouble() }?.roundToLong()
    }
}

/** Geographic connection; split at the antimeridian instead of spanning the world. */
fun measurementSegments(a: MeasurePoint,b: MeasurePoint): List<List<MeasurePoint>> {
    fun vector(p: MeasurePoint): DoubleArray { val lat=Math.toRadians(p.latitude);val lon=Math.toRadians(p.longitude);return doubleArrayOf(cos(lat)*cos(lon),cos(lat)*sin(lon),sin(lat)) }
    val u=vector(a);val v=vector(b);val angle=acos(u.indices.sumOf { u[it]*v[it] }.coerceIn(-1.0,1.0))
    val points=(0..64).map { i ->
        val t=i/64.0
        if(abs(sin(angle))<1e-10) {
            val delta=((b.longitude-a.longitude+540)%360)-180
            MeasurePoint(a.latitude+(b.latitude-a.latitude)*t,((a.longitude+delta*t+540)%360)-180)
        } else {
            val xyz=DoubleArray(3) { (sin((1-t)*angle)*u[it]+sin(t*angle)*v[it])/sin(angle) }
            MeasurePoint(Math.toDegrees(atan2(xyz[2],hypot(xyz[0],xyz[1]))),Math.toDegrees(atan2(xyz[1],xyz[0])))
        }
    }
    val result=mutableListOf<MutableList<MeasurePoint>>(mutableListOf(points.first()))
    points.drop(1).forEach { p ->
        val old=result.last().last()
        if(abs(p.longitude-old.longitude)>180) {
            val end=if(old.longitude>0) 180.0 else -180.0
            val lon=p.longitude+if(old.longitude>0) 360 else -360
            val lat=old.latitude+(p.latitude-old.latitude)*(end-old.longitude)/(lon-old.longitude)
            result.last().add(MeasurePoint(lat,end));result.add(mutableListOf(MeasurePoint(lat,-end)))
        }
        result.last().add(p)
    }
    return result
}
