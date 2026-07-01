package com.audiobook.app.download

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.audiobook.app.AudiobookApplication
import com.audiobook.app.R
import com.audiobook.app.data.Audiobook
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/**
 * Downloads the audio track of a YouTube video with the bundled yt-dlp,
 * converts it to m4a, and registers it in the library database.
 */
class DownloadWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    private val notificationManager = context.getSystemService<NotificationManager>()

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_URL) ?: return Result.failure(
            workDataOf(KEY_ERROR to "No URL provided")
        )

        setForeground(createForegroundInfo(applicationContext.getString(R.string.download_preparing), 0))

        return try {
            YtDlpInitializer.ensureInitialized(applicationContext)

            val info = YoutubeDL.getInstance().getInfo(YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
            })
            val videoId = info.id ?: return Result.failure(workDataOf(KEY_ERROR to "Could not read video info"))
            val title = info.title ?: url

            val app = applicationContext as AudiobookApplication
            val existing = app.audiobookDao.getById(videoId)
            if (existing != null && File(existing.filePath).exists()) {
                return Result.success(workDataOf(KEY_TITLE to title))
            }

            setProgress(workDataOf(KEY_TITLE to title, KEY_PROGRESS to 0f))

            val downloadDir = downloadDirectory(applicationContext)
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("-x") // extract audio only
                addOption("--audio-format", "m4a")
                addOption("--audio-quality", "0")
                addOption("-o", "${downloadDir.absolutePath}/%(id)s.%(ext)s")
            }

            YoutubeDL.getInstance().execute(request, id.toString()) { progress, _, _ ->
                val fraction = (progress / 100f).coerceIn(0f, 1f)
                setProgressAsync(workDataOf(KEY_TITLE to title, KEY_PROGRESS to fraction))
                notificationManager?.notify(
                    notificationId(),
                    buildNotification(title, (fraction * 100).toInt())
                )
            }

            val audioFile = downloadDir.listFiles { file -> file.nameWithoutExtension == videoId }
                ?.maxByOrNull { it.length() }
                ?: return Result.failure(workDataOf(KEY_ERROR to "Downloaded file not found"))

            app.audiobookDao.insert(
                Audiobook(
                    id = videoId,
                    title = title,
                    author = info.uploader ?: "",
                    filePath = audioFile.absolutePath,
                    thumbnailUrl = info.thumbnail,
                    durationMs = info.duration.toLong() * 1000L,
                    addedAt = System.currentTimeMillis(),
                    sourceUrl = url,
                )
            )

            Result.success(workDataOf(KEY_TITLE to title))
        } catch (e: Exception) {
            if (runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Download failed")))
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.download_preparing), 0)

    private fun createForegroundInfo(title: String, percent: Int): ForegroundInfo {
        val notification = buildNotification(title, percent)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId(), notification)
        }
    }

    private fun buildNotification(title: String, percent: Int) =
        NotificationCompat.Builder(applicationContext, AudiobookApplication.DOWNLOAD_CHANNEL_ID)
            .setContentTitle(applicationContext.getString(R.string.download_notification_title))
            .setContentText(title)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, percent == 0)
            .build()

    private fun notificationId() = id.hashCode()

    companion object {
        const val KEY_URL = "url"
        const val KEY_TITLE = "title"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        const val TAG = "audiobook_download"
        private const val MAX_RETRIES = 2

        fun downloadDirectory(context: Context): File =
            File(context.getExternalFilesDir(null) ?: context.filesDir, "audiobooks").apply { mkdirs() }
    }
}
