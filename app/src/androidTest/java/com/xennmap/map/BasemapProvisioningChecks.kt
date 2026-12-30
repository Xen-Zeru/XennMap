package com.xennmap.map

import android.app.Activity
import android.app.Instrumentation
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import com.xennmap.data.maps.basemap.AndroidBasemapDatabaseValidator
import com.xennmap.data.maps.basemap.BasemapAssetProvisioner
import com.xennmap.data.maps.basemap.BasemapAssets
import com.xennmap.data.maps.basemap.BasemapStatus
import com.xennmap.data.maps.basemap.BasemapReaderCoordinator
import com.xennmap.data.maps.basemap.BundledBasemapAssets
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/** Production-asset-independent corruption/recovery checks for the offline base map. */
class BasemapProvisioningChecks(private val instrumentation: Instrumentation) {

    fun run() {
        val root = File(instrumentation.targetContext.cacheDir, "basemap-test-${System.nanoTime()}").apply {
            check(mkdirs()) { "Cannot create isolated basemap fixture: $this" }
        }
        val tests = listOf<Pair<String, () -> Unit>>(
            "sameSizeCorruptionWithIntactMarkerRecovers" to { sameSizeCorruption(root) },
            "sameSizeTruncatedAndMissingMapsRecover" to { truncatedAndMissing(root) },
            "invalidSqliteAndMissingMbtilesStructureFailSafely" to { invalidStructures(root) },
            "interruptedStagingAndInsufficientStorageDoNotBecomeReady" to { interruptedAndStorage(root) },
            "readerReleaseIsAcknowledgedBeforeCopyAndFailurePreservesFile" to { readerCoordination(root) },
            "openDatabaseDescriptorPreventsReplacement" to { openReader(root) },
            "validMapIsNotRewrittenAndSurvivesRestart" to { validMapAndRestart(root) },
        )
        var failures = 0
        tests.forEachIndexed { index, (name, test) ->
            val status = Bundle().apply {
                putString("id", "InstrumentationTestRunner")
                putString("class", instrumentation.javaClass.name)
                putString("test", name)
                putInt("numtests", tests.size)
                putInt("current", index + 1)
            }
            instrumentation.sendStatus(1, status)
            try {
                test()
                instrumentation.sendStatus(0, status)
            } catch (error: Throwable) {
                failures++
                status.putString("stack", error.stackTraceToString())
                instrumentation.sendStatus(-2, status)
            }
        }
        root.deleteRecursively()
        instrumentation.finish(
            if (failures == 0) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply {
                putString("stream", "Basemap regression tests: ${tests.size - failures}/${tests.size} passed\n")
            },
        )
    }

    private fun sameSizeCorruption(root: File) {
        val fixture = Fixture(root, "same-size").apply { writeValidAsset(); provision() }
        val file = fixture.assets.installedFile
        val before = file.readBytes()
        val markerBefore = fixture.assets.verificationMarker.readText()
        check(file.length() == fixture.assets.manifest.database.bytes)
        Thread.sleep(1_100)
        RandomAccessFile(file, "rw").use { random ->
            random.seek(0)
            random.write(ByteArray(4096) { 0xA5.toByte() })
        }
        check(file.length() == fixture.assets.manifest.database.bytes) { "Corruption must preserve size" }
        check(fixture.assets.verificationMarker.readText() == markerBefore) { "Corruption must preserve marker" }
        check(before.isNotEmpty())
        fixture.provision()
        check(file.inputStream().use { BundledBasemapAssets.digest(it) } == fixture.assets.manifest.database.sha256) {
            "Recovered map checksum mismatch"
        }
        check(fixture.provisioner.copyCount == 2) { "Expected initial copy plus one recovery copy" }
        check(fixture.assets.verificationMarker.readText() == markerBefore)
    }

    private fun truncatedAndMissing(root: File) {
        val fixture = Fixture(root, "truncated").apply { writeValidAsset(); provision() }
        val file = fixture.assets.installedFile
        val expected = fixture.assets.manifest.database.sha256
        Thread.sleep(1_100)
        RandomAccessFile(file, "rw").use { it.setLength(128) }
        fixture.provision()
        check(file.length() == fixture.assets.manifest.database.bytes)
        check(file.inputStream().use { BundledBasemapAssets.digest(it) } == expected)
        Thread.sleep(1_100)
        check(file.delete())
        fixture.provision()
        check(file.isFile && file.inputStream().use { BundledBasemapAssets.digest(it) } == expected)
        check(!File(file.parentFile, file.name + ".provisioning").exists())
    }

