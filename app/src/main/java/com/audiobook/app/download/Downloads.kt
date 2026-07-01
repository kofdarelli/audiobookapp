package com.audiobook.app.download

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

object Downloads {

    /** Enqueue a download for the given URL; duplicate requests are ignored. */
    fun enqueue(context: Context, url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_URL to trimmed))
            .addTag(DownloadWorker.TAG)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "download_${trimmed.hashCode()}",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
