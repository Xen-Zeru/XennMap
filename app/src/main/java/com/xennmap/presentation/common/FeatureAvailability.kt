package com.xennmap.presentation.common

import com.xennmap.domain.model.MapLayers

/** Temporary access and display policy. Asset provisioning and query code remain independent. */
object FeatureAvailability {
    const val offlineDownloadsEnabled = false
    const val bathymetryControlsEnabled = false
    const val unavailableMessage = "Temporarily unavailable"

    fun visibleLayers(saved: MapLayers): MapLayers = saved.copy(
        bathymetryEnabled = bathymetryControlsEnabled && saved.bathymetryEnabled,
        depthLabelsEnabled = bathymetryControlsEnabled && saved.bathymetryEnabled && saved.depthLabelsEnabled,
    )
}
