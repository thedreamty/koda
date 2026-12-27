package dev.koda.feature.player

import dev.koda.data.importer.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTimingHelperTest {
    private val sample = listOf(
        LyricLine(10_000L, "First line"),
        LyricLine(24_000L, "After break"),
        LyricLine(27_000L, "Quick next line")
    )

    @Test
    fun introWait_showsInstrumentalThenCountdown() {
        val wait = LyricsTimingHelper.computeWaitState(sample, positionMs = 2_000L, activeLineIdx = -1)
        assertTrue(wait is LyricsWaitState.Instrumental)

        val cd3 = LyricsTimingHelper.computeWaitState(sample, positionMs = 7_500L, activeLineIdx = -1)
        assertEquals(LyricsWaitState.Countdown(3), cd3)

        val cd1 = LyricsTimingHelper.computeWaitState(sample, positionMs = 9_400L, activeLineIdx = -1)
        assertEquals(LyricsWaitState.Countdown(1), cd1)
    }

    @Test
    fun midTrackBreak_showsInstrumentalAndCountdownBeforeResume() {
        // Right after line 0 starts -> None
        assertEquals(
            LyricsWaitState.None,
            LyricsTimingHelper.computeWaitState(sample, positionMs = 11_000L, activeLineIdx = 0)
        )
        // Middle of 14s gap -> Instrumental
        assertTrue(
            LyricsTimingHelper.computeWaitState(sample, positionMs = 16_000L, activeLineIdx = 0) is LyricsWaitState.Instrumental
        )
        // Final 2s of gap -> Countdown(2)
        assertEquals(
            LyricsWaitState.Countdown(2),
            LyricsTimingHelper.computeWaitState(sample, positionMs = 22_500L, activeLineIdx = 0)
        )
        // Short 3s gap -> None
        assertEquals(
            LyricsWaitState.None,
            LyricsTimingHelper.computeWaitState(sample, positionMs = 25_000L, activeLineIdx = 1)
        )
    }
}
