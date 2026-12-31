package dev.koda.data.importer

import dev.koda.data.library.AudioMetadataSanitizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale
import kotlin.math.abs

object MultiSourceLyricsParsers {
    private val json = Json { ignoreUnknownKeys = true }

    private val noiseBracketRegex = Regex(
        """\s*[\(\[]\s*(?:(?:feat\.?|ft\.?|featuring)\s+[^\)\]]+|official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?\s*video|visualizer)|lyrics?|audio|video|hd|4k|hq|mv|live(?:\s+at[^\)\]]*)?|remaster(?:ed)?(?:\s+\d{4})?|explicit|clean|radio\s+edit|album\s+version|single\s+version|slowed(?:\s*\+\s*reverb)?|sped\s+up|nightcore|instrumental|karaoke|bonus\s+track|prod\.?[^\)\]]*)\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val trailingDashNoiseRegex = Regex(
        """\s+-\s+(?:official\s+(?:video|audio|lyric\s*video)|remaster(?:ed)?(?:\s+\d{4})?|radio\s+edit|single\s+version|album\s+version|explicit|clean|live(?:\s+at.*)?)$""",
        RegexOption.IGNORE_CASE
    )
    private val emptyBracketsRegex = Regex("""\s*[\(\[]\s*[\)\]]""")
    private val multiSpaceRegex = Regex("""\s{2,}""")

    private val ttmlParagraphRegex = Regex(
        """<p\b([^>]*)>(.*?)</p>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val beginAttrRegex = Regex("""\bbegin\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val bgSpanRegex = Regex(
        """<span\b[^>]*\bttm:role\s*=\s*["']x-bg["'][^>]*>.*?</span>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val ttmlSpanRegex = Regex(
        """<span\b([^>]*)>(.*?)</span>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val brTagRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val multiNewlineRegex = Regex("""\n{3,}""")
    private val lrcTimeLineRegex = Regex("""^\[(\d{1,2}:\d{2}(?:[.:]\d{1,3})?)\](.*)$""")
    private val netEaseYrcLineRegex = Regex("""^\[(\d+),\d+\](.*)$""")
    private val netEaseYrcTokenRegex = Regex("""\((\d+),\d+,\d+\)([^\(]*)""")
    private val netEaseCreditRegex = Regex(
        """^(?:作词|作曲|编曲|制作人|混音|母带|录音|监制|配唱制作人|和声|吉他|贝斯|鼓|键盘|弦乐|合成器|封面|统筹|策划|出品|发行|OP|SP)\s*[:：]|^纯音乐[，,\s]*请欣赏"""
    )

    private val numericEntityRegex = Regex("""&#(\d+);""")
    private val hexEntityRegex = Regex("""&#x([0-9a-fA-F]+);""")
    private val ttmlTimingNoneRegex = Regex("""\btiming\s*=\s*["']None["']""", RegexOption.IGNORE_CASE)

    private fun hasValidSyncedTimestamps(timestamps: List<Long>): Boolean {
        if (timestamps.size < 2) return false
        return timestamps.any { it > 0L } && timestamps.distinct().size >= 2
    }

    fun cleanTrackTitleForLyrics(rawTitle: String): String {
        var s = rawTitle.trim()
        if (s.isEmpty()) return ""
        s = s.replace(noiseBracketRegex, " ")
        s = s.replace(trailingDashNoiseRegex, "")
        s = s.replace(emptyBracketsRegex, " ")
        s = s.replace(multiSpaceRegex, " ")
        return s.trim()
    }

    fun cleanArtistForLyrics(rawArtist: String): String {
        val trimmed = rawArtist.trim()
        if (trimmed.isEmpty() || isPlaceholderArtist(trimmed)) return ""
        val primary = AudioMetadataSanitizer.primaryArtistName(trimmed).trim()
        return if (primary.isEmpty() || isPlaceholderArtist(primary)) "" else primary
    }

    private fun isPlaceholderArtist(name: String): Boolean {
        val low = name.lowercase(Locale.ROOT)
        return low == "unknown artist" || low == "<unknown>" || low == "unknown" || low == "various artists"
    }

    fun parseLrclibScored(
        rawJson: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long?
    ): Pair<String?, String?> {
        return try {
            val el = json.parseToJsonElement(rawJson)
            when (el) {
                is JsonObject -> {
                    val synced = el["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    val plain = el["plainLyrics"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    synced to plain
                }
                is JsonArray -> {
                    val normTargetTitle = TrackMatcher.normalize(cleanTrackTitleForLyrics(targetTitle).ifBlank { targetTitle })
                    val normTargetArtist = TrackMatcher.normalize(cleanArtistForLyrics(targetArtist))
                    var bestSynced: String? = null
                    var bestSyncedScore = Int.MIN_VALUE
                    var bestPlain: String? = null
                    var bestPlainScore = Int.MIN_VALUE

                    for (item in el) {
                        val obj = item as? JsonObject ?: continue
                        if (obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true) continue
                        val candTitle = obj["trackName"]?.jsonPrimitive?.contentOrNull
                            ?: obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val candArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val candDurMs = obj["duration"]?.jsonPrimitive?.doubleOrNull?.let { (it * 1_000.0).toLong() }

                        val baseScore = scoreLyricsCandidate(
                            candTitle = candTitle,
                            candArtist = candArtist,
                            candDurationMs = candDurMs,
                            normTargetTitle = normTargetTitle,
                            normTargetArtist = normTargetArtist,
                            targetDurationMs = targetDurationMs
                        )
                        if (baseScore <= 0) continue

                        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

                        if (synced != null) {
                            val bonus = if (synced.contains('<') && synced.contains('>')) 2 else 0
                            val sc = baseScore + bonus
                            if (sc > bestSyncedScore) {
                                bestSyncedScore = sc
                                bestSynced = synced
                            }
                        }
                        if (plain != null && baseScore > bestPlainScore) {
                            bestPlainScore = baseScore
                            bestPlain = plain
                        }
                    }
                    bestSynced to bestPlain
                }
                else -> null to null
            }
        } catch (_: Exception) {
            null to null
        }
    }

    fun parseBetterLyricsTtmlJson(rawJson: String): String? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val ttml = root["ttml"]?.jsonPrimitive?.contentOrNull?.trim()
            if (ttml.isNullOrEmpty()) null else ttmlToEnhancedLrc(ttml)
        } catch (_: Exception) {
            null
        }
    }

    fun ttmlToEnhancedLrc(ttml: String): String? {
        if (ttmlTimingNoneRegex.containsMatchIn(ttml)) return null
        val lines = mutableListOf<String>()
        val lineTimestamps = mutableListOf<Long>()
        for (pMatch in ttmlParagraphRegex.findAll(ttml)) {
            val pAttrs = pMatch.groupValues[1]
            val pBodyRaw = pMatch.groupValues[2]
            val lineStartMs = beginAttrRegex.find(pAttrs)?.groupValues?.get(1)?.let(::parseTtmlTimeMs)
                ?: continue

            // Drop background-vocal sub-spans so timestamps stay strictly monotonic.
            val pBody = pBodyRaw.replace(bgSpanRegex, "")
            val spanMatches = ttmlSpanRegex.findAll(pBody).toList()
            val timedTokens = mutableListOf<Pair<Long?, String>>()

            if (spanMatches.isNotEmpty()) {
                for (i in spanMatches.indices) {
                    val m = spanMatches[i]
                    val spanStartMs = beginAttrRegex.find(m.groupValues[1])?.groupValues?.get(1)?.let(::parseTtmlTimeMs)
                    var tokenText = unescapeHtml(m.groupValues[2].replace(htmlTagRegex, "")).replace("\uFEFF", "")
                    // Preserve literal whitespace between </span> and the next <span> so syllables stay joined.
                    val betweenStart = m.range.last + 1
                    val betweenEnd = if (i + 1 < spanMatches.size) spanMatches[i + 1].range.first else pBody.length
                    if (betweenEnd > betweenStart && pBody.substring(betweenStart, betweenEnd).any { it.isWhitespace() }) {
                        if (!tokenText.endsWith(' ')) tokenText += " "
                    }
                    if (tokenText.isNotEmpty()) {
                        timedTokens.add(spanStartMs to tokenText)
                    }
                }
            }

            val hasWordSync = timedTokens.any { it.first != null }
            val linePrefix = "[${formatLrcTimestamp(lineStartMs)}]"
            val built = if (hasWordSync) {
                val sb = StringBuilder(linePrefix)
                var prevTimeMs = lineStartMs
                for ((tOpt, text) in timedTokens) {
                    val t = tOpt ?: prevTimeMs
                    prevTimeMs = t
                    sb.append('<').append(formatLrcTimestamp(t)).append('>').append(text)
                }
                sb.toString().trimEnd()
            } else {
                val plain = unescapeHtml(pBody.replace(htmlTagRegex, "")).replace("\uFEFF", "").replace(multiSpaceRegex, " ").trim()
                if (plain.isEmpty()) continue
                "$linePrefix$plain"
            }

            val textCheck = built.removePrefix(linePrefix).replace(Regex("""<\d{2}:\d{2}\.\d{2}>"""), "").trim()
            if (textCheck.isNotEmpty()) {
                lines.add(built)
                lineTimestamps.add(lineStartMs)
            }
        }
        return if (lines.size >= 2 && hasValidSyncedTimestamps(lineTimestamps)) lines.joinToString("\n") else null
    }

    fun pickNetEaseSongId(
        searchJson: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long?
    ): Long? {
        return try {
            val root = json.parseToJsonElement(searchJson).jsonObject
            val songs = (root["result"] as? JsonObject)?.get("songs") as? JsonArray ?: return null
            val normTargetTitle = TrackMatcher.normalize(cleanTrackTitleForLyrics(targetTitle).ifBlank { targetTitle })
            val normTargetArtist = TrackMatcher.normalize(cleanArtistForLyrics(targetArtist))

            var bestId: Long? = null
            var bestScore = Int.MIN_VALUE
            for (el in songs) {
                val obj = el as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.longOrNull ?: continue
                val title = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artistsArr = obj["ar"] as? JsonArray ?: obj["artists"] as? JsonArray
                val artistsText = artistsArr?.mapNotNull {
                    (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
                }?.joinToString(", ").orEmpty()
                val durMs = obj["dt"]?.jsonPrimitive?.longOrNull
                    ?: obj["duration"]?.jsonPrimitive?.longOrNull

                val score = scoreLyricsCandidate(
                    candTitle = title,
                    candArtist = artistsText,
                    candDurationMs = durMs,
                    normTargetTitle = normTargetTitle,
                    normTargetArtist = normTargetArtist,
                    targetDurationMs = targetDurationMs
                )
                if (score >= 4 && score > bestScore) {
                    bestScore = score
                    bestId = id
                }
            }
            bestId
        } catch (_: Exception) {
            null
        }
    }

    fun pickItunesTrackId(
        searchJson: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long?
    ): Long? {
        return try {
            val root = json.parseToJsonElement(searchJson).jsonObject
            val results = root["results"] as? JsonArray ?: return null
            val normTargetTitle = TrackMatcher.normalize(cleanTrackTitleForLyrics(targetTitle).ifBlank { targetTitle })
            val normTargetArtist = TrackMatcher.normalize(cleanArtistForLyrics(targetArtist))

            var bestId: Long? = null
            var bestScore = Int.MIN_VALUE
            for (el in results) {
                val obj = el as? JsonObject ?: continue
                val id = obj["trackId"]?.jsonPrimitive?.longOrNull ?: continue
                val title = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val durMs = obj["trackTimeMillis"]?.jsonPrimitive?.longOrNull
                val lowTitle = title.lowercase(Locale.ROOT)
                val targetLow = targetTitle.lowercase(Locale.ROOT)
                val bootlegPenalty = if (
                    (lowTitle.contains("slowed") && !targetLow.contains("slowed")) ||
                    (lowTitle.contains("sped up") && !targetLow.contains("sped up")) ||
                    (lowTitle.contains("nightcore") && !targetLow.contains("nightcore"))
                ) 6 else 0

                val score = scoreLyricsCandidate(
                    candTitle = title,
                    candArtist = artist,
                    candDurationMs = durMs,
                    normTargetTitle = normTargetTitle,
                    normTargetArtist = normTargetArtist,
                    targetDurationMs = targetDurationMs
                ) - bootlegPenalty
                if (score >= 4 && score > bestScore) {
                    bestScore = score
                    bestId = id
                }
            }
            bestId
        } catch (_: Exception) {
            null
        }
    }

    fun parsePaxsenixAppleMusicJson(rawJson: String): String? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            if (root["type"]?.jsonPrimitive?.contentOrNull?.equals("Static", ignoreCase = true) == true) {
                return null
            }
            val contentArr = root["content"] as? JsonArray
            if (contentArr != null && contentArr.isNotEmpty()) {
                val outLines = mutableListOf<String>()
                val lineTimestamps = mutableListOf<Long>()
                for (el in contentArr) {
                    val obj = el as? JsonObject ?: continue
                    val textEl = obj["text"] ?: continue
                    val entryStartMs = obj["timestamp"]?.jsonPrimitive?.longOrNull
                    when (textEl) {
                        is JsonArray -> {
                            val tokens = mutableListOf<Triple<Long, String, Boolean>>()
                            for (tokEl in textEl) {
                                val tok = tokEl as? JsonObject ?: continue
                                val tokText = tok["text"]?.jsonPrimitive?.contentOrNull
                                    ?.replace("\uFEFF", "")
                                    ?: continue
                                if (tokText.isEmpty()) continue
                                val tokStart = tok["timestamp"]?.jsonPrimitive?.longOrNull ?: entryStartMs ?: continue
                                val isPart = tok["part"]?.jsonPrimitive?.booleanOrNull == true
                                tokens.add(Triple(tokStart, tokText, isPart))
                            }
                            if (tokens.isEmpty()) continue
                            val lineStart = entryStartMs ?: tokens.first().first
                            val sb = StringBuilder("[${formatLrcTimestamp(lineStart)}]")
                            tokens.forEachIndexed { idx, (tokStart, tokText, isPart) ->
                                val needsSpace = idx < tokens.lastIndex && !isPart && !tokText.endsWith(' ')
                                sb.append('<').append(formatLrcTimestamp(tokStart)).append('>').append(tokText)
                                if (needsSpace) sb.append(' ')
                            }
                            val built = sb.toString().trimEnd()
                            val check = built.substringAfter(']').replace(Regex("""<\d{2}:\d{2}\.\d{2}>"""), "").trim()
                            if (check.isNotEmpty()) {
                                outLines.add(built)
                                lineTimestamps.add(lineStart)
                            }
                        }
                        else -> {
                            val lineText = textEl.jsonPrimitive.contentOrNull
                                ?.replace("\uFEFF", "")
                                ?.trim()
                                .orEmpty()
                            if (lineText.isEmpty() || entryStartMs == null) continue
                            outLines.add("[${formatLrcTimestamp(entryStartMs)}]$lineText")
                            lineTimestamps.add(entryStartMs)
                        }
                    }
                }
                if (outLines.size >= 2 && hasValidSyncedTimestamps(lineTimestamps)) {
                    return outLines.joinToString("\n")
                }
            }

            root["ttmlContent"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { ttml ->
                ttmlToEnhancedLrc(ttml)?.let { return it }
            }
            root["elrc"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() && it.contains('[') && !LrcParser.hasDegenerateTimestamps(it) }
                ?.let { return it }
            root["lrc"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() && it.contains('[') && !LrcParser.hasDegenerateTimestamps(it) }
                ?.let { return it }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun parseNetEaseYrc(rawYrc: String): String? {
        val outLines = mutableListOf<String>()
        val lineTimestamps = mutableListOf<Long>()
        for (rawLine in rawYrc.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith('{')) continue
            val m = netEaseYrcLineRegex.find(line) ?: continue
            val lineStartMs = m.groupValues[1].toLongOrNull() ?: continue
            val body = m.groupValues[2]
            val tokens = netEaseYrcTokenRegex.findAll(body).toList()
            if (tokens.isEmpty()) continue
            val plainJoined = tokens.joinToString("") { it.groupValues[2] }.replace("\uFEFF", "").trim()
            if (plainJoined.isEmpty() || netEaseCreditRegex.containsMatchIn(plainJoined)) continue

            val sb = StringBuilder("[${formatLrcTimestamp(lineStartMs)}]")
            for (tok in tokens) {
                val tokStartMs = tok.groupValues[1].toLongOrNull() ?: lineStartMs
                val tokText = tok.groupValues[2].replace("\uFEFF", "")
                if (tokText.isEmpty()) continue
                sb.append('<').append(formatLrcTimestamp(tokStartMs)).append('>').append(tokText)
            }
            outLines.add(sb.toString().trimEnd())
            lineTimestamps.add(lineStartMs)
        }
        return if (outLines.size >= 2 && hasValidSyncedTimestamps(lineTimestamps)) outLines.joinToString("\n") else null
    }

    fun parseNetEaseLyricJson(lyricJson: String): String? {
        return try {
            val root = json.parseToJsonElement(lyricJson).jsonObject
            val yrcRaw = (root["yrc"] as? JsonObject)?.get("lyric")?.jsonPrimitive?.contentOrNull
            if (!yrcRaw.isNullOrBlank()) {
                parseNetEaseYrc(yrcRaw)?.let { return it }
            }
            val raw = (root["lrc"] as? JsonObject)?.get("lyric")?.jsonPrimitive?.contentOrNull ?: return null
            val cleaned = raw.lineSequence()
                .map { it.trim() }
                .filter { line ->
                    if (line.isEmpty()) return@filter false
                    val m = lrcTimeLineRegex.find(line)
                    val content = (m?.groupValues?.get(2) ?: line).trim()
                    if (content.isEmpty()) return@filter false
                    !netEaseCreditRegex.containsMatchIn(content)
                }
                .toList()
            val syncedCount = cleaned.count { lrcTimeLineRegex.matches(it) }
            if (syncedCount >= 2) cleaned.joinToString("\n") else null
        } catch (_: Exception) {
            null
        }
    }

    fun pickGeniusSongUrl(
        searchJson: String,
        targetTitle: String,
        targetArtist: String
    ): String? {
        return try {
            val root = json.parseToJsonElement(searchJson).jsonObject
            val sections = (root["response"] as? JsonObject)?.get("sections") as? JsonArray ?: return null
            val normTargetTitle = TrackMatcher.normalize(cleanTrackTitleForLyrics(targetTitle).ifBlank { targetTitle })
            val normTargetArtist = TrackMatcher.normalize(cleanArtistForLyrics(targetArtist))

            var bestUrl: String? = null
            var bestScore = Int.MIN_VALUE
            for (section in sections) {
                val hits = (section as? JsonObject)?.get("hits") as? JsonArray ?: continue
                for (hit in hits) {
                    val res = (hit as? JsonObject)?.get("result") as? JsonObject ?: continue
                    val url = res["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.startsWith("https://genius.com/") }
                        ?: continue
                    val title = res["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val artistNames = res["artist_names"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val primaryArtist = (res["primary_artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val combinedArtist = listOf(artistNames, primaryArtist).filter { it.isNotBlank() }.joinToString(" ")

                    val score = scoreLyricsCandidate(
                        candTitle = title,
                        candArtist = combinedArtist,
                        candDurationMs = null,
                        normTargetTitle = normTargetTitle,
                        normTargetArtist = normTargetArtist,
                        targetDurationMs = null
                    )
                    if (score >= 4 && score > bestScore) {
                        bestScore = score
                        bestUrl = url
                    }
                }
            }
            bestUrl
        } catch (_: Exception) {
            null
        }
    }

    fun extractGeniusLyricsFromHtml(html: String): String? {
        val containers = extractBalancedDivsByMarker(html, """data-lyrics-container="true"""")
        if (containers.isEmpty()) return null
        val chunks = containers.mapNotNull { raw ->
            val withoutExcluded = stripBalancedDivsByMarker(raw, """data-exclude-from-selection="true"""")
            val withNewlines = withoutExcluded.replace(brTagRegex, "\n")
            val text = unescapeHtml(withNewlines.replace(htmlTagRegex, ""))
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .lines()
                .joinToString("\n") { it.trimEnd() }
                .trim()
            text.takeIf { it.isNotEmpty() }
        }
        val merged = chunks.joinToString("\n")
            .replace(multiNewlineRegex, "\n\n")
            .trim()
        return merged.takeIf { it.length >= 20 }
    }

    fun parseLyricsOvhJson(rawJson: String): String? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            var lyrics = root["lyrics"]?.jsonPrimitive?.contentOrNull
                ?.replace("\r\n", "\n")
                ?.replace('\r', '\n')
                ?.trim()
                ?: return null
            if (lyrics.startsWith("Paroles de la chanson", ignoreCase = true)) {
                lyrics = lyrics.substringAfter('\n', missingDelimiterValue = "").trim()
            }
            lyrics = lyrics.replace(multiNewlineRegex, "\n\n").trim()
            lyrics.takeIf { it.length >= 20 }
        } catch (_: Exception) {
            null
        }
    }

    internal fun scoreLyricsCandidate(
        candTitle: String,
        candArtist: String,
        candDurationMs: Long?,
        normTargetTitle: String,
        normTargetArtist: String,
        targetDurationMs: Long?
    ): Int {
        val normCandTitle = TrackMatcher.normalize(cleanTrackTitleForLyrics(candTitle).ifBlank { candTitle })
        val normCandArtist = TrackMatcher.normalize(candArtist)
        if (normTargetTitle.isEmpty() || normCandTitle.isEmpty()) return 0

        var score = 0
        val exactTitle = normCandTitle == normTargetTitle
        val partialTitle = !exactTitle && (
            (normTargetTitle.length >= 3 && normCandTitle.contains(normTargetTitle)) ||
                (normCandTitle.length >= 3 && normTargetTitle.contains(normCandTitle))
            )
        when {
            exactTitle -> score += 5
            partialTitle -> score += 3
            else -> return 0
        }

        if (normTargetArtist.isNotEmpty()) {
            if (normCandArtist.isEmpty()) return 0
            val targetTokens = normTargetArtist.split(' ').filter { it.length >= 2 }
            val candTokens = normCandArtist.split(' ').filter { it.length >= 2 }
            val artistHit = normCandArtist == normTargetArtist ||
                normCandArtist.contains(normTargetArtist) ||
                normTargetArtist.contains(normCandArtist) ||
                (targetTokens.isNotEmpty() && targetTokens.any { normCandArtist.contains(it) }) ||
                (candTokens.isNotEmpty() && candTokens.any { normTargetArtist.contains(it) })
            if (artistHit) score += 4 else return 0
        }

        if (targetDurationMs != null && targetDurationMs > 0L && candDurationMs != null && candDurationMs > 0L) {
            val diffMs = abs(candDurationMs - targetDurationMs)
            when {
                diffMs <= 4_000L -> score += 3
                diffMs <= 10_000L -> score += 1
                diffMs > 25_000L -> score -= 4
            }
        }
        return score
    }

    private fun parseTtmlTimeMs(raw: String): Long? {
        val s = raw.trim().removeSuffix("s")
        if (s.isEmpty()) return null
        return if (s.contains(':')) {
            val parts = s.split(':')
            when (parts.size) {
                2 -> {
                    val m = parts[0].toLongOrNull() ?: return null
                    val sec = parts[1].toDoubleOrNull() ?: return null
                    (m * 60_000L) + (sec * 1_000.0).toLong()
                }
                3 -> {
                    val h = parts[0].toLongOrNull() ?: return null
                    val m = parts[1].toLongOrNull() ?: return null
                    val sec = parts[2].toDoubleOrNull() ?: return null
                    (h * 3_600_000L) + (m * 60_000L) + (sec * 1_000.0).toLong()
                }
                else -> null
            }
        } else {
            s.toDoubleOrNull()?.let { (it * 1_000.0).toLong() }
        }
    }

    private fun formatLrcTimestamp(timeMs: Long): String {
        val safe = timeMs.coerceAtLeast(0L)
        val totalCentis = safe / 10L
        val centis = totalCentis % 100L
        val totalSec = totalCentis / 100L
        val sec = totalSec % 60L
        val min = totalSec / 60L
        return String.format(Locale.ROOT, "%02d:%02d.%02d", min, sec, centis)
    }

    private fun extractBalancedDivsByMarker(html: String, marker: String): List<String> {
        val results = mutableListOf<String>()
        var searchFrom = 0
        while (searchFrom < html.length) {
            val markerIdx = html.indexOf(marker, searchFrom)
            if (markerIdx < 0) break
            val openStart = html.lastIndexOf("<div", markerIdx)
            if (openStart < 0) {
                searchFrom = markerIdx + marker.length
                continue
            }
            val openEnd = html.indexOf('>', markerIdx)
            if (openEnd < 0) break
            val closeRange = findMatchingDivEnd(html, openEnd + 1)
            if (closeRange != null) {
                results.add(html.substring(openEnd + 1, closeRange.first))
                searchFrom = closeRange.second
            } else {
                searchFrom = openEnd + 1
            }
        }
        return results
    }

    private fun stripBalancedDivsByMarker(html: String, marker: String): String {
        val sb = StringBuilder(html.length)
        var cursor = 0
        while (cursor < html.length) {
            val markerIdx = html.indexOf(marker, cursor)
            if (markerIdx < 0) {
                sb.append(html, cursor, html.length)
                break
            }
            val openStart = html.lastIndexOf("<div", markerIdx)
            val openEnd = html.indexOf('>', markerIdx)
            if (openStart < cursor || openEnd < 0) {
                sb.append(html, cursor, markerIdx + marker.length)
                cursor = markerIdx + marker.length
                continue
            }
            sb.append(html, cursor, openStart)
            val closeRange = findMatchingDivEnd(html, openEnd + 1)
            cursor = closeRange?.second ?: (openEnd + 1)
        }
        return sb.toString()
    }

    private fun findMatchingDivEnd(html: String, bodyStart: Int): Pair<Int, Int>? {
        var depth = 1
        var pos = bodyStart
        while (pos < html.length) {
            val nextOpen = html.indexOf("<div", pos, ignoreCase = true)
            val nextClose = html.indexOf("</div>", pos, ignoreCase = true)
            if (nextClose < 0) return null
            if (nextOpen in 0 until nextClose) {
                depth++
                pos = nextOpen + 4
            } else {
                depth--
                if (depth == 0) {
                    return nextClose to (nextClose + 6)
                }
                pos = nextClose + 6
            }
        }
        return null
    }

    private fun unescapeHtml(raw: String): String {
        var s = raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
        s = numericEntityRegex.replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0xFFFF) code.toChar().toString() else m.value
        }
        s = hexEntityRegex.replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..0xFFFF) code.toChar().toString() else m.value
        }
        return s
    }
}
