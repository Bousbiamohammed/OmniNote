package com.example.ui.canvas

import android.content.Context
import com.example.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private val PEN_COLORS = listOf(
    0 to "Auto ink",
    0xFFE53935.toInt() to "Red",
    0xFFFB8C00.toInt() to "Orange",
    0xFFFDD835.toInt() to "Yellow",
    0xFF43A047.toInt() to "Green",
    0xFF00897B.toInt() to "Teal",
    0xFF1E88E5.toInt() to "Blue",
    0xFF8E24AA.toInt() to "Purple",
    0xFFEC407A.toInt() to "Pink",
    0xFF6D4C41.toInt() to "Brown",
    0xFF757575.toInt() to "Gray",
    0xFF212121.toInt() to "Black",
    0xFF283593.toInt() to "Navy",
    0xFF29B6F6.toInt() to "Sky",
    0xFFC0CA33.toInt() to "Lime",
    0xFF8D1D2E.toInt() to "Maroon",
    0xFFFFFFFF.toInt() to "White"
)
private val PEN_WIDTHS = listOf(
    0.0025f to "Fine", 0.004f to "Thin", 0.009f to "Medium", 0.018f to "Thick", 0.03f to "Jumbo"
)

/** The tool decides how a new stroke looks: the marker is wide and translucent, the pencil fine and soft. */
internal fun strokeParams(tool: InkTool, width: Float): Pair<Float, Float> = when (tool) {
    InkTool.PEN -> width to 1f
    InkTool.INK -> (width * 1.6f) to 1f
    InkTool.MARKER -> (width * 2.4f) to 0.45f
    InkTool.PENCIL -> (width * 0.6f) to 0.7f
    InkTool.BRUSH -> (width * 2.0f) to 1f
    InkTool.HIGHLIGHTER -> (width * 4.0f) to 0.35f
}

private fun dist(a: Offset, b: Offset): Float {
    val dx = a.x - b.x
    val dy = a.y - b.y
    return sqrt(dx * dx + dy * dy)
}

/**
 * Counts sharp direction changes along the polyline. A hand-drawn circle turns steadily, so its
 * accumulated turn crosses the threshold about seven times; a rectangle turns only at its corners.
 */
private fun countCorners(pts: List<Offset>): Int {
    var corners = 0
    var accAngle = 0f
    var prevDir = Float.NaN
    val step = max(1, pts.size / 60)
    var i = 0
    while (i + step < pts.size) {
        val a = pts[i]
        val b = pts[(i + step).coerceAtMost(pts.size - 1)]
        val dir = atan2(b.y - a.y, b.x - a.x)
        if (!prevDir.isNaN()) {
            var d = dir - prevDir
            while (d > PI.toFloat()) d -= (2 * PI).toFloat()
            while (d < -PI.toFloat()) d += (2 * PI).toFloat()
            accAngle += d
            if (abs(accAngle) > 0.9f) {
                corners++
                accAngle = 0f
            }
        }
        prevDir = dir
        i += step
    }
    return corners
}

private fun toOffsets(f: List<Float>, w: Float): List<Offset> {
    val o = ArrayList<Offset>(f.size / 2)
    var i = 0
    while (i + 1 < f.size) { o.add(Offset(f[i] * w, f[i + 1] * w)); i += 2 }
    return o
}

