package com.ofetv.core.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap

/**
 * Pure-Compose vector brand mark matching the official OFE TV logo
 * (royal-blue TV chassis, deep-navy screen, 5-bar signal waveform with coral center,
 * and dual right-side knobs on a clean off-white rounded tile).
 */
@Composable
fun OfeBrandLogoMark(
    modifier: Modifier = Modifier,
    showTileBackground: Boolean = true,
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension
        val ox = (size.width - s) / 2f
        val oy = (size.height - s) / 2f

        val bgLight = Color(0xFFF7F7F7)
        val tvBlue = Color(0xFF2540CB)
        val screenNavy = Color(0xFF14183B)
        val coralRed = Color(0xFFFE5A50)
        val pureWhite = Color(0xFFFFFFFF)

        if (showTileBackground) {
            val tileR = s * 0.225f
            drawRoundRect(
                color = bgLight,
                topLeft = Offset(ox, oy),
                size = Size(s, s),
                cornerRadius = CornerRadius(tileR, tileR),
            )
        }

        // Map original 291x238 TV emblem (center 255.5, 178) into 76% of the square
        val scale = (s * 0.76f) / 291f
        val cx = ox + s * 0.5f
        val cy = oy + s * 0.515f

        fun pt(x: Float, y: Float) = Offset(cx + (x - 255.5f) * scale, cy + (y - 178f) * scale)
        val strokeW = 11.5f * scale

        // V antennas
        drawLine(tvBlue, pt(208f, 63f), pt(255.5f, 108f), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(tvBlue, pt(303f, 63f), pt(255.5f, 108f), strokeWidth = strokeW, cap = StrokeCap.Round)

        // Angled feet
        drawLine(tvBlue, pt(176f, 275f), pt(166f, 294f), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(tvBlue, pt(335f, 275f), pt(345f, 294f), strokeWidth = strokeW, cap = StrokeCap.Round)

        // Blue TV chassis
        val chassisTL = pt(110f, 100f)
        drawRoundRect(
            color = tvBlue,
            topLeft = chassisTL,
            size = Size(291f * scale, 184f * scale),
            cornerRadius = CornerRadius(46f * scale, 46f * scale),
        )

        // Deep-navy inner screen
        val screenTL = pt(131f, 124f)
        drawRoundRect(
            color = screenNavy,
            topLeft = screenTL,
            size = Size(204f * scale, 135f * scale),
            cornerRadius = CornerRadius(28f * scale, 28f * scale),
        )

        // 5 vertical rounded signal bars
        val barRadius = CornerRadius(7.5f * scale, 7.5f * scale)
        val barW = 15.5f * scale
        val bars = listOf(
            Triple(152f, 176f to 31f, pureWhite),
            Triple(186f, 164f to 55f, pureWhite),
            Triple(220f, 151f to 81f, coralRed),
            Triple(254f, 164f to 55f, pureWhite),
            Triple(288f, 176f to 31f, pureWhite),
        )
        bars.forEach { (bx, yAndH, color) ->
            drawRoundRect(
                color = color,
                topLeft = pt(bx, yAndH.first),
                size = Size(barW, yAndH.second * scale),
                cornerRadius = barRadius,
            )
        }

        // Right-side knobs (coral top, white bottom)
        val knobR = 11.5f * scale
        drawCircle(color = coralRed, radius = knobR, center = pt(368f, 162f))
        drawCircle(color = pureWhite, radius = knobR, center = pt(368f, 202f))
    }
}
