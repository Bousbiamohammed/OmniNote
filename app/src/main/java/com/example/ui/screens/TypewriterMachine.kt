package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

private val KEY_ROWS = listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

/**
 * A drawn vintage typewriter (vector, no image asset) that sits under the typewriter paper.
 * Each typed character presses the matching key, the roller and its knobs (the carriage)
 * slide left as the line grows, a new line swings the return lever and snaps the carriage
 * back with a bounce, and the roller knobs turn one notch. With "remove animations" on, the
 * machine is drawn still. It is decoration only: the real text field is the paper above it.
 */
@Composable
fun TypewriterMachineView(
    charCount: Int,
    lastChar: Char,
    lineCount: Int,
    column: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 124.dp
) {
    var pressedKey by remember { mutableIntStateOf(-1) }
    val press = remember { Animatable(0f) }
    var previousCount by remember { mutableIntStateOf(charCount) }
    LaunchedEffect(charCount) {
        if (charCount > previousCount && !reduceMotion) {
            val flat = KEY_ROWS.joinToString("")
            val idx = flat.indexOf(lastChar.uppercaseChar())
            pressedKey = when {
                lastChar == ' ' -> 100
                idx >= 0 -> idx
                else -> lastChar.code % flat.length
            }
            press.snapTo(1f)
            press.animateTo(0f, tween(durationMillis = 110))
        }
        previousCount = charCount
    }

    val carriage by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else 12f - minOf(column, 30) * 0.8f,
        animationSpec = if (column == 0) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 350f)
        } else {
            tween(durationMillis = 70)
        },
        label = "MachineCarriage"
    )
    val lever = remember { Animatable(0f) }
    var previousLines by remember { mutableIntStateOf(lineCount) }
    LaunchedEffect(lineCount) {
        if (lineCount > previousLines && !reduceMotion) {
            lever.snapTo(1f)
            lever.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 250f))
        }
        previousLines = lineCount
    }
    val knobTurn by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else lineCount * 50f,
        animationSpec = tween(durationMillis = 180),
        label = "MachineKnob"
    )

    val body = Color(0xFF6F8577)
    val bodyDark = Color(0xFF55685B)
    val metal = Color(0xFFCFC8B5)
    val black = Color(0xFF1E1E1E)
    val keyFace = Color(0xFFEDE6D2)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("typewriter_machine")
            .clearAndSetSemantics { }
    ) {
        // Everything below is laid out for a 124dp tall machine and scaled to the height given.
        val d = density
        val sc = size.height / (124 * d)
        scale(sc, sc, pivot = Offset.Zero) {
        val w = size.width / sc
        // Housing (hood with the paper slot, then the front panel).
        drawRoundRect(body, Offset(6 * d, 20 * d), Size(w - 12 * d, 104 * d), CornerRadius(18 * d))
        drawRoundRect(bodyDark, Offset(22 * d, 24 * d), Size(w - 44 * d, 9 * d), CornerRadius(5 * d))
        // Carriage: roller + end knobs slide together.
        val shift = carriage * d
        drawRoundRect(black, Offset(14 * d + shift, 10 * d), Size(w - 28 * d, 12 * d), CornerRadius(6 * d))
        drawRoundRect(metal, Offset(30 * d + shift, 13 * d), Size(w - 60 * d, 3 * d), CornerRadius(2 * d))
        for (side in 0..1) {
            val cx = (if (side == 0) 12 * d else w - 12 * d) + shift
            val cy = 16 * d
            drawCircle(black, 10 * d, Offset(cx, cy))
            drawCircle(Color(0xFF3A3A3A), 6 * d, Offset(cx, cy))
            val a = Math.toRadians(knobTurn.toDouble())
            drawLine(
                Color(0xFFBDB7A5),
                Offset(cx, cy),
                Offset(cx + (7 * d * Math.cos(a)).toFloat(), cy + (7 * d * Math.sin(a)).toFloat()),
                strokeWidth = 1.5f * d,
                cap = StrokeCap.Round
            )
        }
        // Carriage return lever (left): swings when a new line starts.
        val la = Math.toRadians((200.0 - 55.0 * lever.value))
        val lx = 12 * d + shift
        drawLine(
            black,
            Offset(lx, 12 * d),
            Offset(lx + (24 * d * Math.cos(la)).toFloat(), 12 * d + (24 * d * Math.sin(la)).toFloat()),
            strokeWidth = 3 * d,
            cap = StrokeCap.Round
        )
        // Key bed.
        var flatIndex = 0
        val keyR = 7.5f * d
        val rowGap = 20 * d
        val top = 46 * d
        for ((r, row) in KEY_ROWS.withIndex()) {
            val n = row.length
            val span = (w - 36 * d) / 10f
            val startX = (w - span * n) / 2f + span / 2f + (r * 0.0f)
            for (i in 0 until n) {
                val isPressed = pressedKey == flatIndex && press.value > 0f
                val dy = if (isPressed) 3 * d * press.value else 0f
                val cx = startX + i * span
                val cy = top + r * rowGap + dy
                drawCircle(black, keyR + 1.5f * d, Offset(cx, cy))
                drawCircle(if (isPressed) Color(0xFFD1C6A4) else keyFace, keyR - 0.5f * d, Offset(cx, cy))
                flatIndex++
            }
        }
        // Space bar.
        val spacePressed = pressedKey == 100 && press.value > 0f
        val sy = top + 4 * rowGap - 6 * d + (if (spacePressed) 3 * d * press.value else 0f)
        drawRoundRect(black, Offset(w * 0.25f, sy), Size(w * 0.5f, 11 * d), CornerRadius(5 * d))
        drawRoundRect(if (spacePressed) Color(0xFFD1C6A4) else keyFace, Offset(w * 0.25f + 1.5f * d, sy + 1.5f * d), Size(w * 0.5f - 3 * d, 8 * d), CornerRadius(4 * d))
        }
    }
}
