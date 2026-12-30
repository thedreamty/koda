package dev.koda.core.playback

import androidx.media3.common.Player
import dev.koda.core.model.RepeatMode
import dev.koda.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaybackModePrefsTest {
    @Test
    fun parsesRepeatModeWithSafeFallback() {
        assertEquals(RepeatMode.OFF, PlaybackModePrefs.parseRepeatMode(null))
        assertEquals(RepeatMode.OFF, PlaybackModePrefs.parseRepeatMode("INVALID"))
        assertEquals(RepeatMode.ALL, PlaybackModePrefs.parseRepeatMode("ALL"))
        assertEquals(RepeatMode.ONE, PlaybackModePrefs.parseRepeatMode("ONE"))
        assertEquals(RepeatMode.OFF, PlaybackModePrefs.parseRepeatMode("OFF"))
    }

    @Test
    fun mapsRepeatModeBidirectionallyWithMedia3Player() {
        for (mode in RepeatMode.entries) {
            val playerMode = PlaybackModePrefs.toPlayerRepeatMode(mode)
            assertEquals(mode, PlaybackModePrefs.fromPlayerRepeatMode(playerMode))
        }
        assertEquals(Player.REPEAT_MODE_OFF, PlaybackModePrefs.toPlayerRepeatMode(RepeatMode.OFF))
        assertEquals(Player.REPEAT_MODE_ALL, PlaybackModePrefs.toPlayerRepeatMode(RepeatMode.ALL))
        assertEquals(Player.REPEAT_MODE_ONE, PlaybackModePrefs.toPlayerRepeatMode(RepeatMode.ONE))
    }

    @Test
    fun shuffleAroundCurrentKeepsTappedTrackFirstForRememberedShuffle() {
        val tracks = (1..8).map { i ->
            Track(
                id = i.toLong(),
                uri = "file:///t$i.mp3",
                title = "Track $i",
                artist = "Artist",
                album = "Album",
                albumId = 1L,
                artworkUri = null,
                durationMs = 180_000L
            )
        }
        val shuffled = QueueShuffleHelper.shuffleAroundCurrent(tracks, currentIndex = 4, random = Random(42))
        assertEquals(tracks[4].uri, shuffled.first().uri)
        assertEquals(tracks.size, shuffled.size)
        assertTrue(shuffled.map { it.uri }.toSet() == tracks.map { it.uri }.toSet())
    }
}
