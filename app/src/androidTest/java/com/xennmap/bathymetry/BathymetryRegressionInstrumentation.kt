package com.xennmap.bathymetry

import android.app.Activity
import android.app.Instrumentation
import android.content.ContextWrapper
import android.os.Bundle
import com.xennmap.data.maps.bathymetry.model.DepthResult
import com.xennmap.data.maps.bathymetry.source.BathymetryAssetProvisioner
import com.xennmap.data.maps.bathymetry.source.BathymetryBinaryGridReader
import com.xennmap.data.maps.bathymetry.source.BathymetryTile
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FilterInputStream
import java.io.IOException

/** Platform-only runner: exercises real APK assets without adding a test library dependency. */
class BathymetryRegressionInstrumentation : Instrumentation() {
    private var mapStage: String? = null

    override fun onCreate(arguments: Bundle?) {
        mapStage = arguments?.getString("stage")
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        if (mapStage == "offline-local") { com.xennmap.map.OfflineReadinessChecks(this).run(); return }
        if (mapStage == "basemap") { com.xennmap.map.BasemapProvisioningChecks(this).run(); return }
        if (mapStage?.startsWith("background-") == true) { com.xennmap.map.BackgroundSessionChecks(this).run(mapStage!!); return }
        if (mapStage == "migration-session") { com.xennmap.map.MigrationSessionChecks(this).run(); return }
        if (mapStage?.startsWith("recording-") == true) { com.xennmap.map.LiveRecordingChecks(this).run(mapStage!!); return }
        if (mapStage == "depth-layout") { com.xennmap.map.DepthLayoutChecks(this).run(); return }
        if (mapStage == "measure") { com.xennmap.map.MeasurementChecks(this).run(); return }
        if (mapStage == "numeric") { com.xennmap.map.NumericDepthChecks(this).run(); return }
        if (mapStage == "patch104") {
            com.xennmap.map.Patch104RegressionChecks(this).run()
            return
        }
        mapStage?.let { com.xennmap.map.MapRenderingChecks(this).run(it); return }
        // Instrumentation runs under the target UID, so use its cache, not the test APK's UID.
        val root = File(targetContext.cacheDir, "gebco-test-${System.nanoTime()}").apply {
            check(mkdirs()) { "Cannot create isolated test fixture: $this" }
        }
        val fixture = object : ContextWrapper(targetContext) {
            override fun getFilesDir(): File = root
        }
        val gridAsset = "bathymetry/gebco2024_tiles/gebco_N11_E123.bin"
        val gridPath = "bathymetry/bundled/gebco2024_tiles/gebco_N11_E123.bin"
        val rasterPath = "bathymetry/bundled/mbtiles/gebco2024_ph_whole.mbtiles"
        val provisioner = BathymetryAssetProvisioner(fixture)
        fun depth(lat: Double, lon: Double): Double = runBlocking {
            val result = BathymetryBinaryGridReader(fixture).depthAt(lat, lon)
            check(result is DepthResult.Success) { "No depth at $lat,$lon: $result" }
            result.meters
        }
        val tests = listOf<Pair<String, () -> Unit>>(
            "signedInt16Decoding" to {
                val bytes = ByteArray(BathymetryBinaryGridReader.TILE_BYTES)
                val tile = BathymetryTile("decoder-test-only", bytes)
                for (expected in Short.MIN_VALUE..Short.MAX_VALUE) {
                    bytes[0] = expected.toByte()
                    bytes[1] = (expected shr 8).toByte()
                    check(tile.readDepthMeters(0, 0) == expected) { "int16 $expected" }
                }
            },
            "queriesBeforeProvisioning" to {
                check(depth(11.19, 123.86) == -107.0)
                check(depth(12.5, 121.5) == -57.0)
                check(depth(11.5, 123.5) == -32.0)
                check(depth(21.2, 120.2) == -2620.0)
                runBlocking {
                    check(BathymetryBinaryGridReader(fixture).depthAt(10.315, 123.885) is DepthResult.Land)
                    check(BathymetryBinaryGridReader(fixture).depthAt(0.0, 0.0) is DepthResult.NoCoverage)
                    check(BathymetryBinaryGridReader(fixture).depthAt(11.0, 127.0) is DepthResult.NoCoverage)
                    check(BathymetryBinaryGridReader(fixture).depthAt(21.5, 120.2) is DepthResult.NoCoverage)
                }
            },
            "corruptInternalGridFallsBack" to {
                File(root, gridPath).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(115200)) }
                check(depth(11.19, 123.86) == -107.0)
            },
            "freshProvisioning" to {
                check(runBlocking { provisioner.provision() })
                check(provisioner.isProvisioned.value && provisioner.isProvisioned())
            },
            "partialRecoveryPreservesOtherData" to {
                val unrelated = File(root, "keep-user-data").apply { writeText("unchanged") }
                // Include the exact legacy filenames that the download worker can own.
                val extra = File(root, "bathymetry/mbtiles/gebco2024_ph_whole.mbtiles").apply {
                    parentFile!!.mkdirs(); writeText("keep downloaded map")
                }
                val downloadedGrid = File(root, gridAsset).apply {
                    parentFile!!.mkdirs(); writeText("keep downloaded grid")
                }
                File(root, gridPath).writeBytes(byteArrayOf(0))
                File(root, gridPath + ".provisioning").writeText("interrupted staging")
                File(root, "bathymetry/bundled/gebco2024_tiles/gebco_N10_E123.bin").delete()
                File(root, rasterPath).writeText("partial SQLite copy")
                check(!provisioner.isProvisioned())
                check(runBlocking { provisioner.provision() })
                check(provisioner.isProvisioned())
                check(unrelated.readText() == "unchanged" && extra.readText() == "keep downloaded map")
                check(downloadedGrid.readText() == "keep downloaded grid")
                check(depth(11.19, 123.86) == -107.0)
            },
            "failedCopyKeepsDestinationAndCanRetry" to {
                val file = File(root, gridPath)
                val damaged = ByteArray(115200) { 0x7f }
                file.writeBytes(damaged)
                val rasterTime = File(root, rasterPath).lastModified()
                val failing = BathymetryAssetProvisioner(fixture) { path ->
                    if (path != gridAsset) fixture.assets.open(path) else object : FilterInputStream(fixture.assets.open(path)) {
                        var remaining = 4096
                        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                            if (remaining == 0) throw IOException("injected mid-copy read failure")
                            val count = super.read(buffer, offset, minOf(length, remaining))
                            if (count > 0) remaining -= count
                            return count
                        }
                    }
                }
                check(!runBlocking { failing.provision() })
                check(!failing.isProvisioned.value)
                check(file.readBytes().contentEquals(damaged))
                check(!File(root, gridPath + ".provisioning").exists())
                check(File(root, rasterPath).lastModified() == rasterTime)
                check(depth(11.19, 123.86) == -107.0)
                check(runBlocking { failing.provision() }.not())
                check(runBlocking { provisioner.provision() })
                check(provisioner.isProvisioned())
            },
            "validAssetsAreNotRewritten" to {
                val times = root.walkTopDown().filter { it.isFile }.associate { it.path to it.lastModified() }
                check(runBlocking { provisioner.provision() })
                check(times.all { (path, time) -> File(path).lastModified() == time })
            },
        )
        var failures = 0
        tests.forEachIndexed { index, (name, test) ->
            val status = Bundle().apply {
                putString("id", "InstrumentationTestRunner")
                putString("class", this@BathymetryRegressionInstrumentation.javaClass.name)
                putString("test", name)
                putInt("numtests", tests.size)
                putInt("current", index + 1)
            }
            sendStatus(1, status)
            try {
                test()
                sendStatus(0, status)
            } catch (error: Throwable) {
                failures++
                status.putString("stack", error.stackTraceToString())
                sendStatus(-2, status)
            }
        }
        // This is only the runner's newly created fixture directory, never target app data.
        root.deleteRecursively()
        finish(if (failures == 0) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle().apply {
            putString("stream", "GEBCO regression tests: ${tests.size - failures}/${tests.size} passed\n")
        })
    }
}
