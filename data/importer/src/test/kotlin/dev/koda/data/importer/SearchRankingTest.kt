package dev.koda.data.importer

import dev.koda.core.model.OnlineSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankingTest {
    private fun result(
        id: String,
        title: String,
        artist: String,
        durationMs: Long = 180_000L,
        source: String = "SoundCloud"
    ) = OnlineSearchResult(
        id = id,
        videoUrl = "https://example.com/$id",
        title = title,
        artist = artist,
        durationMs = durationMs,
        thumbnailUrl = null,
        sourceLabel = source
    )

    @Test
    fun wordBoundaryVariantDetectionAvoidsFalsePositivesAndRespectsExplicitRequests() {
        assertTrue(YouTubeMatchScorer.hasUnwantedVariant("Song (Slowed + Reverb)", "Artist Song"))
        assertTrue(YouTubeMatchScorer.hasUnwantedVariant("Song (Remix)", "Artist Song"))
        assertTrue(YouTubeMatchScorer.hasUnwantedVariant("Song (Live at Stadium)", "Artist Song"))
        assertTrue(YouTubeMatchScorer.hasUnwantedVariant("Song [Кавер]", "Artist Song"))

        // Word-boundary check: must not trigger on "Alive" or "Deliver".
        assertFalse(YouTubeMatchScorer.hasUnwantedVariant("Alive", "Artist Alive"))
        assertFalse(YouTubeMatchScorer.hasUnwantedVariant("Deliver Us", "Artist Deliver"))

        // Explicit user request for remix is allowed.
        assertFalse(YouTubeMatchScorer.hasUnwantedVariant("Song (Remix)", "Artist Song Remix"))
    }

    @Test
    fun rankSearchResultsPrefersStudioOriginalsAndFiltersUnrequestedRemixes() {
        val candidates = listOf(
            result("1", "Starboy (Slowed + Reverb)", "The Weeknd", source = "SoundCloud"),
            result("2", "Starboy (Remix)", "The Weeknd", source = "SoundCloud"),
            result("3", "Starboy", "The Weeknd", source = "SoundCloud"),
            result("4", "Starboy", "The Weeknd", source = "YouTube Music"),
            result("5", "Starboy", "The Weeknd", source = "Dysprix Music")
        )
        val ranked = YouTubeMatchScorer.rankSearchResults(candidates, "The Weeknd Starboy")
        assertEquals(3, ranked.size)
        assertTrue(ranked.none { it.title.contains("Slowed") || it.title.contains("Remix") })
        assertTrue(ranked.first().sourceLabel in setOf("Dysprix Music", "YouTube Music"))
    }

    @Test
    fun rankMatchesSkipsThirtySecondPreviewTraps() {
        val candidates = listOf(
            result("preview", "Midnight City", "M83", durationMs = 30_000L, source = "SoundCloud"),
            result("full", "Midnight City", "M83", durationMs = 243_000L, source = "YouTube Music")
        )
        val ranked = YouTubeMatchScorer.rankMatches(candidates, "Midnight City", "M83", 243_000L)
        assertEquals(listOf("full"), ranked.map { it.id })
    }
}
