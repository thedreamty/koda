package dev.koda.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.koda.core.model.DownloadQueueEntry
import dev.koda.core.model.TrackDownloadState

private fun TrackDownloadState.isActive(): Boolean =
    this is TrackDownloadState.Queued ||
        this is TrackDownloadState.Searching ||
        this is TrackDownloadState.Downloading

private fun TrackDownloadState.isError(): Boolean =
    this is TrackDownloadState.Failed || this is TrackDownloadState.NotFound

@Composable
fun DownloadsIconButton(
    entries: List<DownloadQueueEntry>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCount = remember(entries) { entries.count { it.state.isActive() } }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (activeCount > 0) {
                CircularProgressIndicator(
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 2.dp
                )
            }
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = stringResource(R.string.downloads_title),
                modifier = Modifier.size(if (activeCount > 0) 18.dp else 21.dp)
            )
            if (activeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                ) {
                    Text(
                        text = if (activeCount > 99) "99" else activeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsSheet(
    entries: List<DownloadQueueEntry>,
    onCancelSingle: (String) -> Unit,
    onRetrySingle: (String) -> Unit,
    onCancelAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onClearCompleted: () -> Unit,
    onDismiss: () -> Unit,
    onPrioritizeSingle: (String) -> Unit = {}
) {
    var filterMode by remember { mutableIntStateOf(0) }
    val activeCount = remember(entries) { entries.count { it.state.isActive() } }
    val doneCount = remember(entries) { entries.count { it.state is TrackDownloadState.Done } }
    val errorCount = remember(entries) { entries.count { it.state.isError() } }
    val filtered = remember(entries, filterMode) {
        when (filterMode) {
            1 -> entries.filter { it.state.isActive() }
            2 -> entries.filter { it.state is TrackDownloadState.Done }
            3 -> entries.filter { it.state.isError() }
            else -> entries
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.downloads_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }

            if (entries.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.downloads_summary, activeCount, doneCount, errorCount),
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (activeCount > 0) {
                    val total = (activeCount + doneCount + errorCount).coerceAtLeast(1)
                    LinearProgressIndicator(
                        progress = { (doneCount + errorCount).toFloat() / total.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (activeCount > 0 || errorCount > 0 || doneCount > 0) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    if (activeCount > 0) {
                        item(key = "stop_all") {
                            AssistChip(
                                onClick = onCancelAll,
                                label = { Text(stringResource(R.string.downloads_stop_all), maxLines = 1) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                    if (errorCount > 0) {
                        item(key = "retry_failed") {
                            AssistChip(
                                onClick = onRetryFailed,
                                label = { Text(stringResource(R.string.downloads_retry_failed), maxLines = 1) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                    if (doneCount > 0) {
                        item(key = "clear_done") {
                            AssistChip(
                                onClick = onClearCompleted,
                                label = { Text(stringResource(R.string.downloads_clear_done), maxLines = 1) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                }
            }

            if (entries.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = listOf(
                        0 to R.string.downloads_filter_all,
                        1 to R.string.downloads_filter_active,
                        2 to R.string.downloads_filter_done,
                        3 to R.string.downloads_filter_errors
                    )
                    items(tabs, key = { it.first }) { (id, labelRes) ->
                        FilterChip(
                            selected = filterMode == id,
                            onClick = { filterMode = id },
                            label = { Text(stringResource(labelRes), maxLines = 1) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateBlock(
                    icon = Icons.Rounded.Download,
                    title = stringResource(R.string.downloads_empty),
                    subtitle = stringResource(R.string.downloads_empty_sub)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = filtered,
                        key = { it.key },
                        contentType = { "dl_entry" }
                    ) { entry ->
                        DownloadEntryRow(
                            entry = entry,
                            onPrioritize = { onPrioritizeSingle(entry.key) },
                            onCancel = { onCancelSingle(entry.key) },
                            onRetry = { onRetrySingle(entry.key) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadEntryRow(
    entry: DownloadQueueEntry,
    onPrioritize: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    val st = entry.state
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    artworkUri = entry.coverUrl,
                    contentDescription = null,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val statusText = when (st) {
                        is TrackDownloadState.Queued -> stringResource(R.string.downloads_status_queued)
                        is TrackDownloadState.Searching -> stringResource(R.string.downloads_status_searching)
                        is TrackDownloadState.Downloading -> stringResource(
                            R.string.downloads_status_progress,
                            (st.progress * 100).toInt().coerceIn(0, 100)
                        )
                        is TrackDownloadState.Done -> stringResource(R.string.downloads_status_done, st.sourceName)
                        is TrackDownloadState.NotFound -> stringResource(R.string.downloads_status_not_found)
                        is TrackDownloadState.Failed -> st.reason?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.downloads_status_failed)
                        is TrackDownloadState.Idle -> ""
                    }
                    Text(
                        text = if (entry.artist.isNotBlank() && statusText.isNotBlank()) {
                            "${entry.artist} · $statusText"
                        } else entry.artist.ifBlank { statusText },
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                        color = when {
                            st.isError() -> MaterialTheme.colorScheme.error
                            st is TrackDownloadState.Done -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when {
                    st is TrackDownloadState.Done -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp).size(22.dp)
                        )
                    }
                    st.isError() -> {
                        IconButton(onClick = onRetry, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.downloads_retry_one),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onCancel, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.downloads_remove)
                            )
                        }
                    }
                    st is TrackDownloadState.Queued -> {
                        IconButton(onClick = onPrioritize, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = stringResource(R.string.downloads_prioritize),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onCancel, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.downloads_cancel_one)
                            )
                        }
                    }
                    st.isActive() -> {
                        IconButton(onClick = onCancel, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.downloads_cancel_one)
                            )
                        }
                    }
                }
            }
            if (st is TrackDownloadState.Downloading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { st.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (st is TrackDownloadState.Searching) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
