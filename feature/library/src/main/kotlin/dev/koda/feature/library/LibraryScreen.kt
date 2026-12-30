package dev.koda.feature.library

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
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
import dev.koda.core.designsystem.ExpressiveFilterChip
import dev.koda.core.designsystem.ExpressiveIconButton
import dev.koda.core.designsystem.ExpressiveSearchField
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.ReplaceTrackSheet
import dev.koda.core.designsystem.TabularNumStyle
import dev.koda.core.designsystem.TrackEditorSheet
import dev.koda.core.designsystem.TrackListItem
import dev.koda.core.designsystem.formatMetadataLookupError
import dev.koda.core.designsystem.readCompressedCoverBytes
import dev.koda.core.model.Album
import dev.koda.core.model.Artist
import dev.koda.core.model.ArtistAlbum
import dev.koda.core.model.ArtistProfile
import dev.koda.core.model.CoverArtCandidate
import dev.koda.core.model.DownloadQueueEntry
import dev.koda.core.model.DownloadRequest
import dev.koda.core.model.FolderSummary
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.MetadataLookupResult
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.Playlist
import dev.koda.core.model.RemoteAlbumTrack
import dev.koda.core.model.SortOrder
import dev.koda.core.model.Track
import dev.koda.core.model.TrackDownloadState
import dev.koda.core.model.TrackSource
import dev.koda.core.model.formatDuration
import dev.koda.core.playback.PlaybackController
import dev.koda.core.playback.TrackPreviewPlayer
import dev.koda.data.importer.ArtistInfoResolver
import dev.koda.data.importer.CoverArtResolver
import dev.koda.data.importer.TrackDownloadManager
import dev.koda.data.importer.TrackMatcher
import dev.koda.data.library.AudioMetadataSanitizer
import dev.koda.data.library.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val folders: List<FolderSummary> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.DATE_ADDED,
    val isScanning: Boolean = false
)

