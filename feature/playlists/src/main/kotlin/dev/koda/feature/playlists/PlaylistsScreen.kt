package dev.koda.feature.playlists

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.koda.core.designsystem.ArtworkImage
import dev.koda.core.designsystem.DownloadsIconButton
import dev.koda.core.designsystem.DownloadsSheet
import dev.koda.core.designsystem.EmptyStateBlock
import dev.koda.core.designsystem.ExpressiveActionButton
import dev.koda.core.designsystem.ExpressiveConnectedButtonGroup
import dev.koda.core.designsystem.ExpressiveIconButton
import dev.koda.core.designsystem.ExpressiveSearchField
import dev.koda.core.designsystem.KodaPolygonShapes
import dev.koda.core.designsystem.LikedArtworkTile
import dev.koda.core.designsystem.PlaylistCoverCollage
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.ReplaceTrackSheet
import dev.koda.core.designsystem.ServiceSourceBadge
import dev.koda.core.designsystem.StaticPolygonShape
import dev.koda.core.designsystem.Top100ArtworkTile
import dev.koda.core.designsystem.TrackListItem
import dev.koda.core.model.formatDuration
import dev.koda.core.model.DownloadQueueEntry
import dev.koda.core.model.DownloadRequest
import dev.koda.core.model.ImportService
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.Playlist
import dev.koda.core.model.PlaylistEntry
import dev.koda.core.model.Track
import dev.koda.core.model.TrackDownloadState
import dev.koda.core.model.TrackSource
import dev.koda.core.playback.PlaybackController
import dev.koda.core.playback.TrackPreviewPlayer
import dev.koda.data.importer.CoverArtResolver
import dev.koda.data.importer.ImportRepository
import dev.koda.data.importer.TrackDownloadManager
import dev.koda.data.library.AudioMetadataSanitizer
import dev.koda.data.library.LibraryRepository
import dev.koda.data.library.SettingsRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class CoverRefreshProgress(
    val done: Int,
    val total: Int,
    val updated: Int
)

