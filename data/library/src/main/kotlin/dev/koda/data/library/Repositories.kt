package dev.koda.data.library

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.database.PlaylistDao
import dev.koda.core.database.PlaylistEntity
import dev.koda.core.database.PlaylistEntryEntity
import dev.koda.core.database.TrackDao
import dev.koda.core.database.TrackEntity
import dev.koda.core.database.WatchedFolderDao
import dev.koda.core.database.toDomain
import dev.koda.core.model.Album
import dev.koda.core.model.AppSettings
import dev.koda.core.model.Artist
import dev.koda.core.model.CustomTranslationProvider
import dev.koda.core.model.FolderSummary
import dev.koda.core.model.LyricsTranslationDisplayMode
import dev.koda.core.model.LyricsTranslationEngine
import dev.koda.core.model.Playlist
import dev.koda.core.model.PlaylistEntry
import dev.koda.core.model.ThemeMode
import dev.koda.core.model.Track
import dev.koda.core.model.TrackSource
import dev.koda.core.model.WatchedFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "koda_settings")

data class ServiceAuthConfig(
    val yandexLogin: String = "",
    val yandexToken: String = "",
    val yandexClientId: String = "",
    val yandexClientSecret: String = "",
    val spotifyToken: String = "",
    val spotifyClientId: String = "",
    val spotifyRefreshToken: String = "",
    val dysprixApiKey: String = "",
    val discordToken: String = "",
    val discordUsername: String = "",
    val discordSuperProperties: String = "",
    val discordUserAgent: String = "",
    val discordCookies: String = "",
    val translationApiKey: String = ""
)

data class EqSavedConfig(
    val enabled: Boolean = false,
    val presetId: Int = 0,
    val bandLevelsMb: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0
)

data class DuplicateCleanupResult(
    val removedCount: Int,
    val pendingDeleteUris: List<Uri> = emptyList(),
    val pendingNewDeleteCount: Int = 0
)

internal fun isArtworkUriValid(uriStr: String?): Boolean {
    if (uriStr.isNullOrBlank()) return false
    return if (uriStr.startsWith("file://", ignoreCase = true)) {
        val path = runCatching { Uri.parse(uriStr).path }.getOrNull()
            ?: uriStr.removePrefix("file://")
        path.isNotBlank() && File(path).let { it.isFile && it.length() > 0L }
    } else {
        true
    }
}

