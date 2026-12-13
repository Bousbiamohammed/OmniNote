package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Characters across one line before the carriage reaches its right stop (drives the knob travel). */
internal const val CARRIAGE_COLUMNS = 34

/**
 * Metal carriage rail under the typing line: a ruler bar with tick marks and two black rubber
 * rollers. The rollers slide left as the line grows and spring back on a new line, like the
 * carriage in the reference clip. Decoration only; [reduceMotion] draws it without animation.
 */
@Composable
internal fun TypewriterCarriageBar(column: Int, lineCount: Int, reduceMotion: Boolean, modifier: Modifier = Modifier, height: Dp = 18.dp) {
    val travel = remember { Animatable(0f) }
    val target = (column.coerceAtLeast(0).toFloat() / CARRIAGE_COLUMNS).coerceIn(0f, 1f)
    LaunchedEffect(target) {
        when {
            reduceMotion -> travel.snapTo(target)
            target == 0f -> travel.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            else -> travel.animateTo(target, tween(70))
        }
    }
    Canvas(modifier = modifier.fillMaxWidth().height(height).testTag("typewriter_guide_bar").clearAndSetSemantics { }) {
        val w = size.width
        val h = size.height
        val railH = h * 0.30f
        val railTop = h * 0.5f - railH / 2f
        // Brushed metal rail.
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFE9ECEF), Color(0xFF9AA0A6), Color(0xFF5E6368)), railTop, railTop + railH),
            Offset(2f, railTop), Size(w - 4f, railH), CornerRadius(railH / 2f)
        )
        // Ruler ticks.
        val step = (w - 24f) / 40f
        for (i in 0..40) {
            val x = 12f + i * step
            val len = if (i % 5 == 0) railH * 0.75f else railH * 0.4f
            drawLine(Color(0x99202428), Offset(x, railTop + 1f), Offset(x, railTop + 1f + len), strokeWidth = 1f)
        }
        // Rollers: left one at the carriage start, right one at the far end; both shift left with the carriage.
        val shift = travel.value * w * 0.22f
        val rollerW = w * 0.075f
        val rollerH = h * 0.95f
        val xs = listOf(w * 0.16f - shift, w * 0.70f - shift)
        for (cx in xs) {
            val left = cx - rollerW / 2f
            val top = h * 0.5f - rollerH / 2f
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF55575B), Color(0xFF111214), Color(0xFF2C2E31)), top, top + rollerH), Offset(left, top), Size(rollerW, rollerH), CornerRadius(rollerH * 0.28f))
            drawRoundRect(Color(0x55FFFFFF), Offset(left + rollerW * 0.15f, top + rollerH * 0.12f), Size(rollerW * 0.2f, rollerH * 0.76f), CornerRadius(rollerW * 0.1f))
        }
        // End caps with a small lever on the right.
        drawRoundRect(Color(0xFF7C8288), Offset(0f, h * 0.2f), Size(8f, h * 0.6f), CornerRadius(3f))
        drawRoundRect(Color(0xFF7C8288), Offset(w - 8f, h * 0.2f), Size(8f, h * 0.6f), CornerRadius(3f))
    }
}
