package dev.koda.data.importer

import dev.koda.core.model.ImportedTrackDraft
import dev.koda.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TrackMatcherTest {
    private val localLibrary = listOf(
        Track(
            id = 1L,
            uri = "content://audio/1",
            title = "Ёлка в лесу",
            artist = "Кино",
            album = "Звезда",
            albumId = 10L,
            artworkUri = null,
            durationMs = 210_000L
        ),
        Track(
            id = 2L,
            uri = "content://audio/2",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up",
            albumId = 11L,
            artworkUri = null,
            durationMs = 243_000L
        )
    )

    @Test
    fun matchesCyrillicYoAndYe() {
        val draft = ImportedTrackDraft(
            title = "Елка в лесу",
            artist = "Кино",
            durationMs = 211_000L
        )
        val matched = TrackMatcher.matchSingle(draft, localLibrary)
        assertNotNull(matched)
        assertEquals(1L, matched?.first?.id)
    }

    @Test
    fun stripsBracketNoiseAndFeatSuffix() {
        val draft = ImportedTrackDraft(
            title = "Midnight City (Remastered 2021) [Official Audio]",
            artist = "M83 feat. Guest",
            durationMs = 244_000L
        )
        val matched = TrackMatcher.matchSingle(draft, localLibrary)
        assertNotNull(matched)
        assertEquals(2L, matched?.first?.id)
    }

    @Test
    fun returnsNullWhenTrackDoesNotMatch() {
        val draft = ImportedTrackDraft(
            title = "Completely Different Song",
            artist = "Unknown Band",
            durationMs = 180_000L
        )
        assertNull(TrackMatcher.matchSingle(draft, localLibrary))
    }
}
