package com.xennmap.presentation.map

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.Toast
import org.maplibre.android.maps.AttributionDialogManager
import org.maplibre.android.maps.MapLibreMap

/** Credits for the bundled database, whose original metadata is plain text. */
internal class OfflineMapAttribution(
    private val context: Context,
    map: MapLibreMap,
) : AttributionDialogManager(context, map) {
    override fun onClick(view: View) {
        val credits = listOf(
            "© OpenStreetMap contributors" to "https://www.openstreetmap.org/copyright",
            "ODbL 1.0" to "https://opendatacommons.org/licenses/odbl/1-0/",
            "MapLibre" to "https://maplibre.org/",
            "Shortbread schema (CC0)" to "https://shortbread.geofabrik.de/",
        )
        AlertDialog.Builder(context)
            .setTitle("Map attribution")
            .setItems(credits.map { it.first }.toTypedArray()) { _, which ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(credits[which].second)))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No browser available to open this link", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
