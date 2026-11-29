package com.example.ui.canvas

import com.example.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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

private val BRANCH = Color(0xFFFFB300)
private val NODE_W = 120.dp
private val NODE_H = 44.dp
private val COL_W = 150.dp
private val ROW_H = 64.dp

/**
 * Mind map editor: a yellow root, curved branches to text nodes, add child, add sibling, edit text,
 * delete a branch, drag to pan. Saved after every change and reopened exactly as left.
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
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var placed by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val nodeH = with(density) { NODE_H.toPx() }
    val rowH = with(density) { ROW_H.toPx() }
    val stroke = with(density) { 2.5.dp.toPx() }

    fun update(m: MindMapData) {
        map = m
        val t = m.root.text.ifBlank { "Mind map" }
        onSave(t, MindMapCodec.encode(m))
    }
    BackHandler(enabled = true) { onClose() }

    val pos = MindMapCodec.layout(map)
    // Sizes adapt to the screen width so a three-level map fits a 320dp phone (deeper maps are panned).
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val nodeWdp = (screenW * 0.30f).coerceIn(88.dp, 120.dp)
    val rootWdp = (nodeWdp - 8.dp).coerceAtLeast(80.dp)
    val maxDepth = (pos.values.maxOfOrNull { it.depth } ?: 1).coerceAtLeast(1)
    val colWdp = ((screenW - 16.dp - nodeWdp) / maxDepth).coerceIn(rootWdp + 16.dp, 150.dp)
    val nodeW = with(density) { nodeWdp.toPx() }
    val colW = with(density) { colWdp.toPx() }
    val rootW = with(density) { rootWdp.toPx() }
    val selNode = map.nodes.firstOrNull { it.id == selected }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Mind map")) },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("mindmap_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("mindmap_menu")) {
                            Icon(Icons.Default.MoreVert, contentDescription = tr("More actions"))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(tr("Delete mind map")) },
                                onClick = { menuOpen = false; confirmDelete = true }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val canDelete = selNode != null && selNode.parent != -1
                TextButton(
                    onClick = { selNode?.let { update(map.delete(it.id)); selected = it.parent } },
                    enabled = canDelete,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("mindmap_delete")
                ) { Text(tr("Delete")) }
                TextButton(
                    onClick = { selNode?.let { editing = it.id } },
                    enabled = selNode != null,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("mindmap_edit")
                ) { Text(tr("Edit text")) }
                TextButton(
                    onClick = {
                        selNode?.let {
                            val (m, id) = map.addSibling(it.id)
                            update(m); selected = id; editing = id
                        }
                    },
                    enabled = selNode != null,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("mindmap_sibling")
                ) { Text(tr("Add sibling")) }
                TextButton(
                    onClick = {
                        selNode?.let {
                            val (m, id) = map.addChild(it.id)
                            update(m); selected = id; editing = id
                        }
                    },
                    enabled = selNode != null,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("mindmap_child")
                ) { Text(tr("Add child")) }
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            val viewH = with(density) { maxHeight.toPx() }
            val viewW = with(density) { maxWidth.toPx() }
            // Keep the selected node on screen (a new child at depth 2 would otherwise sit off a small screen).
            LaunchedEffect(selected, map.nodes.size) {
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
                fun nodeX(id: Int) = panX + (pos[id]?.depth ?: 0) * colW
                fun nodeY(id: Int) = panY + (pos[id]?.row ?: 0f) * rowH
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (n in map.nodes) {
                        if (n.parent == -1) continue
                        val px = nodeX(n.parent) + (if (map.nodes.first { it.id == n.parent }.parent == -1) rootW else nodeW)
                        val py = nodeY(n.parent)
                        val cx = nodeX(n.id)
                        val cy = nodeY(n.id)
                        val mid = (px + cx) / 2f
                        val path = Path().apply {
                            moveTo(px, py)
                            cubicTo(mid, py, mid, cy, cx, cy)
                            lineTo(cx + nodeW, cy)
                        }
                        drawPath(path, BRANCH, style = Stroke(width = stroke, cap = StrokeCap.Round))
                    }
                }
                for (n in map.nodes) {
                    val isRoot = n.parent == -1
                    val x = nodeX(n.id)
                    val y = nodeY(n.id)
                    val isSel = n.id == selected
                    val label = n.text.ifBlank { "Enter text" }
                    val desc = (if (isRoot) "Main idea: " else "Node: ") + label
                    if (isRoot) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(x.roundToInt(), (y - nodeH / 2f).roundToInt()) }
                                .size(rootWdp, NODE_H)
                                .clip(RoundedCornerShape(8.dp))
                                .background(BRANCH)
                                .then(if (isSel) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
                                .clickable { selected = n.id }
                                .semantics { contentDescription = desc }
                                .testTag("mindmap_node_${n.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label, color = Color.Black, fontSize = 14.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(x.roundToInt(), (y - nodeH).roundToInt()) }
                                .size(nodeWdp, NODE_H)
                                .clip(RoundedCornerShape(6.dp))
                                .then(if (isSel) Modifier.background(BRANCH.copy(alpha = 0.18f)) else Modifier)
                                .clickable { selected = n.id }
                                .semantics { contentDescription = desc }
                                .testTag("mindmap_node_${n.id}"),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Text(
                                label, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = if (n.text.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 3.dp)
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "${(scale * 100).roundToInt()}%", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("mindmap_zoom_level")
                )
                val fabColors = Color(0xFF1E293B)
                FloatingActionButton(
                    onClick = { zoomAround(viewW / 2f, viewH / 2f, 1.3f) },
                    containerColor = fabColors, contentColor = Color.White, shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp),
                    modifier = Modifier.size(44.dp).testTag("mindmap_zoom_in")
                ) { Icon(Icons.Default.Add, contentDescription = tr("Zoom in"), modifier = Modifier.size(20.dp)) }
                FloatingActionButton(
                    onClick = { zoomAround(viewW / 2f, viewH / 2f, 1f / 1.3f) },
                    containerColor = fabColors, contentColor = Color.White, shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp),
                    modifier = Modifier.size(44.dp).testTag("mindmap_zoom_out")
                ) { Icon(Icons.Default.Remove, contentDescription = tr("Zoom out"), modifier = Modifier.size(20.dp)) }
                FloatingActionButton(
                    onClick = { fitWholeMap() },
                    containerColor = fabColors, contentColor = Color.White, shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp),
                    modifier = Modifier.size(44.dp).testTag("mindmap_fit")
                ) { Icon(Icons.Default.Fullscreen, contentDescription = tr("Fit whole map"), modifier = Modifier.size(20.dp)) }
            }
        }
    }

    editing?.let { id ->
        val current = map.nodes.firstOrNull { it.id == id }
        if (current != null) {
            var text by remember(id) { mutableStateOf(current.text) }
            val focus = remember { FocusRequester() }
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(if (current.parent == -1) tr("Main idea") else tr("Node text")) },
                text = {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text(tr("Enter text")) },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("mindmap_text_field")
                    )
                    LaunchedEffect(Unit) { focus.requestFocus() }
                },
                confirmButton = {
                    TextButton(
                        onClick = { update(map.rename(id, text.trim())); editing = null },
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
