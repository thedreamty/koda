package dev.koda.data.importer

import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.RemoteServicePlaylist
import dev.koda.core.model.Track
import dev.koda.core.model.TrackSource
import dev.koda.data.library.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class DysprixTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val coverUrl: String? = null
)

object DysprixJsonParser {
    const val BASE_URL = "https://music.dysprix.space"
    private val json = Json { ignoreUnknownKeys = true }
    private val playlistUrlRegex = Regex(
        """music\.dysprix\.space/(?:api/v1/)?playlists/([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )

    fun parsePlaylistUrlId(url: String): String? =
        playlistUrlRegex.find(url.trim())?.groupValues?.getOrNull(1)

    fun isDysprixUrl(url: String): Boolean =
        url.contains("music.dysprix.space", ignoreCase = true)

    fun parsePlaylists(rawJson: String, apiKey: String): List<RemoteServicePlaylist> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array = extractArray(root, listOf("playlists", "items", "data", "results")) ?: return emptyList()
        return array.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.stringAny("id", "playlist_id") ?: return@mapNotNull null
            val title = obj.stringAny("name", "title") ?: "Playlist $id"
            val count = obj.intAny("track_count", "tracks_count", "total", "count")
                ?: (obj["tracks"] as? JsonArray)?.size
                ?: 0
            val rawCover = obj.stringAny("cover_url", "cover", "image")
            val coverUrl = resolveCoverUrl(rawCover, apiKey)
            val owner = obj.stringAny("owner", "username", "author")
                ?: (obj["user"] as? JsonObject)?.stringAny("username", "name")
            RemoteServicePlaylist(
                id = id,
                service = ImportService.DYSPRIX,
                title = title,
                trackCount = count.coerceAtLeast(0),
                coverUrl = coverUrl,
                owner = owner
            )
        }
    }

    fun parseTracks(rawJson: String, apiKey: String): List<DysprixTrack> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array = extractArray(root, listOf("tracks", "items", "favorites", "data", "results"))
            ?: (root as? JsonObject)?.get("playlist")?.let { it as? JsonObject }
                ?.let { extractArray(it, listOf("tracks", "items")) }
            ?: return emptyList()
        return array.mapNotNull { elem ->
            val obj = (elem as? JsonObject) ?: return@mapNotNull null
            val trackObj = (obj["track"] as? JsonObject) ?: obj
            val id = trackObj.stringAny("id", "track_id") ?: return@mapNotNull null
            val title = trackObj.stringAny("title", "name") ?: return@mapNotNull null
            val artist = extractArtist(trackObj)
            val album = when (val alb = trackObj["album"]) {
                is JsonPrimitive -> alb.contentOrNull?.takeIf { it.isNotBlank() }
                is JsonObject -> alb.stringAny("title", "name")
                else -> null
            }
            val durationMs = extractDurationMs(trackObj)
            val rawCover = trackObj.stringAny("cover_url", "cover", "thumbnail", "image")
            val coverUrl = resolveCoverUrl(rawCover, apiKey)
                ?: buildCoverUrl(id, apiKey)
            DysprixTrack(
                id = id,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                coverUrl = coverUrl
            )
        }
    }

    fun parsePlaylistDraft(
        rawJson: String,
        fallbackName: String,
        sourceUrl: String?,
        apiKey: String
    ): ImportedPlaylistDraft {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull()
        val rootObj = root as? JsonObject
        val plObj = (rootObj?.get("playlist") as? JsonObject) ?: rootObj
        val name = plObj?.stringAny("name", "title")?.takeIf { it.isNotBlank() } ?: fallbackName
        val coverUrl = resolveCoverUrl(plObj?.stringAny("cover_url", "cover", "image"), apiKey)
        val tracks = parseTracks(rawJson, apiKey)
        return ImportedPlaylistDraft(
            name = name,
            service = ImportService.DYSPRIX,
            sourceUrl = sourceUrl,
            coverUrl = coverUrl ?: tracks.firstOrNull()?.coverUrl,
            tracks = tracks.map {
                ImportedTrackDraft(
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    durationMs = it.durationMs
                )
            }
        )
    }

    fun parseLyrics(rawJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject ?: return null
        val target = (root["lyrics"] as? JsonObject) ?: root
        val synced = target.stringAny("synced", "synced_lyrics", "lrc")
        if (!synced.isNullOrBlank()) return synced
        val plain = target.stringAny("plain", "plain_lyrics", "text")
        return plain?.takeIf { it.isNotBlank() }
    }

    fun buildCoverUrl(trackId: String, apiKey: String): String {
        val encoded = URLEncoder.encode(apiKey, "UTF-8")
        return if (apiKey.isNotBlank()) "$BASE_URL/api/v1/tracks/$trackId/cover?api_key=$encoded"
        else "$BASE_URL/api/v1/tracks/$trackId/cover"
    }

    fun buildStreamUrl(trackId: String, apiKey: String): String {
        val encoded = URLEncoder.encode(apiKey, "UTF-8")
        return if (apiKey.isNotBlank()) "$BASE_URL/api/v1/tracks/$trackId/stream?api_key=$encoded&format=mp3"
        else "$BASE_URL/api/v1/tracks/$trackId/stream?format=mp3"
    }

    fun buildDownloadUrl(trackId: String): String = "$BASE_URL/api/v1/tracks/$trackId/download"

    private fun resolveCoverUrl(raw: String?, apiKey: String): String? {
        if (raw.isNullOrBlank()) return null
        val full = when {
            raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
            raw.startsWith("/") -> "$BASE_URL$raw"
            else -> "$BASE_URL/$raw"
        }
        return if (apiKey.isNotBlank() && full.contains("music.dysprix.space", ignoreCase = true) && !full.contains("api_key=")) {
            val sep = if (full.contains("?")) "&" else "?"
            "$full${sep}api_key=${URLEncoder.encode(apiKey, "UTF-8")}"
        } else full
    }

    private fun extractArray(element: JsonElement, keys: List<String>): JsonArray? {
        if (element is JsonArray) return element
        if (element is JsonObject) {
            for (k in keys) {
                val child = element[k]
                if (child is JsonArray) return child
                if (child is JsonObject) {
                    val nested = extractArray(child, keys)
                    if (nested != null) return nested
                }
            }
        }
        return null
    }

    private fun extractArtist(obj: JsonObject): String {
        when (val a = obj["artist"]) {
            is JsonPrimitive -> a.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
            is JsonObject -> a.stringAny("name", "title")?.let { return it }
            else -> Unit
        }
        val artistsArr = obj["artists"] as? JsonArray
        if (artistsArr != null) {
            val joined = artistsArr.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull?.takeIf { it.isNotBlank() }
                    is JsonObject -> item.stringAny("name", "title")
                    else -> null
                }
            }.joinToString(", ")
            if (joined.isNotBlank()) return joined
        }
        return obj.stringAny("author", "performer", "artist_name").orEmpty()
    }

    private fun extractDurationMs(obj: JsonObject): Long? {
        val ms = obj["duration_ms"]?.jsonPrimitive?.longOrNull
        if (ms != null && ms > 0L) return ms
        val sec = obj["duration_sec"]?.jsonPrimitive?.doubleOrNull
            ?: obj["duration"]?.jsonPrimitive?.doubleOrNull
            ?: return null
        if (sec <= 0.0) return null
        return if (sec > 3600.0 * 4.0) sec.toLong() else (sec * 1000.0).toLong()
    }

    private fun JsonObject.stringAny(vararg keys: String): String? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            val value = prim.contentOrNull?.trim()
            if (!value.isNullOrEmpty() && value != "null") return value
        }
        return null
    }

    private fun JsonObject.intAny(vararg keys: String): Int? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            val value = prim.intOrNull ?: continue
            return value
        }
        return null
    }
}

@Singleton
class DysprixImportProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository
) : ServiceImportProvider {
    override val service: ImportService = ImportService.DYSPRIX

    override fun canHandleUrl(url: String): Boolean = DysprixJsonParser.isDysprixUrl(url)

    override suspend fun importFromUrl(url: String): Result<ImportedPlaylistDraft> =
        withContext(Dispatchers.IO) {
            val id = DysprixJsonParser.parsePlaylistUrlId(url)
                ?: return@withContext Result.failure(
                    ImportException.InvalidUrl("Paste a Dysprix Music playlist link.")
                )
            val apiKey = settingsRepository.serviceAuth.first().dysprixApiKey
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    ImportException.PrivateOrUnavailable("Add your Dysprix Music API key (mc_live_...).")
                )
            }
            importUserPlaylist(
                RemoteServicePlaylist(
                    id = id,
                    service = ImportService.DYSPRIX,
                    title = "Dysprix playlist"
                ),
                apiKey
            )
        }

    suspend fun fetchUserPlaylists(apiKey: String): Result<List<RemoteServicePlaylist>> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(
                    ImportException.PrivateOrUnavailable("Enter your Dysprix Music API key (mc_live_...).")
                )
            }
            val result = LinkedHashMap<String, RemoteServicePlaylist>()

            // 1. Favorites ("My Music")
            val favBody = executeGet("${DysprixJsonParser.BASE_URL}/api/v1/me/favorites", cleanKey)
                .getOrElse { return@withContext Result.failure(it) }
            val favTracks = DysprixJsonParser.parseTracks(favBody, cleanKey)
            result["dysprix_favorites"] = RemoteServicePlaylist(
                id = "dysprix_favorites",
                service = ImportService.DYSPRIX,
                title = "Favorites",
                trackCount = favTracks.size,
                coverUrl = favTracks.firstOrNull()?.coverUrl,
                isLikedCollection = true
            )

            // 2. User playlists (private + public)
            executeGet("${DysprixJsonParser.BASE_URL}/api/v1/me/playlists", cleanKey).onSuccess { body ->
                DysprixJsonParser.parsePlaylists(body, cleanKey).forEach { pl ->
                    result.putIfAbsent(pl.id, pl)
                }
            }

            // 3. Public playlists catalog
            executeGet("${DysprixJsonParser.BASE_URL}/api/v1/playlists", cleanKey).onSuccess { body ->
                DysprixJsonParser.parsePlaylists(body, cleanKey).forEach { pl ->
                    result.putIfAbsent(pl.id, pl)
                }
            }

            Result.success(result.values.toList())
        }

    suspend fun importUserPlaylist(
        playlist: RemoteServicePlaylist,
        apiKey: String
    ): Result<ImportedPlaylistDraft> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(
                ImportException.PrivateOrUnavailable("Enter your Dysprix Music API key (mc_live_...).")
            )
        }
        val url = if (playlist.isLikedCollection || playlist.id == "dysprix_favorites") {
            "${DysprixJsonParser.BASE_URL}/api/v1/me/favorites"
        } else {
            "${DysprixJsonParser.BASE_URL}/api/v1/playlists/${playlist.id}"
        }
        val sourceUrl = if (playlist.isLikedCollection || playlist.id == "dysprix_favorites") {
            "koda://quick/dysprix/favorites"
        } else {
            "${DysprixJsonParser.BASE_URL}/api/v1/playlists/${playlist.id}"
        }
        val body = executeGet(url, cleanKey).getOrElse { return@withContext Result.failure(it) }
        val draft = DysprixJsonParser.parsePlaylistDraft(body, playlist.title, sourceUrl, cleanKey)
        if (draft.tracks.isEmpty()) {
            Result.failure(ImportException.PrivateOrUnavailable("Playlist is empty."))
        } else {
            Result.success(draft)
        }
    }

    suspend fun searchCatalog(query: String, limit: Int = 15): List<OnlineSearchResult> =
        withContext(Dispatchers.IO) {
            val apiKey = settingsRepository.serviceAuth.first().dysprixApiKey.trim()
            if (apiKey.isEmpty() || query.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val body = executeGet("${DysprixJsonParser.BASE_URL}/api/v1/tracks?q=$encoded", apiKey)
                .getOrNull() ?: return@withContext emptyList()
            DysprixJsonParser.parseTracks(body, apiKey)
                .take(limit)
                .map { t ->
                    OnlineSearchResult(
                        id = "dysprix_${t.id}",
                        videoUrl = "$TRACK_SCHEME_PREFIX${t.id}",
                        title = t.title,
                        artist = t.artist,
                        durationMs = t.durationMs ?: 0L,
                        thumbnailUrl = t.coverUrl,
                        sourceLabel = "Dysprix Music"
                    )
                }
        }

    suspend fun buildDirectStreamTrack(item: OnlineSearchResult): Track? = withContext(Dispatchers.IO) {
        val trackId = item.videoUrl.removePrefix(TRACK_SCHEME_PREFIX).takeIf { it.isNotBlank() }
            ?: return@withContext null
        val apiKey = settingsRepository.serviceAuth.first().dysprixApiKey.trim()
        if (apiKey.isEmpty()) return@withContext null
        val syntheticId = -abs(item.videoUrl.hashCode()).toLong().coerceAtLeast(1L)
        Track(
            id = syntheticId,
            uri = DysprixJsonParser.buildStreamUrl(trackId, apiKey),
            title = item.title,
            artist = item.artist,
            album = "",
            albumId = 0L,
            artworkUri = item.thumbnailUrl ?: DysprixJsonParser.buildCoverUrl(trackId, apiKey),
            durationMs = item.durationMs,
            mimeType = "audio/mpeg",
            source = TrackSource.DOWNLOADED
        )
    }

    suspend fun resolveDirectTrack(
        trackId: String,
        title: String,
        artist: String,
        coverUrl: String?
    ): ResolvedAudioCandidate? = withContext(Dispatchers.IO) {
        val apiKey = settingsRepository.serviceAuth.first().dysprixApiKey.trim()
        if (apiKey.isEmpty() || trackId.isBlank()) return@withContext null
        val lyrics = runCatching {
            executeGet("${DysprixJsonParser.BASE_URL}/api/v1/tracks/$trackId/lyrics", apiKey)
                .getOrNull()
                ?.let(DysprixJsonParser::parseLyrics)
        }.getOrNull()
        ResolvedAudioCandidate(
            title = title,
            artist = artist,
            downloadUrl = DysprixJsonParser.buildDownloadUrl(trackId),
            coverUrl = coverUrl ?: DysprixJsonParser.buildCoverUrl(trackId, apiKey),
            extension = "mp3",
            sourceName = "Dysprix Music",
            confidence = 1.0f,
            isHls = false,
            authHeader = "Bearer $apiKey",
            directLyrics = lyrics
        )
    }

    suspend fun searchDirectAudioCandidate(
        title: String,
        artist: String,
        durationMs: Long? = null
    ): ResolvedAudioCandidate? =
        withContext(Dispatchers.IO) {
            val apiKey = settingsRepository.serviceAuth.first().dysprixApiKey.trim()
            if (apiKey.isEmpty()) return@withContext null
            val core = SearchQuerySanitizer.coreTitle(title)
            val fallbackQ = SearchQuerySanitizer.buildQueryCascade(title, artist).firstOrNull().orEmpty()
            val queryAttempts = listOf(core, fallbackQ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            for (q in queryAttempts) {
                val results = searchCatalog(q, limit = 15)
                val best = YouTubeMatchScorer.pickBestMatch(results, title, artist, durationMs)
                if (best != null) {
                    val trackId = best.videoUrl.removePrefix(TRACK_SCHEME_PREFIX)
                    return@withContext resolveDirectTrack(
                        trackId = trackId,
                        title = title.ifBlank { best.title },
                        artist = artist.ifBlank { best.artist },
                        coverUrl = best.thumbnailUrl
                    )
                }
            }
            null
        }

    private fun executeGet(url: String, apiKey: String): Result<String> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .header("X-API-Key", apiKey)
                .header("Accept", "application/json")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> Result.success(body)
                    401, 403 -> Result.failure(
                        ImportException.PrivateOrUnavailable("Invalid or unauthorized Dysprix API key (HTTP ${resp.code}).")
                    )
                    404 -> Result.failure(
                        ImportException.PrivateOrUnavailable("Dysprix resource not found (HTTP 404).")
                    )
                    else -> Result.failure(
                        ImportException.NetworkError("Dysprix API returned HTTP ${resp.code}.")
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(
                ImportException.NetworkError("Network error while contacting Dysprix Music.", e)
            )
        }
    }

    companion object {
        const val TRACK_SCHEME_PREFIX = "dysprix://track/"
    }
}
