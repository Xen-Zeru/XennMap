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
        _isProvisioned.value = false
        try {
            // Grids are independent of the raster: an unavailable overlay must not prevent queries.
            var complete = true
            bundled.entries.forEach { entry ->
                try {
                    val destination = BundledBathymetryAssets.installedFile(context, entry.path)
                    if (!entry.matches(destination)) copyVerified(entry, destination)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    complete = false
                    Log.e("XennMap/Bathymetry", "Provisioning failed: ${entry.path}", error)
                }
            }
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