internal fun mergeScannedTrackWithExisting(
    scanned: TrackEntity,
    existing: TrackEntity?,
    isValidArt: (String?) -> Boolean = ::isArtworkUriValid
): TrackEntity {
    if (existing == null) return scanned
    val preservedArt = existing.artworkUri?.takeIf(isValidArt) ?: scanned.artworkUri
    val preservedTitle = existing.title.takeIf { it.isNotBlank() && it != "Unknown" } ?: scanned.title
    val preservedArtist = existing.artist.takeIf { it.isNotBlank() && it != "Unknown artist" } ?: scanned.artist
    val preservedAlbum = existing.album.ifBlank { scanned.album }
    val preservedAlbumId = if (existing.album.isNotBlank()) existing.albumId else scanned.albumId
    val preservedDateAdded = if (existing.dateAddedSec > 0L) existing.dateAddedSec else scanned.dateAddedSec
    return scanned.copy(
        title = preservedTitle,
        artist = preservedArtist,
        album = preservedAlbum,
        albumId = preservedAlbumId,
        artworkUri = preservedArt,
        dateAddedSec = preservedDateAdded
    )
}

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenCipher: SecureTokenCipher
) {
    private object Keys {
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val artworkTint = booleanPreferencesKey("artwork_tint")
        val minTrackDurationSec = intPreferencesKey("min_track_duration_sec")
        val gaplessPlayback = booleanPreferencesKey("gapless_playback")
        val highAudioQuality = booleanPreferencesKey("high_audio_quality")
        val visualizerEnabled = booleanPreferencesKey("visualizer_enabled")
        val saveArtworkLocally = booleanPreferencesKey("save_artwork_locally")
        val wordByWordLyrics = booleanPreferencesKey("word_by_word_lyrics")
        val discordRpcEnabled = booleanPreferencesKey("discord_rpc_enabled")
        val lyricsTranslationEngine = stringPreferencesKey("lyrics_translation_engine")
        val lyricsTranslationTargetLang = stringPreferencesKey("lyrics_translation_target_lang")
        val lyricsTranslationDisplayMode = stringPreferencesKey("lyrics_translation_display_mode")
        val customTranslationProvider = stringPreferencesKey("custom_translation_provider")
        val translationApiKey = stringPreferencesKey("translation_api_key")
        val discordToken = stringPreferencesKey("discord_token")
        val discordUsername = stringPreferencesKey("discord_username")
        val discordSuperProperties = stringPreferencesKey("discord_super_properties")
        val discordUserAgent = stringPreferencesKey("discord_user_agent")
        val discordCookies = stringPreferencesKey("discord_cookies")
        val yandexLogin = stringPreferencesKey("yandex_login")
        val yandexToken = stringPreferencesKey("yandex_token")
        val yandexClientId = stringPreferencesKey("yandex_client_id")
        val yandexClientSecret = stringPreferencesKey("yandex_client_secret")
        val spotifyToken = stringPreferencesKey("spotify_token")
        val spotifyClientId = stringPreferencesKey("spotify_client_id")
        val spotifyRefreshToken = stringPreferencesKey("spotify_refresh_token")
        val dysprixApiKey = stringPreferencesKey("dysprix_api_key")
        val eqEnabled = booleanPreferencesKey("eq_enabled")
        val eqPresetId = intPreferencesKey("eq_preset_id")
        val eqBandLevels = stringPreferencesKey("eq_band_levels")
        val eqBassBoost = intPreferencesKey("eq_bass_boost")
        val autoScanSuppressed = booleanPreferencesKey("auto_scan_suppressed")
    }

    val isAutoScanSuppressed: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.autoScanSuppressed] ?: false
    }

    suspend fun setAutoScanSuppressed(suppressed: Boolean) {
        context.settingsDataStore.edit { it[Keys.autoScanSuppressed] = suppressed }
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.themeMode]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[Keys.dynamicColor] ?: true,
            artworkTint = prefs[Keys.artworkTint] ?: true,
            minTrackDurationSec = prefs[Keys.minTrackDurationSec] ?: 10,
            gaplessPlayback = prefs[Keys.gaplessPlayback] ?: true,
            highAudioQuality = prefs[Keys.highAudioQuality] ?: true,
            visualizerEnabled = prefs[Keys.visualizerEnabled] ?: false,
            saveArtworkLocally = prefs[Keys.saveArtworkLocally] ?: true,
            wordByWordLyrics = prefs[Keys.wordByWordLyrics] ?: true,
            discordRpcEnabled = prefs[Keys.discordRpcEnabled] ?: false,
            lyricsTranslationEngine = prefs[Keys.lyricsTranslationEngine]
                ?.let { runCatching { LyricsTranslationEngine.valueOf(it) }.getOrNull() }
                ?: LyricsTranslationEngine.ONLINE,
            lyricsTranslationTargetLang = prefs[Keys.lyricsTranslationTargetLang].orEmpty().ifBlank { "auto" },
            lyricsTranslationDisplayMode = prefs[Keys.lyricsTranslationDisplayMode]
                ?.let { runCatching { LyricsTranslationDisplayMode.valueOf(it) }.getOrNull() }
                ?: LyricsTranslationDisplayMode.BILINGUAL,
            customTranslationProvider = prefs[Keys.customTranslationProvider]
                ?.let { runCatching { CustomTranslationProvider.valueOf(it) }.getOrNull() }
                ?: CustomTranslationProvider.DEEPL
        )
    }

    val serviceAuth: Flow<ServiceAuthConfig> = context.settingsDataStore.data.map { prefs ->
        ServiceAuthConfig(
            yandexLogin = prefs[Keys.yandexLogin].orEmpty(),
            yandexToken = tokenCipher.decrypt(prefs[Keys.yandexToken]),
            yandexClientId = prefs[Keys.yandexClientId].orEmpty(),
            yandexClientSecret = tokenCipher.decrypt(prefs[Keys.yandexClientSecret]),
            spotifyToken = tokenCipher.decrypt(prefs[Keys.spotifyToken]),
            spotifyClientId = prefs[Keys.spotifyClientId].orEmpty(),
            spotifyRefreshToken = tokenCipher.decrypt(prefs[Keys.spotifyRefreshToken]),
            dysprixApiKey = tokenCipher.decrypt(prefs[Keys.dysprixApiKey]),
            discordToken = tokenCipher.decrypt(prefs[Keys.discordToken]),
            discordUsername = prefs[Keys.discordUsername].orEmpty(),
            discordSuperProperties = prefs[Keys.discordSuperProperties].orEmpty(),
            discordUserAgent = prefs[Keys.discordUserAgent].orEmpty(),
            discordCookies = tokenCipher.decrypt(prefs[Keys.discordCookies]),
            translationApiKey = tokenCipher.decrypt(prefs[Keys.translationApiKey])
        )
    }

    suspend fun saveYandexDeviceClient(clientId: String, clientSecret: String) {
        context.settingsDataStore.edit {
            it[Keys.yandexClientId] = clientId.trim()
            it[Keys.yandexClientSecret] = tokenCipher.encrypt(clientSecret.trim())
        }
    }

    val eqConfig: Flow<EqSavedConfig> = context.settingsDataStore.data.map { prefs ->
        val parsedBands = prefs[Keys.eqBandLevels].orEmpty()
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
        EqSavedConfig(
            enabled = prefs[Keys.eqEnabled] ?: false,
            presetId = prefs[Keys.eqPresetId] ?: 0,
            bandLevelsMb = parsedBands,
            bassBoostStrength = prefs[Keys.eqBassBoost] ?: 0
        )
    }

    suspend fun saveEqConfig(config: EqSavedConfig) {
        context.settingsDataStore.edit {
            it[Keys.eqEnabled] = config.enabled
            it[Keys.eqPresetId] = config.presetId
            it[Keys.eqBandLevels] = config.bandLevelsMb.joinToString(",")
            it[Keys.eqBassBoost] = config.bassBoostStrength.coerceIn(0, 1000)
        }
    }

    suspend fun saveYandexAuth(login: String, token: String) {
        context.settingsDataStore.edit {
            it[Keys.yandexLogin] = login.trim()
            it[Keys.yandexToken] = tokenCipher.encrypt(token.trim())
        }
    }

    suspend fun saveSpotifyAuth(token: String, clientId: String, refreshToken: String? = null) {
        context.settingsDataStore.edit {
            it[Keys.spotifyToken] = tokenCipher.encrypt(token.trim())
            it[Keys.spotifyClientId] = clientId.trim()
            if (refreshToken != null) {
                it[Keys.spotifyRefreshToken] = tokenCipher.encrypt(refreshToken.trim())
            }
        }
    }

    suspend fun saveDysprixAuth(apiKey: String) {
        context.settingsDataStore.edit {
            it[Keys.dysprixApiKey] = tokenCipher.encrypt(apiKey.trim())
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.themeMode] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.dynamicColor] = enabled }
    }

    suspend fun setArtworkTint(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.artworkTint] = enabled }
    }

    suspend fun setMinTrackDurationSec(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.minTrackDurationSec] = seconds.coerceAtLeast(0) }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.gaplessPlayback] = enabled }
    }

    suspend fun setHighAudioQuality(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.highAudioQuality] = enabled }
    }

    suspend fun setVisualizerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.visualizerEnabled] = enabled }
    }

    suspend fun setSaveArtworkLocally(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.saveArtworkLocally] = enabled }
    }

    suspend fun setWordByWordLyrics(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.wordByWordLyrics] = enabled }
    }

    suspend fun setDiscordRpcEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.discordRpcEnabled] = enabled }
    }

    suspend fun setLyricsTranslationEngine(engine: LyricsTranslationEngine) {
        context.settingsDataStore.edit { it[Keys.lyricsTranslationEngine] = engine.name }
    }

    suspend fun setLyricsTranslationTargetLang(langCode: String) {
        context.settingsDataStore.edit { it[Keys.lyricsTranslationTargetLang] = langCode.trim().ifBlank { "auto" } }
    }

    suspend fun setLyricsTranslationDisplayMode(mode: LyricsTranslationDisplayMode) {
        context.settingsDataStore.edit { it[Keys.lyricsTranslationDisplayMode] = mode.name }
    }

    suspend fun setCustomTranslationProvider(provider: CustomTranslationProvider) {
        context.settingsDataStore.edit { it[Keys.customTranslationProvider] = provider.name }
    }

    suspend fun saveTranslationApiKey(apiKey: String) {
        context.settingsDataStore.edit {
            val trimmed = apiKey.trim()
            if (trimmed.isEmpty()) {
                it.remove(Keys.translationApiKey)
            } else {
                it[Keys.translationApiKey] = tokenCipher.encrypt(trimmed)
            }
        }
    }

    suspend fun saveDiscordAuth(
        token: String,
        username: String,
        superProperties: String = "",
        userAgent: String = "",
        cookies: String = ""
    ) {
        context.settingsDataStore.edit {
            it[Keys.discordToken] = tokenCipher.encrypt(token.trim())
            it[Keys.discordUsername] = username.trim()
            if (superProperties.isNotBlank()) it[Keys.discordSuperProperties] = superProperties.trim()
            if (userAgent.isNotBlank()) it[Keys.discordUserAgent] = userAgent.trim()
            if (cookies.isNotBlank()) it[Keys.discordCookies] = tokenCipher.encrypt(cookies.trim())
        }
    }

    suspend fun updateDiscordUsername(username: String) {
        val clean = username.trim()
        if (clean.isNotEmpty()) {
            context.settingsDataStore.edit { it[Keys.discordUsername] = clean }
        }
    }

    suspend fun clearDiscordAuth() {
        context.settingsDataStore.edit {
            it.remove(Keys.discordToken)
            it.remove(Keys.discordUsername)
            it.remove(Keys.discordSuperProperties)
            it.remove(Keys.discordUserAgent)
            it.remove(Keys.discordCookies)
            it[Keys.discordRpcEnabled] = false
        }
    }

    suspend fun restoreSettings(settings: AppSettings) {
        context.settingsDataStore.edit {
            it[Keys.themeMode] = settings.themeMode.name
            it[Keys.dynamicColor] = settings.dynamicColor
            it[Keys.artworkTint] = settings.artworkTint
            it[Keys.minTrackDurationSec] = settings.minTrackDurationSec.coerceAtLeast(0)
            it[Keys.gaplessPlayback] = settings.gaplessPlayback
            it[Keys.highAudioQuality] = settings.highAudioQuality
            it[Keys.visualizerEnabled] = settings.visualizerEnabled
            it[Keys.saveArtworkLocally] = settings.saveArtworkLocally
            it[Keys.wordByWordLyrics] = settings.wordByWordLyrics
            it[Keys.discordRpcEnabled] = settings.discordRpcEnabled
            it[Keys.lyricsTranslationEngine] = settings.lyricsTranslationEngine.name
            it[Keys.lyricsTranslationTargetLang] = settings.lyricsTranslationTargetLang
            it[Keys.lyricsTranslationDisplayMode] = settings.lyricsTranslationDisplayMode.name
            it[Keys.customTranslationProvider] = settings.customTranslationProvider.name
        }
    }

    suspend fun resetAll() {
        context.settingsDataStore.edit { it.clear() }
    }
}

