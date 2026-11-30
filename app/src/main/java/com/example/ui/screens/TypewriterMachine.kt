package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

private val KEY_ROWS = listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

// Design space: the machine is laid out for a 124dp tall canvas and scaled to the height given.
// These row/key metrics are shared by the drawing below.
private const val MACHINE_TOP = 8f        // platen/roller top
private const val BODY_TOP = 26f          // dark body starts
private const val RIBBON_TOP = 31f        // ink ribbon band
private const val KEY_TOP = 52f           // first key row centre
private const val KEY_ROW_GAP = 18f
private const val KEY_R = 8f              // chrome ring radius
private const val SPACE_TOP = 115f

/** One machine key: what it types (\b backspace, \n return) and where its centre is, in design units. */
internal class MachineKey(val label: String, val text: String, val cx: Float, val cy: Float, val index: Int)

/**
 * Key layout shared by drawing and touch handling. [w] is the machine width in design units (the
 * 124-unit-tall space) and [d] the density factor the drawing multiplies by. Letters keep flat indexes
 * 0..35, then backspace 36, return 37, comma 38, period 39; the space bar is handled separately (index 100).
 */
internal fun machineKeyLayout(w: Float, d: Float): List<MachineKey> {
    val out = ArrayList<MachineKey>()
    val span = (w - 36 * d) / 10f
    var flat = 0
    for ((r, row) in KEY_ROWS.withIndex()) {
        val n = row.length
        val startX = (w - span * n) / 2f + span / 2f
        for (i in 0 until n) {
            out += MachineKey(row[i].toString(), row[i].toString().lowercase(), startX + i * span, (KEY_TOP + r * KEY_ROW_GAP) * d, flat)
            flat++
        }
    }
    val r3 = (KEY_TOP + 3 * KEY_ROW_GAP) * d
    val r2 = (KEY_TOP + 2 * KEY_ROW_GAP) * d
    val lastRowEnd = (w - span * 7) / 2f + span / 2f + 7 * span
    out += MachineKey("\u232B", "\b", lastRowEnd + span * 0.1f, r3, 36)
    val row2End = (w - span * 9) / 2f + span / 2f + 9 * span
    out += MachineKey("\u21B5", "\n", row2End + span * 0.1f, r2, 37)
    val startRow3 = (w - span * 7) / 2f + span / 2f
    val sb = machineSpaceBar(w, d)
    out += MachineKey(",", ",", sb[0] - span * 0.75f, sb[1] + 4 * d, 38)
    out += MachineKey(".", ".", sb[0] + sb[2] + span * 0.75f, sb[1] + 4 * d, 39)
    return out
}

/** Space bar rectangle (left, top, width, height) in design units. */
internal fun machineSpaceBar(w: Float, d: Float) = floatArrayOf(w * 0.28f, SPACE_TOP * d, w * 0.44f, 8 * d)

/**
 * A drawn vintage typewriter (vector, no image asset) that sits under the typewriter paper, styled
 * after the reference clip JR sent: dark metal body, a platen with end knobs that slides left as the
 * line grows, a red/black ink ribbon on two spools that turn as you type, a fan of typebars, and
 * round chrome-ringed keys with letters. Each typed character presses the matching key, a new line
 * swings the return lever and snaps the carriage back with a bounce. With "remove animations" on,
 * the machine is drawn still. It is decoration only: the real text field is the paper above it.
 */
