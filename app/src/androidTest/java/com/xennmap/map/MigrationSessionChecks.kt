package com.xennmap.map

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xennmap.data.local.SessionStore
import com.xennmap.data.local.XennDatabase
import com.xennmap.data.local.entity.SessionEntity
import com.xennmap.di.AppModule
import com.xennmap.domain.model.TrackPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File

/** Real Room upgrades on isolated fixtures; never opens or clears the installed user's database. */
class MigrationSessionChecks(private val runner: Instrumentation) {
    fun run() {
        val root = File(runner.targetContext.cacheDir, "migration-session-${System.nanoTime()}")
        check(root.mkdirs())
        try {
            runBlocking {
                upgrade(root, 1)
                upgrade(root, 2)
                unknownVersion(root)
                sessionTransactions(root)
                val renderer=com.xennmap.presentation.map.MapRenderer(runner.targetContext)
                val points=listOf(
                    TrackPoint(trackId=1,latitude=11.0,longitude=123.0,timestamp=1,segmentId=0),
                    TrackPoint(trackId=1,latitude=11.1,longitude=123.1,timestamp=2,segmentId=0),
                    TrackPoint(trackId=1,latitude=12.0,longitude=124.0,timestamp=3,segmentId=1),
                    TrackPoint(trackId=1,latitude=12.1,longitude=124.1,timestamp=4,segmentId=1))
                val line=com.xennmap.presentation.map.MapRenderer::class.java.getDeclaredMethod("trackLine",List::class.java).apply{isAccessible=true}.invoke(renderer,points) as String
                val features=org.maplibre.geojson.FeatureCollection.fromJson(line).features()!!
                check(features.size==2)
                val a=features[0].geometry() as org.maplibre.geojson.LineString
                val b=features[1].geometry() as org.maplibre.geojson.LineString
                check(a.coordinates().last().latitude()==11.1 && b.coordinates().first().latitude()==12.0)
                runner.sendStatus(0,Bundle().apply { putString("stream","Actual renderer emits separate lines, no gap bridge\n") })
            }
            runner.finish(Activity.RESULT_OK, Bundle().apply {
                putString("stream", "Room v1→v5/v2→v5, v5 reopen, unknown-path preservation, and session transaction checks passed\n")
            })
        } catch (error: Throwable) {
            runner.finish(Activity.RESULT_CANCELED, Bundle().apply { putString("stream", error.stackTraceToString()) })
        } finally {
            // Only this run's newly allocated fixture directory.
            root.deleteRecursively()
        }
    }

