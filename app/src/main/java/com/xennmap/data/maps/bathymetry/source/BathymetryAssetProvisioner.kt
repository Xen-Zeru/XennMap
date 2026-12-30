package com.xennmap.data.maps.bathymetry.source

import android.content.Context
import android.system.Os
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/** Repairs only bundled GEBCO files. Existing files remain in place until a verified copy is ready. */
class BathymetryAssetProvisioner(
    private val context: Context,
    private val openAsset: (String) -> InputStream = { context.assets.open(it) },
) {
    private val bundled = BundledBathymetryAssets(context)
    private val lock = Any()
    private val _isProvisioned = MutableStateFlow(false)
    val isProvisioned = _isProvisioned.asStateFlow()

    // Validation and copying run off the main thread, including on an already-provisioned launch.
    suspend fun provision(): Boolean = withContext(Dispatchers.IO) { provisionBlocking() }

    fun isProvisioned(): Boolean = synchronized(lock) {
        runCatching { bundled.entries.all { it.matches(BundledBathymetryAssets.installedFile(context, it.path)) } }
            .getOrDefault(false)
    }

    fun provisionBlocking(): Boolean = synchronized(lock) {
        try {
            // Grids are independent of the raster: an unavailable overlay must not prevent queries.
            var complete = true
            val stamps = readStamps()
            val verified = HashMap<String, String>()
            bundled.entries.forEach { entry ->
                try {
                    val destination = BundledBathymetryAssets.installedFile(context, entry.path)
                    // Files fully hashed on an earlier launch and untouched since (same size and
                    // mtime) are trusted; only new, changed or unstamped files are re-hashed.
                    val stamp = stampFor(entry, destination)
                    if (stamps[entry.path] != stamp) {
                        if (!entry.matches(destination)) copyVerified(entry, destination)
                    }
                    verified[entry.path] = stampFor(entry, destination)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    complete = false
                    Log.e("XennMap/Bathymetry", "Provisioning failed: ${entry.path}", error)
                }
            }
            // Rewrite only on change, so a clean launch leaves every bundled file untouched.
            if (verified != stamps) writeStamps(verified)
            _isProvisioned.value = complete
            Log.i("XennMap/Bathymetry", "Bundled GEBCO provisioning complete=$complete")
            complete
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("XennMap/Bathymetry", "Cannot provision bundled GEBCO assets", error)
            false
        }
    }

    private val stampFile: File get() = File(context.filesDir, "bathymetry/bundled/.verified")

    private fun stampFor(entry: BundledBathymetryAssets.Entry, file: File): String =
        "${entry.sha256}:${file.length()}:${file.lastModified()}"

    private fun readStamps(): Map<String, String> = try {
        stampFile.takeIf { it.isFile }?.readLines()?.mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab > 0) line.substring(0, tab) to line.substring(tab + 1) else null
        }?.toMap().orEmpty()
    } catch (_: Exception) { emptyMap() }

    private fun writeStamps(stamps: Map<String, String>) {
        try {
            val parent = stampFile.parentFile ?: return
            check(parent.isDirectory || parent.mkdirs())
            val staging = File(parent, stampFile.name + ".provisioning")
            try {
                staging.writeText(stamps.entries.joinToString("\n") { "${it.key}\t${it.value}" })
                Os.rename(staging.absolutePath, stampFile.absolutePath)
            } finally { staging.delete() }
        } catch (error: Exception) {
            Log.w("XennMap/Bathymetry", "Could not write verification stamps", error)
        }
    }

    private fun copyVerified(entry: BundledBathymetryAssets.Entry, destination: File) {
        check(destination.parentFile!!.isDirectory || destination.parentFile!!.mkdirs())
        // A fixed staging name allows a later launch to replace an interrupted copy safely.
        val staging = File(destination.parentFile, destination.name + ".provisioning")
        try {
            openAsset(entry.path).use { input ->
                FileOutputStream(staging).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            check(entry.matches(staging)) { "Bundled asset checksum mismatch: ${entry.path}" }
            // Same-filesystem rename is atomic. Readers see either the old or the verified new file.
            Os.rename(staging.absolutePath, destination.absolutePath)
        } finally {
            staging.delete() // Only this provisioner's temporary file, never the destination.
        }
    }
}
