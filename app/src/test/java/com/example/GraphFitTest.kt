package com.example

import com.example.model.GraphNode
import com.example.model.graphFitTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphFitTest {
    private val n1 = GraphNode(1, "A", "", "", x = -600f, y = -50f)
    private val n2 = GraphNode(2, "B", "", "", x = 600f, y = 50f)

    @Test
    fun `fit frames both far-apart nodes including radius`() {
        val (s, px, py) = graphFitTransform(listOf(n1, n2), 1080, 2400)!!
        fun sx(x: Float) = 1080 / 2f + px + x * s
        fun sy(y: Float) = 2400 / 2f + py + y * s
        assertTrue(sx(n1.x - n1.radius) >= 0f)
        assertTrue(sx(n2.x + n2.radius) <= 1080f)
        assertTrue(sy(-50f - 24f) >= 0f && sy(50f + 24f) <= 2400f)
        assertTrue(s in 0.25f..1.6f)
    }

    @Test
    fun `fit centers a single node`() {
        val (s, px) = graphFitTransform(listOf(n1), 1080, 2400)!!
        assertEquals(540f, 1080 / 2f + px + n1.x * s, 1f)
    }

    @Test
    fun `fit clamps scale on huge spread and handles empty input`() {
        val far = GraphNode(3, "C", "", "", x = 50000f, y = 0f)
        assertEquals(0.25f, graphFitTransform(listOf(n1, far), 1080, 2400)!!.first, 0.0001f)
        assertNull(graphFitTransform(emptyList(), 1080, 2400))
        assertNull(graphFitTransform(listOf(n1), 0, 0))
    }
}
