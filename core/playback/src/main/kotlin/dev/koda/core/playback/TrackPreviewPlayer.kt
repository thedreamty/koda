package dev.koda.core.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackPreviewPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackController: PlaybackController
) {
    private var player: ExoPlayer? = null
    private val _playingKey = MutableStateFlow<String?>(null)
    val playingKey: StateFlow<String?> = _playingKey.asStateFlow()

    fun play(key: String, streamTrack: Track) {
        if (playbackController.state.value.isPlaying) {
            playbackController.togglePlayPause()
        }
        val exo = player ?: ExoPlayer.Builder(context).build().also { built ->
            built.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                        _playingKey.update { null }
                    }
                }
            })
            player = built
        }
        val itemBuilder = MediaItem.Builder()
            .setMediaId(key)
            .setUri(streamTrack.uri)
        if (!streamTrack.mimeType.isNullOrBlank()) {
            itemBuilder.setMimeType(streamTrack.mimeType)
        }
        exo.setMediaItem(itemBuilder.build())
        exo.prepare()
        exo.play()
        _playingKey.update { key }
    }

    fun stop() {
        player?.stop()
        player?.clearMediaItems()
        _playingKey.update { null }
    }
}
