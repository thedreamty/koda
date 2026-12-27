package dev.koda.feature.settings

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.koda.core.designsystem.EqualizerSheet
import dev.koda.core.designsystem.KodaPolygonShapes
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.StaticPolygonShape
import dev.koda.core.model.AppSettings
import dev.koda.core.model.EqualizerState
import dev.koda.core.model.ThemeMode
import dev.koda.core.model.WatchedFolder
import dev.koda.core.playback.AudioEqualizerManager
import dev.koda.core.playback.PlaybackController
import dev.koda.data.library.EqSavedConfig
import dev.koda.data.library.LibraryRepository
import dev.koda.data.library.SettingsRepository
import android.content.Intent
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val libraryRepository: LibraryRepository,
    private val playbackController: PlaybackController,
    val audioEqualizerManager: AudioEqualizerManager
) : ViewModel() {
    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val watchedFolders: StateFlow<List<WatchedFolder>> = libraryRepository.observeWatchedFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val equalizerState: StateFlow<EqualizerState> = audioEqualizerManager.state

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

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    fun setArtworkTint(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setArtworkTint(enabled) }
    }

    fun setHighAudioQuality(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHighAudioQuality(enabled) }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setGaplessPlayback(enabled) }
    }

    fun addFolder(treeUri: Uri) {
        viewModelScope.launch { libraryRepository.importLocalFolder(treeUri) }
    }

    fun removeFolder(treeUri: String) {
        viewModelScope.launch { libraryRepository.removeWatchedFolder(treeUri) }
    }

    fun rescanFolders() {
        viewModelScope.launch {
            libraryRepository.syncMediaStore()
            libraryRepository.rescanWatchedFolders()
        }
    }

    suspend fun removeDuplicates(): Int = libraryRepository.removeDuplicateTracks()

    suspend fun wipeAllData(deleteDownloadedFiles: Boolean) {
        playbackController.stopAndClearQueue()
        libraryRepository.wipeAllData(deleteDownloadedFiles)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    bottomPadding: Dp,
    appVersion: String = "1.0.0",
    repoUrl: String = "https://github.com/thedreamty/koda",
    isCheckingUpdate: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onClearDownloads: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val folders by viewModel.watchedFolders.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.addFolder(uri)
    }

    var showWipeDialog by remember { mutableStateOf(false) }
    var deleteFilesOnWipe by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }

    val removeDesc = stringResource(R.string.remove_folder)
    val dedupRemovedFmt = stringResource(R.string.duplicates_removed)
    val dedupNoneMsg = stringResource(R.string.duplicates_none)
    val wipedMsg = stringResource(R.string.data_wiped_toast)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + bottomPadding + 20.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "grp_appearance") {
                SettingsGroup(title = stringResource(R.string.section_appearance)) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingIconBadge(Icons.Rounded.Palette)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.theme_label),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.themeMode == ThemeMode.SYSTEM,
                                onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                                label = { Text(stringResource(R.string.theme_system)) }
                            )
                            FilterChip(
                                selected = settings.themeMode == ThemeMode.LIGHT,
                                onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                                label = { Text(stringResource(R.string.theme_light)) }
                            )
                            FilterChip(
                                selected = settings.themeMode == ThemeMode.DARK,
                                onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                                label = { Text(stringResource(R.string.theme_dark)) }
                            )
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        GroupDivider()
                        ListItem(
                            leadingContent = { SettingIconBadge(Icons.Rounded.AutoAwesome) },
                            headlineContent = { Text(stringResource(R.string.dynamic_color)) },
                            supportingContent = { Text(stringResource(R.string.dynamic_color_sub)) },
                            trailingContent = {
                                Switch(
                                    checked = settings.dynamicColor,
                                    onCheckedChange = viewModel::setDynamicColor
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }

                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.Palette) },
                        headlineContent = { Text(stringResource(R.string.artwork_tint)) },
                        trailingContent = {
                            Switch(
                                checked = settings.artworkTint,
                                onCheckedChange = viewModel::setArtworkTint
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }

            item(key = "grp_audio") {
                SettingsGroup(title = stringResource(R.string.section_playback)) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingIconBadge(Icons.Rounded.HighQuality)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.audio_quality_label),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.highAudioQuality,
                                onClick = { viewModel.setHighAudioQuality(true) },
                                label = { Text(stringResource(R.string.quality_high)) }
                            )
                            FilterChip(
                                selected = !settings.highAudioQuality,
                                onClick = { viewModel.setHighAudioQuality(false) },
                                label = { Text(stringResource(R.string.quality_standard)) }
                            )
                        }
                    }

                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.GraphicEq) },
                        headlineContent = { Text(stringResource(R.string.gapless_playback)) },
                        trailingContent = {
                            Switch(
                                checked = settings.gaplessPlayback,
                                onCheckedChange = viewModel::setGaplessPlayback
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.Equalizer) },
                        headlineContent = { Text(stringResource(R.string.settings_equalizer)) },
                        supportingContent = {
                            Text(
                                stringResource(
                                    if (eqState.enabled) R.string.settings_eq_on
                                    else R.string.settings_eq_off
                                )
                            )
                        },
                        modifier = Modifier.clickable {
                            viewModel.ensureEqAttached()
                            showEqualizer = true
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }

            item(key = "grp_library") {
                SettingsGroup(title = stringResource(R.string.section_library)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.watched_folders),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row {
                            IconButton(onClick = { viewModel.rescanFolders() }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.rescan_folders))
                            }
                            TextButton(onClick = { folderPicker.launch(null) }) {
                                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.add_folder))
                            }
                        }
                    }

                    if (folders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.no_folders),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        )
                    } else {
                        folders.forEach { folder ->
                            ListItem(
                                leadingContent = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                                headlineContent = { Text(folder.displayName) },
                                trailingContent = {
                                    IconButton(onClick = { viewModel.removeFolder(folder.treeUri) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = removeDesc)
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
            }

            item(key = "grp_data") {
                SettingsGroup(title = stringResource(R.string.section_data)) {
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.CleaningServices) },
                        headlineContent = { Text(stringResource(R.string.remove_duplicates)) },
                        supportingContent = { Text(stringResource(R.string.remove_duplicates_sub)) },
                        modifier = Modifier.clickable {
                            scope.launch {
                                val removed = viewModel.removeDuplicates()
                                snackbarHostState.showSnackbar(
                                    if (removed > 0) dedupRemovedFmt.format(removed) else dedupNoneMsg
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )

                    GroupDivider()
                    ListItem(
                        leadingContent = {
                            SettingIconBadge(
                                icon = Icons.Rounded.DeleteForever,
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        },
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.wipe_all_data),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.wipe_all_data_sub)) },
                        modifier = Modifier.clickable {
                            deleteFilesOnWipe = true
                            showWipeDialog = true
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }

            item(key = "grp_about") {
                SettingsGroup(title = stringResource(R.string.section_about)) {
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.SystemUpdate) },
                        headlineContent = { Text(stringResource(R.string.check_updates)) },
                        supportingContent = { Text(stringResource(R.string.check_updates_sub)) },
                        trailingContent = {
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        },
                        modifier = Modifier.clickable(enabled = !isCheckingUpdate) {
                            onCheckForUpdates()
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.OpenInNew) },
                        headlineContent = { Text(stringResource(R.string.github_repo)) },
                        supportingContent = { Text("github.com/thedreamty/koda") },
                        modifier = Modifier.clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)))
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.Info) },
                        headlineContent = { Text("Koda $appVersion") },
                        supportingContent = { Text(stringResource(R.string.license_note)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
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

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text(stringResource(R.string.wipe_all_data)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.wipe_confirm_body))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteFilesOnWipe = !deleteFilesOnWipe }
                    ) {
                        Checkbox(checked = deleteFilesOnWipe, onCheckedChange = { deleteFilesOnWipe = it })
                        Text(
                            text = stringResource(R.string.wipe_delete_files),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val alsoFiles = deleteFilesOnWipe
                    showWipeDialog = false
                    onClearDownloads()
                    scope.launch {
                        viewModel.wipeAllData(alsoFiles)
                        snackbarHostState.showSnackbar(wipedMsg)
                    }
                }) {
                    Text(
                        text = stringResource(DesignR.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeDialog = false }) {
                    Text(stringResource(DesignR.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

@Composable
private fun SettingIconBadge(
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(
        shape = StaticPolygonShape(KodaPolygonShapes.SquirclePolygon),
        color = containerColor,
        modifier = Modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
