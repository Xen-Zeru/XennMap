package com.xennmap.data.maps.bathymetry.source

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** The prepared APK's exact GEBCO files; never accepts a count/size-only completion marker. */
internal class BundledBathymetryAssets(private val context: Context) {
    data class Entry(val path: String, val bytes: Long, val sha256: String) {
        fun matches(file: File): Boolean = file.isFile && file.length() == bytes &&
            file.inputStream().use { digest(it) } == sha256

        fun matches(data: ByteArray): Boolean = data.size.toLong() == bytes &&
            digest(data.inputStream()) == sha256
    }

    val entries: List<Entry> by lazy {
        val json = context.assets.open("bathymetry/bundled_manifest.json").bufferedReader().use {
            JSONObject(it.readText()).getJSONArray("files")
        }
        (0 until json.length()).map { index ->
            val item = json.getJSONObject(index)
            Entry(item.getString("path"), item.getLong("bytes"), item.getString("sha256"))
        }.also { entries ->
            require(entries.size == 199 && entries.map { it.path }.distinct().size == 199)
            require(entries.all { it.path.startsWith("bathymetry/") && ".." !in it.path })
        }
    }

    companion object {
        // Download workers own the legacy paths. Never overwrite a user's package to repair the APK bundle.
        fun installedFile(context: Context, assetPath: String): File =
            File(context.filesDir, "bathymetry/bundled/${assetPath.removePrefix("bathymetry/")}")

        private fun digest(input: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