sealed interface LibraryDetail {
    data class AlbumDetail(val albumId: Long, val title: String, val artist: String, val artworkUri: String?) : LibraryDetail
    data class ArtistDetail(val artistName: String, val artworkUri: String?) : LibraryDetail
    data class FolderDetail(val folderName: String) : LibraryDetail
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val artistInfoResolver: ArtistInfoResolver,
    private val trackDownloadManager: TrackDownloadManager,
    private val coverArtResolver: CoverArtResolver,
    private val trackPreviewPlayer: TrackPreviewPlayer,
    val playbackController: PlaybackController
) : ViewModel() {
    private val _searchQuery = MutableStateFlow("")
    private val _sortOrder = MutableStateFlow(SortOrder.DATE_ADDED)
    private val _isScanning = MutableStateFlow(false)
    private val _importedMessageCount = MutableSharedFlow<Int>()
    val importedMessageCount: SharedFlow<Int> = _importedMessageCount.asSharedFlow()

    val downloads: StateFlow<Map<String, TrackDownloadState>> = trackDownloadManager.downloads
    val downloadEntries: StateFlow<List<DownloadQueueEntry>> = trackDownloadManager.downloadEntries

    fun cancelSingleDownload(key: String) = trackDownloadManager.cancelSingle(key)
    fun retrySingleDownload(key: String) = trackDownloadManager.retrySingle(key)
    fun prioritizeSingleDownload(key: String) = trackDownloadManager.prioritizeDownload(key)
    fun retryAllFailedDownloads() = trackDownloadManager.retryAllFailed()
    fun clearCompletedDownloads() = trackDownloadManager.clearCompleted()

    private val _artistProfiles = MutableStateFlow<Map<String, ArtistProfile?>>(emptyMap())
    val artistProfiles: StateFlow<Map<String, ArtistProfile?>> = _artistProfiles.asStateFlow()
    private val inFlightArtists = mutableSetOf<String>()

    private val _artistAlbums = MutableStateFlow<Map<String, List<ArtistAlbum>>>(emptyMap())
    val artistAlbums: StateFlow<Map<String, List<ArtistAlbum>>> = _artistAlbums.asStateFlow()

    private val _loadingAlbumsArtist = MutableStateFlow<String?>(null)
    val loadingAlbumsArtist: StateFlow<String?> = _loadingAlbumsArtist.asStateFlow()

    private val _activeRemoteAlbum = MutableStateFlow<ArtistAlbum?>(null)
    val activeRemoteAlbum: StateFlow<ArtistAlbum?> = _activeRemoteAlbum.asStateFlow()

    private val _remoteAlbumTracks = MutableStateFlow<List<RemoteAlbumTrack>>(emptyList())
    val remoteAlbumTracks: StateFlow<List<RemoteAlbumTrack>> = _remoteAlbumTracks.asStateFlow()

    private val _isLoadingAlbumTracks = MutableStateFlow(false)
    val isLoadingAlbumTracks: StateFlow<Boolean> = _isLoadingAlbumTracks.asStateFlow()

    private val _albumCoverOverrides = MutableStateFlow<Map<String, String>>(emptyMap())
    val albumCoverOverrides: StateFlow<Map<String, String>> = _albumCoverOverrides.asStateFlow()
    private val requestedAlbumCovers = mutableSetOf<String>()

    fun albumCoverKey(title: String, artist: String): String =
        "${title.trim().lowercase()}|${AudioMetadataSanitizer.primaryArtistName(artist).lowercase()}"

    fun loadAlbumCover(title: String, artist: String, existingCover: String? = null) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val key = albumCoverKey(cleanTitle, artist)
        if (!requestedAlbumCovers.add(key)) return
        viewModelScope.launch {
            if (!existingCover.isNullOrBlank()) {
                libraryRepository.propagateAlbumArtwork(cleanTitle, artist, existingCover)
                _albumCoverOverrides.value = _albumCoverOverrides.value + (key to existingCover)
                return@launch
            }
            val coverUrl = coverArtResolver.findAlbumCover(cleanTitle, artist) ?: run {
                requestedAlbumCovers.remove(key)
                return@launch
            }
            val bytes = coverArtResolver.downloadBytes(coverUrl)
            val finalUri = libraryRepository.updateAlbumArtwork(cleanTitle, artist, bytes, remoteUrl = coverUrl) ?: coverUrl
            _albumCoverOverrides.value = _albumCoverOverrides.value + (key to finalUri)
        }
    }

    fun loadArtistProfile(artistName: String) {
        if (artistName.isBlank()) return
        val existing = _artistProfiles.value[artistName]
        if (existing != null && !existing.avatarUrl.isNullOrBlank()) return
        if (!inFlightArtists.add(artistName)) return
        viewModelScope.launch {
            try {
                val profile = artistInfoResolver.getArtistProfile(artistName)
                if (profile != null) {
                    _artistProfiles.value = _artistProfiles.value + (artistName to profile)
                }
            } finally {
                inFlightArtists.remove(artistName)
            }
        }
    }

    fun loadArtistAlbums(artistName: String) {
        if (artistName.isBlank() || _artistAlbums.value.containsKey(artistName)) return
        viewModelScope.launch {
            _loadingAlbumsArtist.value = artistName
            try {
                val knownId = _artistProfiles.value[artistName]?.deezerId
                val albums = artistInfoResolver.getArtistAlbums(artistName, knownId)
                _artistAlbums.value = _artistAlbums.value + (artistName to albums)
            } finally {
                if (_loadingAlbumsArtist.value == artistName) {
                    _loadingAlbumsArtist.value = null
                }
            }
        }
    }

    fun openRemoteAlbum(album: ArtistAlbum, artistName: String) {
        _activeRemoteAlbum.value = album
        _remoteAlbumTracks.value = emptyList()
        viewModelScope.launch {
            _isLoadingAlbumTracks.value = true
            try {
                _remoteAlbumTracks.value = artistInfoResolver.getAlbumTracks(album, artistName)
            } finally {
                _isLoadingAlbumTracks.value = false
            }
        }
    }

    fun closeRemoteAlbum() {
        _activeRemoteAlbum.value = null
        _remoteAlbumTracks.value = emptyList()
    }

    fun albumTrackKey(artist: String, title: String): String =
        "alb_${artist.trim().lowercase()}|${title.trim().lowercase()}"

    fun findLocalTrackForRemote(track: RemoteAlbumTrack, localTracks: List<Track>): Track? {
        if (localTracks.isEmpty()) return null
        val draft = ImportedTrackDraft(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs.takeIf { it > 0L }
        )
        return TrackMatcher.matchSingle(draft, localTracks)?.first
    }

    fun downloadAlbumTrack(track: RemoteAlbumTrack) {
        val req = DownloadRequest(
            key = albumTrackKey(track.artist, track.title),
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs.takeIf { it > 0L },
            coverUrl = track.coverUrl
        )
        trackDownloadManager.downloadMissingBatch(listOf(req))
    }

    fun downloadMissingAlbumTracks(tracks: List<RemoteAlbumTrack>, localTracks: List<Track>) {
        val requests = tracks
            .filter { findLocalTrackForRemote(it, localTracks) == null }
            .map { track ->
                DownloadRequest(
                    key = albumTrackKey(track.artist, track.title),
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs.takeIf { it > 0L },
                    coverUrl = track.coverUrl
                )
            }
        if (requests.isNotEmpty()) {
            trackDownloadManager.downloadMissingBatch(requests)
        }
    }

    fun cancelDownloads() {
        trackDownloadManager.cancelActiveDownloads()
    }

    val previewPlayingKey: StateFlow<String?> = trackPreviewPlayer.playingKey

    suspend fun searchCoverCandidates(title: String, artist: String): MetadataLookupResult<List<CoverArtCandidate>> {
        return coverArtResolver.searchArtworkCandidates(title, artist)
    }

    suspend fun downloadCoverBytesDetailed(url: String): MetadataLookupResult<ByteArray> {
        return coverArtResolver.downloadBytesDetailed(url)
    }

    suspend fun saveTrackEdits(
        track: Track,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newCoverBytes: ByteArray?,
        newCoverRemoteUrl: String? = null
    ): Boolean {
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

    val currentTrackUri: StateFlow<String?> = playbackController.state
        .map { it.currentTrack?.uri }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isPlaying: StateFlow<Boolean> = playbackController.state
        .map { it.isPlaying }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val uiState: StateFlow<LibraryUiState> = combine(
        libraryRepository.observeTracks(),
        libraryRepository.observeAlbums(),
        libraryRepository.observeArtists(),
        libraryRepository.observeFolders(),
        libraryRepository.observePlaylists(),
        _searchQuery,
        _sortOrder,
        _isScanning
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val allTracks = arr[0] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val allAlbums = arr[1] as List<Album>
        @Suppress("UNCHECKED_CAST")
        val allArtists = arr[2] as List<Artist>
        @Suppress("UNCHECKED_CAST")
        val allFolders = arr[3] as List<FolderSummary>
        @Suppress("UNCHECKED_CAST")
        val playlists = arr[4] as List<Playlist>
        val query = arr[5] as String
        val sort = arr[6] as SortOrder
        val scanning = arr[7] as Boolean

        val q = query.trim().lowercase()
        val filteredTracks = if (q.isEmpty()) allTracks else {
            allTracks.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        val sortedTracks = when (sort) {
            SortOrder.TITLE -> filteredTracks.sortedBy { it.title.lowercase() }
            SortOrder.ARTIST -> filteredTracks.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
            SortOrder.ALBUM -> filteredTracks.sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber }))
            SortOrder.DATE_ADDED -> filteredTracks.sortedWith(
                compareByDescending<Track> { it.dateAddedSec }.thenByDescending { it.id }
            )
            SortOrder.DURATION -> filteredTracks.sortedByDescending { it.durationMs }
        }
        LibraryUiState(
            tracks = sortedTracks,
            albums = if (q.isEmpty()) allAlbums else allAlbums.filter {
                it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
            },
            artists = if (q.isEmpty()) allArtists else allArtists.filter {
                it.name.lowercase().contains(q)
            },
            folders = if (q.isEmpty()) allFolders else allFolders.filter {
                it.name.lowercase().contains(q)
            },
            playlists = playlists,
            searchQuery = query,
            sortOrder = sort,
            isScanning = scanning
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun onSearchChange(query: String) {
        _searchQuery.value = query
    }

    fun onSortChange(order: SortOrder) {
        _sortOrder.value = order
    }

    fun autoSyncIfAllowed() {
        viewModelScope.launch {
            if (!libraryRepository.isAutoScanSuppressed() && libraryRepository.getAllTracks().isEmpty()) {
                syncLibrary()
            }
        }
    }

    fun syncLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            try {
                libraryRepository.clearAutoScanSuppression()
                libraryRepository.syncMediaStore()
                libraryRepository.rescanWatchedFolders()
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val added = libraryRepository.importLocalFiles(uris)
                _importedMessageCount.emit(added.size)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun importFolder(treeUri: Uri) {
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val count = libraryRepository.importLocalFolder(treeUri)
                _importedMessageCount.emit(count)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            libraryRepository.addTrackToPlaylist(playlistId, track)
        }
    }

    fun toggleFavorite(trackId: Long) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(trackId)
        }
    }

    fun deleteTrack(track: Track, deleteFile: Boolean) {
        viewModelScope.launch {
            libraryRepository.deleteTrack(track, deleteFile)
            playbackController.removeTrackByUri(track.uri)
        }
    }
}

