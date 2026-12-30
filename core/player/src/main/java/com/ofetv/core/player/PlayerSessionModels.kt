package com.ofetv.core.player

import androidx.compose.ui.graphics.Color

/**
 * Unified overlay state machine shared by Android TV and Mobile players.
 * Eliminates conflicting boolean flags (showOverlay / showDrawer / showTracks)
 * and guarantees deterministic Back/Esc layering.
 */
enum class PlayerOverlayMode {
    /** Pure edge-to-edge video; no HUD chrome visible. */
    CLEAN,

    /** Lightweight channel/EPG info banner (auto-hides, does not steal D-pad focus). */
    BANNER,

    /** Full interactive transport & action HUD. */
    CONTROLS,

    /** Slide-over channel list, favorites, and search drawer. */
    CHANNEL_DRAWER,

    /** Over-video EPG mini-guide (Now & Next across channels). */
    MINI_GUIDE,

    /** Over-video settings sheet (audio tracks, subtitles, aspect ratio, sleep timer). */
    SETTINGS,
    ;

    /** Whether auto-hide timers must be suspended in this mode. */
    val suspendsAutoHide: Boolean
        get() = this == CHANNEL_DRAWER || this == MINI_GUIDE || this == SETTINGS

    /** Whether transport/info overlay chrome is shown over the video. */
    val showsHudChrome: Boolean
        get() = this == BANNER || this == CONTROLS

    /**
     * Deterministic single-step Back/Esc transition.
     * Returns `null` when already in [CLEAN] so the host can decide whether to
     * exit fullscreen, minimize to mini-player, or show a double-Back Home prompt.
     */
    fun stepBack(): PlayerOverlayMode? = when (this) {
        SETTINGS -> CONTROLS
        MINI_GUIDE -> CLEAN
        CHANNEL_DRAWER -> CLEAN
        CONTROLS -> CLEAN
        BANNER -> CLEAN
        CLEAN -> null
    }
}

/**
 * Shared filter mode for channel drawers and zapping context.
 */
enum class ChannelFilterMode(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    GROUP("Group"),
}

/**
 * Unified channel context so zapping, channel drawer, and number-entry tuning
 * operate on the exact same ordered list with last-channel recall.
 */
object ChannelNavigator {

    fun <T> filterChannels(
        channels: List<T>,
        filterMode: ChannelFilterMode,
        currentGroup: String?,
        query: String = "",
        isFavorite: (T) -> Boolean,
        groupOf: (T) -> String,
        nameOf: (T) -> String,
        numberOf: (T) -> Int,
    ): List<T> {
        val trimmedQuery = query.trim()
        return channels.filter { item ->
            val matchesFilter = when (filterMode) {
                ChannelFilterMode.ALL -> true
                ChannelFilterMode.FAVORITES -> isFavorite(item)
                ChannelFilterMode.GROUP -> currentGroup.isNullOrBlank() || groupOf(item) == currentGroup
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                nameOf(item).contains(trimmedQuery, ignoreCase = true) ||
                groupOf(item).contains(trimmedQuery, ignoreCase = true) ||
                numberOf(item).toString().contains(trimmedQuery)
            matchesFilter && matchesQuery
        }
    }

    fun <T, K> nextChannel(
        channels: List<T>,
        currentId: K?,
        idOf: (T) -> K,
    ): T? {
        if (channels.isEmpty()) return null
        if (currentId == null) return channels.first()
        val idx = channels.indexOfFirst { idOf(it) == currentId }
        val nextIdx = if (idx < 0) 0 else (idx + 1) % channels.size
        return channels[nextIdx]
    }

    fun <T, K> previousChannel(
        channels: List<T>,
        currentId: K?,
        idOf: (T) -> K,
    ): T? {
        if (channels.isEmpty()) return null
        if (currentId == null) return channels.last()
        val idx = channels.indexOfFirst { idOf(it) == currentId }
        val prevIdx = if (idx <= 0) channels.lastIndex else idx - 1
        return channels[prevIdx]
    }

    fun <T> findByNumber(
        channels: List<T>,
        targetNumber: Int,
        numberOf: (T) -> Int,
    ): T? {
        if (channels.isEmpty() || targetNumber <= 0) return null
        return channels.firstOrNull { numberOf(it) == targetNumber }
            ?: channels.getOrNull(targetNumber - 1)
    }
}

/**
 * Accumulates remote/keyboard digits for direct channel number entry (e.g. "104").
 */
class NumberTuneBuffer(private val maxDigits: Int = 4) {
    private val digits = StringBuilder()

    val currentText: String
        get() = digits.toString()

    val isEmpty: Boolean
        get() = digits.isEmpty()

    fun appendDigit(digit: Int): String {
        if (digit !in 0..9) return currentText
        if (digits.length >= maxDigits) {
            digits.clear()
        }
        digits.append(digit)
        return currentText
    }

    fun backspace(): String {
        if (digits.isNotEmpty()) {
            digits.deleteCharAt(digits.length - 1)
        }
        return currentText
    }

    fun valueOrNull(): Int? = digits.toString().toIntOrNull()

    fun clear() {
        digits.clear()
    }
}

/**
 * Shared visual design tokens for consistent dark-cinema aesthetics across
 * Android TV and Android Mobile.
 */
object OfeDesignTokens {
    val BgCanvas = Color(0xFF020617)
    val BgSurface = Color(0xFF0F172A)
    val BgElevated = Color(0xFF1E293B)
    val ScrimHeavy = Color(0xEB0B1120)
    val ScrimGradientTop = Color(0xE6020617)
    val ScrimGradientBottom = Color(0xF0020617)
    val ScrimPill = Color(0xAA0B1120)
    val BorderSubtle = Color(0xFF1E293B)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val TextMuted = Color(0xFF94A3B8)
    val TextDim = Color(0xFF64748B)
    val Danger = Color(0xFFEF4444)
    val DangerSoft = Color(0xFFF87171)
    val LiveBadge = Color(0xFF22C55E)

    const val SEEK_STEP_MS = 10_000L
    const val AUTO_HIDE_TV_MS = 5_000L
    const val AUTO_HIDE_MOBILE_MS = 4_000L
    const val NUMBER_TUNE_COMMIT_MS = 2_000L
    const val DOUBLE_BACK_WINDOW_MS = 2_500L
}
