package com.example.ui.canvas

import org.json.JSONArray
import org.json.JSONObject

/** One pen stroke. Points are x,y pairs divided by the canvas width, so strokes scale to any screen. */
data class InkStroke(val color: Int, val width: Float, val points: List<Float>)

object DrawingCodec {
    fun encode(strokes: List<InkStroke>): String {
        val arr = JSONArray()
        for (s in strokes) {
            val p = JSONArray()
            for (v in s.points) p.put(v.toDouble())
            arr.put(JSONObject().put("c", s.color).put("w", s.width.toDouble()).put("p", p))
        }
        return JSONObject().put("v", 1).put("strokes", arr).toString()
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
                    points = (0 until p.length()).map { p.getDouble(it).toFloat() }
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

data class MapNode(val id: Int, val parent: Int, val text: String)

data class MindMapData(val nodes: List<MapNode>, val next: Int) {
    val root: MapNode get() = nodes.first { it.parent == -1 }

    fun children(id: Int): List<MapNode> = nodes.filter { it.parent == id }

    fun addChild(parentId: Int): Pair<MindMapData, Int> {
        val n = MapNode(next, parentId, "")
        return MindMapData(nodes + n, next + 1) to n.id
    }

    /** A sibling shares the parent. The root has no sibling, so a child is added instead. */
    fun addSibling(id: Int): Pair<MindMapData, Int> {
        val node = nodes.firstOrNull { it.id == id } ?: return this to id
        return addChild(if (node.parent == -1) node.id else node.parent)
    }

    fun rename(id: Int, text: String): MindMapData =
        MindMapData(nodes.map { if (it.id == id) it.copy(text = text) else it }, next)

    /** Removes the node and everything under it. The root cannot be deleted. */
    fun delete(id: Int): MindMapData {
        val node = nodes.firstOrNull { it.id == id } ?: return this
        if (node.parent == -1) return this
        val gone = mutableSetOf(id)
        var grew = true
        while (grew) {
            grew = false
            for (n in nodes) if (n.parent in gone && gone.add(n.id)) grew = true
        }
        return MindMapData(nodes.filter { it.id !in gone }, next)
    }
}

data class NodePos(val id: Int, val depth: Int, val row: Float)

object MindMapCodec {
    fun newMap(rootText: String) = MindMapData(listOf(MapNode(0, -1, rootText)), 1)

    fun encode(m: MindMapData): String {
        val arr = JSONArray()
        for (n in m.nodes) arr.put(JSONObject().put("i", n.id).put("p", n.parent).put("t", n.text))
        return JSONObject().put("v", 1).put("next", m.next).put("nodes", arr).toString()
    }

    fun decode(json: String): MindMapData {
        return try {
            val o = JSONObject(json)
            val arr = o.getJSONArray("nodes")
            val nodes = (0 until arr.length()).map {
                val n = arr.getJSONObject(it)
                MapNode(n.getInt("i"), n.getInt("p"), n.getString("t"))
            }
            if (nodes.none { it.parent == -1 }) newMap("") else MindMapData(nodes, o.getInt("next"))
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
