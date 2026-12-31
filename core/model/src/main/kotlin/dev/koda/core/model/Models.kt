package dev.koda.core.model

import androidx.compose.runtime.Immutable

enum class TrackSource {
    MEDIA_STORE,
    LOCAL_FILE,
    LOCAL_FOLDER,
    DOWNLOADED
}

enum class ImportService {
    SPOTIFY,
    YANDEX_MUSIC,
    YOUTUBE,
    YOUTUBE_MUSIC,
    DYSPRIX,
    M3U_FILE,
    CSV_FILE,
    JSON_FILE
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

enum class SortOrder {
    TITLE,
    ARTIST,
    ALBUM,
    DATE_ADDED,
    DURATION
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Immutable
data class Track(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val artworkUri: String?,
    val durationMs: Long,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val folderName: String = "",
    val filePath: String? = null,
    val mimeType: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val dateAddedSec: Long = 0L,
    val source: TrackSource = TrackSource.MEDIA_STORE,
    val isFavorite: Boolean = false,
    val lyrics: String? = null,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L
)

@Immutable
data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val trackCount: Int,
    val year: Int = 0
)

@Immutable
data class Artist(
    val name: String,
    val albumCount: Int,
    val trackCount: Int,
    val artworkUri: String?
)

@Immutable
data class ArtistProfile(
    val name: String,
    val avatarUrl: String?,
    val fanCount: Int = 0,
    val albumCount: Int = 0,
    val deezerId: Long? = null
)

@Immutable
data class ArtistAlbum(
    val id: Long,
    val title: String,
    val coverUrl: String?,
    val releaseDate: String = "",
    val recordType: String = "album",
    val trackCount: Int = 0,
    val source: String = "deezer"
)

@Immutable
data class RemoteAlbumTrack(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val trackNumber: Int,
    val coverUrl: String?
)

@Immutable
data class RemoteServicePlaylist(
    val id: String,
    val service: ImportService,
    val title: String,
    val trackCount: Int = 0,
    val coverUrl: String? = null,
    val owner: String? = null,
    val kind: String? = null,
    val isLikedCollection: Boolean = false
)

@Immutable
data class FolderSummary(
    val name: String,
    val path: String,
    val trackCount: Int
)

@Immutable
data class WatchedFolder(
    val treeUri: String,
    val displayName: String,
    val addedAtMs: Long
)

data class Playlist(
    val id: Long,
    val name: String,
    val sourceService: ImportService? = null,
    val sourceUrl: String? = null,
    val coverUri: String? = null,
    val previewCovers: List<String> = emptyList(),
    val trackCount: Int = 0,
    val unmatchedCount: Int = 0,
    val createdAtMs: Long = 0L
)

@Immutable
data class PlaylistEntry(
    val id: Long,
    val playlistId: Long,
    val position: Int,
    val track: Track? = null,
    val externalTitle: String? = null,
    val externalArtist: String? = null,
    val externalAlbum: String? = null,
    val externalDurationMs: Long? = null
) {
    val displayTitle: String
        get() = track?.title ?: externalTitle.orEmpty()

    val displayArtist: String
        get() = track?.artist ?: externalArtist.orEmpty()

    val displayDurationMs: Long
        get() = track?.durationMs ?: externalDurationMs ?: 0L

    val isMatched: Boolean
        get() = track != null
}

@Immutable
data class ImportedTrackDraft(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val matchedTrack: Track? = null,
    val matchConfidence: Float = 0f
)

data class ImportedPlaylistDraft(
    val name: String,
    val service: ImportService,
    val sourceUrl: String? = null,
    val coverUrl: String? = null,
    val tracks: List<ImportedTrackDraft>
) {
    val matchedCount: Int
        get() = tracks.count { it.matchedTrack != null }
}

data class PlaybackState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sleepTimerRemainingMs: Long? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val audioSessionId: Int = 0
)

sealed interface TrackDownloadState {
    data object Idle : TrackDownloadState
    data object Queued : TrackDownloadState
    data object Searching : TrackDownloadState
    data class Downloading(val progress: Float) : TrackDownloadState
    data class Done(val sourceName: String) : TrackDownloadState
    data object NotFound : TrackDownloadState
    data class Failed(val reason: String? = null) : TrackDownloadState
}

@Immutable
data class DownloadQueueEntry(
    val key: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val coverUrl: String? = null,
    val state: TrackDownloadState = TrackDownloadState.Idle,
    val addedAtMs: Long = 0L,
    val isPrioritized: Boolean = false
)

@Immutable
data class OnlineSearchResult(
    val id: String,
    val videoUrl: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnailUrl: String?,
    val sourceLabel: String
)

@Immutable
data class DownloadRequest(
    val key: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val linkEntryId: Long? = null,
    val directVideoUrl: String? = null,
    val coverUrl: String? = null
)

enum class LyricsTranslationEngine {
    ONLINE,
    MLKIT,
    CUSTOM_API
}

enum class CustomTranslationProvider {
    DEEPL,
    GEMINI,
    OPENAI
}

enum class LyricsTranslationDisplayMode {
    BILINGUAL,
    TRANSLATED_ONLY
}

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val artworkTint: Boolean = true,
    val minTrackDurationSec: Int = 10,
    val gaplessPlayback: Boolean = true,
    val highAudioQuality: Boolean = true,
    val visualizerEnabled: Boolean = false,
    val saveArtworkLocally: Boolean = true,
    val wordByWordLyrics: Boolean = true,
    val discordRpcEnabled: Boolean = false,
    val lyricsTranslationEngine: LyricsTranslationEngine = LyricsTranslationEngine.ONLINE,
    val lyricsTranslationTargetLang: String = "auto",
    val lyricsTranslationDisplayMode: LyricsTranslationDisplayMode = LyricsTranslationDisplayMode.BILINGUAL,
    val customTranslationProvider: CustomTranslationProvider = CustomTranslationProvider.DEEPL
)

sealed interface DiscordRpcStatus {
    data object Disabled : DiscordRpcStatus
    data object NotLoggedIn : DiscordRpcStatus
    data object Connecting : DiscordRpcStatus
    data class Connected(val username: String) : DiscordRpcStatus
    data class Error(val message: String) : DiscordRpcStatus
}

enum class MetadataLookupFailure {
    NO_INTERNET,
    TIMEOUT,
    RATE_LIMITED,
    SERVER_ERROR,
    NOT_FOUND,
    INVALID_QUERY,
    UNKNOWN
}

sealed interface MetadataLookupResult<out T> {
    data class Success<out T>(val data: T) : MetadataLookupResult<T>
    data class Failure(
        val reason: MetadataLookupFailure,
        val detail: String? = null
    ) : MetadataLookupResult<Nothing>
}

@Immutable
data class CoverArtCandidate(
    val coverUrl: String,
    val previewUrl: String = coverUrl,
    val title: String,
    val artist: String,
    val album: String? = null,
    val source: String
)

@Immutable
data class EqBand(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int
)

@Immutable
data class EqualizerState(
    val isSupported: Boolean = false,
    val enabled: Boolean = false,
    val minBandLevelMb: Int = -1500,
    val maxBandLevelMb: Int = 1500,
    val bands: List<EqBand> = emptyList(),
    val bassBoostStrength: Int = 0,
    val selectedPresetId: Int = 0
)

@Immutable
data class AppUpdateInfo(
    val versionTag: String,
    val title: String,
    val changelog: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long = 0L
)

@Immutable
data class YandexDeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val intervalSec: Int = 5,
    val expiresInSec: Int = 600
)
