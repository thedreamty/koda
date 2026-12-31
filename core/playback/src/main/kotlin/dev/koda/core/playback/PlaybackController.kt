package dev.koda.core.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.model.PlaybackState
import dev.koda.core.model.RepeatMode
import dev.koda.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioVisualizerManager: AudioVisualizerManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val modePrefs = PlaybackModePrefs(context)
    private var controller: MediaController? = null
    private var connectJob: Job? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var upNextInsertOffset: Int = 0
    private var isShuffleOn: Boolean = modePrefs.isShuffleEnabled()
    private var savedRepeatMode: RepeatMode = modePrefs.getRepeatMode()
    private var originalQueue: List<Track> = emptyList()
    private val tracksByKey = LinkedHashMap<String, Track>()

    private val _state = MutableStateFlow(
        PlaybackState(
            shuffleEnabled = isShuffleOn,
            repeatMode = savedRepeatMode
        )
    )
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            ) {
                upNextInsertOffset = (upNextInsertOffset - 1).coerceAtLeast(0)
            }
            if (_state.value.sleepTimerEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                controller?.pause()
                clearSleepTimer()
            }
            val forceZero = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            controller?.let { player ->
                val transitionPos = if (forceZero) 0L else player.currentPosition.coerceAtLeast(0L)
                audioVisualizerManager.onSeekOrTransition(
                    transitionPos,
                    player.isPlaying,
                    player.playbackParameters.speed
                )
                syncFromPlayer(player, forcePositionZero = forceZero)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && _state.value.sleepTimerEndOfTrack) {
                clearSleepTimer()
            }
            controller?.let(::syncFromPlayer)
        }
    }

    init {
        ensureConnected()
    }

    private fun ensureConnected() {
        if (controller != null || connectJob?.isActive == true) return
        connectJob = scope.launch {
            try {
                val token = SessionToken(context, ComponentName(context, KodaPlaybackService::class.java))
                val built = MediaController.Builder(context, token).buildAsync().await()
                controller = built
                built.shuffleModeEnabled = false
                built.repeatMode = PlaybackModePrefs.toPlayerRepeatMode(savedRepeatMode)
                built.addListener(playerListener)
                syncFromPlayer(built)
            } catch (_: Exception) {
                controller = null
            }
        }
    }

    private suspend fun awaitController(): MediaController? {
        controller?.let { return it }
        ensureConnected()
        connectJob?.join()
        return controller
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, startShuffled: Boolean = false) {
        if (tracks.isEmpty()) return
        upNextInsertOffset = 0
        originalQueue = tracks
        val safeStartIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val effectiveQueue: List<Track>
        val effectiveIdx: Int
        when {
            startShuffled -> {
                isShuffleOn = true
                modePrefs.setShuffleEnabled(true)
                effectiveQueue = tracks.shuffled()
                effectiveIdx = 0
            }
            isShuffleOn -> {
                effectiveQueue = QueueShuffleHelper.shuffleAroundCurrent(tracks, safeStartIdx)
                effectiveIdx = 0
            }
            else -> {
                effectiveQueue = tracks
                effectiveIdx = safeStartIdx
            }
        }
        scope.launch {
            tracks.forEach { tracksByKey[mediaKey(it)] = it }
            val mediaItems = effectiveQueue.map(::toMediaItem)
            _state.update {
                it.copy(
                    queue = effectiveQueue,
                    currentIndex = effectiveIdx,
                    currentTrack = effectiveQueue[effectiveIdx],
                    durationMs = effectiveQueue[effectiveIdx].durationMs,
                    positionMs = 0L,
                    shuffleEnabled = isShuffleOn,
                    repeatMode = savedRepeatMode
                )
            }
            val player = awaitController() ?: return@launch
            player.shuffleModeEnabled = false
            player.repeatMode = PlaybackModePrefs.toPlayerRepeatMode(savedRepeatMode)
            player.setMediaItems(mediaItems, effectiveIdx, 0L)
            player.prepare()
            player.play()
            syncFromPlayer(player)
        }
    }

    fun playNext(track: Track) {
        scope.launch {
            tracksByKey[mediaKey(track)] = track
            val player = awaitController() ?: return@launch
            if (player.mediaItemCount == 0) {
                playQueue(listOf(track), 0)
                return@launch
            }
            val curIdx = player.currentMediaItemIndex
            val curUri = curIdx.takeIf { it in 0 until player.mediaItemCount }
                ?.let { player.getMediaItemAt(it).mediaId }
            val insertAt = (curIdx + 1 + upNextInsertOffset)
                .coerceAtMost(player.mediaItemCount)
            player.addMediaItem(insertAt, toMediaItem(track))
            upNextInsertOffset++
            if (!isShuffleOn) {
                originalQueue = snapshotQueue(player)
            } else {
                val origCurIdx = originalQueue.indexOfFirst { it.uri == curUri }
                originalQueue = if (origCurIdx >= 0) {
                    originalQueue.toMutableList().apply { add((origCurIdx + 1).coerceAtMost(size), track) }
                } else {
                    originalQueue + track
                }
            }
            syncFromPlayer(player)
        }
    }

    fun addToQueue(track: Track) {
        scope.launch {
            tracksByKey[mediaKey(track)] = track
            val player = awaitController() ?: return@launch
            if (player.mediaItemCount == 0) {
                playQueue(listOf(track), 0)
                return@launch
            }
            player.addMediaItem(toMediaItem(track))
            originalQueue = originalQueue + track
            syncFromPlayer(player)
        }
    }

    fun addAllToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        scope.launch {
            tracks.forEach { tracksByKey[mediaKey(it)] = it }
            val player = awaitController() ?: return@launch
            if (player.mediaItemCount == 0) {
                playQueue(tracks, 0)
                return@launch
            }
            player.addMediaItems(tracks.map(::toMediaItem))
            originalQueue = originalQueue + tracks
            syncFromPlayer(player)
        }
    }

    fun togglePlayPause() {
        val player = controller ?: run {
            ensureConnected()
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED && player.mediaItemCount > 0) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = controller ?: return
        val clamped = positionMs.coerceIn(0L, player.duration.coerceAtLeast(_state.value.durationMs))
        player.seekTo(clamped)
        audioVisualizerManager.onSeekOrTransition(clamped, player.isPlaying, player.playbackParameters.speed)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipNext() {
        val player = controller ?: return
        val cur = player.currentMediaItemIndex
        if (cur >= 0 && cur + 1 < player.mediaItemCount) {
            player.seekTo(cur + 1, 0L)
        } else if (player.mediaItemCount > 0) {
            player.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val player = controller ?: return
        if (player.currentPosition > 3_000L) {
            player.seekTo(0L)
            return
        }
        val cur = player.currentMediaItemIndex
        when {
            cur > 0 -> player.seekTo(cur - 1, 0L)
            player.repeatMode == Player.REPEAT_MODE_ALL && player.mediaItemCount > 1 ->
                player.seekTo(player.mediaItemCount - 1, 0L)
            player.mediaItemCount > 0 -> player.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val player = controller ?: return
        // Keep ExoPlayer's hidden ShuffleOrder off so queue, pager, and playback stay identical.
        player.shuffleModeEnabled = false
        val currentQueue = snapshotQueue(player)
        val curIdx = player.currentMediaItemIndex
        if (currentQueue.size <= 1 || curIdx !in currentQueue.indices) {
            isShuffleOn = !isShuffleOn
            modePrefs.setShuffleEnabled(isShuffleOn)
            syncFromPlayer(player)
            return
        }

        if (!isShuffleOn) {
            originalQueue = currentQueue
            val shuffled = QueueShuffleHelper.shuffleUpcoming(currentQueue, curIdx)
            if (curIdx + 1 < player.mediaItemCount) {
                player.removeMediaItems(curIdx + 1, player.mediaItemCount)
            }
            val rest = shuffled.drop(curIdx + 1).map(::toMediaItem)
            if (rest.isNotEmpty()) {
                player.addMediaItems(rest)
            }
            isShuffleOn = true
        } else {
            val curUri = currentQueue.getOrNull(curIdx)?.uri
            val (restored, newCurIdx) = QueueShuffleHelper.unshuffleAroundCurrent(
                originalQueue = originalQueue,
                currentQueue = currentQueue,
                currentTrackUri = curUri
            )
            if (curIdx + 1 < player.mediaItemCount) {
                player.removeMediaItems(curIdx + 1, player.mediaItemCount)
            }
            if (curIdx > 0) {
                player.removeMediaItems(0, curIdx)
            }
            val before = restored.take(newCurIdx).map(::toMediaItem)
            val after = restored.drop(newCurIdx + 1).map(::toMediaItem)
            if (before.isNotEmpty()) {
                player.addMediaItems(0, before)
            }
            if (after.isNotEmpty()) {
                player.addMediaItems(after)
            }
            isShuffleOn = false
            originalQueue = restored
        }
        upNextInsertOffset = 0
        modePrefs.setShuffleEnabled(isShuffleOn)
        syncFromPlayer(player)
    }

    fun cycleRepeatMode() {
        val nextMode = when (savedRepeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        savedRepeatMode = nextMode
        modePrefs.setRepeatMode(nextMode)
        val player = controller
        if (player != null) {
            player.repeatMode = PlaybackModePrefs.toPlayerRepeatMode(nextMode)
            syncFromPlayer(player)
        } else {
            _state.update { it.copy(repeatMode = nextMode) }
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, 0L)
            if (!player.isPlaying) player.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount) {
            val removedUri = player.getMediaItemAt(index).mediaId
            player.removeMediaItem(index)
            if (!isShuffleOn) {
                originalQueue = snapshotQueue(player)
            } else {
                val origIdx = originalQueue.indexOfFirst { it.uri == removedUri }
                if (origIdx >= 0) {
                    originalQueue = originalQueue.toMutableList().apply { removeAt(origIdx) }
                }
            }
            syncFromPlayer(player)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val player = controller ?: return
        if (fromIndex in 0 until player.mediaItemCount && toIndex in 0 until player.mediaItemCount && fromIndex != toIndex) {
            player.moveMediaItem(fromIndex, toIndex)
            if (!isShuffleOn) {
                originalQueue = snapshotQueue(player)
            }
            syncFromPlayer(player)
        }
    }

    fun clearUpcomingQueue() {
        val player = controller ?: return
        upNextInsertOffset = 0
        val currentIdx = player.currentMediaItemIndex
        if (currentIdx < 0) return
        val nextStart = currentIdx + 1
        if (nextStart < player.mediaItemCount) {
            player.removeMediaItems(nextStart, player.mediaItemCount)
            originalQueue = snapshotQueue(player)
            syncFromPlayer(player)
        }
    }

    fun removeTrackByUri(uri: String) {
        tracksByKey.remove(uri)
        originalQueue = originalQueue.filterNot { it.uri == uri }
        val player = controller ?: run {
            _state.update { st ->
                val filtered = st.queue.filterNot { it.uri == uri }
                val newCurrent = if (st.currentTrack?.uri == uri) filtered.firstOrNull() else st.currentTrack
                st.copy(queue = filtered, currentTrack = newCurrent, currentIndex = filtered.indexOfFirst { it.uri == newCurrent?.uri })
            }
            return
        }
        var removedAny = false
        for (i in player.mediaItemCount - 1 downTo 0) {
            if (player.getMediaItemAt(i).mediaId == uri) {
                player.removeMediaItem(i)
                removedAny = true
            }
        }
        if (player.mediaItemCount == 0) {
            player.stop()
            player.clearMediaItems()
            stopProgressTicker()
            isShuffleOn = false
            originalQueue = emptyList()
            _state.value = PlaybackState(audioSessionId = KodaPlaybackService.currentAudioSessionId)
        } else if (removedAny) {
            syncFromPlayer(player)
        }
    }

    fun stopAndClearQueue() {
        clearSleepTimer()
        stopProgressTicker()
        upNextInsertOffset = 0
        isShuffleOn = false
        originalQueue = emptyList()
        tracksByKey.clear()
        val player = controller
        if (player != null) {
            player.stop()
            player.clearMediaItems()
        }
        _state.value = PlaybackState(audioSessionId = KodaPlaybackService.currentAudioSessionId)
    }

    fun updateTrackMetadata(updated: Track) {
        tracksByKey[mediaKey(updated)] = updated
        originalQueue = originalQueue.map { if (it.uri == updated.uri) updated else it }
        _state.update { st ->
            val newQueue = st.queue.map { if (it.uri == updated.uri) updated else it }
            val newCurrent = if (st.currentTrack?.uri == updated.uri) updated else st.currentTrack
            st.copy(queue = newQueue, currentTrack = newCurrent)
        }
    }

    fun replaceTrackInQueue(oldUri: String, updatedTrack: Track) {
        tracksByKey.remove(oldUri)
        tracksByKey[mediaKey(updatedTrack)] = updatedTrack
        originalQueue = originalQueue.map { if (it.uri == oldUri) updatedTrack else it }
        val player = controller ?: run {
            _state.update { st ->
                val newQueue = st.queue.map { if (it.uri == oldUri) updatedTrack else it }
                val newCurrent = if (st.currentTrack?.uri == oldUri) updatedTrack else st.currentTrack
                st.copy(queue = newQueue, currentTrack = newCurrent)
            }
            return
        }
        val newItem = toMediaItem(updatedTrack)
        var replacedCurrent = false
        var replacedAny = false
        for (i in 0 until player.mediaItemCount) {
            if (player.getMediaItemAt(i).mediaId == oldUri) {
                val isCurrent = i == player.currentMediaItemIndex
                val wasPlayWhenReady = player.playWhenReady
                player.replaceMediaItem(i, newItem)
                replacedAny = true
                if (isCurrent) {
                    replacedCurrent = true
                    player.seekTo(i, 0L)
                    player.playWhenReady = wasPlayWhenReady
                }
            }
        }
        if (replacedAny || replacedCurrent) {
            syncFromPlayer(player)
        } else {
            _state.update { st ->
                val newQueue = st.queue.map { if (it.uri == oldUri) updatedTrack else it }
                val newCurrent = if (st.currentTrack?.uri == oldUri) updatedTrack else st.currentTrack
                st.copy(queue = newQueue, currentTrack = newCurrent)
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val player = controller ?: return
        player.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun startSleepTimer(minutes: Int) {
        clearSleepTimer()
        if (minutes <= 0) return
        val totalMs = minutes * 60_000L
        _state.update { it.copy(sleepTimerRemainingMs = totalMs, sleepTimerEndOfTrack = false) }
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L && isActive) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
            }
            if (isActive) {
                controller?.pause()
                clearSleepTimer()
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        clearSleepTimer()
        _state.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = true) }
    }

    fun clearSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = false) }
    }

    private fun snapshotQueue(player: Player): List<Track> = buildList {
        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            val cached = tracksByKey[item.mediaId]
            if (cached != null) {
                add(cached)
            } else {
                add(fallbackTrackFromMediaItem(item, i.toLong()))
            }
        }
    }

    private fun syncFromPlayer(player: Player, forcePositionZero: Boolean = false) {
        val prevState = _state.value
        val queue = snapshotQueue(player)
        val currentIdx = player.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val currentTrack = currentIdx.takeIf { it >= 0 }?.let { queue[it] }
        val duration = player.duration.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        val repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        val isPlaying = player.isPlaying
        val rawPosMs = player.currentPosition.coerceAtLeast(0L)
        val trackChanged = currentTrack?.uri != prevState.currentTrack?.uri
        val stalePrevEndPos = trackChanged &&
            rawPosMs > 5_000L &&
            prevState.durationMs > 10_000L &&
            rawPosMs >= prevState.durationMs - 2_000L
        val posMs = if (forcePositionZero || stalePrevEndPos) 0L else rawPosMs
        val speed = player.playbackParameters.speed
        audioVisualizerManager.syncClock(posMs, isPlaying, speed)

        _state.update {
            it.copy(
                currentTrack = currentTrack,
                queue = queue,
                currentIndex = currentIdx,
                isPlaying = isPlaying,
                positionMs = posMs,
                durationMs = duration,
                shuffleEnabled = isShuffleOn,
                repeatMode = repeatMode,
                playbackSpeed = speed,
                audioSessionId = KodaPlaybackService.currentAudioSessionId
            )
        }

        if (isPlaying) {
            startProgressTicker()
        } else {
            stopProgressTicker()
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val player = controller
                if (player != null && player.isPlaying) {
                    val posMs = player.currentPosition.coerceAtLeast(0L)
                    val duration = player.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    audioVisualizerManager.syncClock(posMs, true, player.playbackParameters.speed)
                    val current = _state.value
                    if (posMs != current.positionMs || duration != current.durationMs) {
                        _state.update {
                            it.copy(
                                positionMs = posMs,
                                durationMs = duration
                            )
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun mediaKey(track: Track): String = track.uri

    private fun toMediaItem(track: Track): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUri?.let(Uri::parse))
            .build()

        val itemBuilder = MediaItem.Builder()
            .setMediaId(mediaKey(track))
            .setUri(track.uri)
            .setMediaMetadata(metadata)
        if (track.uri.startsWith("http", ignoreCase = true) && !track.mimeType.isNullOrBlank()) {
            itemBuilder.setMimeType(track.mimeType)
        }
        return itemBuilder.build()
    }

    private fun fallbackTrackFromMediaItem(item: MediaItem, fallbackId: Long): Track = Track(
        id = fallbackId,
        uri = item.localConfiguration?.uri?.toString() ?: item.mediaId,
        title = item.mediaMetadata.title?.toString().orEmpty(),
        artist = item.mediaMetadata.artist?.toString().orEmpty(),
        album = item.mediaMetadata.albumTitle?.toString().orEmpty(),
        albumId = 0L,
        artworkUri = item.mediaMetadata.artworkUri?.toString(),
        durationMs = 0L
    )
}
