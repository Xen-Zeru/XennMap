package com.xennmap.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startedAt: Long,
    val endedAt: Long = 0,
    val pointCount: Int = 0,
    val distanceMeters: Double = 0.0,
    /** Recording time excluding pauses and interruptions. 0 for trips recorded before v1.0.6. */
    @ColumnInfo(defaultValue = "0") val activeMillis: Long = 0,
    /** Navigate Record destination snapshot (v1.0.7). Null for free trips and legacy tracks. No FK: places can be deleted. */
    val destinationPlaceId: Long? = null,
    val destinationName: String? = null,
    val destinationLat: Double? = null,
    val destinationLon: Double? = null,
)
