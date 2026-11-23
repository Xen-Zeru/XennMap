package com.xennmap.offlinesample;

import android.app.*;
import android.os.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.ConnectivityManager;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.geojson.Feature;
import org.json.*;
import java.io.*;
import java.util.*;

/** Actual native-render checks for the disposable APK; never targets com.xennmap. */
public class SampleCheck extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    @Override public void onStart(){
        File output=new File(getTargetContext().getExternalFilesDir(null),"proof");output.mkdirs();
        try {
            require(getTargetContext().checkSelfPermission("android.permission.INTERNET")!=PackageManager.PERMISSION_GRANTED,"Sample unexpectedly has Internet permission");
            ConnectivityManager cm=getTargetContext().getSystemService(ConnectivityManager.class);
            require(cm.getActiveNetwork()==null,"Android has an active network");
            File nativeCache=new File(getTargetContext().getFilesDir(),"mbgl-offline.db");
            long priorCacheBytes=nativeCache.exists()?nativeCache.length():0;
            SampleActivity a=(SampleActivity)startActivitySync(new Intent(getTargetContext(),SampleActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            long deadline=SystemClock.elapsedRealtime()+60000;
            while(!a.ready && a.failure==null && SystemClock.elapsedRealtime()<deadline)Thread.sleep(100);
            require(a.failure==null && a.ready,"First local style/provision failed: "+a.failure);
            JSONArray rows=new JSONArray();
            String[] names={"sipalay","bantayan","cebu","manila","batanes","palawan","eastern-visayas","mindanao","pagasa","scarborough","panguan","mavulis"};
            double[][] coords={{9.7502,122.403},{11.165,123.724},{10.296,123.904},{14.5995,120.9842},{20.451,121.969},{9.7392,118.7353},{11.244,125.0037},{7.0731,125.6128},{11.0528,114.2831},{15.1833,117.7667},{4.71056,119.03139},{21.11306,121.95167}};
            for(boolean dark:new boolean[]{false,true}) {
                runOnMainSync(()->a.load(dark,6,12,122));
                deadline=SystemClock.elapsedRealtime()+15000;while(!a.ready&&a.failure==null&&SystemClock.elapsedRealtime()<deadline)Thread.sleep(50);
                require(a.ready&&a.failure==null,"Offline theme load failed");
                for(int i=0;i<names.length;i++)for(double zoom:(i<8?new double[]{6,9,12,16}:new double[]{12,16})){
                    int index=i;
                    runOnMainSync(()->a.map.setCameraPosition(new CameraPosition.Builder().target(new LatLng(coords[index][0],coords[index][1])).zoom(zoom).build()));
                    Thread.sleep(1800);
                    JSONObject row=new JSONObject();
                    runOnMainSync(()->{
                        try {
                            CameraPosition c=a.map.getCameraPosition();require(Math.abs(c.zoom-zoom)<.001,"Camera mismatch");
                            RectF rect=new RectF(0,0,a.view.getWidth(),a.view.getHeight());
                            List<Feature> places=a.map.queryRenderedFeatures(rect,"places");JSONArray labels=new JSONArray();for(Feature f:places)labels.put(f.properties());
                            row.put("theme",dark?"Dark":"Light").put("name",names[index]).put("latitude",coords[index][0]).put("longitude",coords[index][1]).put("zoom",c.zoom)
                                .put("ocean",a.map.queryRenderedFeatures(rect,"ocean").size()).put("roads",a.map.queryRenderedFeatures(rect,"streets").size())
                                .put("places",places.size()).put("placeProperties",labels).put("buildings",a.map.queryRenderedFeatures(rect,"buildings").size())
                                .put("piers",a.map.queryRenderedFeatures(rect,"piers","pier-areas").size()).put("ports",a.map.queryRenderedFeatures(rect,"ports").size())
                                .put("waterNames",a.map.queryRenderedFeatures(rect,"water-names").size());
                        }catch(Exception e){throw new RuntimeException(e);}
                    });
                    require(cm.getActiveNetwork()==null,"Network appeared during offline test");
                    Bitmap bitmap=getUiAutomation().takeScreenshot();try(FileOutputStream f=new FileOutputStream(new File(output,(dark?"Dark":"Light")+"-"+names[i]+"-z"+zoom+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,f);}bitmap.recycle();
                    rows.put(row);try(FileWriter f=new FileWriter(new File(output,"results.json"))){f.write(rows.toString(2));}
                    Bundle status=new Bundle();status.putString("stream",row.toString()+"\n");sendStatus(0,status);
                }
            }
            JSONObject meta=new JSONObject().put("api",Build.VERSION.SDK_INT).put("internetPermission",false).put("activeNetwork",false).put("cacheBytesBeforeActivity",priorCacheBytes).put("provisionMillis",a.provisionMillis).put("mapBytes",new File(getTargetContext().getFilesDir(),"sample.mbtiles").length()).put("poses",rows.length());
            try(FileWriter f=new FileWriter(new File(output,"conditions.json"))){f.write(meta.toString(2));}
            Bundle b=new Bundle();b.putString("stream","Sample offline matrix completed "+meta+"\n");finish(Activity.RESULT_OK,b);
        }catch(Throwable e){Bundle b=new Bundle();b.putString("stream",e.toString()+"\n");finish(Activity.RESULT_CANCELED,b);}
    }
}
