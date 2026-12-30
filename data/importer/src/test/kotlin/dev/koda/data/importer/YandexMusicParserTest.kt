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

    @Test
    fun parsesSearchTracksAndSkipsUnavailable() {
        val json = """
            {
              "result": {
                "tracks": {
                  "results": [
                    {
                      "id": 12345,
                      "available": true,
                      "title": "ща я далеко",
                      "durationMs": 129600,
                      "coverUri": "avatars.yandex.net/get-music-content/1/%%/cover",
                      "artists": [{"name": "ПОЛМАТЕРИ"}]
                    },
                    {
                      "id": 99999,
                      "available": false,
                      "title": "Unavailable",
                      "artists": [{"name": "Artist"}]
                    },
                    {
                      "id": "67890",
                      "available": true,
                      "title": "Lies",
                      "version": "Radio Edit",
                      "durationMs": 170586,
                      "artists": [{"name": "Pale Waves"}]
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val items = YandexMusicParser.parseSearchTracks(json)
        assertEquals(2, items.size)
        assertEquals("yandex://track/12345", items[0].videoUrl)
        assertEquals("ща я далеко", items[0].title)
        assertEquals("ПОЛМАТЕРИ", items[0].artist)
        assertEquals("Yandex Music", items[0].sourceLabel)
        assertEquals("https://avatars.yandex.net/get-music-content/1/400x400/cover", items[0].thumbnailUrl)
        assertEquals("Lies (Radio Edit)", items[1].title)
    }

    @Test
    fun parsesDownloadInfoAndFiltersPreviewsAndSignsXml() {
        val json = """
            {
              "result": [
                {"codec": "mp3", "bitrateInKbps": 192, "downloadInfoUrl": "https://storage.yandex.net/p", "preview": true},
                {"codec": "mp3", "bitrateInKbps": 320, "downloadInfoUrl": "https://storage.yandex.net/full", "preview": false}
              ]
            }
        """.trimIndent()
        val list = YandexMusicParser.parseDownloadInfoList(json)
        assertEquals(1, list.size)
        assertEquals(320, list[0].bitrateInKbps)
        assertEquals("https://storage.yandex.net/full", list[0].downloadInfoUrl)

        val xml = """
            <download-info>
              <host>s123.storage.yandex.net</host>
              <path>/get-mp3/abc/track.mp3</path>
              <ts>1700000000</ts>
              <s>secret123</s>
            </download-info>
        """.trimIndent()
        val signedUrl = YandexMusicParser.parseDownloadXmlAndSign(xml)
        assertTrue(signedUrl != null)
        val expectedInput = "XGRlBW9FXlekgbPrRHuSiAget-mp3/abc/track.mp3secret123"
        val expectedMd5 = java.security.MessageDigest.getInstance("MD5")
            .digest(expectedInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals("https://s123.storage.yandex.net/get-mp3/$expectedMd5/1700000000/get-mp3/abc/track.mp3", signedUrl)
    }
}
