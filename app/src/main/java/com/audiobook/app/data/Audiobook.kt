package com.audiobook.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "audiobooks")
data class Audiobook(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val filePath: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val positionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isFinished: Boolean = false,
    val addedAt: Long,
    val lastPlayedAt: Long = 0L,
    val sourceUrl: String,
) {
    val progressFraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}
