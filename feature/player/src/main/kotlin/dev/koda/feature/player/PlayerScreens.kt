package dev.koda.feature.player

import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.koda.core.model.ArtistProfile
import dev.koda.core.model.TrackSource
import dev.koda.data.importer.ArtistInfoResolver
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.koda.core.designsystem.AnimatedEqualizerBars
import dev.koda.core.designsystem.ArtworkImage
import dev.koda.core.designsystem.ArtworkPalette
import dev.koda.core.designsystem.CoverPickerSheet
import dev.koda.core.designsystem.EqualizerSheet
import dev.koda.core.designsystem.ExpressiveIconButton
import dev.koda.core.designsystem.ExpressivePlayButton
import dev.koda.core.designsystem.ExpressiveToggleIconButton
import dev.koda.core.designsystem.KodaMotion
import dev.koda.core.designsystem.KodaPolygonShapes
import dev.koda.core.designsystem.PaletteExtractor
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.ReplaceTrackSheet
import dev.koda.core.designsystem.RotatingMorphShape
import dev.koda.core.designsystem.SquigglySlider
import dev.koda.core.designsystem.TabularNumStyle
import dev.koda.core.designsystem.TrackEditorSheet
import dev.koda.core.designsystem.formatMetadataLookupError
import dev.koda.core.designsystem.readCompressedCoverBytes
import dev.koda.core.model.CoverArtCandidate
import dev.koda.core.model.EqualizerState
import dev.koda.core.model.LyricsTranslationDisplayMode
import dev.koda.core.model.MetadataLookupResult
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.PlaybackState
import dev.koda.core.model.Playlist
import dev.koda.core.model.RepeatMode
import dev.koda.core.model.Track
import dev.koda.core.model.formatDuration
import dev.koda.core.playback.AudioEqualizerManager
import dev.koda.core.playback.AudioVisualizerManager
import dev.koda.core.playback.PlaybackController
import dev.koda.core.playback.TrackPreviewPlayer
import dev.koda.core.playback.VisualizerFrame
import dev.koda.data.importer.CoverArtResolver
import dev.koda.data.importer.LrcParser
import dev.koda.data.importer.LrclibLyricsResolver
import dev.koda.data.importer.LyricLine
import dev.koda.data.importer.LyricsTranslationResult
import dev.koda.data.importer.LyricsTranslator
import dev.koda.data.importer.TrackDownloadManager
import dev.koda.data.library.AudioMetadataSanitizer
import dev.koda.data.library.EqSavedConfig
import dev.koda.data.library.LibraryRepository
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

sealed interface LyricsWaitState {
    data object None : LyricsWaitState
    data class Countdown(val seconds: Int) : LyricsWaitState
    data class Instrumental(val progress: Float) : LyricsWaitState
}

object LyricsTimingHelper {
    private const val COUNTDOWN_WINDOW_MS = 3_200L
    private const val MIN_INTRO_WAIT_MS = 3_500L
    private const val MIN_GAP_FOR_BREAK_MS = 8_000L
    private const val BREAK_ENTER_DELAY_MS = 3_500L

    fun computeWaitState(
        lines: List<LyricLine>,
        positionMs: Long,
        activeLineIdx: Int
    ): LyricsWaitState {
        if (lines.isEmpty()) return LyricsWaitState.None
        if (activeLineIdx < 0) {
            val firstMs = lines.first().timeMs ?: return LyricsWaitState.None
            val remaining = firstMs - positionMs
            if (remaining <= 0L) return LyricsWaitState.None
            if (firstMs < MIN_INTRO_WAIT_MS) return LyricsWaitState.None
            return if (remaining <= COUNTDOWN_WINDOW_MS) {
                val secs = ((remaining + 999L) / 1_000L).toInt().coerceIn(1, 3)
                LyricsWaitState.Countdown(secs)
            } else {
                val prog = (positionMs.toFloat() / (firstMs - COUNTDOWN_WINDOW_MS).coerceAtLeast(1L).toFloat())
                    .coerceIn(0f, 1f)
                LyricsWaitState.Instrumental(prog)
            }
        }
        val cur = lines.getOrNull(activeLineIdx) ?: return LyricsWaitState.None
        val next = lines.getOrNull(activeLineIdx + 1) ?: return LyricsWaitState.None
        val curMs = cur.timeMs ?: return LyricsWaitState.None
        val nextMs = next.timeMs ?: return LyricsWaitState.None
        val gap = nextMs - curMs
        if (gap < MIN_GAP_FOR_BREAK_MS) return LyricsWaitState.None
        val elapsed = positionMs - curMs
        val remaining = nextMs - positionMs
        if (elapsed < BREAK_ENTER_DELAY_MS || remaining <= 0L) return LyricsWaitState.None
        return if (remaining <= COUNTDOWN_WINDOW_MS) {
            val secs = ((remaining + 999L) / 1_000L).toInt().coerceIn(1, 3)
            LyricsWaitState.Countdown(secs)
        } else {
            val waitWindow = (gap - BREAK_ENTER_DELAY_MS - COUNTDOWN_WINDOW_MS).coerceAtLeast(1L)
            val prog = ((elapsed - BREAK_ENTER_DELAY_MS).toFloat() / waitWindow.toFloat()).coerceIn(0f, 1f)
            LyricsWaitState.Instrumental(prog)
        }
    }
}

internal fun shouldJumpQueueFromPager(
    showLyrics: Boolean,
    isScrolling: Boolean,
    isProgrammaticScroll: Boolean,
    hasUserDragged: Boolean,
    settledPage: Int,
    currentIdx: Int,
    queueSize: Int
): Boolean {
    return !showLyrics &&
        !isScrolling &&
        !isProgrammaticScroll &&
        hasUserDragged &&
        settledPage != currentIdx &&
        settledPage in 0 until queueSize
}

