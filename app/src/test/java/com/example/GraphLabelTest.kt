package com.example

import com.example.model.GraphNode
import com.example.model.graphFitTransform
import com.example.model.planGraphLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphLabelTest {
    // Estimate geometry mirroring planGraphLabels; keep in sync.
    private data class R(val l: Float, val t: Float, val r: Float, val b: Float) {
        fun hit(o: R) = l < o.r && r > o.l && t < o.b && b > o.t
    }

    private fun rect(n: GraphNode, scale: Float, cxOff: Float, byOff: Float): R {
        val title = if (n.title.length > 20) n.title.take(18) + "…" else n.title
        val textSize = (14f * scale).coerceIn(12f, 26f)
        val w = title.length * textSize * 0.62f
        val padH = 8f * scale
        val padV = 4f * scale
        val cx = n.x * scale + cxOff
        val by = n.y * scale + byOff
        return R(cx - w / 2f - padH, by - 0.8f * textSize - padV, cx + w / 2f + padH, by + 0.2f * textSize + padV)
    }

    private val ring = (0 until 10).map { i ->
        val angle = (i.toFloat() / 10) * 2f * Math.PI.toFloat()
        val dist = 160f + (i % 4) * 55f
        GraphNode(i + 1L, "Sample note $i", "", "",
            x = kotlin.math.cos(angle) * dist, y = kotlin.math.sin(angle) * dist,
            radius = 24f, totalConnections = if (i < 2) 1 else 0)
    }

    @Test
    fun `labels never overlap and most are placed`() {
        val s = graphFitTransform(ring, 720, 1480)!!.first
        val plan = planGraphLabels(ring, s, null, emptySet(), "")
        assertTrue(plan.size >= 8)
        val rects = plan.values.map { pl -> rect(ring.first { it.id == pl.nodeId }, s, pl.cxOffset, pl.baselineOffset) }
        for (i in rects.indices) for (j in i + 1 until rects.size) {
            assertFalse(rects[i].hit(rects[j]))
        }
    }

    @Test
    fun `no label covers another node center`() {
        val s = graphFitTransform(ring, 720, 1480)!!.first
        val plan = planGraphLabels(ring, s, null, emptySet(), "")
        plan.values.forEach { pl ->
            val r = rect(ring.first { it.id == pl.nodeId }, s, pl.cxOffset, pl.baselineOffset)
            ring.filter { it.id != pl.nodeId }.forEach { n ->
                val cx = n.x * s; val cy = n.y * s
                assertFalse(cx > r.l && cx < r.r && cy > r.t && cy < r.b)
            }
        }
    }

    @Test
    fun `focus keeps selected and connected labels only`() {
        val plan = planGraphLabels(ring, 1f, 1L, setOf(2L), "")
        assertEquals(setOf(1L, 2L), plan.keys)
    }

    @Test
    fun `stacked nodes never produce overlapping labels`() {
        val stacked = (0 until 10).map { i -> GraphNode(i + 1L, "Stacked $i", "", "", x = 0f, y = 0f, radius = 24f) }
        val plan = planGraphLabels(stacked, 1f, null, emptySet(), "")
        assertTrue(plan.isNotEmpty())
        val rects = plan.values.map { pl -> rect(stacked.first { it.id == pl.nodeId }, 1f, pl.cxOffset, pl.baselineOffset) }
        for (i in rects.indices) for (j in i + 1 until rects.size) {
            assertFalse(rects[i].hit(rects[j]))
        }
    }

    @Test
    fun `zoomed out below label threshold shows no labels`() {
        assertTrue(planGraphLabels(ring, 0.4f, null, emptySet(), "").isEmpty())
    }
}