    private fun invalidStructures(root: File) {
        val invalid = Fixture(root, "invalid-sqlite")
        invalid.assetFile.writeBytes(ByteArray(2048) { 0xA5.toByte() })
        invalid.provision(expectReady = false)
        check(invalid.provisioner.status.value is BasemapStatus.Failed)
        check(!invalid.assets.installedFile.exists()) { "Invalid SQLite must never become the installed map" }
        check(!File(invalid.assets.installedFile.parentFile, invalid.assets.installedFile.name + ".provisioning").exists())

        val missing = Fixture(root, "missing-tiles")
        createMetadataOnlyDatabase(missing.assetFile)
        missing.provision(expectReady = false)
        check(missing.provisioner.status.value is BasemapStatus.Failed)
        check(!missing.assets.installedFile.exists())
    }

    private fun interruptedAndStorage(root: File) {
        val fixture = Fixture(root, "storage").apply { writeValidAsset(); provision() }
        val file = fixture.assets.installedFile
        val damaged = ByteArray(file.length().toInt()) { 0x5A }
        // API 26 File.lastModified() has second-level precision. Advance it,
        // as the other mutation fixtures do, before exercising the I/O failure.
        Thread.sleep(1_100)
        file.writeBytes(damaged)
        File(file.parentFile, file.name + ".provisioning").writeText("interrupted recovery")
        val unrelated = File(root, "user-data-keep.txt").apply { writeText("keep me") }
        fixture.assets.failOpen = true
        fixture.provision(expectReady = false)
        check(fixture.provisioner.status.value is BasemapStatus.Failed)
        check((fixture.provisioner.status.value as BasemapStatus.Failed).message.contains("storage", ignoreCase = true))
        check(file.readBytes().contentEquals(damaged)) { "Failed recovery must preserve the previous destination" }
        check(!File(file.parentFile, file.name + ".provisioning").exists())
        check(unrelated.readText() == "keep me")
        fixture.assets.failOpen = false
        fixture.provision()
        check(file.inputStream().use { BundledBasemapAssets.digest(it) } == fixture.assets.manifest.database.sha256)
        check(unrelated.readText() == "keep me")
    }

    private fun readerCoordination(root: File) {
        val fixture = Fixture(root, "readers").apply { writeValidAsset(); provision() }
        val file = fixture.assets.installedFile
        Thread.sleep(1_100)
        file.writeBytes(ByteArray(file.length().toInt()) { 0x5A })
        var acknowledged = false
        val owner = Any()
        fixture.provisioner.readers.register(owner) {
            check(fixture.provisioner.copyCount == 1) { "Copy started before native release" }
            kotlinx.coroutines.delay(50)
            acknowledged = true
            throw IOException("injected native reader release failure")
        }
        fixture.provision(expectReady = false)
        check(acknowledged)
        check(fixture.provisioner.copyCount == 1)
        check(file.readBytes().all { it == 0x5A.toByte() })
        fixture.provisioner.readers.unregister(owner)
        fixture.provision()
        check(fixture.provisioner.copyCount == 2)
    }

    private fun openReader(root: File) {
        val fixture = Fixture(root, "open-reader", BasemapReaderCoordinator(250)).apply {
            writeValidAsset(); provision()
        }
        Thread.sleep(1_100)
        val file = fixture.assets.installedFile
        file.writeBytes(ByteArray(file.length().toInt()) { 0x5A })
        file.inputStream().use {
            fixture.provision(expectReady = false)
            check(fixture.provisioner.copyCount == 1) { "An open database descriptor allowed replacement" }
        }
        fixture.provision()
        check(fixture.provisioner.copyCount == 2)
    }

