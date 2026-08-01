package com.audiobook.app.ui

import android.app.Application
import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import com.audiobook.app.AudiobookApplication
import com.audiobook.app.data.Audiobook
import com.audiobook.app.playback.PlaybackService
import com.audiobook.app.playback.PlayerConnection
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val isCurrentBook: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val sleepTimerEndAt: Long = 0L,
    /** Set when the file cannot be loaded or decoded; shown on the player screen. */
    val errorMessage: String? = null,
)

class PlayerViewModel(application: Application, savedStateHandle: SavedStateHandle) :
    AndroidViewModel(application) {

    private val bookId: String = checkNotNull(savedStateHandle["bookId"])
    private val dao = (application as AudiobookApplication).audiobookDao

    val book: StateFlow<Audiobook?> = dao.observeById(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val controller: MediaController?
        get() = PlayerConnection.controller.value

    init {
        PlayerConnection.connect(application)
        // Poll the controller for UI state; cheap and robust across reconnects.
        viewModelScope.launch {
            while (isActive) {
                refreshState()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun refreshState() {
        val controller = controller ?: return
        val isCurrent = controller.currentMediaItem?.mediaId == bookId
        val stored = book.value
        _uiState.value = if (isCurrent) {
            _uiState.value.copy(
                isCurrentBook = true,
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = if (controller.duration > 0) controller.duration else stored?.durationMs ?: 0L,
                speed = controller.playbackParameters.speed,
                // Without this a failed load just leaves a play button that does
                // nothing, with no indication of why.
                errorMessage = controller.playerError?.let(::describe)
                    ?: _uiState.value.errorMessage,
            )
        } else {
            _uiState.value.copy(
                isCurrentBook = false,
                isPlaying = false,
                positionMs = stored?.positionMs ?: 0L,
                durationMs = stored?.durationMs ?: 0L,
                speed = stored?.playbackSpeed ?: 1f,
            )
        }
    }

    /** Load this book into the player (resuming at the stored position) and play. */
    fun playPause() {
        val controller = controller ?: return
        val book = book.value ?: return

        // Checked up front so a missing file reports itself instead of surfacing as
        // an inert play button. The file lives in app-private external storage, so
        // it disappears if storage is unmounted or the app's data was cleared.
        val file = File(book.filePath)
        if (!file.isFile || file.length() == 0L) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "The audio file for this book is missing. Download it again."
            )
            return
        }

        if (controller.currentMediaItem?.mediaId == bookId) {
            if (controller.isPlaying) controller.pause() else {
                if (controller.playbackState == Player.STATE_IDLE || controller.playerError != null) {
                    controller.prepare()
                }
                if (controller.playbackState == Player.STATE_ENDED) controller.seekTo(0)
                controller.play()
                _uiState.value = _uiState.value.copy(errorMessage = null)
            }
            return
        }

        val startPosition = if (book.isFinished) 0L else book.positionMs
        val mediaItem = MediaItem.Builder()
            .setMediaId(book.id)
            .setUri(Uri.fromFile(File(book.filePath)))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(book.title)
                    .setArtist(book.author)
                    .setArtworkUri(book.thumbnailUrl?.toUri())
                    .setExtras(Bundle().apply {
                        putFloat(PlaybackService.EXTRA_SPEED, book.playbackSpeed)
                    })
                    .build()
            )
            .build()

        _uiState.value = _uiState.value.copy(errorMessage = null)
        controller.setMediaItem(mediaItem, startPosition)
        controller.prepare()
        controller.play()
        refreshState()
    }

    /** Turn an ExoPlayer failure into something a listener can act on. */
    private fun describe(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK ->
            "The audio file for this book is missing. Download it again."

        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED ->
            "This file could not be played — the download is probably incomplete or " +
                "corrupted. Delete the book and download it again."

        else -> "Playback failed (${error.errorCodeName})."
    }

    fun seekTo(positionMs: Long) {
        val controller = controller ?: return
        if (controller.currentMediaItem?.mediaId == bookId) {
            controller.seekTo(positionMs)
        } else {
            viewModelScope.launch {
                dao.updateProgress(
                    id = bookId,
                    positionMs = positionMs,
                    durationMs = 0L,
                    isFinished = false,
                    lastPlayedAt = System.currentTimeMillis(),
                )
            }
        }
        _uiState.value = _uiState.value.copy(positionMs = positionMs)
    }

    fun skipBack() = controllerIfCurrent()?.seekBack() ?: Unit
    fun skipForward() = controllerIfCurrent()?.seekForward() ?: Unit

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3f)
        val controller = controllerIfCurrent()
        if (controller != null) {
            controller.setPlaybackSpeed(clamped)
        } else {
            viewModelScope.launch { dao.updateSpeed(bookId, clamped) }
        }
        _uiState.value = _uiState.value.copy(speed = clamped)
    }

    fun setSleepTimer(durationMs: Long) {
        val controller = controller ?: return
        viewModelScope.launch {
            controller.sendCustomCommand(
                SessionCommand(PlaybackService.COMMAND_SET_SLEEP_TIMER, Bundle.EMPTY),
                Bundle().apply { putLong(PlaybackService.KEY_SLEEP_TIMER_MS, durationMs) }
            ).await()
            refreshSleepTimer()
        }
    }

    private fun refreshSleepTimer() {
        val controller = controller ?: return
        viewModelScope.launch {
            val result = controller.sendCustomCommand(
                SessionCommand(PlaybackService.COMMAND_GET_SLEEP_TIMER, Bundle.EMPTY),
                Bundle.EMPTY
            ).await()
            _uiState.value = _uiState.value.copy(
                sleepTimerEndAt = result.extras.getLong(PlaybackService.KEY_SLEEP_TIMER_END_AT, 0L)
            )
        }
    }

    private fun controllerIfCurrent(): MediaController? =
        controller?.takeIf { it.currentMediaItem?.mediaId == bookId }

    companion object {
        private const val POLL_INTERVAL_MS = 500L
    }
}
