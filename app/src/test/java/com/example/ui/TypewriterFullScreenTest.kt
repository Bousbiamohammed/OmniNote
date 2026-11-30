package com.example.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.NoteEntity
import com.example.ui.screens.NoteEditorScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TypewriterFullScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun snap(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        File("build/outputs/pixel").mkdirs()
        FileOutputStream(File("build/outputs/pixel", name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun typewriterNoteHidesChromeAndMoreBringsItBack() {
        val note = NoteEntity(id = 5, title = "Diary", content = "<!--omni-style:1,0,8,12,1-->\nDear diary")
        rule.setContent {
            NoteEditorScreen(
                initialNote = note, allNotes = emptyList(), backlinks = emptyList(),
                onSaveNote = {}, onDeleteNote = {}, onTogglePin = {}, onToggleArchive = {},
                onWikiLinkClick = {}, onBack = {}
            )
        }
        rule.waitForIdle()
        snap("tw_fullscreen.png")
        val d = rule.density.density
        rule.onNodeWithTag("typewriter_minimal_bar").assertIsDisplayed()
        assertTrue("tabs hidden", rule.onAllNodesWithTagCount("tab_edit") == 0)
        assertTrue("toggle row hidden", rule.onAllNodesWithTagCount("typewriter_toggle") == 0)
        val paper = rule.onNodeWithTag("typewriter_paper").fetchSemanticsNode().boundsInRoot
        assertTrue("paper starts within 100dp of the top, got ${paper.top / d}", paper.top / d < 100f)
        rule.onNodeWithTag("typewriter_options_handle").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("typewriter_options_done").assertIsDisplayed()
        rule.onNodeWithTag("typewriter_lamp_toggle").assertIsDisplayed()
        rule.onNodeWithTag("typewriter_paper_0").performClick()
        rule.onNodeWithTag("typewriter_options_done").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("typewriter_more_handle").performClick()
        rule.waitForIdle()
        snap("tw_chrome_back.png")
        rule.onNodeWithTag("tab_edit").assertIsDisplayed()
        rule.onNodeWithTag("typewriter_full_screen").performClick()
        rule.waitForIdle()
        assertTrue("minimal bar returns", rule.onAllNodesWithTagCount("typewriter_minimal_bar") == 1)
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTagCount(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size
}
