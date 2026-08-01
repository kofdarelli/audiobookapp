package com.audiobook.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.content.getSystemService
import com.audiobook.app.data.AppDatabase
import com.audiobook.app.data.AudiobookDao
import com.audiobook.app.download.YtDlpInitializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AudiobookApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val audiobookDao: AudiobookDao by lazy { database.audiobookDao() }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        // Warm up the bundled yt-dlp/python runtime so the first download is fast, and
        // refresh yt-dlp itself (throttled to once a day) — the copy shipped inside the
        // library stops working whenever YouTube changes its player format.
        applicationScope.launch {
            runCatching { YtDlpInitializer.updateYtDlp(this@AudiobookApplication) }
        }
    }

    private fun createNotificationChannels() {
        val manager = getSystemService<NotificationManager>() ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                DOWNLOAD_CHANNEL_ID,
                getString(R.string.channel_downloads),
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    companion object {
        const val DOWNLOAD_CHANNEL_ID = "downloads"
    }
}
