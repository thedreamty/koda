package dev.koda.data.importer

import dev.koda.core.model.AppSettings
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

data class ResolvedAudioCandidate(
    val title: String,
    val artist: String,
    val downloadUrl: String,
    val coverUrl: String? = null,
    val extension: String = "mp3",
    val sourceName: String,
    val confidence: Float,
    val isHls: Boolean = false,
    val authHeader: String? = null,
    val directLyrics: String? = null
)

interface TrackAudioResolver {
    val id: String
    suspend fun searchBestMatch(
        title: String,
        artist: String,
        durationMs: Long?,
        settings: AppSettings
    ): ResolvedAudioCandidate?
}

object AudiusResponseParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseSearchResults(
        rawJson: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long?
    ): ResolvedAudioCandidate? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return null
            val candidates = mutableListOf<Pair<Track, AudiusMeta>>()

            data.forEachIndexed { idx, el ->
                val obj = el as? JsonObject ?: return@forEachIndexed
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isEmpty()) return@forEachIndexed
                val artist = obj["user"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val durationSec = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
                val isStreamable = obj["is_streamable"]?.jsonPrimitive?.contentOrNull != "false"
                if (!isStreamable) return@forEachIndexed
                val cover = obj["artwork"]?.jsonObject?.get("480x480")?.jsonPrimitive?.contentOrNull
                    ?: obj["artwork"]?.jsonObject?.get("150x150")?.jsonPrimitive?.contentOrNull

                val track = Track(
                    id = idx.toLong(),
                    uri = "https://api.audius.co/v1/tracks/$id/stream",
                    title = title,
                    artist = artist,
                    album = "",
                    albumId = 0L,
                    artworkUri = cover,
                    durationMs = durationSec * 1_000L
                )
                candidates.add(track to AudiusMeta(id, cover))
            }

            val draft = ImportedTrackDraft(
                title = targetTitle,
                artist = targetArtist,
                durationMs = targetDurationMs
            )
            val match = TrackMatcher.matchSingle(draft, candidates.map { it.first }) ?: return null
            val meta = candidates.firstOrNull { it.first.id == match.first.id }?.second ?: return null
            ResolvedAudioCandidate(
                title = match.first.title,
                artist = match.first.artist,
                downloadUrl = "https://api.audius.co/v1/tracks/${meta.id}/stream",
                coverUrl = meta.coverUrl,
                extension = "mp3",
                sourceName = "Audius",
                confidence = match.second
            )
        } catch (_: Exception) {
            null
        }
    }

    private data class AudiusMeta(val id: String, val coverUrl: String?)
}

@Singleton
class AudiusTrackResolver @Inject constructor(
    private val httpClient: OkHttpClient
) : TrackAudioResolver {
    override val id: String = "audius"

    override suspend fun searchBestMatch(
        title: String,
        artist: String,
        durationMs: Long?,
        settings: AppSettings
    ): ResolvedAudioCandidate? = withContext(Dispatchers.IO) {
        val cleanQuery = SearchQuerySanitizer.buildQueryCascade(title, artist).firstOrNull()
            ?: "$artist $title".trim()
        if (cleanQuery.isEmpty()) return@withContext null
        val query = URLEncoder.encode(cleanQuery, "UTF-8")
        val request = Request.Builder()
            .url("https://api.audius.co/v1/tracks/search?query=$query&app_name=KodaPlayer")
            .header("Accept", "application/json")
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                AudiusResponseParser.parseSearchResults(body, title, artist, durationMs)
            }
        } catch (_: Exception) {
            null
        }
    }
}
