package dev.koda.data.importer

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.model.ArtistAlbum
import dev.koda.core.model.ArtistProfile
import dev.koda.core.model.RemoteAlbumTrack
import dev.koda.data.library.AudioMetadataSanitizer
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class EnrichedArtwork(
    val coverUrl: String,
    val album: String? = null
)

data class LyricLine(
    val timeMs: Long?,
    val text: String
)

data class ParsedLyrics(
    val isSynced: Boolean,
    val lines: List<LyricLine>
)

object LrcParser {
    private val timeTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[\.:](\d{1,3}))?]""")

    fun parse(raw: String?): ParsedLyrics? {
        if (raw.isNullOrBlank()) return null
        val synced = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()

        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = timeTagRegex.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val text = line.replace(timeTagRegex, "").trim()
                if (text.isNotEmpty()) {
                    for (m in matches) {
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = m.groupValues[3]
                        val ms = when (fracRaw.length) {
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            3 -> fracRaw.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        synced.add(LyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = text))
                    }
                }
            } else {
                plain.add(LyricLine(timeMs = null, text = line))
            }
        }

        return when {
            synced.isNotEmpty() -> ParsedLyrics(isSynced = true, lines = synced.sortedBy { it.timeMs ?: 0L })
            plain.isNotEmpty() -> ParsedLyrics(isSynced = false, lines = plain)
            else -> null
        }
    }
}

object MetadataJsonParsers {
    private val json = Json { ignoreUnknownKeys = true }

    fun upgradeSoundCloudArtUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return url.replace("-large.", "-t500x500.")
    }

    fun parseDeezerAlbumCover(rawJson: String, targetAlbum: String, targetArtist: String): String? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return null
            val normAlb = TrackMatcher.normalize(targetAlbum)
            val normArt = TrackMatcher.normalize(targetArtist)
            var bestCover: String? = null
            var bestScore = 0
            for (el in data) {
                val obj = el as? JsonObject ?: continue
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val cover = obj["cover_xl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: obj["cover_big"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: obj["cover_medium"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: continue
                val score = scoreMetadataMatch(title, artist, targetAlbum.trim().lowercase(), normAlb, normArt)
                if (score > bestScore && score >= 2) {
                    bestScore = score
                    bestCover = cover
                }
            }
            bestCover
        } catch (_: Exception) {
            null
        }
    }

    fun parseItunesAlbumCover(rawJson: String, targetAlbum: String, targetArtist: String): String? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val results = root["results"] as? JsonArray ?: return null
            val normAlb = TrackMatcher.normalize(targetAlbum)
            val normArt = TrackMatcher.normalize(targetArtist)
            var bestCover: String? = null
            var bestScore = 0
            for (el in results) {
                val obj = el as? JsonObject ?: continue
                val title = obj["collectionName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val rawArt = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val cover = rawArt.replace("100x100bb", "600x600bb")
                val score = scoreMetadataMatch(title, artist, targetAlbum.trim().lowercase(), normAlb, normArt)
                if (score > bestScore && score >= 2) {
                    bestScore = score
                    bestCover = cover
                }
            }
            bestCover
        } catch (_: Exception) {
            null
        }
    }

    fun parseDeezerCover(rawJson: String, targetTitle: String, targetArtist: String): EnrichedArtwork? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return null
            val normTargetTitle = TrackMatcher.normalize(targetTitle)
            val normTargetArtist = TrackMatcher.normalize(targetArtist)
            val rawTargetTitle = targetTitle.trim().lowercase()

            var best: EnrichedArtwork? = null
            var bestScore = 0
            for (el in data) {
                val obj = el as? JsonObject ?: continue
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val albumObj = obj["album"]?.jsonObject ?: continue
                val cover = albumObj["cover_xl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: albumObj["cover_big"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: albumObj["cover_medium"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: continue
                val albumTitle = albumObj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

                val score = scoreMetadataMatch(title, artist, rawTargetTitle, normTargetTitle, normTargetArtist)
                if (score > bestScore && score >= 2) {
                    bestScore = score
                    best = EnrichedArtwork(coverUrl = cover, album = albumTitle)
                }
            }
            best
        } catch (_: Exception) {
            null
        }
    }

    fun parseItunesCover(rawJson: String, targetTitle: String, targetArtist: String): EnrichedArtwork? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val results = root["results"] as? JsonArray ?: return null
            val normTargetTitle = TrackMatcher.normalize(targetTitle)
            val normTargetArtist = TrackMatcher.normalize(targetArtist)
            val rawTargetTitle = targetTitle.trim().lowercase()

            var best: EnrichedArtwork? = null
            var bestScore = 0
            for (el in results) {
                val obj = el as? JsonObject ?: continue
                val title = obj["trackName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val rawArt = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: continue
                val cover = rawArt.replace("100x100bb", "600x600bb")
                val albumTitle = obj["collectionName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

                val score = scoreMetadataMatch(title, artist, rawTargetTitle, normTargetTitle, normTargetArtist)
                if (score > bestScore && score >= 2) {
                    bestScore = score
                    best = EnrichedArtwork(coverUrl = cover, album = albumTitle)
                }
            }
            best
        } catch (_: Exception) {
            null
        }
    }

    fun isValidDeezerArtistPicture(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        if (lower.contains("/artist//") || lower.endsWith("/images/artist/")) return false
        return true
    }

    fun parseDeezerArtist(rawJson: String, targetArtist: String): ArtistProfile? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return null
            val normTarget = TrackMatcher.normalize(targetArtist)
            if (normTarget.isEmpty()) return null
            val targetTokens = normTarget.split(' ').filter { it.length >= 2 }

            val candidates = data.mapNotNull { it as? JsonObject }.mapNotNull { obj ->
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val normName = TrackMatcher.normalize(name)
                if (normName.isEmpty()) return@mapNotNull null
                val exact = normName == normTarget
                val contains = normName.contains(normTarget) || normTarget.contains(normName)
                val tokenMatch = targetTokens.isNotEmpty() && targetTokens.all { normName.contains(it) }
                if (!exact && !contains && !tokenMatch) return@mapNotNull null
                val matchRank = when {
                    exact -> 3
                    contains -> 2
                    else -> 1
                }
                val fans = obj["nb_fan"]?.jsonPrimitive?.intOrNull ?: 0
                Triple(obj, matchRank, fans)
            }
            val chosen = candidates
                .sortedWith(compareByDescending<Triple<JsonObject, Int, Int>> { it.second }.thenByDescending { it.third })
                .firstOrNull()?.first ?: return null

            val id = chosen["id"]?.jsonPrimitive?.longOrNull
            val name = chosen["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { targetArtist }
            val avatar = listOf("picture_big", "picture_xl", "picture_medium")
                .firstNotNullOfOrNull { key ->
                    chosen[key]?.jsonPrimitive?.contentOrNull?.takeIf(::isValidDeezerArtistPicture)
                }
            val fans = chosen["nb_fan"]?.jsonPrimitive?.intOrNull ?: 0
            val albums = chosen["nb_album"]?.jsonPrimitive?.intOrNull ?: 0
            ArtistProfile(
                name = name,
                avatarUrl = avatar,
                fanCount = fans,
                albumCount = albums,
                deezerId = id
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseDeezerArtistFromTracks(rawJson: String, targetArtist: String): ArtistProfile? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return null
            val normTarget = TrackMatcher.normalize(targetArtist)
            if (normTarget.isEmpty()) return null
            for (el in data) {
                val artistObj = (el as? JsonObject)?.get("artist") as? JsonObject ?: continue
                val name = artistObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val normName = TrackMatcher.normalize(name)
                if (normName.isEmpty()) continue
                if (normName == normTarget || normName.contains(normTarget) || normTarget.contains(normName)) {
                    val id = artistObj["id"]?.jsonPrimitive?.longOrNull
                    val avatar = listOf("picture_big", "picture_xl", "picture_medium")
                        .firstNotNullOfOrNull { key ->
                            artistObj[key]?.jsonPrimitive?.contentOrNull?.takeIf(::isValidDeezerArtistPicture)
                        }
                    return ArtistProfile(
                        name = name.ifBlank { targetArtist },
                        avatarUrl = avatar,
                        deezerId = id
                    )
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun parseDeezerArtistAlbums(rawJson: String): List<ArtistAlbum> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return emptyList()
            val seen = mutableSetOf<String>()
            data.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isEmpty()) return@mapNotNull null
                val norm = TrackMatcher.normalize(title)
                if (norm.isNotEmpty() && !seen.add(norm)) return@mapNotNull null
                val cover = obj["cover_big"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: obj["cover_medium"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: obj["cover"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val releaseDate = obj["release_date"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val recordType = obj["record_type"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "album" }
                val trackCount = obj["nb_tracks"]?.jsonPrimitive?.intOrNull ?: 0
                ArtistAlbum(
                    id = id,
                    title = title,
                    coverUrl = cover,
                    releaseDate = releaseDate,
                    recordType = recordType,
                    trackCount = trackCount,
                    source = "deezer"
                )
            }.sortedByDescending { it.releaseDate }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDeezerAlbumTracks(
        rawJson: String,
        albumTitle: String,
        fallbackArtist: String,
        coverUrl: String?
    ): List<RemoteAlbumTrack> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return emptyList()
            data.mapIndexedNotNull { idx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isEmpty()) return@mapIndexedNotNull null
                val artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: fallbackArtist
                val durationSec = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
                val trackNumber = obj["track_position"]?.jsonPrimitive?.intOrNull ?: (idx + 1)
                RemoteAlbumTrack(
                    title = title,
                    artist = artist,
                    album = albumTitle,
                    durationMs = durationSec * 1_000L,
                    trackNumber = trackNumber,
                    coverUrl = coverUrl
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseItunesArtistAlbums(rawJson: String, targetArtist: String): List<ArtistAlbum> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val results = root["results"] as? JsonArray ?: return emptyList()
            val normTarget = TrackMatcher.normalize(targetArtist)
            val seen = mutableSetOf<String>()
            results.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["collectionId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val artistName = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val normArtist = TrackMatcher.normalize(artistName)
                if (normTarget.isNotEmpty() && normArtist.isNotEmpty() &&
                    !normArtist.contains(normTarget) && !normTarget.contains(normArtist)
                ) {
                    return@mapNotNull null
                }
                val title = obj["collectionName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isEmpty()) return@mapNotNull null
                val normTitle = TrackMatcher.normalize(title)
                if (normTitle.isNotEmpty() && !seen.add(normTitle)) return@mapNotNull null
                val cover = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull
                    ?.replace("100x100bb", "600x600bb")
                val releaseDate = obj["releaseDate"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
                val trackCount = obj["trackCount"]?.jsonPrimitive?.intOrNull ?: 0
                val recordType = if (title.contains("Single", ignoreCase = true) || trackCount in 1..2) "single" else "album"
                ArtistAlbum(
                    id = id,
                    title = title,
                    coverUrl = cover,
                    releaseDate = releaseDate,
                    recordType = recordType,
                    trackCount = trackCount,
                    source = "itunes"
                )
            }.sortedByDescending { it.releaseDate }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseItunesAlbumTracks(
        rawJson: String,
        albumTitle: String,
        fallbackArtist: String,
        coverUrl: String?
    ): List<RemoteAlbumTrack> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val results = root["results"] as? JsonArray ?: return emptyList()
            results.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                if (obj["wrapperType"]?.jsonPrimitive?.contentOrNull != "track") return@mapNotNull null
                val title = obj["trackName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isEmpty()) return@mapNotNull null
                val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: fallbackArtist
                val durationMs = obj["trackTimeMillis"]?.jsonPrimitive?.longOrNull ?: 0L
                val trackNumber = obj["trackNumber"]?.jsonPrimitive?.intOrNull ?: 0
                RemoteAlbumTrack(
                    title = title,
                    artist = artist,
                    album = albumTitle,
                    durationMs = durationMs,
                    trackNumber = trackNumber,
                    coverUrl = coverUrl
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseLrclibLyrics(rawJson: String): String? {
        return try {
            val element = json.parseToJsonElement(rawJson)
            when (element) {
                is JsonObject -> extractLyricsFromObject(element)
                is JsonArray -> {
                    element.firstNotNullOfOrNull { item ->
                        (item as? JsonObject)?.get("syncedLyrics")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    } ?: element.firstNotNullOfOrNull { item ->
                        (item as? JsonObject)?.get("plainLyrics")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    }
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractLyricsFromObject(obj: JsonObject): String? {
        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.trim()
        if (!synced.isNullOrEmpty()) return synced
        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.trim()
        if (!plain.isNullOrEmpty()) return plain
        return null
    }

    private fun scoreMetadataMatch(
        candTitle: String,
        candArtist: String,
        rawTargetTitle: String,
        normTargetTitle: String,
        normTargetArtist: String
    ): Int {
        val candTitleLower = candTitle.lowercase()
        val normCandTitle = TrackMatcher.normalize(candTitle)
        val normCandArtist = TrackMatcher.normalize(candArtist)

        var score = 0
        val titleMatches = when {
            rawTargetTitle.isNotEmpty() && candTitleLower == rawTargetTitle -> true
            normTargetTitle.isNotEmpty() && normCandTitle == normTargetTitle -> true
            rawTargetTitle.isNotEmpty() && candTitleLower.contains(rawTargetTitle) -> true
            normTargetTitle.length >= 3 && normCandTitle.contains(normTargetTitle) -> true
            else -> false
        }
        if (titleMatches) {
            score += if (candTitleLower == rawTargetTitle || (normTargetTitle.isNotEmpty() && normCandTitle == normTargetTitle)) 3 else 2
        }

        if (normTargetArtist.isNotEmpty() && normCandArtist.isNotEmpty()) {
            val targetTokens = normTargetArtist.split(' ').filter { it.length >= 2 }
            val candTokens = normCandArtist.split(' ').filter { it.length >= 2 }
            val artistHit = normCandArtist == normTargetArtist ||
                normCandArtist.contains(normTargetArtist) ||
                normTargetArtist.contains(normCandArtist) ||
                targetTokens.any { normCandArtist.contains(it) } ||
                candTokens.any { normTargetArtist.contains(it) }
            if (artistHit) score += 2
            else if (titleMatches) return 0
        }
        return score
    }
}

@Singleton
class CoverArtResolver @Inject constructor(
    httpClient: OkHttpClient
) {
    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val albumCoverCache = ConcurrentHashMap<String, String>()
    private val coverBytesCache = object : LinkedHashMap<String, ByteArray>(40, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean = size > 40
    }

    suspend fun findAlbumCover(albumTitle: String, artist: String): String? = coroutineScope {
        val cleanAlbum = albumTitle.trim()
        if (cleanAlbum.isEmpty()) return@coroutineScope null
        val cleanArtist = AudioMetadataSanitizer.primaryArtistName(artist)
        val cacheKey = "${TrackMatcher.normalize(cleanArtist)}|${TrackMatcher.normalize(cleanAlbum)}"
        albumCoverCache[cacheKey]?.let { if (it.isNotBlank()) return@coroutineScope it }

        val query = "$cleanArtist $cleanAlbum".trim()
        val enc = URLEncoder.encode(query, "UTF-8")
        val deezerDeferred = async(Dispatchers.IO) {
            fetchBody("https://api.deezer.com/search/album?q=$enc&limit=5")?.let { body ->
                MetadataJsonParsers.parseDeezerAlbumCover(body, cleanAlbum, cleanArtist)
            }
        }
        val itunesDeferred = async(Dispatchers.IO) {
            fetchBody("https://itunes.apple.com/search?term=$enc&media=music&entity=album&limit=5")?.let { body ->
                MetadataJsonParsers.parseItunesAlbumCover(body, cleanAlbum, cleanArtist)
            }
        }
        val found = deezerDeferred.await() ?: itunesDeferred.await()
        if (!found.isNullOrBlank()) {
            albumCoverCache[cacheKey] = found
        }
        found
    }

    suspend fun findArtwork(title: String, artist: String): EnrichedArtwork? = coroutineScope {
        val query = "$artist $title".trim()
        if (query.isEmpty()) return@coroutineScope null
        val enc = URLEncoder.encode(query, "UTF-8")

        val deezerDeferred = async(Dispatchers.IO) {
            fetchBody("https://api.deezer.com/search?q=$enc&limit=5")?.let { body ->
                MetadataJsonParsers.parseDeezerCover(body, title, artist)
            }
        }
        val itunesDeferred = async(Dispatchers.IO) {
            fetchBody("https://itunes.apple.com/search?term=$enc&media=music&entity=song&limit=5")?.let { body ->
                MetadataJsonParsers.parseItunesCover(body, title, artist)
            }
        }
        deezerDeferred.await() ?: itunesDeferred.await()
    }

    suspend fun downloadBytes(url: String?): ByteArray? = downloadBestCoverBytes(primaryUrl = url, fallbackUrl = url)

    suspend fun downloadBestCoverBytes(primaryUrl: String?, fallbackUrl: String?): ByteArray? =
        withContext(Dispatchers.IO) {
            downloadRawBytes(primaryUrl)?.let { return@withContext it }
            if (!fallbackUrl.isNullOrBlank()) {
                val upgraded = MetadataJsonParsers.upgradeSoundCloudArtUrl(fallbackUrl)
                if (!upgraded.isNullOrBlank() && upgraded != fallbackUrl) {
                    downloadRawBytes(upgraded)?.let { return@withContext it }
                }
                if (fallbackUrl != primaryUrl) {
                    downloadRawBytes(fallbackUrl)?.let { return@withContext it }
                }
            }
            null
        }

    private fun downloadRawBytes(url: String?): ByteArray? {
        if (url.isNullOrBlank()) return null
        synchronized(coverBytesCache) {
            coverBytesCache[url]?.let { return it }
        }
        val bytes = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.bytes()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
        if (bytes != null) {
            synchronized(coverBytesCache) {
                coverBytesCache[url] = bytes
            }
        }
        return bytes
    }

    private fun fetchBody(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}

@Singleton
class LrclibLyricsResolver @Inject constructor(
    httpClient: OkHttpClient
) {
    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun findLyrics(title: String, artist: String, durationMs: Long? = null): String? =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.trim()
            val cleanArtist = artist.trim()
            if (cleanTitle.isEmpty()) return@withContext null

            if (cleanArtist.isNotEmpty() && !cleanArtist.equals("Unknown artist", ignoreCase = true)) {
                val encA = URLEncoder.encode(cleanArtist, "UTF-8")
                val encT = URLEncoder.encode(cleanTitle, "UTF-8")
                val durParam = if (durationMs != null && durationMs > 0L) "&duration=${durationMs / 1_000L}" else ""
                fetchBody("https://lrclib.net/api/get?artist_name=$encA&track_name=$encT$durParam")?.let { body ->
                    MetadataJsonParsers.parseLrclibLyrics(body)?.let { return@withContext it }
                }
            }

            val encQ = URLEncoder.encode("$cleanArtist $cleanTitle".trim(), "UTF-8")
            fetchBody("https://lrclib.net/api/search?q=$encQ")?.let { body ->
                MetadataJsonParsers.parseLrclibLyrics(body)?.let { return@withContext it }
            }
            null
        }

    private fun fetchBody(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "KodaPlayer/1.0 (https://github.com/thedreamty/koda)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}

@Singleton
class ArtistInfoResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    httpClient: OkHttpClient,
    private val youTubeAudioEngine: YouTubeAudioEngine
) {
    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val avatarsDir: File by lazy {
        File(context.filesDir, "avatars").apply { mkdirs() }
    }

    // Only cache resolved profiles that have an avatar URL so transient failures retry cleanly.
    private val profileCache = ConcurrentHashMap<String, ArtistProfile>()
    private val albumsCache = ConcurrentHashMap<String, List<ArtistAlbum>>()
    private val albumTracksCache = ConcurrentHashMap<String, List<RemoteAlbumTrack>>()

    private fun avatarFileForKey(key: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }
        return File(avatarsDir, "$hex.jpg")
    }

    private fun cacheAvatarLocally(key: String, remoteUrl: String): String {
        if (remoteUrl.startsWith("file://")) return remoteUrl
        val outFile = avatarFileForKey(key)
        if (outFile.exists() && outFile.length() > 0L) {
            return Uri.fromFile(outFile).toString()
        }
        val bytes = runCatching {
            val req = Request.Builder()
                .url(remoteUrl)
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.bytes()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
        return if (bytes != null) {
            runCatching { outFile.writeBytes(bytes) }.fold(
                onSuccess = { Uri.fromFile(outFile).toString() },
                onFailure = { remoteUrl }
            )
        } else {
            remoteUrl
        }
    }

    suspend fun getArtistProfile(rawArtist: String): ArtistProfile? = withContext(Dispatchers.IO) {
        val primary = AudioMetadataSanitizer.primaryArtistName(rawArtist)
        if (primary.isEmpty()) return@withContext null
        val key = TrackMatcher.normalize(primary)
        if (key.isEmpty()) return@withContext null
        profileCache[key]?.let { if (!it.avatarUrl.isNullOrBlank()) return@withContext it }

        val localFile = avatarFileForKey(key)
        val existingLocalUri = if (localFile.exists() && localFile.length() > 0L) {
            Uri.fromFile(localFile).toString()
        } else null

        val enc = URLEncoder.encode(primary, "UTF-8")
        // Tier 1: Deezer artist search.
        var profile = fetchBody("https://api.deezer.com/search/artist?q=$enc&limit=6")
            ?.let { MetadataJsonParsers.parseDeezerArtist(it, primary) }

        // Tier 2: Deezer track search for aliases or newer profiles.
        if (profile == null || profile.avatarUrl.isNullOrBlank()) {
            val fromTracks = fetchBody("https://api.deezer.com/search?q=$enc&limit=5")
                ?.let { MetadataJsonParsers.parseDeezerArtistFromTracks(it, primary) }
            if (fromTracks != null) {
                profile = if (profile == null) {
                    fromTracks
                } else {
                    profile.copy(
                        avatarUrl = profile.avatarUrl ?: fromTracks.avatarUrl,
                        deezerId = profile.deezerId ?: fromTracks.deezerId
                    )
                }
            }
        }

        // Tier 3: SoundCloud user search for underground / indie artists.
        if (profile == null || profile.avatarUrl.isNullOrBlank()) {
            val scAvatar = youTubeAudioEngine.searchArtistAvatar(primary)
            if (!scAvatar.isNullOrBlank()) {
                profile = profile?.copy(avatarUrl = scAvatar)
                    ?: ArtistProfile(name = primary, avatarUrl = scAvatar)
            }
        }

        // Tier 4: iTunes album artwork fallback for the artist.
        if (profile == null || profile.avatarUrl.isNullOrBlank()) {
            val itunesArt = fetchBody("https://itunes.apple.com/search?term=$enc&media=music&entity=album&limit=3")
                ?.let { MetadataJsonParsers.parseItunesArtistAlbums(it, primary).firstOrNull()?.coverUrl }
            if (!itunesArt.isNullOrBlank()) {
                profile = profile?.copy(avatarUrl = itunesArt)
                    ?: ArtistProfile(name = primary, avatarUrl = itunesArt)
            }
        }

        val resolvedAvatar = when {
            existingLocalUri != null -> existingLocalUri
            !profile?.avatarUrl.isNullOrBlank() -> cacheAvatarLocally(key, profile!!.avatarUrl!!)
            else -> null
        }

        if (resolvedAvatar != null) {
            profile = (profile ?: ArtistProfile(name = primary, avatarUrl = resolvedAvatar))
                .copy(avatarUrl = resolvedAvatar)
            profileCache[key] = profile
        }
        profile
    }

    suspend fun getArtistAlbums(artistName: String, deezerId: Long? = null): List<ArtistAlbum> =
        withContext(Dispatchers.IO) {
            val primary = AudioMetadataSanitizer.primaryArtistName(artistName)
            if (primary.isEmpty()) return@withContext emptyList()
            val key = TrackMatcher.normalize(primary)
            if (key.isEmpty()) return@withContext emptyList()
            albumsCache[key]?.let { if (it.isNotEmpty()) return@withContext it }

            val resolvedDeezerId = deezerId ?: getArtistProfile(primary)?.deezerId
            val deezerAlbums = if (resolvedDeezerId != null) {
                fetchBody("https://api.deezer.com/artist/$resolvedDeezerId/albums?limit=25")
                    ?.let { MetadataJsonParsers.parseDeezerArtistAlbums(it) }
                    .orEmpty()
            } else {
                emptyList()
            }

            val albums = if (deezerAlbums.isNotEmpty()) {
                deezerAlbums
            } else {
                val enc = URLEncoder.encode(primary, "UTF-8")
                fetchBody("https://itunes.apple.com/search?term=$enc&media=music&entity=album&limit=15")
                    ?.let { MetadataJsonParsers.parseItunesArtistAlbums(it, primary) }
                    .orEmpty()
            }

            if (albums.isNotEmpty()) {
                albumsCache[key] = albums
            }
            albums
        }

    suspend fun getAlbumTracks(album: ArtistAlbum, artistName: String): List<RemoteAlbumTrack> =
        withContext(Dispatchers.IO) {
            val cacheKey = "${album.source}_${album.id}"
            albumTracksCache[cacheKey]?.let { if (it.isNotEmpty()) return@withContext it }

            val tracks = if (album.source == "itunes") {
                fetchBody("https://itunes.apple.com/lookup?id=${album.id}&entity=song&limit=100")
                    ?.let { MetadataJsonParsers.parseItunesAlbumTracks(it, album.title, artistName, album.coverUrl) }
                    .orEmpty()
            } else {
                fetchBody("https://api.deezer.com/album/${album.id}/tracks?limit=100")
                    ?.let { MetadataJsonParsers.parseDeezerAlbumTracks(it, album.title, artistName, album.coverUrl) }
                    .orEmpty()
            }

            if (tracks.isNotEmpty()) {
                albumTracksCache[cacheKey] = tracks
            }
            tracks
        }

    private fun fetchBody(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}