sealed interface CoverRefreshEvent {
    data object NoneMissing : CoverRefreshEvent
    data class Finished(val updated: Int, val total: Int) : CoverRefreshEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val importRepository: ImportRepository,
    private val trackDownloadManager: TrackDownloadManager,
    private val trackPreviewPlayer: TrackPreviewPlayer,
    private val coverArtResolver: CoverArtResolver,
    private val settingsRepository: SettingsRepository,
    val playbackController: PlaybackController
) : ViewModel() {
    val previewPlayingKey: StateFlow<String?> = trackPreviewPlayer.playingKey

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
    val playlists: StateFlow<List<Playlist>> = libraryRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allTracks: StateFlow<List<Track>> = libraryRepository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<Map<String, TrackDownloadState>> = trackDownloadManager.downloads
    val downloadEntries: StateFlow<List<DownloadQueueEntry>> = trackDownloadManager.downloadEntries

    fun cancelSingleDownload(key: String) = trackDownloadManager.cancelSingle(key)
    fun retrySingleDownload(key: String) = trackDownloadManager.retrySingle(key)
    fun prioritizeSingleDownload(key: String) = trackDownloadManager.prioritizeDownload(key)
    fun retryAllFailedDownloads() = trackDownloadManager.retryAllFailed()
    fun clearCompletedDownloads() = trackDownloadManager.clearCompleted()

    val currentTrackUri: StateFlow<String?> = playbackController.state
        .map { it.currentTrack?.uri }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isPlaying: StateFlow<Boolean> = playbackController.state
        .map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _selectedPlaylistId = MutableStateFlow<Long?>(null)
    val selectedPlaylistId: StateFlow<Long?> = _selectedPlaylistId

    val selectedEntries: StateFlow<List<PlaylistEntry>> = _selectedPlaylistId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else libraryRepository.observePlaylistEntries(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _exportResult = MutableSharedFlow<Boolean>()
    val exportResult: SharedFlow<Boolean> = _exportResult.asSharedFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _refreshEvent = MutableSharedFlow<Result<Int>>()
    val refreshEvent: SharedFlow<Result<Int>> = _refreshEvent.asSharedFlow()

    private val _coverRefreshProgress = MutableStateFlow<CoverRefreshProgress?>(null)
    val coverRefreshProgress: StateFlow<CoverRefreshProgress?> = _coverRefreshProgress.asStateFlow()

    private val _coverRefreshEvent = MutableSharedFlow<CoverRefreshEvent>()
    val coverRefreshEvent: SharedFlow<CoverRefreshEvent> = _coverRefreshEvent.asSharedFlow()

    private var coverRefreshJob: Job? = null

    private fun isMissingCover(track: Track): Boolean {
        val uri = track.artworkUri
        if (uri.isNullOrBlank()) return true
        if (uri.startsWith("file://")) {
            val path = Uri.parse(uri).path.orEmpty()
            return path.isEmpty() || !File(path).exists()
        }
        return false
    }

    fun refreshAllMissingCovers() {
        if (coverRefreshJob?.isActive == true) return
        viewModelScope.launch {
            val missing = libraryRepository.getAllTracks().filter(::isMissingCover)
            startCoverRefresh(missing)
        }
    }

    fun refreshMissingCoversForTracks(tracks: List<Track>) {
        if (coverRefreshJob?.isActive == true) return
        val missing = tracks.distinctBy { it.id }.filter(::isMissingCover)
        startCoverRefresh(missing)
    }

    private fun startCoverRefresh(targets: List<Track>) {
        if (coverRefreshJob?.isActive == true) return
        if (targets.isEmpty()) {
            viewModelScope.launch { _coverRefreshEvent.emit(CoverRefreshEvent.NoneMissing) }
            return
        }
        coverRefreshJob = viewModelScope.launch {
            val saveLocally = settingsRepository.settings.first().saveArtworkLocally
            val albumCache = HashMap<String, Pair<String, ByteArray?>>()
            var updated = 0
            var cancelled = false
            _coverRefreshProgress.update { CoverRefreshProgress(done = 0, total = targets.size, updated = 0) }
            try {
                targets.forEachIndexed { idx, track ->
                    ensureActive()
                    val albumKey = if (track.album.isNotBlank()) {
                        "${AudioMetadataSanitizer.primaryArtistName(track.artist).lowercase()}|${track.album.trim().lowercase()}"
                    } else null
                    val cached = albumKey?.let { albumCache[it] }
                    val coverUrl: String?
                    val coverBytes: ByteArray?
                    if (cached != null) {
                        coverUrl = cached.first
                        coverBytes = cached.second
                    } else {
                        val foundUrl = coverArtResolver.findArtwork(track.title, track.artist)?.coverUrl
                            ?: if (track.album.isNotBlank()) coverArtResolver.findAlbumCover(track.album, track.artist) else null
                        if (!foundUrl.isNullOrBlank()) {
                            val bytes = if (saveLocally) coverArtResolver.downloadBytes(foundUrl) else null
                            coverUrl = foundUrl
                            coverBytes = bytes
                            if (albumKey != null) {
                                albumCache[albumKey] = foundUrl to bytes
                            }
                        } else {
                            coverUrl = null
                            coverBytes = null
                        }
                    }

                    if (!coverUrl.isNullOrBlank()) {
                        val savedUri = libraryRepository.updateTrackCover(
                            trackId = track.id,
                            uri = track.uri,
                            coverBytes = coverBytes,
                            remoteUrl = coverUrl
                        )
                        if (savedUri != null) {
                            updated++
                            if (track.album.isNotBlank()) {
                                libraryRepository.propagateAlbumArtwork(track.album, track.artist, savedUri)
                            }
                            playbackController.updateTrackMetadata(track.copy(artworkUri = savedUri))
                        }
                    }
                    _coverRefreshProgress.update {
                        CoverRefreshProgress(done = idx + 1, total = targets.size, updated = updated)
                    }
                }
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            } finally {
                _coverRefreshProgress.update { null }
                if (!cancelled || updated > 0) {
                    _coverRefreshEvent.emit(CoverRefreshEvent.Finished(updated = updated, total = targets.size))
                }
            }
        }
    }

    fun cancelCoverRefresh() {
        coverRefreshJob?.cancel()
        coverRefreshJob = null
        _coverRefreshProgress.update { null }
    }

    fun refreshPlaylist(playlist: Playlist) {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val res = importRepository.refreshRemotePlaylist(playlist)
                _refreshEvent.emit(res)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun openPlaylist(id: Long?) {
        _selectedPlaylistId.value = id
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            libraryRepository.createPlaylist(name)
        }
    }

    fun renamePlaylist(id: Long, newName: String) {
        viewModelScope.launch {
            libraryRepository.renamePlaylist(id, newName)
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(id)
            if (_selectedPlaylistId.value == id) _selectedPlaylistId.value = null
        }
    }

    fun removeEntry(entryId: Long) {
        viewModelScope.launch {
            libraryRepository.removePlaylistEntry(entryId)
        }
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            libraryRepository.addTracksToPlaylist(playlistId, tracks)
        }
    }

    fun deleteTrack(track: Track) {
        viewModelScope.launch {
            libraryRepository.deleteTrack(track, deleteFile = false)
            playbackController.removeTrackByUri(track.uri)
        }
    }

    fun linkEntryToLocalTrack(entryId: Long, track: Track) {
        viewModelScope.launch {
            libraryRepository.linkEntryToTrack(entryId, track.id)
        }
    }

    fun linkEntryFromDeviceUri(entryId: Long, uri: Uri) {
        viewModelScope.launch {
            val imported = libraryRepository.importLocalFiles(listOf(uri))
            val track = imported.firstOrNull() ?: return@launch
            libraryRepository.linkEntryToTrack(entryId, track.id)
        }
    }

    fun downloadMissingEntries(entries: List<PlaylistEntry>) {
        val requests = entries
            .filter { !it.isMatched }
            .map { entry ->
                DownloadRequest(
                    key = entryDownloadKey(entry.id),
                    title = entry.displayTitle,
                    artist = entry.displayArtist,
                    album = entry.externalAlbum,
                    durationMs = entry.externalDurationMs,
                    linkEntryId = entry.id
                )
            }
        if (requests.isNotEmpty()) {
            trackDownloadManager.downloadMissingBatch(requests)
        }
    }

    fun downloadSingleEntry(entry: PlaylistEntry) {
        val req = DownloadRequest(
            key = entryDownloadKey(entry.id),
            title = entry.displayTitle,
            artist = entry.displayArtist,
            album = entry.externalAlbum,
            durationMs = entry.externalDurationMs,
            linkEntryId = entry.id
        )
        trackDownloadManager.downloadMissingBatch(listOf(req))
    }

    fun cancelDownloads() {
        trackDownloadManager.cancelActiveDownloads()
    }

    fun exportPlaylist(playlist: Playlist, uri: Uri) {
        viewModelScope.launch {
            val res = importRepository.exportPlaylistToUri(playlist.id, playlist.name, uri)
            _exportResult.emit(res.isSuccess)
        }
    }

    fun entryDownloadKey(entryId: Long): String = "entry_$entryId"
}

@Composable
private fun serviceLabel(service: ImportService?): String = stringResource(
    when (service) {
        ImportService.SPOTIFY -> DesignR.string.service_spotify
        ImportService.YANDEX_MUSIC -> DesignR.string.service_yandex_music
        ImportService.YOUTUBE -> DesignR.string.service_youtube
        ImportService.YOUTUBE_MUSIC -> DesignR.string.service_youtube_music
        ImportService.DYSPRIX -> DesignR.string.service_dysprix
        ImportService.M3U_FILE -> DesignR.string.service_m3u
        ImportService.CSV_FILE -> DesignR.string.service_csv
        ImportService.JSON_FILE -> DesignR.string.service_json
        null -> DesignR.string.service_local
    }
)

private enum class LibraryPlaylistSort {
    DATE_ADDED,
    NAME,
    TRACK_COUNT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    bottomPadding: Dp,
    openPlaylistId: Long? = null,
    onOpenPlaylistConsumed: () -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenTop100: () -> Unit = {},
    reselectSignal: Int = 0,
    viewModel: PlaylistsViewModel = hiltViewModel()
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadEntries by viewModel.downloadEntries.collectAsStateWithLifecycle()
    var showDownloads by remember { mutableStateOf(false) }
    val selectedId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val selectedEntries by viewModel.selectedEntries.collectAsStateWithLifecycle()
    val currentTrackUri by viewModel.currentTrackUri.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val coverRefreshProgress by viewModel.coverRefreshProgress.collectAsStateWithLifecycle()
    val previewPlayingKey by viewModel.previewPlayingKey.collectAsStateWithLifecycle()

