package dev.koda.feature.importer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import dev.koda.core.designsystem.R as DesignR
import dev.koda.core.designsystem.StaticPolygonShape
import dev.koda.core.designsystem.TabularNumStyle
import dev.koda.core.model.DownloadQueueEntry
import dev.koda.core.model.DownloadRequest
import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.RemoteServicePlaylist
import dev.koda.core.model.Track
import dev.koda.core.model.TrackDownloadState
import dev.koda.core.model.YandexDeviceCode
import dev.koda.core.model.formatDuration
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import dev.koda.core.playback.PlaybackController
import dev.koda.data.importer.ImportRepository
import dev.koda.data.importer.SpotifyPkceHelper
import dev.koda.data.importer.TrackDownloadManager
import dev.koda.data.importer.TrackMatcher
import dev.koda.data.importer.YouTubeAudioEngine
import dev.koda.data.importer.YouTubeMatchScorer
import dev.koda.data.library.LibraryRepository
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ImportUiState(
    val query: String = "",
    val urlInput: String = "",
    val listInput: String = "",
    val detectedService: ImportService? = null,
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val searchResults: List<OnlineSearchResult> = emptyList(),
    val searchError: Boolean = false,
    val streamingResultId: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val previewDraft: ImportedPlaylistDraft? = null,
    val editedPlaylistName: String = "",
    val quickService: ImportService? = null,
    val yandexLoginInput: String = "",
    val yandexTokenInput: String = "",
    val yandexClientIdInput: String = "",
    val yandexClientSecretInput: String = "",
    val yandexDeviceCode: YandexDeviceCode? = null,
    val isPollingYandexCode: Boolean = false,
    val spotifyTokenInput: String = "",
    val spotifyClientIdInput: String = "",
    val dysprixApiKeyInput: String = "",
    val ytMusicQueryInput: String = "",
    val ytMusicUrlInput: String = "",
    val servicePlaylists: List<RemoteServicePlaylist> = emptyList(),
    val selectedServicePlaylistIds: Set<String> = emptySet(),
    val isLoadingServicePlaylists: Boolean = false,
    val serviceError: String? = null,
    val pkceVerifier: String? = null,
    val pkceState: String? = null
)

sealed interface ImportEvent {
    data class PlaylistSaved(val playlistId: Long) : ImportEvent
    data class PlaylistsBatchSaved(val count: Int) : ImportEvent
    data class LocalTracksAdded(val count: Int) : ImportEvent
    data object StreamFailed : ImportEvent
    data object QueuedPlayNext : ImportEvent
    data object QueuedAddEnd : ImportEvent
}

