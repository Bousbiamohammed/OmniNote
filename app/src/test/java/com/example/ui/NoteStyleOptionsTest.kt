package com.example.ui

import com.example.ui.components.NoteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteStyleOptionsTest {

    @Test fun optionListsOnlyGrowIndexesStayStable() {
        assertEquals(5, NoteStyle.SIZES.size) // 0..4
        assertEquals(11, NoteStyle.COLORS.size) // 0 Auto, 1..10
        assertEquals(13, NoteStyle.BACKGROUNDS.size) // 0 None, 1..12
    }

    @Test fun titleIsAlwaysBiggerThanBodyAndScales() {
        for (i in NoteStyle.SIZES.indices) {
            val s = NoteStyle(size = i)
            assertTrue("title size for body index $i", s.titleSizeSp >= 24f)
            assertTrue("title > body for index $i", s.titleSizeSp > s.fontSizeSp)
        }
        assertEquals(25.5f, NoteStyle(size = 1).titleSizeSp, 0.01f)
        assertEquals(54.4f, NoteStyle(size = 4).titleSizeSp, 0.01f)
    }

    @Test fun newOptionIndexesSurviveRoundTrip() {
        val style = NoteStyle(size = 4, color = 10, font = 9, bg = 12, tw = 2)
        val packed = NoteStyle.join(style, "body text")
        val (parsed, body) = NoteStyle.split(packed)
        assertEquals(style, parsed)
        assertEquals("body text", body)
    }

    @Test fun oldThreeFieldMarkersStillParse() {
        val (parsed, body) = NoteStyle.split("<!--omni-style:2,3,1-->\nhello")
        assertEquals(NoteStyle(size = 2, color = 3, font = 1), parsed)
        assertEquals("hello", body)
    }

    @Test fun pinkPaperMatchesTypewriterPink() {
        val pink = NoteStyle.BACKGROUNDS[11]
        assertEquals("Pink paper", pink.name)
    }
}
