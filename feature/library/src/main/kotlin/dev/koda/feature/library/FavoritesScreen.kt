package dev.koda.feature.library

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.koda.core.designsystem.EmptyStateBlock
import dev.koda.core.designsystem.ExpressiveActionButton
import dev.koda.core.designsystem.ExpressiveConnectedButtonGroup
import dev.koda.core.designsystem.ExpressiveIconButton
import dev.koda.core.designsystem.ExpressiveSearchField
import dev.koda.core.designsystem.KodaPolygonShapes
import dev.koda.core.designsystem.LikedArtworkTile
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.ReplaceTrackSheet
import dev.koda.core.designsystem.StaticPolygonShape
import dev.koda.core.designsystem.TrackEditorSheet
import dev.koda.core.designsystem.TrackListItem
import dev.koda.core.designsystem.formatMetadataLookupError
import dev.koda.core.designsystem.readCompressedCoverBytes
import dev.koda.core.model.CoverArtCandidate
import dev.koda.core.model.MetadataLookupResult
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.SortOrder
import dev.koda.core.model.Track
import dev.koda.core.model.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentTrackUri by viewModel.currentTrackUri.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortOrder by rememberSaveable { mutableStateOf(SortOrder.DATE_ADDED) }
    var showSortMenu by remember { mutableStateOf(false) }
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<Track?>(null) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var editorCoverBytes by remember { mutableStateOf<ByteArray?>(null) }
    var editorCoverRemoteUrl by remember { mutableStateOf<String?>(null) }
    var editorCoverCandidates by remember { mutableStateOf<List<CoverArtCandidate>>(emptyList()) }
    var coverStatusIsError by remember { mutableStateOf(false) }
    var isDownloadingCover by remember { mutableStateOf(false) }
    var isSearchingCover by remember { mutableStateOf(false) }
    var coverStatus by remember { mutableStateOf<String?>(null) }
    var replaceTargetTrack by remember { mutableStateOf<Track?>(null) }
    var replaceResults by remember { mutableStateOf<List<OnlineSearchResult>>(emptyList()) }
    var isSearchingReplace by remember { mutableStateOf(false) }
    var replaceError by remember { mutableStateOf<String?>(null) }
    var replacingResultId by remember { mutableStateOf<String?>(null) }
    val previewPlayingKey by viewModel.previewPlayingKey.collectAsStateWithLifecycle()
    var deleteConfirmTrack by remember { mutableStateOf<Track?>(null) }
    var deleteFileAlso by remember { mutableStateOf(false) }

    val addedNextToast = stringResource(R.string.added_play_next_toast)
    val addedQueueToast = stringResource(R.string.added_queue_toast)
    val queuedAllFmt = stringResource(R.string.queued_all_toast)
    val editorSavedMsg = stringResource(DesignR.string.editor_saved)
    val editorCoverFoundMsg = stringResource(DesignR.string.editor_cover_found)
    val editorCoverMissingMsg = stringResource(DesignR.string.editor_cover_not_found)
    val editorCoversFoundFmt = stringResource(DesignR.string.editor_covers_found)
    val replaceDoneMsg = stringResource(DesignR.string.replace_done)
    val replaceFailedMsg = stringResource(DesignR.string.replace_failed)
    val moreDesc = stringResource(DesignR.string.action_more)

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

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) { readCompressedCoverBytes(context, uri) }
                if (bytes != null) {
                    editorCoverBytes = bytes
                    editorCoverRemoteUrl = null
                    coverStatusIsError = false
                    coverStatus = editorCoverFoundMsg
                }
            }
        }
    }

    val favorites = remember(state.tracks, searchQuery, sortOrder) {
        val base = state.tracks.filter { it.isFavorite }
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) base else base.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
        when (sortOrder) {
            SortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SortOrder.ARTIST -> filtered.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
            SortOrder.ALBUM -> filtered.sortedWith(compareBy({ it.album.lowercase() }, { it.trackNumber }))
            SortOrder.DATE_ADDED -> filtered.sortedByDescending { it.dateAddedSec }
            SortOrder.DURATION -> filtered.sortedByDescending { it.durationMs }
        }
    }
    val totalDurationMs = remember(favorites) { favorites.sumOf { it.durationMs } }

    BackHandler(enabled = searchVisible) {
        searchVisible = false
        searchQuery = ""
    }
    BackHandler(enabled = !searchVisible && onBack != null) {
        onBack?.invoke()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.favorites_filter)) },
                navigationIcon = {
                    if (onBack != null) {
                        Box(modifier = Modifier.padding(start = 8.dp)) {
                            ExpressiveIconButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(DesignR.string.action_back),
                                tonal = true,
                                size = 40.dp,
                                onClick = onBack
                            )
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
            val currentFavSortLabel = stringResource(
                when (sortOrder) {
                    SortOrder.DATE_ADDED -> R.string.sort_date
                    SortOrder.TITLE -> R.string.sort_title
                    SortOrder.ARTIST -> R.string.sort_artist
                    SortOrder.DURATION -> R.string.sort_duration
                    SortOrder.ALBUM -> R.string.sort_album
                }
            )
            if (favorites.isNotEmpty() || searchQuery.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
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
                                    text = currentFavSortLabel,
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
                                SortOrder.DURATION to R.string.sort_duration
                            ).forEach { (order, labelRes) ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(labelRes)) },
                                    trailingIcon = if (sortOrder == order) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        sortOrder = order
                                        showSortMenu = false
                                    }
                                )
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
                            if (!searchVisible) searchQuery = ""
                        }
                    )
                }
            }
            AnimatedVisibility(visible = searchVisible) {
                ExpressiveSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = stringResource(R.string.search_hint),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (favorites.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding() + bottomPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateBlock(
                        icon = Icons.Rounded.FavoriteBorder,
                        title = stringResource(
                            if (searchQuery.isBlank()) R.string.favorites_empty_title
                            else R.string.empty_search
                        ),
                        subtitle = if (searchQuery.isBlank()) stringResource(R.string.favorites_empty_body) else null
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 16.dp
                    )
                ) {
                    item(key = "fav_hero", contentType = "hero") {
                        val isThisPlaylistActive = currentTrackUri != null && favorites.any { it.uri == currentTrackUri }
                        val isThisPlaylistPlaying = isThisPlaylistActive && isPlaying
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
                                LikedArtworkTile(
                                    modifier = Modifier.size(196.dp),
                                    iconSize = 76.dp,
                                    shape = RoundedCornerShape(22.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.favorites_filter),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        val metaLine = buildString {
                                            append(stringResource(R.string.tracks_count, favorites.size))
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
                                            contentDescription = stringResource(R.string.action_add_queue),
                                            weight = 1f,
                                            onClick = {
                                                viewModel.playbackController.addAllToQueue(favorites)
                                                scope.launch { snackbarHostState.showSnackbar(queuedAllFmt.format(favorites.size)) }
                                            }
                                        ),
                                        ExpressiveActionButton(
                                            icon = Icons.Rounded.Shuffle,
                                            contentDescription = stringResource(DesignR.string.action_shuffle),
                                            weight = 1f,
                                            onClick = { viewModel.playbackController.playQueue(favorites, 0, startShuffled = true) }
                                        ),
                                        ExpressiveActionButton(
                                            icon = if (isThisPlaylistPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(
                                                if (isThisPlaylistPlaying) DesignR.string.action_pause else DesignR.string.action_play
                                            ),
                                            weight = 2.2f,
                                            isPrimary = true,
                                            isActive = isThisPlaylistActive,
                                            onClick = {
                                                if (isThisPlaylistActive) viewModel.playbackController.togglePlayPause()
                                                else viewModel.playbackController.playQueue(favorites, 0)
                                            }
                                        )
                                    )
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        items = favorites,
                        key = { _, track -> track.uri },
                        contentType = { _, _ -> "track" }
                    ) { idx, track ->
                        TrackListItem(
                            track = track,
                            isCurrent = track.uri == currentTrackUri,
                            isPlaying = isPlaying,
                            onClick = { viewModel.playbackController.playQueue(favorites, idx) },
                            onMoreClick = { actionTrack = track },
                            moreContentDescription = moreDesc
                        )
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
                    leadingContent = { Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text(stringResource(R.string.action_remove_favorite)) },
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
                        coverStatus = null
                        coverStatusIsError = false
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
            isSearchingCover = isSearchingCover,
            coverStatusMessage = coverStatus,
            coverCandidates = editorCoverCandidates,
            selectedCoverUrl = editorCoverRemoteUrl,
            coverStatusIsError = coverStatusIsError,
            isDownloadingCoverCandidate = isDownloadingCover,
            onPickCoverFromGallery = { galleryPicker.launch("image/*") },
            onSearchCoverOnline = { editTitle, editArtist ->
                scope.launch {
                    isSearchingCover = true
                    coverStatus = null
                    coverStatusIsError = false
                    editorCoverCandidates = emptyList()
                    when (val res = viewModel.searchCoverCandidates(editTitle, editArtist)) {
                        is MetadataLookupResult.Success -> {
                            val list = res.data
                            if (list.size == 1) {
                                val only = list.first()
                                isDownloadingCover = true
                                when (val dl = viewModel.downloadCoverBytesDetailed(only.coverUrl)) {
                                    is MetadataLookupResult.Success -> {
                                        editorCoverBytes = dl.data
                                        editorCoverRemoteUrl = only.coverUrl
                                        coverStatusIsError = false
                                        coverStatus = editorCoverFoundMsg
                                    }
                                    is MetadataLookupResult.Failure -> {
                                        coverStatusIsError = true
                                        coverStatus = context.formatMetadataLookupError(dl, editorCoverMissingMsg)
                                    }
                                }
                                isDownloadingCover = false
                            } else {
                                editorCoverCandidates = list
                                coverStatusIsError = false
                                coverStatus = editorCoversFoundFmt.format(list.size)
                            }
                        }
                        is MetadataLookupResult.Failure -> {
                            coverStatusIsError = true
                            coverStatus = context.formatMetadataLookupError(res, editorCoverMissingMsg)
                        }
                    }
                    isSearchingCover = false
                }
            },
            onSelectCoverCandidate = { candidate ->
                scope.launch {
                    editorCoverRemoteUrl = candidate.coverUrl
                    isDownloadingCover = true
                    when (val dl = viewModel.downloadCoverBytesDetailed(candidate.coverUrl)) {
                        is MetadataLookupResult.Success -> {
                            editorCoverBytes = dl.data
                            coverStatusIsError = false
                            coverStatus = editorCoverFoundMsg
                        }
                        is MetadataLookupResult.Failure -> {
                            coverStatusIsError = true
                            coverStatus = context.formatMetadataLookupError(dl, editorCoverMissingMsg)
                        }
                    }
                    isDownloadingCover = false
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
                    coverStatus = null
                    coverStatusIsError = false
                    if (ok) snackbarHostState.showSnackbar(editorSavedMsg)
                }
            },
            onDismiss = {
                editingTrack = null
                editorCoverBytes = null
                editorCoverRemoteUrl = null
                editorCoverCandidates = emptyList()
                coverStatus = null
                coverStatusIsError = false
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
}
