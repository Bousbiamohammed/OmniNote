package com.example.ui.canvas

import com.example.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Undo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// The look follows JR's Xiaomi Notes reference: a white canvas, a small coloured box for the main
// idea on the left, thin yellow curved branches to the right, and dark labels above each line.
private val LINE = Color(0xFFFFB300)
private val ROOT_FILL = Color(0xFFFFA726)
private val INK = Color(0xFF333333)
private val HINT = Color(0xFF9E9E9E)
private val CANVAS_BG = Color.White
private val SEL_TINT = Color(0x33FFB300)
private val NODE_H = 44.dp
private val ROW_H = 64.dp

/** Text colours offered in the node editor; 0 is the default dark ink. */
private val NODE_COLORS = listOf(
    0, 0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFF43A047.toInt(),
    0xFF1E88E5.toInt(), 0xFF8E24AA.toInt(), 0xFF00897B.toInt(), 0xFF5D4037.toInt()
)

private fun nodeInk(color: Int): Color = if (color == 0) INK else Color(color)

/** One floating round button, Xiaomi Notes style. */
@Composable
private fun CircleBtn(
    tag: String,
    desc: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color.White,
        shadowElevation = 3.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE4E4E4)),
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = desc }
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides
                    if (enabled) Color(0xFF444444) else Color(0xFFBDBDBD)
            ) { icon() }
        }
    }
}

