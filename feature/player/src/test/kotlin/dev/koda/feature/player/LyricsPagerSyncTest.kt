package dev.koda.feature.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPagerSyncTest {
    @Test
    fun neverJumpsQueueWhenLyricsAreVisible() {
        assertFalse(
            shouldJumpQueueFromPager(
                showLyrics = true,
                isScrolling = false,
                isProgrammaticScroll = false,
                hasUserDragged = true,
                settledPage = 0,
                currentIdx = 2,
                queueSize = 5
            )
        )
    }

    @Test
    fun neverJumpsQueueWithoutExplicitUserDrag() {
        assertFalse(
            shouldJumpQueueFromPager(
                showLyrics = false,
                isScrolling = false,
                isProgrammaticScroll = false,
                hasUserDragged = false,
                settledPage = 0,
                currentIdx = 1,
                queueSize = 5
            )
        )
    }

    @Test
    fun jumpsQueueOnlyAfterSettledUserDragToDifferentValidPage() {
        assertTrue(
            shouldJumpQueueFromPager(
                showLyrics = false,
                isScrolling = false,
                isProgrammaticScroll = false,
                hasUserDragged = true,
                settledPage = 3,
                currentIdx = 2,
                queueSize = 5
            )
        )
        assertFalse(
            shouldJumpQueueFromPager(
                showLyrics = false,
                isScrolling = true,
                isProgrammaticScroll = false,
                hasUserDragged = true,
                settledPage = 3,
                currentIdx = 2,
                queueSize = 5
            )
        )
        assertFalse(
            shouldJumpQueueFromPager(
                showLyrics = false,
                isScrolling = false,
                isProgrammaticScroll = true,
                hasUserDragged = true,
                settledPage = 3,
                currentIdx = 2,
                queueSize = 5
            )
        )
        assertFalse(
            shouldJumpQueueFromPager(
                showLyrics = false,
                isScrolling = false,
                isProgrammaticScroll = false,
                hasUserDragged = true,
                settledPage = 5,
                currentIdx = 2,
                queueSize = 5
            )
        )
    }

    @Test
    fun snapsSmoothLyricsPositionOnStaleEndDriftOrLargeMismatch() {
        assertTrue(
            shouldSnapSmoothLyricsPosition(
                playerPosMs = 250L,
                predictedMs = 250.0,
                smoothPosMs = 210_000L
            )
        )
        assertFalse(
            shouldSnapSmoothLyricsPosition(
                playerPosMs = 10_000L,
                predictedMs = 10_180.0,
                smoothPosMs = 10_180L
            )
        )
    }
}
