package dev.koda.player

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import dev.koda.core.designsystem.KodaTheme
import dev.koda.core.model.AppSettings
import dev.koda.core.model.AppUpdateInfo
import dev.koda.core.playback.KodaPlaybackService
import dev.koda.core.playback.PlaybackController
import dev.koda.data.importer.AppUpdateRepository
import dev.koda.data.importer.GitHubReleaseParser
import dev.koda.data.importer.TrackDownloadManager
import dev.koda.data.library.SettingsRepository
import dev.koda.feature.importer.ImportScreen
import dev.koda.feature.library.FavoritesScreen
import dev.koda.feature.library.LibraryScreen
import dev.koda.feature.player.MiniPlayerHost
import dev.koda.feature.player.NowPlayingScreen
import dev.koda.feature.playlists.PlaylistsScreen
import dev.koda.feature.settings.SettingsScreen
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class KodaApplication : Application()

private data class NavDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var appUpdateRepository: AppUpdateRepository

    @Inject
    lateinit var trackDownloadManager: TrackDownloadManager

    private val openPlayerSignal = mutableStateOf(false)
    private val sharedImportText = mutableStateOf<String?>(null)
    private val spotifyAuthCallback = mutableStateOf<Pair<String, String?>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppUpdater.cleanStaleUpdateApks(this)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        handleIntent(intent)

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            KodaTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    KodaAppShell(
                        playbackController = playbackController,
                        appUpdateRepository = appUpdateRepository,
                        trackDownloadManager = trackDownloadManager,
                        openPlayerInitially = openPlayerSignal.value,
                        onOpenPlayerConsumed = { openPlayerSignal.value = false },
                        incomingShareText = sharedImportText.value,
                        onShareTextConsumed = { sharedImportText.value = null },
                        spotifyAuthCode = spotifyAuthCallback.value?.first,
                        spotifyAuthState = spotifyAuthCallback.value?.second,
                        onSpotifyAuthCodeConsumed = { spotifyAuthCallback.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(KodaPlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerSignal.value = true
        }
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!text.isNullOrEmpty()) {
                sharedImportText.value = text
            }
        }
        val uri = intent?.data
        if (intent?.action == Intent.ACTION_VIEW &&
            uri?.scheme == "koda" &&
            uri.host == "auth" &&
            uri.path == "/spotify"
        ) {
            val code = uri.getQueryParameter("code")?.trim()
            val state = uri.getQueryParameter("state")?.trim()
            if (!code.isNullOrEmpty()) {
                spotifyAuthCallback.value = code to state
            }
        }
    }
}

