package dev.koda.data.library

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.database.PlaylistDao
import dev.koda.core.database.PlaylistEntity
import dev.koda.core.database.PlaylistEntryEntity
import dev.koda.core.database.TrackDao
import dev.koda.core.model.AppSettings
import dev.koda.core.model.ThemeMode
import dev.koda.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupSettings(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val dynamicColor: Boolean = true,
    val artworkTint: Boolean = true,
    val minTrackDurationSec: Int = 10,
    val gaplessPlayback: Boolean = true,
    val highAudioQuality: Boolean = true,
    val visualizerEnabled: Boolean = false,
    val saveArtworkLocally: Boolean = true,
    val wordByWordLyrics: Boolean = true,
    val discordRpcEnabled: Boolean = false
)

@Serializable
data class BackupEqConfig(
    val enabled: Boolean = false,
    val presetId: Int = 0,
    val bandLevelsMb: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0
)

@Serializable
data class BackupTrackMetadata(
    val uri: String,
    val filePath: String? = null,
    val title: String,
    val artist: String,
    val album: String = "",
    val isFavorite: Boolean = false,
    val lyrics: String? = null,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L
)

@Serializable
data class BackupPlaylistEntry(
    val position: Int,
    val trackUri: String? = null,
    val filePath: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null
)

@Serializable
data class BackupPlaylist(
    val name: String,
    val sourceService: String? = null,
    val sourceUrl: String? = null,
    val coverUri: String? = null,
    val createdAtMs: Long = 0L,
    val entries: List<BackupPlaylistEntry> = emptyList()
)

@Serializable
data class KodaBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long,
    val settings: BackupSettings = BackupSettings(),
    val eqConfig: BackupEqConfig = BackupEqConfig(),
    val tracksMetadata: List<BackupTrackMetadata> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class BackupSummary(
    val tracksCount: Int,
    val playlistsCount: Int
)

data class RestoreSummary(
    val updatedTracks: Int,
    val restoredPlaylists: Int,
    val skippedPlaylists: Int
)

object KodaBackupCodec {
    val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(payload: KodaBackupPayload): String = json.encodeToString(payload)

    fun decode(raw: String): Result<KodaBackupPayload> = runCatching {
        val payload = json.decodeFromString<KodaBackupPayload>(raw)
        require(payload.schemaVersion in 1..KodaBackupPayload.CURRENT_SCHEMA_VERSION) {
            "Unsupported backup version: ${payload.schemaVersion}"
        }
        payload
    }

    fun matchTrack(
        uri: String?,
        filePath: String?,
        title: String?,
        artist: String?,
        localTracks: List<Track>,
        dedupKeyOf: (String, String) -> String
    ): Track? {
        if (!uri.isNullOrBlank()) {
            localTracks.firstOrNull { it.uri == uri }?.let { return it }
        }
        val cleanFile = filePath?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanFile != null) {
            localTracks.firstOrNull { it.filePath.equals(cleanFile, ignoreCase = true) }?.let { return it }
        }
        if (!title.isNullOrBlank() || !artist.isNullOrBlank()) {
            val key = dedupKeyOf(title.orEmpty(), artist.orEmpty())
            if (key != "|") {
                localTracks.firstOrNull { dedupKeyOf(it.title, it.artist) == key }?.let { return it }
            }
        }
        return null
    }
}

