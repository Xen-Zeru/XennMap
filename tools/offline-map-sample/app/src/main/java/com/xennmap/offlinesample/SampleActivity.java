package com.xennmap.offlinesample;

import android.app.Activity;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.maplibre.android.MapLibre;
import org.maplibre.android.maps.*;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Throwaway compatibility surface. Not part of the XennMap application. */
public class SampleActivity extends Activity {
    public MapView view;
    public MapLibreMap map;
    public volatile String failure;
    public volatile boolean ready;
    public long provisionMillis;
    private TextView status;
    private static final String ATTRIBUTION = "© OpenStreetMap contributors · ODbL · Geofabrik";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        MapLibre.getInstance(this);
        FrameLayout frame = new FrameLayout(this);
        frame.setOnApplyWindowInsetsListener((v,insets) -> { v.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom()); return insets; });
        view = new MapView(this);
        frame.addView(view);
        status = new TextView(this);
        status.setText("Bundled-map sample · " + ATTRIBUTION);
        status.setTextColor(0xff173847); status.setBackgroundColor(0xeef8fafc);status.setPadding(12,8,12,8);
        frame.addView(status, new FrameLayout.LayoutParams(-1,-2));
        setContentView(frame);
        view.onCreate(state);
        // Automatic local copy only. Never makes a request or uses another app's cache.
        new Thread(() -> {
            long started = android.os.SystemClock.elapsedRealtime();
            try {
                File target = new File(getFilesDir(), "sample.mbtiles");
                if (!target.isFile()) {
                    File partial = new File(getFilesDir(), "sample.mbtiles.partial");
                    try (InputStream in = getAssets().open("sample.mbtiles"); FileOutputStream out = new FileOutputStream(partial)) {
                        byte[] buffer = new byte[131072]; int n;
                        while ((n=in.read(buffer))!=-1) out.write(buffer,0,n);
                        out.getFD().sync();
                    }
                    if (!partial.renameTo(target)) throw new IOException("Cannot finalize sample map");
                }
                provisionMillis = android.os.SystemClock.elapsedRealtime()-started;
                runOnUiThread(() -> view.getMapAsync(m -> { map=m; map.getUiSettings().setLogoEnabled(false); load(false, 12, 9.7502,122.403); }));
            } catch(Exception e) { failure=e.toString();runOnUiThread(() -> status.setText(failure)); }
        }, "sample-local-provision").start();
    }
    public void load(boolean dark, double zoom, double lat, double lon) {
        ready=false;
        try(InputStream in = getAssets().open(dark?"dark.json":"light.json")) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int count; while ((count=in.read(b))!=-1) bytes.write(b,0,count);
            String json = new String(bytes.toByteArray(), StandardCharsets.UTF_8)
                .replace("__LOCAL_MBTILES__", "mbtiles://"+new File(getFilesDir(), "sample.mbtiles").getAbsolutePath());
            map.setCameraPosition(new CameraPosition.Builder().target(new LatLng(lat,lon)).zoom(zoom).build());
            map.setStyle(new Style.Builder().fromJson(json), s -> { ready=true;status.setText((dark?"Dark":"Light")+" · offline feasibility sample · "+ATTRIBUTION); });
        } catch(Exception e) { failure=e.toString(); }
    }
    @Override protected void onStart(){super.onStart();view.onStart();}
    @Override protected void onResume(){super.onResume();view.onResume();}
    @Override protected void onPause(){view.onPause();super.onPause();}
    @Override protected void onStop(){view.onStop();super.onStop();}
    @Override protected void onDestroy(){view.onDestroy();super.onDestroy();}
    @Override public void onLowMemory(){super.onLowMemory();view.onLowMemory();}
}
