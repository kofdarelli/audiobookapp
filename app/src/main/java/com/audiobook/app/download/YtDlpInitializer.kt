package com.audiobook.app.download

import android.content.Context
import android.util.Log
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
 *
 * The yt-dlp binary shipped inside the library AAR is frozen at the library's
 * release date, but YouTube changes its player/signature format every few weeks.
 * Once that happens the bundled yt-dlp can no longer extract any stream and every
 * download fails until it is updated. [updateYtDlp] pulls the current yt-dlp
 * release at runtime so the app repairs itself instead of needing a new build.
 */
object YtDlpInitializer {

    private const val TAG = "YtDlpInitializer"
    private const val PREFS_NAME = "ytdlp"
    private const val KEY_LAST_UPDATE_CHECK = "last_update_check"

    /** Check for a new yt-dlp at most this often during normal operation. */
    private const val UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L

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

    /**
     * Update the yt-dlp binary. Runs at most once per [UPDATE_INTERVAL_MS] unless
     * [force] is set, which the download worker does after a failed attempt so a
     * newly-broken extractor is repaired on the retry rather than a day later.
     *
     * Never throws: an update failure (offline, GitHub unreachable or rate-limited)
     * must not stop a download from being attempted with the binary we already have.
     */
    suspend fun updateYtDlp(context: Context, force: Boolean = false): Boolean {
        val appContext = context.applicationContext
        ensureInitialized(appContext)

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L) < UPDATE_INTERVAL_MS) {
            return false
        }

        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val status = YoutubeDL.getInstance().updateYoutubeDL(appContext)
                    prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, System.currentTimeMillis()).apply()
                    Log.i(TAG, "yt-dlp update: $status, now ${YoutubeDL.getInstance().version(appContext)}")
                    status == YoutubeDL.UpdateStatus.DONE
                } catch (e: Exception) {
                    Log.w(TAG, "yt-dlp update failed; continuing with the existing version", e)
                    false
                }
            }
        }
    }
}
