package com.example.ui.canvas

import org.json.JSONArray
import org.json.JSONObject

/** The drawing tool a stroke was made with. Stored by name so old saves keep working. */
enum class InkTool { PEN, MARKER, PENCIL, INK, BRUSH, HIGHLIGHTER }

/**
 * One ink stroke. Points are x,y pairs divided by the canvas width, so strokes scale to any screen.
 * [tool] and [alpha] were added in format v2; strokes saved by older versions decode as opaque pen
 * strokes, so old drawings open unchanged.
 */
data class InkStroke(
    val color: Int,
    val width: Float,
    val points: List<Float>,
    val tool: InkTool = InkTool.PEN,
    val alpha: Float = 1f
)

object DrawingCodec {
    fun encode(strokes: List<InkStroke>): String {
        val arr = JSONArray()
        for (s in strokes) {
            val p = JSONArray()
            for (v in s.points) p.put(v.toDouble())
            arr.put(
                JSONObject()
                    .put("c", s.color)
                    .put("w", s.width.toDouble())
                    .put("t", s.tool.name)
                    .put("a", s.alpha.toDouble())
                    .put("p", p)
            )
        }
        return JSONObject().put("v", 2).put("strokes", arr).toString()
    }

    fun decode(json: String): List<InkStroke> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONObject(json).getJSONArray("strokes")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val p = o.getJSONArray("p")
                InkStroke(
                    color = o.getInt("c"),
                    width = o.getDouble("w").toFloat(),
                    points = (0 until p.length()).map { p.getDouble(it).toFloat() },
                    tool = runCatching { InkTool.valueOf(o.optString("t", "PEN")) }
                        .getOrDefault(InkTool.PEN),
                    alpha = o.optDouble("a", 1.0).toFloat().coerceIn(0.05f, 1f)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

/** [color] is 0 for the default ink, or an ARGB colour the user picked for this node's text. */
data class MapNode(val id: Int, val parent: Int, val text: String, val color: Int = 0)

/**
 * A mind map. [collapsed] holds the ids of nodes whose children are hidden (Xiaomi Notes style:
 * a collapsed node shows how many subtopics it hides). It was added in format v2; maps saved by
 * older versions decode with nothing collapsed.
 */
data class MindMapData(
    val nodes: List<MapNode>,
    val next: Int,
    val collapsed: Set<Int> = emptySet()
) {
    val root: MapNode get() = nodes.first { it.parent == -1 }

    fun children(id: Int): List<MapNode> = nodes.filter { it.parent == id }

    fun addChild(parentId: Int): Pair<MindMapData, Int> {
        val n = MapNode(next, parentId, "")
        // Adding under a collapsed parent opens it, so the new node is visible right away.
        return copy(nodes = nodes + n, next = next + 1, collapsed = collapsed - parentId) to n.id
    }

    /** A sibling shares the parent. The root has no sibling, so a child is added instead. */
    fun addSibling(id: Int): Pair<MindMapData, Int> {
        val node = nodes.firstOrNull { it.id == id } ?: return this to id
        return addChild(if (node.parent == -1) node.id else node.parent)
    }

    fun rename(id: Int, text: String): MindMapData =
        copy(nodes = nodes.map { if (it.id == id) it.copy(text = text) else it })

    /** Sets the node's text colour; 0 restores the default. */
    fun recolor(id: Int, color: Int): MindMapData =
        copy(nodes = nodes.map { if (it.id == id) it.copy(color = color) else it })

    /** All nodes under [id], not including [id] itself. */
    fun descendants(id: Int): Set<Int> {
        val out = mutableSetOf<Int>()
        var frontier = listOf(id)
        while (frontier.isNotEmpty()) {
            val nextF = nodes.filter { it.parent in frontier }.map { it.id }
            out.addAll(nextF)
            frontier = nextF
        }
        return out
    }

    /** Removes the node and everything under it. The root cannot be deleted. */
    fun delete(id: Int): MindMapData {
        val node = nodes.firstOrNull { it.id == id } ?: return this
        if (node.parent == -1) return this
        val gone = descendants(id) + id
        return copy(nodes = nodes.filter { it.id !in gone }, collapsed = collapsed - gone)
    }

    /** True when no ancestor of the node is collapsed. The root is always visible. */
    fun isVisible(id: Int): Boolean {
        var cur = nodes.firstOrNull { it.id == id } ?: return false
        while (cur.parent != -1) {
            if (cur.parent in collapsed) return false
            cur = nodes.firstOrNull { it.id == cur.parent } ?: return false
        }
        return true
    }

    fun visibleNodes(): List<MapNode> = nodes.filter { isVisible(it.id) }

    /** The map with hidden subtrees removed; lay this out to place only what is on screen. */
    fun visible(): MindMapData = copy(nodes = visibleNodes())

    /** Collapse or expand a node. Only nodes with children can collapse. */
    fun toggleCollapsed(id: Int): MindMapData {
        if (children(id).isEmpty()) return this
        return copy(collapsed = if (id in collapsed) collapsed - id else collapsed + id)
    }

    /** How many subtopics sit under [id] (used for the collapsed badge). */
    fun hiddenCount(id: Int): Int = descendants(id).size

    /**
     * Re-parents [id] under [newParent] (Xiaomi Notes style drag to rearrange). Refused, returning
     * the same map, when the node is the root, the target is missing, the target is the node
     * itself or inside its own subtree, or the node is already there. Collapsed nodes on the path
     * to the new parent open so the moved branch stays visible.
     */
    fun move(id: Int, newParent: Int): MindMapData {
        val node = nodes.firstOrNull { it.id == id } ?: return this
        if (node.parent == -1 || node.parent == newParent) return this
        if (nodes.none { it.id == newParent }) return this
        if (newParent == id || newParent in descendants(id)) return this
        var open = collapsed - newParent
        var cur = nodes.first { it.id == newParent }
        while (cur.parent != -1) {
            open = open - cur.parent
            cur = nodes.firstOrNull { it.id == cur.parent } ?: break
        }
        // Re-append the node so it becomes the last child of its new parent, like addChild does.
        val entry = node.copy(parent = newParent)
        return copy(
            nodes = nodes.filter { it.id != id } + entry,
            collapsed = open
        )
    }

    /**
     * Index of the node's top-level branch: the position of its depth-1 ancestor among the root's
     * children, or -1 for the root itself. Drives the per-branch colours.
     */
    fun branchIndex(id: Int): Int {
        var cur = nodes.firstOrNull { it.id == id } ?: return -1
        if (cur.parent == -1) return -1
        while (true) {
            val p = nodes.firstOrNull { it.id == cur.parent } ?: return -1
            if (p.parent == -1) break
            cur = p
        }
        return children(root.id).indexOfFirst { it.id == cur.id }
    }

    /** Depth-first list of the visible nodes, skipping collapsed subtrees. Drives the outline view. */
    fun outlineOrder(): List<MapNode> {
        val out = ArrayList<MapNode>(nodes.size)
        fun walk(id: Int) {
            val n = nodes.firstOrNull { it.id == id } ?: return
            out.add(n)
            if (n.id in collapsed) return
            for (c in children(n.id)) walk(c.id)
        }
        walk(root.id)
        return out
    }
}

data class NodePos(val id: Int, val depth: Int, val row: Float)

object MindMapCodec {
    fun newMap(rootText: String) = MindMapData(listOf(MapNode(0, -1, rootText)), 1)

    fun encode(m: MindMapData): String {
        val arr = JSONArray()
        for (n in m.nodes) arr.put(JSONObject().put("i", n.id).put("p", n.parent).put("t", n.text).put("c", n.color))
        val col = JSONArray()
        for (c in m.collapsed) col.put(c)
        return JSONObject().put("v", 2).put("next", m.next).put("nodes", arr).put("collapsed", col).toString()
    }

    fun decode(json: String): MindMapData {
        return try {
            val o = JSONObject(json)
            val arr = o.getJSONArray("nodes")
            val nodes = (0 until arr.length()).map {
                val n = arr.getJSONObject(it)
                MapNode(n.getInt("i"), n.getInt("p"), n.getString("t"), n.optInt("c", 0))
            }
            if (nodes.none { it.parent == -1 }) newMap("") else {
                val ids = nodes.map { it.id }.toSet()
                val colArr = o.optJSONArray("collapsed")
                val collapsed = if (colArr == null) {
                    emptySet()
                } else {
                    (0 until colArr.length()).map { colArr.getInt(it) }.filter { it in ids }.toSet()
                }
                MindMapData(nodes, o.getInt("next"), collapsed)
            }
        } catch (e: Exception) {
            newMap("")
        }
    }

    /** Tree layout: depth is the column, leaves take consecutive rows, a parent sits between its children. */
    fun layout(m: MindMapData): Map<Int, NodePos> {
        val out = LinkedHashMap<Int, NodePos>()
        var nextRow = 0f
        fun place(id: Int, depth: Int): Float {
            val kids = m.children(id)
            val row = if (kids.isEmpty()) {
                val r = nextRow
                nextRow += 1f
                r
            } else {
                val rows = kids.map { place(it.id, depth + 1) }
                (rows.first() + rows.last()) / 2f
            }
            out[id] = NodePos(id, depth, row)
            return row
        }
        place(m.root.id, 0)
        return out
    }
}

/**
 * The ink layer of one text note, wrapped with a fingerprint of what the note looked like when the
 * ink was drawn (text + font + size + width bucket, computed by the editor). If the fingerprint no
 * longer matches, the ink may no longer point at the words it circled, and the UI flags it instead
 * of silently showing circles around the wrong words.
 */
object NoteInkCodec {
    data class Decoded(val strokes: List<InkStroke>, val fingerprint: String?)

    fun encode(strokes: List<InkStroke>, fingerprint: String?): String {
        val o = JSONObject(DrawingCodec.encode(strokes))
        if (fingerprint != null) o.put("fp", fingerprint)
        return o.toString()
    }

    fun decode(json: String): Decoded {
        if (json.isBlank()) return Decoded(emptyList(), null)
        return try {
            val o = JSONObject(json)
            Decoded(DrawingCodec.decode(json), if (o.has("fp")) o.getString("fp") else null)
        } catch (e: Exception) {
            Decoded(emptyList(), null)
        }
    }

    /**
     * Stale whenever alignment is not proven: the fingerprints differ, or there is no stored
     * fingerprint at all (unknown alignment). Only an exact match is treated as aligned.
     */
    fun isStale(stored: String?, current: String): Boolean = stored != current
}
