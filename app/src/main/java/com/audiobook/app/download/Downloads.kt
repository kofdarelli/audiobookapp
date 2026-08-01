package com.audiobook.app.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

object Downloads {

    /** Enqueue a download for the given URL; duplicate requests are ignored. */
    fun enqueue(context: Context, url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_URL to trimmed))
            .addTag(DownloadWorker.TAG)
            // Without this the worker runs while the phone is offline, throws, and
            // burns its retry budget before the user is even back on a network.
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "download_${trimmed.hashCode()}",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
