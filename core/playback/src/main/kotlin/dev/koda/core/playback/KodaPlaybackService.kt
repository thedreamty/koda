package dev.koda.core.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class KodaPlaybackService : MediaSessionService() {
    @Inject
    lateinit var audioEqualizerManager: AudioEqualizerManager

    @Inject
    lateinit var audioVisualizerManager: AudioVisualizerManager

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_koda_media_notification)
            }
        )
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(audioVisualizerManager.audioProcessor))
                    .build()
            }
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.repeatMode = PlaybackModePrefs.toPlayerRepeatMode(PlaybackModePrefs(this).getRepeatMode())

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                currentAudioSessionId = audioSessionId
                audioEqualizerManager.attachToSession(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                audioVisualizerManager.syncClock(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    isPlaying = isPlaying,
                    speed = player.playbackParameters.speed
                )
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                audioVisualizerManager.onSeekOrTransition(
                    positionMs = newPosition.positionMs.coerceAtLeast(0L),
                    isPlaying = player.isPlaying,
                    speed = player.playbackParameters.speed
                )
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                audioVisualizerManager.onSeekOrTransition(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    isPlaying = player.isPlaying,
                    speed = player.playbackParameters.speed
                )
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                audioVisualizerManager.syncClock(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    isPlaying = player.isPlaying,
                    speed = playbackParameters.speed
                )
            }
        })

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val sessionActivity = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val builder = MediaSession.Builder(this, player)
        if (sessionActivity != null) {
            builder.setSessionActivity(sessionActivity)
        }
        mediaSession = builder.build()
        currentAudioSessionId = player.audioSessionId
        audioEqualizerManager.attachToSession(player.audioSessionId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0 || currentPlayer.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        audioVisualizerManager.release()
        audioEqualizerManager.release()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        currentAudioSessionId = 0
        super.onDestroy()
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "dev.koda.extra.OPEN_PLAYER"
        @Volatile
        var currentAudioSessionId: Int = 0
            private set
    }
}
