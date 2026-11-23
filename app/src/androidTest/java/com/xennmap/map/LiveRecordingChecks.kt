package com.xennmap.map

import android.app.Activity
import android.app.Instrumentation
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.lifecycle.ViewModelProvider
import com.xennmap.MainActivity
import com.xennmap.data.tracking.TrackingController
import com.xennmap.domain.repository.TrackRepository
import com.xennmap.presentation.tracks.TracksViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Real provider + real Room test on the dedicated debug AVD. Keeps its named new trip. */
class LiveRecordingChecks(private val runner: Instrumentation) {
    fun run(stage: String) {
        var controller: TrackingController? = null
        var ownedId: Long? = null
        fun log(s: String) = runner.sendStatus(0, Bundle().apply { putString("stream", "$s\n") })
        try {
            fun shell(command:String)=ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            val keyguard=runner.targetContext.getSystemService(KeyguardManager::class.java)
            val power=runner.targetContext.getSystemService(PowerManager::class.java)
            runBlocking {
                withTimeout(30_000) { while (keyguard.isKeyguardLocked) { shell("input keyevent KEYCODE_WAKEUP"); shell("wm dismiss-keyguard"); delay(500) } }
                check(!keyguard.isKeyguardLocked) { "Host must leave the disposable test AVD unlocked" }
                check(power.isInteractive) { "Host must leave the disposable test AVD display on" }
            }
            val activity=runner.startActivitySync(Intent(runner.targetContext,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            val sessions=activity.sessions
            lateinit var vm: TracksViewModel
            runner.runOnMainSync { vm=ViewModelProvider(activity)[TracksViewModel::class.java] }
            fun field(owner:Any,name:String)=owner.javaClass.getDeclaredField(name).apply { isAccessible=true }.get(owner)
            val repo=field(vm,"trackRepository") as TrackRepository
            controller=field(vm,"trackingController") as TrackingController
            val proof=File(runner.targetContext.cacheDir,"live-recording-proof.json")
            fun pointJson(points:List<com.xennmap.domain.model.TrackPoint>)=JSONArray().apply { points.forEach { p -> put(JSONObject().put("id",p.id).put("lat",p.latitude).put("lon",p.longitude).put("time",p.timestamp)) } }.toString()
            runBlocking {
                suspend fun await(predicate:suspend ()->Boolean) { withTimeout(90000) { while(!predicate()) delay(200) } }
                await { field(sessions,"initialized") == true }
                await { field(sessions,"appVisible") == true }
                if(stage=="recording-persisted") {
                    val expected=JSONObject(proof.readText());val id=expected.getLong("id")
                    val track=repo.observeTracks().first().single { it.id==id }
                    check(track.name==expected.getString("name") && track.endedAt>0)
                    check(pointJson(repo.points(id))==expected.getString("points"))
                    log("Across-process persistence passed: ${track.name}; ${track.pointCount} points; ${track.distanceMeters} m")
                } else {
                    check(controller!!.state.value is TrackingController.State.Idle) { "Existing recording active; refusing to interrupt it" }
                    val original=repo.observeTracks().first()
                    val originalPoints=original.associate { it.id to repo.points(it.id) }
                    fun places():List<List<String?>> = android.database.sqlite.SQLiteDatabase.openDatabase(runner.targetContext.getDatabasePath("xennmap.db").path,null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db -> db.rawQuery("SELECT * FROM saved_places ORDER BY id",null).use { c -> buildList { while(c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } } }
                    val originalPlaces=places()
                    runner.runOnMainSync { vm.startTracking() }
                    await { controller!!.state.value is TrackingController.State.Recording }
                    val id=(controller!!.state.value as TrackingController.State.Recording).trackId;ownedId=id
                    log("READY for emulator geo fixes; new id=$id")
                    await { repo.points(id).size>=4 }
                    runner.runOnMainSync { vm.pauseTracking() };delay(500)
                    val pausedCount=repo.points(id).size;delay(2000);check(repo.points(id).size==pausedCount)
                    runner.runOnMainSync { vm.resumeTracking() }
                    await { repo.points(id).size>pausedCount }
                    runner.runOnMainSync { vm.stopTracking() }
                    await { repo.observeTracks().first().single { it.id==id }.endedAt>0 }
                    val track=repo.observeTracks().first().single { it.id==id }
                    val points=repo.points(id)
                    check(track.pointCount==points.size && points.size>=5 && track.distanceMeters>200)
                    check(points.map { it.latitude to it.longitude }.distinct().size>=4)
                    val name="XennMap v1.0.5 pinch validation ${System.currentTimeMillis()}"
                    repo.updateTrack(track.copy(name=name))
                    check(repo.observeTracks().first().filter { it.id!=id }==original)
                    check(originalPoints.all { (key,value) -> repo.points(key)==value })
                    check(places()==originalPlaces)
                    proof.writeText(JSONObject().put("id",id).put("name",name).put("points",pointJson(points)).toString())
                    log("Recorded $name; id=$id; ${points.size} points; ${track.distanceMeters} m. Original tracks/points/places unchanged.")
                }
            }
            runner.finish(Activity.RESULT_OK,Bundle().apply { putString("stream","$stage passed\n") })
        } catch(e:Throwable) {
            if(ownedId!=null && (controller?.state?.value as? TrackingController.State.Recording)?.trackId==ownedId) runner.runOnMainSync { controller?.stop() }
            runner.finish(Activity.RESULT_CANCELED,Bundle().apply { putString("stream",e.stackTraceToString()) })
        }
    }
}
