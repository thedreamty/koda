package dev.koda.data.importer

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.koda.core.database.PlaylistDao
import dev.koda.core.database.PlaylistEntity
import dev.koda.core.database.PlaylistEntryEntity
import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft
import dev.koda.core.model.Playlist
import dev.koda.core.model.RemoteServicePlaylist
import dev.koda.core.model.YandexDeviceCode
import dev.koda.data.library.LibraryRepository
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val providers: Set<@JvmSuppressWildcards ServiceImportProvider>,
    private val spotifyImportProvider: SpotifyImportProvider,
    private val yandexMusicImportProvider: YandexMusicImportProvider,
    private val dysprixImportProvider: DysprixImportProvider,
    private val youTubeAudioEngine: YouTubeAudioEngine,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val playlistDao: PlaylistDao,
    private val coverArtResolver: CoverArtResolver,
    private val httpClient: OkHttpClient
) {
    fun detectService(url: String): ImportService? {
        return providers.firstOrNull { it.canHandleUrl(url) }?.service
    }

    suspend fun fetchYandexPlaylists(login: String, token: String?): Result<List<RemoteServicePlaylist>> =
        yandexMusicImportProvider.fetchUserPlaylists(login, token)

    suspend fun requestYandexDeviceCode(clientId: String): Result<YandexDeviceCode> =
        yandexMusicImportProvider.requestDeviceCode(clientId)

    suspend fun pollYandexDeviceTokenOnce(
        clientId: String,
        clientSecret: String,
        deviceCode: String
    ): Result<String?> = yandexMusicImportProvider.pollDeviceTokenOnce(clientId, clientSecret, deviceCode)

    suspend fun previewYandexPlaylist(
        playlist: RemoteServicePlaylist,
        token: String?
    ): Result<ImportedPlaylistDraft> =
        yandexMusicImportProvider.importUserPlaylist(playlist, token).map { draft ->
            val localTracks = libraryRepository.getAllTracks()
            draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
        }

    private suspend fun <T> withSpotifyAutoRefresh(
        initialToken: String,
        call: suspend (String) -> Result<T>
    ): Result<T> {
        val first = call(initialToken)
        val msg = first.exceptionOrNull()?.message.orEmpty()
        if (first.isSuccess || (!msg.contains("401") && !msg.contains("expired", ignoreCase = true))) {
            return first
        }
        val auth = settingsRepository.serviceAuth.first()
        if (auth.spotifyClientId.isBlank() || auth.spotifyRefreshToken.isBlank()) {
            return first
        }
        val refreshed = spotifyImportProvider.refreshAccessToken(auth.spotifyClientId, auth.spotifyRefreshToken)
            .getOrNull() ?: return first
        settingsRepository.saveSpotifyAuth(
            token = refreshed.accessToken,
            clientId = auth.spotifyClientId,
            refreshToken = refreshed.refreshToken ?: auth.spotifyRefreshToken
        )
        return call(refreshed.accessToken)
    }

    suspend fun fetchSpotifyPlaylists(token: String): Result<List<RemoteServicePlaylist>> =
        withSpotifyAutoRefresh(token) { activeToken ->
            spotifyImportProvider.fetchUserPlaylists(activeToken)
        }

    suspend fun fetchDysprixPlaylists(apiKey: String): Result<List<RemoteServicePlaylist>> =
        dysprixImportProvider.fetchUserPlaylists(apiKey)

    suspend fun previewDysprixPlaylist(
        playlist: RemoteServicePlaylist,
        apiKey: String
    ): Result<ImportedPlaylistDraft> =
        dysprixImportProvider.importUserPlaylist(playlist, apiKey).map { draft ->
            val localTracks = libraryRepository.getAllTracks()
            draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
        }

    suspend fun searchYouTubeMusicPlaylists(query: String): Result<List<RemoteServicePlaylist>> =
        youTubeAudioEngine.searchYouTubeMusicPlaylists(query)

    suspend fun previewYouTubeMusicPlaylist(playlist: RemoteServicePlaylist): Result<ImportedPlaylistDraft> =
        youTubeAudioEngine.loadPlaylist(playlist.id).map { draft ->
            val localTracks = libraryRepository.getAllTracks()
            draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
        }

    suspend fun searchDysprixCatalog(query: String): List<dev.koda.core.model.OnlineSearchResult> =
        dysprixImportProvider.searchCatalog(query)

    suspend fun searchYandexCatalog(query: String): List<dev.koda.core.model.OnlineSearchResult> =
        yandexMusicImportProvider.searchCatalog(query)

    suspend fun previewSpotifyPlaylist(
        playlist: RemoteServicePlaylist,
        token: String
    ): Result<ImportedPlaylistDraft> =
        withSpotifyAutoRefresh(token) { activeToken ->
            spotifyImportProvider.importUserPlaylist(playlist, activeToken)
        }.map { draft ->
            val localTracks = libraryRepository.getAllTracks()
            draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
        }

    suspend fun exchangeSpotifyPkceCode(
        clientId: String,
        code: String,
        verifier: String
    ): Result<SpotifyAuthTokens> = spotifyImportProvider.exchangePkceCode(clientId, code, verifier)

    suspend fun refreshRemotePlaylist(playlist: Playlist): Result<Int> {
        val url = playlist.sourceUrl?.trim().orEmpty()
        if (url.isEmpty()) {
            return Result.failure(ImportException.InvalidUrl("No source URL saved for this playlist."))
        }
        val auth = settingsRepository.serviceAuth.first()
        val draftResult: Result<ImportedPlaylistDraft> = when {
            url == "koda://quick/spotify/liked" -> {
                if (auth.spotifyToken.isBlank()) {
                    Result.failure(ImportException.PrivateOrUnavailable("Add a Spotify token in Search to refresh Liked Songs."))
                } else {
                    withSpotifyAutoRefresh(auth.spotifyToken) { activeToken ->
                        spotifyImportProvider.importUserPlaylist(
                            RemoteServicePlaylist(
                                id = "spotify_liked",
                                service = ImportService.SPOTIFY,
                                title = playlist.name,
                                isLikedCollection = true
                            ),
                            activeToken
                        )
                    }
                }
            }
            url.startsWith("koda://quick/yandex/") && url.endsWith("/likes") -> {
                val owner = url.removePrefix("koda://quick/yandex/").removeSuffix("/likes")
                yandexMusicImportProvider.importUserPlaylist(
                    RemoteServicePlaylist(
                        id = "ym_likes_$owner",
                        service = ImportService.YANDEX_MUSIC,
                        title = playlist.name,
                        owner = owner,
                        kind = if (auth.yandexToken.isNotBlank()) "likes" else "3",
                        isLikedCollection = true
                    ),
                    auth.yandexToken.ifBlank { null }
                )
            }
            url == "koda://quick/dysprix/favorites" -> {
                if (auth.dysprixApiKey.isBlank()) {
                    Result.failure(ImportException.PrivateOrUnavailable("Add a Dysprix API key in Search to refresh Favorites."))
                } else {
                    dysprixImportProvider.importUserPlaylist(
                        RemoteServicePlaylist(
                            id = "dysprix_favorites",
                            service = ImportService.DYSPRIX,
                            title = playlist.name,
                            isLikedCollection = true
                        ),
                        auth.dysprixApiKey
                    )
                }
            }
            playlist.sourceService == ImportService.DYSPRIX && auth.dysprixApiKey.isNotBlank() -> {
                val id = DysprixJsonParser.parsePlaylistUrlId(url)
                if (id != null) {
                    dysprixImportProvider.importUserPlaylist(
                        RemoteServicePlaylist(
                            id = id,
                            service = ImportService.DYSPRIX,
                            title = playlist.name
                        ),
                        auth.dysprixApiKey
                    )
                } else {
                    previewFromUrl(url)
                }
            }
            playlist.sourceService == ImportService.SPOTIFY && auth.spotifyToken.isNotBlank() -> {
                val ref = SpotifyPlaylistParser.parseUrl(url)
                if (ref != null && ref.type == "playlist") {
                    withSpotifyAutoRefresh(auth.spotifyToken) { activeToken ->
                        spotifyImportProvider.importUserPlaylist(
                            RemoteServicePlaylist(
                                id = ref.id,
                                service = ImportService.SPOTIFY,
                                title = playlist.name
                            ),
                            activeToken
                        )
                    }
                } else {
                    previewFromUrl(url)
                }
            }
            playlist.sourceService == ImportService.YANDEX_MUSIC && auth.yandexToken.isNotBlank() -> {
                val ref = YandexMusicParser.parseUrl(url)
                if (ref is YandexResourceRef.UserPlaylist) {
                    yandexMusicImportProvider.importUserPlaylist(
                        RemoteServicePlaylist(
                            id = "ym_${ref.owner}_${ref.kind}",
                            service = ImportService.YANDEX_MUSIC,
                            title = playlist.name,
                            owner = ref.owner,
                            kind = ref.kind
                        ),
                        auth.yandexToken
                    )
                } else {
                    previewFromUrl(url)
                }
            }
            else -> previewFromUrl(url)
        }

        return draftResult.map { draft ->
            val existingEntries = playlistDao.getEntriesForPlaylist(playlist.id)
            val existingKeys = existingEntries.map { ew ->
                val t = ew.track?.title ?: ew.entry.externalTitle.orEmpty()
                val a = ew.track?.artist ?: ew.entry.externalArtist.orEmpty()
                "${TrackMatcher.normalize(a)}|${TrackMatcher.normalize(t)}"
            }.toMutableSet()

            val newTracks = draft.tracks.filter { item ->
                val k = "${TrackMatcher.normalize(item.artist)}|${TrackMatcher.normalize(item.title)}"
                k != "|" && existingKeys.add(k)
            }
            if (newTracks.isEmpty()) return@map 0

            val localTracks = libraryRepository.getAllTracks()
            val matched = TrackMatcher.matchAll(newTracks, localTracks)
            val toInsert = matched.mapIndexed { idx, trackDraft ->
                PlaylistEntryEntity(
                    playlistId = playlist.id,
                    position = idx,
                    trackId = trackDraft.matchedTrack?.id,
                    externalTitle = trackDraft.title,
                    externalArtist = trackDraft.artist,
                    externalAlbum = trackDraft.album,
                    externalDurationMs = trackDraft.durationMs
                )
            }
            playlistDao.prependEntries(playlist.id, toInsert)
            toInsert.size
        }
    }

    suspend fun previewFromUrl(url: String): Result<ImportedPlaylistDraft> {
        val provider = providers.firstOrNull { it.canHandleUrl(url) }
            ?: return Result.failure(
                ImportException.InvalidUrl("Paste a public Spotify, Yandex Music, or YouTube playlist link.")
            )
        return provider.importFromUrl(url).map { draft ->
            val localTracks = libraryRepository.getAllTracks()
            draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
        }
    }

    suspend fun previewFromPlainText(text: String, title: String = "Imported list"): Result<ImportedPlaylistDraft> {
        return LocalPlaylistFileParser.parsePlainTextList(text, title).map { draft ->
            val localTracks = libraryRepository.getAllTracks()
            draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
        }
    }

    suspend fun previewFromFile(uri: Uri): Result<ImportedPlaylistDraft> =
        withContext(Dispatchers.IO) {
            val fileName = DocumentFile.fromSingleUri(context, uri)?.name ?: uri.lastPathSegment ?: "playlist.m3u8"
            val content = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > MAX_PLAYLIST_FILE_BYTES) {
                            return@withContext Result.failure(
                                ImportException.UnsupportedFormat("Playlist file is too large (max 10 MB).")
                            )
                        }
                        out.write(buf, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: return@withContext Result.failure(
                    ImportException.UnsupportedFormat("Could not open file.")
                )
            } catch (e: Exception) {
                return@withContext Result.failure(
                    ImportException.UnsupportedFormat("Could not read file.", e)
                )
            }
            LocalPlaylistFileParser.parse(fileName, content).map { draft ->
                val localTracks = libraryRepository.getAllTracks()
                draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
            }
        }

    suspend fun rematchDraft(draft: ImportedPlaylistDraft): ImportedPlaylistDraft {
        val localTracks = libraryRepository.getAllTracks()
        return draft.copy(tracks = TrackMatcher.matchAll(draft.tracks, localTracks))
    }

    suspend fun saveImportedPlaylist(name: String, draft: ImportedPlaylistDraft): Long {
        val safeCoverUri = sanitizeAndCacheCoverUrl(draft.coverUrl)
        val playlistEntity = PlaylistEntity(
            name = name.trim().ifEmpty { draft.name },
            sourceService = draft.service.name,
            sourceUrl = draft.sourceUrl,
            coverUri = safeCoverUri,
            createdAtMs = System.currentTimeMillis()
        )
        val entries = draft.tracks.mapIndexed { index, trackDraft ->
            PlaylistEntryEntity(
                playlistId = 0L,
                position = index,
                trackId = trackDraft.matchedTrack?.id,
                externalTitle = trackDraft.title,
                externalArtist = trackDraft.artist,
                externalAlbum = trackDraft.album,
                externalDurationMs = trackDraft.durationMs
            )
        }
        return playlistDao.createPlaylistWithEntries(playlistEntity, entries)
    }

    /**
     * Avoid persisting API keys or tokens embedded in query strings inside SQLite.
     * Sensitive HTTPS cover URLs are downloaded locally (capped at 5 MB); if download fails,
     * query secrets are stripped before saving.
     */
    private suspend fun sanitizeAndCacheCoverUrl(rawUrl: String?): String? =
        withContext(Dispatchers.IO) {
            val url = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext null
            val hasSecretQuery = url.contains("api_key=", ignoreCase = true) ||
                url.contains("token=", ignoreCase = true) ||
                url.contains("access_token=", ignoreCase = true)
            val saveLocally = settingsRepository.settings.first().saveArtworkLocally
            val shouldDownload = hasSecretQuery || (saveLocally && url.startsWith("https://", ignoreCase = true))
            if (!shouldDownload) return@withContext url
            if (url.startsWith("https://", ignoreCase = true)) {
                val cached = runCatching {
                    val bytes = if (hasSecretQuery) {
                        val req = Request.Builder().url(url).build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use null
                            val body = resp.body ?: return@use null
                            if (body.contentLength() > MAX_COVER_BYTES) return@use null
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8 * 1024)
                            var total = 0
                            body.byteStream().use { input ->
                                while (true) {
                                    val read = input.read(buf)
                                    if (read < 0) break
                                    total += read
                                    if (total > MAX_COVER_BYTES) return@use null
                                    out.write(buf, 0, read)
                                }
                            }
                            out.toByteArray().takeIf { it.isNotEmpty() }
                        }
                    } else {
                        coverArtResolver.downloadBytes(url)?.takeIf { it.size <= MAX_COVER_BYTES }
                    }
                    if (bytes == null || bytes.isEmpty()) return@runCatching null
                    val dir = File(context.filesDir, "covers").apply { mkdirs() }
                    val hash = MessageDigest.getInstance("SHA-256")
                        .digest(url.substringBefore('?').toByteArray(Charsets.UTF_8))
                        .take(12)
                        .joinToString("") { "%02x".format(it) }
                    val file = File(dir, "pl_$hash.img")
                    file.writeBytes(bytes)
                    Uri.fromFile(file).toString()
                }.getOrNull()
                if (cached != null) return@withContext cached
            }
            if (hasSecretQuery) url.substringBefore('?') else url
        }

    companion object {
        private const val MAX_PLAYLIST_FILE_BYTES = 10 * 1024 * 1024
        private const val MAX_COVER_BYTES = 5 * 1024 * 1024
    }

    suspend fun exportPlaylistToUri(playlistId: Long, playlistName: String, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val entries = libraryRepository.getPlaylistEntries(playlistId)
                val text = M3uExporter.export(playlistName, entries)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
                    ?: return@withContext Result.failure(Exception("Cannot open destination."))
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}

@Module
@InstallIn(SingletonComponent::class)
object ImporterModule {
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Provides
    @IntoSet
    fun provideSpotifyImporter(impl: SpotifyImportProvider): ServiceImportProvider = impl

    @Provides
    @IntoSet
    fun provideYandexImporter(impl: YandexMusicImportProvider): ServiceImportProvider = impl

    @Provides
    @IntoSet
    fun provideYouTubeImporter(impl: YouTubePlaylistImportProvider): ServiceImportProvider = impl

    @Provides
    @IntoSet
    fun provideDysprixImporter(impl: DysprixImportProvider): ServiceImportProvider = impl
}
