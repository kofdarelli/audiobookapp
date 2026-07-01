package com.audiobook.app.download

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * yt-dlp (and its ffmpeg plugin) must be initialized exactly once per process
 * before any request. Initialization unpacks the bundled Python runtime, so it
 * runs on the IO dispatcher and is guarded by a mutex.
 */
object YtDlpInitializer {

    private val mutex = Mutex()

    @Volatile
    private var initialized = false

    suspend fun ensureInitialized(context: Context) {
        if (initialized) return
        mutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                val appContext = context.applicationContext
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
            }
            initialized = true
        }
    }
}
