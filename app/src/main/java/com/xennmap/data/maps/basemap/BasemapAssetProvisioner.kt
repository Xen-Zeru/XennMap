package com.xennmap.data.maps.basemap

import android.content.Context
import android.system.Os
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Copies and verifies the bundled base map, replacing only invalid local copies. */
@Singleton
class BasemapAssetProvisioner internal constructor(
    private val assets: BasemapAssets,
    private val databaseValidator: BasemapDatabaseValidator,
    val readers: BasemapReaderCoordinator = BasemapReaderCoordinator(),
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(BundledBasemapAssets(context), AndroidBasemapDatabaseValidator())

    private val lock = Mutex()
    private val _status = MutableStateFlow<BasemapStatus>(BasemapStatus.Idle)
    val status = _status.asStateFlow()

    val installedFile: File get() = assets.installedFile

    private data class ValidatedSnapshot(
        val bytes: Long,
        val lastModified: Long,
        val marker: String,
    )

    @Volatile private var validated: ValidatedSnapshot? = null

    @Volatile internal var hashCount: Int = 0
    @Volatile internal var databaseCheckCount: Int = 0
    @Volatile internal var copyCount: Int = 0
    @Volatile internal var lastValidationMillis: Long = 0
    @Volatile internal var lastRecoveryMillis: Long = 0

    suspend fun provision(): Boolean = withContext(Dispatchers.IO) { provisionBlocking() }

    private suspend fun provisionBlocking(): Boolean = lock.withLock {
        val manifest = try {
            assets.manifest
        } catch (error: Exception) {
            Log.e("XennMap/Basemap", "Invalid bundled base-map manifest", error)
            _status.value = BasemapStatus.Failed("The bundled map manifest is invalid.")
            return@withLock false
        }
        val destination = assets.installedFile
        val expectedMarker = markerValue(manifest)
        if (isCached(destination, expectedMarker)) {
            _status.value = BasemapStatus.Ready
            Log.i("XennMap/Basemap", "Bundled base map already validated (${destination.length()} bytes)")
            return@withLock true
        }

        // Cold start: a map fully verified earlier and untouched since (same size and
        // modification time) is trusted without re-hashing ~540 MB on every launch.
        if (trustsVerificationStamp(destination, expectedMarker)) {
            cacheValidated(destination, expectedMarker)
            _status.value = BasemapStatus.Ready
            Log.i("XennMap/Basemap", "Bundled base map trusted from verification stamp (${destination.length()} bytes)")
            return@withLock true
        }

        _status.value = BasemapStatus.Provisioning
        try {
            if (validateInstalled(manifest, destination, expectedMarker)) {
                cacheValidated(destination, expectedMarker)
                _status.value = BasemapStatus.Ready
                Log.i(
                    "XennMap/Basemap",
                    "Bundled base map validated (${destination.length()} bytes, " +
                        "hash=${hashCount}, sqlite=${databaseCheckCount}, ${lastValidationMillis} ms)",
                )
                true
            } else {
                Log.w("XennMap/Basemap", "Local base map is missing, truncated, or corrupt; recovering from bundled asset")
                readers.releaseBeforeReplacement(destination)
                recoverVerified(manifest, destination, expectedMarker)
                cacheValidated(destination, expectedMarker)
                _status.value = BasemapStatus.Ready
                Log.i(
                    "XennMap/Basemap",
                    "Bundled base map recovered (${destination.length()} bytes, ${lastRecoveryMillis} ms)",
                )
                true
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            validated = null
            Log.e("XennMap/Basemap", "Cannot prepare bundled base map", error)
            _status.value = BasemapStatus.Failed(failureMessage(error))
            false
        }
    }

    /** Cheap in-process check: a full hash is not repeated for every ViewModel or map update. */
    private fun isCached(destination: File, expectedMarker: String): Boolean {
        val snapshot = validated ?: return false
        val entry = assets.manifest.database
        if (!destination.isFile || destination.length() != entry.bytes || destination.lastModified() != snapshot.lastModified) {
            validated = null
            return false
        }
        val marker = readMarker()
        if (marker != expectedMarker || marker != snapshot.marker) {
            validated = null
            return false
        }
        return true
    }

    private fun validateInstalled(
        manifest: BundledBasemapAssets.Manifest,
        destination: File,
        expectedMarker: String,
    ): Boolean {
        val entry = manifest.database
        if (!destination.isFile || destination.length() != entry.bytes) return false
        val started = System.nanoTime()
        val digest = hash(destination)
        if (digest != entry.sha256) {
            lastValidationMillis = (System.nanoTime() - started) / 1_000_000
            Log.w("XennMap/Basemap", "Base-map checksum mismatch: expected ${entry.sha256}, found $digest")
            return false
        }
        try {
            databaseCheckCount++
            databaseValidator.validate(destination)
        } catch (error: Exception) {
            lastValidationMillis = (System.nanoTime() - started) / 1_000_000
            Log.w("XennMap/Basemap", "Base-map SQLite/MBTiles validation failed", error)
            return false
        }
        lastValidationMillis = (System.nanoTime() - started) / 1_000_000
        writeMarkerBestEffort(expectedMarker)
        writeStampBestEffort(destination)
        return true
    }

    private fun recoverVerified(
        manifest: BundledBasemapAssets.Manifest,
        destination: File,
        expectedMarker: String,
    ) {
        val entry = manifest.database
        val parent = destination.parentFile ?: error("Base-map directory unavailable")
        check(parent.isDirectory || parent.mkdirs()) { "Cannot create base-map directory" }
        val staging = File(parent, destination.name + ".provisioning")
        val started = System.nanoTime()
        try {
            staging.delete()
            val free = parent.usableSpace
            if (free < entry.bytes) {
                throw BasemapStorageException(
                    "Not enough free storage to prepare the offline map " +
                        "(${free / (1024 * 1024)} MB available, ${entry.bytes / (1024 * 1024)} MB required).",
                )
            }
            copyCount++
            assets.open(entry).use { input ->
                FileOutputStream(staging).use { output ->
                    input.copyTo(output, 1024 * 1024)
                    output.fd.sync()
                }
            }
            check(staging.length() == entry.bytes) { "Bundled base-map staging size mismatch" }
            val digest = hash(staging)
            check(digest == entry.sha256) { "Bundled base-map database checksum mismatch" }
            databaseCheckCount++
            databaseValidator.validate(staging)
            lastRecoveryMillis = (System.nanoTime() - started) / 1_000_000
            // Atomic within the same directory. If this throws, the previous destination is untouched.
            Log.i("XennMap/Basemap", "Replacing validated base map after reader release")
            Os.rename(staging.absolutePath, destination.absolutePath)
            writeMarkerBestEffort(expectedMarker)
            writeStampBestEffort(destination)
        } finally {
            staging.delete()
        }
    }

    private fun cacheValidated(destination: File, expectedMarker: String) {
        validated = ValidatedSnapshot(destination.length(), destination.lastModified(), expectedMarker)
    }

    private fun hash(file: File): String {
        hashCount++
        return file.inputStream().use { BundledBasemapAssets.digest(it) }
    }

    private fun markerValue(manifest: BundledBasemapAssets.Manifest): String =
        "${manifest.version}:${manifest.database.sha256}:${manifest.database.bytes}"

    private fun readMarker(): String = try {
        assets.verificationMarker.takeIf { it.isFile }?.readText()?.trim().orEmpty()
    } catch (_: Exception) {
        ""
    }

    private fun writeMarkerBestEffort(value: String) {
        try {
            writeMarker(value)
        } catch (error: Exception) {
            Log.w("XennMap/Basemap", "Could not update base-map verification marker", error)
        }
    }

    private fun writeMarker(value: String) {
        val marker = assets.verificationMarker
        val parent = marker.parentFile ?: return
        check(parent.isDirectory || parent.mkdirs())
        val staging = File(parent, marker.name + ".provisioning")
        try {
            staging.writeText(value)
            Os.rename(staging.absolutePath, marker.absolutePath)
        } finally {
            staging.delete()
        }
    }

    /** Size + mtime of the file at its last full verification, kept beside the marker. */
    private val verificationStamp: File
        get() = File(assets.verificationMarker.parentFile, assets.verificationMarker.name + ".stamp")

    private fun trustsVerificationStamp(destination: File, expectedMarker: String): Boolean = try {
        val parts = verificationStamp.takeIf { it.isFile }?.readText()?.trim()?.split(':').orEmpty()
        val verifiedAt = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        readMarker() == expectedMarker && parts.size == 3 &&
            destination.isFile && destination.length() == assets.manifest.database.bytes &&
            parts[0].toLongOrNull() == destination.length() && parts[1].toLongOrNull() == destination.lastModified() &&
            System.currentTimeMillis() - verifiedAt in 0..STAMP_MAX_AGE_MILLIS
    } catch (_: Exception) {
        false
    }

    private fun writeStampBestEffort(destination: File) {
        try {
            val stamp = verificationStamp
            val staging = File(stamp.parentFile, stamp.name + ".provisioning")
            try {
                staging.writeText("${destination.length()}:${destination.lastModified()}:${System.currentTimeMillis()}")
                Os.rename(staging.absolutePath, stamp.absolutePath)
            } finally {
                staging.delete()
            }
        } catch (error: Exception) {
            Log.w("XennMap/Basemap", "Could not update base-map verification stamp", error)
        }
    }

    private fun failureMessage(error: Exception): String = when {
        error is BasemapStorageException -> error.message ?: "Not enough free storage to prepare the offline map."
        error.message?.contains("ENOSPC", ignoreCase = true) == true ->
            "Not enough free storage to prepare the offline map."
        else -> error.message ?: "The offline map could not be prepared."
    }
}

/** A full re-verification still happens at least monthly. */
private const val STAMP_MAX_AGE_MILLIS = 30L * 24 * 60 * 60 * 1000

private class BasemapStorageException(message: String) : IOException(message)
