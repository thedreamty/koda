package dev.koda.data.library

import dev.koda.core.database.TrackEntity
import dev.koda.core.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackRescanMergeTest {
    private fun sampleTrack(
        uri: String = "content://media/external/audio/media/42",
        title: String = "Original Title",
        artist: String = "Original Artist",
        album: String = "Original Album",
        artworkUri: String? = "file:///data/user/0/dev.koda.player/files/covers/custom.jpg",
        dateAddedSec: Long = 100L
    ) = TrackEntity(
        id = 1L,
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        albumId = 7L,
        artworkUri = artworkUri,
        durationMs = 180_000L,
        trackNumber = 1,
        year = 2025,
        folderName = "Koda",
        filePath = "song.mp3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        sampleRateHz = 44100,
        dateAddedSec = dateAddedSec,
        source = TrackSource.MEDIA_STORE.name
    )

    @Test
    fun preservesValidExistingArtworkAndMetadataOverRescan() {
        val existing = sampleTrack(
            title = "Edited Title",
            artist = "Edited Artist",
            album = "Edited Album",
            artworkUri = "file:///data/covers/downloaded.jpg",
            dateAddedSec = 100L
        )
        val scanned = sampleTrack(
            title = "Raw Filename Title",
            artist = "Raw Artist",
            album = "Raw Album",
            artworkUri = "file:///cache/covers/ms_thumb.jpg",
            dateAddedSec = 999L
        )

        val merged = mergeScannedTrackWithExisting(
            scanned = scanned,
            existing = existing,
            isValidArt = { it == "file:///data/covers/downloaded.jpg" }
        )

        assertEquals("file:///data/covers/downloaded.jpg", merged.artworkUri)
        assertEquals("Edited Title", merged.title)
        assertEquals("Edited Artist", merged.artist)
        assertEquals("Edited Album", merged.album)
        assertEquals(100L, merged.dateAddedSec)
    }

    @Test
    fun keepsExistingValidArtworkWhenScannedArtworkIsNull() {
        val existing = sampleTrack(artworkUri = "https://example.com/cover.jpg")
        val scanned = sampleTrack(artworkUri = null)

        val merged = mergeScannedTrackWithExisting(
            scanned = scanned,
            existing = existing,
            isValidArt = { !it.isNullOrBlank() }
        )

        assertEquals("https://example.com/cover.jpg", merged.artworkUri)
    }

    @Test
    fun replacesBrokenExistingArtworkWithScannedArtwork() {
        val existing = sampleTrack(artworkUri = "file:///data/covers/deleted.jpg")
        val scanned = sampleTrack(artworkUri = "file:///cache/covers/fresh_thumb.jpg")

        val merged = mergeScannedTrackWithExisting(
            scanned = scanned,
            existing = existing,
            isValidArt = { it != "file:///data/covers/deleted.jpg" }
        )

        assertEquals("file:///cache/covers/fresh_thumb.jpg", merged.artworkUri)
    }
}
