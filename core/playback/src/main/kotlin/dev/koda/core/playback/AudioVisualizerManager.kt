package dev.koda.core.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

data class VisualizerFrame(
    val pulse: Float = 0f,
    val bpm: Float = 118f,
    val beatKick: Float = 0f
)

data class TimedAudioSlice(
    val mediaTimeMs: Long,
    val bassEnergy: Float,
    val punchEnergy: Float
)

object VisualizerPcmAnalyzer {
    private const val HISTORY_SIZE = 50 // ~1.0 s of 20 ms slices
    private const val MIN_BEAT_INTERVAL_MS = 180L
    private const val MAX_BPM_INTERVAL_MS = 1150L
    private const val MIN_BPM_INTERVAL_MS = 260L

    class LowPassState {
        var lp1: Float = 0f
        var lp2: Float = 0f

        fun reset() {
            lp1 = 0f
            lp2 = 0f
        }
    }

    class BeatTrackerState {
        private val history = FloatArray(HISTORY_SIZE)
        private var historyPos: Int = 0
        private var historyCount: Int = 0

        var prevEnergy: Float = 0f
        var lastSliceTimeMs: Long = -1L
        var lastBeatTimeMs: Long = -10_000L
        var runningPeak: Float = 0.18f
        var estimatedBpm: Float = 118f
        var pulse: Float = 0f
        var beatKick: Float = 0f

        fun pushHistory(energy: Float) {
            history[historyPos] = energy
            historyPos = (historyPos + 1) % HISTORY_SIZE
            if (historyCount < HISTORY_SIZE) historyCount++
        }

        fun historyMean(): Float {
            if (historyCount == 0) return 0f
            var sum = 0f
            for (i in 0 until historyCount) sum += history[i]
            return sum / historyCount
        }

        fun historyStd(mean: Float): Float {
            if (historyCount < 4) return 0f
            var sumSq = 0f
            for (i in 0 until historyCount) {
                val d = history[i] - mean
                sumSq += d * d
            }
            return sqrt(sumSq / historyCount)
        }

        fun reset() {
            history.fill(0f)
            historyPos = 0
            historyCount = 0
            prevEnergy = 0f
            lastSliceTimeMs = -1L
            lastBeatTimeMs = -10_000L
            runningPeak = 0.18f
            estimatedBpm = 118f
            pulse = 0f
            beatKick = 0f
        }
    }

    fun analyzeSlice16(
        samples: ShortArray,
        startSample: Int,
        frameCount: Int,
        channels: Int,
        sampleRate: Int,
        lpState: LowPassState
    ): Pair<Float, Float> {
        if (frameCount <= 0 || samples.isEmpty()) return 0f to 0f
        val safeChannels = channels.coerceAtLeast(1)
        val sr = sampleRate.coerceAtLeast(8_000).toFloat()
        // 2-pole cascaded RC low-pass targeting ~165 Hz kick/sub-bass/punch band.
        val alpha = (1f - exp((-2.0 * PI * 165.0 / sr).toDouble()).toFloat()).coerceIn(0.005f, 0.30f)

        var bassSumSq = 0.0
        var punchSumSq = 0.0
        var lp1 = lpState.lp1
        var lp2 = lpState.lp2

        var idx = startSample
        val maxIdx = samples.size
        var actualFrames = 0
        for (f in 0 until frameCount) {
            if (idx + safeChannels > maxIdx) break
            var mono = 0f
            for (ch in 0 until safeChannels) {
                mono += samples[idx + ch] / 32768f
            }
            mono /= safeChannels
            idx += safeChannels

            lp1 += alpha * (mono - lp1)
            lp2 += alpha * (lp1 - lp2)
            val punch = mono - lp2
            bassSumSq += (lp2 * lp2).toDouble()
            punchSumSq += (punch * punch).toDouble()
            actualFrames++
        }
        lpState.lp1 = lp1
        lpState.lp2 = lp2

        if (actualFrames == 0) return 0f to 0f
        val bassRms = sqrt(bassSumSq / actualFrames).toFloat().coerceIn(0f, 1f)
        val punchRms = sqrt(punchSumSq / actualFrames).toFloat().coerceIn(0f, 1f)
        return bassRms to punchRms
    }

