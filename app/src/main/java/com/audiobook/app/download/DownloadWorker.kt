package com.audiobook.app.download

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Downloads the audio track of a YouTube video with the bundled yt-dlp,
 * converts it to m4a, and registers it in the library database.
 */
class DownloadWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    private val notificationManager = context.getSystemService<NotificationManager>()

    // yt-dlp's execute() blocks its thread for the whole download. Running that on
    // the Dispatchers.Default pool CoroutineWorker uses by default would occupy one
    // of only a handful of shared threads for minutes at a time and stall the rest
    // of the app, so the whole job runs on the IO dispatcher.
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL)
            ?: return@withContext failure("No URL provided")

        // Background-start restrictions can reject this on newer Android versions;
        // that should downgrade the notification, not kill the download.
        runCatching {
            setForeground(createForegroundInfo(applicationContext.getString(R.string.download_preparing), 0))
        }

        try {
            YtDlpInitializer.ensureInitialized(applicationContext)
            // On the first attempt this is a cheap once-a-day check; on a retry it is
            // forced, because "YouTube changed and the bundled yt-dlp is now too old"
            // is by far the most common reason downloads that used to work stop working.
            YtDlpInitializer.updateYtDlp(applicationContext, force = runAttemptCount > 0)

            val info = YoutubeDL.getInstance().getInfo(YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
            })
            val videoId = info.id ?: return@withContext failure("Could not read video info")
            val title = info.title ?: url

            val app = applicationContext as AudiobookApplication
            val existing = app.audiobookDao.getById(videoId)
            if (existing != null && File(existing.filePath).isPlayableFile()) {
                return@withContext Result.success(workDataOf(KEY_TITLE to title))
            }

            setProgress(workDataOf(KEY_TITLE to title, KEY_PROGRESS to 0f))

            val downloadDir = downloadDirectory(applicationContext)
            // Clear anything a previous failed attempt left behind, so the output scan
            // below cannot pick up a truncated file from an earlier run.
            downloadDir.listFiles { file -> file.name.startsWith("$videoId.") }
                ?.forEach { it.delete() }

            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                // Prefer a stream that is already AAC, so "-x --audio-format m4a" only
                // has to remux it into an .m4a container. Without this yt-dlp picks
                // Opus/WebM and ffmpeg re-encodes the entire book on the phone's CPU —
                // slow, battery-hungry, and the most failure-prone step in the chain.
                addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                addOption("-x")
                addOption("--audio-format", "m4a")
                addOption("--no-cache-dir")
                addOption("--retries", "5")
                addOption("--fragment-retries", "5")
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

            val audioFile = findDownloadedFile(downloadDir, videoId)
                ?: return@withContext failure(
                    "The download finished but produced no playable audio file — " +
                        "audio extraction probably failed."
                )

            val durationMs = info.duration.toLong().coerceAtLeast(0L) * 1000L
            if (existing != null) {
                // Keep the listener's position/speed when replacing a missing file; a
                // plain REPLACE insert would silently reset their progress to zero.
                app.audiobookDao.updateDownload(
                    id = videoId,
                    title = title,
                    author = info.uploader ?: "",
                    filePath = audioFile.absolutePath,
                    thumbnailUrl = info.thumbnail,
                    durationMs = durationMs,
                    sourceUrl = url,
                )
            } else {
                app.audiobookDao.insert(
                    Audiobook(
                        id = videoId,
                        title = title,
                        author = info.uploader ?: "",
                        filePath = audioFile.absolutePath,
                        thumbnailUrl = info.thumbnail,
                        durationMs = durationMs,
                        addedAt = System.currentTimeMillis(),
                        sourceUrl = url,
                    )
                )
            }

            Result.success(workDataOf(KEY_TITLE to title))
        } catch (e: Exception) {
            val message = e.message.orEmpty()
            Log.w(TAG, "Download failed for $url", e)
            if (runAttemptCount < MAX_RETRIES && !isPermanent(message)) {
                Result.retry()
            } else {
                failure(summarize(message))
            }
        }
    }

    /**
     * Locate the file yt-dlp produced. Extracted audio is always `<id>.m4a`; anything
     * else matching the id is a leftover from a partial download, so it is only a
     * fallback, and `.part`/`.ytdl` scratch files are never eligible.
     */
    private fun findDownloadedFile(downloadDir: File, videoId: String): File? {
        File(downloadDir, "$videoId.m4a").takeIf { it.isPlayableFile() }?.let { return it }
        return downloadDir.listFiles { file ->
            file.name.startsWith("$videoId.") &&
                file.extension !in SCRATCH_EXTENSIONS &&
                file.isPlayableFile()
        }?.maxByOrNull { it.length() }
    }

    private fun File.isPlayableFile() = isFile && length() > MIN_AUDIO_BYTES

    /** Errors retrying cannot fix — fail fast instead of backing off twice first. */
    private fun isPermanent(message: String): Boolean {
        val lower = message.lowercase()
        return PERMANENT_ERROR_MARKERS.any { it in lower }
    }

    /**
     * yt-dlp failures carry its entire stderr, routinely several KB. WorkManager
     * rejects output Data larger than 10 KB, so an untrimmed message would turn a
     * clean failure into a crashed worker that shows the user no error at all.
     */
    private fun summarize(message: String): String {
        if (message.isBlank()) return "Download failed"
        val lines = message.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val relevant = lines.lastOrNull { it.startsWith("ERROR:") }
            ?: lines.lastOrNull { it.contains("error", ignoreCase = true) }
            ?: lines.lastOrNull()
            ?: message
        return relevant.take(MAX_ERROR_CHARS)
    }

    private fun failure(message: String) = Result.failure(workDataOf(KEY_ERROR to message))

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
        private const val MAX_ERROR_CHARS = 400
        private const val MIN_AUDIO_BYTES = 1024L
        private val SCRATCH_EXTENSIONS = setOf("part", "ytdl", "temp")
        private val PERMANENT_ERROR_MARKERS = listOf(
            "video unavailable",
            "private video",
            "members-only",
            "removed by the uploader",
            "is not a valid url",
            "unsupported url",
            "sign in to confirm your age",
            "age-restricted",
            "no space left on device",
        )

        fun downloadDirectory(context: Context): File =
            File(context.getExternalFilesDir(null) ?: context.filesDir, "audiobooks").apply { mkdirs() }
    }
}
