package dev.koda.core.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class VisualizerPcmAnalyzerTest {
    @Test
    fun silenceYieldsZeroEnergyAndZeroPulse() {
        val lp = VisualizerPcmAnalyzer.LowPassState()
        val (bass, punch) = VisualizerPcmAnalyzer.analyzeSlice16(ShortArray(1024), 0, 512, 2, 44_100, lp)
        assertEquals(0f, bass, 0.0001f)
        assertEquals(0f, punch, 0.0001f)

        val tracker = VisualizerPcmAnalyzer.BeatTrackerState()
        val frame = VisualizerPcmAnalyzer.stepBeatTracker(tracker, 0L, bass, punch)
        assertEquals(0f, frame.pulse, 0.0001f)
        assertEquals(0f, frame.beatKick, 0.0001f)
    }

    @Test
    fun kickPulsePatternLocksNear120BpmAndSpikesOnBeats() {
        val tracker = VisualizerPcmAnalyzer.BeatTrackerState()
        var lastBeatFrame = VisualizerFrame()
        var t = 0L
        while (t <= 4_000L) {
            val isKick = (t % 500L) == 0L // 120 BPM
            val bass = if (isKick) 0.72f else 0.08f
            val punch = if (isKick) 0.40f else 0.05f
            val frame = VisualizerPcmAnalyzer.stepBeatTracker(tracker, t, bass, punch)
            if (isKick && t >= 1_500L) {
                lastBeatFrame = frame
            }
            t += 20L
        }
        assertTrue("Expected beat kick spike, got ${lastBeatFrame.beatKick}", lastBeatFrame.beatKick >= 0.45f)
        assertTrue("Expected pulse spike, got ${lastBeatFrame.pulse}", lastBeatFrame.pulse > 0.55f)
        assertTrue("Expected BPM near 120, got ${tracker.estimatedBpm}", tracker.estimatedBpm in 105f..135f)
    }

    @Test
    fun tempoMatchedDecayIsFasterAtHighBpm() {
        val slow = VisualizerPcmAnalyzer.BeatTrackerState().apply {
            estimatedBpm = 80f
            pulse = 1f
            beatKick = 1f
            lastSliceTimeMs = 0L
        }
        val fast = VisualizerPcmAnalyzer.BeatTrackerState().apply {
            estimatedBpm = 170f
            pulse = 1f
            beatKick = 1f
            lastSliceTimeMs = 0L
        }
        val slowFrame = VisualizerPcmAnalyzer.stepBeatTracker(slow, 120L, 0f, 0f)
        val fastFrame = VisualizerPcmAnalyzer.stepBeatTracker(fast, 120L, 0f, 0f)
        assertTrue(
            "Expected faster decay at 170 BPM (${fastFrame.pulse}) than 80 BPM (${slowFrame.pulse})",
            fastFrame.pulse < slowFrame.pulse
        )
    }

    @Test
    fun twoPoleLowPassPassesSubBassOverSilence() {
        val lp = VisualizerPcmAnalyzer.LowPassState()
        val samples = ShortArray(2048)
        for (i in 0 until 1024) {
            val v = (sin(2.0 * PI * 75.0 * i / 44_100.0) * 26_000.0).toInt().toShort()
            samples[i * 2] = v
            samples[i * 2 + 1] = v
        }
        val (bass, _) = VisualizerPcmAnalyzer.analyzeSlice16(samples, 0, 1024, 2, 44_100, lp)
        assertTrue("Expected measurable sub-bass RMS, got $bass", bass > 0.15f)
    }

    @Test
    fun compressedFast160BpmBeatsTriggerResponsiveSpikes() {
        val tracker = VisualizerPcmAnalyzer.BeatTrackerState()
        var peaks = 0
        var t = 0L
        while (t <= 3_500L) {
            val isBeat = (t % 380L) == 0L // ~158 BPM
            val bass = if (isBeat) 0.56f else 0.30f
            val punch = if (isBeat) 0.42f else 0.18f
            val frame = VisualizerPcmAnalyzer.stepBeatTracker(tracker, t, bass, punch)
            if (t >= 800L && isBeat && frame.beatKick >= 0.55f && frame.pulse >= 0.55f) {
                peaks++
            }
            t += 20L
        }
        assertTrue("Expected responsive beat spikes at ~158 BPM, got $peaks", peaks >= 4)
    }
}
