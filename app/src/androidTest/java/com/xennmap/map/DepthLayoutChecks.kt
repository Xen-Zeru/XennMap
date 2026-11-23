package com.xennmap.map

import android.app.*
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import com.xennmap.testing.FixtureActivity
import com.xennmap.domain.model.*
import com.xennmap.presentation.map.*
import com.xennmap.ui.theme.XennTheme

/** Isolated presentation fixtures; never substitute values in the production reader. */
class DepthLayoutChecks(private val runner: Instrumentation) {
    fun run() {
        try {
            val activity=runner.startActivitySync(Intent(runner.targetContext,FixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as FixtureActivity
            val fixed=GpsState(GpsFix(11.19,123.86,5f,0f,0f,1L),GpsSignalState.GOOD,isStarted=true)
            fun texts(node:AccessibilityNodeInfo?):List<String> = if(node==null) emptyList() else listOfNotNull(node.text?.toString(),node.contentDescription?.toString())+(0 until node.childCount).flatMap{texts(node.getChild(it))}
            fun snapshot():List<String> { if(android.os.Build.VERSION.SDK_INT>=33) runner.uiAutomation.clearCache();return texts(runner.uiAutomation.rootInActiveWindow) }
            for(dark in listOf(false,true)) for(collapsed in listOf(false,true)) {
                for(state in listOf(ChartedDepthState(meters=107.0),ChartedDepthState(status="Loading charted depth…"),ChartedDepthState(),ChartedDepthState(status="Land / zero elevation — no water depth"),ChartedDepthState(status="Outside chart coverage"),ChartedDepthState(status="No data at this point"),ChartedDepthState(status="Depth query failed — move or reselect to retry"))) {
                    runner.runOnMainSync { activity.setContent { XennTheme(darkTheme=dark) {
                        LocationCard(gps=if(state.status=="GPS position unavailable") GpsState() else fixed,
                            distanceUnit=DistanceUnit.KILOMETERS,speedUnit=SpeedUnit.KNOTS,reading=state,depthUnit=DepthUnit.METERS,
                            collapsed=collapsed,onToggleCollapse={},onMarkLocation={})
                    } } }
                    runner.waitForIdleSync(); Thread.sleep(600)
                    var actual=snapshot()
                    repeat(50) {
                        val ready=if(collapsed) "CURRENT LOCATION" in actual && "Depth" !in actual
                            else "Depth" in actual && (if(state.meters!=null) "107 m" else state.status) in actual
                        if(!ready) { Thread.sleep(100);actual=snapshot() }
                    }
                    check("About charted depth" !in actual)
                    if(collapsed) check("Depth" !in actual && "About charted depth" !in actual && "107 m" !in actual)
                    else {
                        check(actual.count{it=="Depth"}==1 && actual.count{it=="GEBCO chart data"}==1) { "dark=$dark collapsed=$collapsed state=$state actual=$actual" }
                        check((if(state.meters!=null) "107 m" else state.status) in actual) {actual.toString()}
                    }
                }
            }
            runner.finish(Activity.RESULT_OK,Bundle().apply{putString("stream","28 depth-row state/theme/collapse fixtures passed\n")})
        } catch(e:Throwable) {runner.finish(Activity.RESULT_CANCELED,Bundle().apply{putString("stream",e.stackTraceToString())})}
    }
}
