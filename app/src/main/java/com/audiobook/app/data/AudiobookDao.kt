package com.audiobook.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AudiobookDao {

    @Query("SELECT * FROM audiobooks ORDER BY lastPlayedAt DESC, addedAt DESC")
    fun observeAll(): Flow<List<Audiobook>>

    @Query("SELECT * FROM audiobooks WHERE id = :id")
    fun observeById(id: String): Flow<Audiobook?>

    @Query("SELECT * FROM audiobooks WHERE id = :id")
    suspend fun getById(id: String): Audiobook?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(audiobook: Audiobook)

    @Query(
        """
        UPDATE audiobooks SET
            positionMs = :positionMs,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            isFinished = :isFinished,
            lastPlayedAt = :lastPlayedAt
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String,
        positionMs: Long,
        durationMs: Long,
        isFinished: Boolean,
        lastPlayedAt: Long,
    )

    @Query("UPDATE audiobooks SET playbackSpeed = :speed WHERE id = :id")
    suspend fun updateSpeed(id: String, speed: Float)

    @Query("DELETE FROM audiobooks WHERE id = :id")
    suspend fun deleteById(id: String)
}
