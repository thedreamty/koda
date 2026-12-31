package dev.koda.core.playback

class PlayCountTracker {
    private var activeUri: String? = null
    private var countedForPass: Boolean = false
    private var listenedMs: Long = 0L
    private var lastTickElapsedMs: Long? = null
    private var reachedMidpoint: Boolean = false

    fun requiredListenMs(durationMs: Long): Long = when {
        durationMs <= 0L -> 30_000L
        durationMs <= 12_000L -> (durationMs * 0.7).toLong().coerceAtLeast(3_000L)
        else -> (durationMs / 2L).coerceIn(10_000L, 30_000L)
    }

    fun onPlaybackUpdate(
        trackUri: String?,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        nowElapsedMs: Long
    ): String? {
        if (trackUri.isNullOrBlank()) {
            reset(null, nowElapsedMs)
            return null
        }
        if (trackUri != activeUri) {
            reset(trackUri, nowElapsedMs)
            return null
        }

        val midpointMs = if (durationMs > 0L) (durationMs / 2L).coerceAtLeast(10_000L) else 15_000L
        if (positionMs >= midpointMs) {
            reachedMidpoint = true
        } else if (reachedMidpoint && positionMs < 3_000L) {
            // Track looped (repeat-one or manual restart from start): allow counting a new pass.
            countedForPass = false
            listenedMs = 0L
            reachedMidpoint = false
            lastTickElapsedMs = nowElapsedMs
            return null
        }

        if (!isPlaying) {
            lastTickElapsedMs = null
            return null
        }

        val prevTick = lastTickElapsedMs
        lastTickElapsedMs = nowElapsedMs
        if (prevTick != null) {
            val delta = (nowElapsedMs - prevTick).coerceIn(0L, 2_000L)
            listenedMs += delta
        }

        if (!countedForPass && listenedMs >= requiredListenMs(durationMs)) {
            countedForPass = true
            return trackUri
        }
        return null
    }

    private fun reset(uri: String?, nowElapsedMs: Long) {
        activeUri = uri
        countedForPass = false
        listenedMs = 0L
        reachedMidpoint = false
        lastTickElapsedMs = if (uri != null) nowElapsedMs else null
    }
}
