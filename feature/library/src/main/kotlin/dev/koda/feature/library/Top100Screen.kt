package dev.koda.feature.library

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.TabularNumStyle
import dev.koda.core.designsystem.Top100ArtworkTile
import dev.koda.core.designsystem.TrackListItem
import dev.koda.core.model.Track
import dev.koda.core.model.formatDuration
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Top100Screen(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentTrackUri by viewModel.currentTrackUri.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<Track?>(null) }

    val addedNextToast = stringResource(R.string.added_play_next_toast)
    val addedQueueToast = stringResource(R.string.added_queue_toast)
    val queuedAllFmt = stringResource(R.string.queued_all_toast)
    val moreDesc = stringResource(DesignR.string.action_more)

    val topTracks = remember(state.tracks, searchQuery) {
        val ranked = state.tracks
            .filter { it.playCount > 0 }
            .sortedWith(compareByDescending<Track> { it.playCount }.thenByDescending { it.lastPlayedAtMs })
            .take(100)
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) ranked else ranked.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }
    val totalDurationMs = remember(topTracks) { topTracks.sumOf { it.durationMs } }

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
                title = { Text(stringResource(R.string.top100_title)) },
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
                },
                actions = {
                    ExpressiveIconButton(
                        icon = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search_desc),
                        active = searchVisible,
                        tonal = true,
                        size = 40.dp,
                        onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        },
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            AnimatedVisibility(visible = searchVisible) {
                ExpressiveSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = stringResource(R.string.search_hint),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (topTracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding() + bottomPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateBlock(
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        title = stringResource(
                            if (searchQuery.isBlank()) R.string.top100_empty_title
                            else R.string.empty_search
                        ),
                        subtitle = if (searchQuery.isBlank()) stringResource(R.string.top100_empty_body) else null
                    )
                }
            } else {
                val isThisPlaylistActive = currentTrackUri != null && topTracks.any { it.uri == currentTrackUri }
                val isThisPlaylistPlaying = isThisPlaylistActive && isPlaying

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 16.dp
                    )
                ) {
                    item(key = "top100_hero", contentType = "hero") {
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
                                Top100ArtworkTile(
                                    modifier = Modifier.size(196.dp),
                                    iconSize = 76.dp,
                                    shape = RoundedCornerShape(22.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.top100_title),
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
                                            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        val metaLine = buildString {
                                            append(stringResource(R.string.tracks_count, topTracks.size))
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
                                                viewModel.playbackController.addAllToQueue(topTracks)
                                                scope.launch { snackbarHostState.showSnackbar(queuedAllFmt.format(topTracks.size)) }
                                            }
                                        ),
                                        ExpressiveActionButton(
                                            icon = Icons.Rounded.Shuffle,
                                            contentDescription = stringResource(DesignR.string.action_shuffle),
                                            weight = 1f,
                                            onClick = { viewModel.playbackController.playQueue(topTracks, 0, startShuffled = true) }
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
                                                else viewModel.playbackController.playQueue(topTracks, 0)
                                            }
                                        )
                                    )
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        items = topTracks,
                        key = { _, track -> track.uri },
                        contentType = { _, _ -> "top_track" }
                    ) { idx, track ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumStyle),
                                color = if (idx < 3) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .width(34.dp)
                                    .padding(start = 10.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                TrackListItem(
                                    track = track,
                                    isCurrent = track.uri == currentTrackUri,
                                    isPlaying = isPlaying,
                                    onClick = { viewModel.playbackController.playQueue(topTracks, idx) },
                                    onMoreClick = { actionTrack = track },
                                    moreContentDescription = moreDesc
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.padding(end = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.plays_short, track.playCount),
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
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
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.action_add_playlist)) },
                    modifier = Modifier.clickable {
                        playlistPickerTrack = track
                        actionTrack = null
                    }
                )
                ListItem(
                    leadingContent = {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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
            }
        }
    }

    playlistPickerTrack?.let { track ->
        ModalBottomSheet(onDismissRequest = { playlistPickerTrack = null }) {
            Text(
                text = stringResource(R.string.action_add_playlist),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                if (state.playlists.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_playlists),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                    )
                } else {
                    state.playlists.forEach { pl ->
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
}
