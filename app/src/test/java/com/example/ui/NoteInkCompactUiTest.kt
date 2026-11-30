package com.example.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.canvas.NoteInkCodec
import com.example.ui.canvas.NoteInkCompactToolbar
import com.example.ui.canvas.NoteInkOverlay
import com.example.ui.canvas.NoteInkState
import com.example.ui.canvas.NoteInkToolbar
import com.example.ui.canvas.InkStroke
import com.example.ui.canvas.rememberNoteInkTools
import com.example.ui.components.NoteStyle
import com.example.ui.screens.EditContentView
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** 320x640dp phone in drawing mode: the compact repair must leave a useful text viewport. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteInkCompactUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fp = "fp|0|0|13|1.00"
    private val json = NoteInkCodec.encode(
        listOf(InkStroke(0xFFB4A7D6.toInt(), 0.012f, listOf(0.1f, 0.3f, 0.9f, 0.3f))), fp
    )

    private fun render(annotating: Boolean, compact: Boolean) {
        rule.setContent {
            val tools = rememberNoteInkTools()
            val state = remember { NoteInkState(json, fp) {} }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    EditContentView(
                        title = "Ink Check", onTitleChange = {}, emoji = "📝", onEmojiClick = {},
                        tagsText = "", onTagsChange = {},
                        contentValue = TextFieldValue("line one of the note\nline two of the note\nline three"),
                        onContentChange = {}, noteStyle = NoteStyle(), onStyleChange = {},
                        showBacklinks = false, backlinks = emptyList(), onSelectBacklink = {},
                        contentOverlay = { NoteInkOverlay(state, active = true, tools = tools, modifier = Modifier.matchParentSize()) },
                        annotating = annotating
                    )
                }
                if (compact) NoteInkCompactToolbar(state, tools) else Box(Modifier.testTag("note_ink_toolbar")) { NoteInkToolbar(state, tools) }
            }
        }
        rule.waitForIdle()
    }

    private fun snap(name: String) {
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        File("build/outputs/pixel").mkdirs()
        FileOutputStream(File("build/outputs/pixel", name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun compactDrawingModeKeepsTextViewport() {
        render(annotating = true, compact = true)
        snap("ink_compact_320x640.png")
        val d = rule.density.density
        val overlay = rule.onNodeWithTag("note_ink_overlay").fetchSemanticsNode().boundsInRoot
        val bar = rule.onNodeWithTag("note_ink_compact_toolbar").fetchSemanticsNode().boundsInRoot
        val rootH = rule.activity.window.decorView.height / d
        assertTrue("toolbar at most 100dp, got ${bar.height / d}", bar.height / d <= 100f)
        assertTrue("text box top visible, starts at ${overlay.top / d}dp", overlay.top / d < 120f)
        assertTrue("text viewport >= 250dp, got ${(minOf(overlay.bottom, bar.top) - overlay.top) / d} of $rootH", (minOf(overlay.bottom, bar.top) - overlay.top) / d >= 250f)
    }

    @Test
    fun previousLayoutForComparison() {
        render(annotating = false, compact = false)
        snap("ink_previous_320x640.png")
        val d = rule.density.density
        val overlay = rule.onNodeWithTag("note_ink_overlay").fetchSemanticsNode().boundsInRoot
        val bar = rule.onNodeWithTag("note_ink_toolbar").fetchSemanticsNode().boundsInRoot
        println("PREV overlay top=${overlay.top / d} toolbarH=${bar.height / d}")
    }
}
