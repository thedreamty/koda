package dev.koda.data.importer

import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.Track
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object TrackMatcher {
    private const val MATCH_THRESHOLD = 0.72f

    private val bracketNoiseRegex = Regex(
        """[\(\[](?:feat\.?|ft\.?|remaster(?:ed)?|official|audio|video|lyrics?|bonus|deluxe|radio edit|explicit|clean|original mix|version|live|\d{4})[^\)\]]*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val featTailRegex = Regex("""\s+(?:feat\.?|ft\.?)\s+.*$""", RegexOption.IGNORE_CASE)
    private val nonWordRegex = Regex("""[^\p{L}\p{N}\s]""")
    private val spacesRegex = Regex("""\s+""")

    fun matchAll(
        drafts: List<ImportedTrackDraft>,
        localTracks: List<Track>
    ): List<ImportedTrackDraft> {
        if (localTracks.isEmpty()) return drafts
        val indexed = localTracks.map { track ->
            IndexedTrack(
                track = track,
                normTitle = normalize(track.title),
                normArtist = normalize(track.artist),
                artistTokens = tokenize(track.artist)
            )
        }
        return drafts.map { draft ->
            val best = findBest(draft, indexed)
            if (best != null) {
                draft.copy(matchedTrack = best.first, matchConfidence = best.second)
            } else {
                draft.copy(matchedTrack = null, matchConfidence = 0f)
            }
        }
    }

    fun matchSingle(draft: ImportedTrackDraft, localTracks: List<Track>): Pair<Track, Float>? {
        if (localTracks.isEmpty()) return null
        val indexed = localTracks.map { track ->
            IndexedTrack(
                track = track,
                normTitle = normalize(track.title),
                normArtist = normalize(track.artist),
                artistTokens = tokenize(track.artist)
            )
        }
        return findBest(draft, indexed)
    }

    fun normalize(raw: String): String {
        return SearchQuerySanitizer.foldDiacriticsAndHomoglyphs(raw)
            .lowercase()
            .replace(bracketNoiseRegex, " ")
            .replace(featTailRegex, " ")
            .replace(nonWordRegex, " ")
            .replace(spacesRegex, " ")
            .trim()
    }

    private fun tokenize(raw: String): Set<String> {
        val norm = normalize(raw)
        if (norm.isEmpty()) return emptySet()
        return norm.split(' ').filter { it.length >= 2 }.toSet()
    }

    private fun findBest(
        draft: ImportedTrackDraft,
        candidates: List<IndexedTrack>
    ): Pair<Track, Float>? {
        val targetTitle = normalize(draft.title)
        if (targetTitle.isEmpty()) return null
        val targetArtist = normalize(draft.artist)
        val targetArtistTokens = tokenize(draft.artist)

        var bestTrack: Track? = null
        var bestScore = 0f

        for (candidate in candidates) {
            val titleScore = similarity(targetTitle, candidate.normTitle)
            if (titleScore < 0.45f) continue

            val artistScore = when {
                targetArtist.isEmpty() || candidate.normArtist.isEmpty() -> 0.5f
                targetArtist == candidate.normArtist -> 1.0f
                else -> max(
                    similarity(targetArtist, candidate.normArtist),
                    tokenOverlap(targetArtistTokens, candidate.artistTokens)
                )
            }

            val draftDuration = draft.durationMs
            val durationScore = if (draftDuration != null && draftDuration > 0L && candidate.track.durationMs > 0L) {
                val diff = abs(draftDuration - candidate.track.durationMs)
                when {
                    diff <= 2_500L -> 1.0f
                    diff <= 5_000L -> 0.85f
                    diff <= 15_000L -> 0.5f
                    else -> 0.1f
                }
            } else {
                0.7f
            }

            val total = (titleScore * 0.58f) + (artistScore * 0.30f) + (durationScore * 0.12f)
            if (total > bestScore) {
                bestScore = total
                bestTrack = candidate.track
            }
        }

        return if (bestTrack != null && bestScore >= MATCH_THRESHOLD) {
            bestTrack to bestScore
        } else {
            null
        }
    }

    private fun tokenOverlap(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        val common = a.count { it in b }
        return common.toFloat() / min(a.size, b.size).toFloat()
    }

    private fun similarity(a: String, b: String): Float {
        if (a == b) return 1f
        if (a.isEmpty() || b.isEmpty()) return 0f
        val distance = levenshtein(a, b)
        val maxLen = max(a.length, b.length)
        return (1f - distance.toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }

    private data class IndexedTrack(
        val track: Track,
        val normTitle: String,
        val normArtist: String,
        val artistTokens: Set<String>
    )
}
