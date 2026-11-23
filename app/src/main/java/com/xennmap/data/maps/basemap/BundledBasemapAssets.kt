package com.xennmap.data.maps.basemap

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** APK assets and the exact checksums expected for the bundled Philippines base map. */
internal class BundledBasemapAssets(private val context: Context) : BasemapAssets {
    data class Entry(val assetPath: String, val bytes: Long, val sha256: String) {
        fun matches(file: File): Boolean = file.isFile && file.length() == bytes &&
            file.inputStream().use { digest(it) } == sha256
    }

    data class Manifest(val version: Int, val database: Entry, val resources: List<Entry>)

    override val manifest: Manifest by lazy {
        val json = context.assets.open(MANIFEST).bufferedReader().use { JSONObject(it.readText()) }
        val database = json.getJSONObject("database").let {
            Entry(it.getString("asset"), it.getLong("bytes"), it.getString("sha256"))
        }
        val resources = json.getJSONArray("resources").let { array ->
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                Entry(item.getString("asset"), item.getLong("bytes"), item.getString("sha256"))
            }
        }
        Manifest(json.getInt("version"), database, resources).also { parsed ->
            require(parsed.database.assetPath == DATABASE_ASSET) { "Unexpected base-map database asset" }
            require(parsed.resources.isNotEmpty()) { "Base-map resource manifest is empty" }
            require((parsed.resources + parsed.database).all { safeAsset(it.assetPath) }) {
                "Unsafe base-map asset path"
            }
        }
    }

    override fun open(entry: Entry): InputStream = context.assets.open(entry.assetPath)

    override val installedFile: File
        get() = File(context.filesDir, "basemap/bundled/philippines.mbtiles")

    override val verificationMarker: File
        get() = File(context.filesDir, "basemap/bundled/philippines.mbtiles.verified")

    private fun safeAsset(path: String): Boolean =
        path.startsWith("basemap/") && ".." !in path && !path.startsWith("/")

    companion object {
        const val MANIFEST = "basemap/manifest.json"
        const val DATABASE_ASSET = "basemap/ph/philippines.mbtiles"

        fun digest(input: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
