package dev.koda.data.library

import dev.koda.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KodaBackupManagerTest {
    private fun dedupKey(title: String, artist: String): String {
        val normTitle = title.lowercase().replace('ё', 'е').replace(Regex("""[^\p{L}\p{N}]"""), "")
        val normArtist = artist.lowercase().replace('ё', 'е').replace(Regex("""[^\p{L}\p{N}]"""), "")
        return "$normArtist|$normTitle"
    }

    @Test
    fun backupPayloadRoundTripPreservesFields() {
        val payload = KodaBackupPayload(
            exportedAtMs = 1700000000000L,
            settings = BackupSettings(
                themeMode = "DARK",
                dynamicColor = false,
                artworkTint = true,
                saveArtworkLocally = false
            ),
            eqConfig = BackupEqConfig(enabled = true, presetId = 2, bandLevelsMb = listOf(100, -50, 200), bassBoostStrength = 350),
            tracksMetadata = listOf(
                BackupTrackMetadata(
                    uri = "content://media/external/audio/media/42",
                    filePath = "Daft Punk - One More Time.m4a",
                    title = "One More Time",
                    artist = "Daft Punk",
                    isFavorite = true,
                    lyrics = "[00:01.00]One more time"
                )
            ),
            playlists = listOf(
                BackupPlaylist(
                    name = "Favorites Mix",
                    sourceService = "SPOTIFY",
                    createdAtMs = 1699999999000L,
                    entries = listOf(
                        BackupPlaylistEntry(
                            position = 0,
                            trackUri = "content://media/external/audio/media/42",
                            filePath = "Daft Punk - One More Time.m4a",
                            title = "One More Time",
                            artist = "Daft Punk",
                            durationMs = 320_000L
                        )
                    )
                )
            )
        )

        val encoded = KodaBackupCodec.encode(payload)
        val decoded = KodaBackupCodec.decode(encoded).getOrThrow()
        assertEquals(payload, decoded)
    }

    @Test
    fun matchTrackFallsBackFromUriToFileNameToDedupKey() {
        val tracks = listOf(
            Track(
                id = 10L,
                uri = "content://media/external/audio/media/999",
                title = "Midnight City",
                artist = "M83",
                album = "Hurry Up",
                albumId = 1L,
                artworkUri = null,
                durationMs = 243_000L,
                filePath = "M83 - Midnight City.m4a"
            )
        )

        val byUri = KodaBackupCodec.matchTrack(
            uri = "content://media/external/audio/media/999",
            filePath = null,
            title = "Wrong",
            artist = "Wrong",
            localTracks = tracks,
            dedupKeyOf = ::dedupKey
        )
        assertEquals(10L, byUri?.id)

        val byFile = KodaBackupCodec.matchTrack(
            uri = "content://old/123",
            filePath = "m83 - midnight city.m4a",
            title = "Wrong",
            artist = "Wrong",
            localTracks = tracks,
            dedupKeyOf = ::dedupKey
        )
        assertEquals(10L, byFile?.id)

        val byKey = KodaBackupCodec.matchTrack(
            uri = "content://old/456",
            filePath = "renamed.m4a",
            title = "Midnight City!",
            artist = "M83",
            localTracks = tracks,
            dedupKeyOf = ::dedupKey
        )
        assertNotNull(byKey)
        assertEquals(10L, byKey?.id)

        val missing = KodaBackupCodec.matchTrack(
            uri = "content://old/789",
            filePath = "other.m4a",
            title = "Unknown Song",
            artist = "Nobody",
            localTracks = tracks,
            dedupKeyOf = ::dedupKey
        )
        assertNull(missing)
    }

    @Test
    fun decodeRejectsFutureSchemaVersion() {
        val raw = """{"schemaVersion":99,"exportedAtMs":1}"""
        val res = KodaBackupCodec.decode(raw)
        assertTrue(res.isFailure)
    }
}
