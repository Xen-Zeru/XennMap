package com.xennmap.data.local

import androidx.room.withTransaction
import com.xennmap.data.local.entity.SessionEntity
import com.xennmap.data.local.entity.TrackEntity
import com.xennmap.domain.model.Track
import com.xennmap.domain.model.TrackDestination
import com.xennmap.domain.model.TrackPoint
import javax.inject.Inject
import javax.inject.Singleton

/** Commits each recording mutation together with its recoverable session state. */
@Singleton
class SessionStore @Inject constructor(private val db: XennDatabase) {
    suspend fun load(): SessionEntity = db.sessionDao().load() ?: SessionEntity()

    suspend fun save(session: SessionEntity) {
        require(session.id == 1) { "Only the singleton session can be saved" }
        db.sessionDao().save(session)
    }

    suspend fun createRecording(
        name: String,
        session: SessionEntity,
        destination: TrackDestination? = null,
        linked: Boolean = false,
    ): SessionEntity = db.withTransaction {
        val now = System.currentTimeMillis()
        val trackId = db.trackDao().insertTrack(
            TrackEntity(
                name = name,
                startedAt = now,
                destinationPlaceId = destination?.placeId,
                destinationName = destination?.name,
                destinationLat = destination?.latitude,
                destinationLon = destination?.longitude,
            )
        )
        session.copy(
            trackId = trackId, recordingPhase = "ACTIVE", segment = 0, updatedAt = now, activeSince = now, linked = linked,
        ).also { save(it) }
    }

    /** Turns a running free trip into a Navigate Record: names it for the destination and links it to guidance. */
    suspend fun adoptRecording(name: String, destination: TrackDestination, session: SessionEntity): SessionEntity =
        db.withTransaction {
            val id = requireNotNull(session.trackId) { "No recording to adopt" }
            val track = requireNotNull(db.trackDao().byId(id)) { "Recording track is missing" }
            db.trackDao().updateTrack(
                track.copy(
                    name = name,
                    destinationPlaceId = destination.placeId,
                    destinationName = destination.name,
                    destinationLat = destination.latitude,
                    destinationLon = destination.longitude,
                )
            )
            session.copy(linked = true, updatedAt = System.currentTimeMillis()).also { save(it) }
        }

    suspend fun append(point: TrackPoint, distanceDelta: Double, session: SessionEntity): Track =
        db.withTransaction {
            require(session.trackId == point.trackId) { "Point must belong to the session track" }
            require(distanceDelta.isFinite() && distanceDelta >= 0.0) { "Distance must be finite and nonnegative" }
            val track = requireNotNull(db.trackDao().byId(point.trackId)) { "Recording track is missing" }
            check(track.endedAt == 0L) { "Recording track has already ended" }
            db.trackDao().insertPoint(point.toEntity())
            val updated = track.copy(
                pointCount = track.pointCount + 1,
                distanceMeters = track.distanceMeters + distanceDelta,
            )
            db.trackDao().updateTrack(updated)
            save(session)
            updated.toDomain()
        }

    /** Saves the session and adds a finished active stretch to its track in one transaction. */
    suspend fun saveBanking(session: SessionEntity, trackId: Long, activeDelta: Long): Track? = db.withTransaction {
        require(activeDelta >= 0) { "Active time must be nonnegative" }
        val track = db.trackDao().byId(trackId)
        val updated = track?.copy(activeMillis = track.activeMillis + activeDelta)?.also { db.trackDao().updateTrack(it) }
        save(session)
        updated?.toDomain()
    }

    suspend fun finalizeTrack(id: Long, endedAt: Long, session: SessionEntity, activeDelta: Long = 0) = db.withTransaction {
        val track = requireNotNull(db.trackDao().byId(id)) { "Recording track is missing" }
        db.trackDao().updateTrack(track.copy(endedAt = endedAt, activeMillis = track.activeMillis + activeDelta.coerceAtLeast(0)))
        save(session)
    }
}