@Composable
fun TypewriterMachineView(
    charCount: Int,
    lastChar: Char,
    lineCount: Int,
    column: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 124.dp,
    // When set, the machine's own keys are the input: taps are mapped to keys and reported here.
    onKey: ((String) -> Unit)? = null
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

    LaunchedEffect(pressedKey) { if (pressedKey >= 0 && !reduceMotion) { press.snapTo(1f); press.animateTo(0f, tween(durationMillis = 110)) } }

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
    // The ribbon feeds a little with every keystroke and its spools turn.
    val spoolTurn by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else charCount * 24f,
        animationSpec = tween(durationMillis = 120),
        label = "MachineSpool"
    )

    val body = Color(0xFF2B2420)
    val bodyDark = Color(0xFF1D1815)
    val bodyLight = Color(0xFF3D332C)
    val metal = Color(0xFFCFC8B5)
    val black = Color(0xFF14100D)
    val chrome = Color(0xFFB9BEC4)
    val keyFace = Color(0xFF1A1512)
    val keyLetter = Color(0xFFEDE4D3)
    val ribbonBlack = Color(0xFF191214)
    val ribbonRed = Color(0xFF8E1F1F)
    // Cached speckle tile for the worn-metal grain (generated once, deterministic, no asset file).
    val grain = remember {
        val n = 96
        val px = IntArray(n * n)
        val rnd = java.util.Random(11)
        for (i in px.indices) {
            val v = rnd.nextInt(256)
            val a = if (rnd.nextInt(9) == 0) 70 else 22
            px[i] = (a shl 24) or (v shl 16) or (v shl 8) or v
        }
        android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val grainBrush = remember { ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated)) }
    // Test hook: a tapped key dips just like a typed one.
    fun tapKey(idx: Int) { pressedKey = idx }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("typewriter_machine")
            .then(
                if (onKey == null) Modifier else Modifier.pointerInput(onKey) {
                    detectTapGestures { pos ->
                        val d0 = density
                        val sc0 = size.height / (124 * d0)
                        val wd = size.width / sc0
                        val x = pos.x / sc0
                        val y = pos.y / sc0
                        val keys = machineKeyLayout(wd, d0)
                        val reach = ((wd - 36 * d0) / 10f) * 0.62f
                        val hit = keys.minByOrNull { (it.cx - x) * (it.cx - x) + (it.cy - y) * (it.cy - y) }
                        val sp = machineSpaceBar(wd, d0)
                        if (x in sp[0]..(sp[0] + sp[2]) && y >= sp[1] - 4 * d0) { tapKey(100); onKey(" ") }
                        else if (hit != null && (hit.cx - x) * (hit.cx - x) + (hit.cy - y) * (hit.cy - y) <= reach * reach) { tapKey(hit.index); onKey(hit.text) }
                    }
                }
            )
            .clearAndSetSemantics { }
    ) {
        val d = density
        val sc = size.height / (124 * d)
        scale(sc, sc, pivot = Offset.Zero) {
        val w = size.width / sc

        // Dark metal body with a worn top edge and corner screws.
        // Soft shadow where the sheet meets the machine, then the body with a vertical sheen and metal grain.
        drawRect(Brush.verticalGradient(listOf(Color(0x00000000), Color(0x55000000)), 0f, (BODY_TOP + 2) * d), Offset(0f, 0f), Size(w, (BODY_TOP + 2) * d))
        drawRoundRect(Brush.verticalGradient(listOf(bodyLight, body, bodyDark), BODY_TOP * d, 124 * d), Offset(4 * d, BODY_TOP * d), Size(w - 8 * d, 124 * d - BODY_TOP * d), CornerRadius(12 * d))
        drawRoundRect(grainBrush, Offset(4 * d, BODY_TOP * d), Size(w - 8 * d, 124 * d - BODY_TOP * d), CornerRadius(12 * d), alpha = 0.55f)
        drawRoundRect(bodyLight, Offset(4 * d, BODY_TOP * d), Size(w - 8 * d, 6 * d), CornerRadius(3 * d))
        drawRoundRect(bodyDark, Offset(4 * d, 116 * d), Size(w - 8 * d, 8 * d), CornerRadius(4 * d))
        for (sx in listOf(12 * d, w - 12 * d)) {
            drawCircle(bodyDark, 3.6f * d, Offset(sx, 33 * d))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE6E8EA), Color(0xFF7D8388)), Offset(sx - 0.8f * d, 32.2f * d), 3f * d), 2.9f * d, Offset(sx, 33 * d))
            drawLine(Color(0xFF2B2E31), Offset(sx - 2 * d, 34 * d), Offset(sx + 2 * d, 32 * d), strokeWidth = 0.9f * d)
        }

        // Carriage: platen roller + end knobs slide together as the line grows.
        val shift = carriage * d
        drawRoundRect(black, Offset(14 * d + shift, MACHINE_TOP * d), Size(w - 28 * d, 11 * d), CornerRadius(5 * d))
        drawRoundRect(metal, Offset(30 * d + shift, (MACHINE_TOP + 3) * d), Size(w - 60 * d, 2.5f * d), CornerRadius(1.5f * d))
        for (side in 0..1) {
            val cx = (if (side == 0) 12 * d else w - 12 * d) + shift
            val cy = (MACHINE_TOP + 5.5f) * d
            drawCircle(black, 9 * d, Offset(cx, cy))
            drawCircle(Color(0xFF3A3A3A), 5.5f * d, Offset(cx, cy))
            val a = Math.toRadians(knobTurn.toDouble())
            drawLine(
                Color(0xFFBDB7A5),
                Offset(cx, cy),
                Offset(cx + (6.5f * d * Math.cos(a)).toFloat(), cy + (6.5f * d * Math.sin(a)).toFloat()),
                strokeWidth = 1.5f * d,
                cap = StrokeCap.Round
            )
        }
        // Carriage return lever (left): swings when a new line starts.
        val la = Math.toRadians((200.0 - 55.0 * lever.value))
        val lx = 12 * d + shift
        drawLine(
            black,
            Offset(lx, (MACHINE_TOP + 2) * d),
            Offset(lx + (22 * d * Math.cos(la)).toFloat(), (MACHINE_TOP + 2) * d + (22 * d * Math.sin(la)).toFloat()),
            strokeWidth = 3 * d,
            cap = StrokeCap.Round
        )

        // Metal gear on the right of the body: teeth turn with every typed character.
        run {
            val gc = Offset(w - 13 * d, 112 * d)
            val gr = 8 * d
            val teeth = 12
            for (i in 0 until teeth) {
                val ang = Math.toRadians((spoolTurn * 0.6f + i * 360f / teeth).toDouble())
                val cx = gc.x + Math.cos(ang).toFloat() * gr
                val cy = gc.y + Math.sin(ang).toFloat() * gr
                drawCircle(Color(0xFF6D7278), 2.6f * d, Offset(cx, cy))
            }
            drawCircle(Color(0xFF8E959B), gr - 1.5f * d, gc)
            drawCircle(Color(0xFF3B3F43), gr * 0.45f, gc)
            drawCircle(Color(0xFFB9BEC4), gr * 0.18f, gc)
        }
        // Typebar fan: thin metal arms from the basket to the ribbon point.
        val fanOrigin = Offset(w / 2f, 96 * d)
        for (i in -5..5) {
            drawLine(
                bodyLight,
                fanOrigin,
                Offset(w / 2f + i * 13 * d, (RIBBON_TOP + 12) * d),
                strokeWidth = 1.1f * d
            )
        }

        // Ink ribbon on two spools: black upper half, red lower half, feeding as you type.
        val spoolL = 26 * d
        val spoolR = w - 26 * d
        val feed = if (reduceMotion) 0f else (charCount % 40) * 0.35f * d
        drawRect(ribbonBlack, Offset(spoolL - feed, RIBBON_TOP * d), Size(spoolR - spoolL + 2 * feed, 5 * d))
        drawRect(ribbonRed, Offset(spoolL - feed, (RIBBON_TOP + 5) * d), Size(spoolR - spoolL + 2 * feed, 5 * d))
        drawRect(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x00FFFFFF), Color(0x44000000)), RIBBON_TOP * d, (RIBBON_TOP + 10) * d), Offset(spoolL - feed, RIBBON_TOP * d), Size(spoolR - spoolL + 2 * feed, 10 * d))
        for (sx in listOf(spoolL, spoolR)) {
            val cy = (RIBBON_TOP + 5) * d
            drawCircle(bodyDark, 7.5f * d, Offset(sx, cy))
            drawCircle(chrome, 5.5f * d, Offset(sx, cy))
            drawCircle(black, 2 * d, Offset(sx, cy))
            for (k in 0..2) {
                val a = Math.toRadians((spoolTurn + k * 120f).toDouble())
                drawLine(
                    black,
                    Offset(sx, cy),
                    Offset(sx + (5 * d * Math.cos(a)).toFloat(), cy + (5 * d * Math.sin(a)).toFloat()),
                    strokeWidth = 1.2f * d
                )
            }
        }
        // Type guide: small metal fork above the ribbon centre.
        val gy = (RIBBON_TOP - 4) * d
        drawLine(metal, Offset(w / 2f - 4 * d, gy), Offset(w / 2f, gy + 6 * d), strokeWidth = 1.5f * d)
        drawLine(metal, Offset(w / 2f + 4 * d, gy), Offset(w / 2f, gy + 6 * d), strokeWidth = 1.5f * d)

        // Typebar basket: a ring of radial teeth behind the keys (the metal segment in the reference).
        for (t in -14..14) {
            val ang = Math.toRadians(270.0 + t * 5.5)
            val cx0 = w / 2f; val cy0 = 112 * d
            drawLine(Color(0x55B9BEC4), Offset(cx0 + (52 * d * Math.cos(ang)).toFloat(), cy0 + (52 * d * Math.sin(ang)).toFloat()), Offset(cx0 + (58 * d * Math.cos(ang)).toFloat(), cy0 + (58 * d * Math.sin(ang)).toFloat()), strokeWidth = 1.4f * d)
        }
        // Round metal-ringed keys: ring gradient, domed face with a highlight, embossed letter. The pressed key dips.
        val letterPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.5f * d
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        // Key radius never exceeds what the key pitch allows, so keys do not overlap when the machine is scaled up.
        val kr = minOf(KEY_R * d, ((w - 36 * d) / 10f) * 0.47f)
        val ks = kr / (KEY_R * d)
        letterPaint.textSize = 8.5f * d * ks
        for (k in machineKeyLayout(w, d)) {
            val small = k.index == 38 || k.index == 39
            val kr = if (small) kr * 0.8f else kr
            val isPressed = pressedKey == k.index && press.value > 0f
            val dy = if (isPressed) 2.5f * d * press.value else 0f
            val cx = k.cx
            val cy = k.cy + dy
            drawCircle(Color(0x66000000), kr + 0.8f * d, Offset(cx + 0.6f * d, cy + 1.6f * d - dy))
            drawCircle(Brush.linearGradient(listOf(Color(0xFFF1F3F4), Color(0xFF8A9096), Color(0xFFC9CDD1)), Offset(cx - kr, cy - kr), Offset(cx + kr, cy + kr)), kr, Offset(cx, cy))
            val face = if (isPressed) Color(0xFF3E362E) else keyFace
            drawCircle(Brush.radialGradient(listOf(Color(0xFF4A4340), face, Color(0xFF0B0908)), Offset(cx - 2f * d, cy - 2.5f * d), kr * 0.85f), kr - 1.6f * d, Offset(cx, cy))
            drawIntoCanvas { cv ->
                letterPaint.color = android.graphics.Color.argb(160, 0, 0, 0)
                cv.nativeCanvas.drawText(k.label, cx, cy + 3.6f * d * ks, letterPaint)
                letterPaint.color = android.graphics.Color.argb(255, 237, 228, 211)
                cv.nativeCanvas.drawText(k.label, cx, cy + 3 * d * ks, letterPaint)
            }
        }
        // Space bar.
        val spacePressed = pressedKey == 100 && press.value > 0f
        val sy = SPACE_TOP * d + (if (spacePressed) 2.5f * d * press.value else 0f)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF1F3F4), Color(0xFF8A9096)), sy, sy + 8 * d), Offset(w * 0.28f, sy), Size(w * 0.44f, 8 * d), CornerRadius(4 * d))
        drawRoundRect(if (spacePressed) Color(0xFF3E362E) else keyFace, Offset(w * 0.28f + 1.5f * d, sy + 1.5f * d), Size(w * 0.44f - 3 * d, 5 * d), CornerRadius(3 * d))
        }
    }
}
