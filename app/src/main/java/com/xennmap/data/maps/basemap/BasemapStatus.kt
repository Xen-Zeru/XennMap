package com.xennmap.data.maps.basemap

sealed interface BasemapStatus {
    data object Idle : BasemapStatus
    data object Provisioning : BasemapStatus
    data object Ready : BasemapStatus
    data class Failed(val message: String) : BasemapStatus
}
