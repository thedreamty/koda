package dev.koda.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameSanitizerTest {
    @Test
    fun stripsLeadingDotSoFilesAreNotHidden() {
        val result = buildSafeTrackFileName(".youngfox, Stephan Pie", "Hurt Me")
        assertEquals("youngfox, Stephan Pie - Hurt Me", result)
        assertFalse(result.startsWith("."))
    }

    @Test
    fun keepsTitleWhenArtistListIsVeryLong() {
        val artist = "threehearts, athysue, Dollatega, OYO, АНМАСК, eikko, \$ketchy, chekki, модеус, tears, oyrhh, umel"
        val result = buildSafeTrackFileName(artist, "My Song")
        assertTrue(result.contains(" - My Song"))
        assertTrue(result.length <= 96)
    }

    @Test
    fun appendsOptionalSuffixCleanly() {
        assertEquals("Artist - Title (r12345)", buildSafeTrackFileName("Artist", "Title", suffix = "r12345"))
    }
}
