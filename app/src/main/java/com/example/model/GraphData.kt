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


/**
 * Label text measurement for [planGraphLabels]. The screen passes an exact
 * android.graphics.Paint-backed implementation, so collision rects are the real
 * rendered pill bounds (any script, bold included) instead of an estimate.
 */
interface GraphLabelMeasure {
    /** Rendered width of [title] at [textSize] px; [bold] matches the selected-label typeface. */
    fun width(title: String, textSize: Float, bold: Boolean): Float
    /** Font ascent (negative) at [textSize] px. */
    fun ascent(textSize: Float): Float
    /** Font descent (positive) at [textSize] px. */
    fun descent(textSize: Float): Float
}

/**
 * Guaranteed-conservative fallback used when no real measurer is available:
 * ASCII 0.68em, wide/combining glyphs (CJK, Arabic presentation, emoji) 1.1em,
 * bold +12%; vertical bounds 0.95em/0.35em. Never narrower than a real render.
 */
object ConservativeGraphLabelMeasure : GraphLabelMeasure {
    override fun width(title: String, textSize: Float, bold: Boolean): Float {
        var w = 0f
        for (ch in title) w += textSize * (if (ch.code < 0x2E80) 0.68f else 1.1f)
        return if (bold) w * 1.12f else w
    }
    override fun ascent(textSize: Float) = -0.95f * textSize
    override fun descent(textSize: Float) = 0.35f * textSize
}

/** Screen-space placement of one node's label, as offsets from the node's screen position. */
class GraphLabelPlacement(val nodeId: Long, val cxOffset: Float, val baselineOffset: Float, val title: String)

/**
 * Greedy label de-collision for the graph canvas, in pan-invariant screen space
 * (sx = x * scale). Higher-priority nodes (selected, search matches, connected, hubs)
 * claim slots first. Attached slots slide sideways to stay on-screen; side, diagonal
 * and second-ring slots follow. Hard rules for every drawn pill: never overlap another
 * label, and when the viewport is given, never draw outside it (the title is shortened
 * through a bounded 18/12/6/3+ellipsis ladder before a label is ever hidden). Avoiding
 * node circles, then node centers, are soft preferences. Nodes fully outside the
 * viewport get no pill; a selected node's title still shows in the detail card, and a
 * selected on-screen node always keeps a clamped in-viewport label.
 * Collision rects come from [measure] (exact rendered width on device, conservative
 * bound in tests), so placed pills never overlap in the real render.
 */
