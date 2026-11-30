package com.example.model

data class GraphNode(
    val id: Long,
    val title: String,
    val emoji: String,
    val colorHex: String,
    val tags: List<String> = emptyList(),
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var isFixed: Boolean = false,
    val inDegree: Int = 0,
    val outDegree: Int = 0,
    val totalConnections: Int = 0,
    val radius: Float = 24f,
    /** What the node opens: a text note, a drawing or a mind map. Canvas nodes use negative ids. */
    val kind: Int = KIND_NOTE,
    /**
     * The id of the row this node opens, in its own table (notes or canvas_docs). Always positive.
     * Routing uses [kind] plus [refId]; the synthetic node id is only for in-graph identity.
     */
    val refId: Long = id
) {
    companion object {
        const val KIND_NOTE = 0
        const val KIND_DRAWING = 1
        const val KIND_MINDMAP = 2
    }
}


/**
 * Pan/scale that frames every node (including its radius) inside a canvas of
 * [widthPx] x [heightPx], with a fixed world-space margin for labels.
 * Pure and unit-testable; used for the initial auto-fit and the fit button.
 */
fun graphFitTransform(
    nodes: List<GraphNode>,
    widthPx: Int,
    heightPx: Int,
    margin: Float = 160f
): Triple<Float, Float, Float>? {
    if (nodes.isEmpty() || widthPx <= 0 || heightPx <= 0) return null
    val minX = nodes.minOf { it.x - it.radius }
    val maxX = nodes.maxOf { it.x + it.radius }
    val minY = nodes.minOf { it.y - it.radius }
    val maxY = nodes.maxOf { it.y + it.radius }
    val bw = (maxX - minX).coerceAtLeast(1f) + margin
    val bh = (maxY - minY).coerceAtLeast(1f) + margin
    val s = minOf(widthPx / bw, heightPx / bh).coerceIn(0.25f, 1.6f)
    return Triple(s, -(minX + maxX) / 2f * s, -(minY + maxY) / 2f * s)
}


/** Screen-space placement of one node's label, as offsets from the node's screen position. */
class GraphLabelPlacement(val nodeId: Long, val cxOffset: Float, val baselineOffset: Float)

/**
 * Greedy label de-collision for the graph canvas, in pan-invariant screen space
 * (sx = x * scale). Higher-priority nodes (selected, search matches, connected, hubs)
 * claim label slots first; each label tries below, above, right, left of its node and
 * is hidden only when every slot would overlap an already-placed label or another node.
 * Widths are conservative estimates (0.62 * textSize per char) so the real pill,
 * drawn centered on the same anchor, stays inside the reserved rect.
 */
fun planGraphLabels(
    nodes: List<GraphNode>,
    scale: Float,
    selectedId: Long?,
    connectedIds: Set<Long>,
    searchQuery: String
): Map<Long, GraphLabelPlacement> {
    data class R(val l: Float, val t: Float, val r: Float, val b: Float)
    fun intersects(a: R, b: R) = a.l < b.r && a.r > b.l && a.t < b.b && a.b > b.t

    val hasSelection = selectedId != null
    val eligible = nodes.filter { node ->
        val isSelected = node.id == selectedId
        val isConnected = connectedIds.contains(node.id)
        val matches = searchQuery.isNotBlank() && node.title.contains(searchQuery, ignoreCase = true)
        val isDimmed = hasSelection && !isSelected && !isConnected
        (scale >= 0.55f || isSelected || isConnected || matches) && !isDimmed
    }
    val ordered = eligible.sortedWith(
        compareByDescending<GraphNode> { it.id == selectedId }
            .thenByDescending { searchQuery.isNotBlank() && it.title.contains(searchQuery, ignoreCase = true) }
            .thenByDescending { connectedIds.contains(it.id) }
            .thenByDescending { it.totalConnections }
            .thenBy { it.id }
    )

    // Node circles as slightly inflated bounding boxes (screen space, pan-invariant)
    val nodeBoxes = nodes.map { n ->
        val cx = n.x * scale; val cy = n.y * scale; val r = n.radius * scale + 2f
        n.id to R(cx - r, cy - r, cx + r, cy + r)
    }

    val placed = mutableListOf<R>()
    val result = mutableMapOf<Long, GraphLabelPlacement>()
    for (node in ordered) {
        val title = if (node.title.length > 20) node.title.take(18) + "…" else node.title
        val textSize = (14f * scale).coerceIn(12f, 26f)
        val w = title.length * textSize * 0.62f
        val ascent = -0.8f * textSize
        val descent = 0.2f * textSize
        val padH = 8f * scale
        val padV = 4f * scale
        val ncx = node.x * scale
        val ncy = node.y * scale
        val r = node.radius * scale

        fun rectAt(cxOff: Float, baselineOff: Float): R {
            val left = ncx + cxOff - w / 2f - padH
            val right = ncx + cxOff + w / 2f + padH
            val top = ncy + baselineOff + ascent - padV
            val bottom = ncy + baselineOff + descent + padV
            return R(left, top, right, bottom)
        }

        // below (current style), above, right, left, then the four diagonals
        val candidates = listOf(
            0f to (node.radius + 16f) * scale,
            0f to (-(node.radius + 8f) * scale - descent - padV),
            (r + padH + w / 2f + 4f * scale) to -(ascent + descent) / 2f,
            (-(r + padH + w / 2f + 4f * scale)) to -(ascent + descent) / 2f,
            (r * 0.8f + w / 4f) to (node.radius + 16f) * scale * 0.9f,
            (-(r * 0.8f + w / 4f)) to (node.radius + 16f) * scale * 0.9f,
            (r * 0.8f + w / 4f) to (-(node.radius + 8f) * scale - descent - padV) * 0.9f,
            (-(r * 0.8f + w / 4f)) to (-(node.radius + 8f) * scale - descent - padV) * 0.9f
        )
        fun clearOfLabels(cxOff: Float, byOff: Float) =
            placed.none { intersects(it, rectAt(cxOff, byOff)) }
        fun clearOfNodes(cxOff: Float, byOff: Float) =
            nodeBoxes.none { (id, box) -> id != node.id && intersects(box, rectAt(cxOff, byOff)) }
        fun clearOfCenters(cxOff: Float, byOff: Float): Boolean {
            val rect = rectAt(cxOff, byOff)
            return nodes.none { n ->
                n.id != node.id && n.x * scale > rect.l && n.x * scale < rect.r &&
                    n.y * scale > rect.t && n.y * scale < rect.b
            }
        }
        // Labels never overlap each other and preferably avoid other nodes entirely.
        // Fallbacks, in order: avoid node centers (every node stays visible/tappable),
        // then label-only. Labels draw in a second pass over the circles, so an edge
        // crossing stays readable.
        val chosen = candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) && clearOfNodes(cx, by) }
            ?: candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) && clearOfCenters(cx, by) }
            ?: candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) }
        if (chosen != null) {
            placed.add(rectAt(chosen.first, chosen.second))
            result[node.id] = GraphLabelPlacement(node.id, chosen.first, chosen.second)
        }
    }
    return result
}

data class GraphEdge(
    val fromNodeId: Long,
    val toNodeId: Long,
    val fromTitle: String,
    val toTitle: String,
    val isBidirectional: Boolean = false
)

data class GraphData(
    val nodes: List<GraphNode> = emptyList(),
    val edges: List<GraphEdge> = emptyList()
)