internal fun shouldSnapSmoothLyricsPosition(
    playerPosMs: Long,
    predictedMs: Double,
    smoothPosMs: Long
): Boolean = abs(playerPosMs - predictedMs) > 450.0 || abs(smoothPosMs - playerPosMs) > 500L

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val playbackController: PlaybackController,
    private val libraryRepository: LibraryRepository,
    private val lyricsResolver: LrclibLyricsResolver,
    private val lyricsTranslator: LyricsTranslator,
    private val coverArtResolver: CoverArtResolver,
    private val artistInfoResolver: ArtistInfoResolver,
    private val trackDownloadManager: TrackDownloadManager,
    private val trackPreviewPlayer: TrackPreviewPlayer,
    val audioEqualizerManager: AudioEqualizerManager,
    private val audioVisualizerManager: AudioVisualizerManager,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    val playbackState: StateFlow<PlaybackState> = playbackController.state
    val equalizerState: StateFlow<EqualizerState> = audioEqualizerManager.state
    val beatLevel: StateFlow<Float> = audioVisualizerManager.beatLevel
    val visualizerEnabled: StateFlow<Boolean> = settingsRepository.settings
        .map { it.visualizerEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val wordByWordLyrics: StateFlow<Boolean> = settingsRepository.settings
        .map { it.wordByWordLyrics }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val translationDisplayMode: StateFlow<LyricsTranslationDisplayMode> = settingsRepository.settings
        .map { it.lyricsTranslationDisplayMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsTranslationDisplayMode.BILINGUAL)

    private val _translationEnabled = MutableStateFlow(false)
    val translationEnabled: StateFlow<Boolean> = _translationEnabled.asStateFlow()

    private val _isTranslatingLyrics = MutableStateFlow(false)
    val isTranslatingLyrics: StateFlow<Boolean> = _isTranslatingLyrics.asStateFlow()

    private val _isDownloadingModel = MutableStateFlow(false)
    val isDownloadingModel: StateFlow<Boolean> = _isDownloadingModel.asStateFlow()

    private val _translatedLyricsByUri = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val translatedLyricsByUri: StateFlow<Map<String, List<String>>> = _translatedLyricsByUri.asStateFlow()

    private val _translationStatusByUri = MutableStateFlow<Map<String, LyricsTranslationResult>>(emptyMap())
    val translationStatusByUri: StateFlow<Map<String, LyricsTranslationResult>> = _translationStatusByUri.asStateFlow()

    private var translationJob: Job? = null

    fun setTranslationDisplayMode(mode: LyricsTranslationDisplayMode) {
        viewModelScope.launch {
            settingsRepository.setLyricsTranslationDisplayMode(mode)
        }
    }

    fun toggleTranslation(trackUri: String, lines: List<String>) {
        val next = !_translationEnabled.value
        _translationEnabled.value = next
        if (next) {
            translateTrackIfEnabled(trackUri, lines, forceRefresh = false)
        } else {
            translationJob?.cancel()
            _isTranslatingLyrics.value = false
        }
    }

    fun translateTrackIfEnabled(trackUri: String, lines: List<String>, forceRefresh: Boolean = false) {
        if (!_translationEnabled.value || lines.isEmpty()) return
        if (!forceRefresh && _translatedLyricsByUri.value[trackUri]?.size == lines.size) return
        translationJob?.cancel()
        translationJob = viewModelScope.launch {
            _isTranslatingLyrics.value = true
            try {
                val res = lyricsTranslator.translateLyrics(trackUri, lines, forceRefresh)
                _translationStatusByUri.update { it + (trackUri to res) }
                if (res is LyricsTranslationResult.Success) {
                    _translatedLyricsByUri.update { it + (trackUri to res.lines) }
                }
            } finally {
                _isTranslatingLyrics.value = false
            }
        }
    }

    fun downloadMissingModelsAndRetry(langCodes: List<String>, trackUri: String, lines: List<String>) {
        if (langCodes.isEmpty() || _isDownloadingModel.value) return
        viewModelScope.launch {
            _isDownloadingModel.value = true
            try {
                var failedMsg: String? = null
                for (code in langCodes) {
                    lyricsTranslator.downloadMlKitModel(code).onFailure { err ->
                        failedMsg = err.message ?: "Download failed"
                    }
                }
                if (failedMsg != null) {
                    _translationStatusByUri.update {
                        it + (trackUri to LyricsTranslationResult.Error(failedMsg!!))
                    }
                } else {
                    translateTrackIfEnabled(trackUri, lines, forceRefresh = true)
                }
            } finally {
                _isDownloadingModel.value = false
            }
        }
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setVisualizerEnabled(enabled)
        }
    }

    fun updateVisualizerSession(active: Boolean, isPlaying: Boolean) {
        audioVisualizerManager.setActive(active, isPlaying)
    }

    fun stopVisualizer() {
        audioVisualizerManager.release()
    }

    fun sampleVisualizerFrame(): VisualizerFrame = audioVisualizerManager.sampleCurrentFrame()

    init {
        viewModelScope.launch {
            val saved = settingsRepository.eqConfig.first()
            audioEqualizerManager.applySavedConfig(
                enabled = saved.enabled,
                presetId = saved.presetId,
                bandLevelsMb = saved.bandLevelsMb,
                bassBoostStrength = saved.bassBoostStrength
            )
        }
    }

    fun ensureEqAttached() {
        audioEqualizerManager.ensureAttached()
    }

    fun setEqEnabled(enabled: Boolean) {
        audioEqualizerManager.setEnabled(enabled)
        persistEq()
    }

    fun selectEqPreset(presetId: Int) {
        audioEqualizerManager.selectPreset(presetId)
        persistEq()
    }

    fun setEqBandLevel(index: Int, levelMb: Int) {
        audioEqualizerManager.setBandLevel(index, levelMb)
        persistEq()
    }

    fun setEqBassBoost(strength: Int) {
        audioEqualizerManager.setBassBoost(strength)
        persistEq()
    }

    fun resetEq() {
        audioEqualizerManager.reset()
        persistEq()
    }

    private fun persistEq() {
        val st = audioEqualizerManager.state.value
        viewModelScope.launch {
            settingsRepository.saveEqConfig(
                EqSavedConfig(
                    enabled = st.enabled,
                    presetId = st.selectedPresetId,
                    bandLevelsMb = st.bands.map { it.levelMb },
                    bassBoostStrength = st.bassBoostStrength
                )
            )
        }
    }

    val allTracks: StateFlow<List<Track>> = libraryRepository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<Playlist>> = libraryRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artworkTintEnabled: StateFlow<Boolean> = settingsRepository.settings
        .map { it.artworkTint }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _isFetchingLyrics = MutableStateFlow(false)
    val isFetchingLyrics: StateFlow<Boolean> = _isFetchingLyrics.asStateFlow()

    private val _fetchedLyricsOverride = MutableStateFlow<Map<String, String>>(emptyMap())
    val fetchedLyricsOverride: StateFlow<Map<String, String>> = _fetchedLyricsOverride.asStateFlow()

    private val _lyricsErrors = MutableStateFlow<Map<String, MetadataLookupResult.Failure>>(emptyMap())
    val lyricsErrors: StateFlow<Map<String, MetadataLookupResult.Failure>> = _lyricsErrors.asStateFlow()

    val previewPlayingKey: StateFlow<String?> = trackPreviewPlayer.playingKey
    private var lyricsFetchJob: Job? = null
    private var lyricsUpgradeJob: Job? = null
    private var lyricsRequestToken: Long = 0L
    private val attemptedWordSyncUpgrade = mutableSetOf<String>()

    private val _artistProfiles = MutableStateFlow<Map<String, ArtistProfile?>>(emptyMap())
    val artistProfiles: StateFlow<Map<String, ArtistProfile?>> = _artistProfiles.asStateFlow()
    private val inFlightArtists = mutableSetOf<String>()

    fun loadArtistProfile(artistName: String) {
        if (artistName.isBlank()) return
        val existing = _artistProfiles.value[artistName]
        if (existing != null && !existing.avatarUrl.isNullOrBlank()) return
        if (!inFlightArtists.add(artistName)) return
        viewModelScope.launch {
            try {
                val profile = artistInfoResolver.getArtistProfile(artistName)
                if (profile != null) {
                    _artistProfiles.update { it + (artistName to profile) }
                }
            } finally {
                inFlightArtists.remove(artistName)
            }
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            libraryRepository.addTrackToPlaylist(playlistId, track)
        }
    }

    fun toggleFavorite(trackId: Long) {
        if (trackId <= 0L) return
        viewModelScope.launch {
            libraryRepository.toggleFavorite(trackId)
        }
    }

    fun loadLyricsForTrack(track: Track, forceRefresh: Boolean = false) {
        val existing = _fetchedLyricsOverride.value[track.uri]?.takeIf { it.isNotBlank() }
            ?: track.lyrics?.takeIf { it.isNotBlank() }
        val existingBroken = existing != null && LrcParser.hasDegenerateTimestamps(existing)
        if (!forceRefresh && existing != null && !existingBroken) {
            lyricsFetchJob?.cancel()
            lyricsRequestToken++
            _isFetchingLyrics.update { false }
            _lyricsErrors.update { it - track.uri }
            // Silently upgrade cached line-only/plain lyrics when word-by-word mode is enabled.
            if (wordByWordLyrics.value && !existing.contains('<') && attemptedWordSyncUpgrade.add(track.uri)) {
                lyricsUpgradeJob?.cancel()
                val reqUri = track.uri
                lyricsUpgradeJob = viewModelScope.launch {
                    val upgraded = lyricsResolver.findWordSyncedLyrics(track.title, track.artist, track.durationMs)
                    if (!upgraded.isNullOrBlank()) {
                        _fetchedLyricsOverride.update { it + (reqUri to upgraded) }
                        if (track.id > 0L) {
                            libraryRepository.updateTrackLyrics(track.id, upgraded)
                            playbackController.updateTrackMetadata(track.copy(lyrics = upgraded))
                        }
                    }
                }
            }
            return
        }
        lyricsUpgradeJob?.cancel()
        lyricsFetchJob?.cancel()
        val requestUri = track.uri
        val requestToken = ++lyricsRequestToken
        if (forceRefresh) {
            attemptedWordSyncUpgrade.add(requestUri)
        }
        lyricsFetchJob = viewModelScope.launch {
            _isFetchingLyrics.update { true }
            _lyricsErrors.update { it - requestUri }
            try {
                when (val result = lyricsResolver.findLyricsDetailed(track.title, track.artist, track.durationMs)) {
                    is MetadataLookupResult.Success -> {
                        val found = result.data
                        _fetchedLyricsOverride.update { it + (requestUri to found) }
                        _lyricsErrors.update { it - requestUri }
                        _translatedLyricsByUri.update { it - requestUri }
                        _translationStatusByUri.update { it - requestUri }
                        if (track.id > 0L) {
                            libraryRepository.updateTrackLyrics(track.id, found)
                            playbackController.updateTrackMetadata(track.copy(lyrics = found))
                        }
                    }
                    is MetadataLookupResult.Failure -> {
                        _lyricsErrors.update { it + (requestUri to result) }
                    }
                }
            } finally {
                if (requestToken == lyricsRequestToken) {
                    _isFetchingLyrics.update { false }
                }
            }
        }
    }

    suspend fun searchCoverCandidates(title: String, artist: String): MetadataLookupResult<List<CoverArtCandidate>> {
        return coverArtResolver.searchArtworkCandidates(title, artist)
    }

    suspend fun downloadCoverBytesDetailed(url: String): MetadataLookupResult<ByteArray> {
        return coverArtResolver.downloadBytesDetailed(url)
    }

    suspend fun applyCoverCandidate(track: Track, candidate: CoverArtCandidate): MetadataLookupResult<String> {
        if (track.id <= 0L) {
            return MetadataLookupResult.Failure(dev.koda.core.model.MetadataLookupFailure.UNKNOWN)
        }
        val bytesRes = coverArtResolver.downloadBytesDetailed(candidate.coverUrl)
        val bytes = when (bytesRes) {
            is MetadataLookupResult.Success -> bytesRes.data
            is MetadataLookupResult.Failure -> return bytesRes
        }
        val savedUri = libraryRepository.updateTrackCover(
            trackId = track.id,
            uri = track.uri,
            coverBytes = bytes,
            remoteUrl = candidate.coverUrl
        ) ?: return MetadataLookupResult.Failure(dev.koda.core.model.MetadataLookupFailure.UNKNOWN)
        playbackController.updateTrackMetadata(track.copy(artworkUri = savedUri))
        return MetadataLookupResult.Success(savedUri)
    }

    suspend fun saveTrackEdits(
        track: Track,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newCoverBytes: ByteArray?,
        newCoverRemoteUrl: String? = null
    ): Boolean {
        if (track.id <= 0L) return false
        val updated = libraryRepository.updateTrackMetadata(
            trackId = track.id,
            uri = track.uri,
            title = newTitle,
            artist = newArtist,
            album = newAlbum,
            newCoverBytes = newCoverBytes,
            newCoverRemoteUrl = newCoverRemoteUrl
        ) ?: return false
        playbackController.updateTrackMetadata(updated)
        return true
    }

    suspend fun searchReplacementCandidates(query: String): Result<List<OnlineSearchResult>> =
        trackDownloadManager.searchReplacementCandidates(query)

    suspend fun replaceTrackAudio(track: Track, selected: OnlineSearchResult): Result<Track> {
        trackPreviewPlayer.stop()
        val oldUri = track.uri
        return trackDownloadManager.replaceTrackAudio(track, selected).onSuccess { updated ->
            playbackController.replaceTrackInQueue(oldUri, updated)
        }
    }

    suspend fun replaceTrackWithLocalFile(track: Track, uri: Uri): Result<Track> {
        trackPreviewPlayer.stop()
        val oldUri = track.uri
        return libraryRepository.replaceTrackFile(
            existingTrack = track,
            newUri = uri,
            newSource = TrackSource.LOCAL_FILE,
            folderName = "Imported"
        ).onSuccess { updated ->
            playbackController.replaceTrackInQueue(oldUri, updated)
        }
    }

    suspend fun toggleReplacementPreview(item: OnlineSearchResult) {
        if (trackPreviewPlayer.playingKey.value == item.videoUrl) {
            trackPreviewPlayer.stop()
            return
        }
        val streamTrack = trackDownloadManager.resolveOnlineStreamForPlayback(item).getOrNull() ?: return
        trackPreviewPlayer.play(item.videoUrl, streamTrack)
    }

    fun stopReplacementPreview() {
        trackPreviewPlayer.stop()
    }

    fun deleteTrack(track: Track, deleteFile: Boolean) {
        viewModelScope.launch {
            libraryRepository.deleteTrack(track, deleteFile)
            playbackController.removeTrackByUri(track.uri)
        }
    }
}

