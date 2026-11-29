package com.example.ui

import com.example.ui.components.NoteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NoteStyleFontIndexTest {
    @Test fun unknownFontIndexFallsBackToDefaultNeverToAnotherChoice() {
        assertNull(NoteStyle(font = 99).fontFamily)
        assertNull(NoteStyle(font = -3).fontFamily)
        assertNull(NoteStyle(font = NoteStyle.FONTS.size).fontFamily)
    }

    @Test fun everyListedFontIndexKeepsItsOwnFamily() {
        assertEquals(10, NoteStyle.FONTS.size) // 0..3 existing, 4..7 Arabic, 8 typewriter, 9 Arabic: indexes are stored in notes, never reorder
        for (i in 1 until NoteStyle.FONTS.size) assertNotNull("font $i", NoteStyle(font = i).fontFamily)
        assertNull(NoteStyle(font = 0).fontFamily)
    }
}
