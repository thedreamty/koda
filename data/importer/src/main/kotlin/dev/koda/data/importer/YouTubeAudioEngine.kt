package dev.koda.data.importer

import android.util.Log
import dev.koda.core.model.ImportService
import dev.koda.core.model.ImportedPlaylistDraft
import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.OnlineSearchResult
import dev.koda.core.model.RemoteServicePlaylist
import dev.koda.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request as OkHttpRequest
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

class KodaNewPipeDownloader(
    private val httpClient: OkHttpClient
) : Downloader() {
    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val data = request.dataToSend()
        val body = when {
            method.equals("POST", ignoreCase = true) || method.equals("PUT", ignoreCase = true) ->
                (data ?: ByteArray(0)).toRequestBody(null)
            else -> null
        }

        val builder = OkHttpRequest.Builder()
            .url(request.url())
            .method(method, body)

        var hasUserAgent = false
        for ((name, values) in request.headers()) {
            if (name.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
            }
            for (value in values) {
                builder.addHeader(name, value)
            }
        }
        if (!hasUserAgent) {
            builder.header("User-Agent", USER_AGENT)
        }

        httpClient.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            val bodyString = response.body?.string().orEmpty()
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                bodyString,
                response.request.url.toString()
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    }
}

object HlsPlaylistParser {
    private val extMapUriRegex = Regex("""URI="([^"]+)"""")

    fun isMasterPlaylist(m3u8Text: String): Boolean =
        m3u8Text.contains("#EXT-X-STREAM-INF", ignoreCase = true)

    fun extractFirstVariantUrl(m3u8Text: String, baseUrl: String): String? {
        val lines = m3u8Text.lineSequence().map { it.trim() }.toList()
        var expectVariant = false
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                expectVariant = true
                continue
            }
            if (expectVariant && line.isNotEmpty() && !line.startsWith("#")) {
                return resolveUrl(baseUrl, line)
            }
        }
        return null
    }

    fun parseMediaSegments(m3u8Text: String, baseUrl: String): List<String> {
        val out = mutableListOf<String>()
        for (rawLine in m3u8Text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                extMapUriRegex.find(line)?.groupValues?.getOrNull(1)?.let { uri ->
                    out.add(resolveUrl(baseUrl, uri))
                }
                continue
            }
            if (line.startsWith("#")) continue
            out.add(resolveUrl(baseUrl, line))
        }
        return out
    }

    private fun resolveUrl(baseUrl: String, ref: String): String {
        if (ref.startsWith("http://", ignoreCase = true) || ref.startsWith("https://", ignoreCase = true)) {
            return ref
        }
        return baseUrl.toHttpUrlOrNull()?.resolve(ref)?.toString() ?: ref
    }
}

object YouTubeMatchScorer {
    private const val MIN_RANK_SCORE = 0.58f

    private val playlistUrlRegex = Regex(
        """(?:music\.)?(?:youtube\.com|youtu\.be)/.*[?&]list=[A-Za-z0-9_-]+""",
        RegexOption.IGNORE_CASE
    )
    private val variantGroups: List<List<String>> = listOf(
        listOf("remix", "ремикс", "rmx"),
        listOf("rework", "refix", "re-edit", "reedit"),
        listOf("bootleg"),
        listOf("mashup", "мэшап"),
        listOf("slowed", "slowed down", "замедленный", "замедленная"),
        listOf("reverb"),
        listOf("sped up", "speed up", "speedup", "spedup", "ускоренный", "ускоренная"),
        listOf("nightcore"),
        listOf("8d", "8d audio", "3d audio"),
        listOf("bass boosted", "bassboost"),
        listOf("hardstyle"),
        listOf("cover", "кавер", "piano cover", "guitar cover"),
        listOf("karaoke", "караоке"),
        listOf("instrumental", "минус", "минусовка"),
        listOf("acapella", "a cappella", "акапелла"),
        listOf("acoustic", "акустика"),
        listOf("live", "лайв", "concert", "живой звук"),
        listOf("type beat"),
        listOf("snippet", "сниппет", "teaser", "тизер", "preview"),
        listOf("reaction", "реакция"),
        listOf("flip"),
        listOf("vip mix"),
        listOf("club mix"),
        listOf("dub mix"),
        listOf("radio mix"),
        listOf("dj mix"),
        listOf("extended mix"),
        listOf("tribute"),
        listOf("orchestral"),
        listOf("1 hour", "10 hours", "1 час"),
        listOf("pitched"),
        listOf("tiktok", "tik tok")
    )