@Composable
private fun NowPlayingArtworkPager(
    pagerState: PagerState,
    queue: List<Track>,
    safeCurrentIdx: Int,
    playingScale: Float,
    visualizerEnabled: Boolean,
    activeVisualizer: Boolean,
    playbackSpeed: Float,
    sampleVisualizerFrame: () -> VisualizerFrame
) {
    // Isolate 60/120 Hz beat state inside the pager so the rest of NowPlayingScreen stays idle.
    var livePulse by remember { mutableFloatStateOf(0f) }
    var liveKick by remember { mutableFloatStateOf(0f) }
    var maskRotation by remember { mutableFloatStateOf(0f) }
    var rotVelocity by remember { mutableFloatStateOf(0f) }
    val latestSpeed by rememberUpdatedState(playbackSpeed)

    LaunchedEffect(activeVisualizer) {
        if (!activeVisualizer) {
            var lastNanos = 0L
            while (livePulse > 0.005f || liveKick > 0.005f) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        val k = 1f - exp(-dtSec / 0.12f)
                        livePulse *= (1f - k)
                        liveKick *= (1f - k)
                        rotVelocity *= (1f - k)
                        maskRotation = (maskRotation + dtSec * rotVelocity) % 360f
                    }
                    lastNanos = frameNanos
                }
            }
            livePulse = 0f
            liveKick = 0f
            rotVelocity = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val frame = sampleVisualizerFrame()
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val tempoFactor = ((frame.bpm / 120f) * latestSpeed).coerceIn(0.45f, 2.2f)
                    val releaseTau = ((60f / frame.bpm.coerceIn(60f, 195f)) * 0.24f).coerceIn(0.09f, 0.24f)
                    val pulseTau = if (frame.pulse > livePulse) 0.018f else releaseTau
                    val pulseAlpha = 1f - exp(-dtSec / pulseTau)
                    livePulse += (frame.pulse - livePulse) * pulseAlpha

                    val kickTau = if (frame.beatKick > liveKick) 0.014f else 0.11f
                    val kickAlpha = 1f - exp(-dtSec / kickTau)
                    liveKick += (frame.beatKick - liveKick) * kickAlpha

                    val targetRotSpeed = 14f * tempoFactor + frame.beatKick * 72f
                    val rotAlpha = 1f - exp(-dtSec / 0.065f)
                    rotVelocity += (targetRotSpeed - rotVelocity) * rotAlpha
                    maskRotation = (maskRotation + dtSec * rotVelocity) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 12.dp),
        pageSpacing = 14.dp,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val pageTrack = queue[page]
        val useVisualizerShape = page == safeCurrentIdx && (visualizerEnabled || livePulse > 0.01f || liveKick > 0.01f)
        val coverShape = if (useVisualizerShape) {
            RotatingMorphShape(
                morph = KodaPolygonShapes.ArtworkVisualizerMorph,
                progress = (0.06f + livePulse * 0.72f + liveKick * 0.22f).coerceIn(0f, 0.96f),
                rotationDegrees = maskRotation
            )
        } else {
            RoundedCornerShape(30.dp)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer {
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                        val clamped = abs(pageOffset).coerceIn(0f, 1f)
                        val pagerScale = lerp(0.88f, 1f, 1f - clamped)
                        val beatScale = if (page == safeCurrentIdx && useVisualizerShape) {
                            1f + livePulse * 0.068f + liveKick * 0.025f
                        } else 1f
                        val effectiveScale = if (page == safeCurrentIdx) pagerScale * playingScale * beatScale else pagerScale
                        scaleX = effectiveScale
                        scaleY = effectiveScale
                        alpha = lerp(0.58f, 1f, 1f - clamped)
                    },
                contentAlignment = Alignment.Center
            ) {
                ArtworkImage(
                    artworkUri = pageTrack.artworkUri,
                    contentDescription = pageTrack.title,
                    shape = coverShape,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun MiniPlayerHost(
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.playbackState.collectAsStateWithLifecycle()
    val artworkTintEnabled by viewModel.artworkTintEnabled.collectAsStateWithLifecycle()
    if (state.currentTrack == null) return

    MiniPlayerDock(
        state = state,
        artworkTintEnabled = artworkTintEnabled,
        onExpand = onExpand,
        onTogglePlayPause = viewModel.playbackController::togglePlayPause,
        onSkipNext = viewModel.playbackController::skipNext,
        onSkipPrevious = viewModel.playbackController::skipPrevious,
        modifier = modifier
    )
}

@Composable
fun MiniPlayerDock(
    state: PlaybackState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    artworkTintEnabled: Boolean = true
) {
    val track = state.currentTrack ?: return
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val baseCardColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val fallbackPrimary = MaterialTheme.colorScheme.primary
    val fallbackOnPrimary = MaterialTheme.colorScheme.onPrimary
    var artPalette by remember { mutableStateOf<ArtworkPalette?>(null) }

    LaunchedEffect(track.artworkUri, artworkTintEnabled, isDark) {
        artPalette = if (artworkTintEnabled) {
            val loader = SingletonImageLoader.get(context)
            PaletteExtractor.extractPalette(context, loader, track.artworkUri, isDark)
        } else null
    }

    val animatedCardBg by animateColorAsState(
        targetValue = if (artPalette != null) {
            colorLerp(baseCardColor, artPalette!!.surfaceAccent, 0.62f)
        } else baseCardColor,
        animationSpec = KodaMotion.effectsSpring(),
        label = "miniBg"
    )
    val animatedAccent by animateColorAsState(
        targetValue = artPalette?.primaryAccent ?: fallbackPrimary,
        animationSpec = KodaMotion.effectsSpring(),
        label = "miniAccent"
    )
    val animatedOnAccent by animateColorAsState(
        targetValue = artPalette?.onPrimaryAccent ?: fallbackOnPrimary,
        animationSpec = KodaMotion.effectsSpring(),
        label = "miniOnAccent"
    )

    val ringTrackColor = if (isDark) {
        Color.White.copy(alpha = 0.20f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    }
    val dotColor = if (isDark) colorLerp(animatedAccent, Color.White, 0.45f) else animatedAccent
    val transportBg = if (isDark) {
        Color.Black.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    }

    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 520f),
        label = "miniPlayScale"
    )
    val playBtnCorner by animateDpAsState(
        targetValue = if (state.isPlaying || playPressed) 13.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "miniPlayCorner"
    )

    val swipeThreshold = 100f
    val dragOffsetX = remember { Animatable(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var crossedThreshold by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val swipeRatio = (abs(dragOffsetX.value) / swipeThreshold).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
    ) {
        if (abs(dragOffsetX.value) > 8f) {
            Surface(
                shape = CircleShape,
                color = animatedAccent.copy(alpha = 0.22f),
                modifier = Modifier.matchParentSize()
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    if (dragOffsetX.value > 0f) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            tint = animatedAccent.copy(alpha = 0.45f + swipeRatio * 0.55f),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(26.dp)
                                .graphicsLayer {
                                    val s = 0.8f + swipeRatio * 0.35f
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = animatedAccent.copy(alpha = 0.45f + swipeRatio * 0.55f),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(26.dp)
                                .graphicsLayer {
                                    val s = 0.8f + swipeRatio * 0.35f
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = dragOffsetX.value * 0.58f
                    alpha = 1f - swipeRatio * 0.12f
                }
                .pointerInput(track.uri) {
                    detectHorizontalDragGestures(
                        onDragStart = { crossedThreshold = false },
                        onHorizontalDrag = { _, dragAmount ->
                            val next = (dragOffsetX.value + dragAmount).coerceIn(-180f, 180f)
                            val nowCrossed = abs(next) >= swipeThreshold
                            if (nowCrossed && !crossedThreshold) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            crossedThreshold = nowCrossed
                            scope.launch { dragOffsetX.snapTo(next) }
                        },
                        onDragEnd = {
                            val finalX = dragOffsetX.value
                            if (finalX <= -swipeThreshold) onSkipNext()
                            else if (finalX >= swipeThreshold) onSkipPrevious()
                            crossedThreshold = false
                            scope.launch { dragOffsetX.animateTo(0f, KodaMotion.scaleSpring()) }
                        },
                        onDragCancel = {
                            crossedThreshold = false
                            scope.launch { dragOffsetX.animateTo(0f, KodaMotion.scaleSpring()) }
                        }
                    )
                }
                .pointerInput(track.uri) {
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onVerticalDrag = { _, dragAmount -> dragY += dragAmount },
                        onDragEnd = {
                            if (dragY < -60f) onExpand()
                            dragY = 0f
                        }
                    )
                },
            shape = CircleShape,
            color = animatedCardBg,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            onClick = onExpand
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, top = 7.dp, bottom = 7.dp, end = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .drawBehind {
                            val strokePx = 3.dp.toPx()
                            val ringRadius = (size.minDimension - strokePx) / 2f
                            drawCircle(
                                color = ringTrackColor,
                                radius = ringRadius,
                                style = Stroke(width = strokePx)
                            )
                            if (progress > 0f) {
                                drawArc(
                                    color = animatedAccent,
                                    startAngle = -90f,
                                    sweepAngle = 360f * progress,
                                    useCenter = false,
                                    topLeft = Offset(strokePx / 2f, strokePx / 2f),
                                    size = Size(size.minDimension - strokePx, size.minDimension - strokePx),
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }
                            val angleRad = Math.toRadians(-90.0 + 360.0 * progress)
                            val dotCenter = Offset(
                                center.x + (ringRadius * cos(angleRad)).toFloat(),
                                center.y + (ringRadius * sin(angleRad)).toFloat()
                            )
                            drawCircle(
                                color = dotColor,
                                radius = 2.75.dp.toPx(),
                                center = dotCenter
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ArtworkImage(
                        artworkUri = track.artworkUri,
                        contentDescription = null,
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveIconButton(
                        icon = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(DesignR.string.action_previous),
                        onClick = onSkipPrevious,
                        tonal = true,
                        size = 38.dp,
                        iconSize = 20.dp,
                        containerColor = transportBg,
                        contentColor = animatedAccent
                    )
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlayPause()
                        },
                        shape = RoundedCornerShape(playBtnCorner),
                        color = animatedAccent,
                        contentColor = animatedOnAccent,
                        interactionSource = playInteraction,
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (state.isPlaying) DesignR.string.action_pause else DesignR.string.action_play
                                ),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    ExpressiveIconButton(
                        icon = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(DesignR.string.action_next),
                        onClick = onSkipNext,
                        tonal = true,
                        size = 38.dp,
                        iconSize = 20.dp,
                        containerColor = transportBg,
                        contentColor = animatedAccent
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    onDismiss: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.playbackState.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val artworkTintEnabled by viewModel.artworkTintEnabled.collectAsStateWithLifecycle()
    val isFetchingLyrics by viewModel.isFetchingLyrics.collectAsStateWithLifecycle()
    val lyricsOverrides by viewModel.fetchedLyricsOverride.collectAsStateWithLifecycle()
    val lyricsErrors by viewModel.lyricsErrors.collectAsStateWithLifecycle()
    val previewPlayingKey by viewModel.previewPlayingKey.collectAsStateWithLifecycle()
    val artistProfiles by viewModel.artistProfiles.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val visualizerEnabled by viewModel.visualizerEnabled.collectAsStateWithLifecycle()
    val wordByWordLyrics by viewModel.wordByWordLyrics.collectAsStateWithLifecycle()
    val translationDisplayMode by viewModel.translationDisplayMode.collectAsStateWithLifecycle()
    val translationEnabled by viewModel.translationEnabled.collectAsStateWithLifecycle()
    val isTranslatingLyrics by viewModel.isTranslatingLyrics.collectAsStateWithLifecycle()
    val isDownloadingModel by viewModel.isDownloadingModel.collectAsStateWithLifecycle()
    val translatedLyricsByUri by viewModel.translatedLyricsByUri.collectAsStateWithLifecycle()
    val translationStatusByUri by viewModel.translationStatusByUri.collectAsStateWithLifecycle()
    val beatLevel by viewModel.beatLevel.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return

    val dbTrack = remember(allTracks, track.uri) {
        allTracks.firstOrNull { it.uri == track.uri } ?: track
    }
    val isFavorite = dbTrack.isFavorite
    val currentLyricsRaw = lyricsOverrides[track.uri] ?: dbTrack.lyrics
    val artistProfile = artistProfiles[track.artist]

    LaunchedEffect(track.artist) {
        viewModel.loadArtistProfile(track.artist)
    }

    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val baseColor = MaterialTheme.colorScheme.surface
    val fallbackPrimary = MaterialTheme.colorScheme.primary
    val fallbackOnPrimary = MaterialTheme.colorScheme.onPrimary
    val fallbackSurfaceAccent = MaterialTheme.colorScheme.surfaceContainerHigh

    var artPalette by remember { mutableStateOf<ArtworkPalette?>(null) }

    LaunchedEffect(track.artworkUri, artworkTintEnabled, isDark) {
        artPalette = if (artworkTintEnabled) {
            val loader = SingletonImageLoader.get(context)
            PaletteExtractor.extractPalette(context, loader, track.artworkUri, isDark)
        } else {
            null
        }
    }

    val animatedBgTop by animateColorAsState(
        targetValue = artPalette?.backgroundTint ?: baseColor,
        animationSpec = KodaMotion.effectsSpring(),
        label = "playerBgTop"
    )
    val animatedSurfaceAccent by animateColorAsState(
        targetValue = artPalette?.surfaceAccent ?: fallbackSurfaceAccent,
        animationSpec = KodaMotion.effectsSpring(),
        label = "playerSurfAccent"
    )
    val animatedPrimary by animateColorAsState(
        targetValue = artPalette?.primaryAccent ?: fallbackPrimary,
        animationSpec = KodaMotion.effectsSpring(),
        label = "playerPrimary"
    )
    val animatedOnPrimary by animateColorAsState(
        targetValue = artPalette?.onPrimaryAccent ?: fallbackOnPrimary,
        animationSpec = KodaMotion.effectsSpring(),
        label = "playerOnPrimary"
    )

    val solidTop = colorLerp(baseColor, animatedBgTop, 0.92f)
    val solidMid = colorLerp(baseColor, animatedSurfaceAccent, 0.55f)

    val playingScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.92f,
        animationSpec = KodaMotion.scaleSpring(),
        label = "artworkScale"
    )

    val dragOffsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val eqUnavailableMsg = stringResource(R.string.equalizer_unavailable)
    val coverUpdatedMsg = stringResource(R.string.cover_updated)
    val coverNotFoundMsg = stringResource(R.string.cover_not_found)

    val queue = state.queue.ifEmpty { listOf(track) }
    val safeCurrentIdx = state.currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeCurrentIdx) { queue.size }
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var hasUserDragged by remember { mutableStateOf(false) }
    var wasShowingLyrics by remember { mutableStateOf(false) }
    val latestCurrentIdx by rememberUpdatedState(state.currentIndex)
    val latestQueueSize by rememberUpdatedState(state.queue.size)

    var showLyrics by remember { mutableStateOf(false) }
    val latestShowLyrics by rememberUpdatedState(showLyrics)
    BackHandler(enabled = showLyrics) { showLyrics = false }

    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                hasUserDragged = true
            }
        }
    }

    LaunchedEffect(safeCurrentIdx, queue, showLyrics) {
        if (showLyrics) {
            wasShowingLyrics = true
            hasUserDragged = false
            return@LaunchedEffect
        }
        if (pagerState.currentPage != safeCurrentIdx && safeCurrentIdx in queue.indices) {
            isProgrammaticScroll = true
            hasUserDragged = false
            try {
                // Snap immediately after leaving lyrics so the unmounted pager never lags behind.
                if (wasShowingLyrics || abs(pagerState.currentPage - safeCurrentIdx) != 1) {
                    pagerState.scrollToPage(safeCurrentIdx)
                } else {
                    pagerState.animateScrollToPage(safeCurrentIdx)
                }
            } finally {
                isProgrammaticScroll = false
            }
        }
        wasShowingLyrics = false
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { Triple(pagerState.settledPage, pagerState.isScrollInProgress, latestShowLyrics) }
            .distinctUntilChanged()
            .collect { (page, scrolling, lyricsVisible) ->
                if (shouldJumpQueueFromPager(
                        showLyrics = lyricsVisible,
                        isScrolling = scrolling,
                        isProgrammaticScroll = isProgrammaticScroll,
                        hasUserDragged = hasUserDragged,
                        settledPage = page,
                        currentIdx = latestCurrentIdx,
                        queueSize = latestQueueSize
                    )
                ) {
                    hasUserDragged = false
                    viewModel.playbackController.jumpToQueueIndex(page)
                }
            }
    }

    val activeVisualizer = visualizerEnabled && state.isPlaying && !showLyrics
    LaunchedEffect(visualizerEnabled, state.isPlaying, showLyrics) {
        viewModel.updateVisualizerSession(
            active = visualizerEnabled && !showLyrics,
            isPlaying = state.isPlaying
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopVisualizer()
            viewModel.stopReplacementPreview()
        }
    }
    var showQueue by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showArtistPicker by remember { mutableStateOf(false) }
    val trackArtists = remember(track.artist) { AudioMetadataSanitizer.splitArtists(track.artist) }
    val openArtistOrPicker: () -> Unit = {
        if (trackArtists.size > 1) {
            showArtistPicker = true
        } else {
            onOpenArtist(trackArtists.firstOrNull() ?: track.artist)
        }
    }
    var showEqualizer by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var editorCoverBytes by remember { mutableStateOf<ByteArray?>(null) }
    var editorCoverRemoteUrl by remember { mutableStateOf<String?>(null) }
    var editorCoverCandidates by remember { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var editorCoverStatusIsError by remember { mutableStateOf(false) }
    var isDownloadingEditorCover by remember { mutableStateOf(false) }
    var isSearchingEditorCover by remember { mutableStateOf(false) }
    var editorCoverStatus by remember { mutableStateOf<String?>(null) }
    var coverPickerCandidates by remember { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var isApplyingCoverPick by remember { mutableStateOf(false) }
    var selectedPickerCoverUrl by remember { mutableStateOf<String?>(null) }
    var showReplaceSheet by remember { mutableStateOf(false) }
    var replaceResults by remember { mutableStateOf<List<OnlineSearchResult>>(emptyList()) }
    var isSearchingReplace by remember { mutableStateOf(false) }
    var replaceError by remember { mutableStateOf<String?>(null) }
    var replacingResultId by remember { mutableStateOf<String?>(null) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteFileAlso by remember { mutableStateOf(false) }
    val editorSavedMsg = stringResource(DesignR.string.editor_saved)
    val editorCoverFoundMsg = stringResource(DesignR.string.editor_cover_found)
    val editorCoverMissingMsg = stringResource(DesignR.string.editor_cover_not_found)
    val editorCoversFoundFmt = stringResource(DesignR.string.editor_covers_found)
    val replaceDoneMsg = stringResource(DesignR.string.replace_done)
    val replaceFailedMsg = stringResource(DesignR.string.replace_failed)
    val lyricsNotFoundMsg = stringResource(R.string.lyrics_not_found)

    val replaceLocalPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = viewModel.replaceTrackWithLocalFile(dbTrack, uri)
                showReplaceSheet = false
                viewModel.stopReplacementPreview()
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) replaceDoneMsg else (res.exceptionOrNull()?.message ?: replaceFailedMsg)
                )
            }
        }
    }

    val startReplaceSearch: (String) -> Unit = { q ->
        scope.launch {
            isSearchingReplace = true
            replaceError = null
            viewModel.searchReplacementCandidates(q).fold(
                onSuccess = { list -> replaceResults = list },
                onFailure = { err -> replaceError = err.message ?: replaceFailedMsg }
            )
            isSearchingReplace = false
        }
    }

    val openCoverSearchForTrack: () -> Unit = {
        scope.launch {
            when (val res = viewModel.searchCoverCandidates(dbTrack.title, dbTrack.artist)) {
                is MetadataLookupResult.Success -> {
                    val list = res.data
                    if (list.size == 1) {
                        when (val applyRes = viewModel.applyCoverCandidate(dbTrack, list.first())) {
                            is MetadataLookupResult.Success -> snackbarHostState.showSnackbar(coverUpdatedMsg)
                            is MetadataLookupResult.Failure -> snackbarHostState.showSnackbar(
                                context.formatMetadataLookupError(applyRes, coverNotFoundMsg)
                            )
                        }
                    } else {
                        selectedPickerCoverUrl = null
                        coverPickerCandidates = list
                    }
                }
                is MetadataLookupResult.Failure -> {
                    snackbarHostState.showSnackbar(
                        context.formatMetadataLookupError(res, coverNotFoundMsg)
                    )
                }
            }
        }
    }

    val galleryCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) { readCompressedCoverBytes(context, uri) }
                if (bytes != null) {
                    editorCoverBytes = bytes
                    editorCoverRemoteUrl = null
                    editorCoverStatusIsError = false
                    editorCoverStatus = editorCoverFoundMsg
                }
            }
        }
    }

    LaunchedEffect(track.uri, showLyrics) {
        if (showLyrics) {
            viewModel.loadLyricsForTrack(dbTrack)
        }
    }

    var isSeeking by remember { mutableStateOf(false) }
    var seekDraftMs by remember { mutableFloatStateOf(0f) }
    val durationMs = state.durationMs.coerceAtLeast(1L)
    val sliderValue = if (isSeeking) seekDraftMs else state.positionMs.toFloat().coerceIn(0f, durationMs.toFloat())

    val audioSpecLabel = remember(track.mimeType, track.bitrateKbps, track.sampleRateHz) {
        buildAudioSpecLabel(track)
    }

    // 100% opaque surface base so underlying screens never bleed through.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragOffsetY.value.coerceAtLeast(0f)
            }
            .background(baseColor)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to solidTop,
                        0.55f to solidMid,
                        1.0f to baseColor
                    )
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                        scope.launch { dragOffsetY.snapTo(next) }
                    },
                    onDragEnd = {
                        if (dragOffsetY.value > 220f) {
                            onDismiss()
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(0f, KodaMotion.scaleSpring())
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(0f, KodaMotion.scaleSpring())
                        }
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.collapse_player),
                        modifier = Modifier.size(30.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 92.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.now_playing),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (track.album.isNotBlank()) {
                        Text(
                            text = track.album,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.setVisualizerEnabled(!visualizerEnabled) },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = stringResource(R.string.visualizer_toggle),
                            tint = if (visualizerEnabled) animatedPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showInfo = true }, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.track_info)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.94f, animationSpec = KodaMotion.scaleSpring())) togetherWith
                        (fadeOut(tween(180)) + scaleOut(targetScale = 0.96f))
                },
                label = "artworkOrLyrics",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) { lyricsVisible ->
                if (!lyricsVisible) {
                    NowPlayingArtworkPager(
                        pagerState = pagerState,
                        queue = queue,
                        safeCurrentIdx = safeCurrentIdx,
                        playingScale = playingScale,
                        visualizerEnabled = visualizerEnabled,
                        activeVisualizer = activeVisualizer,
                        playbackSpeed = state.playbackSpeed,
                        sampleVisualizerFrame = viewModel::sampleVisualizerFrame
                    )
                } else {
                    key(track.uri) {
                        val parsedLyrics = remember(currentLyricsRaw) { LrcParser.parse(currentLyricsRaw) }
                        val hasWordTimings = remember(parsedLyrics) {
                            parsedLyrics?.lines?.any { it.words.isNotEmpty() } == true
                        }
                        var smoothPositionMs by remember { mutableLongStateOf(state.positionMs) }
                        var clockAnchorPosMs by remember { mutableLongStateOf(state.positionMs) }
                        var clockAnchorNanos by remember { mutableLongStateOf(System.nanoTime()) }
                        val latestLyricsSpeed by rememberUpdatedState(state.playbackSpeed.coerceIn(0.25f, 3f).toDouble())
                        val latestLyricsDurationMs by rememberUpdatedState(state.durationMs)
                        LaunchedEffect(track.uri, state.positionMs, state.isPlaying, parsedLyrics) {
                            val nowNanos = System.nanoTime()
                            if (!state.isPlaying) {
                                clockAnchorPosMs = state.positionMs
                                clockAnchorNanos = nowNanos
                                smoothPositionMs = state.positionMs
                                return@LaunchedEffect
                            }
                            val elapsedMs = ((nowNanos - clockAnchorNanos) / 1_000_000.0).coerceAtLeast(0.0) * latestLyricsSpeed
                            val predictedMs = clockAnchorPosMs + elapsedMs
                            val delta = state.positionMs - predictedMs
                            when {
                                shouldSnapSmoothLyricsPosition(state.positionMs, predictedMs, smoothPositionMs) -> {
                                    // Real seek, track jump, or stale end-of-track drift: snap immediately.
                                    clockAnchorPosMs = state.positionMs
                                    clockAnchorNanos = nowNanos
                                    smoothPositionMs = state.positionMs
                                }
                                delta > 35.0 || delta < -120.0 -> {
                                    // Gently pull the wall-clock anchor without rolling visible words backward.
                                    clockAnchorPosMs = (predictedMs + delta * 0.35).toLong().coerceAtLeast(0L)
                                    clockAnchorNanos = nowNanos
                                }
                            }
                        }
                        LaunchedEffect(state.isPlaying, state.playbackSpeed, wordByWordLyrics, hasWordTimings) {
                            if (!state.isPlaying || !wordByWordLyrics || !hasWordTimings) return@LaunchedEffect
                            while (true) {
                                withFrameNanos { now ->
                                    val elapsedMs = ((now - clockAnchorNanos) / 1_000_000.0).coerceAtLeast(0.0) * latestLyricsSpeed
                                    val maxPos = latestLyricsDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                    val target = (clockAnchorPosMs + elapsedMs).toLong().coerceIn(0L, maxPos)
                                    if (target > smoothPositionMs || smoothPositionMs - target > 500L) {
                                        smoothPositionMs = target
                                    }
                                }
                            }
                        }
                        val effectiveLyricsPosMs = if (wordByWordLyrics && hasWordTimings) smoothPositionMs else state.positionMs
                        val activeLineIdx = remember(parsedLyrics, effectiveLyricsPosMs) {
                            if (parsedLyrics != null && parsedLyrics.isSynced) {
                                parsedLyrics.lines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= effectiveLyricsPosMs }
                            } else -1
                        }
                        val lyricsListState = rememberLazyListState()

                        Surface(
                            shape = RoundedCornerShape(30.dp),
                            color = solidMid,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp)
                        ) {
                            when {
                                isFetchingLyrics -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = animatedPrimary)
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                text = stringResource(R.string.lyrics_loading),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                parsedLyrics == null -> {
                                    val lyricsErr = lyricsErrors[track.uri]
                                    val errMessage = if (lyricsErr != null) {
                                        context.formatMetadataLookupError(lyricsErr, lyricsNotFoundMsg)
                                    } else {
                                        lyricsNotFoundMsg
                                    }
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = errMessage,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(12.dp))
                                            OutlinedButton(
                                                onClick = { viewModel.loadLyricsForTrack(dbTrack, forceRefresh = true) }
                                            ) {
                                                Text(stringResource(R.string.lyrics_retry))
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    var expandedLyrics by remember { mutableStateOf(false) }
                                    var showLyricsMenu by remember { mutableStateOf(false) }
                                    val isFocusMode = parsedLyrics.isSynced && !expandedLyrics
                                    val effectiveActive = if (activeLineIdx >= 0) activeLineIdx else 0
                                    val lyricsPlainLines = remember(parsedLyrics) { parsedLyrics.lines.map { it.text } }
                                    val translatedLines = translatedLyricsByUri[track.uri]
                                    val translationStatus = translationStatusByUri[track.uri]

                                    LaunchedEffect(track.uri, parsedLyrics, translationEnabled) {
                                        if (translationEnabled) {
                                            viewModel.translateTrackIfEnabled(track.uri, lyricsPlainLines)
                                        }
                                    }

                                    LaunchedEffect(parsedLyrics) {
                                        lyricsListState.scrollToItem(0)
                                    }
                                    LaunchedEffect(activeLineIdx, expandedLyrics, parsedLyrics) {
                                        if (parsedLyrics.isSynced) {
                                            if (activeLineIdx >= 0) {
                                                lyricsListState.animateScrollToItem(
                                                    index = activeLineIdx,
                                                    scrollOffset = if (expandedLyrics) -80 else 0
                                                )
                                            } else {
                                                lyricsListState.scrollToItem(0)
                                            }
                                        }
                                    }

                                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                        val centerVerticalPad = ((maxHeight - 104.dp) / 2).coerceAtLeast(32.dp)

                                        LazyColumn(
                                            state = lyricsListState,
                                            contentPadding = PaddingValues(
                                                start = 20.dp,
                                                end = 20.dp,
                                                top = if (isFocusMode) centerVerticalPad else 48.dp,
                                                bottom = if (isFocusMode) centerVerticalPad else 28.dp
                                            ),
                                            verticalArrangement = Arrangement.spacedBy(if (isFocusMode) 24.dp else 12.dp),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            itemsIndexed(
                                                items = parsedLyrics.lines,
                                                key = { idx, _ -> "lyric_$idx" },
                                                contentType = { _, _ -> "lyric_line" }
                                            ) { idx, line ->
                                                val isLineActive = activeLineIdx >= 0 && idx == activeLineIdx
                                                val distance = abs(idx - effectiveActive)
                                                val isVisibleInFocus = !isFocusMode ||
                                                    (activeLineIdx < 0 && idx <= 1) ||
                                                    (activeLineIdx >= 0 && distance <= 1)
                                                val targetScale = when {
                                                    !parsedLyrics.isSynced -> 1f
                                                    !isFocusMode -> if (isLineActive) 1.03f else 0.98f
                                                    activeLineIdx < 0 -> when (idx) {
                                                        0 -> 0.88f
                                                        1 -> 0.78f
                                                        else -> 0.68f
                                                    }
                                                    distance == 0 -> 1.04f
                                                    distance == 1 -> 0.80f
                                                    else -> 0.68f
                                                }
                                                val targetAlpha = when {
                                                    !parsedLyrics.isSynced -> 0.95f
                                                    !isFocusMode -> if (isLineActive) 1f else 0.68f
                                                    activeLineIdx < 0 -> when (idx) {
                                                        0 -> 0.65f
                                                        1 -> 0.34f
                                                        else -> 0f
                                                    }
                                                    distance == 0 -> 1f
                                                    distance == 1 -> 0.42f
                                                    else -> 0f
                                                }
                                                val targetColor = when {
                                                    !parsedLyrics.isSynced -> MaterialTheme.colorScheme.onSurface
                                                    isLineActive -> animatedPrimary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                                val lineScale by animateFloatAsState(
                                                    targetValue = targetScale,
                                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
                                                    label = "lyricScale"
                                                )
                                                val lineAlpha by animateFloatAsState(
                                                    targetValue = targetAlpha,
                                                    animationSpec = tween(360),
                                                    label = "lyricAlpha"
                                                )
                                                val lineColor by animateColorAsState(
                                                    targetValue = targetColor,
                                                    animationSpec = tween(300),
                                                    label = "lyricColor"
                                                )
                                                val shiftY by animateFloatAsState(
                                                    targetValue = when {
                                                        !isFocusMode || isLineActive -> 0f
                                                        activeLineIdx < 0 -> 10f
                                                        idx < effectiveActive -> -8f
                                                        else -> 8f
                                                    },
                                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 280f),
                                                    label = "lyricShiftY"
                                                )

                                                val lineTextStyle = if (isFocusMode) {
                                                    MaterialTheme.typography.headlineMedium.copy(
                                                        fontSize = 27.sp,
                                                        lineHeight = 34.sp,
                                                        fontWeight = if (isLineActive) FontWeight.ExtraBold else FontWeight.SemiBold
                                                    )
                                                } else if (isLineActive) {
                                                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                                } else {
                                                    MaterialTheme.typography.bodyLarge
                                                }
                                                val lineModifier = Modifier
                                                    .fillMaxWidth()
                                                    .graphicsLayer {
                                                        scaleX = lineScale
                                                        scaleY = lineScale
                                                        alpha = lineAlpha
                                                        translationY = shiftY
                                                    }
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable(enabled = line.timeMs != null && isVisibleInFocus) {
                                                        line.timeMs?.let { viewModel.playbackController.seekTo(it) }
                                                    }
                                                    .padding(vertical = 4.dp, horizontal = 6.dp)
                                                val lineTextAlign = if (isFocusMode) TextAlign.Center else TextAlign.Start
                                                val translatedLine = if (translationEnabled) {
                                                    translatedLines?.getOrNull(idx)
                                                        ?.takeIf { it.isNotBlank() && !it.equals(line.text, ignoreCase = true) }
                                                } else {
                                                    null
                                                }
                                                val showOnlyTranslation = translatedLine != null &&
                                                    translationDisplayMode == LyricsTranslationDisplayMode.TRANSLATED_ONLY

                                                if (showOnlyTranslation) {
                                                    Text(
                                                        text = translatedLine,
                                                        style = lineTextStyle,
                                                        color = lineColor,
                                                        textAlign = lineTextAlign,
                                                        modifier = lineModifier
                                                    )
                                                } else if (translatedLine != null) {
                                                    Column(modifier = lineModifier) {
                                                        if (isLineActive && wordByWordLyrics && line.words.isNotEmpty()) {
                                                            val nextLineStartMs = parsedLyrics.lines.getOrNull(idx + 1)?.timeMs
                                                            val dimWordColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
                                                            val brightWordColor = animatedPrimary
                                                            val wordHighlighted = buildAnnotatedString {
                                                                for (wIdx in line.words.indices) {
                                                                    val word = line.words[wIdx]
                                                                    val wordEnd = word.endMs
                                                                        ?: line.words.getOrNull(wIdx + 1)?.startMs
                                                                        ?: nextLineStartMs
                                                                        ?: (word.startMs + 500L)
                                                                    val wordSpan = (wordEnd - word.startMs).coerceIn(140L, 900L)
                                                                    val raw = ((effectiveLyricsPosMs - word.startMs).toFloat() / wordSpan.toFloat())
                                                                        .coerceIn(0f, 1f)
                                                                    val t = raw * raw * (3f - 2f * raw)
                                                                    val wordColor = colorLerp(dimWordColor, brightWordColor, t)
                                                                    withStyle(
                                                                        SpanStyle(
                                                                            color = wordColor,
                                                                            fontWeight = FontWeight.Bold
                                                                        )
                                                                    ) {
                                                                        append(word.text)
                                                                    }
                                                                }
                                                            }
                                                            Text(
                                                                text = wordHighlighted,
                                                                style = lineTextStyle,
                                                                textAlign = lineTextAlign,
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        } else {
                                                            Text(
                                                                text = line.text,
                                                                style = lineTextStyle,
                                                                color = lineColor,
                                                                textAlign = lineTextAlign,
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                        Text(
                                                            text = translatedLine,
                                                            style = if (isFocusMode) {
                                                                MaterialTheme.typography.titleMedium.copy(
                                                                    fontWeight = if (isLineActive) FontWeight.Medium else FontWeight.Normal
                                                                )
                                                            } else {
                                                                MaterialTheme.typography.bodySmall
                                                            },
                                                            color = if (isLineActive) {
                                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                                            },
                                                            textAlign = lineTextAlign,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(top = 2.dp)
                                                        )
                                                    }
                                                } else if (isLineActive && wordByWordLyrics && line.words.isNotEmpty()) {
                                                    val nextLineStartMs = parsedLyrics.lines.getOrNull(idx + 1)?.timeMs
                                                    val dimWordColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
                                                    val brightWordColor = animatedPrimary
                                                    val wordHighlighted = buildAnnotatedString {
                                                        for (wIdx in line.words.indices) {
                                                            val word = line.words[wIdx]
                                                            val wordEnd = word.endMs
                                                                ?: line.words.getOrNull(wIdx + 1)?.startMs
                                                                ?: nextLineStartMs
                                                                ?: (word.startMs + 500L)
                                                            val wordSpan = (wordEnd - word.startMs).coerceIn(140L, 900L)
                                                            val raw = ((effectiveLyricsPosMs - word.startMs).toFloat() / wordSpan.toFloat())
                                                                .coerceIn(0f, 1f)
                                                            val t = raw * raw * (3f - 2f * raw)
                                                            val wordColor = colorLerp(dimWordColor, brightWordColor, t)
                                                            withStyle(
                                                                SpanStyle(
                                                                    color = wordColor,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            ) {
                                                                append(word.text)
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = wordHighlighted,
                                                        style = lineTextStyle,
                                                        textAlign = lineTextAlign,
                                                        modifier = lineModifier
                                                    )
                                                } else {
                                                    Text(
                                                        text = line.text,
                                                        style = lineTextStyle,
                                                        color = lineColor,
                                                        textAlign = lineTextAlign,
                                                        modifier = lineModifier
                                                    )
                                                }
                                            }
                                        }

                                        if (isFocusMode) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(32.dp)
                                                    .align(Alignment.TopCenter)
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(solidMid, solidMid.copy(alpha = 0f))
                                                        )
                                                    )
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(32.dp)
                                                    .align(Alignment.BottomCenter)
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(solidMid.copy(alpha = 0f), solidMid)
                                                        )
                                                    )
                                            )
                                        }

                                        if (parsedLyrics.isSynced) {
                                            val waitState = remember(parsedLyrics, state.positionMs, activeLineIdx) {
                                                LyricsTimingHelper.computeWaitState(parsedLyrics.lines, state.positionMs, activeLineIdx)
                                            }
                                            LyricsWaitOverlay(
                                                waitState = waitState,
                                                accentColor = animatedPrimary,
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(start = 12.dp, top = 10.dp)
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                        ) {
                                            if (parsedLyrics.isSynced) {
                                                TextButton(
                                                    onClick = { expandedLyrics = !expandedLyrics },
                                                    colors = ButtonDefaults.textButtonColors(contentColor = animatedPrimary)
                                                ) {
                                                    Text(
                                                        stringResource(
                                                            if (expandedLyrics) R.string.lyrics_focus
                                                            else R.string.lyrics_full
                                                        )
                                                    )
                                                }
                                            }
                                            Box {
                                                if (isTranslatingLyrics || isDownloadingModel) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .clickable { showLyricsMenu = true }
                                                    ) {
                                                        CircularProgressIndicator(
                                                            color = animatedPrimary,
                                                            strokeWidth = 2.dp,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                } else {
                                                    ExpressiveIconButton(
                                                        icon = Icons.Rounded.MoreVert,
                                                        contentDescription = stringResource(R.string.more_actions),
                                                        onClick = { showLyricsMenu = true },
                                                        size = 34.dp,
                                                        iconSize = 18.dp,
                                                        contentColor = animatedPrimary
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showLyricsMenu,
                                                    onDismissRequest = { showLyricsMenu = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        leadingIcon = {
                                                            Icon(Icons.Rounded.Translate, contentDescription = null)
                                                        },
                                                        text = {
                                                            Text(
                                                                stringResource(
                                                                    if (translationEnabled) R.string.lyrics_hide_translation
                                                                    else R.string.lyrics_translate
                                                                )
                                                            )
                                                        },
                                                        onClick = {
                                                            showLyricsMenu = false
                                                            viewModel.toggleTranslation(track.uri, lyricsPlainLines)
                                                        }
                                                    )
                                                    if (translationEnabled) {
                                                        val isOnly = translationDisplayMode == LyricsTranslationDisplayMode.TRANSLATED_ONLY
                                                        DropdownMenuItem(
                                                            leadingIcon = {
                                                                Icon(Icons.Rounded.Subtitles, contentDescription = null)
                                                            },
                                                            text = {
                                                                Text(
                                                                    stringResource(
                                                                        if (isOnly) R.string.lyrics_mode_bilingual
                                                                        else R.string.lyrics_mode_translated_only
                                                                    )
                                                                )
                                                            },
                                                            onClick = {
                                                                showLyricsMenu = false
                                                                viewModel.setTranslationDisplayMode(
                                                                    if (isOnly) LyricsTranslationDisplayMode.BILINGUAL
                                                                    else LyricsTranslationDisplayMode.TRANSLATED_ONLY
                                                                )
                                                            }
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        leadingIcon = {
                                                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                                                        },
                                                        text = { Text(stringResource(R.string.lyrics_refresh)) },
                                                        onClick = {
                                                            showLyricsMenu = false
                                                            viewModel.loadLyricsForTrack(dbTrack, forceRefresh = true)
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        if (translationEnabled && translationStatus != null && translationStatus !is LyricsTranslationResult.Success && !isTranslatingLyrics) {
                                            val bannerText = when (translationStatus) {
                                                is LyricsTranslationResult.ModelNotDownloaded ->
                                                    stringResource(
                                                        R.string.lyrics_translate_model_missing,
                                                        translationStatus.missingLangCodes.joinToString(", ") { it.uppercase() }
                                                    )
                                                LyricsTranslationResult.MissingApiKey ->
                                                    stringResource(R.string.lyrics_translate_key_missing)
                                                LyricsTranslationResult.AlreadyInTargetLanguage -> null
                                                is LyricsTranslationResult.Error ->
                                                    stringResource(R.string.lyrics_translate_error, translationStatus.message)
                                                is LyricsTranslationResult.Success -> null
                                            }
                                            if (bannerText != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Text(
                                                            text = bannerText,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        when (translationStatus) {
                                                            is LyricsTranslationResult.ModelNotDownloaded -> {
                                                                TextButton(
                                                                    enabled = !isDownloadingModel,
                                                                    onClick = {
                                                                        viewModel.downloadMissingModelsAndRetry(
                                                                            translationStatus.missingLangCodes,
                                                                            track.uri,
                                                                            lyricsPlainLines
                                                                        )
                                                                    },
                                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                                ) {
                                                                    Text(stringResource(R.string.lyrics_download_model))
                                                                }
                                                            }
                                                            is LyricsTranslationResult.Error -> {
                                                                TextButton(
                                                                    onClick = {
                                                                        viewModel.translateTrackIfEnabled(
                                                                            track.uri,
                                                                            lyricsPlainLines,
                                                                            forceRefresh = true
                                                                        )
                                                                    },
                                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                                ) {
                                                                    Text(stringResource(R.string.lyrics_retry))
                                                                }
                                                            }
                                                            else -> Unit
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { openArtistOrPicker() }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        artworkUri = artistProfile?.avatarUrl,
                        contentDescription = track.artist,
                        shape = CircleShape,
                        placeholderIcon = Icons.Rounded.Person,
                        modifier = Modifier.size(46.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (audioSpecLabel != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = solidMid
                                ) {
                                    Text(
                                        text = audioSpecLabel,
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (dbTrack.id > 0L) {
                    Spacer(modifier = Modifier.width(6.dp))
                    ExpressiveToggleIconButton(
                        checked = isFavorite,
                        onClick = { viewModel.toggleFavorite(dbTrack.id) },
                        icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(R.string.favorite_toggle),
                        activeContainerColor = animatedPrimary.copy(alpha = 0.22f),
                        activeContentColor = animatedPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            SquigglySlider(
                value = sliderValue,
                valueRange = 0f..durationMs.toFloat(),
                isPlaying = state.isPlaying,
                onValueChange = {
                    isSeeking = true
                    seekDraftMs = it
                },
                onValueChangeFinished = {
                    viewModel.playbackController.seekTo(seekDraftMs.toLong())
                    isSeeking = false
                },
                activeColor = animatedPrimary,
                inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                thumbColor = animatedPrimary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(sliderValue.toLong()),
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatDuration(state.durationMs),
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val transportTint by animateColorAsState(
                targetValue = colorLerp(MaterialTheme.colorScheme.onSurface, animatedPrimary, 0.18f),
                animationSpec = KodaMotion.effectsSpring(),
                label = "transportTint"
            )
            val animatedDockBg by animateColorAsState(
                targetValue = colorLerp(MaterialTheme.colorScheme.surfaceContainerHigh, animatedSurfaceAccent, 0.78f),
                animationSpec = KodaMotion.effectsSpring(),
                label = "dockBg"
            )
            val dockInactiveTint by animateColorAsState(
                targetValue = colorLerp(MaterialTheme.colorScheme.onSurfaceVariant, animatedPrimary, 0.30f),
                animationSpec = KodaMotion.effectsSpring(),
                label = "dockInactiveTint"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveToggleIconButton(
                    checked = state.shuffleEnabled,
                    onClick = { viewModel.playbackController.toggleShuffle() },
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(DesignR.string.action_shuffle),
                    activeContainerColor = animatedPrimary.copy(alpha = 0.22f),
                    activeContentColor = animatedPrimary
                )
                ExpressiveIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(DesignR.string.action_previous),
                    onClick = { viewModel.playbackController.skipPrevious() },
                    tonal = true,
                    size = 56.dp,
                    iconSize = 32.dp,
                    containerColor = animatedPrimary.copy(alpha = 0.18f),
                    contentColor = transportTint
                )
                ExpressivePlayButton(
                    isPlaying = state.isPlaying,
                    onClick = { viewModel.playbackController.togglePlayPause() },
                    playDescription = stringResource(DesignR.string.action_play),
                    pauseDescription = stringResource(DesignR.string.action_pause),
                    size = 86.dp,
                    containerColor = animatedPrimary,
                    contentColor = animatedOnPrimary
                )
                ExpressiveIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(DesignR.string.action_next),
                    onClick = { viewModel.playbackController.skipNext() },
                    tonal = true,
                    size = 56.dp,
                    iconSize = 32.dp,
                    containerColor = animatedPrimary.copy(alpha = 0.18f),
                    contentColor = transportTint
                )
                ExpressiveToggleIconButton(
                    checked = state.repeatMode != RepeatMode.OFF,
                    onClick = { viewModel.playbackController.cycleRepeatMode() },
                    icon = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = stringResource(R.string.repeat_toggle),
                    activeContainerColor = animatedPrimary.copy(alpha = 0.22f),
                    activeContentColor = animatedPrimary
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Clean labeled 4-action dock tinted to match album artwork.
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = animatedDockBg,
                border = BorderStroke(1.dp, animatedPrimary.copy(alpha = 0.18f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                val sleepRemaining = state.sleepTimerRemainingMs
                val sleepLabel = when {
                    sleepRemaining != null && sleepRemaining > 0L -> formatDuration(sleepRemaining)
                    state.sleepTimerEndOfTrack -> stringResource(R.string.sleep_end_of_track)
                    else -> stringResource(R.string.sleep_label)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerDockAction(
                        icon = Icons.Rounded.Lyrics,
                        label = stringResource(R.string.lyrics_title),
                        active = showLyrics,
                        activeColor = animatedPrimary,
                        inactiveColor = dockInactiveTint,
                        onClick = { showLyrics = !showLyrics },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        label = stringResource(R.string.queue_title),
                        active = false,
                        activeColor = animatedPrimary,
                        inactiveColor = dockInactiveTint,
                        onClick = { showQueue = true },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.Rounded.Bedtime,
                        label = sleepLabel,
                        active = sleepRemaining != null || state.sleepTimerEndOfTrack,
                        activeColor = animatedPrimary,
                        inactiveColor = dockInactiveTint,
                        onClick = { showSleepTimer = true },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerDockAction(
                        icon = Icons.Rounded.MoreHoriz,
                        label = stringResource(R.string.more_actions),
                        active = false,
                        activeColor = animatedPrimary,
                        inactiveColor = dockInactiveTint,
                        onClick = { showMore = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp)
        )
    }

    if (showQueue) {
        val density = LocalDensity.current
        val handleHitWidthPx = with(density) { 64.dp.toPx() }
        val autoScrollZonePx = with(density) { 48.dp.toPx() }
        val haptic = LocalHapticFeedback.current
        val initialQueueIndex = (state.currentIndex - 1).coerceIn(0, (state.queue.size - 1).coerceAtLeast(0))
        val queueListState = rememberLazyListState(initialFirstVisibleItemIndex = initialQueueIndex)
        LaunchedEffect(Unit) {
            if (state.queue.isNotEmpty()) {
                queueListState.scrollToItem(initialQueueIndex)
            }
        }
        var nextRowId by remember { mutableIntStateOf(1) }
        var queueRows by remember {
            mutableStateOf(state.queue.mapIndexed { i, t -> (i + 1) to t })
        }
        var draggedRowId by remember { mutableStateOf<Int?>(null) }
        var dragOffsetY by remember { mutableFloatStateOf(0f) }

        LaunchedEffect(state.queue, draggedRowId) {
            if (draggedRowId == null) {
                val base = nextRowId
                val updated = state.queue.mapIndexed { i, t -> (base + i) to t }
                nextRowId = base + state.queue.size + 1
                queueRows = updated
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            sheetGesturesEnabled = false
        ) {
            // Clean 2-row header so title and chips never collide or wrap.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.queue_header_count, state.queue.size),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showQueue = false }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(DesignR.string.action_close)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.shuffleEnabled,
                    onClick = { viewModel.playbackController.toggleShuffle() },
                    label = {
                        Text(
                            text = stringResource(DesignR.string.action_shuffle),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                if (state.currentIndex < state.queue.lastIndex) {
                    AssistChip(
                        onClick = { viewModel.playbackController.clearUpcomingQueue() },
                        label = {
                            Text(
                                text = stringResource(R.string.queue_clear_upcoming),
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            if (queueRows.isEmpty()) {
                Text(
                    text = stringResource(R.string.queue_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                val dragDesc = stringResource(R.string.drag_reorder)
                val removeDesc = stringResource(R.string.remove_from_queue)
                val fallbackRowHeightPx = with(density) { 68.dp.toPx() }
                val latestRows by rememberUpdatedState(queueRows)

                LazyColumn(
                    state = queueListState,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                ) {
                    itemsIndexed(
                        items = queueRows,
                        key = { _, row -> row.first },
                        contentType = { _, _ -> "queue_item" }
                    ) { index, (rowId, item) ->
                        val isCurrent = index == state.currentIndex
                        val isDragged = draggedRowId == rowId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isDragged -> MaterialTheme.colorScheme.surfaceContainerHighest
                                isCurrent -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                            },
                            shadowElevation = if (isDragged) 8.dp else 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                                .then(if (!isDragged) Modifier.animateItem() else Modifier)
                                .zIndex(if (isDragged) 2f else 0f)
                                .graphicsLayer {
                                    if (isDragged) {
                                        translationY = dragOffsetY
                                        scaleX = 1.03f
                                        scaleY = 1.03f
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.playbackController.jumpToQueueIndex(index) }
                                    .padding(start = 2.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .pointerInput(rowId) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    draggedRowId = rowId
                                                    dragOffsetY = 0f
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount
                                                    val curList = latestRows.toMutableList()
                                                    val curIdx = curList.indexOfFirst { it.first == rowId }
                                                    if (curIdx == -1) return@detectVerticalDragGestures

                                                    val visible = queueListState.layoutInfo.visibleItemsInfo
                                                    val curInfo = visible.firstOrNull { it.index == curIdx }
                                                    val stepSize = (curInfo?.size?.toFloat() ?: fallbackRowHeightPx).coerceAtLeast(32f)
                                                    val threshold = stepSize * 0.55f

                                                    if (dragOffsetY > threshold && curIdx < curList.lastIndex) {
                                                        val moved = curList.removeAt(curIdx)
                                                        curList.add(curIdx + 1, moved)
                                                        queueRows = curList
                                                        viewModel.playbackController.moveQueueItem(curIdx, curIdx + 1)
                                                        dragOffsetY -= stepSize
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    } else if (dragOffsetY < -threshold && curIdx > 0) {
                                                        val moved = curList.removeAt(curIdx)
                                                        curList.add(curIdx - 1, moved)
                                                        queueRows = curList
                                                        viewModel.playbackController.moveQueueItem(curIdx, curIdx - 1)
                                                        dragOffsetY += stepSize
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }

                                                    if (curInfo != null) {
                                                        val viewportH = queueListState.layoutInfo.viewportSize.height.toFloat()
                                                        val centerY = curInfo.offset + curInfo.size / 2f + dragOffsetY
                                                        if (centerY > viewportH - autoScrollZonePx) {
                                                            scope.launch { queueListState.scrollBy(16f) }
                                                        } else if (centerY < autoScrollZonePx) {
                                                            scope.launch { queueListState.scrollBy(-16f) }
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    draggedRowId = null
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggedRowId = null
                                                    dragOffsetY = 0f
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = dragDesc,
                                        tint = if (isDragged) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(contentAlignment = Alignment.Center) {
                                    ArtworkImage(
                                        artworkUri = item.artworkUri,
                                        contentDescription = null,
                                        modifier = Modifier.size(44.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    if (isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AnimatedEqualizerBars(
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                isPlaying = state.isPlaying
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.playbackController.removeFromQueue(index) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = removeDesc, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMore) {
        ModalBottomSheet(
            onDismissRequest = { showMore = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Track mini header.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        artworkUri = dbTrack.artworkUri,
                        contentDescription = dbTrack.title,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dbTrack.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(dbTrack.artist)
                                if (dbTrack.album.isNotBlank()) {
                                    append(" · ")
                                    append(dbTrack.album)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Expressive 2x2 quick action tile grid.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MoreActionTile(
                        icon = Icons.Rounded.Edit,
                        label = stringResource(R.string.more_edit_track),
                        enabled = dbTrack.id > 0L,
                        onClick = {
                            showMore = false
                            editorCoverBytes = null
                            editorCoverRemoteUrl = null
                            editorCoverCandidates = emptyList()
                            editorCoverStatus = null
                            editorCoverStatusIsError = false
                            showEditor = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MoreActionTile(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = stringResource(R.string.add_to_playlist),
                        onClick = {
                            showMore = false
                            showPlaylistPicker = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MoreActionTile(
                        icon = Icons.Rounded.Equalizer,
                        label = stringResource(R.string.equalizer_title),
                        onClick = {
                            showMore = false
                            viewModel.ensureEqAttached()
                            showEqualizer = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MoreActionTile(
                        icon = Icons.Rounded.Info,
                        label = stringResource(R.string.track_info),
                        onClick = {
                            showMore = false
                            showInfo = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Grouped secondary actions.
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        ListItem(
                            leadingContent = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            headlineContent = { Text(stringResource(R.string.open_artist)) },
                            modifier = Modifier.clickable {
                                showMore = false
                                openArtistOrPicker()
                            }
                        )
                        if (dbTrack.id > 0L) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ListItem(
                                leadingContent = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                headlineContent = { Text(stringResource(R.string.refresh_cover)) },
                                modifier = Modifier.clickable {
                                    showMore = false
                                    openCoverSearchForTrack()
                                }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ListItem(
                                leadingContent = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                headlineContent = { Text(stringResource(DesignR.string.replace_title)) },
                                modifier = Modifier.clickable {
                                    showMore = false
                                    replaceResults = emptyList()
                                    replaceError = null
                                    showReplaceSheet = true
                                    startReplaceSearch("${dbTrack.artist} ${dbTrack.title}".trim())
                                }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ListItem(
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = stringResource(R.string.delete_track),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                modifier = Modifier.clickable {
                                    showMore = false
                                    deleteFileAlso = false
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showArtistPicker) {
        ModalBottomSheet(onDismissRequest = { showArtistPicker = false }) {
            Text(
                text = stringResource(R.string.select_artist_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                trackArtists.forEach { name ->
                    LaunchedEffect(name) {
                        viewModel.loadArtistProfile(name)
                    }
                    val profile = artistProfiles[name]
                    ListItem(
                        leadingContent = {
                            ArtworkImage(
                                artworkUri = profile?.avatarUrl,
                                contentDescription = name,
                                shape = CircleShape,
                                placeholderIcon = Icons.Rounded.Person,
                                modifier = Modifier.size(44.dp)
                            )
                        },
                        headlineContent = { Text(name) },
                        modifier = Modifier.clickable {
                            showArtistPicker = false
                            onOpenArtist(name)
                        }
                    )
                }
            }
        }
    }

    if (showEqualizer) {
        EqualizerSheet(
            state = eqState,
            onEnabledChange = viewModel::setEqEnabled,
            onSelectPreset = viewModel::selectEqPreset,
            onBandLevelChange = viewModel::setEqBandLevel,
            onBassBoostChange = viewModel::setEqBassBoost,
            onReset = viewModel::resetEq,
            onDismiss = { showEqualizer = false }
        )
    }

    if (showEditor && dbTrack.id > 0L) {
        TrackEditorSheet(
            track = dbTrack,
            pickedCoverBytes = editorCoverBytes,
            isSearchingCover = isSearchingEditorCover,
            coverStatusMessage = editorCoverStatus,
            coverCandidates = editorCoverCandidates,
            selectedCoverUrl = editorCoverRemoteUrl,
            coverStatusIsError = editorCoverStatusIsError,
            isDownloadingCoverCandidate = isDownloadingEditorCover,
            onPickCoverFromGallery = { galleryCoverPicker.launch("image/*") },
            onSearchCoverOnline = { editTitle, editArtist ->
                scope.launch {
                    isSearchingEditorCover = true
                    editorCoverStatus = null
                    editorCoverStatusIsError = false
                    editorCoverCandidates = emptyList()
                    when (val res = viewModel.searchCoverCandidates(editTitle, editArtist)) {
                        is MetadataLookupResult.Success -> {
                            val list = res.data
                            if (list.size == 1) {
                                val only = list.first()
                                isDownloadingEditorCover = true
                                when (val dl = viewModel.downloadCoverBytesDetailed(only.coverUrl)) {
                                    is MetadataLookupResult.Success -> {
                                        editorCoverBytes = dl.data
                                        editorCoverRemoteUrl = only.coverUrl
                                        editorCoverStatusIsError = false
                                        editorCoverStatus = editorCoverFoundMsg
                                    }
                                    is MetadataLookupResult.Failure -> {
                                        editorCoverStatusIsError = true
                                        editorCoverStatus = context.formatMetadataLookupError(dl, editorCoverMissingMsg)
                                    }
                                }
                                isDownloadingEditorCover = false
                            } else {
                                editorCoverCandidates = list
                                editorCoverStatusIsError = false
                                editorCoverStatus = editorCoversFoundFmt.format(list.size)
                            }
                        }
                        is MetadataLookupResult.Failure -> {
                            editorCoverStatusIsError = true
                            editorCoverStatus = context.formatMetadataLookupError(res, editorCoverMissingMsg)
                        }
                    }
                    isSearchingEditorCover = false
                }
            },
            onSelectCoverCandidate = { candidate ->
                scope.launch {
                    editorCoverRemoteUrl = candidate.coverUrl
                    isDownloadingEditorCover = true
                    when (val dl = viewModel.downloadCoverBytesDetailed(candidate.coverUrl)) {
                        is MetadataLookupResult.Success -> {
                            editorCoverBytes = dl.data
                            editorCoverStatusIsError = false
                            editorCoverStatus = editorCoverFoundMsg
                        }
                        is MetadataLookupResult.Failure -> {
                            editorCoverStatusIsError = true
                            editorCoverStatus = context.formatMetadataLookupError(dl, editorCoverMissingMsg)
                        }
                    }
                    isDownloadingEditorCover = false
                }
            },
            onReplaceAudioClick = {
                showEditor = false
                replaceResults = emptyList()
                replaceError = null
                showReplaceSheet = true
                startReplaceSearch("${dbTrack.artist} ${dbTrack.title}".trim())
            },
            onSave = { newTitle, newArtist, newAlbum ->
                scope.launch {
                    val ok = viewModel.saveTrackEdits(
                        dbTrack,
                        newTitle,
                        newArtist,
                        newAlbum,
                        editorCoverBytes,
                        editorCoverRemoteUrl
                    )
                    showEditor = false
                    editorCoverBytes = null
                    editorCoverRemoteUrl = null
                    editorCoverCandidates = emptyList()
                    editorCoverStatus = null
                    editorCoverStatusIsError = false
                    if (ok) {
                        snackbarHostState.showSnackbar(editorSavedMsg)
                    }
                }
            },
            onDismiss = {
                showEditor = false
                editorCoverBytes = null
                editorCoverRemoteUrl = null
                editorCoverCandidates = emptyList()
                editorCoverStatus = null
                editorCoverStatusIsError = false
            }
        )
    }

    if (coverPickerCandidates.isNotEmpty()) {
        CoverPickerSheet(
            candidates = coverPickerCandidates,
            isApplying = isApplyingCoverPick,
            selectedCoverUrl = selectedPickerCoverUrl,
            onSelect = { candidate ->
                scope.launch {
                    selectedPickerCoverUrl = candidate.coverUrl
                    isApplyingCoverPick = true
                    val res = viewModel.applyCoverCandidate(dbTrack, candidate)
                    isApplyingCoverPick = false
                    coverPickerCandidates = emptyList()
                    selectedPickerCoverUrl = null
                    when (res) {
                        is MetadataLookupResult.Success -> snackbarHostState.showSnackbar(coverUpdatedMsg)
                        is MetadataLookupResult.Failure -> snackbarHostState.showSnackbar(
                            context.formatMetadataLookupError(res, coverNotFoundMsg)
                        )
                    }
                }
            },
            onDismiss = {
                coverPickerCandidates = emptyList()
                selectedPickerCoverUrl = null
            }
        )
    }

    if (showReplaceSheet && dbTrack.id > 0L) {
        ReplaceTrackSheet(
            track = dbTrack,
            results = replaceResults,
            isSearching = isSearchingReplace,
            errorMessage = replaceError,
            replacingResultId = replacingResultId,
            previewingResultId = previewPlayingKey,
            onSearch = startReplaceSearch,
            onPickLocalFile = { replaceLocalPicker.launch(arrayOf("audio/*")) },
            onSelectResult = { item ->
                scope.launch {
                    replacingResultId = item.videoUrl
                    val res = viewModel.replaceTrackAudio(dbTrack, item)
                    replacingResultId = null
                    if (res.isSuccess) {
                        showReplaceSheet = false
                        snackbarHostState.showSnackbar(replaceDoneMsg)
                    } else {
                        replaceError = res.exceptionOrNull()?.message ?: replaceFailedMsg
                    }
                }
            },
            onTogglePreview = { item ->
                scope.launch { viewModel.toggleReplacementPreview(item) }
            },
            onDismiss = {
                viewModel.stopReplacementPreview()
                showReplaceSheet = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_track)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.delete_track_confirm, dbTrack.title))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteFileAlso = !deleteFileAlso }
                    ) {
                        Checkbox(checked = deleteFileAlso, onCheckedChange = { deleteFileAlso = it })
                        Text(stringResource(R.string.delete_file_checkbox), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val willEmpty = state.queue.size <= 1
                    viewModel.deleteTrack(dbTrack, deleteFileAlso)
                    showDeleteConfirm = false
                    if (willEmpty) onDismiss()
                }) {
                    Text(
                        text = stringResource(DesignR.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(DesignR.string.action_cancel))
                }
            }
        )
    }

    if (showSleepTimer) {
        val initialMinutes = state.sleepTimerRemainingMs?.let { ((it + 59_999L) / 60_000L).toInt().coerceIn(1, SleepTimerDialMath.MAX_MINUTES) } ?: 30
        var draftMinutes by remember { mutableIntStateOf(initialMinutes) }
        val timerActive = state.sleepTimerRemainingMs != null || state.sleepTimerEndOfTrack

        ModalBottomSheet(
            onDismissRequest = { showSleepTimer = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer),
                    style = MaterialTheme.typography.titleLarge
                )
                MultiRingSleepTimerDial(
                    minutes = draftMinutes,
                    accentColor = animatedPrimary,
                    onMinutesChange = { draftMinutes = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    AssistChip(
                        onClick = { draftMinutes = 15 },
                        label = { Text(stringResource(R.string.sleep_minutes, 15)) }
                    )
                    AssistChip(
                        onClick = { draftMinutes = 30 },
                        label = { Text(stringResource(R.string.sleep_minutes, 30)) }
                    )
                    AssistChip(
                        onClick = { draftMinutes = 60 },
                        label = { Text(stringResource(R.string.sleep_hours_only, 1)) }
                    )
                    AssistChip(
                        onClick = {
                            viewModel.playbackController.setSleepTimerEndOfTrack()
                            showSleepTimer = false
                        },
                        label = { Text(stringResource(R.string.sleep_end_of_track)) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (timerActive) {
                        OutlinedButton(
                            onClick = {
                                viewModel.playbackController.clearSleepTimer()
                                showSleepTimer = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.sleep_turn_off))
                        }
                    }
                    Button(
                        onClick = {
                            if (draftMinutes > 0) {
                                viewModel.playbackController.startSleepTimer(draftMinutes)
                            } else {
                                viewModel.playbackController.clearSleepTimer()
                            }
                            showSleepTimer = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            stringResource(
                                if (draftMinutes > 0) R.string.sleep_start
                                else R.string.sleep_turn_off
                            )
                        )
                    }
                }
            }
        }
    }

    if (showInfo) {
        var fileSizeBytes by remember(track.uri) { mutableStateOf<Long?>(null) }
        LaunchedEffect(track.uri) {
            if (!track.uri.startsWith("http", ignoreCase = true)) {
                fileSizeBytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openAssetFileDescriptor(Uri.parse(track.uri), "r")?.use { it.length }
                    }.getOrNull()?.takeIf { it > 0L }
                }
            }
        }
        val sourceText = stringResource(
            when (dbTrack.source) {
                TrackSource.DOWNLOADED -> R.string.info_source_downloaded
                TrackSource.LOCAL_FILE, TrackSource.LOCAL_FOLDER -> R.string.info_source_imported
                TrackSource.MEDIA_STORE -> R.string.info_source_device
            }
        )
        val lyricsStateText = stringResource(
            if (!currentLyricsRaw.isNullOrBlank()) R.string.info_lyrics_yes
            else R.string.info_lyrics_no
        )
        val specs = buildList {
            add(stringResource(R.string.info_duration) to formatDuration(state.durationMs.takeIf { it > 0L } ?: dbTrack.durationMs))
            fileSizeBytes?.let { bytes ->
                val mb = bytes / (1024f * 1024f)
                add(stringResource(R.string.info_size) to String.format("%.1f MB", mb))
            }
            dbTrack.mimeType?.let { add(stringResource(R.string.info_format) to it.substringAfter('/').uppercase()) }
            dbTrack.bitrateKbps?.takeIf { it > 0 }?.let {
                add(stringResource(R.string.info_bitrate) to stringResource(R.string.info_kbps, it))
            }
            dbTrack.sampleRateHz?.takeIf { it > 0 }?.let {
                add(stringResource(R.string.info_sample_rate) to stringResource(R.string.info_khz, it / 1000f))
            }
            if (dbTrack.folderName.isNotBlank()) {
                add(stringResource(R.string.info_folder) to dbTrack.folderName)
            }
            add(stringResource(R.string.info_source) to sourceText)
            add(stringResource(R.string.lyrics_title) to lyricsStateText)
        }

        ModalBottomSheet(
            onDismissRequest = { showInfo = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        artworkUri = dbTrack.artworkUri,
                        contentDescription = dbTrack.title,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dbTrack.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = dbTrack.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (dbTrack.album.isNotBlank()) {
                            Text(
                                text = dbTrack.album,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                specs.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { (label, value) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (dbTrack.id > 0L) {
                        FilledTonalButton(
                            onClick = {
                                showInfo = false
                                openCoverSearchForTrack()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.refresh_cover))
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showInfo = false
                            onOpenArtist(dbTrack.artist)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.open_artist))
                    }
                }
            }
        }
    }

    if (showPlaylistPicker) {
        ModalBottomSheet(onDismissRequest = { showPlaylistPicker = false }) {
            Text(
                text = stringResource(R.string.add_to_playlist),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (playlists.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_playlists),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                Column(modifier = Modifier.padding(bottom = 24.dp)) {
                    for (pl in playlists) {
                        ListItem(
                            headlineContent = { Text(pl.name) },
                            supportingContent = { Text(pl.trackCount.toString()) },
                            modifier = Modifier.clickable {
                                viewModel.addTrackToPlaylist(pl.id, track)
                                showPlaylistPicker = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsWaitOverlay(
    waitState: LyricsWaitState,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    // Key transition ONLY on discrete phase + countdown integer so Float progress never flickers.
    val phaseKey = when (waitState) {
        is LyricsWaitState.None -> 0
        is LyricsWaitState.Instrumental -> -1
        is LyricsWaitState.Countdown -> waitState.seconds
    }
    AnimatedContent(
        targetState = phaseKey,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f)
            )) togetherWith (fadeOut(tween(140)) + scaleOut(targetScale = 0.80f))
        },
        label = "lyricsWaitOverlay",
        modifier = modifier
    ) { key ->
        when {
            key == 0 -> Spacer(modifier = Modifier.size(1.dp))
            key > 0 -> {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = key.toString(),
                        style = MaterialTheme.typography.titleLarge.merge(TabularNumStyle).copy(fontWeight = FontWeight.Bold),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 6.dp)
                    )
                }
            }
            else -> {
                val pulse = rememberInfiniteTransition(label = "waitDotsPulse")
                val dot0 by pulse.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(540, easing = FastOutSlowInEasing),
                        repeatMode = AnimRepeatMode.Reverse
                    ),
                    label = "d0"
                )
                val dot1 by pulse.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(540, delayMillis = 180, easing = FastOutSlowInEasing),
                        repeatMode = AnimRepeatMode.Reverse
                    ),
                    label = "d1"
                )
                val dot2 by pulse.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(540, delayMillis = 360, easing = FastOutSlowInEasing),
                        repeatMode = AnimRepeatMode.Reverse
                    ),
                    label = "d2"
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val alphas = floatArrayOf(dot0, dot1, dot2)
                        for (a in alphas) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .graphicsLayer {
                                        val s = 0.72f + a * 0.38f
                                        scaleX = s
                                        scaleY = s
                                        alpha = a
                                    }
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "moreTileScale"
    )
    val corner by animateDpAsState(
        targetValue = if (pressed && enabled) 14.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 500f),
        label = "moreTileCorner"
    )

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlayerDockAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
        label = "dockActionScale"
    )
    val corner by animateDpAsState(
        targetValue = if (active || pressed) 12.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "dockActionCorner"
    )
    val bg by animateColorAsState(
        targetValue = when {
            active -> activeColor.copy(alpha = 0.22f)
            pressed -> activeColor.copy(alpha = 0.10f)
            else -> Color.Transparent
        },
        animationSpec = KodaMotion.effectsSpring(),
        label = "dockActionBg"
    )
    val tint by animateColorAsState(
        targetValue = if (active) activeColor else inactiveColor,
        animationSpec = KodaMotion.effectsSpring(),
        label = "dockActionTint"
    )

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = tint,
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildAudioSpecLabel(track: Track): String? {
    val parts = mutableListOf<String>()
    val shortMime = when (track.mimeType?.lowercase()) {
        "audio/flac" -> "FLAC"
        "audio/mpeg", "audio/mp3" -> "MP3"
        "audio/mp4", "audio/aac", "audio/x-m4a" -> "AAC"
        "audio/ogg", "audio/opus" -> "OGG"
        "audio/wav", "audio/x-wav" -> "WAV"
        else -> null
    }
    shortMime?.let(parts::add)
    track.sampleRateHz?.let { sr ->
        parts.add(String.format("%.1f kHz", sr / 1000f))
    } ?: track.bitrateKbps?.let { br ->
        if (br > 0) parts.add("$br kbps")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
    HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
}