private fun requiredAudioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    bottomPadding: Dp,
    onOpenSearch: () -> Unit = {},
    openArtistName: String? = null,
    onOpenArtistConsumed: () -> Unit = {},
    onSearchArtist: (String) -> Unit = {},
    reselectSignal: Int = 0,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentTrackUri by viewModel.currentTrackUri.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val artistProfiles by viewModel.artistProfiles.collectAsStateWithLifecycle()
    val artistAlbumsMap by viewModel.artistAlbums.collectAsStateWithLifecycle()
    val loadingAlbumsArtist by viewModel.loadingAlbumsArtist.collectAsStateWithLifecycle()
    val activeRemoteAlbum by viewModel.activeRemoteAlbum.collectAsStateWithLifecycle()
    val remoteAlbumTracks by viewModel.remoteAlbumTracks.collectAsStateWithLifecycle()
    val isLoadingAlbumTracks by viewModel.isLoadingAlbumTracks.collectAsStateWithLifecycle()
    val albumCoverOverrides by viewModel.albumCoverOverrides.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadEntries by viewModel.downloadEntries.collectAsStateWithLifecycle()
    var showDownloads by remember { mutableStateOf(false) }
    val addedNextToast = stringResource(R.string.added_play_next_toast)
    val addedQueueToast = stringResource(R.string.added_queue_toast)
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPermission = requiredAudioPermission()
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val verified = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        permissionGranted = granted && verified
        if (permissionGranted) {
            permanentlyDenied = false
            viewModel.syncLibrary()
        } else if (activity != null) {
            permanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(activity, audioPermission)
        }
    }

    LaunchedEffect(Unit) {
        val hasPerm = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        permissionGranted = hasPerm
        if (hasPerm) {
            viewModel.autoSyncIfAllowed()
        }
    }

    val importedCountFmt = stringResource(R.string.imported_count)
    LaunchedEffect(Unit) {
        viewModel.importedMessageCount.collect { count ->
            snackbarHostState.showSnackbar(importedCountFmt.format(count))
        }
    }

    val filesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importFiles(uris)
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.importFolder(uri)
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    val tracksListState = rememberLazyListState()
    var showSortMenu by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var activeDetail by remember { mutableStateOf<LibraryDetail?>(null) }

    LaunchedEffect(reselectSignal) {
        if (reselectSignal > 0) {
            viewModel.closeRemoteAlbum()
            activeDetail = null
            searchVisible = false
            viewModel.onSearchChange("")
            selectedTab = 0
            tracksListState.animateScrollToItem(0)
        }
    }
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var editorCoverBytes by remember { mutableStateOf<ByteArray?>(null) }
    var editorCoverRemoteUrl by remember { mutableStateOf<String?>(null) }
    var editorCoverCandidates by remember { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var editorCoverStatusIsError by remember { mutableStateOf(false) }
    var isDownloadingEditorCover by remember { mutableStateOf(false) }
    var isSearchingEditorCover by remember { mutableStateOf(false) }
    var editorCoverStatus by remember { mutableStateOf<String?>(null) }
    var replaceTargetTrack by remember { mutableStateOf<Track?>(null) }
    var replaceResults by remember { mutableStateOf<List<OnlineSearchResult>>(emptyList()) }
    var isSearchingReplace by remember { mutableStateOf(false) }
    var replaceError by remember { mutableStateOf<String?>(null) }
    var replacingResultId by remember { mutableStateOf<String?>(null) }
    val previewPlayingKey by viewModel.previewPlayingKey.collectAsStateWithLifecycle()
    var playlistPickerTrack by remember { mutableStateOf<Track?>(null) }
    var deleteConfirmTrack by remember { mutableStateOf<Track?>(null) }
    var deleteFileAlso by remember { mutableStateOf(false) }
    val editorSavedMsg = stringResource(DesignR.string.editor_saved)
    val editorCoverFoundMsg = stringResource(DesignR.string.editor_cover_found)
    val editorCoverMissingMsg = stringResource(DesignR.string.editor_cover_not_found)
    val editorCoversFoundFmt = stringResource(DesignR.string.editor_covers_found)
    val replaceDoneMsg = stringResource(DesignR.string.replace_done)
    val replaceFailedMsg = stringResource(DesignR.string.replace_failed)

    val replaceLocalPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = replaceTargetTrack
        if (uri != null && target != null) {
            scope.launch {
                val res = viewModel.replaceTrackWithLocalFile(target, uri)
                replaceTargetTrack = null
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

    LaunchedEffect(openArtistName) {
        if (!openArtistName.isNullOrBlank()) {
            val primary = AudioMetadataSanitizer.primaryArtistName(openArtistName).ifBlank { openArtistName }
            val fallbackArt = state.tracks.firstOrNull {
                it.artist.equals(openArtistName, ignoreCase = true) ||
                    it.artist.contains(primary, ignoreCase = true)
            }?.artworkUri
            activeDetail = LibraryDetail.ArtistDetail(primary, fallbackArt)
            viewModel.loadArtistProfile(primary)
            onOpenArtistConsumed()
        }
    }

    val detail = activeDetail
    BackHandler(enabled = detail != null) { activeDetail = null }
    BackHandler(enabled = detail == null && searchVisible) {
        searchVisible = false
        viewModel.onSearchChange("")
    }
    if (detail != null) {
        val isArtistDetail = detail is LibraryDetail.ArtistDetail
        val detailTracks = when (detail) {
            is LibraryDetail.AlbumDetail -> state.tracks.filter { it.albumId == detail.albumId }
                .sortedWith(compareBy({ it.trackNumber }, { it.title.lowercase() }))
            is LibraryDetail.ArtistDetail -> {
                val primary = AudioMetadataSanitizer.primaryArtistName(detail.artistName).ifBlank { detail.artistName }
                state.tracks.filter {
                    it.artist.equals(detail.artistName, ignoreCase = true) ||
                        (primary.length >= 2 && it.artist.contains(primary, ignoreCase = true))
                }
            }
            is LibraryDetail.FolderDetail -> state.tracks.filter { it.folderName == detail.folderName }
        }
        val detailTitle = when (detail) {
            is LibraryDetail.AlbumDetail -> detail.title
            is LibraryDetail.ArtistDetail -> detail.artistName
            is LibraryDetail.FolderDetail -> detail.folderName
        }
        val artistProfile = if (isArtistDetail) artistProfiles[detailTitle] else null
        val remoteAlbums = if (isArtistDetail) artistAlbumsMap[detailTitle].orEmpty() else emptyList()
        val isLoadingRemoteAlbums = isArtistDetail && loadingAlbumsArtist == detailTitle
        LaunchedEffect(detailTitle, isArtistDetail) {
            if (isArtistDetail) {
                viewModel.loadArtistProfile(detailTitle)
                viewModel.loadArtistAlbums(detailTitle)
            }
        }
        val detailSubtitle = when (detail) {
            is LibraryDetail.AlbumDetail -> detail.artist
            is LibraryDetail.ArtistDetail -> {
                val tracksText = stringResource(R.string.tracks_count, detailTracks.size)
                if (artistProfile != null && artistProfile.fanCount > 0) {
                    "$tracksText · ${formatFanCount(artistProfile.fanCount)} ${stringResource(R.string.artist_fans_suffix)}"
                } else {
                    tracksText
                }
            }
            else -> stringResource(R.string.tracks_count, detailTracks.size)
        }
        val detailArtwork = when (detail) {
            is LibraryDetail.AlbumDetail -> detail.artworkUri ?: albumCoverOverrides[viewModel.albumCoverKey(detail.title, detail.artist)]
            is LibraryDetail.ArtistDetail -> artistProfile?.avatarUrl ?: detail.artworkUri
            is LibraryDetail.FolderDetail -> detailTracks.firstNotNullOfOrNull { it.artworkUri }
        }
        LaunchedEffect(detail) {
            if (detail is LibraryDetail.AlbumDetail) {
                viewModel.loadAlbumCover(detail.title, detail.artist, detailArtwork)
            }
        }
        LibraryDetailView(
            title = detailTitle,
            subtitle = detailSubtitle,
            artworkUri = detailArtwork,
            isArtist = isArtistDetail,
            tracks = detailTracks,
            currentTrackUri = currentTrackUri,
            bottomPadding = bottomPadding,
            onBack = { activeDetail = null },
            onTrackClick = { idx -> viewModel.playbackController.playQueue(detailTracks, idx) },
            onPlayAll = { viewModel.playbackController.playQueue(detailTracks, 0) },
            onShuffleAll = {
                if (detailTracks.isNotEmpty()) {
                    viewModel.playbackController.playQueue(detailTracks, 0, startShuffled = true)
                }
            },
            onFindMore = if (isArtistDetail) ({ onSearchArtist(detailTitle) }) else null,
            artistAlbums = remoteAlbums,
            isLoadingAlbums = isLoadingRemoteAlbums,
            onAlbumClick = { album -> viewModel.openRemoteAlbum(album, detailTitle) },
            onTrackMore = { actionTrack = it }
        )
    } else {
        val moreDesc = stringResource(DesignR.string.action_more)
        val tracksCountFmt = stringResource(R.string.tracks_count)
        val albumsCountFmt = stringResource(R.string.albums_count)

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.library_title)) },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 10.dp)
                        ) {
                            if (downloadEntries.isNotEmpty()) {
                                DownloadsIconButton(
                                    entries = downloadEntries,
                                    onClick = { showDownloads = true }
                                )
                            }
                            Box {
                                ExpressiveIconButton(
                                    icon = Icons.Rounded.Add,
                                    contentDescription = stringResource(DesignR.string.action_add),
                                    active = showAddMenu,
                                    tonal = true,
                                    size = 40.dp,
                                    onClick = { showAddMenu = true }
                                )
                                DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                        text = { Text(stringResource(R.string.add_files)) },
                                        onClick = {
                                            showAddMenu = false
                                            filesPicker.launch(arrayOf("audio/*"))
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                                        text = { Text(stringResource(R.string.add_folder)) },
                                        onClick = {
                                            showAddMenu = false
                                            folderPicker.launch(null)
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                        text = { Text(stringResource(R.string.rescan_library)) },
                                        onClick = {
                                            showAddMenu = false
                                            viewModel.syncLibrary()
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                if (state.isScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                AnimatedVisibility(visible = searchVisible) {
                    ExpressiveSearchField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchChange,
                        placeholder = stringResource(R.string.search_hint),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                val chips = listOf(
                    0 to R.string.tab_tracks,
                    1 to R.string.tab_albums,
                    2 to R.string.tab_artists,
                    3 to R.string.tab_folders
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = chips,
                        key = { _, pair -> pair.first }
                    ) { _, (tabIndex, labelRes) ->
                        ExpressiveFilterChip(
                            selected = selectedTab == tabIndex,
                            label = stringResource(labelRes),
                            onClick = { selectedTab = tabIndex },
                            leadingIcon = if (tabIndex == 4) {
                                if (selectedTab == 4) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder
                            } else null
                        )
                    }
                }

                val currentHomeSortLabel = stringResource(
                    when (state.sortOrder) {
                        SortOrder.TITLE -> R.string.sort_title
                        SortOrder.ARTIST -> R.string.sort_artist
                        SortOrder.ALBUM -> R.string.sort_album
                        SortOrder.DATE_ADDED -> R.string.sort_date
                        SortOrder.DURATION -> R.string.sort_duration
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedTab == 0) {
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
                                        text = currentHomeSortLabel,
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
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                listOf(
                                    SortOrder.DATE_ADDED to R.string.sort_date,
                                    SortOrder.TITLE to R.string.sort_title,
                                    SortOrder.ARTIST to R.string.sort_artist,
                                    SortOrder.ALBUM to R.string.sort_album,
                                    SortOrder.DURATION to R.string.sort_duration
                                ).forEach { (order, labelRes) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(labelRes)) },
                                        trailingIcon = if (state.sortOrder == order) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                        } else null,
                                        onClick = {
                                            viewModel.onSortChange(order)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    ExpressiveIconButton(
                        icon = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search_desc),
                        active = searchVisible,
                        tonal = true,
                        size = 38.dp,
                        iconSize = 19.dp,
                        onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) viewModel.onSearchChange("")
                        }
                    )
                }

                val listBottomPadding = innerPadding.calculateBottomPadding() + bottomPadding + 16.dp

                when (selectedTab) {
                    0, 4 -> {
                        val favoritesOnly = selectedTab == 4
                        val visibleTracks = remember(state.tracks, favoritesOnly) {
                            if (favoritesOnly) state.tracks.filter { it.isFavorite } else state.tracks
                        }
                        val recentTracks = remember(state.tracks, state.searchQuery, favoritesOnly) {
                            if (state.searchQuery.isEmpty() && !favoritesOnly && state.tracks.size >= 3) {
                                state.tracks.sortedByDescending { it.dateAddedSec }.take(10)
                            } else {
                                emptyList()
                            }
                        }
                        LazyColumn(
                            state = tracksListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = listBottomPadding)
                        ) {
                            if (!permissionGranted && !favoritesOnly) {
                                item(key = "perm_banner", contentType = "banner") {
                                    PermissionBanner(
                                        permanentlyDenied = permanentlyDenied,
                                        onGrant = {
                                            if (permanentlyDenied) {
                                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = Uri.fromParts("package", context.packageName, null)
                                                }
                                                context.startActivity(intent)
                                            } else {
                                                permissionLauncher.launch(audioPermission)
                                            }
                                        },
                                        onPickFiles = { filesPicker.launch(arrayOf("audio/*")) }
                                    )
                                }
                            }

                            if (visibleTracks.isNotEmpty()) {
                                item(key = "home_hero", contentType = "hero") {
                                    val latestTrack = remember(state.tracks, visibleTracks) {
                                        state.tracks.maxByOrNull { it.dateAddedSec } ?: visibleTracks.first()
                                    }
                                    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
                                    val greetingRes = when (hour) {
                                        in 5..11 -> R.string.greeting_morning
                                        in 12..17 -> R.string.greeting_day
                                        in 18..22 -> R.string.greeting_evening
                                        else -> R.string.greeting_night
                                    }
                                    Card(
                                        shape = RoundedCornerShape(26.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                if (!favoritesOnly && state.searchQuery.isEmpty()) {
                                                    Text(
                                                        text = stringResource(greetingRes),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                }
                                                Text(
                                                    text = stringResource(
                                                        if (favoritesOnly) R.string.favorites_filter
                                                        else R.string.home_hero_title
                                                    ),
                                                    style = MaterialTheme.typography.titleLarge
                                                )
                                                Text(
                                                    text = stringResource(R.string.tracks_count, visibleTracks.size),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.height(12.dp))
                                                ExpressiveConnectedButtonGroup(
                                                    height = 48.dp,
                                                    items = listOf(
                                                        ExpressiveActionButton(
                                                            icon = Icons.Rounded.Shuffle,
                                                            contentDescription = stringResource(DesignR.string.action_shuffle),
                                                            weight = 1f,
                                                            onClick = { viewModel.playbackController.playQueue(visibleTracks, 0, startShuffled = true) }
                                                        ),
                                                        ExpressiveActionButton(
                                                            icon = Icons.Rounded.PlayArrow,
                                                            contentDescription = stringResource(R.string.action_listen),
                                                            label = stringResource(R.string.action_listen),
                                                            weight = 2.1f,
                                                            isPrimary = true,
                                                            onClick = { viewModel.playbackController.playQueue(visibleTracks, 0) }
                                                        )
                                                    )
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            ArtworkImage(
                                                artworkUri = latestTrack.artworkUri,
                                                contentDescription = null,
                                                shape = RoundedCornerShape(22.dp),
                                                modifier = Modifier.size(84.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (!favoritesOnly && state.searchQuery.isEmpty() && state.artists.size >= 2) {
                                val topArtists = state.artists.take(10)
                                item(key = "home_artists_header", contentType = "header") {
                                    Text(
                                        text = stringResource(R.string.tab_artists),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp)
                                    )
                                }
                                item(key = "home_artists_row", contentType = "carousel") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = topArtists,
                                            key = { _, a -> "home_art_${a.name}" },
                                            contentType = { _, _ -> "artist_chip" }
                                        ) { _, artist ->
                                            val primary = remember(artist.name) {
                                                AudioMetadataSanitizer.primaryArtistName(artist.name).ifBlank { artist.name }
                                            }
                                            LaunchedEffect(primary) {
                                                viewModel.loadArtistProfile(primary)
                                            }
                                            val avatar = artistProfiles[primary]?.avatarUrl ?: artist.artworkUri
                                            Column(
                                                modifier = Modifier
                                                    .width(74.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        activeDetail = LibraryDetail.ArtistDetail(primary, avatar)
                                                    }
                                                    .padding(4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                ArtworkImage(
                                                    artworkUri = avatar,
                                                    contentDescription = primary,
                                                    shape = CircleShape,
                                                    placeholderIcon = Icons.Rounded.Person,
                                                    modifier = Modifier.size(60.dp)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = primary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }

                            if (recentTracks.isNotEmpty()) {
                                item(key = "recent_header", contentType = "header") {
                                    Text(
                                        text = stringResource(R.string.recent_section),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp)
                                    )
                                }
                                item(key = "recent_carousel", contentType = "carousel") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = recentTracks,
                                            key = { _, t -> "recent_${t.uri}" },
                                            contentType = { _, _ -> "recent_card" }
                                        ) { idx, recent ->
                                            Column(
                                                modifier = Modifier
                                                    .width(120.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .clickable {
                                                        viewModel.playbackController.playQueue(recentTracks, idx)
                                                    }
                                                    .padding(4.dp)
                                            ) {
                                                ArtworkImage(
                                                    artworkUri = recent.artworkUri,
                                                    contentDescription = recent.title,
                                                    shape = RoundedCornerShape(18.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = recent.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = recent.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }

                            if (visibleTracks.isEmpty()) {
                                item(key = "empty_tracks", contentType = "empty") {
                                    if (state.searchQuery.isEmpty() && !favoritesOnly) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            EmptyStateBlock(
                                                icon = Icons.Rounded.LibraryMusic,
                                                title = stringResource(R.string.empty_tracks_title),
                                                subtitle = stringResource(R.string.empty_tracks_body),
                                                actionLabel = stringResource(R.string.find_and_download),
                                                onAction = onOpenSearch
                                            )
                                            OutlinedButton(onClick = { filesPicker.launch(arrayOf("audio/*")) }) {
                                                Text(stringResource(R.string.add_files))
                                            }
                                        }
                                    } else {
                                        EmptyStateBlock(
                                            icon = if (favoritesOnly) Icons.Rounded.FavoriteBorder else Icons.Rounded.LibraryMusic,
                                            title = stringResource(R.string.empty_search)
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = visibleTracks,
                                    key = { _, track -> track.uri },
                                    contentType = { _, _ -> "track" }
                                ) { idx, track ->
                                    TrackListItem(
                                        track = track,
                                        isCurrent = track.uri == currentTrackUri,
                                        isPlaying = isPlaying,
                                        onClick = { viewModel.playbackController.playQueue(visibleTracks, idx) },
                                        onMoreClick = { actionTrack = track },
                                        moreContentDescription = moreDesc
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        if (state.albums.isEmpty()) {
                            EmptyStateBlock(
                                icon = Icons.Rounded.Album,
                                title = stringResource(R.string.empty_albums)
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 156.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 10.dp,
                                    bottom = listBottomPadding
                                ),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = state.albums,
                                    key = { "${it.id}_${it.title}" },
                                    contentType = { "album" }
                                ) { album ->
                                    val coverKey = viewModel.albumCoverKey(album.title, album.artist)
                                    val resolvedCover = album.artworkUri ?: albumCoverOverrides[coverKey]
                                    LaunchedEffect(coverKey, album.artworkUri) {
                                        viewModel.loadAlbumCover(album.title, album.artist, album.artworkUri)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                activeDetail = LibraryDetail.AlbumDetail(
                                                    albumId = album.id,
                                                    title = album.title,
                                                    artist = album.artist,
                                                    artworkUri = resolvedCover
                                                )
                                            }
                                            .padding(4.dp)
                                    ) {
                                        ArtworkImage(
                                            artworkUri = resolvedCover,
                                            contentDescription = album.title,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                            placeholderIcon = Icons.Rounded.Album
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = album.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = album.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        if (state.artists.isEmpty()) {
                            EmptyStateBlock(
                                icon = Icons.Rounded.Person,
                                title = stringResource(R.string.empty_artists)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 6.dp, bottom = listBottomPadding)
                            ) {
                                itemsIndexed(
                                    items = state.artists,
                                    key = { _, artist -> artist.name },
                                    contentType = { _, _ -> "artist" }
                                ) { _, artist ->
                                    val primary = remember(artist.name) {
                                        AudioMetadataSanitizer.primaryArtistName(artist.name).ifBlank { artist.name }
                                    }
                                    LaunchedEffect(primary) {
                                        viewModel.loadArtistProfile(primary)
                                    }
                                    val avatar = artistProfiles[primary]?.avatarUrl ?: artist.artworkUri
                                    ListItem(
                                        leadingContent = {
                                            ArtworkImage(
                                                artworkUri = avatar,
                                                contentDescription = null,
                                                modifier = Modifier.size(48.dp),
                                                shape = CircleShape,
                                                placeholderIcon = Icons.Rounded.Person
                                            )
                                        },
                                        headlineContent = {
                                            Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        },
                                        supportingContent = {
                                            Text("${albumsCountFmt.format(artist.albumCount)} · ${tracksCountFmt.format(artist.trackCount)}")
                                        },
                                        modifier = Modifier.clickable {
                                            activeDetail = LibraryDetail.ArtistDetail(primary, avatar)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    3 -> {
                        if (state.folders.isEmpty()) {
                            EmptyStateBlock(
                                icon = Icons.Rounded.Folder,
                                title = stringResource(R.string.empty_folders)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 6.dp, bottom = listBottomPadding)
                            ) {
                                itemsIndexed(
                                    items = state.folders,
                                    key = { _, folder -> "${folder.name}_${folder.path}" },
                                    contentType = { _, _ -> "folder" }
                                ) { _, folder ->
                                    ListItem(
                                        leadingContent = {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        headlineContent = {
                                            Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        },
                                        supportingContent = {
                                            Text(tracksCountFmt.format(folder.trackCount))
                                        },
                                        modifier = Modifier.clickable {
                                            activeDetail = LibraryDetail.FolderDetail(folder.name)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionTrack?.let { track ->
        ModalBottomSheet(onDismissRequest = { actionTrack = null }) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.QueuePlayNext, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.action_play_next)) },
                    modifier = Modifier.clickable {
                        viewModel.playbackController.playNext(track)
                        actionTrack = null
                        scope.launch { snackbarHostState.showSnackbar(addedNextToast) }
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.action_add_queue)) },
                    modifier = Modifier.clickable {
                        viewModel.playbackController.addToQueue(track)
                        actionTrack = null
                        scope.launch { snackbarHostState.showSnackbar(addedQueueToast) }
                    }
                )
                ListItem(
                    leadingContent = {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (track.isFavorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    headlineContent = {
                        Text(
                            stringResource(
                                if (track.isFavorite) R.string.action_remove_favorite
                                else R.string.action_add_favorite
                            )
                        )
                    },
                    modifier = Modifier.clickable {
                        viewModel.toggleFavorite(track.id)
                        actionTrack = null
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.action_add_playlist)) },
                    modifier = Modifier.clickable {
                        playlistPickerTrack = track
                        actionTrack = null
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.action_edit_track)) },
                    modifier = Modifier.clickable {
                        editorCoverBytes = null
                        editorCoverRemoteUrl = null
                        editorCoverCandidates = emptyList()
                        editorCoverStatus = null
                        editorCoverStatusIsError = false
                        editingTrack = track
                        actionTrack = null
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                    headlineContent = { Text(stringResource(DesignR.string.replace_title)) },
                    modifier = Modifier.clickable {
                        replaceResults = emptyList()
                        replaceError = null
                        replaceTargetTrack = track
                        actionTrack = null
                        startReplaceSearch("${track.artist} ${track.title}".trim())
                    }
                )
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
                            text = stringResource(R.string.action_delete_track),
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier.clickable {
                        deleteFileAlso = false
                        deleteConfirmTrack = track
                        actionTrack = null
                    }
                )
            }
        }
    }

    deleteConfirmTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTrack = null },
            title = { Text(stringResource(R.string.action_delete_track)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.delete_track_confirm, target.title))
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
                    viewModel.deleteTrack(target, deleteFileAlso)
                    deleteConfirmTrack = null
                }) {
                    Text(
                        text = stringResource(DesignR.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTrack = null }) {
                    Text(stringResource(DesignR.string.action_cancel))
                }
            }
        )
    }

    playlistPickerTrack?.let { track ->
        ModalBottomSheet(onDismissRequest = { playlistPickerTrack = null }) {
            Text(
                text = stringResource(R.string.action_add_playlist),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (state.playlists.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_playlists),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                Column(modifier = Modifier.padding(bottom = 24.dp)) {
                    for (pl in state.playlists) {
                        ListItem(
                            headlineContent = { Text(pl.name) },
                            supportingContent = { Text(stringResource(R.string.tracks_count, pl.trackCount)) },
                            modifier = Modifier.clickable {
                                viewModel.addTrackToPlaylist(pl.id, track)
                                playlistPickerTrack = null
                            }
                        )
                    }
                }
            }
        }
    }

    editingTrack?.let { target ->
        TrackEditorSheet(
            track = target,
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
                editingTrack = null
                replaceResults = emptyList()
                replaceError = null
                replaceTargetTrack = target
                startReplaceSearch("${target.artist} ${target.title}".trim())
            },
            onSave = { newTitle, newArtist, newAlbum ->
                scope.launch {
                    val ok = viewModel.saveTrackEdits(
                        target,
                        newTitle,
                        newArtist,
                        newAlbum,
                        editorCoverBytes,
                        editorCoverRemoteUrl
                    )
                    editingTrack = null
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
                editingTrack = null
                editorCoverBytes = null
                editorCoverRemoteUrl = null
                editorCoverCandidates = emptyList()
                editorCoverStatus = null
                editorCoverStatusIsError = false
            }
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
                    val res = viewModel.replaceTrackAudio(target, item)
                    replacingResultId = null
                    if (res.isSuccess) {
                        replaceTargetTrack = null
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
                replaceTargetTrack = null
            }
        )
    }

    activeRemoteAlbum?.let { album ->
        RemoteAlbumDetailSheet(
            album = album,
            tracks = remoteAlbumTracks,
            localTracks = state.tracks,
            downloads = downloads,
            isLoading = isLoadingAlbumTracks,
            matchTrack = viewModel::findLocalTrackForRemote,
            keyOf = viewModel::albumTrackKey,
            onPlayLocal = { localTrack, allMatched ->
                val idx = allMatched.indexOfFirst { it.id == localTrack.id }.coerceAtLeast(0)
                viewModel.playbackController.playQueue(allMatched, idx)
            },
            onDownloadTrack = viewModel::downloadAlbumTrack,
            onDownloadMissing = { viewModel.downloadMissingAlbumTracks(remoteAlbumTracks, state.tracks) },
            onCancelDownloads = viewModel::cancelDownloads,
            onDismiss = viewModel::closeRemoteAlbum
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
private fun PermissionBanner(
    permanentlyDenied: Boolean,
    onGrant: () -> Unit,
    onPickFiles: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onGrant) {
                    Text(
                        stringResource(
                            if (permanentlyDenied) R.string.open_settings
                            else R.string.permission_grant
                        )
                    )
                }
                OutlinedButton(onClick = onPickFiles) {
                    Text(stringResource(R.string.permission_pick))
                }
            }
        }
    }
}

private fun formatFanCount(fans: Int): String = when {
    fans >= 1_000_000 -> String.format("%.1fM", fans / 1_000_000f)
    fans >= 1_000 -> String.format("%.1fK", fans / 1_000f)
    else -> fans.toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryDetailView(
    title: String,
    subtitle: String,
    artworkUri: String?,
    tracks: List<Track>,
    currentTrackUri: String?,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onTrackMore: (Track) -> Unit,
    isArtist: Boolean = false,
    onFindMore: (() -> Unit)? = null,
    artistAlbums: List<ArtistAlbum> = emptyList(),
    isLoadingAlbums: Boolean = false,
    onAlbumClick: (ArtistAlbum) -> Unit = {}
) {
    val moreDesc = stringResource(DesignR.string.action_more)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    ExpressiveIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(DesignR.string.action_back),
                        tonal = true,
                        size = 40.dp,
                        onClick = onBack,
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = innerPadding.calculateBottomPadding() + bottomPadding + 16.dp
            )
        ) {
            item(key = "detail_header", contentType = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ArtworkImage(
                        artworkUri = artworkUri,
                        contentDescription = title,
                        shape = if (isArtist) CircleShape else RoundedCornerShape(22.dp),
                        placeholderIcon = if (isArtist) Icons.Rounded.Person else Icons.Rounded.LibraryMusic,
                        modifier = Modifier.size(if (isArtist) 136.dp else 180.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(text = title, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    val detailActions = buildList {
                        if (onFindMore != null) {
                            add(
                                ExpressiveActionButton(
                                    icon = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.artist_find_tracks),
                                    weight = 1f,
                                    onClick = onFindMore
                                )
                            )
                        }
                        add(
                            ExpressiveActionButton(
                                icon = Icons.Rounded.Shuffle,
                                contentDescription = stringResource(DesignR.string.action_shuffle),
                                weight = 1f,
                                enabled = tracks.isNotEmpty(),
                                onClick = onShuffleAll
                            )
                        )
                        add(
                            ExpressiveActionButton(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(DesignR.string.action_play),
                                weight = 2.2f,
                                isPrimary = true,
                                enabled = tracks.isNotEmpty(),
                                onClick = onPlayAll
                            )
                        )
                    }
                    ExpressiveConnectedButtonGroup(
                        items = detailActions,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (isArtist && (isLoadingAlbums || artistAlbums.isNotEmpty())) {
                item(key = "artist_albums_header", contentType = "header") {
                    Text(
                        text = stringResource(R.string.artist_albums_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp)
                    )
                }
                if (isLoadingAlbums && artistAlbums.isEmpty()) {
                    item(key = "artist_albums_loading", contentType = "loading") {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    item(key = "artist_albums_row", contentType = "carousel") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = artistAlbums,
                                key = { _, a -> "${a.source}_${a.id}" },
                                contentType = { _, _ -> "remote_album" }
                            ) { _, album ->
                                Column(
                                    modifier = Modifier
                                        .width(138.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { onAlbumClick(album) }
                                        .padding(4.dp)
                                ) {
                                    ArtworkImage(
                                        artworkUri = album.coverUrl,
                                        contentDescription = album.title,
                                        shape = RoundedCornerShape(18.dp),
                                        placeholderIcon = Icons.Rounded.Album,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val year = album.releaseDate.take(4)
                                    val typeLabel = if (album.recordType.equals("single", ignoreCase = true)) {
                                        stringResource(R.string.release_type_single)
                                    } else {
                                        stringResource(R.string.release_type_album)
                                    }
                                    Text(
                                        text = if (year.isNotEmpty()) "$year · $typeLabel" else typeLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                if (tracks.isNotEmpty()) {
                    item(key = "artist_local_header", contentType = "header") {
                        Text(
                            text = stringResource(R.string.artist_in_library),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp)
                        )
                    }
                }
            }

            itemsIndexed(
                items = tracks,
                key = { _, track -> track.uri },
                contentType = { _, _ -> "track" }
            ) { idx, track ->
                TrackListItem(
                    track = track,
                    isCurrent = track.uri == currentTrackUri,
                    onClick = { onTrackClick(idx) },
                    onMoreClick = { onTrackMore(track) },
                    moreContentDescription = moreDesc
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemoteAlbumDetailSheet(
    album: ArtistAlbum,
    tracks: List<RemoteAlbumTrack>,
    localTracks: List<Track>,
    downloads: Map<String, TrackDownloadState>,
    isLoading: Boolean,
    matchTrack: (RemoteAlbumTrack, List<Track>) -> Track?,
    keyOf: (String, String) -> String,
    onPlayLocal: (Track, List<Track>) -> Unit,
    onDownloadTrack: (RemoteAlbumTrack) -> Unit,
    onDownloadMissing: () -> Unit,
    onCancelDownloads: () -> Unit,
    onDismiss: () -> Unit
) {
    val matchedPairs = remember(tracks, localTracks) {
        tracks.map { it to matchTrack(it, localTracks) }
    }
    val matchedLocalList = remember(matchedPairs) { matchedPairs.mapNotNull { it.second } }
    val missingCount = matchedPairs.count { it.second == null }
    val activeDownloads = tracks.count { t ->
        val st = downloads[keyOf(t.artist, t.title)]
        st is TrackDownloadState.Queued || st is TrackDownloadState.Searching || st is TrackDownloadState.Downloading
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    artworkUri = album.coverUrl,
                    contentDescription = album.title,
                    shape = RoundedCornerShape(16.dp),
                    placeholderIcon = Icons.Rounded.Album,
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val year = album.releaseDate.take(4)
                    Text(
                        text = buildString {
                            if (year.isNotEmpty()) append(year)
                            if (tracks.isNotEmpty()) {
                                if (isNotEmpty()) append(" · ")
                                append(stringResource(R.string.tracks_count, tracks.size))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (tracks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.album_match_summary, matchedLocalList.size, tracks.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (!isLoading && tracks.isNotEmpty()) {
                when {
                    activeDownloads > 0 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LinearProgressIndicator(modifier = Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(10.dp))
                            OutlinedButton(onClick = onCancelDownloads) {
                                Text(stringResource(R.string.album_stop_downloads))
                            }
                        }
                    }
                    missingCount > 0 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onDownloadMissing,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.album_download_missing, missingCount), maxLines = 1)
                            }
                            if (matchedLocalList.isNotEmpty()) {
                                FilledTonalButton(onClick = { onPlayLocal(matchedLocalList.first(), matchedLocalList) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.album_all_saved),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            if (matchedLocalList.isNotEmpty()) {
                                Button(onClick = { onPlayLocal(matchedLocalList.first(), matchedLocalList) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (tracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.album_tracks_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(
                        items = matchedPairs,
                        key = { idx, pair -> "${idx}_${pair.first.title}" }
                    ) { idx, (remote, local) ->
                        val dlState = downloads[keyOf(remote.artist, remote.title)] ?: TrackDownloadState.Idle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = local != null) {
                                    if (local != null) onPlayLocal(local, matchedLocalList)
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = (remote.trackNumber.takeIf { it > 0 } ?: (idx + 1)).toString(),
                                style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = remote.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (local != null) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (remote.durationMs > 0L) {
                                    Text(
                                        text = formatDuration(remote.durationMs),
                                        style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            when {
                                local != null -> {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = stringResource(R.string.album_all_saved),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(end = 8.dp).size(22.dp)
                                    )
                                }
                                dlState is TrackDownloadState.Queued || dlState is TrackDownloadState.Searching -> {
                                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    }
                                }
                                dlState is TrackDownloadState.Downloading -> {
                                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(
                                            progress = { dlState.progress },
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                                else -> {
                                    IconButton(
                                        onClick = { onDownloadTrack(remote) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = stringResource(R.string.album_download_track),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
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
