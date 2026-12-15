package com.roomscreens.contentmedia

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

data class MediaPlaybackState(
    val sourceUri: String = "",
    val isPlaying: Boolean = false,
    val speed: Float = 1.0f,
    val muted: Boolean = false,
    val isExpandedToForwardView: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/**
 * Local media panel controller powered by Media3 ExoPlayer (sections 9.2, 9.3, R-22, R-23).
 * Uses Photo Picker / SAF URIs so no broad storage permission is ever required.
 */
class MediaPanelController(
    context: Context,
    private val onStateChanged: (MediaPlaybackState) -> Unit,
) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build()
    private val speeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
    private var speedIndex = 1
    private var state = MediaPlaybackState()

    init {
        player.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    emitState(state.copy(isPlaying = isPlaying, positionMs = player.currentPosition, durationMs = player.duration.coerceAtLeast(0L)))
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    emitState(state.copy(positionMs = player.currentPosition, durationMs = player.duration.coerceAtLeast(0L)))
                }
            },
        )
    }

    fun loadUri(uri: Uri) {
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        emitState(state.copy(sourceUri = uri.toString(), isPlaying = true))
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun pause() {
        player.pause()
    }

    fun seekRelativeMs(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        player.seekTo(target)
        emitState(state.copy(positionMs = target))
    }

    fun cycleSpeed(): Float {
        speedIndex = (speedIndex + 1) % speeds.size
        val next = speeds[speedIndex]
        player.playbackParameters = PlaybackParameters(next)
        emitState(state.copy(speed = next))
        return next
    }

    fun toggleMute(): Boolean {
        val nextMuted = !state.muted
        player.volume = if (nextMuted) 0f else 1f
        emitState(state.copy(muted = nextMuted))
        return nextMuted
    }

    fun toggleExpandForwardView(): Boolean {
        val expanded = !state.isExpandedToForwardView
        emitState(state.copy(isExpandedToForwardView = expanded))
        return expanded
    }

    fun createPlayerView(context: Context): android.view.View =
        PlayerView(context).apply {
            this.player = this@MediaPanelController.player
            useController = false
        }

    fun attachVideoSurface(surface: android.view.Surface?) {
        player.setVideoSurface(surface)
    }

    fun currentState(): MediaPlaybackState = state

    fun release() {
        player.release()
    }

    private fun emitState(next: MediaPlaybackState) {
        state = next
        onStateChanged(next)
    }
}