    LaunchedEffect(openPlaylistId) {
        if (openPlaylistId != null) {
            viewModel.openPlaylist(openPlaylistId)
            onOpenPlaylistConsumed()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val exportedToast = stringResource(R.string.exported_toast)
    val exportFailed = stringResource(R.string.export_failed)
    val refreshAddedFmt = stringResource(R.string.refresh_added_toast)
    val refreshUpToDate = stringResource(R.string.refresh_up_to_date)
    val refreshError = stringResource(R.string.refresh_error)
    val coversNoneMissing = stringResource(R.string.refresh_covers_none_missing)
    val coversDoneFmt = stringResource(R.string.refresh_covers_done)
    val coversNotFound = stringResource(R.string.refresh_covers_not_found)
    val addedNextToast = stringResource(R.string.added_play_next_toast)
    val addedQueueToast = stringResource(R.string.added_queue_toast)
    val addedTracksFmt = stringResource(R.string.playlist_tracks_added_toast)
    val queuedAllFmt = stringResource(R.string.playlist_queued_all_toast)
    LaunchedEffect(Unit) {
        viewModel.exportResult.collect { ok ->
            snackbarHostState.showSnackbar(if (ok) exportedToast else exportFailed)
        }
    }
    LaunchedEffect(Unit) {
        viewModel.refreshEvent.collect { res ->
            res.fold(
                onSuccess = { added ->
                    snackbarHostState.showSnackbar(
                        if (added > 0) refreshAddedFmt.format(added) else refreshUpToDate
                    )
                },
                onFailure = { err ->
                    snackbarHostState.showSnackbar(err.message ?: refreshError)
                }
            )
        }
    }
    LaunchedEffect(Unit) {
        viewModel.coverRefreshEvent.collect { event ->
            val msg = when (event) {
                CoverRefreshEvent.NoneMissing -> coversNoneMissing
                is CoverRefreshEvent.Finished -> if (event.updated > 0) {
                    coversDoneFmt.format(event.updated)
                } else {
                    coversNotFound
                }
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }
    var exportTarget by remember { mutableStateOf<Playlist?>(null) }
    var sortOrder by rememberSaveable { mutableStateOf(LibraryPlaylistSort.DATE_ADDED) }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    LaunchedEffect(reselectSignal) {
        if (reselectSignal > 0) {
            viewModel.openPlaylist(null)
            searchVisible = false
            searchQuery = ""
            showSortMenu = false
            if (isGridView) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0)
        }
    }

    val likedTitle = stringResource(R.string.liked_card_title)
    val top100Title = stringResource(R.string.top100_card_title)
    val favoritesCount = remember(allTracks) { allTracks.count { it.isFavorite } }
    val top100Count = remember(allTracks) { allTracks.count { it.playCount > 0 }.coerceAtMost(100) }
    val visiblePlaylists = remember(playlists, searchQuery, sortOrder) {
        val q = searchQuery.trim()
        val filtered = if (q.isEmpty()) playlists else playlists.filter {
            it.name.contains(q, ignoreCase = true)
        }
        when (sortOrder) {
            LibraryPlaylistSort.DATE_ADDED -> filtered.sortedByDescending { it.createdAtMs }
            LibraryPlaylistSort.NAME -> filtered.sortedBy { it.name.lowercase() }
            LibraryPlaylistSort.TRACK_COUNT -> filtered.sortedByDescending { it.trackCount }
        }
    }
    val showLikedCard = remember(searchQuery, likedTitle) {
        val q = searchQuery.trim()
        q.isEmpty() || likedTitle.contains(q, ignoreCase = true)
    }
    val showTop100Card = remember(searchQuery, top100Title) {
        val q = searchQuery.trim()
        q.isEmpty() || top100Title.contains(q, ignoreCase = true)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val pl = exportTarget
        if (uri != null && pl != null) {
            viewModel.exportPlaylist(pl, uri)
        }
        exportTarget = null
    }

    val activePlaylist = selectedId?.let { id -> playlists.find { it.id == id } }
    BackHandler(enabled = activePlaylist != null) { viewModel.openPlaylist(null) }
    if (activePlaylist != null) {
        PlaylistDetailScreen(
            playlist = activePlaylist,
            entries = selectedEntries,
            allTracks = allTracks,
            downloads = downloads,
            currentTrackUri = currentTrackUri,
            isPlaying = isPlaying,
            bottomPadding = bottomPadding,
            snackbarHostState = snackbarHostState,
            entryKey = viewModel::entryDownloadKey,
            onBack = { viewModel.openPlaylist(null) },
            onPlayQueue = { tracks, idx -> viewModel.playbackController.playQueue(tracks, idx) },
            onTogglePlayPause = viewModel.playbackController::togglePlayPause,
            onShuffleQueue = { tracks -> viewModel.playbackController.playQueue(tracks, 0, startShuffled = true) },
            onQueueAll = { tracks ->
                viewModel.playbackController.addAllToQueue(tracks)
                scope.launch { snackbarHostState.showSnackbar(queuedAllFmt.format(tracks.size)) }
            },
            onAddTracks = { tracks ->
                viewModel.addTracksToPlaylist(activePlaylist.id, tracks)
                scope.launch { snackbarHostState.showSnackbar(addedTracksFmt.format(tracks.size)) }
            },
            onRemoveEntry = viewModel::removeEntry,
            onPlayNext = { t ->
                viewModel.playbackController.playNext(t)
                scope.launch { snackbarHostState.showSnackbar(addedNextToast) }
            },
            onAddToQueue = { t ->
                viewModel.playbackController.addToQueue(t)
                scope.launch { snackbarHostState.showSnackbar(addedQueueToast) }
            },
            onDeleteTrack = viewModel::deleteTrack,
            onLinkTrack = viewModel::linkEntryToLocalTrack,
            onLinkUri = viewModel::linkEntryFromDeviceUri,
            onSearchReplace = viewModel::searchReplacementCandidates,
            onReplaceOnline = viewModel::replaceTrackAudio,
            onReplaceLocal = viewModel::replaceTrackWithLocalFile,
            previewPlayingKey = previewPlayingKey,
            onTogglePreview = { item -> scope.launch { viewModel.toggleReplacementPreview(item) } },
            onStopPreview = viewModel::stopReplacementPreview,
            onDownloadMissing = { viewModel.downloadMissingEntries(selectedEntries) },
            onDownloadSingle = viewModel::downloadSingleEntry,
            onCancelDownloads = viewModel::cancelDownloads,
            isRefreshing = isRefreshing,
            coverRefreshProgress = coverRefreshProgress,
            onRefreshCovers = {
                viewModel.refreshMissingCoversForTracks(selectedEntries.mapNotNull { it.track })
            },
            onCancelCoverRefresh = viewModel::cancelCoverRefresh,
            onRefresh = { viewModel.refreshPlaylist(activePlaylist) },
            onRenamePlaylist = { newName -> viewModel.renamePlaylist(activePlaylist.id, newName) },
            onDelete = { deleteTarget = activePlaylist },
            onExport = {
                exportTarget = activePlaylist
                exportLauncher.launch("${activePlaylist.name}.m3u8")
            }
        )
    } else {
        BackHandler(enabled = searchVisible) {
            searchVisible = false
            searchQuery = ""
        }
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val haptic = LocalHapticFeedback.current
        val currentSortLabel = stringResource(
            when (sortOrder) {
                LibraryPlaylistSort.DATE_ADDED -> R.string.sort_date_added
                LibraryPlaylistSort.NAME -> R.string.sort_name
                LibraryPlaylistSort.TRACK_COUNT -> R.string.sort_track_count
            }
        )
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
            topBar = {
                LargeTopAppBar(
                    title = { Text(stringResource(R.string.library_tab_title)) },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 10.dp)
                        ) {
                            if (coverRefreshProgress != null) {
                                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            } else {
                                ExpressiveIconButton(
                                    icon = Icons.Rounded.Image,
                                    contentDescription = stringResource(R.string.refresh_all_covers),
                                    tonal = true,
                                    size = 40.dp,
                                    onClick = { viewModel.refreshAllMissingCovers() }
                                )
                            }
                            if (downloadEntries.isNotEmpty()) {
                                DownloadsIconButton(
                                    entries = downloadEntries,
                                    onClick = { showDownloads = true }
                                )
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showCreateDialog = true },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.new_playlist),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.padding(bottom = bottomPadding)
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                CoverRefreshBanner(
                    progress = coverRefreshProgress,
                    onStop = viewModel::cancelCoverRefresh
                )
                AnimatedVisibility(visible = searchVisible) {
                    ExpressiveSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = stringResource(R.string.library_search_hint),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Surface(
                                onClick = { showSortMenu = true },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = currentSortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                listOf(
                                    LibraryPlaylistSort.DATE_ADDED to R.string.sort_date_added,
                                    LibraryPlaylistSort.NAME to R.string.sort_name,
                                    LibraryPlaylistSort.TRACK_COUNT to R.string.sort_track_count
                                ).forEach { (option, labelRes) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(labelRes)) },
                                        trailingIcon = if (sortOrder == option) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                        } else null,
                                        onClick = {
                                            sortOrder = option
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        ExpressiveIconButton(
                            icon = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.playlist_search),
                            active = searchVisible,
                            tonal = true,
                            size = 38.dp,
                            iconSize = 19.dp,
                            onClick = {
                                searchVisible = !searchVisible
                                if (!searchVisible) searchQuery = ""
                            }
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isGridView = false
                            },
                            shape = RoundedCornerShape(
                                topStart = 19.dp,
                                bottomStart = 19.dp,
                                topEnd = 6.dp,
                                bottomEnd = 6.dp
                            ),
                            color = if (!isGridView) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (!isGridView) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(width = 44.dp, height = 38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                    contentDescription = stringResource(R.string.view_list),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isGridView = true
                            },
                            shape = RoundedCornerShape(
                                topStart = 6.dp,
                                bottomStart = 6.dp,
                                topEnd = 19.dp,
                                bottomEnd = 19.dp
                            ),
                            color = if (isGridView) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isGridView) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(width = 44.dp, height = 38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.GridView,
                                    contentDescription = stringResource(R.string.view_grid),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (!showLikedCard && !showTop100Card && visiblePlaylists.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = innerPadding.calculateBottomPadding() + bottomPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateBlock(
                            icon = Icons.Rounded.Search,
                            title = stringResource(R.string.empty_playlist_tracks),
                            subtitle = null
                        )
                    }
                } else if (isGridView) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            top = 6.dp,
                            bottom = innerPadding.calculateBottomPadding() + bottomPadding + 92.dp,
                            start = 14.dp,
                            end = 14.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (showLikedCard) {
                            item(key = "pinned_liked", contentType = "liked") {
                                LikedPlaylistCard(
                                    favoritesCount = favoritesCount,
                                    onClick = onOpenFavorites
                                )
                            }
                        }
                        if (showTop100Card) {
                            item(key = "pinned_top100", contentType = "top100") {
                                Top100PlaylistCard(
                                    trackCount = top100Count,
                                    onClick = onOpenTop100
                                )
                            }
                        }
                        gridItems(
                            items = visiblePlaylists,
                            key = { it.id },
                            contentType = { "playlist" }
                        ) { pl ->
                            PlaylistCard(
                                playlist = pl,
                                onClick = { viewModel.openPlaylist(pl.id) },
                                onExport = {
                                    exportTarget = pl
                                    exportLauncher.launch("${pl.name}.m3u8")
                                },
                                onDelete = { deleteTarget = pl }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = innerPadding.calculateBottomPadding() + bottomPadding + 92.dp,
                            start = 14.dp,
                            end = 14.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showLikedCard) {
                            item(key = "pinned_liked", contentType = "liked") {
                                LikedPlaylistRow(
                                    favoritesCount = favoritesCount,
                                    onClick = onOpenFavorites
                                )
                            }
                        }
                        if (showTop100Card) {
                            item(key = "pinned_top100", contentType = "top100") {
                                Top100PlaylistRow(
                                    trackCount = top100Count,
                                    onClick = onOpenTop100
                                )
                            }
                        }
                        items(
                            items = visiblePlaylists,
                            key = { it.id },
                            contentType = { "playlist" }
                        ) { pl ->
                            PlaylistListRow(
                                playlist = pl,
                                onClick = { viewModel.openPlaylist(pl.id) },
                                onExport = {
                                    exportTarget = pl
                                    exportLauncher.launch("${pl.name}.m3u8")
                                },
                                onDelete = { deleteTarget = pl }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.new_playlist),
            initialValue = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_playlist)) },
            text = { Text(stringResource(R.string.delete_confirm, target.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deletePlaylist(target.id)
                    deleteTarget = null
                }) {
                    Text(stringResource(DesignR.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(DesignR.string.action_cancel))
                }
            }
        )
    }

    if (showDownloads) {
        DownloadsSheet(
            entries = downloadEntries,
            onCancelSingle = viewModel::cancelSingleDownload,
            onRetrySingle = viewModel::retrySingleDownload,
            onPrioritizeSingle = viewModel::prioritizeSingleDownload,
            onCancelAll = viewModel::cancelDownloads,
            onRetryFailed = viewModel::retryAllFailedDownloads,
            onClearCompleted = viewModel::clearCompletedDownloads,
            onDismiss = { showDownloads = false }
        )
    }
}

@Composable
private fun CoverRefreshBanner(
    progress: CoverRefreshProgress?,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = progress != null, modifier = modifier) {
        if (progress != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.refresh_covers_progress, progress.done, progress.total),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        TextButton(onClick = onStop) {
                            Text(stringResource(R.string.refresh_covers_stop))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = {
                            progress.done.toFloat() / progress.total.coerceAtLeast(1).toFloat()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun Top100PlaylistCard(
    trackCount: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Top100ArtworkTile(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                iconSize = 58.dp,
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.top100_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (trackCount > 0) stringResource(R.string.tracks_count, trackCount)
                        else stringResource(R.string.top100_card_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.size(width = 4.dp, height = 38.dp))
            }
        }
    }
}

@Composable
private fun Top100PlaylistRow(
    trackCount: Int,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Top100ArtworkTile(
                modifier = Modifier.size(58.dp),
                iconSize = 28.dp,
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.top100_card_title),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (trackCount > 0) stringResource(R.string.tracks_count, trackCount)
                    else stringResource(R.string.top100_card_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LikedPlaylistCard(
    favoritesCount: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            LikedArtworkTile(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                iconSize = 58.dp,
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.liked_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.tracks_count, favoritesCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Matches PlaylistCard's trailing 38.dp action height so grid cards align evenly.
                Spacer(modifier = Modifier.size(width = 4.dp, height = 38.dp))
            }
        }
    }
}

@Composable
private fun LikedPlaylistRow(
    favoritesCount: Int,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LikedArtworkTile(
                modifier = Modifier.size(58.dp),
                iconSize = 28.dp,
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.liked_card_title),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.tracks_count, favoritesCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PlaylistListRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val matched = (playlist.trackCount - playlist.unmatchedCount).coerceAtLeast(0)
    val countText = if (playlist.unmatchedCount > 0) {
        stringResource(R.string.tracks_ratio, matched, playlist.trackCount)
    } else {
        stringResource(R.string.tracks_count, playlist.trackCount)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlaylistCoverCollage(
                explicitCoverUri = playlist.coverUri,
                trackCovers = playlist.previewCovers,
                contentDescription = playlist.name,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(58.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ServiceSourceBadge(
                        service = playlist.sourceService,
                        iconSize = 14.dp
                    )
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box {
                ExpressiveIconButton(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(DesignR.string.action_more),
                    active = menuExpanded,
                    size = 38.dp,
                    iconSize = 20.dp,
                    onClick = { menuExpanded = true }
                )
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                        text = { Text(stringResource(R.string.export_m3u)) },
                        onClick = {
                            menuExpanded = false
                            onExport()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                        text = { Text(stringResource(DesignR.string.action_delete)) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val matched = (playlist.trackCount - playlist.unmatchedCount).coerceAtLeast(0)
    val countText = if (playlist.unmatchedCount > 0) {
        stringResource(R.string.tracks_ratio, matched, playlist.trackCount)
    } else {
        stringResource(R.string.tracks_count, playlist.trackCount)
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                PlaylistCoverCollage(
                    explicitCoverUri = playlist.coverUri,
                    trackCovers = playlist.previewCovers,
                    contentDescription = playlist.name,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                    tonalElevation = 4.dp,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    ServiceSourceBadge(
                        service = playlist.sourceService,
                        iconSize = 18.dp,
                        modifier = Modifier.padding(5.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    ExpressiveIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(DesignR.string.action_more),
                        active = menuExpanded,
                        size = 38.dp,
                        iconSize = 20.dp,
                        onClick = { menuExpanded = true }
                    )
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                            text = { Text(stringResource(R.string.export_m3u)) },
                            onClick = {
                                menuExpanded = false
                                onExport()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                            text = { Text(stringResource(DesignR.string.action_delete)) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistDetailScreen(
    playlist: Playlist,
    entries: List<PlaylistEntry>,
    allTracks: List<Track>,
    downloads: Map<String, TrackDownloadState>,
    currentTrackUri: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    snackbarHostState: SnackbarHostState,
    entryKey: (Long) -> String,
    onBack: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onShuffleQueue: (List<Track>) -> Unit,
    onQueueAll: (List<Track>) -> Unit,
    onAddTracks: (List<Track>) -> Unit,
    onRemoveEntry: (Long) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onLinkTrack: (Long, Track) -> Unit,
    onLinkUri: (Long, Uri) -> Unit,
    onSearchReplace: suspend (String) -> Result<List<OnlineSearchResult>>,
    onReplaceOnline: suspend (Track, OnlineSearchResult) -> Result<Track>,
    onReplaceLocal: suspend (Track, Uri) -> Result<Track>,
    previewPlayingKey: String?,
    onTogglePreview: (OnlineSearchResult) -> Unit,
    onStopPreview: () -> Unit,
    onDownloadMissing: () -> Unit,
    onDownloadSingle: (PlaylistEntry) -> Unit,
    onCancelDownloads: () -> Unit,
    isRefreshing: Boolean,
    coverRefreshProgress: CoverRefreshProgress?,
    onRefreshCovers: () -> Unit,
    onCancelCoverRefresh: () -> Unit,
    onRefresh: () -> Unit,
    onRenamePlaylist: (String) -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit
) {
    val canRefresh = !playlist.sourceUrl.isNullOrBlank() && playlist.sourceService in setOf(
        ImportService.SPOTIFY,
        ImportService.YANDEX_MUSIC,
        ImportService.YOUTUBE,
        ImportService.YOUTUBE_MUSIC,
        ImportService.DYSPRIX
    )
    val playableTracks = remember(entries) { entries.mapNotNull { it.track } }
    val isThisPlaylistActive = remember(currentTrackUri, playableTracks) {
        currentTrackUri != null && playableTracks.any { it.uri == currentTrackUri }
    }
    val isThisPlaylistPlaying = isThisPlaylistActive && isPlaying
    val totalDurationMs = remember(entries) { entries.sumOf { it.displayDurationMs } }
    val missingCount = remember(entries) { entries.count { !it.isMatched } }
    val activeCount = entries.count { entry ->
        val st = downloads[entryKey(entry.id)]
        st is TrackDownloadState.Queued || st is TrackDownloadState.Searching || st is TrackDownloadState.Downloading
    }
    var showMenu by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddTracksSheet by remember { mutableStateOf(false) }
    var linkTargetEntry by remember { mutableStateOf<PlaylistEntry?>(null) }
    var showLibraryPickerFor by remember { mutableStateOf<PlaylistEntry?>(null) }
    var entryActionTarget by remember { mutableStateOf<PlaylistEntry?>(null) }
    var replaceTargetTrack by remember { mutableStateOf<Track?>(null) }
    var replaceResults by remember { mutableStateOf<List<OnlineSearchResult>>(emptyList()) }
    var isSearchingReplace by remember { mutableStateOf(false) }
    var replaceError by remember { mutableStateOf<String?>(null) }
    var replacingResultId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var isEditingTitle by remember(playlist.id) { mutableStateOf(false) }
    var titleDraft by remember(playlist.id, playlist.name) { mutableStateOf(playlist.name) }
    val titleFocusRequester = remember { FocusRequester() }
    val commitTitleRename: () -> Unit = {
        val trimmed = titleDraft.trim()
        if (trimmed.isNotEmpty() && trimmed != playlist.name) {
            onRenamePlaylist(trimmed)
        } else {
            titleDraft = playlist.name
        }
        isEditingTitle = false
    }
    BackHandler(enabled = isEditingTitle) {
        isEditingTitle = false
        titleDraft = playlist.name
    }
    val replaceDoneMsg = stringResource(DesignR.string.replace_done)
    val replaceFailedMsg = stringResource(DesignR.string.replace_failed)

    val replaceLocalPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = replaceTargetTrack
        if (uri != null && target != null) {
            scope.launch {
                val res = onReplaceLocal(target, uri)
                replaceTargetTrack = null
                onStopPreview()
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
            onSearchReplace(q).fold(
                onSuccess = { list -> replaceResults = list },
                onFailure = { err -> replaceError = err.message ?: replaceFailedMsg }
            )
            isSearchingReplace = false
        }
    }

    BackHandler(enabled = searchVisible) {
        searchVisible = false
        searchQuery = ""
    }

    val filteredEntries = remember(entries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) entries else entries.filter { entry ->
            entry.displayTitle.lowercase().contains(q) ||
                entry.displayArtist.lowercase().contains(q) ||
                entry.externalAlbum.orEmpty().lowercase().contains(q) ||
                entry.track?.album.orEmpty().lowercase().contains(q)
        }
    }

    val deviceAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val entry = linkTargetEntry
        if (uri != null && entry != null) {
            onLinkUri(entry.id, uri)
        }
        linkTargetEntry = null
    }

    val moreDesc = stringResource(DesignR.string.action_more)
    val linkLabel = stringResource(R.string.link_file)
    val missingLabel = stringResource(R.string.missing_file)
    val downloadOneDesc = stringResource(R.string.download_one)
    val searchingLabel = stringResource(R.string.status_searching)
    val notFoundLabel = stringResource(R.string.status_not_found)
    val failedLabel = stringResource(R.string.status_failed)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = playlist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                titleDraft = playlist.name
                                isEditingTitle = true
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                },
                navigationIcon = {
                    ExpressiveIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(DesignR.string.action_back),
                        tonal = true,
                        size = 40.dp,
                        onClick = onBack,
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp)
                    )
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        if (canRefresh) {
                            if (isRefreshing) {
                                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                            } else {
                                ExpressiveIconButton(
                                    icon = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.refresh_playlist),
                                    tonal = true,
                                    size = 40.dp,
                                    onClick = onRefresh
                                )
                            }
                        }
                        Box {
                            ExpressiveIconButton(
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = moreDesc,
                                active = showMenu,
                                tonal = true,
                                size = 40.dp,
                                onClick = { showMenu = true }
                            )
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (canRefresh) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                    text = { Text(stringResource(R.string.refresh_playlist)) },
                                    onClick = { showMenu = false; onRefresh() }
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                text = { Text(stringResource(R.string.refresh_all_covers)) },
                                enabled = coverRefreshProgress == null,
                                onClick = { showMenu = false; onRefreshCovers() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                                text = { Text(stringResource(R.string.export_m3u)) },
                                onClick = { showMenu = false; onExport() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                text = { Text(stringResource(DesignR.string.action_delete)) },
                                onClick = { showMenu = false; onDelete() }
                            )
                        }
                    }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + bottomPadding + 20.dp
            )
        ) {
            item(key = "pl_cover_progress", contentType = "cover_progress") {
                CoverRefreshBanner(
                    progress = coverRefreshProgress,
                    onStop = onCancelCoverRefresh
                )
            }
            item(key = "pl_header", contentType = "header") {
                val countSummary = if (playlist.unmatchedCount > 0) {
                    val matched = (playlist.trackCount - playlist.unmatchedCount).coerceAtLeast(0)
                    stringResource(R.string.tracks_ratio, matched, playlist.trackCount)
                } else {
                    stringResource(R.string.tracks_count, entries.size)
                }
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val livePreviewCovers = remember(entries, playlist.previewCovers) {
                            entries.mapNotNull { it.track?.artworkUri?.takeIf { u -> u.isNotBlank() } }
                                .distinct()
                                .take(4)
                                .ifEmpty { playlist.previewCovers }
                        }
                        Box(modifier = Modifier.size(196.dp)) {
                            PlaylistCoverCollage(
                                explicitCoverUri = playlist.coverUri,
                                trackCovers = livePreviewCovers,
                                contentDescription = playlist.name,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                tonalElevation = 4.dp,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                            ) {
                                ServiceSourceBadge(
                                    service = playlist.sourceService,
                                    iconSize = 20.dp,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        if (isEditingTitle) {
                            LaunchedEffect(Unit) {
                                titleFocusRequester.requestFocus()
                            }
                            OutlinedTextField(
                                value = titleDraft,
                                onValueChange = { titleDraft = it },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { commitTitleRename() }),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = commitTitleRename) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = stringResource(DesignR.string.action_save)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                isEditingTitle = false
                                                titleDraft = playlist.name
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(DesignR.string.action_cancel)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(titleFocusRequester)
                            )
                        } else {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        titleDraft = playlist.name
                                        isEditingTitle = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                ServiceSourceBadge(
                                    service = playlist.sourceService,
                                    iconSize = 16.dp
                                )
                                val metaLine = buildString {
                                    append(serviceLabel(playlist.sourceService))
                                    append(" · ")
                                    append(countSummary)
                                    if (totalDurationMs > 0L) {
                                        append(" · ")
                                        append(formatDuration(totalDurationMs))
                                    }
                                }
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        ExpressiveConnectedButtonGroup(
                            items = listOf(
                                ExpressiveActionButton(
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = stringResource(R.string.playlist_queue_all),
                                    weight = 1f,
                                    enabled = playableTracks.isNotEmpty(),
                                    onClick = { onQueueAll(playableTracks) }
                                ),
                                ExpressiveActionButton(
                                    icon = Icons.Rounded.Shuffle,
                                    contentDescription = stringResource(DesignR.string.action_shuffle),
                                    weight = 1f,
                                    enabled = playableTracks.isNotEmpty(),
                                    onClick = { onShuffleQueue(playableTracks) }
                                ),
                                ExpressiveActionButton(
                                    icon = if (isThisPlaylistPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(
                                        if (isThisPlaylistPlaying) DesignR.string.action_pause else DesignR.string.action_play
                                    ),
                                    weight = 2.2f,
                                    isPrimary = true,
                                    isActive = isThisPlaylistActive,
                                    enabled = playableTracks.isNotEmpty(),
                                    onClick = {
                                        if (isThisPlaylistActive) onTogglePlayPause()
                                        else onPlayQueue(playableTracks, 0)
                                    }
                                )
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveConnectedButtonGroup(
                            height = 44.dp,
                            outerCorner = 22.dp,
                            innerCorner = 6.dp,
                            pressedInnerCorner = 14.dp,
                            items = listOf(
                                ExpressiveActionButton(
                                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = stringResource(R.string.playlist_add_tracks),
                                    label = stringResource(R.string.playlist_add_tracks),
                                    onClick = { showAddTracksSheet = true }
                                ),
                                ExpressiveActionButton(
                                    icon = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.playlist_search),
                                    label = stringResource(R.string.playlist_search),
                                    isPrimary = searchVisible,
                                    onClick = {
                                        searchVisible = !searchVisible
                                        if (!searchVisible) searchQuery = ""
                                    }
                                ),
                                if (canRefresh) {
                                    ExpressiveActionButton(
                                        icon = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.refresh_playlist),
                                        label = stringResource(R.string.refresh_playlist).substringBefore(" "),
                                        enabled = !isRefreshing,
                                        onClick = onRefresh
                                    )
                                } else {
                                    ExpressiveActionButton(
                                        icon = Icons.Rounded.FileDownload,
                                        contentDescription = stringResource(R.string.playlist_export_short),
                                        label = stringResource(R.string.playlist_export_short),
                                        onClick = onExport
                                    )
                                }
                            )
                        )
                    }
                }
            }

            item(key = "pl_search", contentType = "search") {
                AnimatedVisibility(visible = searchVisible) {
                    ExpressiveSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = stringResource(R.string.playlist_search_hint),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            if (missingCount > 0) {
                item(key = "missing_banner", contentType = "banner") {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            if (activeCount > 0) {
                                LinearProgressIndicator(
                                    progress = {
                                        playableTracks.size.toFloat() / entries.size.coerceAtLeast(1).toFloat()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.downloading_progress, playableTracks.size, entries.size),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    OutlinedButton(onClick = onCancelDownloads) {
                                        Text(stringResource(R.string.stop_downloads))
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.missing_tracks_banner, missingCount),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(onClick = onDownloadMissing, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.download_open_sources))
                                }
                            }
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item(key = "empty_entries", contentType = "empty") {
                    EmptyStateBlock(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = stringResource(R.string.empty_playlist_tracks)
                    )
                }
            } else {
                itemsIndexed(
                    items = filteredEntries,
                    key = { _, e -> e.id },
                    contentType = { _, e -> if (e.isMatched) "matched" else "unmatched" }
                ) { _, entry ->
                    val track = entry.track
                    if (track != null) {
                        TrackListItem(
                            track = track,
                            isCurrent = track.uri == currentTrackUri,
                            isPlaying = isPlaying,
                            onClick = {
                                val playableIdx = playableTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                onPlayQueue(playableTracks, playableIdx)
                            },
                            onMoreClick = { entryActionTarget = entry },
                            moreContentDescription = moreDesc
                        )
                    } else {
                        val dlState = downloads[entryKey(entry.id)] ?: TrackDownloadState.Idle
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.displayTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val statusText = when (dlState) {
                                        is TrackDownloadState.Searching -> searchingLabel
                                        is TrackDownloadState.NotFound -> notFoundLabel
                                        is TrackDownloadState.Failed -> failedLabel
                                        else -> missingLabel
                                    }
                                    Text(
                                        text = if (entry.displayArtist.isNotBlank()) {
                                            "${entry.displayArtist} · $statusText"
                                        } else statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (dlState is TrackDownloadState.Searching) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                when (dlState) {
                                    is TrackDownloadState.Queued, is TrackDownloadState.Searching -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier
                                                .padding(horizontal = 12.dp)
                                                .size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                    is TrackDownloadState.Downloading -> {
                                        CircularProgressIndicator(
                                            progress = { dlState.progress },
                                            modifier = Modifier
                                                .padding(horizontal = 12.dp)
                                                .size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                    else -> {
                                        IconButton(onClick = { onDownloadSingle(entry) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = downloadOneDesc,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { linkTargetEntry = entry }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = linkLabel
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    linkTargetEntry?.let { entry ->
        if (showLibraryPickerFor == null) {
            ModalBottomSheet(onDismissRequest = { linkTargetEntry = null }) {
                Text(
                    text = entry.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                Column(modifier = Modifier.padding(bottom = 24.dp)) {
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.LibraryMusic, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.link_from_library)) },
                        modifier = Modifier.clickable {
                            showLibraryPickerFor = entry
                        }
                    )
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.link_from_device)) },
                        modifier = Modifier.clickable {
                            deviceAudioPicker.launch(arrayOf("audio/*"))
                        }
                    )
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.remove_entry)) },
                        modifier = Modifier.clickable {
                            onRemoveEntry(entry.id)
                            linkTargetEntry = null
                        }
                    )
                }
            }
        }
    }

    showLibraryPickerFor?.let { entry ->
        ModalBottomSheet(onDismissRequest = {
            showLibraryPickerFor = null
            linkTargetEntry = null
        }) {
            Text(
                text = stringResource(R.string.link_from_library),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(
                    items = allTracks,
                    key = { it.id },
                    contentType = { "pick_track" }
                ) { track ->
                    ListItem(
                        leadingContent = {
                            ArtworkImage(
                                artworkUri = track.artworkUri,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                shape = RoundedCornerShape(8.dp)
                            )
                        },
                        headlineContent = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable {
                            onLinkTrack(entry.id, track)
                            showLibraryPickerFor = null
                            linkTargetEntry = null
                        }
                    )
                }
            }
        }
    }

    entryActionTarget?.let { entry ->
        ModalBottomSheet(onDismissRequest = { entryActionTarget = null }) {
            Text(
                text = entry.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                entry.track?.let { t ->
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.QueuePlayNext, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.action_play_next)) },
                        modifier = Modifier.clickable {
                            onPlayNext(t)
                            entryActionTarget = null
                        }
                    )
                    ListItem(
                        leadingContent = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.action_add_queue)) },
                        modifier = Modifier.clickable {
                            onAddToQueue(t)
                            entryActionTarget = null
                        }
                    )
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                        headlineContent = { Text(stringResource(DesignR.string.replace_title)) },
                        modifier = Modifier.clickable {
                            replaceResults = emptyList()
                            replaceError = null
                            replaceTargetTrack = t
                            entryActionTarget = null
                            startReplaceSearch("${t.artist} ${t.title}".trim())
                        }
                    )
                }
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.remove_entry)) },
                    modifier = Modifier.clickable {
                        onRemoveEntry(entry.id)
                        entryActionTarget = null
                    }
                )
                entry.track?.let { t ->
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
                            onDeleteTrack(t)
                            entryActionTarget = null
                        }
                    )
                }
            }
        }
    }
    if (showAddTracksSheet) {
        val existingIds = remember(entries) { entries.mapNotNull { it.track?.id }.toSet() }
        AddTracksToPlaylistSheet(
            allTracks = allTracks,
            existingTrackIds = existingIds,
            onConfirm = { picked ->
                onAddTracks(picked)
                showAddTracksSheet = false
            },
            onDismiss = { showAddTracksSheet = false }
        )
    }

    replaceTargetTrack?.let { target ->
        ReplaceTrackSheet(
            track = target,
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
                    val res = onReplaceOnline(target, item)
                    replacingResultId = null
                    if (res.isSuccess) {
                        replaceTargetTrack = null
                        snackbarHostState.showSnackbar(replaceDoneMsg)
                    } else {
                        replaceError = res.exceptionOrNull()?.message ?: replaceFailedMsg
                    }
                }
            },
            onTogglePreview = onTogglePreview,
            onDismiss = {
                onStopPreview()
                replaceTargetTrack = null
            }
        )
    }
}

