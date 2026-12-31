package com.xennmap.domain.repository

import com.xennmap.domain.model.Track
import com.xennmap.domain.model.TrackPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Local storage of recorded trips (breadcrumb trails). */
interface TrackRepository {

    fun observeTracks(): Flow<List<Track>>

    fun observeLatestTrack(): Flow<Track?>

    fun observePointCount(): Flow<Int>

    fun observeTrackPoints(trackId: Long): Flow<List<TrackPoint>>

    suspend fun points(trackId: Long): List<TrackPoint>

    /** One track by id. The default scans [observeTracks] so test fakes keep working. */
    suspend fun byIdOrNull(id: Long): Track? = observeTracks().first().firstOrNull { it.id == id }

    suspend fun createTrack(name: String): Long

    suspend fun addPoint(point: TrackPoint)

    suspend fun updateTrack(track: Track)

    suspend fun finishTrack(trackId: Long, endedAt: Long, distanceMeters: Double, pointCount: Int)

    /** Deletes one track and its cascading points; false if the track no longer exists. */
    suspend fun deleteTrack(trackId: Long): Boolean
}