    private fun isOrderedAbbreviation(shortRaw: String, fullRaw: String): Boolean {
        val s = SearchQuerySanitizer.compactAlnum(shortRaw)
        val f = SearchQuerySanitizer.compactAlnum(fullRaw)
        if (s.length !in 2..6 || f.length < s.length + 2) return false
        if (s[0] != f[0]) return false
        var fi = 0
        for (sc in s) {
            val idx = f.indexOf(sc, startIndex = fi)
            if (idx < 0) return false
            fi = idx + 1
        }
        return true
    }
    private val benignTitleNoiseTokens = setOf(
        "official", "audio", "video", "music", "lyric", "lyrics", "hd", "hq", "4k",
        "topic", "remaster", "remastered", "explicit", "clean", "original", "version",
        "single", "album", "feat", "ft", "prod", "by", "the", "and", "vevo"
    )
    private val variantGroupRegexes: List<List<Regex>> = variantGroups.map { group ->
        group.map { term ->
            Regex("""(?<![\p{L}\p{N}])""" + Regex.escape(term) + """(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
        }
    }
    private val longMixQueryRegex = Regex("""(?<![\p{L}\p{N}])(mix|микс|album|альбом|set|сет|hour|час)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)

    fun hasUnwantedVariant(candidateText: String, queryOrTargetText: String): Boolean {
        val cand = SearchQuerySanitizer.foldDiacriticsAndHomoglyphs(candidateText).lowercase()
        val target = SearchQuerySanitizer.foldDiacriticsAndHomoglyphs(queryOrTargetText).lowercase()
        return variantGroupRegexes.any { groupRegexes ->
            val inCand = groupRegexes.any { it.containsMatchIn(cand) }
            val inTarget = groupRegexes.any { it.containsMatchIn(target) }
            inCand && !inTarget
        }
    }

    fun rankSearchResults(
        candidates: List<OnlineSearchResult>,
        query: String
    ): List<OnlineSearchResult> {
        if (candidates.isEmpty()) return emptyList()
        val trimmedQuery = query.trim()
        val queryTokens = TrackMatcher.normalize(trimmedQuery)
            .split(' ')
            .filter { it.length >= 2 }
            .toSet()
        val wantsLongMix = longMixQueryRegex.containsMatchIn(trimmedQuery)

        val annotated = candidates.mapIndexed { idx, item ->
            val combinedRaw = "${item.artist} ${item.title}"
            val isUnwanted = hasUnwantedVariant(combinedRaw, trimmedQuery)
            val combinedTokens = TrackMatcher.normalize(combinedRaw)
                .split(' ')
                .filter { it.isNotEmpty() }
                .toSet()
            val tokenScore = if (queryTokens.isEmpty()) 0.5f else {
                queryTokens.count { it in combinedTokens }.toFloat() / queryTokens.size.toFloat()
            }
            val durationPenalty = when {
                item.durationMs in 1L..35_000L -> 0.40f
                !wantsLongMix && item.durationMs > 12 * 60_000L -> 0.40f
                else -> 0f
            }
            val sourceBonus = when (item.sourceLabel) {
                "Dysprix Music", "Yandex Music", "YouTube Music" -> 0.25f
                "YouTube" -> 0.05f
                else -> 0f
            }
            val variantPenalty = if (isUnwanted) 0.75f else 0f
            val totalScore = tokenScore + sourceBonus - durationPenalty - variantPenalty
            Triple(item, isUnwanted, totalScore to -idx)
        }

        val cleanCount = annotated.count { !it.second }
        val pool = if (cleanCount >= 3) annotated.filterNot { it.second } else annotated
        return pool
            .sortedWith(compareByDescending<Triple<OnlineSearchResult, Boolean, Pair<Float, Int>>> { it.third.first }.thenByDescending { it.third.second })
            .map { it.first }
    }

    fun isYouTubePlaylistUrl(url: String): Boolean {
        return playlistUrlRegex.containsMatchIn(url.trim())
    }

    fun pickBestMatch(
        candidates: List<OnlineSearchResult>,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long?
    ): OnlineSearchResult? = rankMatches(candidates, targetTitle, targetArtist, targetDurationMs).firstOrNull()

    fun rankMatches(
        candidates: List<OnlineSearchResult>,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long?
    ): List<OnlineSearchResult> {
        if (candidates.isEmpty()) return emptyList()
        val cleanTargetTitle = SearchQuerySanitizer.cleanTitle(targetTitle)
        val coreTargetTitle = SearchQuerySanitizer.coreTitle(targetTitle)
        val rawTitleLower = cleanTargetTitle.lowercase()
        val normTitle = TrackMatcher.normalize(cleanTargetTitle)
        val normCoreTitle = TrackMatcher.normalize(coreTargetTitle)
        val compactCoreTitle = SearchQuerySanitizer.compactAlnum(coreTargetTitle)
        if (rawTitleLower.isEmpty() && normTitle.isEmpty() && normCoreTitle.isEmpty()) return emptyList()

        val splitArtists = SearchQuerySanitizer.splitArtists(targetArtist)
        val normArtist = TrackMatcher.normalize(splitArtists.joinToString(" ").ifEmpty { targetArtist })
        val rawTargetLower = "${splitArtists.joinToString(" ")} $cleanTargetTitle $targetTitle".lowercase()

        val titleTokens = normTitle.split(' ').filter { it.length >= 2 }.toSet()
            .ifEmpty { normTitle.split(' ').filter { it.isNotEmpty() }.toSet() }
        val coreTitleTokens = normCoreTitle.split(' ').filter { it.length >= 2 }.toSet()
            .ifEmpty { normCoreTitle.split(' ').filter { it.isNotEmpty() }.toSet() }
        val artistTokens = normArtist.split(' ').filter { it.length >= 2 }.toSet()
            .ifEmpty { normArtist.split(' ').filter { it.isNotEmpty() }.toSet() }
        val artistTokenGroups = splitArtists.mapNotNull { art ->
            val tokens = TrackMatcher.normalize(art).split(' ').filter { it.length >= 2 }.toSet()
                .ifEmpty { TrackMatcher.normalize(art).split(' ').filter { it.isNotEmpty() }.toSet() }
            if (tokens.isEmpty()) null else Triple(art, tokens, SearchQuerySanitizer.compactAlnum(art))
        }
        val isSymbolOrShortTitle = rawTitleLower.any { !it.isLetterOrDigit() && !it.isWhitespace() } &&
            normCoreTitle.length <= 2

        val mappedTracks = candidates.mapIndexed { idx, item ->
            Track(
                id = idx.toLong(),
                uri = item.videoUrl,
                title = item.title,
                artist = item.artist,
                album = "",
                albumId = 0L,
                artworkUri = item.thumbnailUrl,
                durationMs = item.durationMs
            )
        }
        val draft = ImportedTrackDraft(
            title = coreTargetTitle.ifEmpty { targetTitle },
            artist = splitArtists.firstOrNull().orEmpty().ifEmpty { targetArtist },
            durationMs = targetDurationMs
        )
        val directMatchId = TrackMatcher.matchSingle(draft, mappedTracks)?.first?.id

        val scored = mutableListOf<Triple<OnlineSearchResult, Boolean, Float>>()
        for ((idx, item) in candidates.withIndex()) {
            val itemTitleLower = SearchQuerySanitizer.foldDiacriticsAndHomoglyphs(item.title).lowercase()
            val combinedRaw = SearchQuerySanitizer.foldDiacriticsAndHomoglyphs("${item.artist} ${item.title}").lowercase()
            // Skip snippets/previews and abnormally long albums/sets when target duration is known.
            if (targetDurationMs != null && targetDurationMs > 45_000L && item.durationMs > 0L) {
                val minAllowed = maxOf(35_000L, (targetDurationMs * 0.45f).toLong())
                if (item.durationMs < minAllowed) continue
                if (targetDurationMs < 8 * 60_000L) {
                    val maxAllowed = maxOf(targetDurationMs * 2 + 30_000L, targetDurationMs + 150_000L)
                    if (item.durationMs > maxAllowed) continue
                }
            }
            val combinedNorm = TrackMatcher.normalize("${item.artist} ${item.title}")
            val combinedTokens = combinedNorm.split(' ').filter { it.isNotEmpty() }.toSet()
            val combinedCompact = SearchQuerySanitizer.compactAlnum(combinedRaw)
            val titleNormItem = TrackMatcher.normalize(item.title)
            val itemArtistClean = item.artist
                .removeSuffix(" - Topic")
                .removeSuffix("VEVO")
                .trim()
            val itemArtistTokens = TrackMatcher.normalize(itemArtistClean)
                .split(' ')
                .filter { it.length >= 2 }
                .toSet()

            val durationDiffMs = if (targetDurationMs != null && targetDurationMs > 0L && item.durationMs > 0L) {
                abs(targetDurationMs - item.durationMs)
            } else null

            val artistScore = if (artistTokens.isEmpty()) {
                0.55f
            } else {
                val fullOverlap = artistTokens.count { it in combinedTokens }.toFloat() / artistTokens.size.toFloat()
                val bestIndividual = artistTokenGroups.maxOfOrNull { (rawArt, tokens, compactArt) ->
                    val tokenHit = tokens.count { it in combinedTokens }.toFloat() / tokens.size.toFloat()
                    val compactHit = if (compactArt.length >= 3 && combinedCompact.contains(compactArt)) 1.0f else 0f
                    val abbrHit = if (isOrderedAbbreviation(rawArt, itemArtistClean) || isOrderedAbbreviation(itemArtistClean, rawArt)) 0.85f else 0f
                    val translitHit = when {
                        SearchQuerySanitizer.hasLatin(rawArt) -> {
                            val ruCompact = SearchQuerySanitizer.compactAlnum(SearchQuerySanitizer.transliterateLatToRu(rawArt))
                            if (ruCompact.length >= 4 && combinedCompact.contains(ruCompact)) 1.0f else 0f
                        }
                        SearchQuerySanitizer.hasCyrillic(rawArt) -> {
                            val latCompact = SearchQuerySanitizer.compactAlnum(SearchQuerySanitizer.transliterateRuToLat(rawArt))
                            if (latCompact.length >= 4 && combinedCompact.contains(latCompact)) 1.0f else 0f
                        }
                        else -> 0f
                    }
                    maxOf(tokenHit, compactHit, abbrHit, translitHit)
                } ?: 0f
                val boosted = if (directMatchId == idx.toLong()) 0.9f else 0f
                val exactAliasFallback = if (
                    normCoreTitle.length >= 8 &&
                    titleNormItem == normCoreTitle &&
                    durationDiffMs != null &&
                    durationDiffMs <= 4_000L
                ) 0.72f else 0f
                maxOf(fullOverlap, bestIndividual, boosted, exactAliasFallback)
            }
            // Never pick an unrelated artist just because a short title or digit matched.
            if (artistTokens.isNotEmpty() && artistScore < 0.5f) continue

            val tokenTitleScore = if (titleTokens.isNotEmpty()) {
                titleTokens.count { it in combinedTokens }.toFloat() / titleTokens.size.toFloat()
            } else 0f
            val coreTokenScore = if (coreTitleTokens.isNotEmpty()) {
                coreTitleTokens.count { it in combinedTokens }.toFloat() / coreTitleTokens.size.toFloat()
            } else 0f
            val compactTitleHit = if (compactCoreTitle.length >= 4 && combinedCompact.contains(compactCoreTitle)) 0.94f else 0f
            val rawSymbolExactMatch = rawTitleLower.isNotEmpty() &&
                (itemTitleLower == rawTitleLower ||
                    Regex("""(^|[\s\-–—(])""" + Regex.escape(rawTitleLower) + """($|[\s\-–—),])""")
                        .containsMatchIn(itemTitleLower))
            val exactTitleContains = if (isSymbolOrShortTitle) {
                rawSymbolExactMatch
            } else {
                (normTitle.isNotEmpty() && (titleNormItem.contains(normTitle) || normTitle.contains(titleNormItem))) ||
                    (normCoreTitle.length >= 3 && (titleNormItem.contains(normCoreTitle) || combinedNorm.contains(normCoreTitle)))
            }

            val titleScore = when {
                rawSymbolExactMatch -> 1.0f
                directMatchId == idx.toLong() && !isSymbolOrShortTitle -> maxOf(tokenTitleScore, coreTokenScore, compactTitleHit, 0.96f)
                exactTitleContains -> maxOf(tokenTitleScore, coreTokenScore, compactTitleHit, 0.88f)
                isSymbolOrShortTitle -> 0f
                else -> maxOf(tokenTitleScore, coreTokenScore, compactTitleHit)
            }
            if (titleScore < 0.65f) continue

            val durationScore = if (durationDiffMs != null) {
                when {
                    durationDiffMs <= 4_000L -> 1.0f
                    durationDiffMs <= 10_000L -> 0.90f
                    durationDiffMs <= 20_000L -> 0.72f
                    durationDiffMs <= 40_000L -> 0.42f
                    else -> 0.10f
                }
            } else {
                0.65f
            }
            val durationPenalty = if (durationDiffMs != null && durationDiffMs > 45_000L) 0.18f else 0f

            val itemTitleTokens = titleNormItem.split(' ').filter { it.length >= 2 }
            val extraNoiseCount = itemTitleTokens.count { tok ->
                tok !in titleTokens &&
                    tok !in coreTitleTokens &&
                    tok !in artistTokens &&
                    tok !in benignTitleNoiseTokens
            }
            val extraNoisePenalty = when {
                extraNoiseCount >= 5 -> 0.24f
                extraNoiseCount >= 3 -> 0.14f
                else -> 0f
            }

            val artistFieldBonus = if (artistTokens.isNotEmpty() && itemArtistTokens.isNotEmpty() &&
                artistTokens.any { it in itemArtistTokens }
            ) 0.07f else 0f

            // Check variant terms only against the track title, not uploader channel names.
            val isUnwanted = hasUnwantedVariant(itemTitleLower, rawTargetLower)
            val penalty = if (isUnwanted) 0.78f else 0f
            val sourceBonus = when (item.sourceLabel) {
                "Yandex Music", "YouTube Music", "Dysprix Music" -> 0.10f
                else -> 0f
            }
            val exactDurBonus = if (durationDiffMs != null && durationDiffMs <= 4_000L) 0.04f else 0f

            val score = (titleScore * 0.52f + artistScore * 0.30f + durationScore * 0.18f) +
                sourceBonus + exactDurBonus + artistFieldBonus - penalty - durationPenalty - extraNoisePenalty
            if (score >= MIN_RANK_SCORE) {
                scored.add(Triple(item, isUnwanted, score))
            }
        }

        val cleanMatches = scored.filterNot { it.second }
        val pool = if (cleanMatches.isNotEmpty()) cleanMatches else scored
        return pool.sortedByDescending { it.third }.map { it.first }
    }

    fun selectBestAudioStream(streams: List<AudioStream>, highQuality: Boolean): AudioStream? {
        val usable = streams.filter {
            it.isUrl &&
                it.content.isNotBlank() &&
                (it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP ||
                    it.deliveryMethod == DeliveryMethod.HLS ||
                    (it.deliveryMethod == DeliveryMethod.DASH &&
                        it.content.startsWith("http", ignoreCase = true) &&
                        !it.content.contains(".mpd", ignoreCase = true)))
        }
        if (usable.isEmpty()) return null

        val progressivePool = usable.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        val hlsPool = usable.filter { it.deliveryMethod == DeliveryMethod.HLS }
        val goodProgressive = progressivePool.filter { it.averageBitrate >= 64 }
        val poolSource = when {
            goodProgressive.isNotEmpty() -> goodProgressive
            progressivePool.isNotEmpty() -> progressivePool
            hlsPool.isNotEmpty() -> hlsPool
            else -> usable
        }

        val m4aOrMp3 = poolSource.filter { it.format == MediaFormat.M4A || it.format == MediaFormat.MP3 }
        val pool = if (m4aOrMp3.isNotEmpty()) {
            m4aOrMp3
        } else {
            val supported = poolSource.filter {
                it.format == MediaFormat.WEBMA_OPUS ||
                    it.format == MediaFormat.OPUS ||
                    it.format == MediaFormat.WEBMA
            }
            supported.ifEmpty { poolSource }
        }

        return if (highQuality) {
            pool.maxByOrNull { it.averageBitrate }
        } else {
            val adequate = pool.filter { it.averageBitrate >= 64 }
            (adequate.ifEmpty { pool }).minByOrNull { it.averageBitrate }
        }
    }
}

@Singleton
class YouTubeAudioEngine @Inject constructor(
    private val httpClient: OkHttpClient
) {
    @Volatile
    private var initialized = false

    @Volatile
    private var youtubeStreamBlockedUntilMs: Long = 0L

    @Volatile
    private var ytMusicCooldownUntilMs: Long = 0L

    fun isYouTubeTemporarilyBlocked(): Boolean =
        System.currentTimeMillis() < youtubeStreamBlockedUntilMs

    @Synchronized
    private fun ensureInitialized() {
        if (!initialized) {
            NewPipe.init(KodaNewPipeDownloader(httpClient), Localization.fromLocale(Locale.getDefault()))
            initialized = true
        }
    }

    private fun serviceForUrl(url: String): StreamingService = when {
        url.contains("soundcloud.com", ignoreCase = true) -> ServiceList.SoundCloud
        url.contains("bandcamp.com", ignoreCase = true) -> ServiceList.Bandcamp
        else -> ServiceList.YouTube
    }

    suspend fun searchArtistAvatar(artistName: String): String? = withContext(Dispatchers.IO) {
        val trimmed = artistName.trim()
        if (trimmed.isEmpty()) return@withContext null
        ensureInitialized()
        val normTarget = TrackMatcher.normalize(trimmed)
        if (normTarget.isEmpty()) return@withContext null
        try {
            val handler = ServiceList.SoundCloud.searchQHFactory.fromQuery(trimmed, listOf("users"), "")
            val info = SearchInfo.getInfo(ServiceList.SoundCloud, handler)
            val channels = info.relatedItems.filterIsInstance<ChannelInfoItem>()
            val matched = channels
                .mapNotNull { ch ->
                    val normName = TrackMatcher.normalize(ch.name)
                    if (normName.isEmpty()) return@mapNotNull null
                    val exact = normName == normTarget
                    val partial = normName.contains(normTarget) || normTarget.contains(normName)
                    if (!exact && !partial) return@mapNotNull null
                    val rawUrl = ch.thumbnails.maxByOrNull { it.width }?.url
                        ?: ch.thumbnails.lastOrNull()?.url
                        ?: return@mapNotNull null
                    if (rawUrl.contains("default_avatar", ignoreCase = true)) return@mapNotNull null
                    val score = (if (exact) 2 else 1) to ch.subscriberCount.coerceAtLeast(0L)
                    Triple(MetadataJsonParsers.upgradeSoundCloudArtUrl(rawUrl) ?: rawUrl, score.first, score.second)
                }
                .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenByDescending { it.third })
            matched.firstOrNull()?.first
        } catch (e: Throwable) {
            Log.w(TAG, "SoundCloud artist avatar lookup failed for '$trimmed': ${e.message}")
            null
        }
    }

    suspend fun searchTracks(query: String, limit: Int = 20): Result<List<OnlineSearchResult>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
            ensureInitialized()

            val results = LinkedHashMap<String, OnlineSearchResult>()
            var lastError: Throwable? = null

            // Primary: YouTube Music official studio songs (do not skip during stream-only cooldown).
            if (System.currentTimeMillis() >= ytMusicCooldownUntilMs) {
                try {
                    val ytMusicItems = fetchSearchItems(
                        ServiceList.YouTube,
                        trimmed,
                        YoutubeSearchQueryHandlerFactory.MUSIC_SONGS,
                        "YouTube Music"
                    )
                    ytMusicItems.forEach { results.putIfAbsent(it.videoUrl, it) }
                } catch (e: Throwable) {
                    if (isTimeout(e)) ytMusicCooldownUntilMs = System.currentTimeMillis() + YT_MUSIC_TIMEOUT_COOLDOWN_MS
                    lastError = e
                    Log.w(TAG, "YouTube Music search failed for '$trimmed': ${e.message}")
                }
            }

            // Secondary: SoundCloud (reliable M4A 160 kbps HLS fallback & indie catalog).
            try {
                val scItems = fetchSearchItems(ServiceList.SoundCloud, trimmed, "tracks", "SoundCloud")
                scItems.forEach { results.putIfAbsent(it.videoUrl, it) }
            } catch (e: Throwable) {
                if (results.isEmpty()) lastError = e
                Log.w(TAG, "SoundCloud search failed for '$trimmed': ${e.message}")
            }

            // Tertiary: YouTube Videos when results are still sparse.
            if (results.size < 8) {
                try {
                    val ytItems = fetchSearchItems(
                        ServiceList.YouTube,
                        trimmed,
                        YoutubeSearchQueryHandlerFactory.VIDEOS,
                        "YouTube"
                    )
                    ytItems.forEach { results.putIfAbsent(it.videoUrl, it) }
                } catch (e: Throwable) {
                    if (results.isEmpty()) lastError = e
                    Log.w(TAG, "YouTube search failed for '$trimmed': ${e.message}")
                }
            }

            if (results.isEmpty() && lastError != null) {
                Result.failure(lastError)
            } else {
                Result.success(
                    YouTubeMatchScorer.rankSearchResults(results.values.toList(), trimmed).take(limit)
                )
            }
        }

