package dev.koda.data.library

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
import dev.koda.core.database.WatchedFolderDao
import dev.koda.core.database.toDomain
import dev.koda.core.model.Album
import dev.koda.core.model.AppSettings
import dev.koda.core.model.Artist
import dev.koda.core.model.FolderSummary
import dev.koda.core.model.Playlist
import dev.koda.core.model.PlaylistEntry
import dev.koda.core.model.ThemeMode
import dev.koda.core.model.Track
import dev.koda.core.model.TrackSource
import dev.koda.core.model.WatchedFolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.math.abs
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
    val dysprixApiKey: String = ""
)

data class EqSavedConfig(
    val enabled: Boolean = false,
    val presetId: Int = 0,
    val bandLevelsMb: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0
)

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
            visualizerEnabled = prefs[Keys.visualizerEnabled] ?: false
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
            dysprixApiKey = tokenCipher.decrypt(prefs[Keys.dysprixApiKey])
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

    suspend fun updateAlbumArtwork(albumTitle: String, artist: String, coverBytes: ByteArray): String? {
        val normAlbum = albumTitle.trim().lowercase()
        val normArtist = AudioMetadataSanitizer.primaryArtistName(artist).lowercase()
        val savedUri = safAudioImporter.saveCoverBytes("album_${normAlbum}_$normArtist", coverBytes) ?: return null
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

    fun trackDedupKey(title: String, artist: String): String {
        val normTitle = title.lowercase().replace('ё', 'е').replace(Regex("""[^\p{L}\p{N}]"""), "")
        val normArtist = artist.lowercase().replace('ё', 'е').replace(Regex("""[^\p{L}\p{N}]"""), "")
        return "$normArtist|$normTitle"
    }

    suspend fun findDuplicateTrack(title: String, artist: String, durationMs: Long?): Track? {
        val key = trackDedupKey(title, artist)
        if (key == "|") return null
        val all = getAllTracks()
        return all.firstOrNull { existing ->
            trackDedupKey(existing.title, existing.artist) == key && (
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
            val downloadedUris = existingAll
                .filter { it.source == TrackSource.DOWNLOADED.name }
                .map { it.uri }
                .toSet()
            val existingNonMediaKeys = existingAll
                .filter { it.source != TrackSource.MEDIA_STORE.name }
                .map { trackDedupKey(it.title, it.artist) }
                .toSet()

            val seenKeys = existingNonMediaKeys.toMutableSet()
            val toUpsert = scanned.filter { entity ->
                if (entity.uri in downloadedUris) return@filter false
                val k = trackDedupKey(entity.title, entity.artist)
                if (k != "|" && !seenKeys.add(k)) {
                    false
                } else {
                    true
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
        lyrics: String? = null
    ): Track? {
        val entity = safAudioImporter.extractDownloadedTrack(
            uri = uri,
            title = title,
            artist = artist,
            album = album,
            fallbackDurationMs = fallbackDurationMs,
            coverBytes = coverBytes,
            lyrics = lyrics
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
            trackDao.upsertPreservingIds(tracks)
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

    suspend fun updateTrackCover(trackId: Long, uri: String, coverBytes: ByteArray): String? {
        val saved = safAudioImporter.saveCoverBytes(uri, coverBytes) ?: return null
        trackDao.updateArtwork(trackId, saved)
        return saved
    }

    suspend fun updateTrackMetadata(
        trackId: Long,
        uri: String,
        title: String,
        artist: String,
        album: String,
        newCoverBytes: ByteArray? = null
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
        if (newCoverBytes != null && newCoverBytes.isNotEmpty()) {
            safAudioImporter.saveCoverBytes(uri, newCoverBytes)?.let { savedUri ->
                trackDao.updateArtwork(trackId, savedUri)
            }
        }
        return trackDao.findById(trackId)?.toDomain()
    }

    suspend fun removeDuplicateTracks(): Int {
        val all = trackDao.getAllTracks()
        var removed = 0
        all.groupBy { trackDedupKey(it.title, it.artist) }
            .filter { (key, group) -> key != "|" && group.size > 1 }
            .forEach { (_, group) ->
                val winner = group.maxByOrNull { e ->
                    (if (e.isFavorite) 100 else 0) +
                        (if (!e.lyrics.isNullOrBlank()) 20 else 0) +
                        (if (!e.artworkUri.isNullOrBlank()) 10 else 0) +
                        (if (e.source == TrackSource.DOWNLOADED.name) 5 else 0)
                } ?: return@forEach
                group.filter { it.id != winner.id }.forEach { dup ->
                    trackDao.deleteById(dup.id)
                    removed++
                }
            }
        return removed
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
