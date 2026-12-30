package dev.koda.core.playback

import dev.koda.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class QueueShuffleHelperTest {
    private fun track(id: Long, uri: String = "content://track/$id") = Track(
        id = id,
        uri = uri,
        title = "Track $id",
        artist = "Artist $id",
        album = "Album",
        albumId = 1L,
        artworkUri = null,
        durationMs = 180_000L
    )

    @Test
    fun shuffleAroundCurrentPlacesCurrentFirstAndPreservesAllTracks() {
        val queue = (1L..10L).map { track(it) }
        val shuffled = QueueShuffleHelper.shuffleAroundCurrent(queue, currentIndex = 4, random = Random(42))

        assertEquals(queue.size, shuffled.size)
        assertEquals(queue[4].uri, shuffled.first().uri)
        assertEquals(queue.map { it.uri }.toSet(), shuffled.map { it.uri }.toSet())
        assertNotEquals(queue.drop(1).map { it.uri }, shuffled.drop(1).map { it.uri })
    }

    @Test
    fun shufflePreservesDuplicateUris() {
        val queue = listOf(track(1, "u/a"), track(2, "u/b"), track(3, "u/a"), track(4, "u/c"))
        val shuffled = QueueShuffleHelper.shuffleAroundCurrent(queue, currentIndex = 1, random = Random(7))

        assertEquals("u/b", shuffled.first().uri)
        assertEquals(2, shuffled.count { it.uri == "u/a" })
    }

    @Test
    fun unshuffleRestoresOriginalOrderAndKeepsNewTracksAndDropsRemoved() {
        val original = (1L..5L).map { track(it) }
        // Track 2 was removed, Track 6 was added while shuffled, Track 4 is active.
        val currentQueue = listOf(track(4), track(5), track(1), track(6), track(3))

        val (restored, curIdx) = QueueShuffleHelper.unshuffleAroundCurrent(
            originalQueue = original,
            currentQueue = currentQueue,
            currentTrackUri = track(4).uri
        )

        assertEquals(
            listOf("content://track/1", "content://track/3", "content://track/4", "content://track/5", "content://track/6"),
            restored.map { it.uri }
        )
        assertEquals(2, curIdx)
    }

    @Test
    fun shuffleUpcomingKeepsPlayedAndCurrentInPlace() {
        val queue = (1L..12L).map { track(it) }
        val shuffled = QueueShuffleHelper.shuffleUpcoming(queue, currentIndex = 4, random = Random(99))

        assertEquals(queue.size, shuffled.size)
        assertEquals(queue.take(5).map { it.uri }, shuffled.take(5).map { it.uri })
        assertEquals(queue.drop(5).map { it.uri }.toSet(), shuffled.drop(5).map { it.uri }.toSet())
        assertNotEquals(queue.drop(5).map { it.uri }, shuffled.drop(5).map { it.uri })
    }

    @Test
    fun shuffleUpcomingAtLastTrackLeavesQueueUnchanged() {
        val queue = (1L..4L).map { track(it) }
        val shuffled = QueueShuffleHelper.shuffleUpcoming(queue, currentIndex = 3, random = Random(7))
        assertEquals(queue.map { it.uri }, shuffled.map { it.uri })
    }
}
