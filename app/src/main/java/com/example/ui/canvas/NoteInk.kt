package com.example.ui.canvas

import com.example.tr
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Freehand ink on top of a text note: circles around phrases, underlines, arrows (JR's lavender
 * annotation reference). The strokes live in their own layer (the note_ink table, one row per
 * note) and reuse the drawing codec, so the text underneath stays plain editable text and the ink
 * can be undone, erased or cleared without touching it.
 *
 * Integration contract (the editor owns where these are placed; nothing here edits editor files):
 *   val ink = rememberNoteInkState(noteId, loadedJson, currentFingerprint) { json -> viewModel.saveNoteInk(noteId, json) }
 *   val tools = rememberNoteInkTools()
 *   Box {
 *       ... existing note content, scrollable ...
 *       NoteInkOverlay(ink, active = annotateMode, tools = tools, modifier = Modifier.matchParentSize())
 *   }
 *   if (annotateMode) NoteInkToolbar(ink, tools)
 * The overlay must sit INSIDE the same scroll container as the text (same content size), so the ink
 * scrolls with the words it circles. Strokes are normalized to the content width, like drawings.
 * When [active] is false the overlay captures no touches and the text behaves normally.
 *
 * Reflow safety: [currentFingerprint] describes the text the ink belongs to (the editor builds it
 * from the note content, font and size indices and a width bucket, e.g.
 * "$contentHash|$fontIndex|$sizeIndex|$widthBucket"). When the note changes, [NoteInkState.stale]
 * turns true and the editor should offer Show anyway ([NoteInkState.keepPositions]) or Clear -
 * never silently show circles around the wrong words.
 */
class NoteInkState internal constructor(
    initialJson: String,
    private val currentFingerprint: String,
    pendingLoad: Boolean = false,
    private val persist: (String) -> Unit
) {
    val strokes = mutableStateListOf<InkStroke>()
    private val redoStack = mutableStateListOf<InkStroke>()
    internal val live = mutableStateListOf<Offset>()
    internal var widthPx by mutableFloatStateOf(1f)

    /**
     * True when the ink may no longer point at the words it circled (text changed or alignment
     * unknown). While stale, drawing and erasing are blocked: the user must explicitly keep the
     * positions ([keepPositions]) or [clear] the layer first. Never silently bless old positions.
     */
    var stale by mutableStateOf(false)
        private set
    private var userDrew = false

    /** False until the stored layer has been loaded; drawing is blocked while a load is pending. */
    var loaded by mutableStateOf(!pendingLoad)
        private set

    /** True when the user may draw: the layer is loaded and its positions are confirmed. */
    val isReady: Boolean get() = loaded && !stale

    init {
        val decoded = NoteInkCodec.decode(initialJson)
        strokes.addAll(decoded.strokes)
        stale = strokes.isNotEmpty() && NoteInkCodec.isStale(decoded.fingerprint, currentFingerprint)
    }

    /** The user accepts the current positions even though alignment was not proven. */
    fun keepPositions() {
        stale = false
        save()
    }

    /**
     * Applies an asynchronously loaded layer and marks loading finished. Never overwrites anything
     * once strokes exist (drawing is blocked until this runs, so a late load cannot race the user,
     * and a stored layer can never be silently discarded).
     */
    fun loadIfUntouched(json: String) {
        if (userDrew || strokes.isNotEmpty()) {
            loaded = true
            return
        }
        val decoded = NoteInkCodec.decode(json)
        strokes.addAll(decoded.strokes)
        stale = strokes.isNotEmpty() && NoteInkCodec.isStale(decoded.fingerprint, currentFingerprint)
        loaded = true
    }

    val isEmpty: Boolean get() = strokes.isEmpty()
    val canUndo: Boolean get() = strokes.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun push(stroke: InkStroke) {
        if (!isReady) return
        userDrew = true
        strokes.add(stroke)
        redoStack.clear()
        save()
    }

    fun undo() {
        if (strokes.isNotEmpty()) {
            redoStack.add(strokes.removeAt(strokes.lastIndex))
            save()
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            strokes.add(redoStack.removeAt(redoStack.lastIndex))
            save()
        }
    }

    /** Stroke eraser: removes whole strokes passing near the point (normalized coordinates). */
    fun eraseAt(nx: Float, ny: Float) {
        if (!isReady) return
        val r = 0.03f
        val hit = strokes.filter { s ->
            var i = 0
            var near = false
            while (i + 1 < s.points.size) {
                val dx = s.points[i] - nx
                val dy = s.points[i + 1] - ny
                if (dx * dx + dy * dy < r * r) { near = true; break }
                i += 2
            }
            near
        }
        if (hit.isNotEmpty()) strokes.removeAll(hit.toSet())
    }

    fun finishErasing() {
        if (isReady) save()
    }

    fun clear() {
        if (!loaded) return
        if (strokes.isNotEmpty()) {
            userDrew = true
            redoStack.clear()
            redoStack.addAll(strokes.reversed())
            strokes.clear()
        }
        stale = false
        save()
    }

    private fun save() = persist(NoteInkCodec.encode(strokes.toList(), currentFingerprint))
}

