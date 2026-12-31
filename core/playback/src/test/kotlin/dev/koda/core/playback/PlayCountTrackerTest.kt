package dev.koda.core.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayCountTrackerTest {
    @Test
    fun quickSkipDoesNotCount() {
        val tracker = PlayCountTracker()
        assertNull(tracker.onPlaybackUpdate("track://1", true, 0L, 180_000L, 0L))
        assertNull(tracker.onPlaybackUpdate("track://1", true, 1_000L, 180_000L, 1_000L))
        assertNull(tracker.onPlaybackUpdate("track://1", true, 5_000L, 180_000L, 5_000L))
        assertNull(tracker.onPlaybackUpdate("track://1", true, 25_000L, 180_000L, 25_000L))
        assertNull(tracker.onPlaybackUpdate("track://2", true, 0L, 180_000L, 26_000L))
    }

    @Test
    fun staleHighPositionOnTransitionDoesNotCount() {
        val tracker = PlayCountTracker()
        assertNull(tracker.onPlaybackUpdate("track://1", true, 189_000L, 190_000L, 1_000L))
        assertNull(tracker.onPlaybackUpdate("track://2", true, 190_000L, 180_000L, 1_250L))
        assertNull(tracker.onPlaybackUpdate("track://2", true, 500L, 180_000L, 1_500L))
    }

    @Test
    fun seekAheadStillRequiresRealListeningTime() {
        val tracker = PlayCountTracker()
        assertNull(tracker.onPlaybackUpdate("track://1", true, 0L, 180_000L, 0L))
        assertNull(tracker.onPlaybackUpdate("track://1", true, 45_000L, 180_000L, 1_000L))
        assertNull(tracker.onPlaybackUpdate("track://1", true, 47_000L, 180_000L, 3_000L))
    }

    @Test
    fun continuousThirtySecondsCountsExactlyOnce() {
        val tracker = PlayCountTracker()
        var counted = 0
        var lastResult: String? = null
        for (sec in 0..40) {
            val res = tracker.onPlaybackUpdate("track://1", true, sec * 1_000L, 180_000L, sec * 1_000L)
            if (res != null) {
                counted++
                lastResult = res
            }
        }
        assertEquals(1, counted)
        assertEquals("track://1", lastResult)
    }

    @Test
    fun pauseFreezesAccumulationUntilResumed() {
        val tracker = PlayCountTracker()
        for (sec in 0..15) {
            assertNull(tracker.onPlaybackUpdate("track://1", true, sec * 1_000L, 180_000L, sec * 1_000L))
        }
        // Paused for 30 seconds.
        assertNull(tracker.onPlaybackUpdate("track://1", false, 15_000L, 180_000L, 20_000L))
        assertNull(tracker.onPlaybackUpdate("track://1", false, 15_000L, 180_000L, 45_000L))
        // Resumed: needs ~15 more seconds of real listening.
        var countedAt: Int? = null
        for (i in 0..20) {
            val t = 45_000L + i * 1_000L
            val res = tracker.onPlaybackUpdate("track://1", true, 15_000L + i * 1_000L, 180_000L, t)
            if (res != null) {
                countedAt = i
                break
            }
        }
        assertEquals(15, countedAt)
    }

    @Test
    fun shortTrackCountsAfterHalfDuration() {
        val tracker = PlayCountTracker()
        var countedAtSec: Int? = null
        for (sec in 0..30) {
            val res = tracker.onPlaybackUpdate("track://short", true, sec * 1_000L, 40_000L, sec * 1_000L)
            if (res != null) {
                countedAtSec = sec
                break
            }
        }
        assertEquals(20, countedAtSec)
    }

    @Test
    fun repeatOneLoopAfterMidpointCountsAgain() {
        val tracker = PlayCountTracker()
        var count = 0
        for (sec in 0..32) {
            if (tracker.onPlaybackUpdate("track://loop", true, sec * 1_000L, 60_000L, sec * 1_000L) != null) {
                count++
            }
        }
        assertEquals(1, count)
        // Loop back to beginning after passing midpoint (30s).
        assertNull(tracker.onPlaybackUpdate("track://loop", true, 500L, 60_000L, 33_000L))
        for (i in 1..32) {
            val t = 33_000L + i * 1_000L
            if (tracker.onPlaybackUpdate("track://loop", true, i * 1_000L, 60_000L, t) != null) {
                count++
            }
        }
        assertEquals(2, count)
    }
}
