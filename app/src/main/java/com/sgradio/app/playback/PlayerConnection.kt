package com.sgradio.app.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sgradio.app.data.Station

data class PlayerUi(
    val station: Station? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val error: Boolean = false,
    val nowPlaying: String = "",
) {
    val hasMedia: Boolean get() = station != null || title.isNotBlank()
}

/** The screen's link to [PlaybackService]. Connect in onStart, release in onStop. */
class PlayerConnection(private val context: Context) {
    val state = mutableStateOf(PlayerUi())

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var extras: Bundle = Bundle.EMPTY
    private var pending: Station? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = update()
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                    this@PlayerConnection.extras = extras
                    update()
                }
            })
            .buildAsync()
        future = f
        f.addListener({
            controller = runCatching { f.get() }.getOrNull()
            controller?.addListener(listener)
            update()
            pending?.let {
                pending = null
                play(it)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
    }

    fun play(station: Station) {
        val c = controller
        if (c == null) {
            pending = station
            return
        }
        c.setMediaItem(station.toMediaItem())
        c.prepare()
        c.play()
    }

    fun toggle() {
        val c = controller ?: return
        val active = c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)
        if (active) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            // Live radio: jump back to "now" rather than resuming a stale buffer.
            c.seekToDefaultPosition()
            c.play()
        }
    }

    fun setSleepTimer(minutes: Int) {
        controller?.sendCustomCommand(
            SessionCommand(CMD_SLEEP, Bundle.EMPTY),
            Bundle().apply { putInt(ARG_MINUTES, minutes) },
        )
    }

    private fun update() {
        val c = controller ?: return
        val item = c.currentMediaItem
        state.value = PlayerUi(
            station = item?.station(),
            title = item?.mediaMetadata?.title?.toString().orEmpty(),
            isPlaying = c.isPlaying,
            buffering = c.playWhenReady && c.playbackState == Player.STATE_BUFFERING,
            error = c.playerError != null,
            nowPlaying = extras.getString(KEY_NOW_PLAYING).orEmpty(),
        )
    }
}