@Singleton
class LibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val watchedFolderDao: WatchedFolderDao,
    private val mediaStoreScanner: MediaStoreScanner,
    private val safAudioImporter: SafAudioImporter,
    private val settingsRepository: SettingsRepository
) {
    fun observeTracks(): Flow<List<Track>> =
        trackDao.observeAllTracks().map { list -> list.map { it.toDomain() } }

    suspend fun getAllTracks(): List<Track> = trackDao.getAllTracks().map { it.toDomain() }

    suspend fun findTrackByUri(uri: String): Track? = trackDao.findByUri(uri)?.toDomain()

    suspend fun recordTrackPlay(uri: String) {
        if (uri.isBlank()) return
        trackDao.recordPlayByUri(uri, System.currentTimeMillis())
    }

    fun observeAlbums(): Flow<List<Album>> = observeTracks().map { tracks ->
        tracks.groupBy { t ->
            val albKey = t.album.ifBlank { t.title }.trim().lowercase()
            val artKey = AudioMetadataSanitizer.primaryArtistName(t.artist).lowercase()
            "$albKey|$artKey"
        }
            .values
            .map { group ->
                val first = group.first()
                val preferredArt = group.mapNotNull { it.artworkUri }
                    .firstOrNull { it.startsWith("file://") || it.startsWith("http") }
                    ?: group.firstNotNullOfOrNull { it.artworkUri }
                Album(
                    id = first.albumId,
                    title = first.album.ifBlank { first.title },
                    artist = AudioMetadataSanitizer.primaryArtistName(first.artist).ifBlank { first.artist },
                    artworkUri = preferredArt,
                    trackCount = group.size,
                    year = group.maxOfOrNull { it.year } ?: 0
                )
            }
            .sortedBy { it.title.lowercase() }
    }

    suspend fun updateAlbumArtwork(
        albumTitle: String,
        artist: String,
        coverBytes: ByteArray?,
        remoteUrl: String? = null
    ): String? {
        val normAlbum = albumTitle.trim().lowercase()
        val normArtist = AudioMetadataSanitizer.primaryArtistName(artist).lowercase()
        val saveLocally = settingsRepository.settings.first().saveArtworkLocally
        val savedUri = if (saveLocally && coverBytes != null && coverBytes.isNotEmpty()) {
            safAudioImporter.saveCoverBytes("album_${normAlbum}_$normArtist", coverBytes, persistent = true)
        } else if (!remoteUrl.isNullOrBlank()) {
            remoteUrl
        } else if (coverBytes != null && coverBytes.isNotEmpty()) {
            safAudioImporter.saveCoverBytes("album_${normAlbum}_$normArtist", coverBytes, persistent = saveLocally)
        } else {
            null
        } ?: return null
        val matching = trackDao.getAllTracks().filter { entity ->
            entity.album.trim().lowercase() == normAlbum &&
                AudioMetadataSanitizer.primaryArtistName(entity.artist).lowercase() == normArtist &&
                entity.artworkUri.isNullOrBlank()
        }
        matching.forEach { entity ->
            trackDao.updateArtwork(entity.id, savedUri)
        }
        return savedUri
    }

    suspend fun propagateAlbumArtwork(albumTitle: String, artist: String, artworkUri: String) {
        if (albumTitle.isBlank() || artworkUri.isBlank()) return
        val normAlbum = albumTitle.trim().lowercase()
        val normArtist = AudioMetadataSanitizer.primaryArtistName(artist).lowercase()
        trackDao.getAllTracks().filter { entity ->
            entity.album.trim().lowercase() == normAlbum &&
                AudioMetadataSanitizer.primaryArtistName(entity.artist).lowercase() == normArtist &&
                entity.artworkUri.isNullOrBlank()
        }.forEach { entity ->
            trackDao.updateArtwork(entity.id, artworkUri)
        }
    }

    fun observeArtists(): Flow<List<Artist>> = observeTracks().map { tracks ->
        tracks.groupBy { it.artist }
            .entries
            .map { (name, group) ->
                Artist(
                    name = name,
                    albumCount = group.map { it.album.ifBlank { it.title } }.distinct().size,
                    trackCount = group.size,
                    artworkUri = group.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun observeFolders(): Flow<List<FolderSummary>> = observeTracks().map { tracks ->
        tracks.groupBy { it.folderName.ifBlank { "Music" } }
            .entries
            .map { (name, group) ->
                FolderSummary(
                    name = name,
                    path = group.firstNotNullOfOrNull { it.filePath?.substringBeforeLast('/') } ?: name,
                    trackCount = group.size
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun observeWatchedFolders(): Flow<List<WatchedFolder>> =
        watchedFolderDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observePlaylists(): Flow<List<Playlist>> =
        combine(
            playlistDao.observePlaylistsWithCounts(),
            playlistDao.observePlaylistArtworks()
        ) { playlists, artworks ->
            val coverMap = artworks.groupBy { it.playlistId }
                .mapValues { (_, items) -> items.map { it.artworkUri }.distinct().take(4) }
            playlists.map { tuple ->
                tuple.toDomain().copy(
                    previewCovers = coverMap[tuple.id].orEmpty()
                )
            }
        }

    fun observePlaylist(id: Long): Flow<Playlist?> =
        observePlaylists().map { list -> list.find { it.id == id } }

    fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntry>> =
        playlistDao.observeEntriesForPlaylist(playlistId).map { list -> list.map { it.toDomain() } }

    suspend fun getPlaylistEntries(playlistId: Long): List<PlaylistEntry> =
        playlistDao.getEntriesForPlaylist(playlistId).map { it.toDomain() }

    fun trackDedupKey(title: String, artist: String, filePath: String? = null): String {
        val cleanTitle = AudioMetadataSanitizer.stripDuplicateCopySuffix(title, filePath)
        val normTitle = cleanTitle.lowercase().replace('ё', 'е').replace(Regex("""[^\p{L}\p{N}]"""), "")
        val normArtist = artist.lowercase().replace('ё', 'е').replace(Regex("""[^\p{L}\p{N}]"""), "")
        return "$normArtist|$normTitle"
    }

    suspend fun findDuplicateTrack(title: String, artist: String, durationMs: Long?): Track? {
        val key = trackDedupKey(title, artist)
        if (key == "|") return null
        val all = getAllTracks()
        return all.firstOrNull { existing ->
            trackDedupKey(existing.title, existing.artist, existing.filePath) == key && (
                durationMs == null || durationMs <= 0L || existing.durationMs <= 0L ||
                    abs(existing.durationMs - durationMs) <= 8_000L
                )
        }
    }

    suspend fun isAutoScanSuppressed(): Boolean = settingsRepository.isAutoScanSuppressed.first()

    suspend fun clearAutoScanSuppression() {
        settingsRepository.setAutoScanSuppressed(false)
    }

    suspend fun syncMediaStore(): Int {
        settingsRepository.setAutoScanSuppressed(false)
        val minDuration = settingsRepository.settings.first().minTrackDurationSec
        val scanned = mediaStoreScanner.scan(minDuration)
        if (scanned.isEmpty()) {
            trackDao.deleteAllBySource(TrackSource.MEDIA_STORE.name)
        } else {
            val existingAll = trackDao.getAllTracks()
            val existingByUri = existingAll.associateBy { it.uri }
            val downloadedUris = existingAll
                .filter { it.source == TrackSource.DOWNLOADED.name }
                .map { it.uri }
                .toSet()
            val existingNonMediaKeys = existingAll
                .filter { it.source != TrackSource.MEDIA_STORE.name }
                .map { trackDedupKey(it.title, it.artist, it.filePath) }
                .toSet()

            val seenKeys = existingNonMediaKeys.toMutableSet()
            val orderedScanned = scanned.sortedBy { entity ->
                if (AudioMetadataSanitizer.hasCopySuffix(entity.filePath ?: entity.title)) 1 else 0
            }
            val toUpsert = orderedScanned.mapNotNull { entity ->
                if (entity.uri in downloadedUris) return@mapNotNull null
                val merged = mergeScannedTrackWithExisting(entity, existingByUri[entity.uri])
                val k = trackDedupKey(merged.title, merged.artist, merged.filePath)
                if (k != "|" && !seenKeys.add(k)) {
                    null
                } else {
                    merged
                }
            }
            if (toUpsert.isNotEmpty()) {
                trackDao.upsertPreservingIds(toUpsert)
            }
            trackDao.deleteBySourceNotInUris(
                source = TrackSource.MEDIA_STORE.name,
                keepUris = scanned.map { it.uri }
            )
        }
        return scanned.size
    }

    suspend fun importDownloadedTrack(
        uri: Uri,
        title: String,
        artist: String,
        album: String?,
        fallbackDurationMs: Long?,
        coverBytes: ByteArray?,
        lyrics: String? = null,
        persistCoverLocally: Boolean = true,
        remoteArtworkUrl: String? = null
    ): Track? {
        val entity = safAudioImporter.extractDownloadedTrack(
            uri = uri,
            title = title,
            artist = artist,
            album = album,
            fallbackDurationMs = fallbackDurationMs,
            coverBytes = coverBytes,
            lyrics = lyrics,
            persistCoverLocally = persistCoverLocally,
            remoteArtworkUrl = remoteArtworkUrl
        ) ?: return null
        val resolvedEntity = if (entity.artworkUri.isNullOrBlank() && entity.album.isNotBlank()) {
            val normAlb = entity.album.trim().lowercase()
            val normArt = AudioMetadataSanitizer.primaryArtistName(entity.artist).lowercase()
            val siblingArt = trackDao.getAllTracks().firstOrNull { other ->
                other.album.trim().lowercase() == normAlb &&
                    AudioMetadataSanitizer.primaryArtistName(other.artist).lowercase() == normArt &&
                    !other.artworkUri.isNullOrBlank()
            }?.artworkUri
            if (siblingArt != null) entity.copy(artworkUri = siblingArt) else entity
        } else entity
        trackDao.upsertPreservingIds(listOf(resolvedEntity))
        val artToPropagate = resolvedEntity.artworkUri
        if (!artToPropagate.isNullOrBlank() && resolvedEntity.album.isNotBlank()) {
            propagateAlbumArtwork(resolvedEntity.album, resolvedEntity.artist, artToPropagate)
        }
        return trackDao.findByUri(resolvedEntity.uri)?.toDomain()
    }

    suspend fun importLocalFiles(uris: List<Uri>): List<Track> {
        val imported = safAudioImporter.importFiles(uris)
        val existingKeys = trackDao.getAllTracks().map { trackDedupKey(it.title, it.artist) }.toMutableSet()
        val deduped = imported.filter { entity ->
            val k = trackDedupKey(entity.title, entity.artist)
            k == "|" || existingKeys.add(k)
        }
        if (deduped.isNotEmpty()) {
            trackDao.upsertPreservingIds(deduped)
        }
        return imported.mapNotNull { trackDao.findByUri(it.uri)?.toDomain() }
    }

    suspend fun importLocalFolder(treeUri: Uri): Int {
        val (folder, tracks) = safAudioImporter.importFolder(treeUri)
        watchedFolderDao.upsert(folder)
        val existingKeys = trackDao.getAllTracks().map { trackDedupKey(it.title, it.artist) }.toMutableSet()
        val deduped = tracks.filter { entity ->
            val k = trackDedupKey(entity.title, entity.artist)
            k == "|" || existingKeys.add(k)
        }
        if (deduped.isNotEmpty()) {
            trackDao.upsertPreservingIds(deduped)
        }
        return deduped.size
    }

    suspend fun rescanWatchedFolders(): Int {
        val folders = watchedFolderDao.getAll()
        val tracks = safAudioImporter.scanSavedFolders(folders)
        if (tracks.isEmpty()) {
            trackDao.deleteAllBySource(TrackSource.LOCAL_FOLDER.name)
        } else {
            val existingByUri = trackDao.getAllTracks().associateBy { it.uri }
            val merged = tracks.map { entity ->
                mergeScannedTrackWithExisting(entity, existingByUri[entity.uri])
            }
            trackDao.upsertPreservingIds(merged)
            trackDao.deleteBySourceNotInUris(
                source = TrackSource.LOCAL_FOLDER.name,
                keepUris = tracks.map { it.uri }
            )
        }
        return tracks.size
    }

    suspend fun removeWatchedFolder(treeUri: String) {
        safAudioImporter.releaseFolderPermission(treeUri)
        watchedFolderDao.delete(treeUri)
        rescanWatchedFolders()
    }

    suspend fun createPlaylist(name: String): Long {
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                sourceService = null,
                sourceUrl = null,
                coverUri = null,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun renamePlaylist(id: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            playlistDao.updatePlaylistName(id, trimmed)
        }
    }

    suspend fun deletePlaylist(id: Long) {
        playlistDao.deletePlaylist(id)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
        if (playlistDao.countTrackInPlaylist(playlistId, track.id) > 0) return
        playlistDao.prependEntries(
            playlistId = playlistId,
            entries = listOf(
                PlaylistEntryEntity(
                    playlistId = playlistId,
                    position = 0,
                    trackId = track.id,
                    externalTitle = track.title,
                    externalArtist = track.artist,
                    externalAlbum = track.album,
                    externalDurationMs = track.durationMs
                )
            )
        )
    }

    suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val toInsert = tracks
            .distinctBy { it.id }
            .filter { playlistDao.countTrackInPlaylist(playlistId, it.id) == 0 }
            .map { track ->
                PlaylistEntryEntity(
                    playlistId = playlistId,
                    position = 0,
                    trackId = track.id,
                    externalTitle = track.title,
                    externalArtist = track.artist,
                    externalAlbum = track.album,
                    externalDurationMs = track.durationMs
                )
            }
        if (toInsert.isNotEmpty()) {
            playlistDao.prependEntries(playlistId, toInsert)
        }
    }

    suspend fun updateTrackLyrics(trackId: Long, lyrics: String?) {
        trackDao.updateLyrics(trackId, lyrics)
    }

    suspend fun updateTrackCover(
        trackId: Long,
        uri: String,
        coverBytes: ByteArray?,
        remoteUrl: String? = null,
        forceLocalSave: Boolean = false
    ): String? {
        val saveLocally = forceLocalSave || settingsRepository.settings.first().saveArtworkLocally
        val saved = if (saveLocally && coverBytes != null && coverBytes.isNotEmpty()) {
            safAudioImporter.saveCoverBytes(uri, coverBytes, persistent = true)
        } else if (!remoteUrl.isNullOrBlank()) {
            remoteUrl
        } else if (coverBytes != null && coverBytes.isNotEmpty()) {
            safAudioImporter.saveCoverBytes(uri, coverBytes, persistent = true)
        } else {
            null
        } ?: return null
        trackDao.updateArtwork(trackId, saved)
        return saved
    }

    suspend fun updateTrackMetadata(
        trackId: Long,
        uri: String,
        title: String,
        artist: String,
        album: String,
        newCoverBytes: ByteArray? = null,
        newCoverRemoteUrl: String? = null
    ): Track? {
        val existing = trackDao.findById(trackId) ?: return null
        val cleanTitle = title.trim().ifEmpty { existing.title }
        val cleanArtist = artist.trim().ifEmpty { existing.artist }
        val cleanAlbum = album.trim()
        val albumId = if (cleanAlbum.isNotEmpty()) cleanAlbum.lowercase().hashCode().toLong() else 0L
        trackDao.updateEditableMetadata(
            trackId = trackId,
            title = cleanTitle,
            artist = cleanArtist,
            album = cleanAlbum,
            albumId = albumId
        )
        val saveLocally = settingsRepository.settings.first().saveArtworkLocally
        when {
            !newCoverRemoteUrl.isNullOrBlank() && !saveLocally -> {
                trackDao.updateArtwork(trackId, newCoverRemoteUrl)
            }
            newCoverBytes != null && newCoverBytes.isNotEmpty() -> {
                safAudioImporter.saveCoverBytes(uri, newCoverBytes, persistent = true)?.let { savedUri ->
                    trackDao.updateArtwork(trackId, savedUri)
                }
            }
            !newCoverRemoteUrl.isNullOrBlank() -> {
                trackDao.updateArtwork(trackId, newCoverRemoteUrl)
            }
        }
        return trackDao.findById(trackId)?.toDomain()
    }

    suspend fun replaceTrackFile(
        existingTrack: Track,
        newUri: Uri,
        newSource: TrackSource,
        folderName: String,
        fallbackDurationMs: Long? = null
    ): Result<Track> {
        val newUriStr = newUri.toString()
        val owner = trackDao.findByUri(newUriStr)
        if (owner != null && owner.id != existingTrack.id) {
            return Result.failure(IllegalStateException("This audio file is already linked to \"${owner.title}\"."))
        }
        val info = safAudioImporter.extractAudioFileTechInfo(newUri)
            ?: return Result.failure(IllegalStateException("Could not read audio file metadata."))
        val finalDuration = info.durationMs.takeIf { it > 0L } ?: fallbackDurationMs ?: existingTrack.durationMs
        trackDao.replaceTrackFile(
            trackId = existingTrack.id,
            newUri = newUriStr,
            durationMs = finalDuration,
            filePath = info.fileName,
            mimeType = info.mimeType,
            bitrateKbps = info.bitrateKbps,
            sampleRateHz = info.sampleRateHz,
            folderName = folderName,
            source = newSource.name
        )
        if ((existingTrack.source == TrackSource.DOWNLOADED || existingTrack.folderName.equals("Koda", ignoreCase = true)) &&
            existingTrack.uri != newUriStr
        ) {
            runCatching {
                context.contentResolver.delete(Uri.parse(existingTrack.uri), null, null)
            }
        }
        val updated = trackDao.findById(existingTrack.id)?.toDomain()
            ?: return Result.failure(IllegalStateException("Track was not found after replacement."))
        return Result.success(updated)
    }

    fun getSavedArtworkBytes(): Long = safAudioImporter.calculateSavedArtworkBytes()

    fun clearSavedArtworkFiles() {
        safAudioImporter.clearSavedArtworkOnly()
    }

    suspend fun removeDuplicateTracks(): DuplicateCleanupResult = withContext(Dispatchers.IO) {
        var removed = 0
        var pendingNewDeleteCount = 0
        val pendingDeleteUris = LinkedHashSet<Uri>()
        val mediaAudioPrefix = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI.toString()

        fun tryDeleteMediaUri(uriStr: String, allowDeleteRequest: Boolean): Boolean {
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return false
            return try {
                context.contentResolver.delete(uri, null, null) > 0
            } catch (_: SecurityException) {
                if (allowDeleteRequest && uriStr.startsWith(mediaAudioPrefix)) {
                    pendingDeleteUris.add(uri)
                }
                false
            } catch (_: Exception) {
                false
            }
        }

        // Pass 1: deduplicate tracks stored in Room DB and preserve winner metadata/links.
        val all = trackDao.getAllTracks()
        all.groupBy { trackDedupKey(it.title, it.artist, it.filePath) }
            .filter { (key, group) -> key != "|" && group.size > 1 }
            .forEach { (_, group) ->
                val winner = group.maxByOrNull { e ->
                    (if (!AudioMetadataSanitizer.hasCopySuffix(e.filePath) && !AudioMetadataSanitizer.hasCopySuffix(e.title)) 50 else 0) +
                        (if (e.isFavorite) 100 else 0) +
                        (if (!e.lyrics.isNullOrBlank()) 20 else 0) +
                        (if (!e.artworkUri.isNullOrBlank()) 10 else 0) +
                        (if (e.source == TrackSource.DOWNLOADED.name) 20 else 0) +
                        (if (e.playCount > 0) 5 else 0)
                } ?: return@forEach

                val mergedFavorite = group.any { it.isFavorite }
                val mergedLyrics = winner.lyrics?.takeIf { it.isNotBlank() }
                    ?: group.firstNotNullOfOrNull { it.lyrics?.takeIf { l -> l.isNotBlank() } }
                val mergedArtwork = winner.artworkUri?.takeIf { it.isNotBlank() }
                    ?: group.firstNotNullOfOrNull { it.artworkUri?.takeIf { a -> a.isNotBlank() } }
                val mergedPlayCount = group.sumOf { it.playCount }
                val mergedLastPlayed = group.maxOfOrNull { it.lastPlayedAtMs } ?: winner.lastPlayedAtMs
                val cleanWinnerTitle = AudioMetadataSanitizer.stripDuplicateCopySuffix(winner.title, winner.filePath)
                    .ifBlank { winner.title }
                trackDao.mergeWinnerMetadata(
                    trackId = winner.id,
                    title = cleanWinnerTitle,
                    isFavorite = mergedFavorite,
                    lyrics = mergedLyrics,
                    artworkUri = mergedArtwork,
                    playCount = mergedPlayCount,
                    lastPlayedAtMs = mergedLastPlayed
                )

                group.filter { it.id != winner.id }.forEach { dup ->
                    playlistDao.mergeTrackReferences(dup.id, winner.id)
                    trackDao.deleteById(dup.id)
                    removed++
                    val safeToDeleteFile = dup.uri != winner.uri && (
                        dup.source == TrackSource.DOWNLOADED.name ||
                            dup.folderName.equals("Koda", ignoreCase = true) ||
                            AudioMetadataSanitizer.hasCopySuffix(dup.filePath ?: dup.title)
                        )
                    if (safeToDeleteFile) {
                        tryDeleteMediaUri(dup.uri, allowDeleteRequest = true)
                    }
                }
            }

        // Pass 2: remove orphaned duplicate audio files in Music/Koda via MediaStore (API 29+).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val remainingTracks = trackDao.getAllTracks()
            val activeUris = remainingTracks.map { it.uri }.toSet()
            val activeDedupKeys = remainingTracks
                .map { trackDedupKey(it.title, it.artist, it.filePath) }
                .filter { it != "|" }
                .toSet()

            data class KodaAudioRow(
                val id: Long,
                val contentUri: Uri,
                val displayName: String,
                val canonicalBase: String,
                val dedupKey: String
            )

            val rows = mutableListOf<KodaAudioRow>()
            runCatching {
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST
                )
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
                    arrayOf("%Koda%"),
                    null
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val displayName = cursor.getString(nameCol).orEmpty()
                        val rawTitle = cursor.getString(titleCol).orEmpty()
                        val rawArtist = cursor.getString(artistCol).orEmpty()
                        val (cleanTitle, cleanArtist) = AudioMetadataSanitizer.sanitizeTrackFields(
                            rawTitle = rawTitle,
                            rawArtist = rawArtist,
                            fileName = displayName
                        )
                        rows.add(
                            KodaAudioRow(
                                id = id,
                                contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                                displayName = displayName,
                                canonicalBase = AudioMetadataSanitizer.canonicalFileBaseName(displayName),
                                dedupKey = trackDedupKey(cleanTitle, cleanArtist, displayName)
                            )
                        )
                    }
                }
            }

            val rowsByBase = rows.filter { it.canonicalBase.isNotBlank() }.groupBy { it.canonicalBase }
            val protectedUris = HashSet<String>(activeUris)
            rowsByBase.forEach { (_, group) ->
                if (group.size > 1 && group.none { it.contentUri.toString() in activeUris }) {
                    val hasMatchingActiveTrack = group.any { it.dedupKey != "|" && it.dedupKey in activeDedupKeys }
                    if (!hasMatchingActiveTrack) {
                        val survivor = group.minWithOrNull(
                            compareBy<KodaAudioRow>(
                                { if (AudioMetadataSanitizer.hasCopySuffix(it.displayName)) 1 else 0 },
                                { it.id }
                            )
                        )
                        survivor?.let { protectedUris.add(it.contentUri.toString()) }
                    }
                }
            }

            rows.forEach { row ->
                val uriStr = row.contentUri.toString()
                if (uriStr in protectedUris) return@forEach
                val sameBaseGroup = rowsByBase[row.canonicalBase].orEmpty()
                val hasSiblingInKoda = sameBaseGroup.size > 1
                val hasActiveSibling = sameBaseGroup.any { it.contentUri.toString() in activeUris } ||
                    (row.dedupKey != "|" && row.dedupKey in activeDedupKeys)
                val isCopyNamed = AudioMetadataSanitizer.hasCopySuffix(row.displayName)
                if ((isCopyNamed && (hasSiblingInKoda || hasActiveSibling)) || hasActiveSibling) {
                    val wasPending = row.contentUri in pendingDeleteUris
                    val deletedDirectly = tryDeleteMediaUri(uriStr, allowDeleteRequest = true)
                    if (deletedDirectly) {
                        removed++
                    } else if (!wasPending && row.contentUri in pendingDeleteUris) {
                        pendingNewDeleteCount++
                    }
                }
            }

            // Clean owned hidden dotfiles (.artist - title (1).m4a) via MediaStore.Files without
            // adding non-media URIs to pendingDeleteUris (createDeleteRequest rejects media_type=0).
            runCatching {
                val filesUri = MediaStore.Files.getContentUri("external")
                val dotRows = mutableListOf<Pair<Uri, String>>()
                context.contentResolver.query(
                    filesUri,
                    arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
                    "${MediaStore.Files.FileColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?",
                    arrayOf("%Koda%", ".%"),
                    null
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol).orEmpty()
                        dotRows.add(ContentUris.withAppendedId(filesUri, id) to name)
                    }
                }
                dotRows.groupBy { (_, name) -> AudioMetadataSanitizer.canonicalFileBaseName(name) }
                    .filter { (base, group) -> base.isNotBlank() && group.size > 1 }
                    .forEach { (_, group) ->
                        group.filter { (_, name) -> AudioMetadataSanitizer.hasCopySuffix(name) }
                            .forEach { (uri, _) ->
                                val deleted = runCatching {
                                    context.contentResolver.delete(uri, null, null) > 0
                                }.getOrDefault(false)
                                if (deleted) removed++
                            }
                    }
            }
        }

        DuplicateCleanupResult(
            removedCount = removed,
            pendingDeleteUris = pendingDeleteUris.toList(),
            pendingNewDeleteCount = pendingNewDeleteCount
        )
    }

    suspend fun deleteTrack(track: Track, deleteFile: Boolean) {
        trackDao.deleteById(track.id)
        if (deleteFile) {
            runCatching {
                context.contentResolver.delete(Uri.parse(track.uri), null, null)
            }
        }
    }

    suspend fun wipeAllData(deleteDownloadedFiles: Boolean) {
        if (deleteDownloadedFiles) {
            val all = trackDao.getAllTracks()
            all.filter { it.source == TrackSource.DOWNLOADED.name }.forEach { e ->
                runCatching { context.contentResolver.delete(Uri.parse(e.uri), null, null) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    context.contentResolver.delete(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
                        arrayOf("%Koda%")
                    )
                }
            }
        }
        playlistDao.deleteAllPlaylists()
        trackDao.deleteAllTracks()
        watchedFolderDao.deleteAll()
        safAudioImporter.clearCoverCache()
        settingsRepository.resetAll()
        settingsRepository.setAutoScanSuppressed(true)
    }

    suspend fun linkEntryToTrack(entryId: Long, trackId: Long) {
        playlistDao.linkEntryToTrack(entryId, trackId)
    }

    suspend fun removePlaylistEntry(entryId: Long) {
        playlistDao.removeEntry(entryId)
    }

    suspend fun toggleFavorite(trackId: Long) {
        trackDao.toggleFavorite(trackId)
    }
}
