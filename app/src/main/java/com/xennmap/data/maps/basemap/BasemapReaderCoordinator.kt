package com.xennmap.data.maps.basemap

import android.util.Log
import android.system.Os
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException

/** Serializes database replacement with explicit native-style release acknowledgements. */
class BasemapReaderCoordinator internal constructor(private val releaseTimeoutMillis: Long = 15_000) {
    private val readers = linkedMapOf<Any, suspend () -> Unit>()

    /** Called on the main thread for the lifetime of a local MapView. */
    fun register(owner: Any, release: suspend () -> Unit) { readers[owner] = release }
    fun unregister(owner: Any) { readers.remove(owner) }

    suspend fun releaseBeforeReplacement(database: File) = withContext(Dispatchers.Main.immediate) {
        try {
            withTimeout(releaseTimeoutMillis) {
                readers.values.toList().forEach { it() }
                // Style callbacks acknowledge removal; also wait for asynchronous native
                // workers to close their actual SQLite descriptors before the rename.
                while (withContext(Dispatchers.IO) { hasOpenReader(database) }) delay(25)
            }
        } catch (error: TimeoutCancellationException) {
            throw IOException("Restart XennMap to repair the offline map; a native map reader is still open.", error)
        }
        Log.i("XennMap/Basemap", "Native reader release acknowledged (${readers.size} map views, zero database descriptors)")
    }
    private fun hasOpenReader(database: File): Boolean {
        val path = database.canonicalPath
        val descriptors = File("/proc/self/fd").listFiles()
            ?: throw IOException("Cannot verify offline map reader closure.")
        return descriptors.any { descriptor ->
            val target = try { Os.readlink(descriptor.absolutePath) } catch (_: Exception) { null }
            target == path || target == "$path (deleted)"
        }
    }
}
