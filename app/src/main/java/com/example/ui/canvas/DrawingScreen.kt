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

/**
 * Tries to read the stroke as a simple shape. Returns the snapped points in pixel space, or null
 * when the stroke does not look like a line or a closed shape and should stay freehand.
 */
private fun snapStroke(pts: List<Offset>): List<Offset>? {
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
        return if (maxDev < length * 0.045f) listOf(first, last) else null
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
    var colorsOpen by remember { mutableStateOf(false) }
    var widthsOpen by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.onSurface
    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("omninote_drawing", Context.MODE_PRIVATE) }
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
                        ToolChip(tr("Pencil"), selected = !eraser && tool == InkTool.PENCIL, tag = "tool_pencil") { tool = InkTool.PENCIL; eraser = false }
                        ToolChip(tr("Ink pen"), selected = !eraser && tool == InkTool.INK, tag = "tool_ink") { tool = InkTool.INK; eraser = false }
                        ToolChip(tr("Marker"), selected = !eraser && tool == InkTool.MARKER, tag = "tool_marker") { tool = InkTool.MARKER; eraser = false }
                        ToolChip(tr("Eraser"), selected = eraser, tag = "tool_eraser") { eraser = true }
                        // The colour dot shows the ink in use and opens the palette row.
                        val shown = if (penColor == 0) ink else Color(penColor)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { colorsOpen = !colorsOpen; eraser = false }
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
                        ToolChip(tr("Size"), selected = widthsOpen, tag = "size_toggle") { widthsOpen = !widthsOpen; eraser = false }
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
                            PEN_COLORS.forEach { (c, name) ->
                                val shown = if (c == 0) ink else Color(c)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { penColor = c; eraser = false }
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
                                ToolChip(tr(name), selected = !eraser && penWidth == w) { penWidth = w; eraser = false }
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
                    .pointerInput(eraser, penColor, penWidth, tool) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            live.clear()
                            live.add(down.position)
                            down.consume()
                            var finished = false
                            while (!finished) {
                                val event = withTimeoutOrNull(1200) { awaitPointerEvent() }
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
                                    val change = event.changes.first()
                                    if (!change.pressed) {
                                        if (eraser) {
                                            persist()
                                        } else if (live.size >= 2) {
                                            commitPoints(live.toList())
                                        }
                                        live.clear()
                                        change.consume()
                                        finished = true
                                    } else if (change.positionChanged()) {
                                        change.consume()
                                        live.add(change.position)
                                        if (eraser) eraseAt(change.position)
                                    }
                                }
                            }
                        }
                    }
                    .semantics { contentDescription = tr("Drawing page") }
            ) {
                // Dotted paper: a light dot grid drawn under the strokes, never saved with them.
                val gap = 28.dp.toPx()
                val r = 1.1.dp.toPx()
                var yy = gap
                while (yy < size.height) {
                    var xx = gap
                    while (xx < size.width) {
                        drawCircle(dotColor, r, Offset(xx, yy))
                        xx += gap
                    }
                    yy += gap
                }
                fun colorOf(c: Int) = if (c == 0) ink else Color(c)
                fun render(s: InkStroke) {
                    val path = Path()
                    var i = 0
                    while (i + 1 < s.points.size) {
                        val x = s.points[i] * size.width
                        val y = s.points[i + 1] * size.width
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        i += 2
                    }
                    drawPath(
                        path,
                        colorOf(s.color).copy(alpha = s.alpha),
                        style = Stroke(
                            width = s.width * size.width,
                            cap = if (s.tool == InkTool.MARKER) StrokeCap.Square else StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
                for (s in strokes) render(s)
                if (!eraser && live.size >= 2) {
                    val (w, a) = strokeParams(tool, penWidth)
                    val path = Path()
                    live.forEachIndexed { idx, o -> if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                    drawPath(
                        path,
                        colorOf(penColor).copy(alpha = a),
                        style = Stroke(
                            width = w * size.width,
                            cap = if (tool == InkTool.MARKER) StrokeCap.Square else StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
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

    if (showSnapHint) {
        AlertDialog(
            onDismissRequest = { hintSeen() },
            title = { Text(tr("Shape snapping")) },
            text = { Text(tr("Draw a line, circle or square, then keep holding for a moment. Your stroke snaps into a neat shape.")) },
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
