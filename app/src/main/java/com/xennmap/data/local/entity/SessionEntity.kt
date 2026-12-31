package com.xennmap.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** The single durable guidance/recording session. Guidance is a SavedPlace JSON snapshot. */
@Entity(tableName = "session_state")
data class SessionEntity(
    @PrimaryKey val id: Int = 1,
    val guidanceJson: String? = null,
    @ColumnInfo(defaultValue = "'IDLE'") val guidancePhase: String = "IDLE",
    val trackId: Long? = null,
    @ColumnInfo(defaultValue = "'IDLE'") val recordingPhase: String = "IDLE",
    @ColumnInfo(defaultValue = "0") val segment: Int = 0,
    val ownerToken: String? = null,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
    /** Wall-clock start of the current ACTIVE recording stretch; 0 while paused/idle. */
    @ColumnInfo(defaultValue = "0") val activeSince: Long = 0,
    /** True when the recording belongs to the active guidance (a Navigate Record): commands act on both. */
    @ColumnInfo(defaultValue = "0") val linked: Boolean = false,
)
