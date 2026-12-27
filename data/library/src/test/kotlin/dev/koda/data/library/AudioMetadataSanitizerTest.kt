package dev.koda.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioMetadataSanitizerTest {
    @Test
    fun stripsWebsiteWatermarksFromTitleAndArtist() {
        val (title, artist) = AudioMetadataSanitizer.sanitizeTrackFields(
            rawTitle = "Группа крови [gidmp3.ru]",
            rawArtist = "Кино (zaycev.net)",
            fileName = "song.mp3"
        )
        assertEquals("Группа крови", title)
        assertEquals("Кино", artist)
    }

    @Test
    fun splitsFilenameWhenArtistTagIsUnknown() {
        val (title, artist) = AudioMetadataSanitizer.sanitizeTrackFields(
            rawTitle = "Lida - <3 [gidmp3.ru]",
            rawArtist = "<unknown>",
            fileName = "Lida - <3 (1).mp3"
        )
        assertEquals("<3", title)
        assertEquals("Lida", artist)

        val (title2, artist2) = AudioMetadataSanitizer.sanitizeTrackFields(
            rawTitle = "",
            rawArtist = "Unknown artist",
            fileName = "TheFatRat - Jackpot (1).m4a"
        )
        assertEquals("Jackpot", title2)
        assertEquals("TheFatRat", artist2)
    }

    @Test
    fun extractsPrimaryArtistName() {
        assertEquals("Lida", AudioMetadataSanitizer.primaryArtistName("Lida, Sqwore"))
        assertEquals("akiaura", AudioMetadataSanitizer.primaryArtistName("akiaura feat. LONOWN"))
        assertEquals("HOME", AudioMetadataSanitizer.primaryArtistName("HOME"))
    }
}
