package dev.koda.data.importer

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.koda.core.model.ArtistAlbum
import dev.koda.core.model.ArtistProfile
import dev.koda.core.model.CoverArtCandidate
import dev.koda.core.model.MetadataLookupFailure
import dev.koda.core.model.MetadataLookupResult
import dev.koda.core.model.RemoteAlbumTrack
import dev.koda.data.library.AudioMetadataSanitizer
import dev.koda.data.library.SettingsRepository
import java.io.File
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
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

data class LyricWord(
    val startMs: Long,
    val endMs: Long?,
    val text: String
)

data class LyricLine(
    val timeMs: Long?,
    val text: String,
    val words: List<LyricWord> = emptyList()
)

data class ParsedLyrics(
    val isSynced: Boolean,
    val lines: List<LyricLine>
)

object LrcParser {
    private val timeTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[\.:](\d{1,3}))?]""")
    private val wordTagRegex = Regex("""<(\d{1,2}):(\d{2})(?:[\.:](\d{1,3}))?>""")

    private fun parseTimestampMs(match: MatchResult): Long {
        val min = match.groupValues[1].toLongOrNull() ?: 0L
        val sec = match.groupValues[2].toLongOrNull() ?: 0L
        val fracRaw = match.groupValues[3]
        val ms = when (fracRaw.length) {
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            3 -> fracRaw.toLongOrNull() ?: 0L
            else -> 0L
        }
        return min * 60_000L + sec * 1_000L + ms
    }

    private fun parseWordTimings(
        rawContent: String,
        baseLineMs: Long,
        timeShiftMs: Long
    ): List<LyricWord> {
        val wordMatches = wordTagRegex.findAll(rawContent).toList()
        if (wordMatches.isEmpty()) return emptyList()

        val words = mutableListOf<LyricWord>()
        val firstMatch = wordMatches.first()
        if (firstMatch.range.first > 0) {
            val prefix = rawContent.substring(0, firstMatch.range.first)
            if (prefix.isNotBlank()) {
                words.add(
                    LyricWord(
                        startMs = baseLineMs + timeShiftMs,
                        endMs = parseTimestampMs(firstMatch) + timeShiftMs,
                        text = prefix.trimStart()
                    )
                )
            }
        }

        for (i in wordMatches.indices) {
            val match = wordMatches[i]
            val startMs = parseTimestampMs(match) + timeShiftMs
            val endIdx = if (i + 1 < wordMatches.size) wordMatches[i + 1].range.first else rawContent.length
            val nextEndMs = if (i + 1 < wordMatches.size) parseTimestampMs(wordMatches[i + 1]) + timeShiftMs else null
            val seg = rawContent.substring(match.range.last + 1, endIdx)
            if (seg.isEmpty()) continue
            words.add(LyricWord(startMs = startMs, endMs = nextEndMs, text = seg))
        }

        if (words.isEmpty()) return emptyList()
        val trimmedFirst = words[0].copy(text = words[0].text.trimStart())
        words[0] = trimmedFirst
        val lastIdx = words.lastIndex
        words[lastIdx] = words[lastIdx].copy(text = words[lastIdx].text.trimEnd())
        return words.filter { it.text.isNotEmpty() }
    }

    fun hasDegenerateTimestamps(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val timestamps = mutableListOf<Long>()
        for (rawLine in raw.lineSequence()) {
            val line = rawLine.replace("\uFEFF", "").trim()
            if (line.isEmpty()) continue
            val matches = timeTagRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val plainText = line.replace(timeTagRegex, "").replace(wordTagRegex, "").trim()
            if (plainText.isEmpty()) continue
            matches.forEach { timestamps.add(parseTimestampMs(it)) }
        }
        return timestamps.size >= 2 && (timestamps.none { it > 0L } || timestamps.distinct().size < 2)
    }

    fun parse(raw: String?): ParsedLyrics? {
        if (raw.isNullOrBlank()) return null
        val synced = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()

        for (rawLine in raw.lineSequence()) {
            val line = rawLine.replace("\uFEFF", "").trim()
            if (line.isEmpty()) continue
            val matches = timeTagRegex.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val rawContent = line.replace(timeTagRegex, "").trim()
                val plainText = rawContent.replace(wordTagRegex, "").trim()
                if (plainText.isNotEmpty()) {
                    val firstLineMs = parseTimestampMs(matches.first())
                    for (m in matches) {
                        val lineMs = parseTimestampMs(m)
                        val words = parseWordTimings(
                            rawContent = rawContent,
                            baseLineMs = firstLineMs,
                            timeShiftMs = lineMs - firstLineMs
                        )
                        synced.add(LyricLine(timeMs = lineMs, text = plainText, words = words))
                    }
                }
            } else {
                val cleaned = line.replace(wordTagRegex, "").trim()
                if (cleaned.isNotEmpty()) {
                    plain.add(LyricLine(timeMs = null, text = cleaned))
                }
            }
        }

        return when {
            synced.isNotEmpty() -> {
                val distinctTimes = synced.mapNotNull { it.timeMs }.distinct()
                if (synced.size >= 2 && (distinctTimes.size < 2 || distinctTimes.all { it <= 0L })) {
                    ParsedLyrics(
                        isSynced = false,
                        lines = synced.map { LyricLine(timeMs = null, text = it.text, words = emptyList()) }
                    )
                } else {
                    ParsedLyrics(isSynced = true, lines = synced.sortedBy { it.timeMs ?: 0L })
                }
            }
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

    fun parseDeezerCoverCandidates(rawJson: String, targetTitle: String, targetArtist: String): List<CoverArtCandidate> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val data = root["data"] as? JsonArray ?: return emptyList()
            val normTargetTitle = TrackMatcher.normalize(targetTitle)
            val normTargetArtist = TrackMatcher.normalize(targetArtist)
            val rawTargetTitle = targetTitle.trim().lowercase()

            val scored = mutableListOf<Pair<CoverArtCandidate, Int>>()
            val seenUrls = HashSet<String>()
            for (el in data) {
                val obj = el as? JsonObject ?: continue
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val albumObj = obj["album"]?.jsonObject ?: continue
                val cover = albumObj["cover_xl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: albumObj["cover_big"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: albumObj["cover_medium"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: continue
                val preview = albumObj["cover_medium"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: cover
                val albumTitle = albumObj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

                val score = scoreMetadataMatch(title, artist, rawTargetTitle, normTargetTitle, normTargetArtist)
                if (score >= 2 && seenUrls.add(cover)) {
                    scored.add(
                        CoverArtCandidate(
                            coverUrl = cover,
                            previewUrl = preview,
                            title = title.ifBlank { targetTitle },
                            artist = artist.ifBlank { targetArtist },
                            album = albumTitle,
                            source = "Deezer"
                        ) to score
                    )
                }
            }
            scored.sortedByDescending { it.second }.map { it.first }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDeezerCover(rawJson: String, targetTitle: String, targetArtist: String): EnrichedArtwork? {
        return parseDeezerCoverCandidates(rawJson, targetTitle, targetArtist).firstOrNull()?.let {
            EnrichedArtwork(coverUrl = it.coverUrl, album = it.album)
        }
    }

    fun parseItunesCoverCandidates(rawJson: String, targetTitle: String, targetArtist: String): List<CoverArtCandidate> {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val results = root["results"] as? JsonArray ?: return emptyList()
            val normTargetTitle = TrackMatcher.normalize(targetTitle)
            val normTargetArtist = TrackMatcher.normalize(targetArtist)
            val rawTargetTitle = targetTitle.trim().lowercase()

            val scored = mutableListOf<Pair<CoverArtCandidate, Int>>()
            val seenUrls = HashSet<String>()
            for (el in results) {
                val obj = el as? JsonObject ?: continue
                val title = obj["trackName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val rawArt = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: continue
                val cover = rawArt.replace("100x100bb", "600x600bb")
                val preview = rawArt.replace("100x100bb", "300x300bb")
                val albumTitle = obj["collectionName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

                val score = scoreMetadataMatch(title, artist, rawTargetTitle, normTargetTitle, normTargetArtist)
                if (score >= 2 && seenUrls.add(cover)) {
                    scored.add(
                        CoverArtCandidate(
                            coverUrl = cover,
                            previewUrl = preview,
                            title = title.ifBlank { targetTitle },
                            artist = artist.ifBlank { targetArtist },
                            album = albumTitle,
                            source = "iTunes"
                        ) to score
                    )
                }
            }
            scored.sortedByDescending { it.second }.map { it.first }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseItunesCover(rawJson: String, targetTitle: String, targetArtist: String): EnrichedArtwork? {
        return parseItunesCoverCandidates(rawJson, targetTitle, targetArtist).firstOrNull()?.let {
            EnrichedArtwork(coverUrl = it.coverUrl, album = it.album)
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

private sealed interface HttpFetchResult {
    data class Ok(val body: String) : HttpFetchResult
    data object NotFound : HttpFetchResult
    data class Error(val failure: MetadataLookupResult.Failure) : HttpFetchResult
}

internal fun classifyNetworkFailure(error: Throwable? = null, httpCode: Int? = null): MetadataLookupResult.Failure {
    if (httpCode != null) {
        return when (httpCode) {
            404 -> MetadataLookupResult.Failure(MetadataLookupFailure.NOT_FOUND)
            429 -> MetadataLookupResult.Failure(MetadataLookupFailure.RATE_LIMITED, "HTTP 429")
            in 400..599 -> MetadataLookupResult.Failure(MetadataLookupFailure.SERVER_ERROR, "HTTP $httpCode")
            else -> MetadataLookupResult.Failure(MetadataLookupFailure.UNKNOWN, "HTTP $httpCode")
        }
    }
    return when (error) {
        is UnknownHostException,
        is ConnectException,
        is NoRouteToHostException,
        is SocketException -> MetadataLookupResult.Failure(MetadataLookupFailure.NO_INTERNET)
        is SocketTimeoutException,
        is InterruptedIOException -> MetadataLookupResult.Failure(MetadataLookupFailure.TIMEOUT)
        null -> MetadataLookupResult.Failure(MetadataLookupFailure.UNKNOWN)
        else -> MetadataLookupResult.Failure(MetadataLookupFailure.UNKNOWN, error.message)
    }
}

private fun executeJsonFetch(client: OkHttpClient, url: String, userAgent: String): HttpFetchResult {
    return try {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", userAgent)
            .build()
        client.newCall(req).execute().use { resp ->
            when {
                resp.isSuccessful -> HttpFetchResult.Ok(resp.body?.string().orEmpty())
                resp.code == 404 -> HttpFetchResult.NotFound
                else -> HttpFetchResult.Error(classifyNetworkFailure(httpCode = resp.code))
            }
        }
    } catch (e: Exception) {
        HttpFetchResult.Error(classifyNetworkFailure(error = e))
    }
}

private fun pickMostSpecificFailure(failures: List<MetadataLookupResult.Failure>): MetadataLookupResult.Failure {
    val priority = listOf(
        MetadataLookupFailure.NO_INTERNET,
        MetadataLookupFailure.TIMEOUT,
        MetadataLookupFailure.RATE_LIMITED,
        MetadataLookupFailure.SERVER_ERROR,
        MetadataLookupFailure.UNKNOWN,
        MetadataLookupFailure.INVALID_QUERY,
        MetadataLookupFailure.NOT_FOUND
    )
    return failures.minByOrNull { f -> priority.indexOf(f.reason).takeIf { it >= 0 } ?: priority.size }
        ?: MetadataLookupResult.Failure(MetadataLookupFailure.NOT_FOUND)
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

    suspend fun searchArtworkCandidates(
        title: String,
        artist: String
    ): MetadataLookupResult<List<CoverArtCandidate>> = coroutineScope {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) {
            return@coroutineScope MetadataLookupResult.Failure(MetadataLookupFailure.INVALID_QUERY)
        }
        val query = "$cleanArtist $cleanTitle".trim()
        val enc = URLEncoder.encode(query, "UTF-8")

        val deezerDeferred = async(Dispatchers.IO) {
            when (val res = executeJsonFetch(client, "https://api.deezer.com/search?q=$enc&limit=8", KodaNewPipeDownloader.USER_AGENT)) {
                is HttpFetchResult.Ok -> Result.success(MetadataJsonParsers.parseDeezerCoverCandidates(res.body, cleanTitle, cleanArtist))
                HttpFetchResult.NotFound -> Result.success(emptyList())
                is HttpFetchResult.Error -> Result.failure(MetadataLookupException(res.failure))
            }
        }
        val itunesDeferred = async(Dispatchers.IO) {
            when (val res = executeJsonFetch(client, "https://itunes.apple.com/search?term=$enc&media=music&entity=song&limit=8", KodaNewPipeDownloader.USER_AGENT)) {
                is HttpFetchResult.Ok -> Result.success(MetadataJsonParsers.parseItunesCoverCandidates(res.body, cleanTitle, cleanArtist))
                HttpFetchResult.NotFound -> Result.success(emptyList())
                is HttpFetchResult.Error -> Result.failure(MetadataLookupException(res.failure))
            }
        }

        val dRes = deezerDeferred.await()
        val iRes = itunesDeferred.await()

        val merged = mutableListOf<CoverArtCandidate>()
        val seenUrls = HashSet<String>()
        val seenAlbumSource = HashSet<String>()
        val rawLists = listOfNotNull(dRes.getOrNull(), iRes.getOrNull())
        for (list in rawLists) {
            for (cand in list) {
                val urlKey = cand.coverUrl.substringBefore('?').lowercase()
                val albumKey = "${cand.source}|${TrackMatcher.normalize(cand.album.orEmpty())}|${TrackMatcher.normalize(cand.artist)}"
                if (seenUrls.add(urlKey) && (cand.album.isNullOrBlank() || seenAlbumSource.add(albumKey))) {
                    merged.add(cand)
                }
            }
        }

        if (merged.isNotEmpty()) {
            return@coroutineScope MetadataLookupResult.Success(merged.take(10))
        }

        val anyCleanResponse = dRes.isSuccess || iRes.isSuccess
        if (anyCleanResponse) {
            MetadataLookupResult.Failure(MetadataLookupFailure.NOT_FOUND)
        } else {
            val failures = listOfNotNull(
                (dRes.exceptionOrNull() as? MetadataLookupException)?.failure,
                (iRes.exceptionOrNull() as? MetadataLookupException)?.failure
            )
            pickMostSpecificFailure(failures)
        }
    }

    suspend fun findArtwork(title: String, artist: String): EnrichedArtwork? {
        return when (val res = searchArtworkCandidates(title, artist)) {
            is MetadataLookupResult.Success -> res.data.firstOrNull()?.let {
                EnrichedArtwork(coverUrl = it.coverUrl, album = it.album)
            }
            is MetadataLookupResult.Failure -> null
        }
    }

    suspend fun downloadBytesDetailed(url: String?): MetadataLookupResult<ByteArray> =
        withContext(Dispatchers.IO) {
            if (url.isNullOrBlank()) {
                return@withContext MetadataLookupResult.Failure(MetadataLookupFailure.NOT_FOUND)
            }
            synchronized(coverBytesCache) {
                coverBytesCache[url]?.let { return@withContext MetadataLookupResult.Success(it) }
            }
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext classifyNetworkFailure(httpCode = resp.code)
                    }
                    val bytes = resp.body?.bytes()?.takeIf { it.isNotEmpty() }
                        ?: return@withContext MetadataLookupResult.Failure(MetadataLookupFailure.NOT_FOUND)
                    synchronized(coverBytesCache) {
                        coverBytesCache[url] = bytes
                    }
                    MetadataLookupResult.Success(bytes)
                }
            } catch (e: Exception) {
                classifyNetworkFailure(error = e)
            }
        }

    suspend fun downloadBytes(url: String?): ByteArray? = downloadBestCoverBytes(primaryUrl = url, fallbackUrl = url)

    suspend fun downloadBestCoverBytes(primaryUrl: String?, fallbackUrl: String?): ByteArray? =
        withContext(Dispatchers.IO) {
            (downloadBytesDetailed(primaryUrl) as? MetadataLookupResult.Success)?.data?.let { return@withContext it }
            if (!fallbackUrl.isNullOrBlank()) {
                val upgraded = MetadataJsonParsers.upgradeSoundCloudArtUrl(fallbackUrl)
                if (!upgraded.isNullOrBlank() && upgraded != fallbackUrl) {
                    (downloadBytesDetailed(upgraded) as? MetadataLookupResult.Success)?.data?.let { return@withContext it }
                }
                if (fallbackUrl != primaryUrl) {
                    (downloadBytesDetailed(fallbackUrl) as? MetadataLookupResult.Success)?.data?.let { return@withContext it }
                }
            }
            null
        }

    private fun fetchBody(url: String): String? =
        (executeJsonFetch(client, url, KodaNewPipeDownloader.USER_AGENT) as? HttpFetchResult.Ok)?.body
}

private class MetadataLookupException(val failure: MetadataLookupResult.Failure) : Exception(failure.detail)

@Singleton
class LrclibLyricsResolver @Inject constructor(
    httpClient: OkHttpClient
) {
    private val client: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .build()

    private data class ProviderOutcome<T>(
        val value: T? = null,
        val gotCleanResponse: Boolean = false,
        val failure: MetadataLookupResult.Failure? = null
    )

    suspend fun findLyricsDetailed(
        title: String,
        artist: String,
        durationMs: Long? = null
    ): MetadataLookupResult<String> = withContext(Dispatchers.IO) {
        val rawTitle = title.trim()
        if (rawTitle.isEmpty()) {
            return@withContext MetadataLookupResult.Failure(MetadataLookupFailure.INVALID_QUERY)
        }
        val cleanTitle = MultiSourceLyricsParsers.cleanTrackTitleForLyrics(rawTitle).ifBlank { rawTitle }
        val cleanArtist = MultiSourceLyricsParsers.cleanArtistForLyrics(artist)
        val rawArtistClean = artist.trim().takeUnless {
            it.equals("Unknown artist", ignoreCase = true) || it.equals("<unknown>", ignoreCase = true)
        }.orEmpty()
        val displayArtist = cleanArtist.ifBlank { rawArtistClean }

        var gotCleanResponse = false
        val failures = mutableListOf<MetadataLookupResult.Failure>()

        // Tier 1: parallel synced / word-by-word lookup across Apple Music (Paxsenix), BetterLyrics, LRCLIB, and NetEase (YRC + LRC).
        val appleOut: ProviderOutcome<String>
        val lrclibOut: ProviderOutcome<Pair<String?, String?>>
        val betterOut: ProviderOutcome<String>
        val netEaseOut: ProviderOutcome<String>
        coroutineScope {
            val appleDef = async(Dispatchers.IO) {
                fetchFromAppleMusicPaxsenix(cleanTitle, displayArtist, durationMs)
            }
            val lrclibDef = async(Dispatchers.IO) {
                fetchFromLrclib(rawTitle, cleanTitle, displayArtist, durationMs)
            }
            val betterDef = async(Dispatchers.IO) {
                fetchFromBetterLyrics(cleanTitle, displayArtist)
            }
            val netEaseDef = async(Dispatchers.IO) {
                fetchFromNetEase(cleanTitle, displayArtist, durationMs)
            }
            appleOut = appleDef.await()
            lrclibOut = lrclibDef.await()
            betterOut = betterDef.await()
            netEaseOut = netEaseDef.await()
        }

        if (appleOut.gotCleanResponse || lrclibOut.gotCleanResponse || betterOut.gotCleanResponse || netEaseOut.gotCleanResponse) {
            gotCleanResponse = true
        }
        appleOut.failure?.let(failures::add)
        lrclibOut.failure?.let(failures::add)
        betterOut.failure?.let(failures::add)
        netEaseOut.failure?.let(failures::add)

        val appleSynced = appleOut.value
        val (lrclibSynced, lrclibPlain) = lrclibOut.value ?: (null to null)
        val betterSynced = betterOut.value
        val netEaseSynced = netEaseOut.value

        val bestSynced = pickBestSynced(appleSynced, betterSynced, netEaseSynced, lrclibSynced)
        if (!bestSynced.isNullOrBlank()) {
            return@withContext MetadataLookupResult.Success(bestSynced)
        }

        // Tier 2: plain lyrics fallback (LRCLIB plain first, then Genius + Lyrics.ovh in parallel).
        if (!lrclibPlain.isNullOrBlank()) {
            return@withContext MetadataLookupResult.Success(lrclibPlain)
        }

        val (geniusOut, ovhOut) = coroutineScope {
            val geniusDef = async(Dispatchers.IO) {
                fetchFromGenius(cleanTitle, displayArtist)
            }
            val ovhDef = async(Dispatchers.IO) {
                fetchFromLyricsOvh(cleanTitle, displayArtist)
            }
            geniusDef.await() to ovhDef.await()
        }

        if (geniusOut.gotCleanResponse || ovhOut.gotCleanResponse) {
            gotCleanResponse = true
        }
        geniusOut.failure?.let(failures::add)
        ovhOut.failure?.let(failures::add)

        val bestPlain = geniusOut.value ?: ovhOut.value
        if (!bestPlain.isNullOrBlank()) {
            return@withContext MetadataLookupResult.Success(bestPlain)
        }

        if (gotCleanResponse) {
            MetadataLookupResult.Failure(MetadataLookupFailure.NOT_FOUND)
        } else {
            pickMostSpecificFailure(failures)
        }
    }

    private fun isWordSynced(raw: String?): Boolean =
        !raw.isNullOrBlank() && raw.contains('<') && raw.contains('>')

    private fun pickBestSynced(
        appleSynced: String?,
        betterSynced: String?,
        netEaseSynced: String?,
        lrclibSynced: String?
    ): String? = when {
        isWordSynced(appleSynced) -> appleSynced
        isWordSynced(betterSynced) -> betterSynced
        isWordSynced(netEaseSynced) -> netEaseSynced
        isWordSynced(lrclibSynced) -> lrclibSynced
        !appleSynced.isNullOrBlank() -> appleSynced
        !lrclibSynced.isNullOrBlank() -> lrclibSynced
        !netEaseSynced.isNullOrBlank() -> netEaseSynced
        !betterSynced.isNullOrBlank() -> betterSynced
        else -> null
    }

    suspend fun findWordSyncedLyrics(
        title: String,
        artist: String,
        durationMs: Long? = null
    ): String? = withContext(Dispatchers.IO) {
        val rawTitle = title.trim()
        if (rawTitle.isEmpty()) return@withContext null
        val cleanTitle = MultiSourceLyricsParsers.cleanTrackTitleForLyrics(rawTitle).ifBlank { rawTitle }
        val cleanArtist = MultiSourceLyricsParsers.cleanArtistForLyrics(artist)
        val displayArtist = cleanArtist.ifBlank {
            artist.trim().takeUnless {
                it.equals("Unknown artist", ignoreCase = true) || it.equals("<unknown>", ignoreCase = true)
            }.orEmpty()
        }
        val (appleOut, betterOut, netEaseOut) = coroutineScope {
            val appleDef = async(Dispatchers.IO) {
                fetchFromAppleMusicPaxsenix(cleanTitle, displayArtist, durationMs)
            }
            val betterDef = async(Dispatchers.IO) {
                fetchFromBetterLyrics(cleanTitle, displayArtist)
            }
            val netEaseDef = async(Dispatchers.IO) {
                fetchFromNetEase(cleanTitle, displayArtist, durationMs)
            }
            Triple(appleDef.await(), betterDef.await(), netEaseDef.await())
        }
        when {
            isWordSynced(appleOut.value) -> appleOut.value
            isWordSynced(betterOut.value) -> betterOut.value
            isWordSynced(netEaseOut.value) -> netEaseOut.value
            else -> null
        }
    }

    private fun fetchFromAppleMusicPaxsenix(
        title: String,
        artist: String,
        durationMs: Long?
    ): ProviderOutcome<String> {
        val query = "$artist $title".trim()
        if (query.isEmpty()) return ProviderOutcome(gotCleanResponse = false)
        return try {
            val encQ = URLEncoder.encode(query, "UTF-8")
            val searchReq = Request.Builder()
                .url("https://itunes.apple.com/search?term=$encQ&media=music&entity=song&limit=6")
                .header("Accept", "application/json")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            val trackId = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return if (resp.code == 404) {
                        ProviderOutcome(gotCleanResponse = true)
                    } else {
                        ProviderOutcome(failure = classifyNetworkFailure(httpCode = resp.code))
                    }
                }
                MultiSourceLyricsParsers.pickItunesTrackId(
                    searchJson = resp.body?.string().orEmpty(),
                    targetTitle = title,
                    targetArtist = artist,
                    targetDurationMs = durationMs
                )
            } ?: return ProviderOutcome(gotCleanResponse = true)

            val lyricReq = Request.Builder()
                .url("https://lyrics.paxsenix.org/apple-music/lyrics?id=$trackId")
                .header("Accept", "application/json")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            client.newCall(lyricReq).execute().use { resp ->
                when {
                    resp.isSuccessful -> {
                        val parsed = MultiSourceLyricsParsers.parsePaxsenixAppleMusicJson(resp.body?.string().orEmpty())
                        ProviderOutcome(value = parsed, gotCleanResponse = true)
                    }
                    // Paxsenix returns 401/404/503 when a track is uncached or absent.
                    resp.code == 401 || resp.code == 404 || resp.code == 503 -> ProviderOutcome(gotCleanResponse = true)
                    else -> ProviderOutcome(failure = classifyNetworkFailure(httpCode = resp.code))
                }
            }
        } catch (e: Exception) {
            ProviderOutcome(failure = classifyNetworkFailure(error = e))
        }
    }

    private fun fetchFromLrclib(
        rawTitle: String,
        cleanTitle: String,
        artist: String,
        durationMs: Long?
    ): ProviderOutcome<Pair<String?, String?>> {
        val ua = "KodaPlayer/1.1 (https://github.com/thedreamty/koda)"
        var gotClean = false
        var bestPlain: String? = null
        val localFailures = mutableListOf<MetadataLookupResult.Failure>()

        if (artist.isNotEmpty()) {
            val encA = URLEncoder.encode(artist, "UTF-8")
            val encT = URLEncoder.encode(cleanTitle, "UTF-8")
            val durParam = if (durationMs != null && durationMs > 0L) "&duration=${durationMs / 1_000L}" else ""
            when (val res = executeJsonFetch(client, "https://lrclib.net/api/get?artist_name=$encA&track_name=$encT$durParam", ua)) {
                is HttpFetchResult.Ok -> {
                    gotClean = true
                    val (synced, plain) = MultiSourceLyricsParsers.parseLrclibScored(res.body, cleanTitle, artist, durationMs)
                    if (!synced.isNullOrBlank()) return ProviderOutcome(synced to plain, gotCleanResponse = true)
                    if (!plain.isNullOrBlank()) bestPlain = plain
                }
                HttpFetchResult.NotFound -> gotClean = true
                is HttpFetchResult.Error -> localFailures.add(res.failure)
            }
        }

        val queries = linkedSetOf(
            "$artist $cleanTitle".trim(),
            "$artist $rawTitle".trim()
        ).filter { it.isNotEmpty() }

        for (q in queries) {
            val encQ = URLEncoder.encode(q, "UTF-8")
            when (val res = executeJsonFetch(client, "https://lrclib.net/api/search?q=$encQ", ua)) {
                is HttpFetchResult.Ok -> {
                    gotClean = true
                    val (synced, plain) = MultiSourceLyricsParsers.parseLrclibScored(res.body, cleanTitle, artist, durationMs)
                    if (!synced.isNullOrBlank()) return ProviderOutcome(synced to (plain ?: bestPlain), gotCleanResponse = true)
                    if (bestPlain.isNullOrBlank() && !plain.isNullOrBlank()) bestPlain = plain
                }
                HttpFetchResult.NotFound -> gotClean = true
                is HttpFetchResult.Error -> localFailures.add(res.failure)
            }
        }

        return ProviderOutcome(
            value = null to bestPlain,
            gotCleanResponse = gotClean,
            failure = if (!gotClean) pickMostSpecificFailure(localFailures) else null
        )
    }

    private fun fetchFromBetterLyrics(title: String, artist: String): ProviderOutcome<String> {
        if (artist.isEmpty()) return ProviderOutcome(gotCleanResponse = false)
        val encT = URLEncoder.encode(title, "UTF-8")
        val encA = URLEncoder.encode(artist, "UTF-8")
        val url = "https://lyrics-api.boidu.dev/getLyrics?s=$encT&a=$encA"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                when {
                    resp.isSuccessful -> {
                        val parsed = MultiSourceLyricsParsers.parseBetterLyricsTtmlJson(resp.body?.string().orEmpty())
                        ProviderOutcome(value = parsed, gotCleanResponse = true)
                    }
                    // BetterLyrics returns 401/404 when a track is absent from its catalog.
                    resp.code == 401 || resp.code == 404 -> ProviderOutcome(gotCleanResponse = true)
                    else -> ProviderOutcome(failure = classifyNetworkFailure(httpCode = resp.code))
                }
            }
        } catch (e: Exception) {
            ProviderOutcome(failure = classifyNetworkFailure(error = e))
        }
    }

    private fun fetchFromNetEase(title: String, artist: String, durationMs: Long?): ProviderOutcome<String> {
        val query = "$artist $title".trim()
        if (query.isEmpty()) return ProviderOutcome(gotCleanResponse = false)
        return try {
            val body = FormBody.Builder()
                .add("s", query)
                .add("type", "1")
                .add("limit", "6")
                .build()
            val searchReq = Request.Builder()
                .url("https://music.163.com/api/cloudsearch/pc")
                .post(body)
                .header("Accept", "application/json")
                .header("Referer", "https://music.163.com/")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            val songId = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return if (resp.code == 404) {
                        ProviderOutcome(gotCleanResponse = true)
                    } else {
                        ProviderOutcome(failure = classifyNetworkFailure(httpCode = resp.code))
                    }
                }
                MultiSourceLyricsParsers.pickNetEaseSongId(
                    searchJson = resp.body?.string().orEmpty(),
                    targetTitle = title,
                    targetArtist = artist,
                    targetDurationMs = durationMs
                )
            } ?: return ProviderOutcome(gotCleanResponse = true)

            val lyricReq = Request.Builder()
                .url("https://music.163.com/api/song/lyric?id=$songId&lv=1&kv=1&yv=1&tv=-1")
                .header("Accept", "application/json")
                .header("Referer", "https://music.163.com/")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            client.newCall(lyricReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return ProviderOutcome(gotCleanResponse = resp.code == 404)
                }
                val lrc = MultiSourceLyricsParsers.parseNetEaseLyricJson(resp.body?.string().orEmpty())
                ProviderOutcome(value = lrc, gotCleanResponse = true)
            }
        } catch (e: Exception) {
            ProviderOutcome(failure = classifyNetworkFailure(error = e))
        }
    }

    private fun fetchFromGenius(title: String, artist: String): ProviderOutcome<String> {
        val query = "$artist $title".trim()
        if (query.isEmpty()) return ProviderOutcome(gotCleanResponse = false)
        return try {
            val encQ = URLEncoder.encode(query, "UTF-8")
            val searchReq = Request.Builder()
                .url("https://genius.com/api/search/song?q=$encQ")
                .header("Accept", "application/json")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            val songUrl = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return if (resp.code == 404) {
                        ProviderOutcome(gotCleanResponse = true)
                    } else {
                        ProviderOutcome(failure = classifyNetworkFailure(httpCode = resp.code))
                    }
                }
                MultiSourceLyricsParsers.pickGeniusSongUrl(resp.body?.string().orEmpty(), title, artist)
            } ?: return ProviderOutcome(gotCleanResponse = true)

            val pageReq = Request.Builder()
                .url(songUrl)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("User-Agent", KodaNewPipeDownloader.USER_AGENT)
                .build()
            client.newCall(pageReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return ProviderOutcome(gotCleanResponse = resp.code == 404)
                }
                val text = MultiSourceLyricsParsers.extractGeniusLyricsFromHtml(resp.body?.string().orEmpty())
                ProviderOutcome(value = text, gotCleanResponse = true)
            }
        } catch (e: Exception) {
            ProviderOutcome(failure = classifyNetworkFailure(error = e))
        }
    }

    private fun fetchFromLyricsOvh(title: String, artist: String): ProviderOutcome<String> {
        if (artist.isEmpty()) return ProviderOutcome(gotCleanResponse = false)
        val encA = URLEncoder.encode(artist, "UTF-8").replace("+", "%20")
        val encT = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        return when (val res = executeJsonFetch(client, "https://api.lyrics.ovh/v1/$encA/$encT", KodaNewPipeDownloader.USER_AGENT)) {
            is HttpFetchResult.Ok -> ProviderOutcome(
                value = MultiSourceLyricsParsers.parseLyricsOvhJson(res.body),
                gotCleanResponse = true
            )
            HttpFetchResult.NotFound -> ProviderOutcome(gotCleanResponse = true)
            is HttpFetchResult.Error -> ProviderOutcome(failure = res.failure)
        }
    }

    suspend fun findLyrics(title: String, artist: String, durationMs: Long? = null): String? =
        (findLyricsDetailed(title, artist, durationMs) as? MetadataLookupResult.Success)?.data
}

@Singleton
class ArtistInfoResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    httpClient: OkHttpClient,
    private val youTubeAudioEngine: YouTubeAudioEngine,
    private val settingsRepository: SettingsRepository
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

        val saveLocally = settingsRepository.settings.first().saveArtworkLocally
        val remoteAvatar = profile?.avatarUrl?.takeIf { it.isNotBlank() }
        val resolvedAvatar = when {
            saveLocally && existingLocalUri != null -> existingLocalUri
            saveLocally && remoteAvatar != null -> cacheAvatarLocally(key, remoteAvatar)
            !saveLocally && remoteAvatar != null -> remoteAvatar
            existingLocalUri != null -> existingLocalUri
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
