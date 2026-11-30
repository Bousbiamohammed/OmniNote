package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.R

// Design space kept from v3 so callers and layout tests stay valid.
internal const val MACHINE_DESIGN_H = 72f

// Photo geometry (pixels of res/drawable-nodpi/tw_machine.webp, 1100x713): spool centres and type guide.
private const val PHOTO_W = 1100
private const val PHOTO_H = 713
private const val SPOOL_L_X = 169f
private const val SPOOL_L_Y = 237f
private const val SPOOL_R_X = 928f
private const val SPOOL_R_Y = 232f
private const val SPOOL_R_PX = 80f
private const val GUIDE_X = 542f
private const val GUIDE_Y = 227f

/**
 * The mechanism under the typewriter paper: a real photograph of a mechanical typewriter's platen,
 * ribbon spools, type guide and typebar basket (Monarch Pioneer, Wikimedia Commons, CC0; see
 * app/fonts-src/TYPEWRITER-TEXTURE-LICENSES.txt), cropped above the keys. Animation is drawn on top:
 * the struck typebar swings to the type guide, the whole frame jolts on a keystroke, and the spools
 * turn. There is no key block: typing uses the system keyboard. Decoration only; the real text field
 * is the paper above it. With "remove animations" on, the machine is drawn still.
 */
@Composable
fun TypewriterMachineView(
    charCount: Int,
    lastChar: Char,
    lineCount: Int,
    column: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 72.dp
) {
    var armIndex by remember { mutableIntStateOf(0) }
    val strike = remember { Animatable(0f) }
    var previousCount by remember { mutableIntStateOf(charCount) }
    LaunchedEffect(charCount) {
        if (charCount > previousCount && !reduceMotion) {
            armIndex = lastChar.code % 11
            strike.snapTo(1f)
            strike.animateTo(0f, tween(durationMillis = 120))
        }
        previousCount = charCount
    }
    val spoolTurn by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else charCount * 24f,
        animationSpec = tween(durationMillis = 120),
        label = "MachineSpool"
    )
    val photo = ImageBitmap.imageResource(R.drawable.tw_machine)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("typewriter_machine")
            .clearAndSetSemantics { }
    ) {
        // Fit the entire keyless photograph, never crop the bottom of the typebar fan.
        // A dark matte fills the side gutters on short/IME-resized windows.
        val s = minOf(size.width / PHOTO_W, size.height / PHOTO_H)
        val dx = (size.width - PHOTO_W * s) / 2f
        val dy = (size.height - PHOTO_H * s) / 2f
        val jolt = strike.value * 1.6f * density
        fun px(x: Float, y: Float) = Offset(dx + x * s, dy + y * s + jolt)
        drawRect(Color(0xFF161714))
        drawImage(
            photo,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(PHOTO_W, PHOTO_H),
            dstOffset = IntOffset(dx.toInt(), (dy + jolt).toInt()),
            dstSize = IntSize((PHOTO_W * s).toInt(), (PHOTO_H * s).toInt()),
            filterQuality = FilterQuality.Medium
        )

        // Spools turn: a faint spoke pair rotates on each reel face.
        for ((cx, cy, r) in listOf(Triple(SPOOL_L_X, SPOOL_L_Y, SPOOL_R_PX), Triple(SPOOL_R_X, SPOOL_R_Y, SPOOL_R_PX))) {
            val c = px(cx, cy)
            for (k in 0..1) {
                val a = Math.toRadians((spoolTurn + k * 180f).toDouble())
                val e = Offset(c.x + (r * s * Math.cos(a)).toFloat(), c.y + (r * s * Math.sin(a)).toFloat())
                drawLine(Color(0x66000000), c, e, strokeWidth = 3f * density, cap = StrokeCap.Round)
            }
        }

        // Ribbon feed: a sheen travels along the ribbon run between the spools as characters are typed.
        if (!reduceMotion) {
            val sx = ((charCount * 22) % 760) + 180f
            val a = px(sx, 105f)
            val b = px(sx + 150f, 175f)
            drawRect(
                Brush.horizontalGradient(listOf(Color(0x00FFFFFF), Color(0x30FFFFFF), Color(0x00FFFFFF)), a.x, b.x),
                a, Size(b.x - a.x, b.y - a.y)
            )
        }

        // Struck typebar: a bright steel arm sweeps from the basket edge up to the type guide.
        if (strike.value > 0.01f) {
            val g = px(GUIDE_X, GUIDE_Y)
            val fromX = (PHOTO_W * (0.18f + 0.064f * armIndex))
            val from = px(fromX, PHOTO_H.toFloat() + 6)
            val tip = Offset(g.x + (from.x - g.x) * (1f - strike.value) * 0.9f, g.y + (from.y - g.y) * (1f - strike.value) * 0.9f)
            drawLine(Color(0xCC111111), from, tip, strokeWidth = 3.6f * density, cap = StrokeCap.Round, alpha = strike.value)
            drawLine(Color(0xFFD9DDE0), from, tip, strokeWidth = 2f * density, cap = StrokeCap.Round, alpha = strike.value)
        }

        // Soft shadow where the sheet meets the platen.
        drawRect(Brush.verticalGradient(listOf(Color(0x66000000), Color(0x00000000)), 0f, 6 * density), Offset.Zero, Size(size.width, 6 * density))
    }
}
