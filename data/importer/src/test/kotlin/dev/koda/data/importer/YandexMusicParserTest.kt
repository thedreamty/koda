package dev.koda.data.importer

import dev.koda.core.model.ImportService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YandexMusicParserTest {
    @Test
    fun parsesClassicAndUuidUrls() {
        val classic = YandexMusicParser.parseUrl("https://music.yandex.ru/users/demo/playlists/1042")
        assertTrue(classic is YandexResourceRef.UserPlaylist)
        classic as YandexResourceRef.UserPlaylist
        assertEquals("demo", classic.owner)
        assertEquals("1042", classic.kind)

        val uuid = YandexMusicParser.parseUrl("https://music.yandex.ru/playlists/lk.ab12cd34-ef56")
        assertTrue(uuid is YandexResourceRef.UuidPlaylist)
        assertEquals("lk.ab12cd34-ef56", (uuid as YandexResourceRef.UuidPlaylist).uuid)
    }

    @Test
    fun parsesPlaylistJsxJson() {
        val json = """
            {
              "playlist": {
                "title": "Утренний сборник",
                "cover": {"uri": "avatars.yandex.net/get-music-content/1/%%/cover"},
                "tracks": [
                  {
                    "title": "Спокойная ночь",
                    "durationMs": 367000,
                    "artists": [{"name": "Кино"}],
                    "albums": [{"title": "Группа крови"}]
                  }
                ]
              }
            }
        """.trimIndent()

        val result = YandexMusicParser.parseJson(json, "https://music.yandex.ru/users/demo/playlists/1")
        assertTrue(result.isSuccess)
        val draft = result.getOrThrow()
        assertEquals(ImportService.YANDEX_MUSIC, draft.service)
        assertEquals("Утренний сборник", draft.name)
        assertEquals("https://avatars.yandex.net/get-music-content/1/400x400/cover", draft.coverUrl)
        assertEquals(1, draft.tracks.size)
        assertEquals("Спокойная ночь", draft.tracks[0].title)
        assertEquals("Кино", draft.tracks[0].artist)
        assertEquals(367_000L, draft.tracks[0].durationMs)
    }

    @Test
    fun parsesApiMusicYandexResultEnvelope() {
        val json = """
            {
              "result": {
                "title": "Roadtrip",
                "tracks": [
                  {
                    "track": {
                      "title": "Группа крови",
                      "durationMs": 284000,
                      "artists": [{"name": "Кино"}]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = YandexMusicParser.parseJson(json)
        assertTrue(result.isSuccess)
        val draft = result.getOrThrow()
        assertEquals("Roadtrip", draft.name)
        assertEquals("Группа крови", draft.tracks[0].title)
    }

    @Test
    fun failsCleanlyOnCaptchaHtml() {
        val html = "<html><body>showcaptcha challenge</body></html>"
        val result = YandexMusicParser.parseJson(html)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is ImportException.CaptchaOrBlocked)
    }
}
