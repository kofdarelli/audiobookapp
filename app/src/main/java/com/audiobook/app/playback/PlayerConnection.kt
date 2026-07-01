package com.audiobook.app.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide holder for the single [MediaController] connected to
 * [PlaybackService]. UI layers observe [controller] and use it once available.
 */
object PlayerConnection {

    private val _controller = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = _controller.asStateFlow()

    private var connecting = false

    @Synchronized
    fun connect(context: Context) {
        if (_controller.value != null || connecting) return
        connecting = true
        val token = SessionToken(
            context.applicationContext,
            ComponentName(context.applicationContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(context.applicationContext, token).buildAsync()
        future.addListener({
            connecting = false
            runCatching { _controller.value = future.get() }
        }, MoreExecutors.directExecutor())
    }
}
