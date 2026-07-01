package com.audiobook.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.audiobook.app.AudiobookApplication
import com.audiobook.app.data.Audiobook
import com.audiobook.app.download.DownloadWorker
import com.audiobook.app.download.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class ActiveDownload(
    val id: String,
    val title: String,
    val progress: Float,
    val state: WorkInfo.State,
    val error: String?,
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AudiobookApplication
    private val dao = app.audiobookDao
    private val workManager = WorkManager.getInstance(application)

    val books = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads = workManager.getWorkInfosByTagFlow(DownloadWorker.TAG)
        .map { infos ->
            infos.filter { !it.state.isFinished || it.state == WorkInfo.State.FAILED }
                .map { info ->
                    ActiveDownload(
                        id = info.id.toString(),
                        title = info.progress.getString(DownloadWorker.KEY_TITLE)
                            ?: info.outputData.getString(DownloadWorker.KEY_TITLE)
                            ?: "",
                        progress = info.progress.getFloat(DownloadWorker.KEY_PROGRESS, 0f),
                        state = info.state,
                        error = info.outputData.getString(DownloadWorker.KEY_ERROR),
                    )
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun download(url: String) {
        Downloads.enqueue(getApplication(), url)
    }

    fun dismissDownload(id: String) {
        runCatching { workManager.cancelWorkById(java.util.UUID.fromString(id)) }
        workManager.pruneWork()
    }

    fun delete(book: Audiobook) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(book.filePath).delete() }
            dao.deleteById(book.id)
        }
    }
}