private fun pathOf(p: List<Offset>): Path {
    val path = Path()
    p.forEachIndexed { i, o -> if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
    return path
}

/**
 * Draws one stroke the way its pen would look on paper. The fountain pen and the brush change
 * width along the stroke (fast strokes get thinner, the ends taper), the pencil is grainy, the
 * highlighter is wide and see-through. Width changes come from the spacing of the saved points,
 * so nothing extra is stored and old drawings open as before.
 */
private fun DrawScope.drawInk(tool: InkTool, color: Color, alpha: Float, wPx: Float, p: List<Offset>) {
    if (p.isEmpty()) return
    val c = color.copy(alpha = alpha)
    if (p.size == 1) { drawCircle(c, wPx / 2f, p[0]); return }
    when (tool) {
        InkTool.INK, InkTool.BRUSH -> {
            val brush = tool == InkTool.BRUSH
            val n = p.size
            var w = wPx
            for (i in 1 until n) {
                val d = dist(p[i - 1], p[i])
                val speed = (d / (wPx * 2.5f)).coerceIn(0f, 1.6f)
                val target = if (brush) (1.5f - speed * 0.9f).coerceAtLeast(0.35f) else (1.2f - speed * 0.5f).coerceAtLeast(0.55f)
                val edge = minOf(i, n - 1 - i).coerceAtMost(8) / 8f
                val taper = if (brush) 0.25f + 0.75f * edge else 0.6f + 0.4f * edge
                w = w * 0.75f + wPx * target * taper * 0.25f
                drawLine(c, p[i - 1], p[i], strokeWidth = w, cap = StrokeCap.Round)
            }
        }
        InkTool.PENCIL -> {
            drawPath(pathOf(p), color.copy(alpha = alpha * 0.55f), style = Stroke(width = wPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val jit = wPx * 0.35f
            val q = p.mapIndexed { i, o -> Offset(o.x + (((i * 37) % 7) - 3) / 3f * jit, o.y + (((i * 53) % 5) - 2) / 2f * jit) }
            drawPath(pathOf(q), color.copy(alpha = alpha * 0.35f), style = Stroke(width = wPx * 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        else -> drawPath(
            pathOf(p), c,
            style = Stroke(
                width = wPx,
                cap = if (tool == InkTool.MARKER || tool == InkTool.HIGHLIGHTER) StrokeCap.Square else StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/**
 * Tries to read the stroke as a simple shape. Returns the snapped points in pixel space, or null
 * when the stroke does not look like a line or a closed shape and should stay freehand.
 */
private fun snapStroke(pts: List<Offset>, strict: Boolean = false): List<Offset>? {
    if (pts.size < 6) return null
    val first = pts.first()
    val last = pts.last()
    var length = 0f
    for (i in 1 until pts.size) length += dist(pts[i - 1], pts[i])
    if (length < 48f) return null
    val endGap = dist(first, last)
    if (endGap > length * 0.5f) {
        // Open stroke: a line when every point stays close to the segment between the ends.
        var maxDev = 0f
        val segLen = endGap.coerceAtLeast(1f)
        for (p in pts) {
            val d = abs((last.x - first.x) * (first.y - p.y) - (first.x - p.x) * (last.y - first.y)) / segLen
            if (d > maxDev) maxDev = d
        }
        return if (maxDev < length * 0.045f && (!strict || length >= 120f)) listOf(first, last) else null
    }
    // Closed stroke: a few sharp corners mean a rectangle; a steady turn means an ellipse.
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (p in pts) {
        minX = min(minX, p.x)
        minY = min(minY, p.y)
        maxX = max(maxX, p.x)
        maxY = max(maxY, p.y)
    }
    if (maxX - minX < 24f && maxY - minY < 24f) return null
    val corners = countCorners(pts)
    if (strict) {
        // On lifting the finger only clear lines, circles and rectangles snap; anything else stays as drawn.
        if (endGap > length * 0.25f) return null
        val w0 = maxX - minX
        val h0 = maxY - minY
        var edgeSum = 0f
        for (p in pts) edgeSum += min(min(abs(p.x - minX), abs(p.x - maxX)), min(abs(p.y - minY), abs(p.y - maxY)))
        val rectLike = edgeSum / pts.size / max(w0, h0) < 0.07f
        val ecx = (minX + maxX) / 2f
        val ecy = (minY + maxY) / 2f
        val erx = w0 / 2f
        val ery = h0 / 2f
        var ellipseLike = false
        if (erx > 1f && ery > 1f) {
            var sum = 0f
            var sum2 = 0f
            for (p in pts) {
                val nx = (p.x - ecx) / erx
                val ny = (p.y - ecy) / ery
                val rr = sqrt(nx * nx + ny * ny)
                sum += rr
                sum2 += rr * rr
            }
            val mean = sum / pts.size
            val variance = sum2 / pts.size - mean * mean
            ellipseLike = sqrt(max(variance, 0f)) < 0.12f && mean in 0.85f..1.15f
        }
        val asRect = corners in 3..6 && rectLike
        if (!asRect && !ellipseLike) return null
        if (!asRect) {
            return (0..48).map { i ->
                val a = (i / 48.0 * 2 * PI).toFloat()
                Offset(ecx + erx * cos(a), ecy + ery * sin(a))
            }
        }
    }
    return if (corners in 3..6) {
        listOf(
            Offset(minX, minY),
            Offset(maxX, minY),
            Offset(maxX, maxY),
            Offset(minX, maxY),
            Offset(minX, minY)
        )
    } else {
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val rx = (maxX - minX) / 2f
        val ry = (maxY - minY) / 2f
        (0..48).map { i ->
            val a = (i / 48.0 * 2 * PI).toFloat()
            Offset(cx + rx * cos(a), cy + ry * sin(a))
        }
    }
}

/**
 * Freehand drawing and handwriting with finger or stylus. Strokes are saved after every stroke, so
 * the page can be closed and reopened and every stroke is still editable (undo, erase, clear).
 * Holding still for a moment after drawing snaps a line, circle or square into a neat shape.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawingScreen(
    initialJson: String,
    onSave: (String) -> Unit,
    onClose: (isEmpty: Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val strokes = remember { mutableStateListOf<InkStroke>().apply { addAll(DrawingCodec.decode(initialJson)) } }
    val redo = remember { mutableStateListOf<InkStroke>() }
    val live = remember { mutableStateListOf<Offset>() }
    var penColor by remember { mutableStateOf(0) }
    var penWidth by remember { mutableStateOf(PEN_WIDTHS[2].first) }
    var tool by remember { mutableStateOf(InkTool.INK) }
    var eraser by remember { mutableStateOf(false) }
    var widthPx by remember { mutableStateOf(1f) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var colorsOpen by remember { mutableStateOf(true) }
    var moveMode by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(1f) }
    var panOff by remember { mutableStateOf(Offset.Zero) }
    var customOpen by remember { mutableStateOf(false) }
    var widthsOpen by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.onSurface
    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("omninote_drawing", Context.MODE_PRIVATE) }
    var autoShapes by remember { mutableStateOf(prefs.getBoolean("auto_shapes", true)) }
    var showSnapHint by remember { mutableStateOf(!prefs.getBoolean("snap_hint_seen", false)) }
    fun hintSeen() {
        prefs.edit().putBoolean("snap_hint_seen", true).apply()
        showSnapHint = false
    }

    fun persist() = onSave(DrawingCodec.encode(strokes.toList()))
    fun finish() {
        persist()
        onClose(strokes.isEmpty())
    }
    BackHandler(enabled = true) { finish() }

    fun commitPoints(pts: List<Offset>) {
        val out = ArrayList<Float>(pts.size * 2)
        for (o in pts) {
            out.add(o.x / widthPx)
            out.add(o.y / widthPx)
        }
        val (w, a) = strokeParams(tool, penWidth)
        strokes.add(InkStroke(penColor, w, out, tool, a))
        redo.clear()
        persist()
    }

    fun eraseAt(p: Offset) {
        val r = 0.03f
        val hit = strokes.filter { s ->
            var i = 0
            var near = false
            while (i + 1 < s.points.size) {
                val dx = s.points[i] - p.x / widthPx
                val dy = s.points[i + 1] - p.y / widthPx
                if (dx * dx + dy * dy < r * r) {
                    near = true
                    break
                }
                i += 2
            }
            near
        }
        if (hit.isNotEmpty()) strokes.removeAll(hit.toSet())
    }

    Scaffold(
        topBar = {
            if (!fullscreen) {
                TopAppBar(
                    title = { Text(tr("Drawing")) },
                    navigationIcon = {
                        IconButton(onClick = { finish() }, modifier = Modifier.testTag("drawing_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                if (strokes.isNotEmpty()) {
                                    redo.add(strokes.removeAt(strokes.lastIndex)); persist()
                                }
                            },
                            enabled = strokes.isNotEmpty(),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("drawing_undo")
                        ) { Text(tr("Undo")) }
                        TextButton(
                            onClick = {
                                if (redo.isNotEmpty()) {
                                    strokes.add(redo.removeAt(redo.lastIndex)); persist()
                                }
                            },
                            enabled = redo.isNotEmpty(),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("drawing_redo")
                        ) { Text(tr("Redo")) }
                        TextButton(
                            onClick = { fullscreen = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("drawing_fullscreen")
                        ) { Text(tr("Full screen")) }
                        Box {
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("drawing_menu")) {
                                Icon(Icons.Default.MoreVert, contentDescription = tr("More actions"))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(tr("Clear page")) },
                                    onClick = {
                                        menuOpen = false
                                        if (strokes.isNotEmpty()) {
                                            redo.clear(); redo.addAll(strokes.reversed()); strokes.clear(); persist()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(tr("Delete drawing")) },
                                    onClick = { menuOpen = false; confirmDelete = true }
                                )
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!fullscreen) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToolChip(tr("Pencil"), selected = !eraser && !moveMode && tool == InkTool.PENCIL, tag = "tool_pencil") { tool = InkTool.PENCIL; eraser = false; moveMode = false }
                        ToolChip(tr("Ballpoint"), selected = !eraser && !moveMode && tool == InkTool.PEN, tag = "tool_pen") { tool = InkTool.PEN; eraser = false; moveMode = false }
                        ToolChip(tr("Ink pen"), selected = !eraser && !moveMode && tool == InkTool.INK, tag = "tool_ink") { tool = InkTool.INK; eraser = false; moveMode = false }
                        ToolChip(tr("Brush"), selected = !eraser && !moveMode && tool == InkTool.BRUSH, tag = "tool_brush") { tool = InkTool.BRUSH; eraser = false; moveMode = false }
                        ToolChip(tr("Marker"), selected = !eraser && !moveMode && tool == InkTool.MARKER, tag = "tool_marker") { tool = InkTool.MARKER; eraser = false; moveMode = false }
                        ToolChip(tr("Highlighter"), selected = !eraser && !moveMode && tool == InkTool.HIGHLIGHTER, tag = "tool_highlighter") { tool = InkTool.HIGHLIGHTER; eraser = false; moveMode = false }
                        ToolChip(tr("Eraser"), selected = eraser && !moveMode, tag = "tool_eraser") { eraser = true; moveMode = false }
                        ToolChip(tr("Move"), selected = moveMode, tag = "tool_move") { moveMode = !moveMode; if (moveMode) eraser = false }
                        ToolChip(tr("Auto shapes"), selected = autoShapes, tag = "auto_shapes") { autoShapes = !autoShapes; prefs.edit().putBoolean("auto_shapes", autoShapes).apply() }
                        ToolChip(tr("Reset view"), selected = false, enabled = zoom != 1f || panOff != Offset.Zero, tag = "view_reset") { zoom = 1f; panOff = Offset.Zero }
                        // The colour dot shows the ink in use and opens the palette row.
                        val shown = if (penColor == 0) ink else Color(penColor)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { colorsOpen = !colorsOpen; eraser = false; moveMode = false }
                                .semantics { contentDescription = tr("Choose colour") }
                                .testTag("color_dot_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (colorsOpen) 30.dp else 24.dp)
                                    .clip(CircleShape)
                                    .background(shown)
                                    .border(
                                        if (colorsOpen) 2.dp else 1.dp,
                                        if (colorsOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        CircleShape
                                    )
                            )
                        }
                        ToolChip(tr("Size"), selected = widthsOpen, tag = "size_toggle") { widthsOpen = !widthsOpen; eraser = false; moveMode = false }
                    }
                    if (colorsOpen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { customOpen = true }
                                    .semantics { contentDescription = tr("Custom colour") }
                                    .testTag("pen_color_custom"),
                                contentAlignment = Alignment.Center
                            ) { Text("+", fontSize = 22.sp) }
                            PEN_COLORS.forEach { (c, name) ->
                                val shown = if (c == 0) ink else Color(c)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { penColor = c; eraser = false; moveMode = false }
                                        .semantics { contentDescription = tr("Pen colour $name") }
                                        .testTag("pen_color_$name"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (!eraser && penColor == c) 30.dp else 22.dp)
                                            .clip(CircleShape)
                                            .background(shown)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                    if (widthsOpen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PEN_WIDTHS.forEach { (w, name) ->
                                ToolChip(tr(name), selected = !eraser && penWidth == w) { penWidth = w; eraser = false; moveMode = false }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("drawing_canvas")
                    .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(eraser, penColor, penWidth, tool, moveMode, autoShapes) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            fun toPage(o: Offset) = Offset((o.x - panOff.x) / zoom, (o.y - panOff.y) / zoom)
                            live.clear()
                            if (!moveMode) live.add(toPage(down.position))
                            down.consume()
                            // Two fingers (or the Move tool) pan and zoom the page instead of drawing.
                            var transforming = moveMode
                            var finished = false
                            while (!finished) {
                                val event = if (transforming) awaitPointerEvent() else withTimeoutOrNull(1200) { awaitPointerEvent() }
                                if (event == null) {
                                    // Held still: snap the stroke into a neat shape when it looks
                                    // like one, then end the stroke.
                                    if (!eraser && live.size >= 2) {
                                        val snapped = if (live.size >= 6) snapStroke(live) else null
                                        commitPoints(snapped ?: live.toList())
                                    }
                                    live.clear()
                                    if (eraser) persist()
                                    var up = false
                                    while (!up) {
                                        val ev = awaitPointerEvent()
                                        ev.changes.forEach { it.consume() }
                                        if (ev.changes.none { it.pressed }) up = true
                                    }
                                    finished = true
                                } else {
                                    val pressed = event.changes.count { it.pressed }
                                    if (pressed == 0) {
                                        if (!transforming) {
                                            if (eraser) {
                                                persist()
                                            } else if (live.size >= 2) {
                                                val snapped = if (autoShapes && live.size >= 6) snapStroke(live, true) else null
                                                commitPoints(snapped ?: live.toList())
                                            }
                                        }
                                        live.clear()
                                        event.changes.forEach { it.consume() }
                                        finished = true
                                    } else if (pressed >= 2 || moveMode) {
                                        if (!transforming) { live.clear(); transforming = true }
                                        val z = event.calculateZoom()
                                        val pd = event.calculatePan()
                                        val c = event.calculateCentroid(useCurrent = true)
                                        val ns = (zoom * z).coerceIn(0.5f, 5f)
                                        if (c.x.isFinite() && c.y.isFinite()) {
                                            panOff = Offset(
                                                c.x - (c.x - panOff.x) * ns / zoom + pd.x,
                                                c.y - (c.y - panOff.y) * ns / zoom + pd.y
                                            )
                                            zoom = ns
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (transforming) {
                                        event.changes.forEach { it.consume() }
                                    } else {
                                        val change = event.changes.first()
                                        if (change.positionChanged()) {
                                            change.consume()
                                            val pg = toPage(change.position)
                                            live.add(pg)
                                            if (eraser) eraseAt(pg)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .semantics { contentDescription = tr("Drawing page") }
            ) {
                fun colorOf(c: Int) = if (c == 0) ink else Color(c)
                val gap = 28.dp.toPx()
                val r = 1.1.dp.toPx() / zoom
                withTransform({
                    translate(panOff.x, panOff.y)
                    scale(zoom, zoom, Offset.Zero)
                }) {
                    // Dotted paper: a light dot grid drawn under the strokes, never saved with them.
                    val x0 = kotlin.math.floor(-panOff.x / zoom / gap) * gap
                    val x1 = (size.width - panOff.x) / zoom
                    val y0 = kotlin.math.floor(-panOff.y / zoom / gap) * gap
                    val y1 = (size.height - panOff.y) / zoom
                    var yy = y0
                    while (yy <= y1) {
                        var xx = x0
                        while (xx <= x1) {
                            drawCircle(dotColor, r, Offset(xx, yy))
                            xx += gap
                        }
                        yy += gap
                    }
                    for (s in strokes) drawInk(s.tool, colorOf(s.color), s.alpha, s.width * size.width, toOffsets(s.points, size.width))
                    if (!eraser && !moveMode && live.size >= 2) {
                        val (w, a) = strokeParams(tool, penWidth)
                        drawInk(tool, colorOf(penColor), a, w * size.width, live.toList())
                    }
                }
            }
            if (strokes.isEmpty() && live.isEmpty() && !showSnapHint) {
                Text(
                    tr("Draw or write here with your finger or a stylus"),
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (fullscreen) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .testTag("drawing_exit_fullscreen"),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    TextButton(onClick = { fullscreen = false }) { Text(tr("Exit full screen")) }
                }
            }
        }
    }

    if (customOpen) {
        var cr by remember { mutableStateOf(0.2f) }
        var cg by remember { mutableStateOf(0.4f) }
        var cb by remember { mutableStateOf(0.8f) }
        AlertDialog(
            onDismissRequest = { customOpen = false },
            title = { Text(tr("Custom colour")) },
            text = {
                Column {
                    Box(modifier = Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(cr, cg, cb)))
                    Text(tr("Red")); Slider(value = cr, onValueChange = { cr = it })
                    Text(tr("Green")); Slider(value = cg, onValueChange = { cg = it })
                    Text(tr("Blue")); Slider(value = cb, onValueChange = { cb = it })
                }
            },
            confirmButton = {
                TextButton(onClick = { penColor = Color(cr, cg, cb).toArgb(); eraser = false; moveMode = false; customOpen = false }, modifier = Modifier.testTag("custom_color_use")) { Text(tr("Use")) }
            },
            dismissButton = { TextButton(onClick = { customOpen = false }) { Text(tr("Cancel")) } }
        )
    }

    if (showSnapHint) {
        AlertDialog(
            onDismissRequest = { hintSeen() },
            title = { Text(tr("Shape snapping")) },
            text = { Text(tr("Draw a line, circle or rectangle and lift your finger: it snaps into a neat shape. Turn this off with the Auto shapes button. Use two fingers to move and zoom the page.")) },
            confirmButton = {
                TextButton(onClick = { hintSeen() }, modifier = Modifier.testTag("snap_hint_ok")) { Text(tr("OK")) }
            },
            dismissButton = {
                TextButton(onClick = { hintSeen() }, modifier = Modifier.testTag("snap_hint_skip")) { Text(tr("Skip")) }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete this drawing?")) },
            text = { Text(tr("This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(tr("Delete")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel")) } }
        )
    }
}

@Composable
internal fun ToolChip(label: String, selected: Boolean, enabled: Boolean = true, tag: String = "", onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Text(
                tr(label),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}