    private fun validMapAndRestart(root: File) {
        val fixture = Fixture(root, "valid").apply { writeValidAsset(); provision() }
        val file = fixture.assets.installedFile
        val modified = file.lastModified()
        val hashes = fixture.provisioner.hashCount
        val copies = fixture.provisioner.copyCount
        fixture.provision()
        check(fixture.provisioner.hashCount == hashes) { "Same-process provision must use the validation cache" }
        check(fixture.provisioner.copyCount == copies)
        check(file.lastModified() == modified)
        val restarted = BasemapAssetProvisioner(fixture.assets, AndroidBasemapDatabaseValidator())
        runBlocking { check(restarted.provision()) }
        check(restarted.status.value is BasemapStatus.Ready)
        check(restarted.hashCount == 0) { "An untouched, stamped map must not be re-hashed on a new process" }
        check(restarted.copyCount == 0) { "A valid existing map must not be copied again" }
        check(restarted.lastValidationMillis >= 0)
        // Without the verification stamp a new process falls back to one full hash.
        check(File(fixture.assets.verificationMarker.parentFile, fixture.assets.verificationMarker.name + ".stamp").delete())
        val unstamped = BasemapAssetProvisioner(fixture.assets, AndroidBasemapDatabaseValidator())
        runBlocking { check(unstamped.provision()) }
        check(unstamped.hashCount == 1) { "A new process without a stamp must hash the existing map once" }
        check(unstamped.copyCount == 0)
    }

    private inner class Fixture(root: File, name: String, readers: BasemapReaderCoordinator = BasemapReaderCoordinator()) {
        val dir = File(root, name).apply { check(mkdirs()) }
        val assetFile = File(dir, "asset.mbtiles")
        val assets = FakeAssets(assetFile, File(dir, "files"))
        val provisioner = BasemapAssetProvisioner(assets, AndroidBasemapDatabaseValidator(), readers)

        fun writeValidAsset() = createValidDatabase(assetFile)

        fun provision(expectReady: Boolean = true) {
            check(runBlocking { provisioner.provision() } == expectReady) {
                "Unexpected provision result: ${provisioner.status.value}"
            }
            if (expectReady) check(provisioner.status.value is BasemapStatus.Ready)
        }
    }
}

private class FakeAssets(
    val assetFile: File,
    private val root: File,
) : BasemapAssets {
    @Volatile var failOpen = false

    override val installedFile: File
        get() = File(root, "basemap/bundled/philippines.mbtiles")

    override val verificationMarker: File
        get() = File(root, "basemap/bundled/philippines.mbtiles.verified")

    override val manifest: BundledBasemapAssets.Manifest
        get() = BundledBasemapAssets.Manifest(
            version = 1,
            database = BundledBasemapAssets.Entry(
                "basemap/ph/philippines.mbtiles",
                assetFile.length(),
                BundledBasemapAssets.digest(assetFile.inputStream()),
            ),
            resources = listOf(BundledBasemapAssets.Entry("basemap/styles/light.json", 0, "0")),
        )

    override fun open(entry: BundledBasemapAssets.Entry): InputStream {
        if (failOpen) throw IOException("injected ENOSPC while copying bundled base map")
        return ByteArrayInputStream(assetFile.readBytes())
    }
}

private fun createValidDatabase(file: File) {
    file.parentFile?.mkdirs()
    file.delete()
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
        db.execSQL("CREATE TABLE metadata (name TEXT, value TEXT)")
        db.execSQL("INSERT INTO metadata VALUES ('format','pbf')")
        db.execSQL("INSERT INTO metadata VALUES ('minzoom','0')")
        db.execSQL("INSERT INTO metadata VALUES ('maxzoom','14')")
        db.execSQL("INSERT INTO metadata VALUES ('bounds','110,3,130,23')")
        db.execSQL(
            "CREATE TABLE tiles_shallow (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)",
        )
        db.execSQL(
            "CREATE TABLE tiles_data (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)",
        )
        db.execSQL(
            "CREATE VIEW tiles AS SELECT zoom_level,tile_column,tile_row,tile_data FROM tiles_shallow " +
                "UNION ALL SELECT zoom_level,tile_column,tile_row,tile_data FROM tiles_data",
        )
        db.execSQL("INSERT INTO tiles_shallow VALUES (0,0,0,x'1f8b0800000000000003')")
    }
}

private fun createMetadataOnlyDatabase(file: File) {
    file.parentFile?.mkdirs()
    file.delete()
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
        db.execSQL("CREATE TABLE metadata (name TEXT, value TEXT)")
        db.execSQL("INSERT INTO metadata VALUES ('format','pbf')")
    }
}
