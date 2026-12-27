package dev.koda.core.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import dev.koda.core.model.EqBand
import dev.koda.core.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class AudioEqualizerManager @Inject constructor() {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = 0

    private var pendingEnabled: Boolean = false
    private var pendingPresetId: Int = PRESET_FLAT
    private var pendingBandsMb: List<Int> = emptyList()
    private var pendingBassBoost: Int = 0

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    @Synchronized
    fun attachToSession(sessionId: Int) {
        if (sessionId <= 0) return
        if (sessionId == attachedSessionId && equalizer != null) return
        releaseInternal()
        attachedSessionId = sessionId

        val eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
        val bb = runCatching { BassBoost(0, sessionId) }.getOrNull()
        if (eq == null) {
            _state.update { it.copy(isSupported = false) }
            return
        }
        equalizer = eq
        bassBoost = bb

        val range = runCatching { eq.bandLevelRange }.getOrNull()
        val minMb = range?.getOrNull(0)?.toInt() ?: -1500
        val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
        val numBands = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)

        runCatching {
            eq.enabled = pendingEnabled
            if (pendingBandsMb.size == numBands) {
                pendingBandsMb.forEachIndexed { idx, mb ->
                    eq.setBandLevel(idx.toShort(), mb.coerceIn(minMb, maxMb).toShort())
                }
            } else if (pendingPresetId != PRESET_CUSTOM) {
                applyPresetCurve(eq, numBands, minMb, maxMb, pendingPresetId)
            }
        }
        runCatching {
            bb?.enabled = pendingEnabled && pendingBassBoost > 0
            if (bb?.strengthSupported == true) {
                bb.setStrength(pendingBassBoost.coerceIn(0, 1000).toShort())
            }
        }

        publishState(minMb, maxMb, numBands)
    }

    @Synchronized
    fun applySavedConfig(
        enabled: Boolean,
        presetId: Int,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int
    ) {
        pendingEnabled = enabled
        pendingPresetId = presetId
        pendingBandsMb = bandLevelsMb
        pendingBassBoost = bassBoostStrength.coerceIn(0, 1000)

        val eq = equalizer ?: run {
            if (KodaPlaybackService.currentAudioSessionId > 0) {
                attachToSession(KodaPlaybackService.currentAudioSessionId)
            } else {
                _state.update {
                    it.copy(
                        enabled = enabled,
                        selectedPresetId = presetId,
                        bassBoostStrength = pendingBassBoost
                    )
                }
            }
            return
        }

        val range = runCatching { eq.bandLevelRange }.getOrNull()
        val minMb = range?.getOrNull(0)?.toInt() ?: -1500
        val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
        val numBands = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)

        runCatching {
            eq.enabled = enabled
            if (bandLevelsMb.size == numBands) {
                bandLevelsMb.forEachIndexed { idx, mb ->
                    eq.setBandLevel(idx.toShort(), mb.coerceIn(minMb, maxMb).toShort())
                }
            } else if (presetId != PRESET_CUSTOM) {
                applyPresetCurve(eq, numBands, minMb, maxMb, presetId)
            }
        }
        runCatching {
            bassBoost?.enabled = enabled && pendingBassBoost > 0
            if (bassBoost?.strengthSupported == true) {
                bassBoost?.setStrength(pendingBassBoost.toShort())
            }
        }
        publishState(minMb, maxMb, numBands)
    }

    @Synchronized
    fun ensureAttached() {
        val sid = KodaPlaybackService.currentAudioSessionId
        if (sid > 0 && (equalizer == null || attachedSessionId != sid)) {
            attachToSession(sid)
        }
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        pendingEnabled = enabled
        val eq = equalizer
        if (eq != null) {
            runCatching { eq.enabled = enabled }
            runCatching { bassBoost?.enabled = enabled && pendingBassBoost > 0 }
        }
        _state.update { it.copy(enabled = enabled) }
    }

    @Synchronized
    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val eq = equalizer
        val current = _state.value
        val clamped = levelMb.coerceIn(current.minBandLevelMb, current.maxBandLevelMb)
        if (eq != null && bandIndex in 0 until current.bands.size) {
            runCatching { eq.setBandLevel(bandIndex.toShort(), clamped.toShort()) }
        }
        val updatedBands = current.bands.map {
            if (it.index == bandIndex) it.copy(levelMb = clamped) else it
        }
        pendingPresetId = PRESET_CUSTOM
        pendingBandsMb = updatedBands.map { it.levelMb }
        _state.update { it.copy(bands = updatedBands, selectedPresetId = PRESET_CUSTOM) }
    }

    @Synchronized
    fun selectPreset(presetId: Int) {
        pendingPresetId = presetId
        val eq = equalizer
        if (eq != null) {
            val range = runCatching { eq.bandLevelRange }.getOrNull()
            val minMb = range?.getOrNull(0)?.toInt() ?: -1500
            val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
            val numBands = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
            runCatching {
                applyPresetCurve(eq, numBands, minMb, maxMb, presetId)
            }
            val updated = publishState(minMb, maxMb, numBands)
            pendingBandsMb = updated.bands.map { it.levelMb }
        } else {
            _state.update { it.copy(selectedPresetId = presetId) }
        }
    }

    @Synchronized
    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        pendingBassBoost = clamped
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = pendingEnabled && clamped > 0
                if (bb.strengthSupported) {
                    bb.setStrength(clamped.toShort())
                }
            }
        }
        _state.update { it.copy(bassBoostStrength = clamped) }
    }

    @Synchronized
    fun reset() {
        pendingBassBoost = 0
        pendingPresetId = PRESET_FLAT
        pendingBandsMb = emptyList()
        selectPreset(PRESET_FLAT)
        setBassBoost(0)
    }

    @Synchronized
    fun release() {
        releaseInternal()
        attachedSessionId = 0
    }

    private fun releaseInternal() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

    private fun applyPresetCurve(eq: Equalizer, numBands: Int, minMb: Int, maxMb: Int, presetId: Int) {
        val curve = presetCurve(presetId)
        for (i in 0 until numBands) {
            val fracPos = if (numBands <= 1) 0.5f else i.toFloat() / (numBands - 1).toFloat()
            val curveIdx = (fracPos * (curve.lastIndex)).roundToInt().coerceIn(0, curve.lastIndex)
            val norm = curve[curveIdx]
            val targetMb = (if (norm >= 0f) norm * maxMb else -norm * minMb).roundToInt().coerceIn(minMb, maxMb)
            eq.setBandLevel(i.toShort(), targetMb.toShort())
        }
    }

    private fun publishState(minMb: Int, maxMb: Int, numBands: Int): EqualizerState {
        val eq = equalizer
        val bands = if (eq != null) {
            (0 until numBands).map { i ->
                val freqMilliHz = runCatching { eq.getCenterFreq(i.toShort()) }.getOrDefault(0)
                val level = runCatching { eq.getBandLevel(i.toShort()).toInt() }.getOrDefault(0)
                EqBand(
                    index = i,
                    centerFreqHz = (freqMilliHz / 1000).coerceAtLeast(1),
                    levelMb = level
                )
            }
        } else {
            emptyList()
        }
        val next = EqualizerState(
            isSupported = eq != null && bands.isNotEmpty(),
            enabled = pendingEnabled,
            minBandLevelMb = minMb,
            maxBandLevelMb = maxMb,
            bands = bands,
            bassBoostStrength = pendingBassBoost,
            selectedPresetId = pendingPresetId
        )
        _state.value = next
        return next
    }

    private fun presetCurve(presetId: Int): FloatArray = when (presetId) {
        PRESET_BASS -> floatArrayOf(0.65f, 0.40f, 0.05f, 0.0f, 0.10f)
        PRESET_VOCAL -> floatArrayOf(-0.20f, 0.05f, 0.50f, 0.40f, 0.0f)
        PRESET_ROCK -> floatArrayOf(0.45f, 0.20f, -0.15f, 0.30f, 0.50f)
        PRESET_POP -> floatArrayOf(-0.10f, 0.25f, 0.45f, 0.20f, -0.10f)
        PRESET_ELECTRONIC -> floatArrayOf(0.55f, 0.30f, -0.10f, 0.35f, 0.55f)
        PRESET_JAZZ -> floatArrayOf(0.25f, 0.15f, 0.20f, 0.25f, 0.35f)
        else -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
    }

    companion object {
        const val PRESET_CUSTOM = -1
        const val PRESET_FLAT = 0
        const val PRESET_BASS = 1
        const val PRESET_VOCAL = 2
        const val PRESET_ROCK = 3
        const val PRESET_POP = 4
        const val PRESET_ELECTRONIC = 5
        const val PRESET_JAZZ = 6
    }
}