@Composable
private fun KodaAppShell(
    playbackController: PlaybackController,
    appUpdateRepository: AppUpdateRepository,
    trackDownloadManager: TrackDownloadManager,
    openPlayerInitially: Boolean,
    onOpenPlayerConsumed: () -> Unit,
    incomingShareText: String?,
    onShareTextConsumed: () -> Unit,
    spotifyAuthCode: String?,
    spotifyAuthState: String?,
    onSpotifyAuthCodeConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playbackState by playbackController.state.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    var pendingPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingArtistName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }

    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableFloatStateOf(0f) }

    val upToDateMsg = stringResource(R.string.update_up_to_date)
    val updateErrorMsg = stringResource(R.string.update_check_failed)

    fun runUpdateCheck(manual: Boolean) {
        if (isCheckingUpdate) return
        scope.launch {
            isCheckingUpdate = true
            val res = appUpdateRepository.checkForUpdate(BuildConfig.VERSION_NAME)
            isCheckingUpdate = false
            res.fold(
                onSuccess = { info ->
                    if (info != null) {
                        availableUpdate = info
                        AppUpdater.showUpdateNotification(context, info)
                    } else if (manual) {
                        Toast.makeText(context, upToDateMsg, Toast.LENGTH_SHORT).show()
                    }
                },
                onFailure = {
                    if (manual) {
                        Toast.makeText(context, updateErrorMsg, Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        runUpdateCheck(manual = false)
    }

    if (openPlayerInitially && playbackState.currentTrack != null) {
        showNowPlaying = true
        onOpenPlayerConsumed()
    }
    if (!incomingShareText.isNullOrBlank() || !spotifyAuthCode.isNullOrBlank()) {
        selectedTab = 2
    }

    val destinations = listOf(
        NavDestination(R.string.nav_library, Icons.Rounded.Home, Icons.Outlined.Home),
        NavDestination(R.string.nav_favorites, Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
        NavDestination(R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search),
        NavDestination(R.string.nav_playlists, Icons.AutoMirrored.Rounded.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic),
        NavDestination(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
    )

    val hasMiniPlayer = playbackState.currentTrack != null
    val bottomChromeHeight = if (hasMiniPlayer) 156.dp else 80.dp

    Box(modifier = Modifier.fillMaxSize()) {
        BackHandler(enabled = !showNowPlaying && selectedTab != 0) {
            selectedTab = 0
        }
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(initialScale = 0.985f, animationSpec = tween(220))) togetherWith
                    fadeOut(tween(140))
            },
            label = "mainTabTransition"
        ) { tab ->
            when (tab) {
                0 -> LibraryScreen(
                    bottomPadding = bottomChromeHeight,
                    onOpenSearch = { selectedTab = 2 },
                    openArtistName = pendingArtistName,
                    onOpenArtistConsumed = { pendingArtistName = null },
                    onSearchArtist = { artist ->
                        pendingSearchQuery = artist
                        selectedTab = 2
                    }
                )
                1 -> FavoritesScreen(bottomPadding = bottomChromeHeight)
                2 -> ImportScreen(
                    bottomPadding = bottomChromeHeight,
                    incomingShareText = incomingShareText,
                    onShareTextConsumed = onShareTextConsumed,
                    initialSearchQuery = pendingSearchQuery,
                    onInitialSearchQueryConsumed = { pendingSearchQuery = null },
                    spotifyAuthCode = spotifyAuthCode,
                    spotifyAuthState = spotifyAuthState,
                    onSpotifyAuthCodeConsumed = onSpotifyAuthCodeConsumed,
                    onPlaylistSaved = { id ->
                        pendingPlaylistId = id
                        selectedTab = 3
                    }
                )
                3 -> PlaylistsScreen(
                    bottomPadding = bottomChromeHeight,
                    openPlaylistId = pendingPlaylistId,
                    onOpenPlaylistConsumed = { pendingPlaylistId = null }
                )
                4 -> SettingsScreen(
                    bottomPadding = bottomChromeHeight,
                    appVersion = BuildConfig.VERSION_NAME,
                    repoUrl = AppUpdateRepository.REPO_URL,
                    isCheckingUpdate = isCheckingUpdate,
                    onCheckForUpdates = { runUpdateCheck(manual = true) },
                    onClearDownloads = { trackDownloadManager.clearAllHistory() }
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            AnimatedVisibility(visible = hasMiniPlayer) {
                MiniPlayerHost(onExpand = { showNowPlaying = true })
            }
            NavigationBar {
                destinations.forEachIndexed { index, dest ->
                    val selected = selectedTab == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = stringResource(dest.labelRes)
                            )
                        },
                        label = { Text(stringResource(dest.labelRes)) }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showNowPlaying && playbackState.currentTrack != null,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it }
            ),
            exit = slideOutVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                targetOffsetY = { it }
            )
        ) {
            BackHandler { showNowPlaying = false }
            NowPlayingScreen(
                onDismiss = { showNowPlaying = false },
                onOpenArtist = { artist ->
                    showNowPlaying = false
                    pendingArtistName = artist
                    selectedTab = 0
                }
            )
        }

        availableUpdate?.let { info ->
            AlertDialog(
                onDismissRequest = { if (!isDownloadingUpdate) availableUpdate = null },
                title = { Text(stringResource(R.string.update_available_title, info.versionTag)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (info.changelog.isNotBlank()) {
                            Text(
                                text = info.changelog.take(500),
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.update_notification_body),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (isDownloadingUpdate) {
                            LinearProgressIndicator(
                                progress = { updateDownloadProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                },
                confirmButton = {
                    if (!info.apkDownloadUrl.isNullOrBlank()) {
                        TextButton(
                            enabled = !isDownloadingUpdate,
                            onClick = {
                                val apkUrl = info.apkDownloadUrl ?: return@TextButton
                                scope.launch {
                                    isDownloadingUpdate = true
                                    updateDownloadProgress = 0f
                                    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                                    val safeTag = GitHubReleaseParser.sanitizeVersionTag(info.versionTag)
                                    val dest = File(updatesDir, "koda-$safeTag.apk")
                                    if (dest.canonicalFile.parentFile != updatesDir.canonicalFile) {
                                        isDownloadingUpdate = false
                                        AppUpdater.openReleasePage(context, info.releaseUrl)
                                        availableUpdate = null
                                        return@launch
                                    }
                                    val res = appUpdateRepository.downloadApk(apkUrl, dest) { p ->
                                        updateDownloadProgress = p
                                    }
                                    isDownloadingUpdate = false
                                    res.fold(
                                        onSuccess = { file ->
                                            availableUpdate = null
                                            if (!AppUpdater.installApk(context, file)) {
                                                AppUpdater.openReleasePage(context, info.releaseUrl)
                                            }
                                        },
                                        onFailure = {
                                            AppUpdater.openReleasePage(context, info.releaseUrl)
                                            availableUpdate = null
                                        }
                                    )
                                }
                            }
                        ) {
                            Text(stringResource(R.string.update_download_install))
                        }
                    } else {
                        TextButton(onClick = {
                            AppUpdater.openReleasePage(context, info.releaseUrl)
                            availableUpdate = null
                        }) {
                            Text(stringResource(R.string.update_open_github))
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isDownloadingUpdate,
                        onClick = { availableUpdate = null }
                    ) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            )
        }
    }
}