fun planGraphLabels(
    nodes: List<GraphNode>,
    scale: Float,
    selectedId: Long?,
    connectedIds: Set<Long>,
    searchQuery: String,
    measure: GraphLabelMeasure = ConservativeGraphLabelMeasure,
    viewportWidth: Int = 0,
    viewportHeight: Int = 0,
    panX: Float = 0f,
    panY: Float = 0f
): Map<Long, GraphLabelPlacement> {
    // Viewport bounds in the plan's pan-invariant space; pills must stay inside them
    // (with a small screen padding) instead of clipping at the canvas edges.
    val hasViewport = viewportWidth > 0 && viewportHeight > 0
    val viewPad = 6f
    val viewL = -viewportWidth / 2f - panX + viewPad
    val viewR = viewportWidth / 2f - panX - viewPad
    val viewT = -viewportHeight / 2f - panY + viewPad
    val viewB = viewportHeight / 2f - panY - viewPad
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

    // A node whose circle is fully outside the viewport gets no pill: it is invisible
    // anyway, and when it is the selected node its title shows in the detail card.
    fun nodeOnScreen(node: GraphNode): Boolean {
        if (!hasViewport) return true
        val r = node.radius * scale
        val x = node.x * scale
        val y = node.y * scale
        return x + r >= viewL && x - r <= viewR && y + r >= viewT && y - r <= viewB
    }

    for (node in ordered) {
        if (!nodeOnScreen(node)) continue
        val bold = node.id == selectedId
        val textSize = (14f * scale).coerceIn(12f, 26f)
        val ascent = measure.ascent(textSize)
        val descent = measure.descent(textSize)
        val padH = 8f * scale
        val padV = 4f * scale
        val ncx = node.x * scale
        val ncy = node.y * scale
        val r = node.radius * scale

        fun rectAt(w: Float, cxOff: Float, baselineOff: Float): R {
            val left = ncx + cxOff - w / 2f - padH
            val right = ncx + cxOff + w / 2f + padH
            val top = ncy + baselineOff + ascent - padV
            val bottom = ncy + baselineOff + descent + padV
            return R(left, top, right, bottom)
        }

        val belowBy = (node.radius + 16f) * scale
        val aboveBy = -(node.radius + 8f) * scale - descent - padV
        val sideBy = -(ascent + descent) / 2f

        // Attached slots (below/above) slide sideways within the range that keeps the
        // pill inside the viewport, sampled nearest-first; then sides, diagonals, and a
        // second ring pushed past tight neighbors in dense clusters.
        fun candidatesFor(w: Float): List<Pair<Float, Float>> {
            val cxLo = viewL + w / 2f + padH - ncx
            val cxHi = viewR - w / 2f - padH - ncx
            val attach = if (hasViewport && cxLo <= cxHi) 0f.coerceIn(cxLo, cxHi) else 0f
            val slides = if (hasViewport && cxLo <= cxHi)
                (0..4).map { cxLo + (cxHi - cxLo) * it / 4f }
                    .distinct().sortedBy { kotlin.math.abs(it - attach) }
            else listOf(0f)
            val out = mutableListOf<Pair<Float, Float>>()
            slides.forEach { cx -> out.add(cx to belowBy); out.add(cx to aboveBy) }
            out.add((r + padH + w / 2f + 4f * scale) to sideBy)
            out.add((-(r + padH + w / 2f + 4f * scale)) to sideBy)
            out.add((r * 0.8f + w / 4f) to belowBy * 0.9f)
            out.add((-(r * 0.8f + w / 4f)) to belowBy * 0.9f)
            out.add((r * 0.8f + w / 4f) to aboveBy * 0.9f)
            out.add((-(r * 0.8f + w / 4f)) to aboveBy * 0.9f)
            slides.forEach { cx -> out.add(cx to belowBy * 2.1f); out.add(cx to aboveBy * 2.1f) }
            out.add((r * 2.1f + padH + w / 2f + 4f * scale) to sideBy)
            out.add((-(r * 2.1f + padH + w / 2f + 4f * scale)) to sideBy)
            return out
        }

        // Labels never overlap each other. When the viewport is known, staying fully
        // inside it is a HARD rule for every drawn pill; avoiding node circles, then
        // node centers, are soft preferences in that order.
        fun place(w: Float): Pair<Float, Float>? {
            fun clearOfLabels(cx: Float, by: Float) = placed.none { intersects(it, rectAt(w, cx, by)) }
            fun clearOfNodes(cx: Float, by: Float) =
                nodeBoxes.none { (id, box) -> id != node.id && intersects(box, rectAt(w, cx, by)) }
            fun clearOfCenters(cx: Float, by: Float): Boolean {
                val rect = rectAt(w, cx, by)
                return nodes.none { n ->
                    n.id != node.id && n.x * scale > rect.l && n.x * scale < rect.r &&
                        n.y * scale > rect.t && n.y * scale < rect.b
                }
            }
            fun insideViewport(cx: Float, by: Float): Boolean {
                if (!hasViewport) return true
                val rect = rectAt(w, cx, by)
                return rect.l >= viewL && rect.r <= viewR && rect.t >= viewT && rect.b <= viewB
            }
            val candidates = candidatesFor(w)
            return candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) && clearOfNodes(cx, by) && insideViewport(cx, by) }
                ?: candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) && clearOfCenters(cx, by) && insideViewport(cx, by) }
                ?: candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) && insideViewport(cx, by) }
                ?: if (hasViewport) null
                else candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) && clearOfNodes(cx, by) }
                    ?: candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) && clearOfCenters(cx, by) }
                    ?: candidates.firstOrNull { (cx, by) -> clearOfLabels(cx, by) }
        }

        // Bounded readable treatment: if nothing fits, retry with a shorter title.
        val fullTitle = if (node.title.length > 20) node.title.take(18) + "\u2026" else node.title
        val attempts = (listOf(18, 12, 6, 3).map { len ->
            if (node.title.length > len) node.title.take(len) + "\u2026" else node.title
        } + fullTitle).distinct().sortedByDescending { it.length }
        var usedTitle: String? = null
        var chosen: Pair<Float, Float>? = null
        for (t in attempts) {
            chosen = place(measure.width(t, textSize, bold))
            if (chosen != null) { usedTitle = t; break }
        }

        // The selected label must stay readable: it is processed first, so only pure
        // geometry can block it. Force the shortest title into the viewport, clamped
        // on both axes, even if it crosses its own node's edge.
        if (chosen == null && node.id == selectedId && hasViewport) {
            val t = attempts.last()
            val w = measure.width(t, textSize, bold)
            val cxLo = viewL + w / 2f + padH - ncx
            val cxHi = viewR - w / 2f - padH - ncx
            val cxOff = if (cxLo <= cxHi) 0f.coerceIn(cxLo, cxHi) else (viewL + viewR) / 2f - ncx
            val byLo = viewT - ascent + padV - ncy
            val byHi = viewB - descent - padV - ncy
            val byOff = if (byLo <= byHi) belowBy.coerceIn(byLo, byHi) else (viewT + viewB) / 2f - ncy
            chosen = cxOff to byOff
            usedTitle = t
        }

        if (chosen != null && usedTitle != null) {
            placed.add(rectAt(measure.width(usedTitle, textSize, bold), chosen.first, chosen.second))
            result[node.id] = GraphLabelPlacement(node.id, chosen.first, chosen.second, usedTitle)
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
