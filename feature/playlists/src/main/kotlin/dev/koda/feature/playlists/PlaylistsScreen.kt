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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import dev.koda.core.designsystem.KodaPolygonShapes
import dev.koda.core.designsystem.PlaylistCoverCollage
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.ServiceSourceBadge
import dev.koda.core.designsystem.StaticPolygonShape
import dev.koda.core.designsystem.TrackListItem
import dev.koda.core.model.formatDuration
import dev.koda.core.model.DownloadQueueEntry
import dev.koda.core.model.DownloadRequest
import dev.koda.core.model.ImportService
import dev.koda.core.model.Playlist
import dev.koda.core.model.PlaylistEntry
import dev.koda.core.model.Track
import dev.koda.core.model.TrackDownloadState
import dev.koda.core.playback.PlaybackController
import dev.koda.data.importer.ImportRepository
import dev.koda.data.importer.TrackDownloadManager
import dev.koda.data.library.LibraryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val importRepository: ImportRepository,
    private val trackDownloadManager: TrackDownloadManager,
    val playbackController: PlaybackController
) : ViewModel() {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    bottomPadding: Dp,
    openPlaylistId: Long? = null,
    onOpenPlaylistConsumed: () -> Unit = {},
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

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }
    var exportTarget by remember { mutableStateOf<Playlist?>(null) }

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
            onDownloadMissing = { viewModel.downloadMissingEntries(selectedEntries) },
            onDownloadSingle = viewModel::downloadSingleEntry,
            onCancelDownloads = viewModel::cancelDownloads,
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshPlaylist(activePlaylist) },
            onRename = { renameTarget = activePlaylist },
            onDelete = { deleteTarget = activePlaylist },
            onExport = {
                exportTarget = activePlaylist
                exportLauncher.launch("${activePlaylist.name}.m3u8")
            }
        )
    } else {
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
            topBar = {
                LargeTopAppBar(
                    title = { Text(stringResource(R.string.playlists_title)) },
                    actions = {
                        DownloadsIconButton(
                            entries = downloadEntries,
                            onClick = { showDownloads = true }
                        )
                    },
                    scrollBehavior = scrollBehavior
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    shape = StaticPolygonShape(KodaPolygonShapes.SquirclePolygon),
                    modifier = Modifier.padding(bottom = bottomPadding)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.new_playlist)
                    )
                }
            }
        ) { innerPadding ->
            if (playlists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding(), bottom = innerPadding.calculateBottomPadding() + bottomPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateBlock(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = stringResource(R.string.empty_playlists_title),
                        subtitle = stringResource(R.string.empty_playlists_body),
                        actionLabel = stringResource(R.string.new_playlist),
                        onAction = { showCreateDialog = true }
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 88.dp,
                        start = 14.dp,
                        end = 14.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    gridItems(
                        items = playlists,
                        key = { it.id },
                        contentType = { "playlist" }
                    ) { pl ->
                        PlaylistCard(
                            playlist = pl,
                            onClick = { viewModel.openPlaylist(pl.id) },
                            onRename = { renameTarget = pl },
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

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = stringResource(R.string.rename_playlist),
            initialValue = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.renamePlaylist(target.id, name)
                renameTarget = null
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
private fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onRename: () -> Unit,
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
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(DesignR.string.action_more),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            text = { Text(stringResource(DesignR.string.action_rename)) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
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
    onShuffleQueue: (List<Track>) -> Unit,
    onQueueAll: (List<Track>) -> Unit,
    onAddTracks: (List<Track>) -> Unit,
    onRemoveEntry: (Long) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onLinkTrack: (Long, Track) -> Unit,
    onLinkUri: (Long, Uri) -> Unit,
    onDownloadMissing: () -> Unit,
    onDownloadSingle: (PlaylistEntry) -> Unit,
    onCancelDownloads: () -> Unit,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRename: () -> Unit,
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
                title = { Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(DesignR.string.action_back)
                        )
                    }
                },
                actions = {
                    if (canRefresh) {
                        IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                            if (isRefreshing) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.refresh_playlist)
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = moreDesc)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (canRefresh) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                    text = { Text(stringResource(R.string.refresh_playlist)) },
                                    onClick = { showMenu = false; onRefresh() }
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                text = { Text(stringResource(DesignR.string.action_rename)) },
                                onClick = { showMenu = false; onRename() }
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
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + bottomPadding + 20.dp
            )
        ) {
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
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { if (playableTracks.isNotEmpty()) onPlayQueue(playableTracks, 0) },
                                enabled = playableTracks.isNotEmpty(),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(DesignR.string.action_play), maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = { if (playableTracks.isNotEmpty()) onShuffleQueue(playableTracks) },
                                enabled = playableTracks.isNotEmpty(),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(DesignR.string.action_shuffle), maxLines = 1, softWrap = false)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlaylistQuickAction(
                                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                label = stringResource(R.string.playlist_add_tracks),
                                onClick = { showAddTracksSheet = true },
                                modifier = Modifier.weight(1f)
                            )
                            PlaylistQuickAction(
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                label = stringResource(R.string.playlist_queue_all),
                                enabled = playableTracks.isNotEmpty(),
                                onClick = { onQueueAll(playableTracks) },
                                modifier = Modifier.weight(1f)
                            )
                            PlaylistQuickAction(
                                icon = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                label = stringResource(R.string.playlist_search),
                                active = searchVisible,
                                onClick = {
                                    searchVisible = !searchVisible
                                    if (!searchVisible) searchQuery = ""
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (canRefresh) {
                                PlaylistQuickAction(
                                    icon = Icons.Rounded.Refresh,
                                    label = stringResource(R.string.refresh_playlist).substringBefore(" "),
                                    enabled = !isRefreshing,
                                    onClick = onRefresh,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                PlaylistQuickAction(
                                    icon = Icons.Rounded.FileDownload,
                                    label = stringResource(R.string.playlist_export_short),
                                    onClick = onExport,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "pl_search", contentType = "search") {
                AnimatedVisibility(visible = searchVisible) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.playlist_search_hint)) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = null)
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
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
