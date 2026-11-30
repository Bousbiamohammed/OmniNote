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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.R

// Design space: the mechanism is laid out for a 72dp tall canvas and scaled to the height given.
internal const val MACHINE_DESIGN_H = 72f
private const val RIBBON_TOP = 14f        // ink ribbon band top
private const val RIBBON_H = 14f
private const val BODY_TOP = 6f

/**
 * The mechanism under the typewriter paper, after the reference frame: dark worn gunmetal body,
 * a red/black fabric ribbon on two spools, a fan of typebars that swings up to the type guide on
 * every keystroke, a toothed basket plate and a gear that turns as you type. There is no key block:
 * typing uses the system keyboard. Surfaces use bundled generated textures (res/drawable-nodpi
 * tw_gunmetal, tw_steel, tw_weave); animation is drawn on top. Decoration only; the real text field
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

    val gunBmp = ImageBitmap.imageResource(R.drawable.tw_gunmetal)
    val steelBmp = ImageBitmap.imageResource(R.drawable.tw_steel)
    val weaveBmp = ImageBitmap.imageResource(R.drawable.tw_weave)
    val gunBrush = remember(gunBmp) { ShaderBrush(ImageShader(gunBmp, TileMode.Repeated, TileMode.Repeated)) }
    val steelBrush = remember(steelBmp) { ShaderBrush(ImageShader(steelBmp, TileMode.Repeated, TileMode.Repeated)) }
    val weaveBrush = remember(weaveBmp) { ShaderBrush(ImageShader(weaveBmp, TileMode.Repeated, TileMode.Repeated)) }

    val black = Color(0xFF14100D)
    val ribbonBlack = Color(0xFF191214)
    val ribbonRed = Color(0xFF8E1F1F)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("typewriter_machine")
            .clearAndSetSemantics { }
    ) {
        val d = density
        val sc = size.height / (MACHINE_DESIGN_H * d)
        scale(sc, sc, pivot = Offset.Zero) {
            val w = size.width / sc

            // Shadow where the sheet meets the machine, then the gunmetal body with a vertical shade.
            drawRect(Brush.verticalGradient(listOf(Color(0x00000000), Color(0x66000000)), 0f, (BODY_TOP + 3) * d), Offset(0f, 0f), Size(w, (BODY_TOP + 3) * d))
            val bodySize = Size(w - 8 * d, MACHINE_DESIGN_H * d - BODY_TOP * d)
            drawRoundRect(gunBrush, Offset(4 * d, BODY_TOP * d), bodySize, CornerRadius(10 * d))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x00000000), Color(0x88000000)), BODY_TOP * d, MACHINE_DESIGN_H * d), Offset(4 * d, BODY_TOP * d), bodySize, CornerRadius(10 * d))
            // Brushed steel top rim with a bright edge line.
            drawRoundRect(steelBrush, Offset(4 * d, BODY_TOP * d), Size(w - 8 * d, 5 * d), CornerRadius(3 * d))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x66000000)), BODY_TOP * d, (BODY_TOP + 5) * d), Offset(4 * d, BODY_TOP * d), Size(w - 8 * d, 5 * d), CornerRadius(3 * d))
            // Corner screws with slots.
            for (sx in listOf(12 * d, w - 12 * d)) {
                val c = Offset(sx, (BODY_TOP + 2.5f) * d)
                drawCircle(Color(0xFF0E0C0B), 3.6f * d, c)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFEDEFF0), Color(0xFF6D7378)), Offset(sx - 0.8f * d, c.y - 0.8f * d), 3f * d), 2.9f * d, c)
                drawLine(Color(0xFF2B2E31), Offset(sx - 2 * d, c.y + 1 * d), Offset(sx + 2 * d, c.y - 1 * d), strokeWidth = 0.9f * d)
            }

            // Basket plate: a steel half-disc behind the typebars with a ring of teeth.
            val cx0 = w / 2f
            val cy0 = (MACHINE_DESIGN_H + 18) * d
            val plateR = 66 * d
            drawCircle(Color(0xFF0A0807), plateR + 2 * d, Offset(cx0, cy0))
            drawCircle(steelBrush, plateR, Offset(cx0, cy0), alpha = 0.55f)
            drawCircle(Brush.radialGradient(listOf(Color(0x00000000), Color(0x99000000)), Offset(cx0, cy0), plateR), plateR, Offset(cx0, cy0))
            for (t in -22..22) {
                val ang = Math.toRadians(270.0 + t * 3.4)
                drawLine(
                    Color(0xAA9AA0A6),
                    Offset(cx0 + ((plateR - 7 * d) * Math.cos(ang)).toFloat(), cy0 + ((plateR - 7 * d) * Math.sin(ang)).toFloat()),
                    Offset(cx0 + ((plateR - 1 * d) * Math.cos(ang)).toFloat(), cy0 + ((plateR - 1 * d) * Math.sin(ang)).toFloat()),
                    strokeWidth = 1.5f * d
                )
            }
            for (a in listOf(-26.0, 0.0, 26.0)) {
                val ang = Math.toRadians(270.0 + a)
                val sp = Offset(cx0 + ((plateR - 16 * d) * Math.cos(ang)).toFloat(), cy0 + ((plateR - 16 * d) * Math.sin(ang)).toFloat())
                drawCircle(Color(0xFF0E0C0B), 3.2f * d, sp)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFEDEFF0), Color(0xFF6D7378)), Offset(sp.x - 0.7f * d, sp.y - 0.7f * d), 2.8f * d), 2.5f * d, sp)
                drawLine(Color(0xFF2B2E31), Offset(sp.x - 1.8f * d, sp.y + 0.8f * d), Offset(sp.x + 1.8f * d, sp.y - 0.8f * d), strokeWidth = 0.8f * d)
            }

            // Typebar fan: steel arms from the basket up to the type guide. The arm for the typed key swings up.
            val tipY = (RIBBON_TOP + RIBBON_H + 1) * d
            for (i in -5..5) {
                val idx = i + 5
                val lift = if (idx == armIndex) strike.value * 5 * d else 0f
                val from = Offset(cx0 + i * 3f * d, (MACHINE_DESIGN_H + 6) * d)
                val to = Offset(cx0 + i * 7.5f * d, tipY - lift)
                drawLine(Color(0xFF0B0A09), from, to, strokeWidth = 2.3f * d, cap = StrokeCap.Round)
                drawLine(Color(0xFFB9BEC4), from, to, strokeWidth = 1.2f * d, cap = StrokeCap.Round)
                drawCircle(Color(0xFFD8DCDF), 1.5f * d, to)
            }

            // Fabric ribbon on two spools: black upper half, red lower half, woven texture, feeding as you type.
            val spoolL = 24 * d
            val spoolR = w - 24 * d
            val feed = if (reduceMotion) 0f else (charCount % 40) * 0.35f * d
            val rw = spoolR - spoolL + 2 * feed
            drawRect(ribbonBlack, Offset(spoolL - feed, RIBBON_TOP * d), Size(rw, RIBBON_H / 2 * d))
            drawRect(ribbonRed, Offset(spoolL - feed, (RIBBON_TOP + RIBBON_H / 2) * d), Size(rw, RIBBON_H / 2 * d))
            drawRect(weaveBrush, Offset(spoolL - feed, RIBBON_TOP * d), Size(rw, RIBBON_H * d), blendMode = BlendMode.Multiply)
            drawRect(Brush.verticalGradient(listOf(Color(0x44FFFFFF), Color(0x00FFFFFF), Color(0x66000000)), RIBBON_TOP * d, (RIBBON_TOP + RIBBON_H) * d), Offset(spoolL - feed, RIBBON_TOP * d), Size(rw, RIBBON_H * d))
            for (sx in listOf(spoolL, spoolR)) {
                val c = Offset(sx, (RIBBON_TOP + RIBBON_H / 2) * d)
                drawCircle(Color(0xFF0B0908), 10 * d, c)
                drawCircle(steelBrush, 8 * d, c)
                drawCircle(Brush.radialGradient(listOf(Color(0x55FFFFFF), Color(0x66000000)), c, 8 * d), 8 * d, c)
                drawCircle(black, 2.2f * d, c)
                for (k in 0..2) {
                    val a = Math.toRadians((spoolTurn + k * 120f).toDouble())
                    drawLine(black, c, Offset(c.x + (6.5f * d * Math.cos(a)).toFloat(), c.y + (6.5f * d * Math.sin(a)).toFloat()), strokeWidth = 1.6f * d)
                }
            }
            // Type guide fork above the ribbon centre.
            val gy = (RIBBON_TOP - 4) * d
            drawLine(Color(0xFFCFD3D6), Offset(cx0 - 5 * d, gy), Offset(cx0, gy + 7 * d), strokeWidth = 1.8f * d)
            drawLine(Color(0xFFCFD3D6), Offset(cx0 + 5 * d, gy), Offset(cx0, gy + 7 * d), strokeWidth = 1.8f * d)

            // Gear (bottom right): teeth turn with every typed character.
            val gc = Offset(w - 22 * d, 54 * d)
            val gr = 10 * d
            for (i in 0 until 12) {
                val ang = Math.toRadians((spoolTurn * 0.6f + i * 30f).toDouble())
                drawCircle(Color(0xFF6D7278), 2.6f * d, Offset(gc.x + Math.cos(ang).toFloat() * gr, gc.y + Math.sin(ang).toFloat() * gr))
            }
            drawCircle(steelBrush, gr - 1.2f * d, gc)
            drawCircle(Color(0xFF2C2F32), gr * 0.42f, gc)
            drawCircle(Color(0xFFB9BEC4), gr * 0.16f, gc)
        }
    }
}