@Composable
fun rememberNoteInkState(
    noteId: Long,
    initialJson: String,
    currentFingerprint: String,
    pendingLoad: Boolean = false,
    persist: (String) -> Unit
): NoteInkState = remember(noteId) { NoteInkState(initialJson, currentFingerprint, pendingLoad, persist) }

/** Tool and colour selection for the annotation layer. Lavender first, from JR's reference image. */
class NoteInkTools internal constructor() {
    var color by mutableStateOf(0xFFB4A7D6.toInt())
    var width by mutableStateOf(0.006f)
    var tool by mutableStateOf(InkTool.PEN)
    var eraser by mutableStateOf(false)
}

@Composable
fun rememberNoteInkTools(): NoteInkTools = remember { NoteInkTools() }

internal val NOTE_INK_COLORS = listOf(
    0xFFB4A7D6.toInt() to "Lavender",
    0 to "Auto ink",
    0xFFE53935.toInt() to "Red",
    0xFFFB8C00.toInt() to "Orange",
    0xFF43A047.toInt() to "Green",
    0xFF1E88E5.toInt() to "Blue",
    0xFF8E24AA.toInt() to "Purple"
)

/**
 * The ink layer itself. Place it over the note text inside the same scroll container. It only
 * captures touches while [active]; otherwise the text underneath is fully interactive.
 */
@Composable
fun NoteInkOverlay(
    state: NoteInkState,
    active: Boolean,
    tools: NoteInkTools,
    modifier: Modifier = Modifier
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier = modifier
            .onSizeChanged { state.widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .then(
                if (active) {
                    Modifier.pointerInput(tools.eraser, tools.color, tools.width, tools.tool) {
                        detectDragGestures(
                            onDragStart = { start ->
                                state.live.clear()
                                state.live.add(start)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                state.live.add(change.position)
                                if (tools.eraser) {
                                    state.eraseAt(change.position.x / state.widthPx, change.position.y / state.widthPx)
                                }
                            },
                            onDragEnd = {
                                if (tools.eraser) {
                                    state.finishErasing()
                                } else if (state.live.size >= 2) {
                                    val pts = ArrayList<Float>(state.live.size * 2)
                                    for (o in state.live) { pts.add(o.x / state.widthPx); pts.add(o.y / state.widthPx) }
                                    val (w, a) = strokeParams(tools.tool, tools.width)
                                    state.push(InkStroke(tools.color, w, pts, tools.tool, a))
                                }
                                state.live.clear()
                            },
                            onDragCancel = { state.live.clear() }
                        )
                    }
                } else Modifier
            )
            // Only an active layer is announced. An inactive one with a description sits over the text field and made the
            // field vanish from the accessibility tree (found by the emulator UI dump); the tag alone is not exposed.
            .then(if (active) Modifier.semantics { contentDescription = tr("Note annotations") } else Modifier)
            .testTag("note_ink_overlay")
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
        for (s in state.strokes) render(s)
        if (active && !tools.eraser && state.live.size >= 2) {
            val (w, a) = strokeParams(tools.tool, tools.width)
            val path = Path()
            state.live.forEachIndexed { idx, o -> if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
            drawPath(
                path,
                colorOf(tools.color).copy(alpha = a),
                style = Stroke(
                    width = w * size.width,
                    cap = if (tools.tool == InkTool.MARKER) StrokeCap.Square else StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

/**
 * The annotation toolbar, shown by the editor only in annotate mode: undo/redo/clear for the ink
 * layer (independent of the text), tool and colour selection.
 */
@Composable
fun NoteInkToolbar(state: NoteInkState, tools: NoteInkTools, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolChip(tr("Pen"), selected = !tools.eraser && tools.tool == InkTool.PEN) { tools.tool = InkTool.PEN; tools.eraser = false }
            ToolChip(tr("Marker"), selected = !tools.eraser && tools.tool == InkTool.MARKER) { tools.tool = InkTool.MARKER; tools.eraser = false }
            ToolChip(tr("Pencil"), selected = !tools.eraser && tools.tool == InkTool.PENCIL) { tools.tool = InkTool.PENCIL; tools.eraser = false }
            ToolChip(tr("Eraser"), selected = tools.eraser) { tools.eraser = true }
            ToolChip(tr("Undo"), selected = false, enabled = state.canUndo) { state.undo() }
            ToolChip(tr("Redo"), selected = false, enabled = state.canRedo) { state.redo() }
            ToolChip(tr("Clear"), selected = false, enabled = state.canUndo) { state.clear() }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NOTE_INK_COLORS.forEach { (c, name) ->
                val shown = if (c == 0) ink else Color(c)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { tools.color = c; tools.eraser = false }
                        .semantics { contentDescription = tr("Pen colour $name") }
                        .testTag("note_ink_color_$name"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (!tools.eraser && tools.color == c) 26.dp else 20.dp)
                            .clip(CircleShape)
                            .background(shown)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            }
        }
    }
}