@Composable
private fun PlaylistQuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false
) {
    val bg = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTracksToPlaylistSheet(
    allTracks: List<Track>,
    existingTrackIds: Set<Long>,
    onConfirm: (List<Track>) -> Unit,
    onDismiss: () -> Unit
) {
    var filter by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val candidates = remember(allTracks, existingTrackIds, filter) {
        val base = allTracks.filterNot { it.id in existingTrackIds }
        val q = filter.trim().lowercase()
        if (q.isEmpty()) base else base.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.playlist_add_tracks_title),
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text(stringResource(R.string.playlist_search_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (filter.isNotEmpty()) {
                        IconButton(onClick = { filter = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (selectedIds.isNotEmpty()) {
                Button(
                    onClick = {
                        onConfirm(allTracks.filter { it.id in selectedIds })
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.playlist_add_selected, selectedIds.size))
                }
            }
            if (candidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.playlist_all_already_in),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(
                        items = candidates,
                        key = { it.id },
                        contentType = { "add_track" }
                    ) { track ->
                        val checked = track.id in selectedIds
                        ListItem(
                            leadingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            selectedIds = if (checked) selectedIds - track.id else selectedIds + track.id
                                        }
                                    )
                                    ArtworkImage(
                                        artworkUri = track.artworkUri,
                                        contentDescription = null,
                                        modifier = Modifier.size(40.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                            },
                            headlineContent = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.clickable {
                                selectedIds = if (checked) selectedIds - track.id else selectedIds + track.id
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.playlist_name_hint)) }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) {
                Text(stringResource(DesignR.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(DesignR.string.action_cancel))
            }
        }
    )
}
