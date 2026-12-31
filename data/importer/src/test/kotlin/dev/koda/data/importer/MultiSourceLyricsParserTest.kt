package dev.koda.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSourceLyricsParserTest {
    @Test
    fun cleansNoisyTitlesAndPlaceholderArtists() {
        assertEquals(
            "Blinding Lights",
            MultiSourceLyricsParsers.cleanTrackTitleForLyrics("Blinding Lights (Official Video) [HD]")
        )
        assertEquals(
            "Sunset",
            MultiSourceLyricsParsers.cleanTrackTitleForLyrics("Sunset (feat. Guest) - Radio Edit")
        )
        assertEquals("", MultiSourceLyricsParsers.cleanArtistForLyrics("Unknown artist"))
        assertEquals("", MultiSourceLyricsParsers.cleanArtistForLyrics("<unknown>"))
        assertEquals("Miyagi", MultiSourceLyricsParsers.cleanArtistForLyrics("Miyagi & Andy Panda"))
    }

    @Test
    fun convertsBetterLyricsTtmlToWordSyncedLrcAndPreservesSyllables() {
        val json = """
            {
              "ttml": "<tt><body><div><p begin=\"27.395\" end=\"28.960\"><span begin=\"27.395\" end=\"27.549\">I</span> <span begin=\"27.549\" end=\"27.740\">been</span> <span begin=\"27.740\" end=\"28.960\">tryna</span></p><p begin=\"30.189\" end=\"32.529\"><span begin=\"30.189\" end=\"30.396\">long</span> <span begin=\"30.396\" end=\"31.000\">e</span><span begin=\"31.000\" end=\"32.529\">nough</span><span ttm:role=\"x-bg\" begin=\"32.000\" end=\"32.500\">(oh)</span></p></div></body></tt>"
            }
        """.trimIndent()
        val lrc = MultiSourceLyricsParsers.parseBetterLyricsTtmlJson(json)
        assertNotNull(lrc)
        val parsed = LrcParser.parse(lrc)
        assertNotNull(parsed)
        assertTrue(parsed!!.isSynced)
        assertEquals(2, parsed.lines.size)
        assertEquals("I been tryna", parsed.lines[0].text)
        assertTrue(parsed.lines[0].words.isNotEmpty())
        assertEquals("long enough", parsed.lines[1].text)
        assertFalse(parsed.lines[1].text.contains("(oh)"))
    }

    @Test
    fun scoresLrclibCandidatesByTitleArtistAndDuration() {
        val json = """
            [
              {
                "trackName": "Wrong Song",
                "artistName": "Other Artist",
                "duration": 180.0,
                "syncedLyrics": "[00:01.00]Wrong\n[00:05.00]Line"
              },
              {
                "trackName": "позорник",
                "artistName": "плм",
                "duration": 124.0,
                "plainLyrics": "Первая строка текста\nВторая строка текста"
              },
              {
                "trackName": "позорник",
                "artistName": "плм",
                "duration": 120.0,
                "syncedLyrics": "[00:05.00]Первая строка\n[00:10.00]Вторая строка"
              }
            ]
        """.trimIndent()
        val (synced, plain) = MultiSourceLyricsParsers.parseLrclibScored(json, "позорник", "плм", 120_000L)
        assertNotNull(synced)
        assertTrue(synced!!.contains("Первая строка"))
        assertNotNull(plain)
    }

    @Test
    fun netEaseMatcherRejectsWrongSongAndStripsCreditLines() {
        val searchJson = """
            {
              "result": {
                "songs": [
                  {
                    "id": 111,
                    "name": "I Got Love",
                    "ar": [{"name": "Miyagi"}],
                    "dt": 270000
                  },
                  {
                    "id": 222,
                    "name": "Minor",
                    "ar": [{"name": "Miyagi"}],
                    "dt": 175000
                  }
                ]
              }
            }
        """.trimIndent()
        assertEquals(222L, MultiSourceLyricsParsers.pickNetEaseSongId(searchJson, "Minor", "Miyagi", 175_000L))

        val lyricJson = """
            {
              "lrc": {
                "lyric": "[00:00.00] 作词 : Test\n[00:01.00] 作曲 : Test\n[00:10.00]First real line\n[00:14.00]Second real line"
              }
            }
        """.trimIndent()
        val cleaned = MultiSourceLyricsParsers.parseNetEaseLyricJson(lyricJson)
        assertNotNull(cleaned)
        assertFalse(cleaned!!.contains("作词"))
        assertTrue(cleaned.contains("First real line"))
    }

    @Test
    fun extractsGeniusLyricsFromBalancedDivsWithoutExcludedHeader() {
        val html = """
            <html><body>
            <div data-lyrics-container="true" class="box">
              <div data-exclude-from-selection="true" class="hdr"><div><span>4 Contributors</span></div></div>
              First verse line one<br/>First verse line two &amp; more
            </div>
            <div data-lyrics-container="true" class="box">
              Second verse line &#x27;quoted&#x27;
            </div>
            </body></html>
        """.trimIndent()
        val text = MultiSourceLyricsParsers.extractGeniusLyricsFromHtml(html)
        assertNotNull(text)
        assertFalse(text!!.contains("Contributors"))
        assertTrue(text.contains("First verse line two & more"))
        assertTrue(text.contains("Second verse line 'quoted'"))
    }

    @Test
    fun cleansLyricsOvhHeaderAndLineEndings() {
        val json = """
            {"lyrics": "Paroles de la chanson Blinding Lights par The Weeknd\r\nYeah\r\n\r\nI've been tryna call for a long time"}
        """.trimIndent()
        val cleaned = MultiSourceLyricsParsers.parseLyricsOvhJson(json)
        assertNotNull(cleaned)
        assertFalse(cleaned!!.startsWith("Paroles"))
        assertTrue(cleaned.startsWith("Yeah"))
    }

    @Test
    fun returnsNullForInvalidGeniusUrlOrShortOvhPayload() {
        val badGenius = """
            {"response":{"sections":[{"hits":[{"result":{"url":"https://evil.example/x","title":"Song","artist_names":"Artist"}}]}]}}
        """.trimIndent()
        assertNull(MultiSourceLyricsParsers.pickGeniusSongUrl(badGenius, "Song", "Artist"))
        assertNull(MultiSourceLyricsParsers.parseLyricsOvhJson("""{"lyrics":"too short"}"""))
    }

    @Test
    fun itunesPickerPrefersOriginalArtistOverSlowedBootleg() {
        val json = """
            {
              "results": [
                {
                  "trackId": 100,
                  "trackName": "i walk this earth all by myself (slowed + reverb)",
                  "artistName": "Random Bootleg",
                  "trackTimeMillis": 220000
                },
                {
                  "trackId": 200,
                  "trackName": "i walk this earth all by myself",
                  "artistName": "EKKSTACY",
                  "trackTimeMillis": 136000
                }
              ]
            }
        """.trimIndent()
        assertEquals(
            200L,
            MultiSourceLyricsParsers.pickItunesTrackId(json, "i walk this earth all by myself", "EKKSTACY", 136_000L)
        )
    }

    @Test
    fun parsesPaxsenixAppleMusicSyllablesIntoWordSyncedLrc() {
        val json = """
            {
              "type": "Syllable",
              "content": [
                {
                  "text": [
                    {"timestamp": 17620, "text": "In", "part": false},
                    {"timestamp": 17855, "text": "the", "part": false},
                    {"timestamp": 18372, "text": "dark,", "part": false}
                  ]
                },
                {
                  "text": [
                    {"timestamp": 21635, "text": "for", "part": false},
                    {"timestamp": 22000, "text": "e", "part": true},
                    {"timestamp": 22300, "text": "ver", "part": false}
                  ]
                }
              ]
            }
        """.trimIndent()
        val lrc = MultiSourceLyricsParsers.parsePaxsenixAppleMusicJson(json)
        assertNotNull(lrc)
        val parsed = LrcParser.parse(lrc)
        assertNotNull(parsed)
        assertTrue(parsed!!.isSynced)
        assertEquals(2, parsed.lines.size)
        assertEquals("In the dark,", parsed.lines[0].text)
        assertTrue(parsed.lines[0].words.size >= 3)
        assertEquals("for ever", parsed.lines[1].text)
    }

    @Test
    fun parsesNetEaseYrcWordSyncAndFallsBackToLrcWhenEmpty() {
        val yrcJson = """
            {
              "yrc": {
                "lyric": "{\"t\":0,\"c\":[]}\n[17590,3330](17590,270,0)In (17860,420,0)the (18280,690,0)dark\n[21630,2000](21630,300,0)We (21930,400,0)run"
              },
              "lrc": {
                "lyric": "[00:17.59]In the dark\n[00:21.63]We run"
              }
            }
        """.trimIndent()
        val yrcLrc = MultiSourceLyricsParsers.parseNetEaseLyricJson(yrcJson)
        assertNotNull(yrcLrc)
        assertTrue(yrcLrc!!.contains('<') && yrcLrc.contains('>'))
        val parsed = LrcParser.parse(yrcLrc)
        assertEquals("In the dark", parsed!!.lines[0].text)
        assertTrue(parsed.lines[0].words.isNotEmpty())

        val fallbackJson = """
            {
              "yrc": {"lyric": ""},
              "lrc": {"lyric": "[00:10.00]Line one\n[00:15.00]Line two"}
            }
        """.trimIndent()
        val fallback = MultiSourceLyricsParsers.parseNetEaseLyricJson(fallbackJson)
        assertNotNull(fallback)
        assertFalse(fallback!!.contains('<'))
    }

    @Test
    fun rejectsAllZeroPaxsenixAndStaticTtml() {
        val paxsenixAllZero = """
            {
              "content": [
                {"duration": 0, "endtime": 0, "timestamp": 0, "text": [{"duration": 0, "endtime": 0, "part": false, "text": "\uFEFFБездушная машина", "timestamp": 0}]},
                {"duration": 0, "endtime": 0, "timestamp": 0, "text": [{"duration": 0, "endtime": 0, "part": false, "text": "Не лайкаю истории", "timestamp": 0}]}
              ]
            }
        """.trimIndent()
        org.junit.Assert.assertNull(MultiSourceLyricsParsers.parsePaxsenixAppleMusicJson(paxsenixAllZero))

        val staticTtml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" lrc:timing="None">
              <body><div><p begin="00:00.00">Line one</p><p begin="00:00.00">Line two</p></div></body>
            </tt>
        """.trimIndent()
        org.junit.Assert.assertNull(MultiSourceLyricsParsers.ttmlToEnhancedLrc(staticTtml))
    }
}
