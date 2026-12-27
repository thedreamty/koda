package dev.koda.data.importer

import dev.koda.core.model.OnlineSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenResolversAndTextListTest {
    @Test
    fun detectsYouTubePlaylistUrls() {
        assertTrue(YouTubeMatchScorer.isYouTubePlaylistUrl("https://www.youtube.com/playlist?list=PL1234567890abc"))
        assertTrue(YouTubeMatchScorer.isYouTubePlaylistUrl("https://music.youtube.com/playlist?list=RDCLAK5uy_abc123"))
        assertTrue(YouTubeMatchScorer.isYouTubePlaylistUrl("https://youtu.be/dQw4w9WgXcQ?list=PLxyz"))
        assertFalse(YouTubeMatchScorer.isYouTubePlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(YouTubeMatchScorer.isYouTubePlaylistUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
    }

    @Test
    fun picksBestYouTubeMatchWithOfficialAudioNoise() {
        val candidates = listOf(
            OnlineSearchResult(
                id = "1",
                videoUrl = "https://youtube.com/watch?v=aaa",
                title = "Кино - Группа крови (Official Audio)",
                artist = "KinoChannel",
                durationMs = 285_000L,
                thumbnailUrl = null,
                sourceLabel = "YouTube"
            ),
            OnlineSearchResult(
                id = "2",
                videoUrl = "https://youtube.com/watch?v=bbb",
                title = "Совершенно другой трек",
                artist = "Other Artist",
                durationMs = 190_000L,
                thumbnailUrl = null,
                sourceLabel = "YouTube"
            )
        )
        val picked = YouTubeMatchScorer.pickBestMatch(
            candidates = candidates,
            targetTitle = "Группа крови",
            targetArtist = "Кино",
            targetDurationMs = 284_000L
        )
        assertNotNull(picked)
        assertEquals("1", picked?.id)
    }

    @Test
    fun picksBestYouTubeMusicEnglishMatch() {
        val candidates = listOf(
            OnlineSearchResult(
                id = "10",
                videoUrl = "https://youtube.com/watch?v=xyz",
                title = "Resonance",
                artist = "HOME",
                durationMs = 212_000L,
                thumbnailUrl = "https://img.example.com/res.jpg",
                sourceLabel = "YouTube Music"
            ),
            OnlineSearchResult(
                id = "11",
                videoUrl = "https://youtube.com/watch?v=qqq",
                title = "Resonance (Slowed + Reverb 1 Hour)",
                artist = "RandomEdits",
                durationMs = 3_600_000L,
                thumbnailUrl = null,
                sourceLabel = "YouTube"
            )
        )
        val picked = YouTubeMatchScorer.pickBestMatch(
            candidates = candidates,
            targetTitle = "Resonance",
            targetArtist = "HOME",
            targetDurationMs = 212_000L
        )
        assertNotNull(picked)
        assertEquals("10", picked?.id)
    }

    @Test
    fun parsesAudiusSearchResponseAndMatchesBestTrack() {
        val json = """
            {
              "data": [
                {
                  "id": "track_123",
                  "title": "Nightcall",
                  "duration": 258,
                  "is_streamable": true,
                  "user": {"name": "Kavinsky"},
                  "artwork": {"480x480": "https://img.audius.co/480.jpg"}
                },
                {
                  "id": "track_999",
                  "title": "Unrelated Ambient",
                  "duration": 180,
                  "is_streamable": true,
                  "user": {"name": "Other"}
                }
              ]
            }
        """.trimIndent()

        val result = AudiusResponseParser.parseSearchResults(
            rawJson = json,
            targetTitle = "Nightcall",
            targetArtist = "Kavinsky",
            targetDurationMs = 258_000L
        )
        assertNotNull(result)
        assertEquals("Audius", result?.sourceName)
        assertEquals("https://api.audius.co/v1/tracks/track_123/stream", result?.downloadUrl)
        assertEquals("https://img.audius.co/480.jpg", result?.coverUrl)
    }

    @Test
    fun parsesPlainTextTracklistWithNumbering() {
        val text = """
            1. HOME - Resonance
            2) Кино – Группа крови
            Daft Punk - Veridis Quo
        """.trimIndent()
        val result = LocalPlaylistFileParser.parsePlainTextList(text, "Pasted")
        assertTrue(result.isSuccess)
        val draft = result.getOrThrow()
        assertEquals(3, draft.tracks.size)
        assertEquals("HOME", draft.tracks[0].artist)
        assertEquals("Resonance", draft.tracks[0].title)
        assertEquals("Кино", draft.tracks[1].artist)
        assertEquals("Группа крови", draft.tracks[1].title)
        assertEquals("Daft Punk", draft.tracks[2].artist)
    }

    @Test
    fun extractsUrlsFromSharedText() {
        val spotifyShare = "Check out this playlist https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=xyz"
        val sp = SpotifyPlaylistParser.parseUrl(spotifyShare)
        assertNotNull(sp)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", sp?.id)

        val yandexShare = "Слушай https://music.yandex.ru/users/demo/playlists/1042"
        val ya = YandexMusicParser.parseUrl(yandexShare)
        assertTrue(ya is YandexResourceRef.UserPlaylist)
    }

    @Test
    fun parsesSoundCloudFmp4HlsPlaylistWithInitSegment() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-TARGETDURATION:10
            #EXT-X-MAP:URI="init.mp4?token=abc"
            #EXTINF:10.0,
            data000.m4s?token=abc
            #EXTINF:10.0,
            https://cdn.example.com/data001.m4s?token=abc
            #EXT-X-ENDLIST
        """.trimIndent()
        val segments = HlsPlaylistParser.parseMediaSegments(
            m3u8,
            "https://playback.example.com/track/playlist.m3u8"
        )
        assertEquals(3, segments.size)
        assertEquals("https://playback.example.com/track/init.mp4?token=abc", segments[0])
        assertEquals("https://playback.example.com/track/data000.m4s?token=abc", segments[1])
        assertEquals("https://cdn.example.com/data001.m4s?token=abc", segments[2])
    }

    @Test
    fun penalizesSlowedAndCoverVariantsInMatchRanking() {
        val candidates = listOf(
            OnlineSearchResult(
                id = "slowed",
                videoUrl = "https://soundcloud.com/a/slowed",
                title = "If You Care (Slowed + Reverb)",
                artist = "akiaura, LONOWN",
                durationMs = 210_000L,
                thumbnailUrl = null,
                sourceLabel = "SoundCloud"
            ),
            OnlineSearchResult(
                id = "cover",
                videoUrl = "https://soundcloud.com/a/cover",
                title = "If You Care (acoustic cover)",
                artist = "akiaura",
                durationMs = 190_000L,
                thumbnailUrl = null,
                sourceLabel = "SoundCloud"
            ),
            OnlineSearchResult(
                id = "orig",
                videoUrl = "https://soundcloud.com/a/orig",
                title = "If You Care",
                artist = "akiaura, LONOWN, Sace",
                durationMs = 185_000L,
                thumbnailUrl = null,
                sourceLabel = "SoundCloud"
            )
        )
        val ranked = YouTubeMatchScorer.rankMatches(
            candidates = candidates,
            targetTitle = "If You Care",
            targetArtist = "akiaura, LONOWN, Sace",
            targetDurationMs = 185_000L
        )
        assertTrue(ranked.isNotEmpty())
        assertEquals("orig", ranked.first().id)
    }

    @Test
    fun matchesShortSymbolTitleLikeLidaHeartAndRejectsUnrelatedArtist() {
        val candidates = listOf(
            OnlineSearchResult(
                id = "bad",
                videoUrl = "https://soundcloud.com/other/track3",
                title = "Track 3",
                artist = "Random DJ",
                durationMs = 180_000L,
                thumbnailUrl = null,
                sourceLabel = "SoundCloud"
            ),
            OnlineSearchResult(
                id = "good",
                videoUrl = "https://soundcloud.com/lida/heart",
                title = "<3",
                artist = "Lida",
                durationMs = 165_000L,
                thumbnailUrl = null,
                sourceLabel = "SoundCloud"
            )
        )
        val picked = YouTubeMatchScorer.pickBestMatch(
            candidates = candidates,
            targetTitle = "<3",
            targetArtist = "Lida",
            targetDurationMs = null
        )
        assertNotNull(picked)
        assertEquals("good", picked?.id)
    }

    @Test
    fun parsesLrcSyncedLyricsAndPlainLyrics() {
        val lrc = """
            [00:12.50]First line
            [00:18.250]Second line
        """.trimIndent()
        val parsed = LrcParser.parse(lrc)
        assertNotNull(parsed)
        assertTrue(parsed!!.isSynced)
        assertEquals(2, parsed.lines.size)
        assertEquals(12_500L, parsed.lines[0].timeMs)
        assertEquals("First line", parsed.lines[0].text)
        assertEquals(18_250L, parsed.lines[1].timeMs)

        val plain = LrcParser.parse("Line one\nLine two")
        assertNotNull(plain)
        assertFalse(plain!!.isSynced)
        assertEquals(2, plain.lines.size)
    }

    @Test
    fun parsesDeezerAndItunesCoversAndLrclibJson() {
        val deezerJson = """
            {
              "data": [
                {
                  "title": "<3",
                  "artist": {"name": "Lida"},
                  "album": {"title": "Heart", "cover_xl": "https://dz.example/xl.jpg"}
                }
              ]
            }
        """.trimIndent()
        val dz = MetadataJsonParsers.parseDeezerCover(deezerJson, "<3", "Lida")
        assertNotNull(dz)
        assertEquals("https://dz.example/xl.jpg", dz?.coverUrl)
        assertEquals("Heart", dz?.album)

        val itunesJson = """
            {
              "results": [
                {
                  "trackName": "Jackpot",
                  "artistName": "TheFatRat",
                  "collectionName": "Jackpot EP",
                  "artworkUrl100": "https://it.example/100x100bb.jpg"
                }
              ]
            }
        """.trimIndent()
        val it = MetadataJsonParsers.parseItunesCover(itunesJson, "Jackpot", "TheFatRat")
        assertNotNull(it)
        assertEquals("https://it.example/600x600bb.jpg", it?.coverUrl)

        val lrclib = """{"syncedLyrics":"[00:01.00]Hello","plainLyrics":"Hello"}"""
        assertEquals("[00:01.00]Hello", MetadataJsonParsers.parseLrclibLyrics(lrclib))

        val deezerArtistJson = """
            {
              "data": [
                {
                  "name": "Lida",
                  "nb_fan": 13844,
                  "nb_album": 73,
                  "picture_big": "https://dz.example/lida.jpg"
                }
              ]
            }
        """.trimIndent()
        val artist = MetadataJsonParsers.parseDeezerArtist(deezerArtistJson, "Lida")
        assertNotNull(artist)
        assertEquals("Lida", artist?.name)
        assertEquals(13844, artist?.fanCount)
        assertEquals("https://dz.example/lida.jpg", artist?.avatarUrl)
    }
}