    fun stepBeatTracker(
        state: BeatTrackerState,
        mediaTimeMs: Long,
        bassEnergy: Float,
        punchEnergy: Float
    ): VisualizerFrame {
        val energy = (bassEnergy * 0.72f + punchEnergy * 0.28f).coerceIn(0f, 1f)
        val dtMs = if (state.lastSliceTimeMs >= 0L) {
            (mediaTimeMs - state.lastSliceTimeMs).coerceIn(1L, 250L)
        } else {
            20L
        }
        state.lastSliceTimeMs = mediaTimeMs

        val mean = state.historyMean()
        val std = state.historyStd(mean)
        state.runningPeak = max(energy, state.runningPeak * 0.986f).coerceAtLeast(0.09f)

        val flux = (energy - state.prevEnergy).coerceAtLeast(0f)
        val threshold = max(0.042f, mean + 0.80f * std)
        val sinceLastBeat = mediaTimeMs - state.lastBeatTimeMs
        val isOnset = sinceLastBeat >= MIN_BEAT_INTERVAL_MS && (
            (energy > threshold && energy > state.prevEnergy) ||
                (flux > max(0.055f, std * 1.15f) && energy > mean * 1.08f)
            )

        state.pushHistory(energy)
        state.prevEnergy = energy

        // Tempo-matched exponential decay.
        val beatPeriodMs = 60_000f / state.estimatedBpm.coerceIn(60f, 195f)
        val halfLifeMs = (beatPeriodMs * 0.34f).coerceIn(95f, 290f)
        val decayFactor = exp(-0.693147f * dtMs.toFloat() / halfLifeMs)
        var nextPulse = state.pulse * decayFactor
        var nextKick = state.beatKick * decayFactor

        if (isOnset) {
            if (sinceLastBeat in MIN_BPM_INTERVAL_MS..MAX_BPM_INTERVAL_MS) {
                val instantBpm = (60_000f / sinceLastBeat.toFloat()).coerceIn(60f, 195f)
                // Guard against half/double jumps when already locked unless close.
                val ratio = instantBpm / state.estimatedBpm
                val blendedTarget = when {
                    ratio > 1.75f -> instantBpm / 2f
                    ratio < 0.57f -> instantBpm * 2f
                    else -> instantBpm
                }.coerceIn(60f, 195f)
                state.estimatedBpm = state.estimatedBpm + (blendedTarget - state.estimatedBpm) * 0.25f
            }
            state.lastBeatTimeMs = mediaTimeMs
            val onsetStrength = ((energy - mean * 0.85f) / max(state.runningPeak - mean * 0.85f, 0.07f)).coerceIn(0.55f, 1f)
            nextKick = max(nextKick, onsetStrength)
            nextPulse = max(nextPulse, state.pulse + (onsetStrength - state.pulse) * 0.92f)
        } else {
            // Keep subtle breathing tied to live loudness and snare/vocal transients.
            val normFloor = (energy / state.runningPeak).coerceIn(0f, 1f) * 0.42f
            val fluxBoost = (flux / state.runningPeak).coerceIn(0f, 0.35f) * 0.45f
            nextPulse = max(nextPulse, normFloor + fluxBoost)
        }

        state.pulse = nextPulse.coerceIn(0f, 1f)
        state.beatKick = nextKick.coerceIn(0f, 1f)
        return VisualizerFrame(
            pulse = state.pulse,
            bpm = state.estimatedBpm,
            beatKick = state.beatKick
        )
    }
}

@OptIn(UnstableApi::class)
@Singleton
class AudioVisualizerManager @Inject constructor() {
    @Volatile
    private var isCapturing: Boolean = false

    @Volatile
    private var clockAnchorPosMs: Long = 0L

    @Volatile
    private var clockAnchorWallMs: Long = 0L

    @Volatile
    private var clockPlaying: Boolean = false

    @Volatile
    private var clockSpeed: Float = 1.0f

    @Volatile
    private var streamCursorMs: Long = 0L

    private val sliceLock = Any()
    private val slices = ArrayDeque<TimedAudioSlice>(MAX_BUFFERED_SLICES)
    private val lpState = VisualizerPcmAnalyzer.LowPassState()
    private val trackerState = VisualizerPcmAnalyzer.BeatTrackerState()
    private var scratchSamples = ShortArray(4096)

    private val _beatLevel = MutableStateFlow(0f)
    val beatLevel: StateFlow<Float> = _beatLevel.asStateFlow()

    val audioProcessor: AudioProcessor = object : BaseAudioProcessor() {
        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
                inputAudioFormat
            } else {
                AudioProcessor.AudioFormat.NOT_SET
            }
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val remaining = inputBuffer.remaining()
            if (remaining == 0) return

            if (isCapturing && inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
                val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
                val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
                val totalSamples = remaining / 2
                if (totalSamples >= channels) {
                    val dup = inputBuffer.duplicate().order(inputBuffer.order())
                    if (scratchSamples.size < totalSamples) {
                        scratchSamples = ShortArray(totalSamples)
                    }
                    for (i in 0 until totalSamples) {
                        scratchSamples[i] = dup.short
                    }
                    val totalFrames = totalSamples / channels
                    val chunkFrames = (sampleRate / 50).coerceAtLeast(128) // 20 ms chunks
                    var frameOffset = 0
                    synchronized(sliceLock) {
                        while (frameOffset < totalFrames) {
                            val nFrames = minOf(chunkFrames, totalFrames - frameOffset)
                            val (bass, punch) = VisualizerPcmAnalyzer.analyzeSlice16(
                                samples = scratchSamples,
                                startSample = frameOffset * channels,
                                frameCount = nFrames,
                                channels = channels,
                                sampleRate = sampleRate,
                                lpState = lpState
                            )
                            val durMs = max(1L, (nFrames * 1000L) / sampleRate)
                            slices.addLast(
                                TimedAudioSlice(
                                    mediaTimeMs = streamCursorMs,
                                    bassEnergy = bass,
                                    punchEnergy = punch
                                )
                            )
                            while (slices.size > MAX_BUFFERED_SLICES) {
                                slices.removeFirst()
                            }
                            streamCursorMs += durMs
                            frameOffset += nFrames
                        }
                    }
                }
            }

