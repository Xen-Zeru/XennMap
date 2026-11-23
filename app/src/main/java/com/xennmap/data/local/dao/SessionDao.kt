package com.xennmap.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.xennmap.data.local.entity.SessionEntity

@Dao
interface SessionDao {
    @Query("SELECT * FROM session_state WHERE id = 1")
    suspend fun load(): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(session: SessionEntity)
}
