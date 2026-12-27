package dev.koda.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistAndQuickImportParsersTest {

    @Test
    fun parseDeezerArtist_rejectsPlaceholderAndUnrelatedName() {
        val placeholderJson = """
            {"data":[{"id":123,"name":"Lida","picture_big":"https://e-cdns-images.dzcdn.net/images/artist//500x500-000000-80-0-0.jpg","nb_fan":1000,"nb_album":3}]}
        """.trimIndent()
        val parsed = MetadataJsonParsers.parseDeezerArtist(placeholderJson, "Lida")
        assertNotNull(parsed)
        assertEquals(123L, parsed?.deezerId)
        assertNull(parsed?.avatarUrl)

        val unrelatedJson = """
            {"data":[{"id":999,"name":"Completely Different","picture_big":"https://cdn-images.dzcdn.net/images/artist/abc/500x500.jpg","nb_fan":50000,"nb_album":10}]}
        """.trimIndent()
        assertNull(MetadataJsonParsers.parseDeezerArtist(unrelatedJson, "lightprey"))
    }

    @Test
    fun parseDeezerArtistAlbumsAndTracks_parsesDeduplicatedSortedReleases() {
        val albumsJson = """
            {"data":[
                {"id":10,"title":"Old LP","cover_big":"https://img/old.jpg","release_date":"2022-05-01","record_type":"album","nb_tracks":8},
                {"id":20,"title":"77","cover_big":"https://img/77.jpg","release_date":"2025-11-07","record_type":"album","nb_tracks":12},
                {"id":21,"title":"77","cover_big":"https://img/77dup.jpg","release_date":"2025-11-07","record_type":"album","nb_tracks":12}
            ]}
        """.trimIndent()
        val albums = MetadataJsonParsers.parseDeezerArtistAlbums(albumsJson)
        assertEquals(2, albums.size)
        assertEquals(20L, albums[0].id)
        assertEquals("77", albums[0].title)
        assertEquals(10L, albums[1].id)

        val tracksJson = """
            {"data":[
                {"title":"Track One","duration":185,"track_position":1,"artist":{"name":"Lida"}},
                {"title":"Track Two","duration":201,"track_position":2,"artist":{"name":"Lida"}}
            ]}
        """.trimIndent()
        val tracks = MetadataJsonParsers.parseDeezerAlbumTracks(tracksJson, "77", "Lida", "https://img/77.jpg")
        assertEquals(2, tracks.size)
        assertEquals(185_000L, tracks[0].durationMs)
        assertEquals(1, tracks[0].trackNumber)
        assertEquals("77", tracks[0].album)
    }

    @Test
    fun yandexParser_parsesUserPlaylistsAndLikedIds() {
        val listJson = """
            {"result":[
                {"kind":3,"title":"Мне нравится","trackCount":42,"owner":{"login":"user1"},"cover":{"uri":"avatars.yandex.net/get-music-user-playlist/1/%%"}},
                {"kind":1001,"title":"Gym","trackCount":18,"owner":{"login":"user1"}}
            ]}
        """.trimIndent()
        val playlists = YandexMusicParser.parseUserPlaylistsList(listJson, "fallback")
        assertEquals(2, playlists.size)
        assertTrue(playlists[0].isLikedCollection)
        assertEquals("1001", playlists[1].kind)
        assertFalse(playlists[1].isLikedCollection)
        assertEquals(18, playlists[1].trackCount)

        val likedJson = """
            {"result":{"library":{"tracks":[
                {"id":"111","albumId":"222"},
                {"id":"333"}
            ]}}}
        """.trimIndent()
        val ids = YandexMusicParser.parseLikedTrackIds(likedJson)
        assertEquals(listOf("111:222", "333"), ids)
    }

    @Test
    fun spotifyApiParserAndPkceHelper_workProperly() {
        val plJson = """
            {"items":[
                {"id":"pl_1","name":"Night Drive","tracks":{"total":24},"images":[{"url":"https://img/pl.jpg"}],"owner":{"display_name":"Alex"}}
            ]}
        """.trimIndent()
        val pls = SpotifyApiParser.parseUserPlaylists(plJson)
        assertEquals(1, pls.size)
        assertEquals("pl_1", pls[0].id)
        assertEquals("Night Drive", pls[0].title)
        assertEquals(24, pls[0].trackCount)

        val tracksJson = """
            {"items":[
                {"track":{"name":"Song A","duration_ms":210000,"artists":[{"name":"Art 1"},{"name":"Art 2"}],"album":{"name":"Alb X"}}}
            ],"next":"https://api.spotify.com/v1/me/tracks?offset=50"}
        """.trimIndent()
        val (tracks, next) = SpotifyApiParser.parseApiTracksPage(tracksJson)
        assertEquals(1, tracks.size)
        assertEquals("Art 1, Art 2", tracks[0].artist)
        assertEquals("Alb X", tracks[0].album)
        assertEquals(210_000L, tracks[0].durationMs)
        assertNotNull(next)

        val verifier = SpotifyPkceHelper.generateCodeVerifier()
        val challenge = SpotifyPkceHelper.codeChallenge(verifier)
        assertTrue(verifier.length >= 43)
        assertTrue(challenge.isNotBlank())
        assertTrue(SpotifyPkceHelper.buildAuthorizeUrl("my-client", challenge).contains("code_challenge_method=S256"))
    }

    @Test
    fun yandexDeviceCodeParsers_handleCodePendingAndToken() {
        val codeJson = """
            {"device_code":"dev_123","user_code":"AB12-CD34","verification_url":"https://ya.ru/device","interval":7,"expires_in":300}
        """.trimIndent()
        val parsed = YandexMusicParser.parseDeviceCodeResponse(codeJson)
        assertNotNull(parsed)
        assertEquals("dev_123", parsed?.deviceCode)
        assertEquals("AB12-CD34", parsed?.userCode)
        assertEquals(7, parsed?.intervalSec)

        val pending = YandexMusicParser.parseDeviceTokenResponse("""{"error":"authorization_pending"}""")
        assertNull(pending.first)
        assertEquals("authorization_pending", pending.second)

        val success = YandexMusicParser.parseDeviceTokenResponse("""{"access_token":"ym_tok_xyz"}""")
        assertEquals("ym_tok_xyz", success.first)
        assertNull(success.second)
    }

    @Test
    fun spotifyApiParser_supports2026ItemsEndpointAndRefreshToken() {
        val plJson = """
            {"items":[
                {"id":"pl_2026","name":"Favorites 2026","items":{"total":51},"images":[{"url":"https://img/p.jpg"}]}
            ]}
        """.trimIndent()
        val pls = SpotifyApiParser.parseUserPlaylists(plJson)
        assertEquals(1, pls.size)
        assertEquals(51, pls[0].trackCount)

        val itemsJson = """
            {"items":[
                {"item":{"name":"New Track","duration_ms":195000,"artists":[{"name":"Lida"}],"album":{"name":"77"}}}
            ],"next":null}
        """.trimIndent()
        val (tracks, next) = SpotifyApiParser.parseApiTracksPage(itemsJson)
        assertEquals(1, tracks.size)
        assertEquals("New Track", tracks[0].title)
        assertEquals("Lida", tracks[0].artist)
        assertNull(next)

        val pair = SpotifyApiParser.parseTokenPair("""{"access_token":"acc_1","refresh_token":"ref_1"}""")
        assertNotNull(pair)
        assertEquals("acc_1", pair?.accessToken)
        assertEquals("ref_1", pair?.refreshToken)
    }
}
