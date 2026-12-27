package dev.koda.data.importer

import dev.koda.core.model.ImportService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DysprixJsonParserTest {
    @Test
    fun parsesPlaylistUrlId() {
        assertEquals("42", DysprixJsonParser.parsePlaylistUrlId("https://music.dysprix.space/playlists/42"))
        assertEquals("abc_99", DysprixJsonParser.parsePlaylistUrlId("https://music.dysprix.space/api/v1/playlists/abc_99?foo=bar"))
        assertTrue(DysprixJsonParser.isDysprixUrl("https://music.dysprix.space/tracks/10"))
    }

    @Test
    fun parsesPlaylistsAndTracksWithFallbackCover() {
        val plJson = """
            {"playlists":[{"id":7,"name":"Night Drive","track_count":12,"owner":"dysprix"}]}
        """.trimIndent()
        val playlists = DysprixJsonParser.parsePlaylists(plJson, "mc_live_test")
        assertEquals(1, playlists.size)
        assertEquals("7", playlists[0].id)
        assertEquals(ImportService.DYSPRIX, playlists[0].service)
        assertEquals("Night Drive", playlists[0].title)
        assertEquals(12, playlists[0].trackCount)

        val tracksJson = """
            {"playlist":{"name":"Favorites","tracks":[{"id":105,"title":"Echoes","artist":"Luna","duration":185}]}}
        """.trimIndent()
        val draft = DysprixJsonParser.parsePlaylistDraft(tracksJson, "Fallback", "https://music.dysprix.space/api/v1/playlists/7", "mc_live_test")
        assertEquals("Favorites", draft.name)
        assertEquals(1, draft.tracks.size)
        assertEquals("Echoes", draft.tracks[0].title)
        assertEquals("Luna", draft.tracks[0].artist)
        assertEquals(185_000L, draft.tracks[0].durationMs)
        assertNotNull(draft.coverUrl)
        assertTrue(draft.coverUrl!!.contains("/api/v1/tracks/105/cover?api_key=mc_live_test"))
    }

    @Test
    fun parsesSyncedLyricsOverPlain() {
        val raw = """{"plain":"hello","synced":"[00:01.00]hello"}"""
        assertEquals("[00:01.00]hello", DysprixJsonParser.parseLyrics(raw))
        assertEquals("only plain", DysprixJsonParser.parseLyrics("""{"plain":"only plain","synced":""}"""))
    }
}