            // Bit-exact passthrough so audio output is untouched.
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
        }

        override fun onFlush() {
            synchronized(sliceLock) {
                slices.clear()
                lpState.reset()
                streamCursorMs = clockAnchorPosMs
            }
        }

        override fun onReset() {
            synchronized(sliceLock) {
                slices.clear()
                lpState.reset()
                trackerState.reset()
                streamCursorMs = 0L
            }
            _beatLevel.value = 0f
        }
    }

    fun syncClock(
        positionMs: Long,
        isPlaying: Boolean,
        speed: Float,
        nowWallMs: Long = SystemClock.elapsedRealtime()
    ) {
        clockAnchorPosMs = positionMs.coerceAtLeast(0L)
        clockAnchorWallMs = nowWallMs
        clockPlaying = isPlaying
        clockSpeed = speed.coerceIn(0.5f, 2.0f)
    }

    fun onSeekOrTransition(
        positionMs: Long,
        isPlaying: Boolean,
        speed: Float,
        nowWallMs: Long = SystemClock.elapsedRealtime()
    ) {
        val safePos = positionMs.coerceAtLeast(0L)
        clockAnchorPosMs = safePos
        clockAnchorWallMs = nowWallMs
        clockPlaying = isPlaying
        clockSpeed = speed.coerceIn(0.5f, 2.0f)
        synchronized(sliceLock) {
            slices.clear()
            lpState.reset()
            trackerState.reset()
            streamCursorMs = safePos
        }
        _beatLevel.value = 0f
    }

    fun setActive(enabled: Boolean, isPlaying: Boolean) {
        val next = enabled && isPlaying
        val wasCapturing = isCapturing
        isCapturing = next
        if (!next) {
            synchronized(sliceLock) {
                slices.clear()
                lpState.reset()
                trackerState.reset()
            }
            _beatLevel.value = 0f
        } else if (!wasCapturing) {
            // Reset cursor to current audible clock so newly captured slices align immediately.
            synchronized(sliceLock) {
                slices.clear()
                lpState.reset()
                trackerState.reset()
                val elapsed = (SystemClock.elapsedRealtime() - clockAnchorWallMs).coerceAtLeast(0L)
                streamCursorMs = clockAnchorPosMs + (elapsed * clockSpeed).toLong()
            }
        }
    }

    fun sampleCurrentFrame(nowWallMs: Long = SystemClock.elapsedRealtime()): VisualizerFrame {
        if (!isCapturing || !clockPlaying) {
            _beatLevel.value = 0f
            return VisualizerFrame(pulse = 0f, bpm = trackerState.estimatedBpm, beatKick = 0f)
        }
        val elapsedMs = (nowWallMs - clockAnchorWallMs).coerceAtLeast(0L)
        val audiblePosMs = clockAnchorPosMs + (elapsedMs * clockSpeed).toLong()

        var frame: VisualizerFrame
        synchronized(sliceLock) {
            var consumedAny = false
            // If buffered slices drifted far ahead/behind clock, snap cleanly so animation never freezes.
            val first = slices.firstOrNull()
            if (first != null && abs(first.mediaTimeMs - audiblePosMs) > 1_500L && slices.last().mediaTimeMs < audiblePosMs - 1_500L) {
                while (slices.size > 1) {
                    val s = slices.removeFirst()
                    VisualizerPcmAnalyzer.stepBeatTracker(trackerState, s.mediaTimeMs, s.bassEnergy, s.punchEnergy)
                }
            }
            while (slices.isNotEmpty() && slices.first().mediaTimeMs <= audiblePosMs) {
                val s = slices.removeFirst()
                VisualizerPcmAnalyzer.stepBeatTracker(trackerState, s.mediaTimeMs, s.bassEnergy, s.punchEnergy)
                consumedAny = true
            }
            if (!consumedAny && first != null && first.mediaTimeMs - audiblePosMs > 1_200L) {
                val s = slices.removeFirst()
                VisualizerPcmAnalyzer.stepBeatTracker(trackerState, s.mediaTimeMs, s.bassEnergy, s.punchEnergy)
            } else if (!consumedAny && slices.isEmpty()) {
                trackerState.pulse *= 0.92f
                trackerState.beatKick *= 0.88f
            }
            frame = VisualizerFrame(
                pulse = trackerState.pulse,
                bpm = trackerState.estimatedBpm,
                beatKick = trackerState.beatKick
            )
        }
        _beatLevel.value = frame.pulse
        return frame
    }

    fun release() {
        isCapturing = false
        clockPlaying = false
        synchronized(sliceLock) {
            slices.clear()
            lpState.reset()
            trackerState.reset()
            streamCursorMs = 0L
        }
        _beatLevel.value = 0f
    }

    companion object {
        private const val MAX_BUFFERED_SLICES = 300 // ~6 s at 20 ms per slice
    }
}
