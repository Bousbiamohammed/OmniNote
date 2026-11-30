package com.example.ui.canvas

import com.example.tr
import com.example.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    InkTool.MARKER -> (width * 2.4f) to 0.45f
    InkTool.PENCIL -> (width * 0.6f) to 0.7f
}

/**
 * Freehand drawing and handwriting with finger or stylus. Strokes are saved after every stroke, so
 * the page can be closed and reopened and every stroke is still editable (undo, erase, clear).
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
    var tool by remember { mutableStateOf(InkTool.PEN) }
    var eraser by remember { mutableStateOf(false) }
    var widthPx by remember { mutableStateOf(1f) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.onSurface

    fun persist() = onSave(DrawingCodec.encode(strokes.toList()))
    fun finish() {
        persist()
        onClose(strokes.isEmpty())
    }
    BackHandler(enabled = true) { finish() }

    Scaffold(
        topBar = {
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
        },
        bottomBar = {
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
                    ToolChip(tr("Pen"), selected = !eraser && tool == InkTool.PEN) { tool = InkTool.PEN; eraser = false }
                    ToolChip(tr("Marker"), selected = !eraser && tool == InkTool.MARKER) { tool = InkTool.MARKER; eraser = false }
                    ToolChip(tr("Pencil"), selected = !eraser && tool == InkTool.PENCIL) { tool = InkTool.PENCIL; eraser = false }
                    ToolChip(tr("Eraser"), selected = eraser) { eraser = true }
                }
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
                        detectDragGestures(
                            onDragStart = { start ->
                                live.clear()
                                live.add(start)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                live.add(change.position)
                                if (eraser) {
                                    val r = 0.03f
                                    val p = change.position
                                    val hit = strokes.filter { s ->
                                        var i = 0
                                        var near = false
                                        while (i + 1 < s.points.size) {
                                            val dx = s.points[i] - p.x / widthPx
                                            val dy = s.points[i + 1] - p.y / widthPx
                                            if (dx * dx + dy * dy < r * r) { near = true; break }
                                            i += 2
                                        }
                                        near
                                    }
                                    if (hit.isNotEmpty()) strokes.removeAll(hit.toSet())
                                }
                            },
                            onDragEnd = {
                                if (eraser) {
                                    persist()
                                } else if (live.size >= 2) {
                                    val pts = ArrayList<Float>(live.size * 2)
                                    for (o in live) { pts.add(o.x / widthPx); pts.add(o.y / widthPx) }
                                    val (w, a) = strokeParams(tool, penWidth)
                                    strokes.add(InkStroke(penColor, w, pts, tool, a))
                                    redo.clear()
                                    persist()
                                }
                                live.clear()
                            },
                            onDragCancel = { live.clear() }
                        )
                    }
                    .semantics { contentDescription = tr("Drawing page") }
            ) {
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
            if (strokes.isEmpty() && live.isEmpty()) {
                Text(
                    tr("Draw or write here with your finger or a stylus"),
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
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
internal fun ToolChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(enabled = enabled, onClick = onClick),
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
