package dev.koda.feature.settings

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.koda.core.designsystem.AppLanguage
import dev.koda.core.designsystem.AppLocaleManager
import dev.koda.core.designsystem.EqualizerSheet
import dev.koda.core.designsystem.ExpressiveActionButton
import dev.koda.core.designsystem.ExpressiveConnectedButtonGroup
import dev.koda.core.designsystem.ExpressiveSegment
import dev.koda.core.designsystem.ExpressiveSegmentedRow
import dev.koda.core.designsystem.KodaPolygonShapes
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.StaticPolygonShape
import dev.koda.core.model.AppSettings
import dev.koda.core.model.CustomTranslationProvider
import dev.koda.core.model.DiscordRpcStatus
import dev.koda.core.model.EqualizerState
import dev.koda.core.model.LyricsTranslationDisplayMode
import dev.koda.core.model.LyricsTranslationEngine
import dev.koda.core.model.ThemeMode
import dev.koda.core.model.WatchedFolder
import dev.koda.core.playback.AudioEqualizerManager
import dev.koda.core.playback.PlaybackController
import dev.koda.data.importer.DiscordRpcManager
import dev.koda.data.importer.DiscordRpcPayloadBuilder
import dev.koda.data.importer.LyricsTranslationLanguages
import dev.koda.data.importer.LyricsTranslator
import dev.koda.data.importer.sanitizeDiscordWebUserAgent
import dev.koda.data.library.BackupSummary
import dev.koda.data.library.DuplicateCleanupResult
import dev.koda.data.library.EqSavedConfig
import dev.koda.data.library.KodaBackupManager
import dev.koda.data.library.LibraryRepository
import dev.koda.data.library.RestoreSummary
import dev.koda.data.library.SettingsRepository
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val libraryRepository: LibraryRepository,
    private val playbackController: PlaybackController,
    private val backupManager: KodaBackupManager,
    private val discordRpcManager: DiscordRpcManager,
    private val lyricsTranslator: LyricsTranslator,
    val audioEqualizerManager: AudioEqualizerManager
) : ViewModel() {
    val hasTranslationApiKey: StateFlow<Boolean> = settingsRepository.serviceAuth
        .map { it.translationApiKey.isNotBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _downloadedMlKitModels = MutableStateFlow<Set<String>>(emptySet())
    val downloadedMlKitModels: StateFlow<Set<String>> = _downloadedMlKitModels.asStateFlow()

    private val _downloadingMlKitLang = MutableStateFlow<String?>(null)
    val downloadingMlKitLang: StateFlow<String?> = _downloadingMlKitLang.asStateFlow()

    fun setLyricsTranslationEngine(engine: LyricsTranslationEngine) {
        viewModelScope.launch { settingsRepository.setLyricsTranslationEngine(engine) }
    }

    fun setLyricsTranslationTargetLang(langCode: String) {
        viewModelScope.launch { settingsRepository.setLyricsTranslationTargetLang(langCode) }
    }

    fun setLyricsTranslationDisplayMode(mode: LyricsTranslationDisplayMode) {
        viewModelScope.launch { settingsRepository.setLyricsTranslationDisplayMode(mode) }
    }

    fun setCustomTranslationProvider(provider: CustomTranslationProvider) {
        viewModelScope.launch { settingsRepository.setCustomTranslationProvider(provider) }
    }

    fun saveTranslationApiKey(apiKey: String) {
        viewModelScope.launch { settingsRepository.saveTranslationApiKey(apiKey) }
    }

    fun refreshMlKitModels() {
        viewModelScope.launch {
            _downloadedMlKitModels.value = lyricsTranslator.getDownloadedMlKitModels()
        }
    }

    suspend fun downloadMlKitModel(langCode: String): Result<Unit> {
        _downloadingMlKitLang.value = langCode
        return try {
            lyricsTranslator.downloadMlKitModel(langCode).also { res ->
                if (res.isSuccess) {
                    _downloadedMlKitModels.value = lyricsTranslator.getDownloadedMlKitModels()
                }
            }
        } finally {
            _downloadingMlKitLang.value = null
        }
    }

    fun deleteMlKitModel(langCode: String) {
        viewModelScope.launch {
            lyricsTranslator.deleteMlKitModel(langCode)
            _downloadedMlKitModels.value = lyricsTranslator.getDownloadedMlKitModels()
        }
    }
    val discordStatus: StateFlow<DiscordRpcStatus> = discordRpcManager.status

    val discordAccount: StateFlow<Pair<Boolean, String>> = settingsRepository.serviceAuth
        .map { (it.discordToken.isNotBlank()) to it.discordUsername }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false to "")

    private val _isVerifyingDiscord = MutableStateFlow(false)
    val isVerifyingDiscord: StateFlow<Boolean> = _isVerifyingDiscord.asStateFlow()

    fun setDiscordRpcEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDiscordRpcEnabled(enabled) }
    }

    fun connectDiscordWebSession(
        token: String,
        superProperties: String,
        userAgent: String,
        cookies: String
    ) {
        val normalized = DiscordRpcPayloadBuilder.normalizeToken(token)
        if (normalized.isBlank()) return
        viewModelScope.launch {
            settingsRepository.saveDiscordAuth(
                token = normalized,
                username = "",
                superProperties = superProperties,
                userAgent = userAgent,
                cookies = cookies
            )
            settingsRepository.setDiscordRpcEnabled(true)
        }
    }

    suspend fun connectDiscordToken(rawToken: String): Result<String> {
        _isVerifyingDiscord.update { true }
        return try {
            val normalized = DiscordRpcPayloadBuilder.normalizeToken(rawToken)
            discordRpcManager.verifyToken(normalized).onSuccess { username ->
                settingsRepository.saveDiscordAuth(normalized, username)
                settingsRepository.setDiscordRpcEnabled(true)
            }
        } finally {
            _isVerifyingDiscord.update { false }
        }
    }

    fun disconnectDiscord() {
        viewModelScope.launch { settingsRepository.clearDiscordAuth() }
    }
    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val watchedFolders: StateFlow<List<WatchedFolder>> = libraryRepository.observeWatchedFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val equalizerState: StateFlow<EqualizerState> = audioEqualizerManager.state

    private val _savedArtworkBytes = MutableStateFlow(0L)
    val savedArtworkBytes: StateFlow<Long> = _savedArtworkBytes.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = settingsRepository.eqConfig.first()
            audioEqualizerManager.applySavedConfig(
                enabled = saved.enabled,
                presetId = saved.presetId,
                bandLevelsMb = saved.bandLevelsMb,
                bassBoostStrength = saved.bassBoostStrength
            )
            refreshSavedArtworkBytes()
            refreshMlKitModels()
        }
    }

    fun refreshSavedArtworkBytes() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { libraryRepository.getSavedArtworkBytes() }
            _savedArtworkBytes.update { bytes }
        }
    }

    fun setSaveArtworkLocally(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSaveArtworkLocally(enabled)
        }
    }

    fun clearSavedArtwork() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { libraryRepository.clearSavedArtworkFiles() }
            _savedArtworkBytes.update { 0L }
        }
    }

    suspend fun exportBackup(uri: Uri): Result<BackupSummary> {
        _isBackupBusy.update { true }
        return try {
            backupManager.exportToUri(uri)
        } finally {
            _isBackupBusy.update { false }
        }
    }

    suspend fun restoreBackup(uri: Uri): Result<RestoreSummary> {
        _isBackupBusy.update { true }
        return try {
            backupManager.restoreFromUri(uri)
        } finally {
            _isBackupBusy.update { false }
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

    fun setWordByWordLyrics(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWordByWordLyrics(enabled) }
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

    suspend fun removeDuplicates(): DuplicateCleanupResult = libraryRepository.removeDuplicateTracks()

    suspend fun wipeAllData(deleteDownloadedFiles: Boolean) {
        playbackController.stopAndClearQueue()
        libraryRepository.wipeAllData(deleteDownloadedFiles)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    bottomPadding: Dp,
    appVersion: String = "1.1.1",
    repoUrl: String = "https://github.com/thedreamty/koda",
    isCheckingUpdate: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onClearDownloads: () -> Unit = {},
    reselectSignal: Int = 0,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val folders by viewModel.watchedFolders.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val savedArtworkBytes by viewModel.savedArtworkBytes.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val discordStatus by viewModel.discordStatus.collectAsStateWithLifecycle()
    val discordAccount by viewModel.discordAccount.collectAsStateWithLifecycle()
    val isVerifyingDiscord by viewModel.isVerifyingDiscord.collectAsStateWithLifecycle()
    val hasTranslationApiKey by viewModel.hasTranslationApiKey.collectAsStateWithLifecycle()
    val downloadedMlKitModels by viewModel.downloadedMlKitModels.collectAsStateWithLifecycle()
    val downloadingMlKitLang by viewModel.downloadingMlKitLang.collectAsStateWithLifecycle()
    val (hasDiscordToken, savedDiscordUsername) = discordAccount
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
    var showDiscordWebLogin by remember { mutableStateOf(false) }
    var showDiscordTokenDialog by remember { mutableStateOf(false) }
    var showTranslationLangDialog by remember { mutableStateOf(false) }
    var showMlKitModelsSheet by remember { mutableStateOf(false) }
    var showTranslationKeyDialog by remember { mutableStateOf(false) }
    var selectedLanguage by remember { mutableStateOf(AppLocaleManager.currentLanguage(context)) }
    var pendingDedupBaseRemoved by remember { mutableIntStateOf(0) }
    var pendingDedupExtraCount by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(reselectSignal) {
        if (reselectSignal > 0) {
            showDiscordWebLogin = false
            listState.animateScrollToItem(0)
        }
    }

    val removeDesc = stringResource(R.string.remove_folder)
    val dedupRemovedFmt = stringResource(R.string.duplicates_removed)
    val dedupNoneMsg = stringResource(R.string.duplicates_none)
    val wipedMsg = stringResource(R.string.data_wiped_toast)
    val artworkClearedMsg = stringResource(R.string.artwork_cleared_toast)
    val backupExportedFmt = stringResource(R.string.backup_exported_toast)
    val backupRestoredFmt = stringResource(R.string.backup_restored_toast)
    val backupFailedFmt = stringResource(R.string.backup_failed_toast)
    val discordConnectedFmt = stringResource(R.string.discord_connected_toast)
    val discordDisconnectedMsg = stringResource(R.string.discord_disconnected_toast)
    val discordAuthFailedMsg = stringResource(R.string.discord_auth_failed_toast)
    val translationAutoLangLabel = stringResource(R.string.translation_lang_auto)
    val translationDownloadFailedFmt = stringResource(R.string.translation_download_failed)

    val deleteDuplicatesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val baseRemoved = pendingDedupBaseRemoved
        val extraRemoved = pendingDedupExtraCount
        pendingDedupBaseRemoved = 0
        pendingDedupExtraCount = 0
        scope.launch {
            if (activityResult.resultCode == Activity.RESULT_OK) {
                val total = baseRemoved + extraRemoved
                viewModel.rescanFolders()
                snackbarHostState.showSnackbar(
                    if (total > 0) dedupRemovedFmt.format(total) else dedupNoneMsg
                )
            } else if (baseRemoved > 0) {
                snackbarHostState.showSnackbar(dedupRemovedFmt.format(baseRemoved))
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                viewModel.exportBackup(uri).fold(
                    onSuccess = { summary ->
                        snackbarHostState.showSnackbar(
                            backupExportedFmt.format(summary.playlistsCount, summary.tracksCount)
                        )
                    },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(backupFailedFmt.format(err.message ?: "error"))
                    }
                )
            }
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                viewModel.restoreBackup(uri).fold(
                    onSuccess = { summary ->
                        snackbarHostState.showSnackbar(
                            backupRestoredFmt.format(summary.restoredPlaylists, summary.updatedTracks)
                        )
                    },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(backupFailedFmt.format(err.message ?: "error"))
                    }
                )
            }
        }
    }

    if (showDiscordWebLogin) {
        DiscordLoginScreen(
            bottomPadding = bottomPadding,
            onSessionCaptured = { session ->
                showDiscordWebLogin = false
                viewModel.connectDiscordWebSession(
                    token = session.token,
                    superProperties = session.superProperties,
                    userAgent = session.userAgent,
                    cookies = session.cookies
                )
            },
            onOpenManualToken = {
                showDiscordWebLogin = false
                showDiscordTokenDialog = true
            },
            onDismiss = { showDiscordWebLogin = false }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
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
                        ExpressiveSegmentedRow(
                            segments = listOf(
                                ExpressiveSegment(
                                    label = stringResource(R.string.theme_system),
                                    icon = Icons.Rounded.BrightnessAuto,
                                    selected = settings.themeMode == ThemeMode.SYSTEM,
                                    onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.theme_light),
                                    icon = Icons.Rounded.LightMode,
                                    selected = settings.themeMode == ThemeMode.LIGHT,
                                    onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.theme_dark),
                                    icon = Icons.Rounded.DarkMode,
                                    selected = settings.themeMode == ThemeMode.DARK,
                                    onClick = { viewModel.setThemeMode(ThemeMode.DARK) }
                                )
                            )
                        )
                    }

                    GroupDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingIconBadge(Icons.Rounded.Language)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.language_label),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveSegmentedRow(
                            segments = listOf(
                                ExpressiveSegment(
                                    label = stringResource(R.string.language_system),
                                    icon = Icons.Rounded.Language,
                                    selected = selectedLanguage == AppLanguage.SYSTEM,
                                    onClick = {
                                        selectedLanguage = AppLanguage.SYSTEM
                                        AppLocaleManager.applyLanguage(context, AppLanguage.SYSTEM)
                                    }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.language_ru),
                                    icon = Icons.Rounded.Translate,
                                    selected = selectedLanguage == AppLanguage.RUSSIAN,
                                    onClick = {
                                        selectedLanguage = AppLanguage.RUSSIAN
                                        AppLocaleManager.applyLanguage(context, AppLanguage.RUSSIAN)
                                    }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.language_en),
                                    icon = Icons.Rounded.Translate,
                                    selected = selectedLanguage == AppLanguage.ENGLISH,
                                    onClick = {
                                        selectedLanguage = AppLanguage.ENGLISH
                                        AppLocaleManager.applyLanguage(context, AppLanguage.ENGLISH)
                                    }
                                )
                            )
                        )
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
                            modifier = Modifier.clickable { viewModel.setDynamicColor(!settings.dynamicColor) },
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
                        modifier = Modifier.clickable { viewModel.setArtworkTint(!settings.artworkTint) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )

                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.Lyrics) },
                        headlineContent = { Text(stringResource(R.string.word_by_word_lyrics)) },
                        trailingContent = {
                            Switch(
                                checked = settings.wordByWordLyrics,
                                onCheckedChange = viewModel::setWordByWordLyrics
                            )
                        },
                        modifier = Modifier.clickable { viewModel.setWordByWordLyrics(!settings.wordByWordLyrics) },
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
                        ExpressiveSegmentedRow(
                            segments = listOf(
                                ExpressiveSegment(
                                    label = stringResource(R.string.quality_high),
                                    icon = Icons.Rounded.HighQuality,
                                    selected = settings.highAudioQuality,
                                    onClick = { viewModel.setHighAudioQuality(true) }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.quality_standard),
                                    icon = Icons.Rounded.MusicNote,
                                    selected = !settings.highAudioQuality,
                                    onClick = { viewModel.setHighAudioQuality(false) }
                                )
                            )
                        )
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
                        modifier = Modifier.clickable { viewModel.setGaplessPlayback(!settings.gaplessPlayback) },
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

            item(key = "grp_translation") {
                SettingsGroup(title = stringResource(R.string.section_lyrics_translation)) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingIconBadge(Icons.Rounded.Translate)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.translation_engine_label),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveSegmentedRow(
                            segments = listOf(
                                ExpressiveSegment(
                                    label = stringResource(R.string.translation_engine_online),
                                    icon = Icons.Rounded.Public,
                                    selected = settings.lyricsTranslationEngine == LyricsTranslationEngine.ONLINE,
                                    onClick = { viewModel.setLyricsTranslationEngine(LyricsTranslationEngine.ONLINE) }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.translation_engine_mlkit),
                                    icon = Icons.Rounded.OfflinePin,
                                    selected = settings.lyricsTranslationEngine == LyricsTranslationEngine.MLKIT,
                                    onClick = { viewModel.setLyricsTranslationEngine(LyricsTranslationEngine.MLKIT) }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.translation_engine_api),
                                    icon = Icons.Rounded.Key,
                                    selected = settings.lyricsTranslationEngine == LyricsTranslationEngine.CUSTOM_API,
                                    onClick = { viewModel.setLyricsTranslationEngine(LyricsTranslationEngine.CUSTOM_API) }
                                )
                            )
                        )
                    }

                    GroupDivider()
                    val currentTargetDisplay = if (settings.lyricsTranslationTargetLang == "auto") {
                        translationAutoLangLabel
                    } else {
                        Locale.forLanguageTag(settings.lyricsTranslationTargetLang)
                            .getDisplayLanguage(Locale.getDefault())
                            .replaceFirstChar { it.uppercase() }
                    }
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.Language) },
                        headlineContent = { Text(stringResource(R.string.translation_target_lang)) },
                        supportingContent = { Text(currentTargetDisplay) },
                        modifier = Modifier.clickable { showTranslationLangDialog = true },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )

                    GroupDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingIconBadge(Icons.Rounded.Subtitles)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.translation_display_mode),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveSegmentedRow(
                            segments = listOf(
                                ExpressiveSegment(
                                    label = stringResource(R.string.translation_mode_bilingual),
                                    selected = settings.lyricsTranslationDisplayMode == LyricsTranslationDisplayMode.BILINGUAL,
                                    onClick = { viewModel.setLyricsTranslationDisplayMode(LyricsTranslationDisplayMode.BILINGUAL) }
                                ),
                                ExpressiveSegment(
                                    label = stringResource(R.string.translation_mode_only),
                                    selected = settings.lyricsTranslationDisplayMode == LyricsTranslationDisplayMode.TRANSLATED_ONLY,
                                    onClick = { viewModel.setLyricsTranslationDisplayMode(LyricsTranslationDisplayMode.TRANSLATED_ONLY) }
                                )
                            )
                        )
                    }

                    if (settings.lyricsTranslationEngine == LyricsTranslationEngine.MLKIT) {
                        GroupDivider()
                        ListItem(
                            leadingContent = { SettingIconBadge(Icons.Rounded.Download) },
                            headlineContent = { Text(stringResource(R.string.translation_mlkit_models)) },
                            supportingContent = {
                                Text(stringResource(R.string.translation_mlkit_count, downloadedMlKitModels.size))
                            },
                            trailingContent = {
                                FilledTonalButton(onClick = {
                                    viewModel.refreshMlKitModels()
                                    showMlKitModelsSheet = true
                                }) {
                                    Text(stringResource(R.string.translation_mlkit_manage))
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }

                    if (settings.lyricsTranslationEngine == LyricsTranslationEngine.CUSTOM_API) {
                        GroupDivider()
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = stringResource(R.string.translation_api_provider),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            ExpressiveSegmentedRow(
                                segments = listOf(
                                    ExpressiveSegment(
                                        label = "DeepL",
                                        selected = settings.customTranslationProvider == CustomTranslationProvider.DEEPL,
                                        onClick = { viewModel.setCustomTranslationProvider(CustomTranslationProvider.DEEPL) }
                                    ),
                                    ExpressiveSegment(
                                        label = "Gemini",
                                        selected = settings.customTranslationProvider == CustomTranslationProvider.GEMINI,
                                        onClick = { viewModel.setCustomTranslationProvider(CustomTranslationProvider.GEMINI) }
                                    ),
                                    ExpressiveSegment(
                                        label = "OpenAI",
                                        selected = settings.customTranslationProvider == CustomTranslationProvider.OPENAI,
                                        onClick = { viewModel.setCustomTranslationProvider(CustomTranslationProvider.OPENAI) }
                                    )
                                )
                            )
                        }
                        GroupDivider()
                        ListItem(
                            leadingContent = { SettingIconBadge(Icons.Rounded.Key) },
                            headlineContent = { Text(stringResource(R.string.translation_api_key)) },
                            supportingContent = {
                                Text(
                                    stringResource(
                                        if (hasTranslationApiKey) R.string.translation_api_key_saved
                                        else R.string.translation_api_key_missing
                                    )
                                )
                            },
                            modifier = Modifier.clickable { showTranslationKeyDialog = true },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
            }

            item(key = "grp_discord") {
                SettingsGroup(title = stringResource(R.string.section_discord)) {
                    val discordStatusText = when (val st = discordStatus) {
                        is DiscordRpcStatus.Connected -> stringResource(R.string.discord_status_connected, st.username)
                        DiscordRpcStatus.Connecting -> stringResource(R.string.discord_status_connecting)
                        is DiscordRpcStatus.Error -> stringResource(R.string.discord_status_error, st.message)
                        DiscordRpcStatus.NotLoggedIn -> stringResource(R.string.discord_status_disconnected)
                        DiscordRpcStatus.Disabled -> if (hasDiscordToken && savedDiscordUsername.isNotBlank()) {
                            savedDiscordUsername
                        } else {
                            stringResource(R.string.discord_status_disconnected)
                        }
                    }
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.HeadsetMic) },
                        headlineContent = { Text(stringResource(R.string.discord_rpc_title)) },
                        supportingContent = { Text(discordStatusText) },
                        trailingContent = {
                            if (isVerifyingDiscord) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Switch(
                                    checked = settings.discordRpcEnabled && hasDiscordToken,
                                    onCheckedChange = { checked ->
                                        if (checked && !hasDiscordToken) {
                                            showDiscordWebLogin = true
                                        } else {
                                            viewModel.setDiscordRpcEnabled(checked)
                                        }
                                    }
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!hasDiscordToken) {
                            FilledTonalButton(
                                enabled = !isVerifyingDiscord,
                                onClick = { showDiscordWebLogin = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.discord_login_button))
                            }
                            TextButton(
                                enabled = !isVerifyingDiscord,
                                onClick = { showDiscordTokenDialog = true }
                            ) {
                                Text(stringResource(R.string.discord_paste_token))
                            }
                        } else {
                            if (discordStatus is DiscordRpcStatus.Error) {
                                FilledTonalButton(
                                    enabled = !isVerifyingDiscord,
                                    onClick = { showDiscordWebLogin = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.discord_login_button))
                                }
                            }
                            OutlinedButton(
                                enabled = !isVerifyingDiscord,
                                onClick = {
                                    CookieManager.getInstance().removeAllCookies(null)
                                    WebStorage.getInstance().deleteAllData()
                                    viewModel.disconnectDiscord()
                                    scope.launch { snackbarHostState.showSnackbar(discordDisconnectedMsg) }
                                }
                            ) {
                                Text(stringResource(R.string.discord_disconnect))
                            }
                        }
                    }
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
                val formattedSize = remember(savedArtworkBytes) { formatStorageSize(savedArtworkBytes) }
                SettingsGroup(title = stringResource(R.string.section_data)) {
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.Image) },
                        headlineContent = { Text(stringResource(R.string.save_artwork_locally)) },
                        supportingContent = {
                            Text(
                                if (settings.saveArtworkLocally) {
                                    stringResource(R.string.artwork_storage_local, formattedSize)
                                } else {
                                    stringResource(R.string.artwork_storage_cache)
                                }
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (savedArtworkBytes > 0L) {
                                    TextButton(onClick = {
                                        viewModel.clearSavedArtwork()
                                        scope.launch { snackbarHostState.showSnackbar(artworkClearedMsg) }
                                    }) {
                                        Text(stringResource(R.string.artwork_clear_saved))
                                    }
                                }
                                Switch(
                                    checked = settings.saveArtworkLocally,
                                    onCheckedChange = viewModel::setSaveArtworkLocally
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )

                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.Backup) },
                        headlineContent = { Text(stringResource(R.string.backup_title)) },
                        trailingContent = {
                            if (isBackupBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                    ExpressiveConnectedButtonGroup(
                        height = 46.dp,
                        outerCorner = 23.dp,
                        innerCorner = 6.dp,
                        pressedInnerCorner = 14.dp,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        items = listOf(
                            ExpressiveActionButton(
                                icon = Icons.Rounded.Backup,
                                contentDescription = stringResource(R.string.backup_export),
                                label = stringResource(R.string.backup_export),
                                isPrimary = true,
                                enabled = !isBackupBusy,
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                                    backupExportLauncher.launch("koda-backup-$stamp.json")
                                }
                            ),
                            ExpressiveActionButton(
                                icon = Icons.Rounded.FileDownload,
                                contentDescription = stringResource(R.string.backup_import),
                                label = stringResource(R.string.backup_import),
                                enabled = !isBackupBusy,
                                onClick = {
                                    backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                        )
                    )

                    GroupDivider()
                    ListItem(
                        leadingContent = { SettingIconBadge(Icons.Rounded.CleaningServices) },
                        headlineContent = { Text(stringResource(R.string.remove_duplicates)) },
                        supportingContent = { Text(stringResource(R.string.remove_duplicates_sub)) },
                        modifier = Modifier.clickable {
                            scope.launch {
                                val result = viewModel.removeDuplicates()
                                if (result.pendingDeleteUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    val launched = runCatching {
                                        pendingDedupBaseRemoved = result.removedCount
                                        pendingDedupExtraCount = result.pendingNewDeleteCount
                                        val pendingIntent = MediaStore.createDeleteRequest(
                                            context.contentResolver,
                                            result.pendingDeleteUris
                                        )
                                        deleteDuplicatesLauncher.launch(
                                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                        )
                                    }.isSuccess
                                    if (!launched) {
                                        pendingDedupBaseRemoved = 0
                                        pendingDedupExtraCount = 0
                                        snackbarHostState.showSnackbar(
                                            if (result.removedCount > 0) dedupRemovedFmt.format(result.removedCount) else dedupNoneMsg
                                        )
                                    }
                                } else {
                                    snackbarHostState.showSnackbar(
                                        if (result.removedCount > 0) dedupRemovedFmt.format(result.removedCount) else dedupNoneMsg
                                    )
                                }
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

    if (showTranslationLangDialog) {
        AlertDialog(
            onDismissRequest = { showTranslationLangDialog = false },
            title = { Text(stringResource(R.string.translation_target_lang)) },
            text = {
                Column {
                    LyricsTranslationLanguages.selectableTargets.forEach { code ->
                        val label = if (code == "auto") {
                            translationAutoLangLabel
                        } else {
                            Locale.forLanguageTag(code)
                                .getDisplayLanguage(Locale.getDefault())
                                .replaceFirstChar { it.uppercase() }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setLyricsTranslationTargetLang(code)
                                    showTranslationLangDialog = false
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            RadioButton(
                                selected = settings.lyricsTranslationTargetLang == code,
                                onClick = {
                                    viewModel.setLyricsTranslationTargetLang(code)
                                    showTranslationLangDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTranslationLangDialog = false }) {
                    Text(stringResource(DesignR.string.action_close))
                }
            }
        )
    }

    if (showMlKitModelsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMlKitModelsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Text(
                text = stringResource(R.string.translation_mlkit_models),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(
                    count = LyricsTranslationLanguages.mlKitDownloadable.size,
                    key = { LyricsTranslationLanguages.mlKitDownloadable[it] }
                ) { idx ->
                    val code = LyricsTranslationLanguages.mlKitDownloadable[idx]
                    val displayName = Locale.forLanguageTag(code)
                        .getDisplayLanguage(Locale.getDefault())
                        .replaceFirstChar { it.uppercase() }
                    val isDownloaded = code in downloadedMlKitModels
                    val isDownloading = downloadingMlKitLang == code
                    ListItem(
                        headlineContent = { Text("$displayName (${code.uppercase()})") },
                        leadingContent = {
                            if (isDownloaded) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        trailingContent = {
                            when {
                                isDownloading -> CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )
                                isDownloaded -> IconButton(
                                    onClick = { viewModel.deleteMlKitModel(code) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(DesignR.string.action_delete)
                                    )
                                }
                                else -> IconButton(
                                    enabled = downloadingMlKitLang == null,
                                    onClick = {
                                        scope.launch {
                                            viewModel.downloadMlKitModel(code).onFailure { err ->
                                                snackbarHostState.showSnackbar(
                                                    translationDownloadFailedFmt.format(err.message ?: "error")
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = stringResource(R.string.translation_mlkit_manage)
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showTranslationKeyDialog) {
        var keyInput by remember { mutableStateOf("") }
        var showKey by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showTranslationKeyDialog = false },
            title = { Text(stringResource(R.string.translation_api_key)) },
            text = {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.translation_api_key_hint)) },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                if (hasTranslationApiKey) {
                    TextButton(onClick = {
                        viewModel.saveTranslationApiKey("")
                        showTranslationKeyDialog = false
                    }) {
                        Text(stringResource(DesignR.string.action_delete))
                    }
                } else {
                    TextButton(onClick = { showTranslationKeyDialog = false }) {
                        Text(stringResource(DesignR.string.action_cancel))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = keyInput.isNotBlank(),
                    onClick = {
                        viewModel.saveTranslationApiKey(keyInput)
                        showTranslationKeyDialog = false
                    }
                ) {
                    Text(stringResource(DesignR.string.action_save))
                }
            }
        )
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

    if (showDiscordTokenDialog) {
        DiscordTokenDialog(
            isBusy = isVerifyingDiscord,
            onConfirm = { token ->
                scope.launch {
                    viewModel.connectDiscordToken(token).fold(
                        onSuccess = { name ->
                            showDiscordTokenDialog = false
                            snackbarHostState.showSnackbar(discordConnectedFmt.format(name))
                        },
                        onFailure = {
                            snackbarHostState.showSnackbar(discordAuthFailedMsg)
                        }
                    )
                }
            },
            onDismiss = { showDiscordTokenDialog = false }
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

private fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024f
    return if (kb < 1024f) {
        String.format(Locale.US, "%.0f KB", kb)
    } else {
        String.format(Locale.US, "%.1f MB", kb / 1024f)
    }
}

private data class DiscordCapturedSession(
    val token: String,
    val superProperties: String,
    val userAgent: String,
    val cookies: String
)

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DiscordLoginScreen(
    bottomPadding: Dp,
    onSessionCaptured: (DiscordCapturedSession) -> Unit,
    onOpenManualToken: () -> Unit,
    onDismiss: () -> Unit
) {
    val captured = remember { AtomicBoolean(false) }
    val capturedSuperProps = remember { AtomicReference("") }
    val capturedUserAgent = remember { AtomicReference("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) wv.goBack() else onDismiss()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.discord_login_title)) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(DesignR.string.action_cancel)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        loadError = null
                        webViewRef?.reload()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.discord_login_retry)
                        )
                    }
                    TextButton(onClick = onOpenManualToken) {
                        Text(stringResource(R.string.discord_paste_token))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding(), bottom = bottomPadding)
                .imePadding()
        ) {
            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(AndroidColor.parseColor("#313338"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(false)
                            settings.userAgentString = sanitizeDiscordWebUserAgent(settings.userAgentString)
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            fun deliverToken(raw: String?) {
                                val clean = DiscordRpcPayloadBuilder.normalizeToken(raw.orEmpty())
                                if (clean.length < 30) return
                                if (clean.startsWith("Bearer ", ignoreCase = true) ||
                                    clean.startsWith("Basic ", ignoreCase = true) ||
                                    clean.startsWith("Bot ", ignoreCase = true)
                                ) return
                                if (captured.compareAndSet(false, true)) {
                                    post {
                                        val xsp = capturedSuperProps.get().orEmpty()
                                        val ua = capturedUserAgent.get().orEmpty().ifBlank { settings.userAgentString }
                                        val cookies = CookieManager.getInstance().getCookie("https://discord.com").orEmpty()
                                        Log.i("KodaDiscord", "Captured WebView session: hasXsp=${xsp.isNotBlank()} hasCookies=${cookies.isNotBlank()}")
                                        stopLoading()
                                        onSessionCaptured(
                                            DiscordCapturedSession(
                                                token = clean,
                                                superProperties = xsp,
                                                userAgent = ua,
                                                cookies = cookies
                                            )
                                        )
                                    }
                                }
                            }

                            fun inspectLocalStorage(view: WebView?) {
                                view?.evaluateJavascript(
                                    "(function(){try{var f=document.createElement('iframe');document.body.appendChild(f);var t=f.contentWindow.localStorage.getItem('token');f.remove();return t||'';}catch(e){return '';}})()"
                                ) { result -> deliverToken(result) }
                            }

                            fun isPostLoginUrl(url: String?): Boolean {
                                return url != null && (url.contains("discord.com/app") || url.contains("discord.com/channels/"))
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }

                                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                    if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                        Log.w("KodaDiscord", "${consoleMessage.message()}")
                                    }
                                    return false
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val host = request?.url?.host.orEmpty()
                                    val path = request?.url?.encodedPath.orEmpty()
                                    if (host.endsWith("discord.com") && path.startsWith("/api/")) {
                                        val headers = request?.requestHeaders.orEmpty()
                                        headers.entries.firstOrNull { it.key.equals("X-Super-Properties", ignoreCase = true) }
                                            ?.value?.takeIf { it.isNotBlank() }
                                            ?.let { capturedSuperProps.set(it) }
                                        headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
                                            ?.value?.takeIf { it.isNotBlank() }
                                            ?.let { capturedUserAgent.set(it) }
                                    }
                                    return null
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString()
                                    val scheme = request?.url?.scheme?.lowercase()
                                    if (isPostLoginUrl(url)) {
                                        inspectLocalStorage(view)
                                        view?.postDelayed({ inspectLocalStorage(view) }, 500L)
                                    }
                                    return scheme != "http" && scheme != "https"
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        val desc = error?.description?.toString().orEmpty()
                                        loadError = desc.ifBlank { "error ${error?.errorCode ?: -1}" }
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (isPostLoginUrl(url)) {
                                        inspectLocalStorage(view)
                                        view?.postDelayed({ inspectLocalStorage(view) }, 500L)
                                    }
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    if (isPostLoginUrl(url)) {
                                        inspectLocalStorage(view)
                                        view?.postDelayed({ inspectLocalStorage(view) }, 500L)
                                    }
                                }
                            }
                            loadUrl("https://discord.com/login")
                        }
                    }
                )

                loadError?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.discord_login_load_error, err),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(onClick = {
                                    loadError = null
                                    webViewRef?.loadUrl("https://discord.com/login")
                                }) {
                                    Text(stringResource(R.string.discord_login_retry))
                                }
                                OutlinedButton(onClick = onOpenManualToken) {
                                    Text(stringResource(R.string.discord_paste_token))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscordTokenDialog(
    isBusy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var token by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.discord_token_dialog_title)) },
        text = {
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text(stringResource(R.string.discord_token_hint)) },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = !isBusy && token.trim().isNotEmpty(),
                onClick = { onConfirm(token) }
            ) {
                Text(stringResource(R.string.discord_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(DesignR.string.action_cancel))
            }
        }
    )
}
