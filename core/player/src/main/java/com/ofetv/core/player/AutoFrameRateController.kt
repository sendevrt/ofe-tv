package com.ofetv.core.player

import android.app.Activity
import android.os.Build
import android.view.Display
import kotlin.math.abs

/**
 * Matches the display refresh rate to the playing video's frame rate on supported
 * Android TV / Google TV devices (e.g., 23.976/24/25/50/59.94/60 fps).
 */
object AutoFrameRateController {

    fun matchFrameRate(activity: Activity, streamFps: Float) {
        if (streamFps <= 0f) return
        val window = activity.window ?: return
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        } ?: return

        val currentMode = display.mode ?: return
        val bestMode = selectBestDisplayMode(
            supportedModes = display.supportedModes.toList(),
            currentWidth = currentMode.physicalWidth,
            currentHeight = currentMode.physicalHeight,
            targetFps = streamFps,
        ) ?: return

        if (bestMode.modeId != currentMode.modeId) {
            val params = window.attributes
            params.preferredDisplayModeId = bestMode.modeId
            window.attributes = params
        }
    }

    fun restoreDefaultFrameRate(activity: Activity) {
        val window = activity.window ?: return
        val params = window.attributes
        if (params.preferredDisplayModeId != 0) {
            params.preferredDisplayModeId = 0
            window.attributes = params
        }
    }

    private fun selectBestDisplayMode(
        supportedModes: List<Display.Mode>,
        currentWidth: Int,
        currentHeight: Int,
        targetFps: Float,
    ): Display.Mode? {
        val sameResolution = supportedModes.filter {
            it.physicalWidth == currentWidth && it.physicalHeight == currentHeight
        }
        if (sameResolution.isEmpty()) return null

        // Prefer exact match (within 0.15 Hz), then 2x integer multiple (e.g., 25fps -> 50Hz)
        return sameResolution.minByOrNull { mode ->
            val rate = mode.refreshRate
            val directDiff = abs(rate - targetFps)
            val doubleDiff = abs(rate - targetFps * 2f) + 0.5f
            minOf(directDiff, doubleDiff)
        }?.takeIf { mode ->
            abs(mode.refreshRate - targetFps) <= 0.5f ||
                abs(mode.refreshRate - targetFps * 2f) <= 0.5f
        }
    }
}
