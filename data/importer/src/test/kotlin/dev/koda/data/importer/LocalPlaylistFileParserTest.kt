package dev.koda.data.importer

import dev.koda.core.model.PlaylistEntry
import dev.koda.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPlaylistFileParserTest {
    @Test
    fun parsesM3u8AndRoundTripsExport() {
        val entries = listOf(
            PlaylistEntry(
                id = 1L,
                playlistId = 10L,
                position = 0,
                track = Track(
                    id = 5L,
                    uri = "content://media/audio/5",
                    title = "Resonance",
                    artist = "HOME",
                    album = "Odyssey",
                    albumId = 2L,
                    artworkUri = null,
                    durationMs = 212_000L
                )
            ),
            PlaylistEntry(
                id = 2L,
                playlistId = 10L,
                position = 1,
                track = null,
                externalTitle = "Veridis Quo",
                externalArtist = "Daft Punk",
                externalDurationMs = 345_000L
            )
        )

        val exported = M3uExporter.export("Synth", entries)
        val parsed = LocalPlaylistFileParser.parse("synth.m3u8", exported)
        assertTrue(parsed.isSuccess)
        val draft = parsed.getOrThrow()
        assertEquals("Synth", draft.name)
        assertEquals(2, draft.tracks.size)
        assertEquals("HOME", draft.tracks[0].artist)
        assertEquals("Resonance", draft.tracks[0].title)
        assertEquals(212_000L, draft.tracks[0].durationMs)
        assertEquals("Daft Punk", draft.tracks[1].artist)
        assertEquals("Veridis Quo", draft.tracks[1].title)
    }

    @Test
    fun parsesJsonPlaylist() {
        val json = """
            {
              "name": "Saved",
              "tracks": [
                {"title": "Track One", "artist": "Artist A", "durationMs": 180000},
                {"title": "Track Two", "artists": ["Artist B", "Artist C"], "duration": 200}
              ]
            }
        """.trimIndent()

        val parsed = LocalPlaylistFileParser.parse("saved.json", json)
        assertTrue(parsed.isSuccess)
        val draft = parsed.getOrThrow()
        assertEquals("Saved", draft.name)
        assertEquals(2, draft.tracks.size)
        assertEquals("Artist B, Artist C", draft.tracks[1].artist)
        assertEquals(200_000L, draft.tracks[1].durationMs)
    }

    @Test
    fun parsesTxtFileAsTrackList() {
        val txt = """
            VACÍO - Уу-хуу
            kouru, yumixx - на небесах
            LXMINAL, Enmity - Cool For The Summer - Hardstyle
        """.trimIndent()

        val parsed = LocalPlaylistFileParser.parse("tracks.txt", txt)
        assertTrue(parsed.isSuccess)
        val draft = parsed.getOrThrow()
        assertEquals("tracks", draft.name)
        assertEquals(3, draft.tracks.size)
        assertEquals("VACÍO", draft.tracks[0].artist)
        assertEquals("Уу-хуу", draft.tracks[0].title)
        assertEquals("kouru, yumixx", draft.tracks[1].artist)
        assertEquals("на небесах", draft.tracks[1].title)
        assertEquals("LXMINAL, Enmity", draft.tracks[2].artist)
        assertEquals("Cool For The Summer - Hardstyle", draft.tracks[2].title)
    }

    @Test
    fun parsesCsvWithEmptyArtistAndPlaylistNameColumn() {
        val csv = """
            "Track name","Artist name","Album","Playlist name"
            "violetssky, kvyvx - milacor3","","","My Playlist"
            "VACÍO - Уу-хуу","","","My Playlist"
            "ev3ro - LPM","","","My Playlist"
        """.trimIndent()

        val parsed = LocalPlaylistFileParser.parse("My FromFile Playlist Missing (1).csv", csv)
        assertTrue(parsed.isSuccess)
        val draft = parsed.getOrThrow()
        assertEquals("My Playlist", draft.name)
        assertEquals(3, draft.tracks.size)
        assertEquals("violetssky, kvyvx", draft.tracks[0].artist)
        assertEquals("milacor3", draft.tracks[0].title)
        assertEquals("VACÍO", draft.tracks[1].artist)
        assertEquals("Уу-хуу", draft.tracks[1].title)
        assertEquals("ev3ro", draft.tracks[2].artist)
        assertEquals("LPM", draft.tracks[2].title)
    }

    @Test
    fun parsesSemicolonCsv() {
        val csv = """
            Название;Исполнитель;Альбом;Плейлист
            Группа крови;Кино;Группа крови;Русский рок
            Nightcall;Kavinsky;OutRun;Русский рок
        """.trimIndent()

        val parsed = LocalPlaylistFileParser.parse("rock.csv", csv)
        assertTrue(parsed.isSuccess)
        val draft = parsed.getOrThrow()
        assertEquals("Русский рок", draft.name)
        assertEquals(2, draft.tracks.size)
        assertEquals("Кино", draft.tracks[0].artist)
        assertEquals("Группа крови", draft.tracks[0].title)
        assertEquals("Kavinsky", draft.tracks[1].artist)
    }
}
