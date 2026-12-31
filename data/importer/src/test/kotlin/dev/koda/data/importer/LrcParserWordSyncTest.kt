package dev.koda.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserWordSyncTest {

    @Test
    fun parsesStandardEnhancedLrcWithTrailingEndTag() {
        val parsed = LrcParser.parse("[00:12.00]<00:12.00>Hello <00:12.50>world<00:13.10>")
        assertNotNull(parsed)
        assertTrue(parsed!!.isSynced)
        assertEquals(1, parsed.lines.size)

        val line = parsed.lines.first()
        assertEquals("Hello world", line.text)
        assertEquals(2, line.words.size)

        assertEquals("Hello ", line.words[0].text)
        assertEquals(12_000L, line.words[0].startMs)
        assertEquals(12_500L, line.words[0].endMs)

        assertEquals("world", line.words[1].text)
        assertEquals(12_500L, line.words[1].startMs)
        assertEquals(13_100L, line.words[1].endMs)
    }

    @Test
    fun parsesUntaggedLeadingFirstWordUsingLineTimestamp() {
        val parsed = LrcParser.parse("[00:05.00]First <00:05.40>second")
        assertNotNull(parsed)
        val line = parsed!!.lines.first()
        assertEquals("First second", line.text)
        assertEquals(2, line.words.size)

        assertEquals("First ", line.words[0].text)
        assertEquals(5_000L, line.words[0].startMs)
        assertEquals(5_400L, line.words[0].endMs)

        assertEquals("second", line.words[1].text)
        assertEquals(5_400L, line.words[1].startMs)
        assertEquals(null, line.words[1].endMs)
    }

    @Test
    fun preservesSyllableTagsWithoutInsertingSpaces() {
        val parsed = LrcParser.parse("[00:10.00]<00:10.00>He<00:10.20>llo")
        assertNotNull(parsed)
        val line = parsed!!.lines.first()
        assertEquals("Hello", line.text)
        assertEquals("Hello", line.words.joinToString("") { it.text })
        assertEquals(10_000L, line.words[0].startMs)
        assertEquals(10_200L, line.words[0].endMs)
        assertEquals(10_200L, line.words[1].startMs)
    }

    @Test
    fun shiftsWordTimestampsForRepeatedLineTags() {
        val parsed = LrcParser.parse("[00:10.00][01:10.00]<00:10.00>Go <00:10.50>now")
        assertNotNull(parsed)
        assertEquals(2, parsed!!.lines.size)

        val first = parsed.lines[0]
        val second = parsed.lines[1]

        assertEquals(10_000L, first.timeMs)
        assertEquals(10_000L, first.words[0].startMs)
        assertEquals(10_500L, first.words[1].startMs)

        assertEquals(70_000L, second.timeMs)
        assertEquals(70_000L, second.words[0].startMs)
        assertEquals(70_500L, second.words[0].endMs)
        assertEquals(70_500L, second.words[1].startMs)
    }

    @Test
    fun keepsLineOnlySyncedLyricsWithEmptyWords() {
        val parsed = LrcParser.parse("[00:10.00]Just a line")
        assertNotNull(parsed)
        val line = parsed!!.lines.first()
        assertEquals("Just a line", line.text)
        assertTrue(line.words.isEmpty())
    }

    @Test
    fun degradesAllZeroEnhancedLrcToPlainAndDetectsDegenerateTimestamps() {
        val broken = "[00:00.00]<00:00.00>\uFEFFFirst line\n[00:00.00]<00:00.00>Second line\n[00:00.00]<00:00.00>Third line"
        assertTrue(LrcParser.hasDegenerateTimestamps(broken))
        assertFalse(LrcParser.hasDegenerateTimestamps("[00:05.22]First line\n[00:08.60]Second line"))

        val parsed = LrcParser.parse(broken)
        assertNotNull(parsed)
        assertFalse(parsed!!.isSynced)
        assertEquals("First line", parsed.lines[0].text)
        assertNull(parsed.lines[0].timeMs)
        assertTrue(parsed.lines[0].words.isEmpty())
    }
}
