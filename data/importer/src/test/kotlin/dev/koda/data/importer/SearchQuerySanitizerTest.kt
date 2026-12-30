package dev.koda.data.importer

import dev.koda.core.model.OnlineSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQuerySanitizerTest {
    private fun candidate(
        id: String,
        title: String,
        artist: String,
        durationMs: Long = 160_000L,
        source: String = "SoundCloud"
    ) = OnlineSearchResult(
        id = id,
        videoUrl = "https://soundcloud.com/test/$id",
        title = title,
        artist = artist,
        durationMs = durationMs,
        thumbnailUrl = null,
        sourceLabel = source
    )

    @Test
    fun cleansRealFailingMetadataFromPhone() {
        assertEquals(listOf("GnB Chili", "Vainszu"), SearchQuerySanitizer.splitArtists("GnB Chili, Vainszu"))
        assertEquals(listOf("Mayo"), SearchQuerySanitizer.splitArtists("Mayo."))
        assertEquals(listOf("youngfox", "Stephan Pie"), SearchQuerySanitizer.splitArtists(".youngfox, Stephan Pie"))
        assertEquals(listOf("Zachz Winner", "springs", "maxwell4k"), SearchQuerySanitizer.splitArtists("Zachz Winner, springs!, maxwell4k"))
        assertEquals("my l0v3<3", SearchQuerySanitizer.unescapeHtml("my l0v3&lt;3"))
        assertEquals("11 am", SearchQuerySanitizer.foldDiacriticsAndHomoglyphs("11 \u0430m"))
        assertEquals("LOREN", SearchQuerySanitizer.foldDiacriticsAndHomoglyphs("L\u00D8REN"))
        assertEquals("не играй со мной", SearchQuerySanitizer.coreTitle("не играй со мной!!!(?) >______<"))
        assertEquals("СТРОИТЬ", SearchQuerySanitizer.coreTitle("СТРОИТЬ - prod. by швеция"))
        assertEquals("cry for me", SearchQuerySanitizer.coreTitle("cry for me (Discoplug)"))
        assertEquals("This Fffire", SearchQuerySanitizer.coreTitle("This Fffire (Tribute Version Originally Performed By Franz Ferdinand) (Cyberpunk Edgerunners 2022)"))
        assertTrue(SearchQuerySanitizer.foldDiacriticsAndHomoglyphs("Мой трек").contains('й'))
    }

    @Test
    fun buildQueryCascadeSplitsArtistsAndStuckSuffixesAndTransliterates() {
        val q1 = SearchQuerySanitizer.buildQueryCascade("oeaoeaextended", "Emray")
        assertTrue(q1.any { it.equals("Emray oeaoea extended", ignoreCase = true) })

        val q2 = SearchQuerySanitizer.buildQueryCascade("Контракт", "Poshlaya Molly")
        assertTrue(q2.any { it.contains("пошлая", ignoreCase = true) })

        val q3 = SearchQuerySanitizer.buildQueryCascade("Я тебе соврал", "Lida, Dmitry Malikov")
        assertEquals("Lida Я тебе соврал", q3.first())
        assertTrue(q3.any { it.startsWith("Dmitry Malikov") })

        val q4 = SearchQuerySanitizer.buildQueryCascade("Midnight", "Кино")
        assertTrue(q4.any { it.contains("kino", ignoreCase = true) })
    }

    @Test
    fun scorerMatchesMultiArtistDiacriticsCompactAndTransliteratedTracks() {
        val multi = YouTubeMatchScorer.rankMatches(
            listOf(candidate("1", "discopled", "Zachz Winner", 87_000L)),
            targetTitle = "discopled",
            targetArtist = "Zachz Winner, springs!, maxwell4k",
            targetDurationMs = 87_000L
        )
        assertEquals(1, multi.size)

        val diacritic = YouTubeMatchScorer.rankMatches(
            listOf(candidate("2", "SATURDAY", "LOREN", 156_000L)),
            targetTitle = "SATURDAY",
            targetArtist = "L\u00D8REN",
            targetDurationMs = 156_257L
        )
        assertEquals(1, diacritic.size)

        val underscore = YouTubeMatchScorer.rankMatches(
            listOf(candidate("3", "Прогулка", "KiraDe", 202_000L)),
            targetTitle = "Прогулка",
            targetArtist = "Kira_De",
            targetDurationMs = 202_227L
        )
        assertEquals(1, underscore.size)

        val translit = YouTubeMatchScorer.rankMatches(
            listOf(candidate("4", "Контракт", "Пошлая Молли", 204_000L)),
            targetTitle = "Контракт",
            targetArtist = "Poshlaya Molly",
            targetDurationMs = 204_756L
        )
        assertEquals(1, translit.size)

        val extended = YouTubeMatchScorer.rankMatches(
            listOf(candidate("5", "oeaoea extended", "Emray", 186_000L)),
            targetTitle = "oeaoeaextended",
            targetArtist = "Emray",
            targetDurationMs = 186_095L
        )
        assertEquals(1, extended.size)

        val bracketed = YouTubeMatchScorer.pickBestMatch(
            listOf(candidate("6", "cry for me", "Zachz Winner", 109_000L)),
            targetTitle = "cry for me (Discoplug)",
            targetArtist = "Zachz Winner",
            targetDurationMs = 109_000L
        )
        assertNotNull(bracketed)
    }

    @Test
    fun variantSynonymGroupsAllowSpeedUpSpellingVariations() {
        assertFalse(YouTubeMatchScorer.hasUnwantedVariant("Рассвет (Speed Up)", "AsteraSounds Рассвет [SpeedUp]"))
        assertFalse(YouTubeMatchScorer.hasUnwantedVariant("Track Ремикс", "Artist Track Remix"))
        assertTrue(YouTubeMatchScorer.hasUnwantedVariant("Track (Speed Up)", "Artist Track"))
    }
}