/**
 * Mind map editor on a white canvas: a coloured main idea, yellow curved branches, labels above the
 * lines. Tap selects a node, tap again (or double-tap) edits its text and colour, the + buttons add
 * a subtopic or a same-level topic, long-press drag moves a branch, a badge on a node collapses or
 * expands its subtopics, and undo/redo cover every change. A toggle switches to an outline list of
 * the same map. Everything is saved after every change and reopened exactly as left.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MindMapScreen(
    initialJson: String,
    onSave: (title: String, json: String) -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit
) {
    var map by remember { mutableStateOf(MindMapCodec.decode(initialJson)) }
    var selected by remember { mutableStateOf<Int?>(map.root.id) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var outlineMode by remember { mutableStateOf(false) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var placed by remember { mutableStateOf(false) }
    var undoStack by remember { mutableStateOf(listOf<MindMapData>()) }
    var redoStack by remember { mutableStateOf(listOf<MindMapData>()) }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val nodeH = with(density) { NODE_H.toPx() }
    val rowH = with(density) { ROW_H.toPx() }
    val stroke = with(density) { 2.dp.toPx() }

    fun update(m: MindMapData) {
        undoStack = (undoStack + map).takeLast(50)
        redoStack = emptyList()
        map = m
        val t = m.root.text.ifBlank { "Mind map" }
        onSave(t, MindMapCodec.encode(m))
    }
    fun undo() {
        val prev = undoStack.lastOrNull() ?: return
        redoStack = redoStack + map
        undoStack = undoStack.dropLast(1)
        map = prev
        if (selected !in prev.nodes.map { it.id }) selected = prev.root.id
        onSave(prev.root.text.ifBlank { "Mind map" }, MindMapCodec.encode(prev))
    }
    fun redo() {
        val nxt = redoStack.lastOrNull() ?: return
        undoStack = undoStack + map
        redoStack = redoStack.dropLast(1)
        map = nxt
        if (selected !in nxt.nodes.map { it.id }) selected = nxt.root.id
        onSave(nxt.root.text.ifBlank { "Mind map" }, MindMapCodec.encode(nxt))
    }
    BackHandler(enabled = true) { onClose() }

    // Only visible nodes take part in the layout; collapsed subtrees are hidden.
    val visibleMap = map.visible()
    val pos = MindMapCodec.layout(visibleMap)
    val fullPos = MindMapCodec.layout(map)
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val nodeWdp = (screenW * 0.30f).coerceIn(88.dp, 120.dp)
    val rootWdp = (nodeWdp - 8.dp).coerceAtLeast(80.dp)
    val maxDepth = (pos.values.maxOfOrNull { it.depth } ?: 1).coerceAtLeast(1)
    val colWdp = ((screenW - 16.dp - nodeWdp) / maxDepth).coerceIn(rootWdp + 16.dp, 150.dp)
    val nodeW = with(density) { nodeWdp.toPx() }
    val colW = with(density) { colWdp.toPx() }
    val rootW = with(density) { rootWdp.toPx() }
    val selNode = map.nodes.firstOrNull { it.id == selected }
    fun nodeX(id: Int) = panX + (pos[id]?.depth ?: 0) * colW
    fun nodeY(id: Int) = panY + (pos[id]?.row ?: 0f) * rowH

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CANVAS_BG)
            .testTag("mindmap_screen")
    ) {
        if (outlineMode) {
            // Outline view: the same map as an indented list, like Xiaomi Notes' outline mode.
            val ordered = map.outlineOrder()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 64.dp, bottom = 96.dp)
                    .testTag("mindmap_outline")
            ) {
                items(ordered, key = { it.id }) { n ->
                    val depth = fullPos[n.id]?.depth ?: 0
                    val kids = map.children(n.id)
                    val isSel = n.id == selected
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSel) SEL_TINT else Color.Transparent)
                            .clickable { if (selected == n.id) editing = n.id else selected = n.id }
                            .padding(start = (16 + depth * 22).dp, end = 16.dp)
                            .height(48.dp)
                            .testTag("mindmap_outline_node_${n.id}")
                    ) {
                        if (kids.isNotEmpty()) {
                            Icon(
                                if (n.id in map.collapsed) Icons.Default.KeyboardArrowRight
                                else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (n.id in map.collapsed) tr("Expand") else tr("Collapse"),
                                tint = Color(0xFF757575),
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable { update(map.toggleCollapsed(n.id)) }
                                    .padding(6.dp)
                                    .testTag("mindmap_outline_collapse_${n.id}")
                            )
                        } else {
                            Spacer(modifier = Modifier.width(36.dp))
                        }
                        Text(
                            n.text.ifBlank { tr("Enter text") },
                            fontSize = if (n.parent == -1) 17.sp else 15.sp,
                            fontWeight = if (n.parent == -1) FontWeight.Bold else FontWeight.Normal,
                            color = if (n.text.isBlank()) HINT else nodeInk(n.color),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (n.id in map.collapsed) {
                            Text(
                                "${map.hiddenCount(n.id)}",
                                fontSize = 12.sp,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(LINE)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val viewH = with(density) { maxHeight.toPx() }
                val viewW = with(density) { maxWidth.toPx() }
                LaunchedEffect(selected, map.nodes.size, map.collapsed) {
                    val id = selected ?: return@LaunchedEffect
                    val p = pos[id] ?: return@LaunchedEffect
                    val w = if (id == map.root.id) rootW else nodeW
                    val margin = with(density) { 16.dp.toPx() }
                    val vW = viewW / scale
                    val vH = viewH / scale
                    val x = panX + p.depth * colW
                    if (x + w > vW - margin) panX -= (x + w - (vW - margin))
                    if (panX + p.depth * colW < margin) panX += margin - (panX + p.depth * colW)
                    val y = panY + p.row * rowH
                    if (y < margin + nodeH) panY += margin + nodeH - y
                    if (y > vH - margin - nodeH) panY -= y - (vH - margin - nodeH)
                }
                if (!placed) {
                    panX = with(density) { 8.dp.toPx() }
                    panY = viewH / 2f - (pos[map.root.id]?.row ?: 0f) * rowH
                    placed = true
                }
                fun zoomAround(cx: Float, cy: Float, factor: Float) {
                    val ns = (scale * factor).coerceIn(0.2f, 3f)
                    panX += cx / ns - cx / scale
                    panY += cy / ns - cy / scale
                    scale = ns
                }
                fun fitWholeMap() {
                    val rows = pos.values.map { it.row }
                    val minRow = rows.minOrNull() ?: 0f
                    val maxRow = rows.maxOrNull() ?: 0f
                    val contentW = maxDepth * colW + nodeW
                    val top = minRow * rowH - nodeH
                    val contentH = (maxRow * rowH + nodeH / 2f) - top
                    val m = with(density) { 24.dp.toPx() }
                    val s = minOf((viewW - 2 * m) / contentW, (viewH - 2 * m - with(density) { 56.dp.toPx() }) / contentH)
                        .coerceIn(0.2f, 1.5f)
                    scale = s
                    panX = (viewW / s - contentW) / 2f
                    panY = ((viewH - with(density) { 56.dp.toPx() }) / s - contentH) / 2f - top
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                val ns = (scale * zoom).coerceIn(0.2f, 3f)
                                panX += centroid.x / ns - centroid.x / scale + pan.x / ns
                                panY += centroid.y / ns - centroid.y / scale + pan.y / ns
                                scale = ns
                            }
                        }
                        .layout { measurable, c ->
                            val w = (c.maxWidth / scale).roundToInt()
                            val h = (c.maxHeight / scale).roundToInt()
                            val placeable = measurable.measure(Constraints.fixed(w, h))
                            layout(c.maxWidth, c.maxHeight) { placeable.place(0, 0) }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                        .testTag("mindmap_canvas")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (n in visibleMap.nodes) {
                            if (n.parent == -1) continue
                            val parentIsRoot = visibleMap.nodes.first { it.id == n.parent }.parent == -1
                            val px = nodeX(n.parent) + (if (parentIsRoot) rootW else nodeW)
                            val py = nodeY(n.parent)
                            val cx = nodeX(n.id)
                            val cy = nodeY(n.id)
                            val mid = (px + cx) / 2f
                            val path = Path().apply {
                                moveTo(px, py)
                                cubicTo(mid, py, mid, cy, cx, cy)
                                lineTo(cx + nodeW, cy)
                            }
                            drawPath(path, LINE, style = Stroke(width = stroke, cap = StrokeCap.Round))
                        }
                    }
                    for (n in visibleMap.nodes) {
                        val isRoot = n.parent == -1
                        val isSel = n.id == selected
                        val beingDragged = n.id == dragging
                        val label = n.text.ifBlank { tr("Enter text") }
                        val desc = (if (isRoot) tr("Main idea: ") else tr("Node: ")) + label
                        val baseX = nodeX(n.id) + (if (beingDragged) dragOffset.x else 0f)
                        val baseY = nodeY(n.id) + (if (beingDragged) dragOffset.y else 0f)
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(baseX.roundToInt(), (baseY - if (isRoot) nodeH / 2f else nodeH).roundToInt()) }
                                .size(if (isRoot) rootWdp else nodeWdp, NODE_H)
                                .clip(RoundedCornerShape(if (isRoot) 8.dp else 6.dp))
                                .then(
                                    when {
                                        isRoot -> Modifier.background(if (n.color == 0) ROOT_FILL else Color(n.color))
                                        isSel -> Modifier.background(SEL_TINT)
                                        else -> Modifier
                                    }
                                )
                                .then(if (beingDragged) Modifier.background(Color(0x55FFE082)) else Modifier)
                                .pointerInput(n.id) {
                                    detectTapGestures(
                                        onTap = { if (selected == n.id) editing = n.id else selected = n.id },
                                        onDoubleTap = { editing = n.id }
                                    )
                                }
                                .pointerInput(n.id) {
                                    if (isRoot) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            dragging = n.id
                                            dragOffset = Offset.Zero
                                            selected = n.id
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount
                                        },
                                        onDragEnd = {
                                            val dropX = nodeX(n.id) + dragOffset.x + nodeW / 2f
                                            val dropY = nodeY(n.id) + dragOffset.y - nodeH / 2f
                                            val target = visibleMap.nodes.firstOrNull { t ->
                                                if (t.id == n.id) return@firstOrNull false
                                                val tx = nodeX(t.id)
                                                val ty = nodeY(t.id)
                                                val tw = if (t.parent == -1) rootW else nodeW
                                                val top = if (t.parent == -1) ty - nodeH / 2f else ty - nodeH
                                                dropX >= tx - 12f && dropX <= tx + tw + 12f &&
                                                    dropY >= top - 12f && dropY <= top + nodeH + 12f
                                            }
                                            if (target != null) {
                                                val moved = map.move(n.id, target.id)
                                                if (moved != map) update(moved)
                                            }
                                            dragging = null
                                            dragOffset = Offset.Zero
                                        },
                                        onDragCancel = {
                                            dragging = null
                                            dragOffset = Offset.Zero
                                        }
                                    )
                                }
                                .semantics { contentDescription = desc }
                                .testTag("mindmap_node_${n.id}"),
                            contentAlignment = if (isRoot) Alignment.Center else Alignment.BottomStart
                        ) {
                            Text(
                                label,
                                color = when {
                                    isRoot -> Color.White
                                    n.text.isBlank() -> HINT
                                    else -> nodeInk(n.color)
                                },
                                fontSize = 14.sp,
                                fontWeight = when {
                                    isRoot -> FontWeight.Bold
                                    isSel -> FontWeight.SemiBold
                                    else -> FontWeight.Normal
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isRoot) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                            )
                        }
                        // Collapse / expand badge at the end of the node's line, Xiaomi Notes style.
                        if (map.children(n.id).isNotEmpty() && !beingDragged) {
                            val collapsedHere = n.id in map.collapsed
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (nodeX(n.id) + nodeW + 4f).roundToInt(),
                                            (nodeY(n.id) - with(density) { 10.dp.toPx() }).roundToInt()
                                        )
                                    }
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (collapsedHere) LINE else Color.White)
                                    .border(1.dp, LINE, CircleShape)
                                    .clickable { update(map.toggleCollapsed(n.id)) }
                                    .semantics {
                                        contentDescription =
                                            if (collapsedHere) tr("Expand, {} subtopics").replace("{}", "${map.hiddenCount(n.id)}")
                                            else tr("Collapse")
                                    }
                                    .testTag("mindmap_collapse_${n.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (collapsedHere) "${map.hiddenCount(n.id)}" else "–",
                                    fontSize = 11.sp,
                                    color = if (collapsedHere) Color.White else Color(0xFF8D6E00)
                                )
                            }
                        }
                    }
                }
                // Empty-map hint
                if (map.nodes.size == 1) {
                    Text(
                        tr("Tap the main idea to name it, then + to add branches"),
                        color = HINT,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 48.dp)
                            .offset(y = 72.dp)
                    )
                }
                // Zoom readout and controls
                Column(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "${(scale * 100).roundToInt()}%", fontSize = 12.sp, color = HINT,
                        modifier = Modifier.testTag("mindmap_zoom_level")
                    )
                    CircleBtn("mindmap_zoom_in", tr("Zoom in"), onClick = { zoomAround(viewW / 2f, viewH / 2f, 1.3f) }) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(20.dp))
                    }
                    CircleBtn("mindmap_zoom_out", tr("Zoom out"), onClick = { zoomAround(viewW / 2f, viewH / 2f, 1f / 1.3f) }) {
                        Icon(Icons.Default.Remove, null, modifier = Modifier.size(20.dp))
                    }
                    CircleBtn("mindmap_fit", tr("Fit whole map"), onClick = { fitWholeMap() }) {
                        Icon(Icons.Default.Fullscreen, null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Top-left: back. Top-right: outline toggle and overflow menu.
        Box(modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp)) {
            CircleBtn(
                "mindmap_back", tr("Back"),
                onClick = onClose,
                icon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(20.dp)) }
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircleBtn(
                "mindmap_outline_toggle",
                if (outlineMode) tr("Show map") else tr("Show outline"),
                onClick = { outlineMode = !outlineMode }
            ) {
                Icon(
                    if (outlineMode) Icons.Default.AccountTree else Icons.Default.FormatListBulleted,
                    null, modifier = Modifier.size(20.dp)
                )
            }
            Box {
                CircleBtn("mindmap_menu", tr("More actions"), onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, null, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Delete mind map")) },
                        onClick = { menuOpen = false; confirmDelete = true }
                    )
                }
            }
        }

        // Bottom-left: delete selected branch, undo, redo. Bottom-right row: add topic buttons.
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val canDelete = selNode != null
            CircleBtn(
                "mindmap_delete",
                if (selNode?.parent == -1) tr("Delete mind map") else tr("Delete branch"),
                enabled = canDelete,
                onClick = {
                    val sn = selNode ?: return@CircleBtn
                    if (sn.parent == -1) confirmDelete = true
                    else {
                        update(map.delete(sn.id))
                        selected = sn.parent
                    }
                }
            ) { Icon(Icons.Default.Delete, null, modifier = Modifier.size(20.dp)) }
            CircleBtn("mindmap_undo", tr("Undo"), enabled = undoStack.isNotEmpty(), onClick = { undo() }) {
                Icon(Icons.Default.Undo, null, modifier = Modifier.size(20.dp))
            }
            CircleBtn("mindmap_redo", tr("Redo"), enabled = redoStack.isNotEmpty(), onClick = { redo() }) {
                Icon(Icons.Default.Redo, null, modifier = Modifier.size(20.dp))
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircleBtn(
                "mindmap_sibling", tr("Add same-level topic"), enabled = selNode != null,
                onClick = {
                    selNode?.let {
                        val (m, id) = map.addSibling(it.id)
                        update(m); selected = id; editing = id
                    }
                }
            ) { Icon(Icons.Default.PlaylistAdd, null, modifier = Modifier.size(22.dp)) }
            CircleBtn(
                "mindmap_child", tr("Add subtopic"), enabled = selNode != null,
                onClick = {
                    selNode?.let {
                        val (m, id) = map.addChild(it.id)
                        update(m); selected = id; editing = id
                    }
                }
            ) { Icon(Icons.Default.Add, null, modifier = Modifier.size(22.dp)) }
        }
    }

    editing?.let { id ->
        val current = map.nodes.firstOrNull { it.id == id }
        if (current != null) {
            var text by remember(id) { mutableStateOf(current.text) }
            var color by remember(id) { mutableStateOf(current.color) }
            val focus = remember { FocusRequester() }
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(if (current.parent == -1) tr("Main idea") else tr("Node text")) },
                text = {
                    Column {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = { Text(tr("Enter text")) },
                            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("mindmap_text_field")
                        )
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NODE_COLORS.forEach { c ->
                                val shown = if (c == 0) INK else Color(c)
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(shown)
                                        .border(
                                            width = if (color == c) 3.dp else 1.dp,
                                            color = if (color == c) LINE else Color(0xFFCCCCCC),
                                            shape = CircleShape
                                        )
                                        .clickable { color = c }
                                        .semantics { contentDescription = tr("Text colour") }
                                        .testTag("mindmap_text_color_$c")
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            update(map.rename(id, text.trim()).recolor(id, color))
                            editing = null
                        },
                        modifier = Modifier.testTag("mindmap_text_save")
                    ) { Text(tr("Save")) }
                },
                dismissButton = { TextButton(onClick = { editing = null }) { Text(tr("Cancel")) } }
            )
        } else editing = null
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete this mind map?")) },
            text = { Text(tr("This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(tr("Delete")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel")) } }
        )
    }
}
