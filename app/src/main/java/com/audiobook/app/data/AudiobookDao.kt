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

    /**
     * Refresh the downloaded-file metadata of a book that already exists, leaving
     * positionMs / playbackSpeed / isFinished alone. Re-downloading a book whose
     * file went missing must not throw away how far the listener already got.
     */
    @Query(
        """
        UPDATE audiobooks SET
            title = :title,
            author = :author,
            filePath = :filePath,
            thumbnailUrl = :thumbnailUrl,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            sourceUrl = :sourceUrl
        WHERE id = :id
        """
    )
    suspend fun updateDownload(
        id: String,
        title: String,
        author: String,
        filePath: String,
        thumbnailUrl: String?,
        durationMs: Long,
        sourceUrl: String,
    )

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
