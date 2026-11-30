package com.example.data

import com.example.ui.canvas.DrawingCodec
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sample drawing stores stroke widths as a fraction of the page width (like the pen chips: 0.0025..0.03, marker x2.4). */
// org.json is an Android stub on the plain JVM (decode returns empty), so run under Robolectric.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DemoSeedDrawingTest {
    @Test fun sampleDrawingStrokesUseNormalizedWidthsAndStayOnThePage() {
        val strokes = DrawingCodec.decode(DemoSeedData.drawingJson)
        assertTrue("sample drawing must decode to strokes", strokes.size >= 5)
        for (s in strokes) {
            assertTrue("width ${s.width} must be a fraction of the page width, not pixels", s.width > 0f && s.width <= 0.08f)
            assertTrue(s.points.size >= 4 && s.points.size % 2 == 0)
            assertTrue("points must be inside the page", s.points.all { it in 0f..1.5f })
        }
        // the widest stroke may not cover more than about a twelfth of the page width
        assertTrue(strokes.maxOf { it.width } < 0.05f)
    }
}