    suspend fun resolveAudioStream(
        videoUrl: String,
        title: String,
        artist: String,
        coverUrl: String?,
        highQuality: Boolean
    ): ResolvedAudioCandidate? = withContext(Dispatchers.IO) {
        ensureInitialized()
        val service = serviceForUrl(videoUrl)
        if (service === ServiceList.YouTube && System.currentTimeMillis() < youtubeStreamBlockedUntilMs) {
            return@withContext null
        }
        try {
            val info = StreamInfo.getInfo(service, videoUrl)
            val stream = YouTubeMatchScorer.selectBestAudioStream(info.audioStreams, highQuality)
                ?: return@withContext null
            val ext = stream.format?.suffix?.takeIf { it.isNotBlank() } ?: "m4a"
            val bestCover = coverUrl?.takeIf { it.isNotBlank() }
                ?: info.thumbnails.maxByOrNull { it.width }?.url
                ?: info.thumbnails.lastOrNull()?.url
            val resolvedArtist = artist.ifBlank {
                info.uploaderName.orEmpty().removeSuffix(" - Topic").trim()
            }
            ResolvedAudioCandidate(
                title = title.ifBlank { info.name },
                artist = resolvedArtist,
                downloadUrl = stream.content,
                coverUrl = bestCover,
                extension = ext,
                sourceName = service.serviceInfo.name,
                confidence = 1.0f,
                isHls = stream.deliveryMethod == DeliveryMethod.HLS
            )
        } catch (e: SignInConfirmNotBotException) {
            youtubeStreamBlockedUntilMs = System.currentTimeMillis() + YOUTUBE_BLOCK_COOLDOWN_MS
            Log.w(TAG, "YouTube requested bot sign-in; pausing YouTube stream extraction for 3 min.")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Stream extract failed ($videoUrl): ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    suspend fun searchAndResolveBestMatch(
        title: String,
        artist: String,
        durationMs: Long?,
        highQuality: Boolean
    ): ResolvedAudioCandidate? = withContext(Dispatchers.IO) {
        ensureInitialized()
        val queries = SearchQuerySanitizer.buildQueryCascade(title, artist)
        if (queries.isEmpty()) return@withContext null
        val coreTitle = SearchQuerySanitizer.coreTitle(title)

        // 1. YouTube Music official studio songs first when stream extraction is not paused.
        if (System.currentTimeMillis() >= youtubeStreamBlockedUntilMs && System.currentTimeMillis() >= ytMusicCooldownUntilMs) {
            for (q in queries.take(2)) {
                val ytMusicCandidates = runCatching {
                    fetchSearchItems(
                        ServiceList.YouTube,
                        q,
                        YoutubeSearchQueryHandlerFactory.MUSIC_SONGS,
                        "YouTube Music"
                    )
                }.onFailure {
                    if (isTimeout(it)) ytMusicCooldownUntilMs = System.currentTimeMillis() + YT_MUSIC_TIMEOUT_COOLDOWN_MS
                }.getOrDefault(emptyList())

                val ytMusicRanked = YouTubeMatchScorer.rankMatches(ytMusicCandidates, title, artist, durationMs)
                for (candidate in ytMusicRanked.take(3)) {
                    val resolved = resolveAudioStream(
                        videoUrl = candidate.videoUrl,
                        title = title.ifBlank { candidate.title },
                        artist = artist.ifBlank { candidate.artist },
                        coverUrl = candidate.thumbnailUrl,
                        highQuality = highQuality
                    )
                    if (resolved != null) return@withContext resolved
                    if (System.currentTimeMillis() < youtubeStreamBlockedUntilMs) break
                }
                if (System.currentTimeMillis() < youtubeStreamBlockedUntilMs) break
            }
        }

        // 2. SoundCloud cascade: try clean multi-query variants and up to 6 candidates to skip Go+ locked streams.
        val triedUrls = HashSet<String>()
        for (q in queries.take(3)) {
            val scCandidates = runCatching {
                fetchSearchItems(ServiceList.SoundCloud, q, "tracks", "SoundCloud")
            }.onFailure {
                Log.w(TAG, "SoundCloud lookup failed for '$q': ${it.message}")
            }.getOrDefault(emptyList())

            val scRanked = YouTubeMatchScorer.rankMatches(scCandidates, title, artist, durationMs)
            for (candidate in scRanked.take(6)) {
                if (!triedUrls.add(candidate.videoUrl)) continue
                val resolved = resolveAudioStream(
                    videoUrl = candidate.videoUrl,
                    title = title.ifBlank { candidate.title },
                    artist = artist.ifBlank { candidate.artist },
                    coverUrl = candidate.thumbnailUrl,
                    highQuality = highQuality
                )
                if (resolved != null) return@withContext resolved
            }
        }
        // Last SoundCloud pass by core title only (strictly verified by rankMatches artistScore >= 0.5f).
        if (coreTitle.length >= 6) {
            val scTitleCandidates = runCatching {
                fetchSearchItems(ServiceList.SoundCloud, coreTitle, "tracks", "SoundCloud")
            }.getOrDefault(emptyList())
            val scTitleRanked = YouTubeMatchScorer.rankMatches(scTitleCandidates, title, artist, durationMs)
            for (candidate in scTitleRanked.take(4)) {
                if (!triedUrls.add(candidate.videoUrl)) continue
                val resolved = resolveAudioStream(
                    videoUrl = candidate.videoUrl,
                    title = title.ifBlank { candidate.title },
                    artist = artist.ifBlank { candidate.artist },
                    coverUrl = candidate.thumbnailUrl,
                    highQuality = highQuality
                )
                if (resolved != null) return@withContext resolved
            }
        }

        // 3. Bandcamp fallback (strong for OST, breakcore, and indie releases).
        for (q in queries.take(2)) {
            val bcCandidates = runCatching {
                fetchSearchItems(ServiceList.Bandcamp, q, "tracks", "Bandcamp")
            }.getOrDefault(emptyList())

            val bcRanked = YouTubeMatchScorer.rankMatches(bcCandidates, title, artist, durationMs)
            for (candidate in bcRanked.take(3)) {
                val resolved = resolveAudioStream(
                    videoUrl = candidate.videoUrl,
                    title = title.ifBlank { candidate.title },
                    artist = artist.ifBlank { candidate.artist },
                    coverUrl = candidate.thumbnailUrl,
                    highQuality = highQuality
                )
                if (resolved != null) return@withContext resolved
            }
        }

        // 4. YouTube Videos official audio fallback.
        if (System.currentTimeMillis() >= youtubeStreamBlockedUntilMs) {
            val ytPool = runCatching {
                fetchSearchItems(
                    ServiceList.YouTube,
                    "${queries.first()} official audio".trim(),
                    YoutubeSearchQueryHandlerFactory.VIDEOS,
                    "YouTube"
                )
            }.getOrDefault(emptyList())

            val ytRanked = YouTubeMatchScorer.rankMatches(ytPool, title, artist, durationMs)
            for (candidate in ytRanked.take(2)) {
                val resolved = resolveAudioStream(
                    videoUrl = candidate.videoUrl,
                    title = title.ifBlank { candidate.title },
                    artist = artist.ifBlank { candidate.artist },
                    coverUrl = candidate.thumbnailUrl,
                    highQuality = highQuality
                )
                if (resolved != null) return@withContext resolved
                if (System.currentTimeMillis() < youtubeStreamBlockedUntilMs) break
            }
        }

        null
    }

    suspend fun loadPlaylist(url: String): Result<ImportedPlaylistDraft> = withContext(Dispatchers.IO) {
        ensureInitialized()
        try {
            val info = PlaylistInfo.getInfo(ServiceList.YouTube, url.trim())
            val tracks = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { it.name.isNotBlank() }
                .map { item ->
                    ImportedTrackDraft(
                        title = item.name.trim(),
                        artist = item.uploaderName.orEmpty().removeSuffix(" - Topic").trim(),
                        album = null,
                        durationMs = if (item.duration > 0L) item.duration * 1_000L else null
                    )
                }
            if (tracks.isEmpty()) {
                return@withContext Result.failure(
                    ImportException.PrivateOrUnavailable("Playlist is empty or unavailable.")
                )
            }
            val coverUrl = info.thumbnails.maxByOrNull { it.width }?.url
                ?: info.thumbnails.lastOrNull()?.url
            val isMusic = url.contains("music.youtube.com", ignoreCase = true)
            Result.success(
                ImportedPlaylistDraft(
                    name = info.name.ifBlank { if (isMusic) "YouTube Music playlist" else "YouTube playlist" },
                    service = if (isMusic) ImportService.YOUTUBE_MUSIC else ImportService.YOUTUBE,
                    sourceUrl = url.trim(),
                    coverUrl = coverUrl,
                    tracks = tracks
                )
            )
        } catch (e: ReCaptchaException) {
            Result.failure(
                ImportException.CaptchaOrBlocked("YouTube temporarily asked for verification. Try again later.")
            )
        } catch (e: Exception) {
            Result.failure(
                ImportException.PrivateOrUnavailable(e.message ?: "Could not load YouTube playlist.")
            )
        }
    }

    suspend fun searchYouTubeMusicPlaylists(
        query: String,
        limit: Int = 20
    ): Result<List<RemoteServicePlaylist>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
        ensureInitialized()
        try {
            val handler = runCatching {
                ServiceList.YouTube.searchQHFactory.fromQuery(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS),
                    ""
                )
            }.getOrElse {
                ServiceList.YouTube.searchQHFactory.fromQuery(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS),
                    ""
                )
            }
            val info = SearchInfo.getInfo(ServiceList.YouTube, handler)
            val playlists = info.relatedItems
                .filterIsInstance<PlaylistInfoItem>()
                .filter { it.url.isNotBlank() && it.name.isNotBlank() }
                .take(limit)
                .map { item ->
                    val thumb = item.thumbnails.maxByOrNull { it.width }?.url
                        ?: item.thumbnails.lastOrNull()?.url
                    RemoteServicePlaylist(
                        id = item.url,
                        service = ImportService.YOUTUBE_MUSIC,
                        title = item.name.trim(),
                        trackCount = item.streamCount.coerceAtLeast(0L).toInt(),
                        coverUrl = thumb,
                        owner = item.uploaderName?.trim()
                    )
                }
            Result.success(playlists)
        } catch (e: ReCaptchaException) {
            Result.failure(ImportException.CaptchaOrBlocked("YouTube temporarily asked for verification."))
        } catch (e: Exception) {
            Result.failure(ImportException.NetworkError(e.message ?: "Could not search YouTube Music playlists.", e))
        }
    }

    private fun fetchSearchItems(
        service: StreamingService,
        query: String,
        contentFilter: String,
        sourceLabel: String
    ): List<OnlineSearchResult> {
        val handler = service.searchQHFactory.fromQuery(query, listOf(contentFilter), "")
        val info = SearchInfo.getInfo(service, handler)
        return info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .filter { it.duration > 0L && it.url.isNotBlank() }
            .map { item ->
                val rawThumb = item.thumbnails.maxByOrNull { it.width }?.url
                    ?: item.thumbnails.lastOrNull()?.url
                OnlineSearchResult(
                    id = item.url,
                    videoUrl = item.url,
                    title = item.name.trim(),
                    artist = item.uploaderName.orEmpty().removeSuffix(" - Topic").trim(),
                    durationMs = item.duration * 1_000L,
                    thumbnailUrl = rawThumb,
                    sourceLabel = sourceLabel
                )
            }
    }

    private fun isTimeout(e: Throwable): Boolean =
        e is SocketTimeoutException || e is InterruptedIOException ||
            e.cause is SocketTimeoutException || e.cause is InterruptedIOException

    companion object {
        private const val TAG = "KodaAudio"
        private const val YOUTUBE_BLOCK_COOLDOWN_MS = 45_000L
        private const val YT_MUSIC_TIMEOUT_COOLDOWN_MS = 30_000L
    }
}

@Singleton
class YouTubePlaylistImportProvider @Inject constructor(
    private val engine: YouTubeAudioEngine
) : ServiceImportProvider {
    override val service: ImportService = ImportService.YOUTUBE

    override fun canHandleUrl(url: String): Boolean = YouTubeMatchScorer.isYouTubePlaylistUrl(url)

    override suspend fun importFromUrl(url: String): Result<ImportedPlaylistDraft> =
        engine.loadPlaylist(url)
}
