package com.xennmap.data.navigation

import com.xennmap.data.session.SessionCoordinator
import com.xennmap.domain.model.SavedPlace
import javax.inject.Inject
import javax.inject.Singleton

/** UI facade for the application-owned navigation session. */
@Singleton
class NavigationSession @Inject constructor(private val coordinator: SessionCoordinator) {
    val state = coordinator.guidance
    val plan = coordinator.plan

    /** Starts guidance and its Navigate Record (a linked recording). */
    fun start(place: SavedPlace) = coordinator.startNavigation(place)
    fun pause() = coordinator.pauseGuidance()
    fun resume() = coordinator.resumeGuidance()
    fun end() = coordinator.endGuidance()
    fun refreshPermissions() = coordinator.refreshPermissions()
}
