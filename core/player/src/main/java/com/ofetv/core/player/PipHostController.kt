package com.ofetv.core.player

import androidx.compose.runtime.compositionLocalOf

/**
 * Allows player composables to register a callback for [android.app.Activity.onUserLeaveHint]
 * so Picture-in-Picture can auto-enter on Android 8–11 when pressing Home during playback.
 */
class PipHostController {
    @Volatile
    var onUserLeaveHintAction: (() -> Unit)? = null

    fun dispatchUserLeaveHint() {
        onUserLeaveHintAction?.invoke()
    }
}

val LocalInPictureInPictureMode = compositionLocalOf { false }
val LocalPipHostController = compositionLocalOf<PipHostController?> { null }