@Singleton
class KodaBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend fun exportToUri(uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsRepository.settings.first()
            val eq = settingsRepository.eqConfig.first()
            val tracks = trackDao.getAllTracks()
            val playlists = libraryRepository.observePlaylists().first()

            val tracksMetadata = tracks
                .filter { it.isFavorite || !it.lyrics.isNullOrBlank() || it.playCount > 0 }
                .map { entity ->
                    BackupTrackMetadata(
                        uri = entity.uri,
                        filePath = entity.filePath,
                        title = entity.title,
                        artist = entity.artist,
                        album = entity.album,
                        isFavorite = entity.isFavorite,
                        lyrics = entity.lyrics,
                        playCount = entity.playCount,
                        lastPlayedAtMs = entity.lastPlayedAtMs
                    )
                }

            val backupPlaylists = playlists.map { pl ->
                val entries = playlistDao.getEntriesForPlaylist(pl.id).map { ew ->
                    val t = ew.track
                    BackupPlaylistEntry(
                        position = ew.entry.position,
                        trackUri = t?.uri,
                        filePath = t?.filePath,
                        title = t?.title ?: ew.entry.externalTitle,
                        artist = t?.artist ?: ew.entry.externalArtist,
                        album = t?.album ?: ew.entry.externalAlbum,
                        durationMs = t?.durationMs ?: ew.entry.externalDurationMs
                    )
                }
                BackupPlaylist(
                    name = pl.name,
                    sourceService = pl.sourceService?.name,
                    sourceUrl = pl.sourceUrl,
                    // Avoid exporting local private files:// cover paths that do not exist after reinstall.
                    coverUri = pl.coverUri?.takeIf { it.startsWith("http", ignoreCase = true) },
                    createdAtMs = pl.createdAtMs,
                    entries = entries
                )
            }

            // OAuth tokens and API keys are intentionally excluded so credentials remain only in AndroidKeyStore.
            val payload = KodaBackupPayload(
                exportedAtMs = System.currentTimeMillis(),
                settings = BackupSettings(
                    themeMode = settings.themeMode.name,
                    dynamicColor = settings.dynamicColor,
                    artworkTint = settings.artworkTint,
                    minTrackDurationSec = settings.minTrackDurationSec,
                    gaplessPlayback = settings.gaplessPlayback,
                    highAudioQuality = settings.highAudioQuality,
                    visualizerEnabled = settings.visualizerEnabled,
                    saveArtworkLocally = settings.saveArtworkLocally,
                    wordByWordLyrics = settings.wordByWordLyrics,
                    discordRpcEnabled = settings.discordRpcEnabled
                ),
                eqConfig = BackupEqConfig(
                    enabled = eq.enabled,
                    presetId = eq.presetId,
                    bandLevelsMb = eq.bandLevelsMb,
                    bassBoostStrength = eq.bassBoostStrength
                ),
                tracksMetadata = tracksMetadata,
                playlists = backupPlaylists
            )

            val encoded = KodaBackupCodec.encode(payload)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(encoded)
            } ?: error("Could not open backup destination.")

            BackupSummary(tracksCount = tracksMetadata.size, playlistsCount = backupPlaylists.size)
        }
    }

    suspend fun restoreFromUri(uri: Uri): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: error("Could not open backup file.")

            val payload = KodaBackupCodec.decode(raw).getOrThrow()

            // Index local audio files first so track metadata and playlist entries relink cleanly.
            runCatching { libraryRepository.syncMediaStore() }
            val localTracks = libraryRepository.getAllTracks()

            var updatedTracks = 0
            for (meta in payload.tracksMetadata) {
                val matched = KodaBackupCodec.matchTrack(
                    uri = meta.uri,
                    filePath = meta.filePath,
                    title = meta.title,
                    artist = meta.artist,
                    localTracks = localTracks,
                    dedupKeyOf = libraryRepository::trackDedupKey
                ) ?: continue

                var changed = false
                if (meta.isFavorite && !matched.isFavorite) {
                    trackDao.toggleFavorite(matched.id)
                    changed = true
                }
                if (!meta.lyrics.isNullOrBlank() && matched.lyrics.isNullOrBlank()) {
                    trackDao.updateLyrics(matched.id, meta.lyrics)
                    changed = true
                }
                if (meta.playCount > matched.playCount || meta.lastPlayedAtMs > matched.lastPlayedAtMs) {
                    trackDao.updatePlayStats(
                        trackId = matched.id,
                        playCount = maxOf(meta.playCount, matched.playCount),
                        lastPlayedAtMs = maxOf(meta.lastPlayedAtMs, matched.lastPlayedAtMs)
                    )
                    changed = true
                }
                if (changed) updatedTracks++
            }

            val existingPlaylists = libraryRepository.observePlaylists().first()
                .map { "${it.name.trim().lowercase()}|${it.createdAtMs}" }
                .toMutableSet()

            var restoredPlaylists = 0
            var skippedPlaylists = 0
            for (bp in payload.playlists) {
                val dedupKey = "${bp.name.trim().lowercase()}|${bp.createdAtMs}"
                if (!existingPlaylists.add(dedupKey)) {
                    skippedPlaylists++
                    continue
                }
                val plEntity = PlaylistEntity(
                    name = bp.name.trim().ifBlank { "Playlist" },
                    sourceService = bp.sourceService,
                    sourceUrl = bp.sourceUrl,
                    coverUri = bp.coverUri,
                    createdAtMs = bp.createdAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
                val entries = bp.entries
                    .sortedBy { it.position }
                    .mapIndexed { idx, entry ->
                        val matched = KodaBackupCodec.matchTrack(
                            uri = entry.trackUri,
                            filePath = entry.filePath,
                            title = entry.title,
                            artist = entry.artist,
                            localTracks = localTracks,
                            dedupKeyOf = libraryRepository::trackDedupKey
                        )
                        PlaylistEntryEntity(
                            playlistId = 0L,
                            position = idx,
                            trackId = matched?.id,
                            externalTitle = entry.title,
                            externalArtist = entry.artist,
                            externalAlbum = entry.album,
                            externalDurationMs = entry.durationMs
                        )
                    }
                playlistDao.createPlaylistWithEntries(plEntity, entries)
                restoredPlaylists++
            }

            settingsRepository.restoreSettings(
                AppSettings(
                    themeMode = runCatching { ThemeMode.valueOf(payload.settings.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
                    dynamicColor = payload.settings.dynamicColor,
                    artworkTint = payload.settings.artworkTint,
                    minTrackDurationSec = payload.settings.minTrackDurationSec,
                    gaplessPlayback = payload.settings.gaplessPlayback,
                    highAudioQuality = payload.settings.highAudioQuality,
                    visualizerEnabled = payload.settings.visualizerEnabled,
                    saveArtworkLocally = payload.settings.saveArtworkLocally,
                    wordByWordLyrics = payload.settings.wordByWordLyrics,
                    discordRpcEnabled = payload.settings.discordRpcEnabled
                )
            )
            settingsRepository.saveEqConfig(
                EqSavedConfig(
                    enabled = payload.eqConfig.enabled,
                    presetId = payload.eqConfig.presetId,
                    bandLevelsMb = payload.eqConfig.bandLevelsMb,
                    bassBoostStrength = payload.eqConfig.bassBoostStrength
                )
            )

            RestoreSummary(
                updatedTracks = updatedTracks,
                restoredPlaylists = restoredPlaylists,
                skippedPlaylists = skippedPlaylists
            )
        }
    }
}
