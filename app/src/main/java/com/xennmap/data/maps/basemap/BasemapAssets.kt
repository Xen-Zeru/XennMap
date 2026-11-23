package com.xennmap.data.maps.basemap

import java.io.File
import java.io.InputStream

/** Testable source of the bundled database and its expected identity. */
internal interface BasemapAssets {
    val manifest: BundledBasemapAssets.Manifest
    fun open(entry: BundledBasemapAssets.Entry): InputStream
    val installedFile: File
    val verificationMarker: File
}
