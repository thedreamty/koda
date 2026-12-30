package dev.koda.core.playback

import android.content.Context
import androidx.media3.common.Player
import dev.koda.core.model.RepeatMode

class PlaybackModePrefs(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isShuffleEnabled(): Boolean = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)

    fun setShuffleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHUFFLE_ENABLED, enabled).apply()
    }

    fun getRepeatMode(): RepeatMode = parseRepeatMode(prefs.getString(KEY_REPEAT_MODE, null))

    fun setRepeatMode(mode: RepeatMode) {
        prefs.edit().putString(KEY_REPEAT_MODE, mode.name).apply()
    }

    companion object {
        private const val PREFS_NAME = "koda_playback_prefs"
        private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
        private const val KEY_REPEAT_MODE = "repeat_mode"

        fun parseRepeatMode(raw: String?): RepeatMode =
            raw?.let { runCatching { RepeatMode.valueOf(it) }.getOrNull() } ?: RepeatMode.OFF

        fun toPlayerRepeatMode(mode: RepeatMode): Int = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }

        fun fromPlayerRepeatMode(mode: Int): RepeatMode = when (mode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
    }
}