    private fun fixture(root: File, name: String): Context = object : ContextWrapper(runner.targetContext) {
        private val directory = File(root, name).apply { check(mkdirs()) }
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = File(directory, "files").apply { mkdirs() }
        override fun getCacheDir(): File = File(directory, "cache").apply { mkdirs() }
        override fun getNoBackupFilesDir(): File = File(directory, "no_backup").apply { mkdirs() }
        override fun getDatabasePath(name: String): File = File(directory, name)
        override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase =
            SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)
        override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?, errorHandler: DatabaseErrorHandler?): SQLiteDatabase =
            SQLiteDatabase.openDatabase(getDatabasePath(name).path, factory, SQLiteDatabase.CREATE_IF_NECESSARY, errorHandler)
        override fun deleteDatabase(name: String): Boolean = SQLiteDatabase.deleteDatabase(getDatabasePath(name))
    }

    private fun current(context: Context): XennDatabase = AppModule.provideDatabase(context)

    // Room 2.6 has close(), but does not implement Closeable.
    private inline fun <T> XennDatabase.use(block: (XennDatabase) -> T): T = try {
        block(this)
    } finally {
        close()
    }

    /** Build the legacy fixture from Room's actual current schema, removing only added columns/tables. */
    private fun legacy(context: Context, version: Int) {
        current(context).also { it.openHelper.writableDatabase }.close()
        SQLiteDatabase.openDatabase(context.getDatabasePath("xennmap.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("PRAGMA foreign_keys=OFF")
            db.beginTransaction()
            try {
                db.execSQL("DROP TABLE session_state")
                // v4/v5 added tracks.activeMillis and destination columns: rebuild tracks with only the legacy columns.
                db.execSQL("""CREATE TABLE new_tracks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, startedAt INTEGER NOT NULL,
                    endedAt INTEGER NOT NULL, pointCount INTEGER NOT NULL, distanceMeters REAL NOT NULL
                )""".trimIndent())
                db.execSQL("INSERT INTO new_tracks SELECT id,name,startedAt,endedAt,pointCount,distanceMeters FROM tracks")
                db.execSQL("DROP TABLE tracks")
                db.execSQL("ALTER TABLE new_tracks RENAME TO tracks")
                db.execSQL("ALTER TABLE track_points RENAME TO old_track_points")
                db.execSQL("""CREATE TABLE track_points (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, trackId INTEGER NOT NULL,
                    latitude REAL NOT NULL, longitude REAL NOT NULL, speedMps REAL NOT NULL,
                    bearingDeg REAL NOT NULL, accuracyMeters REAL NOT NULL, timestamp INTEGER NOT NULL,
                    FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )""".trimIndent())
                db.execSQL("INSERT INTO track_points SELECT id,trackId,latitude,longitude,speedMps,bearingDeg,accuracyMeters,timestamp FROM old_track_points")
                db.execSQL("DROP TABLE old_track_points")
                db.execSQL("CREATE INDEX index_track_points_trackId ON track_points(trackId)")
                if (version == 1) {
                    db.execSQL("ALTER TABLE saved_places RENAME TO old_saved_places")
                    db.execSQL("""CREATE TABLE saved_places (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL,
                        latitude REAL NOT NULL, longitude REAL NOT NULL, category TEXT NOT NULL,
                        note TEXT NOT NULL, isFavorite INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL
                    )""".trimIndent())
                    db.execSQL("INSERT INTO saved_places SELECT id,name,latitude,longitude,category,note,isFavorite,createdAt,updatedAt FROM old_saved_places")
                    db.execSQL("DROP TABLE old_saved_places")
                }
                // An old identity must never falsely describe our fixture as the v3 schema.
                db.execSQL("DELETE FROM room_master_table")
                db.execSQL("INSERT INTO room_master_table (id,identity_hash) VALUES (42,'fixture-v$version')")
                db.version = version
                db.execSQL("INSERT INTO tracks VALUES (41,'Kept voyage',1000,9000,2,1234.5)")
                db.execSQL("INSERT INTO track_points VALUES (51,41,11.2,123.4,2.5,90.0,4.0,1100)")
                db.execSQL("INSERT INTO track_points VALUES (52,41,11.3,123.5,3.5,91.0,5.0,1200)")
                val notify = if (version == 1) "" else ",isNotify"
                val notifyValue = if (version == 1) "" else ",1"
                db.execSQL("INSERT INTO saved_places (id,name,latitude,longitude,category,note,isFavorite,createdAt,updatedAt$notify) VALUES (61,'Kept harbor',11.0,123.0,'OTHER','Keep note',1,100,200$notifyValue)")
                db.execSQL("INSERT INTO offline_regions VALUES (71,'Kept chart',10.0,122.0,12.0,124.0,3,14,'COMPLETED',100,987654,'kept://style',100,200,NULL)")
                db.execSQL("INSERT INTO user_locations VALUES (81,11.4,123.6,6.0,1300)")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private suspend fun upgrade(root: File, version: Int) {
        val context = fixture(root, "v$version")
        legacy(context, version)
        val preferenceFile = File(context.filesDir, "datastore/xenn_settings.preferences_pb")
        val settings = withPreferences(preferenceFile) { preferences ->
            preferences.edit {
                it[stringPreferencesKey("theme_mode")] = "DARK"
                it[doublePreferencesKey("cam_lat")] = 11.0 + version
                it[doublePreferencesKey("cam_lng")] = 123.1
                it[doublePreferencesKey("cam_zoom")] = 9.5
            }.asMap()
        }
        val preferenceBytes = preferenceFile.readBytes()
        val before = snapshot(context)
        val session = SessionEntity(
            guidanceJson = "{\"id\":61,\"name\":\"Kept harbor\"}", guidancePhase = "ARRIVED",
            trackId = 41, recordingPhase = "INTERRUPTED", segment = 2, ownerToken = "old-process", updatedAt = 4321,
        )
        current(context).use { db ->
            check(db.openHelper.writableDatabase.version == 5)
            // v5: legacy trips become Free trips (no destination snapshot).
            check(db.trackDao().byId(41)?.destinationName == null)
            check(SessionStore(db).load() == SessionEntity())
            check(snapshot(context, legacyColumns = version == 1) == before)
            check(db.trackDao().points(41).map { it.segmentId } == listOf(0, 0))
            check(db.savedPlaceDao().byId(61)?.isNotify == (version == 2))
            SessionStore(db).save(session)
        }
        current(context).use { db ->
            check(SessionStore(db).load() == session)
            check(snapshot(context, legacyColumns = version == 1) == before)
            check(db.trackDao().points(41).map { it.segmentId } == listOf(0, 0))
        }
        check(preferenceFile.readBytes().contentEquals(preferenceBytes))
        check(withPreferences(preferenceFile) { it.data.first().asMap() } == settings)
        log("v$version→v5 and reopen preserve all legacy rows, point values, and isolated DataStore bytes/values")
    }

    /** The production Context delegate caches one instance globally, so each fixture owns its factory and scope. */
    private suspend fun <T> withPreferences(file: File, block: suspend (DataStore<Preferences>) -> T): T {
        val job = SupervisorJob()
        val preferences = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(job + Dispatchers.IO),
            produceFile = { file },
        )
        return try {
            block(preferences)
        } finally {
            // Release the file before reopening it or cleaning up this run's fixture directory.
            job.cancelAndJoin()
        }
    }

    private fun snapshot(context: Context, legacyColumns: Boolean = false): Map<String, List<List<String?>>> =
        SQLiteDatabase.openDatabase(context.getDatabasePath("xennmap.db").path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            listOf("tracks", "track_points", "saved_places", "offline_regions", "user_locations").associateWith { table ->
                val columns = when (table) {
                    "track_points" -> "id,trackId,latitude,longitude,speedMps,bearingDeg,accuracyMeters,timestamp"
                    "tracks" -> "id,name,startedAt,endedAt,pointCount,distanceMeters"
                    "saved_places" -> if (legacyColumns || db.version == 1) "id,name,latitude,longitude,category,note,isFavorite,createdAt,updatedAt" else "*"
                    else -> "*"
                }
                db.rawQuery("SELECT $columns FROM $table ORDER BY id", null).use { cursor ->
                    buildList { while (cursor.moveToNext()) add((0 until cursor.columnCount).map { cursor.getString(it) }) }
                }
            }
        }

    private fun unknownVersion(root: File) {
        val context = fixture(root, "unknown")
        legacy(context, 2)
        SQLiteDatabase.openDatabase(context.getDatabasePath("xennmap.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version = 99 }
        val before = snapshot(context)
        val db = current(context)
        val failure = try {
            runCatching { db.openHelper.writableDatabase }.exceptionOrNull()
        } finally {
            db.close()
        }
        check(failure is IllegalStateException && failure.message.orEmpty().contains("migration", ignoreCase = true)) { "Unknown version should fail migration, got $failure" }
        check(snapshot(context) == before)
        SQLiteDatabase.openDatabase(context.getDatabasePath("xennmap.db").path, null, SQLiteDatabase.OPEN_READONLY).use { check(it.version == 99) }
        log("Unknown migration path fails and preserves legacy database/version")
    }

    private suspend fun sessionTransactions(root: File) {
        val context = fixture(root, "transactions")
        current(context).use { db ->
            val store = SessionStore(db)
            val initial = SessionEntity(guidanceJson = "{\"name\":\"Harbor\"}", guidancePhase = "ACTIVE", ownerToken = "process-1")
            val active = store.createRecording("New voyage", initial)
            val id = requireNotNull(active.trackId)
            check(active.recordingPhase == "ACTIVE" && active.guidanceJson == initial.guidanceJson)
            val first = TrackPoint(trackId = id, latitude = 11.0, longitude = 123.0, timestamp = 100, segmentId = 2)
            val updated = store.append(first, 12.5, active.copy(segment = 2))
            check(updated.pointCount == 1 && updated.distanceMeters == 12.5)
            check(db.trackDao().points(id).single().segmentId == 2)
            val saved = store.load()
            check(saved.segment == 2)
            // Fail at session-save time, after the preceding point/track SQL; transaction must roll it all back.
            check(runCatching { store.append(first.copy(timestamp = 200), 20.0, saved.copy(id = 2)) }.isFailure)
            check(db.trackDao().points(id).size == 1)
            check(db.trackDao().byId(id)?.pointCount == 1 && db.trackDao().byId(id)?.distanceMeters == 12.5)
            check(store.load() == saved)
            check(runCatching { store.finalizeTrack(id, 1000, saved.copy(id = 2)) }.isFailure)
            check(db.trackDao().byId(id)?.endedAt == 0L && store.load() == saved)
            val tracksBefore = db.trackDao().observeTracks().first()
            check(runCatching { store.createRecording("Rolled back", saved.copy(id = 2)) }.isFailure)
            check(db.trackDao().observeTracks().first() == tracksBefore && store.load() == saved)
            val idle = saved.copy(trackId = null, recordingPhase = "IDLE", segment = 0, ownerToken = null, updatedAt = 1000)
            store.finalizeTrack(id, 1000, idle)
            check(db.trackDao().byId(id)?.endedAt == 1000L && store.load() == idle)
            check(db.trackDao().byId(id)?.pointCount == 1 && db.trackDao().byId(id)?.distanceMeters == 12.5)
        }
        current(context).use { db ->
            check(SessionStore(db).load().recordingPhase == "IDLE")
            val track = db.trackDao().observeTracks().first().single()
            check(track.endedAt == 1000L && track.pointCount == 1 && track.distanceMeters == 12.5)
            check(db.trackDao().points(track.id).single().segmentId == 2)
        }
        log("Atomic session/point/totals creation, append, finalization, rollback, and reopen pass")
    }

    private fun log(message: String) = runner.sendStatus(0, Bundle().apply { putString("stream", "$message\n") })
}
