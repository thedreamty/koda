package dev.koda.data.importer

import dev.koda.core.model.ImportService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyPlaylistParserTest {
    @Test
    fun parsesWebUrlsAndSpotifyUris() {
        val pl = SpotifyPlaylistParser.parseUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123")
        assertNotNull(pl)
        assertEquals("playlist", pl?.type)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", pl?.id)

        val album = SpotifyPlaylistParser.parseUrl("https://open.spotify.com/intl-ru/album/4aawyAB9vmqN3uQ7FjRGTy")
        assertEquals("album", album?.type)
        assertEquals("4aawyAB9vmqN3uQ7FjRGTy", album?.id)

        val uri = SpotifyPlaylistParser.parseUrl("spotify:playlist:12345ABCDE")
        assertEquals("playlist", uri?.type)
        assertEquals("12345ABCDE", uri?.id)
    }

    @Test
    fun extractsTracksFromEmbedNextDataHtml() {
        val html = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "name": "Evening Drive",
                        "type": "playlist",
                        "visualIdentity": {
                          "image": [{"url": "https://i.scdn.co/image/cover.jpg"}]
                        },
                        "trackList": [
                          {"title": "Nightcall", "subtitle": "Kavinsky", "duration": 258000},
                          {"title": "Resonance", "subtitle": "HOME", "duration": 212000}
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script>
            </body></html>
        """.trimIndent()

        val result = SpotifyPlaylistParser.parseEmbedHtml(html, "https://open.spotify.com/playlist/test")
        assertTrue(result.isSuccess)
        val draft = result.getOrThrow()
        assertEquals(ImportService.SPOTIFY, draft.service)
        assertEquals("Evening Drive", draft.name)
        assertEquals("https://i.scdn.co/image/cover.jpg", draft.coverUrl)
        assertEquals(2, draft.tracks.size)
        assertEquals("Nightcall", draft.tracks[0].title)
        assertEquals("Kavinsky", draft.tracks[0].artist)
        assertEquals(258_000L, draft.tracks[0].durationMs)
    }

    @Test
    fun parsesExportifyCsv() {
        val csv = """
            Track URI,Track Name,Artist Name(s),Album Name,Track Duration (ms)
            spotify:track:1,"Night, Call","Kavinsky;Lovefoxxx","OutRun",258000
        """.trimIndent()

        val result = LocalPlaylistFileParser.parse("exportify.csv", csv)
        assertTrue(result.isSuccess)
        val draft = result.getOrThrow()
        assertEquals(1, draft.tracks.size)
        assertEquals("Night, Call", draft.tracks[0].title)
        assertEquals("Kavinsky,Lovefoxxx", draft.tracks[0].artist)
        assertEquals("OutRun", draft.tracks[0].album)
        assertEquals(258_000L, draft.tracks[0].durationMs)
    }
}
