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

    private fun rect(title: String, n: GraphNode, scale: Float, cxOff: Float, byOff: Float, bold: Boolean = false, m: com.example.model.GraphLabelMeasure = com.example.model.ConservativeGraphLabelMeasure): R {
        val textSize = (14f * scale).coerceIn(12f, 26f)
        val w = m.width(title, textSize, bold)
        val padH = 8f * scale
        val padV = 4f * scale
        val cx = n.x * scale + cxOff
        val by = n.y * scale + byOff
        return R(cx - w / 2f - padH, by + m.ascent(textSize) - padV, cx + w / 2f + padH, by + m.descent(textSize) + padV)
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
        val rects = plan.values.map { pl -> rect(pl.title, ring.first { it.id == pl.nodeId }, s, pl.cxOffset, pl.baselineOffset) }
        for (i in rects.indices) for (j in i + 1 until rects.size) {
            assertFalse(rects[i].hit(rects[j]))
        }
    }

    @Test
    fun `no label covers another node center`() {
        val s = graphFitTransform(ring, 720, 1480)!!.first
        val plan = planGraphLabels(ring, s, null, emptySet(), "")
        plan.values.forEach { pl ->
            val r = rect(pl.title, ring.first { it.id == pl.nodeId }, s, pl.cxOffset, pl.baselineOffset)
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
        val rects = plan.values.map { pl -> rect(pl.title, stacked.first { it.id == pl.nodeId }, 1f, pl.cxOffset, pl.baselineOffset) }
        for (i in rects.indices) for (j in i + 1 until rects.size) {
            assertFalse(rects[i].hit(rects[j]))
        }
    }

    @Test
    fun `zoomed out below label threshold shows no labels`() {
        assertTrue(planGraphLabels(ring, 0.4f, null, emptySet(), "").isEmpty())
    }

    @Test
    fun `placed labels stay fully inside the viewport`() {
        val fit = graphFitTransform(ring, 720, 1480)!!
        val plan = planGraphLabels(ring, fit.first, null, emptySet(), "",
            viewportWidth = 720, viewportHeight = 1480, panX = fit.second, panY = fit.third)
        assertTrue(plan.size >= 8)
        val vl = -720 / 2f - fit.second; val vr = 720 / 2f - fit.second
        val vt = -1480 / 2f - fit.third; val vb = 1480 / 2f - fit.third
        plan.values.forEach { pl ->
            val r = rect(pl.title, ring.first { it.id == pl.nodeId }, fit.first, pl.cxOffset, pl.baselineOffset)
            assertTrue(r.l >= vl && r.r <= vr && r.t >= vt && r.b <= vb)
        }
    }

    @Test
    fun `planner respects the supplied measurer for wide glyphs`() {
        val wide = object : com.example.model.GraphLabelMeasure {
            override fun width(title: String, textSize: Float, bold: Boolean) = title.length * textSize * 1.3f
            override fun ascent(textSize: Float) = -1.0f * textSize
            override fun descent(textSize: Float) = 0.4f * textSize
        }
        val narrowPlan = planGraphLabels(ring, 1f, null, emptySet(), "")
        val widePlan = planGraphLabels(ring, 1f, null, emptySet(), "", wide)
        val rects = widePlan.values.map { pl ->
            rect(pl.title, ring.first { it.id == pl.nodeId }, 1f, pl.cxOffset, pl.baselineOffset, m = wide)
        }
        for (i in rects.indices) for (j in i + 1 until rects.size) {
            assertFalse(rects[i].hit(rects[j]))
        }
        assertTrue(widePlan.size <= narrowPlan.size)
    }

    @Test
    fun `edge node gets shortened in-viewport label, never clipped`() {
        val edge = GraphNode(50, "A very long English practice title here", "", "", x = 330f, y = 0f, radius = 24f)
        val plan = planGraphLabels(listOf(edge), 1f, null, emptySet(), "",
            viewportWidth = 720, viewportHeight = 1480, panX = 0f, panY = 0f)
        val pl = plan[50L]!!
        val r = rect(pl.title, edge, 1f, pl.cxOffset, pl.baselineOffset)
        assertTrue(r.l >= -360f && r.r <= 360f && r.t >= -740f && r.b <= 740f)
        assertTrue(pl.title.length < edge.title.length)
    }

    @Test
    fun `off-screen selected node gets no pill and focus dims the rest`() {
        // Selected node is fully off-screen: its title shows in the detail card, and the
        // focus rule dims every unrelated node, so no pills are planned at all.
        val far = GraphNode(51, "Far away", "", "", x = 5000f, y = 0f, radius = 24f)
        val edge = GraphNode(50, "Edge", "", "", x = 330f, y = 0f, radius = 24f)
        val plan = planGraphLabels(listOf(far, edge), 1f, 51L, emptySet(), "",
            viewportWidth = 720, viewportHeight = 1480, panX = 0f, panY = 0f)
        assertFalse(plan.containsKey(51L))
        assertFalse(plan.containsKey(50L))
    }

    @Test
    fun `unselected off-screen node gets no pill while on-screen nodes keep theirs`() {
        // No selection: the off-screen node is skipped, the on-screen node is unaffected.
        val far = GraphNode(51, "Far away", "", "", x = 5000f, y = 0f, radius = 24f)
        val edge = GraphNode(50, "Edge", "", "", x = 330f, y = 0f, radius = 24f)
        val plan = planGraphLabels(listOf(far, edge), 1f, null, emptySet(), "",
            viewportWidth = 720, viewportHeight = 1480, panX = 0f, panY = 0f)
        assertFalse(plan.containsKey(51L))
        assertTrue(plan.containsKey(50L))
    }

    @Test
    fun `selected label always placed even when nodes are stacked`() {
        val stacked = (0 until 10).map { i -> GraphNode(i + 1L, "Stacked $i", "", "", x = 0f, y = 0f, radius = 24f) }
        val plan = planGraphLabels(stacked, 1f, 3L, emptySet(), "")
        assertTrue(plan.containsKey(3L))
    }

    @Test
    fun `selected on-screen edge node always gets a pill inside the viewport`() {
        val far = GraphNode(51, "Far away", "", "", x = 5000f, y = 0f, radius = 24f)
        val edge = GraphNode(50, "Edge", "", "", x = 330f, y = 0f, radius = 24f)
        val plan = planGraphLabels(listOf(far, edge), 1f, 50L, emptySet(), "",
            viewportWidth = 720, viewportHeight = 1480, panX = 0f, panY = 0f)
        assertTrue(plan.containsKey(50L))
        assertFalse(plan.containsKey(51L))
        val pl = plan[50L]!!
        val r = rect(pl.title, edge, 1f, pl.cxOffset, pl.baselineOffset)
        assertTrue(r.l >= -360f && r.r <= 360f && r.t >= -740f && r.b <= 740f)
    }
}
