package com.xennmap.data.maps.basemap

import android.database.sqlite.SQLiteDatabase
import java.io.File

/** Read-only MBTiles structural checks, separate from the content checksum. */
internal fun interface BasemapDatabaseValidator {
    fun validate(file: File)
}

internal class AndroidBasemapDatabaseValidator : BasemapDatabaseValidator {
    override fun validate(file: File) {
        require(file.isFile) { "Base-map database is missing" }
        val database = SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        )
        database.use { db ->
            val check = db.rawQuery("PRAGMA quick_check(1)", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            require(check == "ok") { "Base-map SQLite integrity check failed: ${check ?: "no result"}" }

            val objects = mutableMapOf<String, String>()
            db.rawQuery("SELECT name, type FROM sqlite_master WHERE type IN ('table','view')", null).use { cursor ->
                while (cursor.moveToNext()) objects[cursor.getString(0)] = cursor.getString(1)
            }
            require(objects.containsKey("metadata")) { "Base-map database has no metadata table" }
            require(objects.containsKey("tiles")) { "Base-map database has no tiles table or view" }

            val metadataColumns = columns(db, "metadata")
            require("name" in metadataColumns && "value" in metadataColumns) {
                "Base-map metadata table is missing required columns"
            }
            val tileColumns = columns(db, "tiles")
            require(setOf("zoom_level", "tile_column", "tile_row", "tile_data").all(tileColumns::contains)) {
                "Base-map tiles schema is incomplete"
            }

            val format = db.rawQuery(
                "SELECT value FROM metadata WHERE name='format' LIMIT 1",
                null,
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            require(!format.isNullOrBlank()) { "Base-map metadata has no format" }

            val zoomRange = db.rawQuery(
                "SELECT name, value FROM metadata WHERE name IN ('minzoom','maxzoom')",
                null,
            ).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
                }
            }
            require(zoomRange["minzoom"]?.toIntOrNull() != null) { "Base-map metadata has no valid minzoom" }
            require(zoomRange["maxzoom"]?.toIntOrNull() != null) { "Base-map metadata has no valid maxzoom" }
        }
    }

    private fun columns(db: SQLiteDatabase, objectName: String): Set<String> =
        db.rawQuery("PRAGMA table_info(${quote(objectName)})", null).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(1))
            }
        }

    private fun quote(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
}
