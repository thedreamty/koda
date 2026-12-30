package dev.koda.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMetadataSanitizerTest {
    @Test
    fun splitsMultipleArtistsAndDeduplicates() {
        assertEquals(
            listOf("Miyagi", "Эндшпиль"),
            AudioMetadataSanitizer.splitArtists("Miyagi & Эндшпиль")
        )
        assertEquals(
            listOf("luu", "Nosgov"),
            AudioMetadataSanitizer.splitArtists("luu, Nosgov")
        )
        assertEquals(
            listOf("Artist A", "Artist B", "Artist C"),
            AudioMetadataSanitizer.splitArtists("Artist A feat. Artist B x Artist C")
        )
        assertEquals(
            listOf("плм"),
            AudioMetadataSanitizer.splitArtists("плм, плм")
        )
        assertEquals(
            listOf("Crystal Castles"),
            AudioMetadataSanitizer.splitArtists("Crystal Castles")
        )
        assertTrue(AudioMetadataSanitizer.splitArtists("Unknown artist").isEmpty())
    }

    @Test
    fun sanitizeTrackFieldsStripsCopySuffixAndPreservesYears() {
        assertEquals(
            "Vanished" to "Crystal Castles",
            AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = "Crystal Castles - Vanished (1)",
                rawArtist = "<unknown>",
                fileName = "Crystal Castles - Vanished (1).m4a"
            )
        )
        assertEquals(
            "Last Friday Night (T.G.I.F.)" to "Katy Perry",
            AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = "Katy Perry - Last Friday Night (T.G.I.F.) (1)",
                rawArtist = "<unknown>",
                fileName = "Katy Perry - Last Friday Night (T.G.I.F.) (1).m4a"
            )
        )
        assertEquals(
            "READY OR NOT (2026) - c00lkidd Chase Theme" to "Lyt3",
            AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = "Lyt3 - READY OR NOT (2026) - c00lkidd Chase Theme",
                rawArtist = "<unknown>",
                fileName = "Lyt3 - READY OR NOT (2026) - c00lkidd Chase Theme.m4a"
            )
        )
        assertEquals(
            "Song (1999)" to "Artist",
            AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = "Artist - Song (1999)",
                rawArtist = "<unknown>",
                fileName = "Artist - Song (1999).mp3"
            )
        )
        assertEquals(
            "Song (2025)" to "Artist",
            AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = "Artist - Song (2025)",
                rawArtist = "<unknown>",
                fileName = "Artist - Song (2025).mp3"
            )
        )
        assertEquals(
            "KAZOO!" to "Ksenon",
            AudioMetadataSanitizer.sanitizeTrackFields(
                rawTitle = "Ksenon - KAZOO! (6026)",
                rawArtist = "<unknown>",
                fileName = "Ksenon - KAZOO! (6026).mp3"
            )
        )
    }

    @Test
    fun copySuffixAndCanonicalBaseNameHelpers() {
        assertTrue(AudioMetadataSanitizer.hasCopySuffix("TheFatRat - Jackpot (1).m4a"))
        assertTrue(AudioMetadataSanitizer.hasCopySuffix("Track (2)"))
        assertTrue(AudioMetadataSanitizer.hasCopySuffix("Track (99).mp3"))
        assertFalse(AudioMetadataSanitizer.hasCopySuffix("Lyt3 - READY OR NOT (2026).m4a"))
        assertFalse(AudioMetadataSanitizer.hasCopySuffix("Artist - Song (1999).mp3"))
        assertFalse(AudioMetadataSanitizer.hasCopySuffix("TheFatRat - Jackpot.m4a"))

        assertEquals("Jackpot", AudioMetadataSanitizer.stripDuplicateCopySuffix("Jackpot (1)"))
        assertEquals("Song (2026)", AudioMetadataSanitizer.stripDuplicateCopySuffix("Song (2026)"))
        assertEquals(
            "KAZOO!",
            AudioMetadataSanitizer.stripDuplicateCopySuffix("KAZOO! (6026)", "Ksenon - KAZOO! (6026).mp3")
        )

        val expectedJackpot = AudioMetadataSanitizer.canonicalFileBaseName("TheFatRat - Jackpot.m4a")
        assertEquals(
            expectedJackpot,
            AudioMetadataSanitizer.canonicalFileBaseName("TheFatRat - Jackpot (1).m4a")
        )
        assertEquals(
            AudioMetadataSanitizer.canonicalFileBaseName("LUNA AURA - TOO LITTLE TOO LATE.mp3"),
            AudioMetadataSanitizer.canonicalFileBaseName("LUNA AURA - TOO LITTLE TOO LATE (70044).mp3")
        )
    }
}