@HiltViewModel
class ImportViewModel @Inject constructor(
    private val importRepository: ImportRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val trackDownloadManager: TrackDownloadManager,
    private val youTubeAudioEngine: YouTubeAudioEngine,
    val playbackController: PlaybackController
) : ViewModel() {
    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state.asStateFlow()
    private var yandexPollJob: Job? = null
    private var persistCredsJob: Job? = null
    private var hasHydratedAuth = false

    init {
        viewModelScope.launch {
            settingsRepository.serviceAuth.collect { auth ->
                _state.update { st ->
                    if (!hasHydratedAuth) {
                        hasHydratedAuth = true
                        st.copy(
                            yandexLoginInput = auth.yandexLogin,
                            yandexTokenInput = auth.yandexToken,
                            yandexClientIdInput = auth.yandexClientId,
                            yandexClientSecretInput = auth.yandexClientSecret,
                            spotifyTokenInput = auth.spotifyToken,
                            spotifyClientIdInput = auth.spotifyClientId,
                            dysprixApiKeyInput = auth.dysprixApiKey
                        )
                    } else {
                        st.copy(
                            spotifyTokenInput = if (auth.spotifyToken.isNotBlank() && auth.spotifyToken != st.spotifyTokenInput) {
                                auth.spotifyToken
                            } else {
                                st.spotifyTokenInput
                            }
                        )
                    }
                }
            }
        }
    }

    private fun schedulePersistCredentials() {
        persistCredsJob?.cancel()
        persistCredsJob = viewModelScope.launch {
            delay(350L)
            persistCredentialsNow()
        }
    }

    private suspend fun persistCredentialsNow() {
        val st = _state.value
        settingsRepository.saveYandexAuth(st.yandexLoginInput, st.yandexTokenInput)
        settingsRepository.saveYandexDeviceClient(st.yandexClientIdInput, st.yandexClientSecretInput)
        settingsRepository.saveSpotifyAuth(st.spotifyTokenInput, st.spotifyClientIdInput)
        settingsRepository.saveDysprixAuth(st.dysprixApiKeyInput)
    }

    fun openQuickService(service: ImportService) {
        _state.update {
            it.copy(
                quickService = service,
                serviceError = null,
                selectedServicePlaylistIds = emptySet(),
                servicePlaylists = if (it.quickService == service) it.servicePlaylists else emptyList()
            )
        }
    }

    fun closeQuickService() {
        cancelYandexDeviceAuth()
        persistCredsJob?.cancel()
        viewModelScope.launch { persistCredentialsNow() }
        _state.update { it.copy(quickService = null, serviceError = null, selectedServicePlaylistIds = emptySet()) }
    }

    fun onYandexLoginChanged(value: String) {
        _state.update { it.copy(yandexLoginInput = value, serviceError = null) }
        schedulePersistCredentials()
    }

    fun onYandexTokenChanged(value: String) {
        _state.update { it.copy(yandexTokenInput = value, serviceError = null) }
        schedulePersistCredentials()
    }

    fun onYandexClientIdChanged(value: String) {
        _state.update { it.copy(yandexClientIdInput = value, serviceError = null) }
        schedulePersistCredentials()
    }

    fun onYandexClientSecretChanged(value: String) {
        _state.update { it.copy(yandexClientSecretInput = value, serviceError = null) }
        schedulePersistCredentials()
    }

    fun startYandexDeviceAuth() {
        val cid = _state.value.yandexClientIdInput.trim()
        val secret = _state.value.yandexClientSecretInput.trim()
        if (cid.isEmpty()) return
        cancelYandexDeviceAuth()
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            settingsRepository.saveYandexDeviceClient(cid, secret)
            importRepository.requestYandexDeviceCode(cid).fold(
                onSuccess = { code ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            yandexDeviceCode = code,
                            isPollingYandexCode = true,
                            serviceError = null
                        )
                    }
                    yandexPollJob = viewModelScope.launch {
                        val deadline = System.currentTimeMillis() + code.expiresInSec * 1_000L
                        while (isActive && System.currentTimeMillis() < deadline) {
                            delay(code.intervalSec * 1_000L)
                            val poll = importRepository.pollYandexDeviceTokenOnce(cid, secret, code.deviceCode)
                            poll.fold(
                                onSuccess = { token ->
                                    if (!token.isNullOrBlank()) {
                                        settingsRepository.saveYandexAuth(_state.value.yandexLoginInput, token)
                                        _state.update {
                                            it.copy(
                                                yandexTokenInput = token,
                                                yandexDeviceCode = null,
                                                isPollingYandexCode = false
                                            )
                                        }
                                        loadYandexPlaylists()
                                        return@launch
                                    }
                                },
                                onFailure = { err ->
                                    _state.update {
                                        it.copy(
                                            yandexDeviceCode = null,
                                            isPollingYandexCode = false,
                                            serviceError = err.message
                                        )
                                    }
                                    return@launch
                                }
                            )
                        }
                        if (isActive) {
                            _state.update {
                                it.copy(
                                    yandexDeviceCode = null,
                                    isPollingYandexCode = false
                                )
                            }
                        }
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            isPollingYandexCode = false,
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    fun cancelYandexDeviceAuth() {
        yandexPollJob?.cancel()
        yandexPollJob = null
        _state.update { it.copy(yandexDeviceCode = null, isPollingYandexCode = false) }
    }

    fun toggleServicePlaylistSelected(id: String) {
        _state.update { st ->
            val next = if (id in st.selectedServicePlaylistIds) {
                st.selectedServicePlaylistIds - id
            } else {
                st.selectedServicePlaylistIds + id
            }
            st.copy(selectedServicePlaylistIds = next)
        }
    }

    fun toggleSelectAllServicePlaylists() {
        _state.update { st ->
            val allIds = st.servicePlaylists.map { it.id }.toSet()
            val next = if (st.selectedServicePlaylistIds.size == allIds.size) emptySet() else allIds
            st.copy(selectedServicePlaylistIds = next)
        }
    }

    fun importSelectedServicePlaylists() {
        val selected = _state.value.servicePlaylists.filter { it.id in _state.value.selectedServicePlaylistIds }
        if (selected.isEmpty()) return
        if (selected.size == 1) {
            openServicePlaylist(selected.first())
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            var savedCount = 0
            for (pl in selected) {
                val res = when (pl.service) {
                    ImportService.YANDEX_MUSIC ->
                        importRepository.previewYandexPlaylist(pl, _state.value.yandexTokenInput.ifEmpty { null })
                    ImportService.SPOTIFY ->
                        importRepository.previewSpotifyPlaylist(pl, _state.value.spotifyTokenInput)
                    ImportService.DYSPRIX ->
                        importRepository.previewDysprixPlaylist(pl, _state.value.dysprixApiKeyInput)
                    ImportService.YOUTUBE_MUSIC ->
                        importRepository.previewYouTubeMusicPlaylist(pl)
                    else -> Result.failure(IllegalArgumentException("Unsupported service"))
                }
                val draft = res.getOrNull()
                if (draft != null) {
                    importRepository.saveImportedPlaylist(draft.name, draft)
                    savedCount++
                }
            }
            _state.update {
                it.copy(
                    isLoadingServicePlaylists = false,
                    selectedServicePlaylistIds = emptySet(),
                    quickService = null
                )
            }
            if (savedCount > 0) {
                _events.emit(ImportEvent.PlaylistsBatchSaved(savedCount))
            }
        }
    }

    fun onSpotifyTokenChanged(value: String) {
        _state.update { it.copy(spotifyTokenInput = value, serviceError = null) }
        schedulePersistCredentials()
    }

    fun onSpotifyClientIdChanged(value: String) {
        _state.update { it.copy(spotifyClientIdInput = value, serviceError = null) }
        schedulePersistCredentials()
    }

    fun onDysprixApiKeyChanged(value: String) {
        _state.update { it.copy(dysprixApiKeyInput = value, serviceError = null) }
        schedulePersistCredentials()
    }

    fun loadDysprixPlaylists() {
        val key = _state.value.dysprixApiKeyInput.trim()
        if (key.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            settingsRepository.saveDysprixAuth(key)
            importRepository.fetchDysprixPlaylists(key).fold(
                onSuccess = { list ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            servicePlaylists = list,
                            selectedServicePlaylistIds = emptySet(),
                            serviceError = null
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    fun onYtMusicQueryChanged(value: String) {
        _state.update { it.copy(ytMusicQueryInput = value, serviceError = null) }
    }

    fun onYtMusicUrlChanged(value: String) {
        _state.update { it.copy(ytMusicUrlInput = value, serviceError = null) }
    }

    fun searchYtMusicPlaylists() {
        val q = _state.value.ytMusicQueryInput.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            importRepository.searchYouTubeMusicPlaylists(q).fold(
                onSuccess = { list ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            servicePlaylists = list,
                            selectedServicePlaylistIds = emptySet(),
                            serviceError = null
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    fun loadYtMusicPlaylistByUrl() {
        val url = _state.value.ytMusicUrlInput.trim()
        if (url.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            importRepository.previewFromUrl(url).fold(
                onSuccess = { draft ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            quickService = null,
                            previewDraft = draft,
                            editedPlaylistName = draft.name
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    fun loadYandexPlaylists() {
        val login = _state.value.yandexLoginInput.trim()
        val token = _state.value.yandexTokenInput.trim()
        if (login.isEmpty() && token.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            settingsRepository.saveYandexAuth(login, token)
            importRepository.fetchYandexPlaylists(login, token.ifEmpty { null }).fold(
                onSuccess = { items ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            servicePlaylists = items,
                            serviceError = null
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            servicePlaylists = emptyList(),
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    fun loadSpotifyPlaylists() {
        val token = _state.value.spotifyTokenInput.trim()
        val clientId = _state.value.spotifyClientIdInput.trim()
        if (token.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            settingsRepository.saveSpotifyAuth(token, clientId)
            importRepository.fetchSpotifyPlaylists(token).fold(
                onSuccess = { items ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            servicePlaylists = items,
                            serviceError = null
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            servicePlaylists = emptyList(),
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    fun prepareSpotifyPkceAuthUrl(): String? {
        val clientId = _state.value.spotifyClientIdInput.trim()
        if (clientId.isEmpty()) return null
        val verifier = SpotifyPkceHelper.generateCodeVerifier()
        val challenge = SpotifyPkceHelper.codeChallenge(verifier)
        val oauthState = SpotifyPkceHelper.generateState()
        _state.update { it.copy(pkceVerifier = verifier, pkceState = oauthState, serviceError = null) }
        viewModelScope.launch {
            settingsRepository.saveSpotifyAuth(_state.value.spotifyTokenInput, clientId)
        }
        return SpotifyPkceHelper.buildAuthorizeUrl(clientId, challenge, oauthState)
    }

    fun handleSpotifyAuthCode(code: String, returnedState: String? = null) {
        val clientId = _state.value.spotifyClientIdInput.trim()
        val verifier = _state.value.pkceVerifier
        val expectedState = _state.value.pkceState
        if (clientId.isEmpty() || verifier.isNullOrBlank() || expectedState.isNullOrBlank()) {
            _state.update { it.copy(quickService = ImportService.SPOTIFY, pkceVerifier = null, pkceState = null) }
            return
        }
        val stateMatches = java.security.MessageDigest.isEqual(
            expectedState.toByteArray(Charsets.UTF_8),
            returnedState.orEmpty().toByteArray(Charsets.UTF_8)
        )
        if (!stateMatches) {
            _state.update {
                it.copy(
                    quickService = ImportService.SPOTIFY,
                    pkceVerifier = null,
                    pkceState = null,
                    serviceError = "Spotify login state mismatch. Please try again."
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    quickService = ImportService.SPOTIFY,
                    isLoadingServicePlaylists = true,
                    serviceError = null,
                    pkceVerifier = null,
                    pkceState = null
                )
            }
            importRepository.exchangeSpotifyPkceCode(clientId, code, verifier).fold(
                onSuccess = { tokens ->
                    settingsRepository.saveSpotifyAuth(tokens.accessToken, clientId, tokens.refreshToken)
                    _state.update { it.copy(spotifyTokenInput = tokens.accessToken) }
                    loadSpotifyPlaylists()
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    fun openServicePlaylist(playlist: RemoteServicePlaylist) {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingServicePlaylists = true, serviceError = null) }
            val result = when (playlist.service) {
                ImportService.YANDEX_MUSIC ->
                    importRepository.previewYandexPlaylist(playlist, _state.value.yandexTokenInput.ifEmpty { null })
                ImportService.SPOTIFY ->
                    importRepository.previewSpotifyPlaylist(playlist, _state.value.spotifyTokenInput)
                ImportService.DYSPRIX ->
                    importRepository.previewDysprixPlaylist(playlist, _state.value.dysprixApiKeyInput)
                ImportService.YOUTUBE_MUSIC ->
                    importRepository.previewYouTubeMusicPlaylist(playlist)
                else -> Result.failure(IllegalArgumentException("Unsupported service"))
            }
            result.fold(
                onSuccess = { draft ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            quickService = null,
                            previewDraft = draft,
                            editedPlaylistName = draft.name
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingServicePlaylists = false,
                            serviceError = err.message
                        )
                    }
                }
            )
        }
    }

    val downloads: StateFlow<Map<String, TrackDownloadState>> = trackDownloadManager.downloads
    val downloadEntries: StateFlow<List<DownloadQueueEntry>> = trackDownloadManager.downloadEntries

    fun cancelSingleDownload(key: String) = trackDownloadManager.cancelSingle(key)
    fun retrySingleDownload(key: String) = trackDownloadManager.retrySingle(key)
    fun prioritizeSingleDownload(key: String) = trackDownloadManager.prioritizeDownload(key)
    fun retryAllFailedDownloads() = trackDownloadManager.retryAllFailed()
    fun clearCompletedDownloads() = trackDownloadManager.clearCompleted()

    val localTracks: StateFlow<List<Track>> = libraryRepository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _events = MutableSharedFlow<ImportEvent>()
    val events: SharedFlow<ImportEvent> = _events.asSharedFlow()

    fun onQueryChanged(input: String) {
        val detected = importRepository.detectService(input)
        _state.update {
            it.copy(
                query = input,
                detectedService = detected,
                searchError = false,
                errorMessage = null,
                hasSearched = if (input.isBlank()) false else it.hasSearched,
                searchResults = if (input.isBlank()) emptyList() else it.searchResults
            )
        }
    }

    fun clearQuery() {
        _state.update {
            it.copy(
                query = "",
                detectedService = null,
                searchResults = emptyList(),
                hasSearched = false,
                searchError = false,
                errorMessage = null
            )
        }
    }

    fun submitQuery() {
        val raw = _state.value.query.trim()
        if (raw.isEmpty()) return
        if (importRepository.detectService(raw) != null) {
            onUrlChanged(raw)
            loadFromUrl()
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isSearching = true,
                    hasSearched = true,
                    searchError = false,
                    errorMessage = null
                )
            }
            val dysprixItems = runCatching {
                if (_state.value.dysprixApiKeyInput.isNotBlank()) importRepository.searchDysprixCatalog(raw)
                else emptyList()
            }.getOrDefault(emptyList())
            val yandexItems = runCatching {
                if (_state.value.yandexTokenInput.isNotBlank()) importRepository.searchYandexCatalog(raw)
                else emptyList()
            }.getOrDefault(emptyList())
            val catalogItems = (dysprixItems + yandexItems).distinctBy { it.videoUrl }
            val result = youTubeAudioEngine.searchTracks(raw)
            result.fold(
                onSuccess = { items ->
                    val ranked = YouTubeMatchScorer.rankSearchResults(
                        candidates = (catalogItems + items).distinctBy { it.videoUrl },
                        query = raw
                    )
                    _state.update {
                        it.copy(
                            isSearching = false,
                            searchResults = ranked,
                            searchError = false
                        )
                    }
                },
                onFailure = {
                    if (catalogItems.isNotEmpty()) {
                        val ranked = YouTubeMatchScorer.rankSearchResults(
                            candidates = catalogItems,
                            query = raw
                        )
                        _state.update {
                            it.copy(
                                isSearching = false,
                                searchResults = ranked,
                                searchError = false
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isSearching = false,
                                searchResults = emptyList(),
                                searchError = true
                            )
                        }
                    }
                }
            )
        }
    }

    fun playSearchResult(item: OnlineSearchResult, matchedLocal: Track?) {
        if (matchedLocal != null) {
            playbackController.playQueue(listOf(matchedLocal), 0)
            return
        }
        if (_state.value.streamingResultId != null) return
        viewModelScope.launch {
            _state.update { it.copy(streamingResultId = item.id) }
            val result = trackDownloadManager.resolveOnlineStreamForPlayback(item)
            _state.update { it.copy(streamingResultId = null) }
            result.fold(
                onSuccess = { track ->
                    playbackController.playQueue(listOf(track), 0)
                },
                onFailure = {
                    _events.emit(ImportEvent.StreamFailed)
                }
            )
        }
    }

    fun playNextSearchResult(item: OnlineSearchResult, matchedLocal: Track?) {
        if (matchedLocal != null) {
            playbackController.playNext(matchedLocal)
            viewModelScope.launch { _events.emit(ImportEvent.QueuedPlayNext) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(streamingResultId = item.id) }
            val result = trackDownloadManager.resolveOnlineStreamForPlayback(item)
            _state.update { it.copy(streamingResultId = null) }
            result.fold(
                onSuccess = { track ->
                    playbackController.playNext(track)
                    _events.emit(ImportEvent.QueuedPlayNext)
                },
                onFailure = { _events.emit(ImportEvent.StreamFailed) }
            )
        }
    }

    fun addSearchResultToQueue(item: OnlineSearchResult, matchedLocal: Track?) {
        if (matchedLocal != null) {
            playbackController.addToQueue(matchedLocal)
            viewModelScope.launch { _events.emit(ImportEvent.QueuedAddEnd) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(streamingResultId = item.id) }
            val result = trackDownloadManager.resolveOnlineStreamForPlayback(item)
            _state.update { it.copy(streamingResultId = null) }
            result.fold(
                onSuccess = { track ->
                    playbackController.addToQueue(track)
                    _events.emit(ImportEvent.QueuedAddEnd)
                },
                onFailure = { _events.emit(ImportEvent.StreamFailed) }
            )
        }
    }

    fun downloadSearchResult(item: OnlineSearchResult) {
        val req = DownloadRequest(
            key = searchDownloadKey(item),
            title = item.title,
            artist = item.artist,
            durationMs = item.durationMs.takeIf { it > 0L },
            directVideoUrl = item.videoUrl,
            coverUrl = item.thumbnailUrl
        )
        trackDownloadManager.downloadMissingBatch(listOf(req))
    }

    fun findLocalMatch(item: OnlineSearchResult, tracks: List<Track>): Track? {
        if (tracks.isEmpty()) return null
        val draft = ImportedTrackDraft(
            title = item.title,
            artist = item.artist,
            durationMs = item.durationMs.takeIf { it > 0L }
        )
        return TrackMatcher.matchSingle(draft, tracks)?.first
    }

    fun searchDownloadKey(item: OnlineSearchResult): String = "yt_${item.videoUrl}"

    fun onUrlChanged(input: String) {
        _state.update {
            it.copy(
                urlInput = input,
                detectedService = importRepository.detectService(input),
                errorMessage = null
            )
        }
    }

    fun onListChanged(input: String) {
        _state.update { it.copy(listInput = input, errorMessage = null) }
    }

    fun onEditedNameChanged(name: String) {
        _state.update { it.copy(editedPlaylistName = name) }
    }

    fun acceptSharedText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val detected = importRepository.detectService(trimmed)
        if (detected != null) {
            onUrlChanged(trimmed)
            loadFromUrl()
        } else {
            onListChanged(trimmed)
            loadFromPlainText()
        }
    }

    fun loadFromUrl() {
        val url = _state.value.urlInput.trim()
        if (url.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val result = importRepository.previewFromUrl(url)
            result.fold(
                onSuccess = { draft ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            previewDraft = draft,
                            editedPlaylistName = draft.name
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(isLoading = false, errorMessage = err.message)
                    }
                }
            )
        }
    }

    fun loadFromPlainText() {
        val text = _state.value.listInput.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val result = importRepository.previewFromPlainText(text)
            result.fold(
                onSuccess = { draft ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            previewDraft = draft,
                            editedPlaylistName = draft.name
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(isLoading = false, errorMessage = err.message)
                    }
                }
            )
        }
    }

    fun loadFromFile(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val result = importRepository.previewFromFile(uri)
            result.fold(
                onSuccess = { draft ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            previewDraft = draft,
                            editedPlaylistName = draft.name
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(isLoading = false, errorMessage = err.message)
                    }
                }
            )
        }
    }

    fun rematch() {
        val draft = _state.value.previewDraft ?: return
        viewModelScope.launch {
            val updated = importRepository.rematchDraft(draft)
            _state.update { it.copy(previewDraft = updated) }
        }
    }

    fun downloadMissingFromPreview(onlyIndices: Set<Int>? = null) {
        val draft = _state.value.previewDraft ?: return
        val requests = draft.tracks
            .mapIndexedNotNull { idx, item ->
                if (onlyIndices != null && idx !in onlyIndices) return@mapIndexedNotNull null
                if (item.matchedTrack != null) return@mapIndexedNotNull null
                DownloadRequest(
                    key = downloadKey(item.artist, item.title),
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    durationMs = item.durationMs
                )
            }
        if (requests.isEmpty()) return
        trackDownloadManager.downloadMissingBatch(requests) { _, _ ->
            rematch()
        }
    }

    fun downloadSingleFromPreview(title: String, artist: String, album: String?, durationMs: Long?) {
        val req = DownloadRequest(
            key = downloadKey(artist, title),
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs
        )
        trackDownloadManager.downloadMissingBatch(listOf(req)) { _, _ ->
            rematch()
        }
    }

    fun cancelDownloads() {
        trackDownloadManager.cancelActiveDownloads()
    }

    fun savePreview(onlyIndices: Set<Int>? = null) {
        val draft = _state.value.previewDraft ?: return
        val name = _state.value.editedPlaylistName
        val filteredTracks = if (onlyIndices != null) {
            draft.tracks.filterIndexed { idx, _ -> idx in onlyIndices }
        } else draft.tracks
        if (filteredTracks.isEmpty()) return
        val filteredDraft = draft.copy(tracks = filteredTracks)
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val id = importRepository.saveImportedPlaylist(name, filteredDraft)
            _state.update {
                it.copy(
                    isLoading = false,
                    previewDraft = null,
                    urlInput = "",
                    listInput = "",
                    detectedService = null,
                    editedPlaylistName = ""
                )
            }
            _events.emit(ImportEvent.PlaylistSaved(id))
        }
    }

    fun clearPreview() {
        _state.update { it.copy(previewDraft = null, editedPlaylistName = "", errorMessage = null) }
    }

    fun importLocalFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val added = libraryRepository.importLocalFiles(uris)
                _events.emit(ImportEvent.LocalTracksAdded(added.size))
            } finally {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    fun importLocalFolder(treeUri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val count = libraryRepository.importLocalFolder(treeUri)
                _events.emit(ImportEvent.LocalTracksAdded(count))
            } finally {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    fun downloadKey(artist: String, title: String): String =
        "${artist.trim().lowercase()}|${title.trim().lowercase()}"
}

private fun readClipboardText(context: Context): String? {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    bottomPadding: Dp,
    onPlaylistSaved: (Long) -> Unit,
    incomingShareText: String? = null,
    onShareTextConsumed: () -> Unit = {},
    initialSearchQuery: String? = null,
    onInitialSearchQueryConsumed: () -> Unit = {},
    spotifyAuthCode: String? = null,
    spotifyAuthState: String? = null,
    onSpotifyAuthCodeConsumed: () -> Unit = {},
    focusSearchSignal: Int = 0,
    viewModel: ImportViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadEntries by viewModel.downloadEntries.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    var showDownloads by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(focusSearchSignal) {
        if (focusSearchSignal > 0 && initialSearchQuery.isNullOrBlank()) {
            delay(90)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    LaunchedEffect(incomingShareText) {
        if (!incomingShareText.isNullOrBlank()) {
            viewModel.acceptSharedText(incomingShareText)
            onShareTextConsumed()
        }
    }

    LaunchedEffect(spotifyAuthCode, spotifyAuthState) {
        if (!spotifyAuthCode.isNullOrBlank()) {
            viewModel.handleSpotifyAuthCode(spotifyAuthCode, spotifyAuthState)
            onSpotifyAuthCodeConsumed()
        }
    }

    LaunchedEffect(initialSearchQuery) {
        if (!initialSearchQuery.isNullOrBlank()) {
            viewModel.onQueryChanged(initialSearchQuery)
            viewModel.submitQuery()
            onInitialSearchQueryConsumed()
        }
    }

    val savedMsg = stringResource(R.string.saved_toast)
    val batchSavedFmt = stringResource(R.string.quick_batch_saved_toast)
    val localAddedFmt = stringResource(R.string.local_added_toast)
    val streamErrMsg = stringResource(R.string.stream_error)
    val queuedNextMsg = stringResource(R.string.added_play_next_toast)
    val queuedEndMsg = stringResource(R.string.added_queue_toast)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ImportEvent.PlaylistSaved -> {
                    snackbarHostState.showSnackbar(savedMsg)
                    onPlaylistSaved(event.playlistId)
                }
                is ImportEvent.PlaylistsBatchSaved -> {
                    snackbarHostState.showSnackbar(batchSavedFmt.format(event.count))
                }
                is ImportEvent.LocalTracksAdded -> {
                    snackbarHostState.showSnackbar(localAddedFmt.format(event.count))
                }
                is ImportEvent.StreamFailed -> {
                    snackbarHostState.showSnackbar(streamErrMsg)
                }
                is ImportEvent.QueuedPlayNext -> {
                    snackbarHostState.showSnackbar(queuedNextMsg)
                }
                is ImportEvent.QueuedAddEnd -> {
                    snackbarHostState.showSnackbar(queuedEndMsg)
                }
            }
        }
    }

    val playlistFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadFromFile(uri)
    }

    val audioFilesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importLocalFiles(uris)
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.importLocalFolder(uri)
    }

    val draft = state.previewDraft
    if (draft != null) {
        BackHandler { viewModel.clearPreview() }
        ImportPreviewView(
            draft = draft,
            downloads = downloads,
            editedName = state.editedPlaylistName,
            isLoading = state.isLoading,
            bottomPadding = bottomPadding,
            keyOf = viewModel::downloadKey,
            onNameChange = viewModel::onEditedNameChanged,
            onBack = viewModel::clearPreview,
            onRematch = viewModel::rematch,
            onDownloadMissing = { indices -> viewModel.downloadMissingFromPreview(indices) },
            onDownloadSingle = { item ->
                viewModel.downloadSingleFromPreview(item.title, item.artist, item.album, item.durationMs)
            },
            onCancelDownloads = viewModel::cancelDownloads,
            onSave = { indices -> viewModel.savePreview(indices) }
        )
        return
    }

    var showLinkSheet by rememberSaveable { mutableStateOf(false) }
    var showListSheet by rememberSaveable { mutableStateOf(false) }
    var searchMenuTarget by remember { mutableStateOf<Pair<OnlineSearchResult, Track?>?>(null) }

    val onDeviceLabel = stringResource(R.string.on_device)
    val downloadDesc = stringResource(R.string.download_track)
    val downloadingDesc = stringResource(R.string.downloading)
    val failedLabel = stringResource(R.string.status_failed)

    BackHandler(enabled = state.hasSearched || state.query.isNotEmpty()) {
        viewModel.clearQuery()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = bottomPadding)) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.search_title)) },
                actions = {
                    DownloadsIconButton(
                        entries = downloadEntries,
                        onClick = { showDownloads = true }
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + bottomPadding + 20.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "search_bar", contentType = "search_bar") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChanged,
                        placeholder = { Text(stringResource(R.string.search_placeholder)) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { viewModel.clearQuery() }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.clear_search)
                                        )
                                    }
                                    IconButton(onClick = {
                                        focusManager.clearFocus()
                                        viewModel.submitQuery()
                                    }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = stringResource(R.string.search_action),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            } else {
                                IconButton(onClick = {
                                    readClipboardText(context)?.let { pasted ->
                                        viewModel.onQueryChanged(pasted)
                                        focusManager.clearFocus()
                                        viewModel.submitQuery()
                                    }
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = stringResource(R.string.paste_link)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.submitQuery()
                            }
                        ),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                    )

                    state.detectedService?.let { svc ->
                        AssistChip(
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.submitQuery()
                            },
                            label = {
                                Text(
                                    stringResource(
                                        when (svc) {
                                            ImportService.SPOTIFY -> DesignR.string.service_spotify
                                            ImportService.YANDEX_MUSIC -> DesignR.string.service_yandex_music
                                            ImportService.YOUTUBE -> DesignR.string.service_youtube
                                            ImportService.YOUTUBE_MUSIC -> DesignR.string.service_youtube_music
                                            ImportService.DYSPRIX -> DesignR.string.service_dysprix
                                            else -> DesignR.string.service_local
                                        }
                                    )
                                )
                            }
                        )
                    }

                    if (state.isSearching || state.isLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    state.errorMessage?.let { msg ->
                        ErrorBanner(text = msg.ifBlank { stringResource(R.string.error_generic) })
                    }
                }
            }

            if (state.hasSearched) {
                when {
                    state.searchError -> {
                        item(key = "search_error", contentType = "error") {
                            ErrorBanner(text = stringResource(R.string.search_error))
                        }
                    }
                    !state.isSearching && state.searchResults.isEmpty() -> {
                        item(key = "search_empty", contentType = "empty") {
                            EmptyStateBlock(
                                icon = Icons.Rounded.Search,
                                title = stringResource(R.string.search_empty)
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = state.searchResults,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "search_result" }
                        ) { _, item ->
                            val matchedLocal = remember(localTracks, item.id) {
                                viewModel.findLocalMatch(item, localTracks)
                            }
                            val dlState = downloads[viewModel.searchDownloadKey(item)] ?: TrackDownloadState.Idle
                            val isStreaming = state.streamingResultId == item.id

                            SearchResultRow(
                                item = item,
                                isSaved = matchedLocal != null || dlState is TrackDownloadState.Done,
                                isStreaming = isStreaming,
                                downloadState = dlState,
                                onDeviceLabel = onDeviceLabel,
                                downloadDesc = downloadDesc,
                                downloadingDesc = downloadingDesc,
                                failedLabel = failedLabel,
                                onPlay = { viewModel.playSearchResult(item, matchedLocal) },
                                onDownload = { viewModel.downloadSearchResult(item) },
                                onMore = { searchMenuTarget = item to matchedLocal }
                            )
                        }
                    }
                }
            } else {
                item(key = "quick_import_header", contentType = "header") {
                    Text(
                        text = stringResource(R.string.quick_import_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                }

                item(key = "quick_import_cards", contentType = "quick_import") {
                    val ymConnected = state.yandexLoginInput.isNotBlank() || state.yandexTokenInput.isNotBlank()
                    val spConnected = state.spotifyTokenInput.isNotBlank()
                    val dxConnected = state.dysprixApiKeyInput.isNotBlank()
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickServiceCard(
                                title = stringResource(DesignR.string.service_yandex_music),
                                subtitle = stringResource(
                                    if (ymConnected) R.string.quick_status_ready else R.string.quick_yandex_sub
                                ),
                                logoRes = DesignR.drawable.ic_logo_yandex_music,
                                accentColor = Color(0xFFFFCC00),
                                connected = ymConnected,
                                onClick = { viewModel.openQuickService(ImportService.YANDEX_MUSIC) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickServiceCard(
                                title = stringResource(DesignR.string.service_spotify),
                                subtitle = stringResource(
                                    if (spConnected) R.string.quick_status_ready else R.string.quick_spotify_sub
                                ),
                                logoRes = DesignR.drawable.ic_logo_spotify,
                                accentColor = Color(0xFF1DB954),
                                connected = spConnected,
                                onClick = { viewModel.openQuickService(ImportService.SPOTIFY) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickServiceCard(
                                title = stringResource(DesignR.string.service_youtube_music),
                                subtitle = stringResource(R.string.quick_ytmusic_sub),
                                logoRes = DesignR.drawable.ic_logo_youtube_music,
                                accentColor = Color(0xFFFF0000),
                                connected = false,
                                onClick = { viewModel.openQuickService(ImportService.YOUTUBE_MUSIC) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickServiceCard(
                                title = stringResource(DesignR.string.service_dysprix),
                                subtitle = stringResource(
                                    if (dxConnected) R.string.quick_status_ready else R.string.quick_dysprix_sub
                                ),
                                logoRes = DesignR.drawable.ic_logo_dysprix,
                                accentColor = Color(0xFFFF3B4E),
                                connected = dxConnected,
                                onClick = { viewModel.openQuickService(ImportService.DYSPRIX) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item(key = "import_header", contentType = "header") {
                    Text(
                        text = stringResource(R.string.import_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                    )
                }

                item(key = "import_tiles", contentType = "tiles") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ImportActionTile(
                            title = stringResource(R.string.import_link_title),
                            subtitle = stringResource(R.string.import_link_sub),
                            icon = Icons.Rounded.Link,
                            onClick = { showLinkSheet = true },
                            modifier = Modifier.weight(1f)
                        )
                        ImportActionTile(
                            title = stringResource(R.string.import_file_title),
                            subtitle = stringResource(R.string.import_file_sub),
                            icon = Icons.Rounded.Description,
                            onClick = { playlistFilePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f)
                        )
                        ImportActionTile(
                            title = stringResource(R.string.import_list_title),
                            subtitle = stringResource(R.string.import_list_sub),
                            icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                            onClick = { showListSheet = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "phone_header", contentType = "header") {
                    Text(
                        text = stringResource(R.string.add_from_phone),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp)
                    )
                }

                item(key = "phone_buttons", contentType = "actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { audioFilesPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.add_audio_files))
                        }
                        FilledTonalButton(
                            onClick = { folderPicker.launch(null) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.add_music_folder))
                        }
                    }
                }
            }
        }
    }

    if (showLinkSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLinkSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.import_link_title),
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedTextField(
                    value = state.urlInput,
                    onValueChange = viewModel::onUrlChanged,
                    label = { Text(stringResource(R.string.url_label)) },
                    placeholder = { Text(stringResource(R.string.url_placeholder)) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = {
                            readClipboardText(context)?.let { viewModel.onUrlChanged(it) }
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.paste_link)
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                state.errorMessage?.let { msg ->
                    ErrorBanner(text = msg.ifBlank { stringResource(R.string.error_generic) })
                }
                Button(
                    onClick = {
                        showLinkSheet = false
                        viewModel.loadFromUrl()
                    },
                    enabled = state.urlInput.isNotBlank() && !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.load_playlist))
                }
            }
        }
    }

    if (showListSheet) {
        ModalBottomSheet(
            onDismissRequest = { showListSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.import_list_title),
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedTextField(
                    value = state.listInput,
                    onValueChange = viewModel::onListChanged,
                    placeholder = { Text(stringResource(R.string.list_placeholder)) },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        showListSheet = false
                        viewModel.loadFromPlainText()
                    },
                    enabled = state.listInput.isNotBlank() && !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.parse_list))
                }
            }
        }
    }

    state.quickService?.let { activeService ->
        QuickServiceImportSheet(
            service = activeService,
            state = state,
            onYandexLoginChange = viewModel::onYandexLoginChanged,
            onYandexTokenChange = viewModel::onYandexTokenChanged,
            onYandexClientIdChange = viewModel::onYandexClientIdChanged,
            onYandexClientSecretChange = viewModel::onYandexClientSecretChanged,
            onStartYandexDeviceAuth = viewModel::startYandexDeviceAuth,
            onCancelYandexDeviceAuth = viewModel::cancelYandexDeviceAuth,
            onSpotifyTokenChange = viewModel::onSpotifyTokenChanged,
            onSpotifyClientIdChange = viewModel::onSpotifyClientIdChanged,
            onDysprixApiKeyChange = viewModel::onDysprixApiKeyChanged,
            onYtMusicQueryChange = viewModel::onYtMusicQueryChanged,
            onYtMusicUrlChange = viewModel::onYtMusicUrlChanged,
            onLoadYandex = viewModel::loadYandexPlaylists,
            onLoadSpotify = viewModel::loadSpotifyPlaylists,
            onLoadDysprix = viewModel::loadDysprixPlaylists,
            onSearchYtMusic = viewModel::searchYtMusicPlaylists,
            onLoadYtMusicUrl = viewModel::loadYtMusicPlaylistByUrl,
            onStartSpotifyPkce = {
                viewModel.prepareSpotifyPkceAuthUrl()?.let { url ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                }
            },
            onTogglePlaylistSelected = viewModel::toggleServicePlaylistSelected,
            onToggleSelectAll = viewModel::toggleSelectAllServicePlaylists,
            onImportSelected = viewModel::importSelectedServicePlaylists,
            onSelectPlaylist = viewModel::openServicePlaylist,
            onDismiss = viewModel::closeQuickService
        )
    }

    searchMenuTarget?.let { (item, matchedLocal) ->
        ModalBottomSheet(onDismissRequest = { searchMenuTarget = null }) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Text(
                text = item.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                ListItem(
                    leadingContent = { Icon(Icons.Rounded.QueuePlayNext, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.action_play_next)) },
                    modifier = Modifier.clickable {
                        viewModel.playNextSearchResult(item, matchedLocal)
                        searchMenuTarget = null
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.action_add_queue)) },
                    modifier = Modifier.clickable {
                        viewModel.addSearchResultToQueue(item, matchedLocal)
                        searchMenuTarget = null
                    }
                )
                if (matchedLocal == null) {
                    ListItem(
                        leadingContent = { Icon(Icons.Rounded.Download, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.download_track)) },
                        modifier = Modifier.clickable {
                            viewModel.downloadSearchResult(item)
                            searchMenuTarget = null
                        }
                    )
                }
            }
        }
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
private fun QuickServiceCard(
    title: String,
    subtitle: String,
    logoRes: Int,
    accentColor: Color,
    connected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Image(
                    painter = painterResource(logoRes),
                    contentDescription = title,
                    modifier = Modifier.size(40.dp)
                )
                if (connected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickServiceImportSheet(
    service: ImportService,
    state: ImportUiState,
    onYandexLoginChange: (String) -> Unit,
    onYandexTokenChange: (String) -> Unit,
    onYandexClientIdChange: (String) -> Unit,
    onYandexClientSecretChange: (String) -> Unit,
    onStartYandexDeviceAuth: () -> Unit,
    onCancelYandexDeviceAuth: () -> Unit,
    onSpotifyTokenChange: (String) -> Unit,
    onSpotifyClientIdChange: (String) -> Unit,
    onDysprixApiKeyChange: (String) -> Unit,
    onYtMusicQueryChange: (String) -> Unit,
    onYtMusicUrlChange: (String) -> Unit,
    onLoadYandex: () -> Unit,
    onLoadSpotify: () -> Unit,
    onLoadDysprix: () -> Unit,
    onSearchYtMusic: () -> Unit,
    onLoadYtMusicUrl: () -> Unit,
    onStartSpotifyPkce: () -> Unit,
    onTogglePlaylistSelected: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onImportSelected: () -> Unit,
    onSelectPlaylist: (RemoteServicePlaylist) -> Unit,
    onDismiss: () -> Unit
) {
    val isYandex = service == ImportService.YANDEX_MUSIC
    val isSpotify = service == ImportService.SPOTIFY
    val isYtMusic = service == ImportService.YOUTUBE_MUSIC
    val isDysprix = service == ImportService.DYSPRIX
    val context = LocalContext.current
    var yandexMode by rememberSaveable { mutableIntStateOf(0) } // 0 = code, 1 = login, 2 = token
    var ytMusicMode by rememberSaveable { mutableIntStateOf(0) } // 0 = search, 1 = link
    var showAdvanced by rememberSaveable(service) { mutableStateOf(false) }
    var showGuide by rememberSaveable(service) { mutableStateOf(false) }
    var showAuthSection by rememberSaveable(service) { mutableStateOf(state.servicePlaylists.isEmpty()) }
    var playlistFilter by rememberSaveable(service) { mutableStateOf("") }
    var copiedRedirect by remember { mutableStateOf(false) }
    var copiedDeviceCode by remember { mutableStateOf(false) }

    LaunchedEffect(state.servicePlaylists.size) {
        if (state.servicePlaylists.isNotEmpty()) {
            showAuthSection = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(
                        when {
                            isYandex -> DesignR.drawable.ic_logo_yandex_music
                            isYtMusic -> DesignR.drawable.ic_logo_youtube_music
                            isDysprix -> DesignR.drawable.ic_logo_dysprix
                            else -> DesignR.drawable.ic_logo_spotify
                        }
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(
                        when {
                            isYandex -> DesignR.string.service_yandex_music
                            isYtMusic -> DesignR.string.service_youtube_music
                            isDysprix -> DesignR.string.service_dysprix
                            else -> DesignR.string.service_spotify
                        }
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (state.servicePlaylists.isNotEmpty()) {
                    IconButton(
                        onClick = when {
                            isYandex -> onLoadYandex
                            isYtMusic -> onSearchYtMusic
                            isDysprix -> onLoadDysprix
                            else -> onLoadSpotify
                        },
                        enabled = !state.isLoadingServicePlaylists
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.quick_load_playlists)
                        )
                    }
                    TextButton(onClick = { showAuthSection = !showAuthSection }) {
                        Text(
                            stringResource(
                                if (showAuthSection) R.string.quick_hide_auth
                                else R.string.quick_account_btn
                            )
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showAuthSection || state.servicePlaylists.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            when {
                                isYandex -> R.string.quick_yandex_hint
                                isYtMusic -> R.string.quick_ytmusic_hint
                                isDysprix -> R.string.quick_dysprix_hint
                                else -> R.string.quick_spotify_hint
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isYtMusic) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = ytMusicMode == 0,
                                onClick = { ytMusicMode = 0 },
                                label = { Text(stringResource(R.string.ytm_mode_search), maxLines = 1) }
                            )
                            FilterChip(
                                selected = ytMusicMode == 1,
                                onClick = { ytMusicMode = 1 },
                                label = { Text(stringResource(R.string.ytm_mode_link), maxLines = 1) }
                            )
                        }
                        if (ytMusicMode == 0) {
                            OutlinedTextField(
                                value = state.ytMusicQueryInput,
                                onValueChange = onYtMusicQueryChange,
                                label = { Text(stringResource(R.string.ytm_search_label)) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearchYtMusic() }),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = onSearchYtMusic,
                                enabled = state.ytMusicQueryInput.isNotBlank() && !state.isLoadingServicePlaylists,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.search_action))
                            }
                        } else {
                            OutlinedTextField(
                                value = state.ytMusicUrlInput,
                                onValueChange = onYtMusicUrlChange,
                                label = { Text(stringResource(R.string.url_label)) },
                                placeholder = { Text("https://music.youtube.com/playlist?list=...") },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = {
                                        readClipboardText(context)?.let(onYtMusicUrlChange)
                                    }) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = stringResource(R.string.paste_link))
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = onLoadYtMusicUrl,
                                enabled = state.ytMusicUrlInput.isNotBlank() && !state.isLoadingServicePlaylists,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.load_playlist))
                            }
                        }
                    } else if (isDysprix) {
                        OutlinedTextField(
                            value = state.dysprixApiKeyInput,
                            onValueChange = onDysprixApiKeyChange,
                            label = { Text(stringResource(R.string.dysprix_api_key_label)) },
                            placeholder = { Text("mc_live_...") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = onLoadDysprix,
                            enabled = state.dysprixApiKeyInput.isNotBlank() && !state.isLoadingServicePlaylists,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.quick_load_playlists))
                        }
                        TextButton(
                            onClick = { showGuide = !showGuide },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.guide_toggle))
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        AnimatedVisibility(visible = showGuide) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.guide_dysprix_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.dysprix.space/dev")))
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.guide_open_dysprix_dev))
                                    }
                                }
                            }
                        }
                    } else if (isYandex) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = yandexMode == 0,
                        onClick = { yandexMode = 0 },
                        label = { Text(stringResource(R.string.ym_mode_code), maxLines = 1) }
                    )
                    FilterChip(
                        selected = yandexMode == 1,
                        onClick = { yandexMode = 1 },
                        label = { Text(stringResource(R.string.ym_mode_login), maxLines = 1) }
                    )
                    FilterChip(
                        selected = yandexMode == 2,
                        onClick = { yandexMode = 2 },
                        label = { Text(stringResource(R.string.ym_mode_token), maxLines = 1) }
                    )
                }

                when (yandexMode) {
                    0 -> {
                        val activeCode = state.yandexDeviceCode
                        if (activeCode != null) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.ym_device_enter_at, activeCode.verificationUrl),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = activeCode.userCode,
                                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                cm?.setPrimaryClip(ClipData.newPlainText("Code", activeCode.userCode))
                                                copiedDeviceCode = true
                                            }
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(stringResource(if (copiedDeviceCode) R.string.guide_copied else R.string.ym_copy_code))
                                        }
                                        Button(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeCode.verificationUrl)))
                                                }
                                            }
                                        ) {
                                            Text(stringResource(R.string.ym_open_device_page))
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = stringResource(R.string.ym_waiting_approval),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    TextButton(onClick = onCancelYandexDeviceAuth) {
                                        Text(stringResource(DesignR.string.action_cancel))
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = state.yandexClientIdInput,
                                onValueChange = onYandexClientIdChange,
                                label = { Text(stringResource(R.string.ym_client_id)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = state.yandexClientSecretInput,
                                onValueChange = onYandexClientSecretChange,
                                label = { Text(stringResource(R.string.ym_client_secret)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = onStartYandexDeviceAuth,
                                enabled = state.yandexClientIdInput.isNotBlank() && !state.isLoadingServicePlaylists,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.ym_get_code))
                            }
                        }
                    }
                    1 -> {
                        OutlinedTextField(
                            value = state.yandexLoginInput,
                            onValueChange = onYandexLoginChange,
                            label = { Text(stringResource(R.string.quick_yandex_login)) },
                            placeholder = { Text("username") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.AccountCircle, contentDescription = null) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = onLoadYandex,
                            enabled = state.yandexLoginInput.isNotBlank() && !state.isLoadingServicePlaylists,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.quick_load_playlists))
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = state.yandexTokenInput,
                            onValueChange = onYandexTokenChange,
                            label = { Text(stringResource(R.string.quick_oauth_token)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = onLoadYandex,
                            enabled = state.yandexTokenInput.isNotBlank() && !state.isLoadingServicePlaylists,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.quick_load_playlists))
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = state.spotifyTokenInput,
                    onValueChange = onSpotifyTokenChange,
                    label = { Text(stringResource(R.string.quick_spotify_token)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    onClick = { showAdvanced = !showAdvanced },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(stringResource(R.string.quick_spotify_pkce_toggle))
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.spotifyClientIdInput,
                            onValueChange = onSpotifyClientIdChange,
                            label = { Text(stringResource(R.string.quick_spotify_client_id)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(R.string.quick_spotify_redirect_hint, SpotifyPkceHelper.REDIRECT_URI),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onStartSpotifyPkce,
                            enabled = state.spotifyClientIdInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.quick_spotify_signin))
                        }
                    }
                }
                Button(
                    onClick = onLoadSpotify,
                    enabled = state.spotifyTokenInput.isNotBlank() && !state.isLoadingServicePlaylists,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.quick_load_playlists))
                }
            }

            if (isYandex || isSpotify) {
            TextButton(
                onClick = { showGuide = !showGuide },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.guide_toggle))
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = showGuide) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (isYandex) R.string.guide_yandex_body else R.string.guide_spotify_body
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val url = if (isYandex) "https://music.yandex.ru/" else "https://developer.spotify.com/dashboard"
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (isYandex) R.string.guide_open_yandex else R.string.guide_open_spotify_dash
                                    ),
                                    maxLines = 1
                                )
                            }
                            if (!isYandex) {
                                FilledTonalButton(
                                    onClick = {
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("Redirect URI", SpotifyPkceHelper.REDIRECT_URI))
                                        copiedRedirect = true
                                    }
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(
                                            if (copiedRedirect) R.string.guide_copied else R.string.guide_copy_uri
                                        ),
                                        maxLines = 1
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

            if (state.isLoadingServicePlaylists) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            state.serviceError?.let { err ->
                ErrorBanner(text = err)
            }

            if (state.servicePlaylists.isNotEmpty()) {
                val allSelected = state.selectedServicePlaylistIds.size == state.servicePlaylists.size
                val visiblePlaylists = remember(state.servicePlaylists, playlistFilter) {
                    val q = playlistFilter.trim().lowercase()
                    if (q.isEmpty()) state.servicePlaylists
                    else state.servicePlaylists.filter { it.title.lowercase().contains(q) }
                }
                if (state.servicePlaylists.size > 5) {
                    OutlinedTextField(
                        value = playlistFilter,
                        onValueChange = { playlistFilter = it },
                        placeholder = { Text(stringResource(R.string.quick_filter_playlists)) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (playlistFilter.isNotEmpty()) {
                                IconButton(onClick = { playlistFilter = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.quick_playlists_loaded, state.servicePlaylists.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = onToggleSelectAll) {
                        Text(
                            stringResource(
                                if (allSelected) R.string.selection_clear else R.string.selection_all
                            )
                        )
                    }
                }
                if (state.selectedServicePlaylistIds.isNotEmpty()) {
                    Button(
                        onClick = onImportSelected,
                        enabled = !state.isLoadingServicePlaylists,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(
                                R.string.quick_import_selected,
                                state.selectedServicePlaylistIds.size
                            )
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = visiblePlaylists,
                        key = { _, item -> item.id }
                    ) { _, pl ->
                        val isChecked = pl.id in state.selectedServicePlaylistIds
                        Surface(
                            onClick = { onSelectPlaylist(pl) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isChecked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { onTogglePlaylistSelected(pl.id) }
                                )
                                if (pl.isLikedCollection) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                } else {
                                    ArtworkImage(
                                        artworkUri = pl.coverUrl,
                                        contentDescription = null,
                                        placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                                        modifier = Modifier.size(44.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (pl.isLikedCollection) {
                                            stringResource(R.string.quick_liked_tracks)
                                        } else {
                                            pl.title
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (pl.trackCount > 0) {
                                        Text(
                                            text = stringResource(R.string.quick_tracks_count, pl.trackCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun SearchResultRow(
    item: OnlineSearchResult,
    isSaved: Boolean,
    isStreaming: Boolean,
    downloadState: TrackDownloadState,
    onDeviceLabel: String,
    downloadDesc: String,
    downloadingDesc: String,
    failedLabel: String,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center) {
            ArtworkImage(
                artworkUri = item.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp)
            )
            if (isStreaming) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.52f),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = buildString {
                    if (item.artist.isNotBlank()) append(item.artist)
                    if (item.durationMs > 0L) {
                        if (isNotEmpty()) append(" · ")
                        append(formatDuration(item.durationMs))
                    }
                    if (isSaved) {
                        if (isNotEmpty()) append(" · ")
                        append(onDeviceLabel)
                    }
                },
                style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                color = if (isSaved) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        when {
            isSaved -> {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = onDeviceLabel,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            downloadState is TrackDownloadState.Queued || downloadState is TrackDownloadState.Searching -> {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            downloadState is TrackDownloadState.Downloading -> {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
            downloadState is TrackDownloadState.Failed -> {
                IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = failedLabel,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            else -> {
                IconButton(onClick = onDownload, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = if (downloadState is TrackDownloadState.Searching) downloadingDesc else downloadDesc,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        IconButton(onClick = onMore, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(DesignR.string.action_more),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ImportActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = StaticPolygonShape(KodaPolygonShapes.SquirclePolygon),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ErrorBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportPreviewView(
    draft: ImportedPlaylistDraft,
    downloads: Map<String, TrackDownloadState>,
    editedName: String,
    isLoading: Boolean,
    bottomPadding: Dp,
    keyOf: (String, String) -> String,
    onNameChange: (String) -> Unit,
    onBack: () -> Unit,
    onRematch: () -> Unit,
    onDownloadMissing: (Set<Int>) -> Unit,
    onDownloadSingle: (ImportedTrackDraft) -> Unit,
    onCancelDownloads: () -> Unit,
    onSave: (Set<Int>) -> Unit
) {
    var filterMode by rememberSaveable { mutableIntStateOf(0) }
    var selectedIndices by remember(draft.tracks.size, draft.name) {
        mutableStateOf(draft.tracks.indices.toSet())
    }
    val indexedFiltered = draft.tracks.mapIndexed { idx, item -> idx to item }.filter { (_, item) ->
        when (filterMode) {
            1 -> item.matchedTrack != null
            2 -> item.matchedTrack == null
            else -> true
        }
    }
    val selectedMissingCount = draft.tracks.indices.count { it in selectedIndices && draft.tracks[it].matchedTrack == null }
    val allSelected = selectedIndices.size == draft.tracks.size && draft.tracks.isNotEmpty()
    val activeCount = draft.tracks.count { item ->
        val st = downloads[keyOf(item.artist, item.title)]
        st is TrackDownloadState.Queued || st is TrackDownloadState.Searching || st is TrackDownloadState.Downloading
    }
    val missingLabel = stringResource(R.string.status_missing)
    val searchingLabel = stringResource(R.string.status_searching)
    val notFoundLabel = stringResource(R.string.status_not_found)
    val downloadedLabel = stringResource(R.string.status_downloaded)
    val failedLabel = stringResource(R.string.status_failed)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.preview_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(DesignR.string.action_back)
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onRematch) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.rematch))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + bottomPadding + 24.dp
            )
        ) {
            item(key = "meta", contentType = "meta") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = onNameChange,
                        label = { Text(stringResource(R.string.playlist_name_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.match_summary, draft.matchedCount, draft.tracks.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (activeCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = {
                                draft.matchedCount.toFloat() / draft.tracks.size.coerceAtLeast(1).toFloat()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.downloading_progress, draft.matchedCount, draft.tracks.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = onCancelDownloads) {
                                Text(stringResource(R.string.stop_downloads))
                            }
                        }
                    } else if (selectedMissingCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = { onDownloadMissing(selectedIndices) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.download_missing, selectedMissingCount))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = filterMode == 0,
                            onClick = { filterMode = 0 },
                            label = { Text(stringResource(R.string.filter_all)) }
                        )
                        FilterChip(
                            selected = filterMode == 1,
                            onClick = { filterMode = 1 },
                            label = { Text(stringResource(R.string.filter_matched)) }
                        )
                        FilterChip(
                            selected = filterMode == 2,
                            onClick = { filterMode = 2 },
                            label = { Text(stringResource(R.string.filter_missing)) }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                selectedIndices = if (allSelected) emptySet() else draft.tracks.indices.toSet()
                            }
                        ) {
                            Text(stringResource(if (allSelected) R.string.selection_clear else R.string.selection_all))
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onSave(selectedIndices) },
                            enabled = !isLoading && selectedIndices.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.save_selected_playlist, selectedIndices.size))
                        }
                        OutlinedButton(onClick = onBack) {
                            Text(stringResource(DesignR.string.action_cancel))
                        }
                    }
                }
            }

            itemsIndexed(
                items = indexedFiltered,
                key = { _, (origIdx, item) -> "${origIdx}_${item.title}_${item.artist}" },
                contentType = { _, _ -> "draft_track" }
            ) { _, (origIdx, item) ->
                val matched = item.matchedTrack
                val dlState = downloads[keyOf(item.artist, item.title)] ?: TrackDownloadState.Idle
                val isChecked = origIdx in selectedIndices
                ListItem(
                    leadingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selectedIndices = if (checked) selectedIndices + origIdx else selectedIndices - origIdx
                                }
                            )
                            ArtworkImage(
                                artworkUri = matched?.artworkUri,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    },
                    headlineContent = {
                        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = {
                        Text(
                            text = buildString {
                                append(item.artist)
                                item.durationMs?.let {
                                    if (isNotEmpty()) append(" · ")
                                    append(formatDuration(it))
                                }
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingContent = {
                        when {
                            matched != null -> {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = downloadedLabel,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            dlState is TrackDownloadState.Queued || dlState is TrackDownloadState.Searching -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(searchingLabel, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            dlState is TrackDownloadState.Downloading -> {
                                CircularProgressIndicator(
                                    progress = { dlState.progress },
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                            dlState is TrackDownloadState.NotFound -> {
                                Text(
                                    text = notFoundLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            dlState is TrackDownloadState.Failed -> {
                                Text(
                                    text = failedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            else -> {
                                IconButton(onClick = { onDownloadSingle(item) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = missingLabel,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}
