package com.xennmap.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.xennmap.data.local.dao.OfflineRegionDao
import com.xennmap.data.local.dao.SavedPlaceDao
import com.xennmap.data.local.dao.SessionDao
import com.xennmap.data.local.dao.TrackDao
import com.xennmap.data.local.dao.UserLocationDao
import com.xennmap.data.local.entity.OfflineRegionEntity
import com.xennmap.data.local.entity.SavedPlaceEntity
import com.xennmap.data.local.entity.SessionEntity
import com.xennmap.data.local.entity.TrackEntity
import com.xennmap.data.local.entity.TrackPointEntity
import com.xennmap.data.local.entity.UserLocationEntity

@Database(
    entities = [
        SavedPlaceEntity::class,
        TrackEntity::class,
        TrackPointEntity::class,
        OfflineRegionEntity::class,
        UserLocationEntity::class,
        SessionEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class XennDatabase : RoomDatabase() {
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun trackDao(): TrackDao
    abstract fun offlineRegionDao(): OfflineRegionDao
    abstract fun userLocationDao(): UserLocationDao
    abstract fun sessionDao(): SessionDao

    companion object {
        /** v2: adds the Dashboard notify flag to saved places (existing data preserved). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_places ADD COLUMN isNotify INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v3: durable guidance/recording session and discontinuous breadcrumb segments. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE track_points ADD COLUMN segmentId INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS session_state (
                        id INTEGER NOT NULL PRIMARY KEY,
                        guidanceJson TEXT,
                        guidancePhase TEXT NOT NULL DEFAULT 'IDLE',
                        trackId INTEGER,
                        recordingPhase TEXT NOT NULL DEFAULT 'IDLE',
                        segment INTEGER NOT NULL DEFAULT 0,
                        ownerToken TEXT,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )""".trimIndent()
                )
            }
        }

        /** v4: active (pause-free) trip time and a (trackId, timestamp) index for ordered breadcrumb reads. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN activeMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE session_state ADD COLUMN activeSince INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_track_points_trackId_timestamp ON track_points(trackId, timestamp)")
            }
        }

        /** v5: Navigate Records — a track's destination snapshot, and a session flag linking recording to guidance. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN destinationPlaceId INTEGER")
                db.execSQL("ALTER TABLE tracks ADD COLUMN destinationName TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN destinationLat REAL")
                db.execSQL("ALTER TABLE tracks ADD COLUMN destinationLon REAL")
                db.execSQL("ALTER TABLE session_state ADD COLUMN linked INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
