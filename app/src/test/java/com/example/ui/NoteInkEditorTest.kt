package com.example.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.canvas.InkStroke
import com.example.ui.canvas.NoteInkCodec
import com.example.ui.canvas.NoteInkOverlay
import com.example.ui.canvas.NoteInkState
import com.example.ui.canvas.rememberNoteInkTools
import com.example.ui.components.NoteStyle
import com.example.ui.screens.EditContentView
import com.example.ui.screens.noteInkFingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

class NoteInkFingerprintTest {
    @Test
    fun fingerprintChangesOnEachLayoutDimension() {
        val base = noteInkFingerprint("hello", 0, 1, 720, 1.0f)
        assertEquals(base, noteInkFingerprint("hello", 0, 1, 720, 1.0f))
        assertNotEquals(base, noteInkFingerprint("hello!", 0, 1, 720, 1.0f))
        assertNotEquals(base, noteInkFingerprint("hello", 1, 1, 720, 1.0f))
        assertNotEquals(base, noteInkFingerprint("hello", 0, 2, 720, 1.0f))
        assertNotEquals(base, noteInkFingerprint("hello", 0, 1, 1080, 1.0f))
        assertNotEquals(base, noteInkFingerprint("hello", 0, 1, 720, 1.3f))
        // Width bucket: 8dp-class jitter inside one bucket must not flag stale.
        assertEquals(base, noteInkFingerprint("hello", 0, 1, 730, 1.0f))
    }
}

/** Pixel proof that the editor wiring actually draws stored ink over the note content. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteInkEditorPixelTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("build/outputs/pixel")

    @Test
    fun inkOverlayRendersOverEditorContent() {
        // One horizontal lavender stroke across the content box (coords normalized to box width).
        val fp = "fp|0|0|13|1.00"
        val json = NoteInkCodec.encode(
            listOf(InkStroke(0xFFB4A7D6.toInt(), 0.012f, listOf(0.1f, 0.3f, 0.9f, 0.3f))),
            fp
        )
        rule.setContent {
            EditContentView(
                title = "Annotated note",
                onTitleChange = {},
                emoji = "📝",
                onEmojiClick = {},
                tagsText = "",
                onTagsChange = {},
                contentValue = TextFieldValue("line one of the note\nline two of the note\nline three"),
                onContentChange = {},
                noteStyle = NoteStyle(),
                onStyleChange = {},
                showBacklinks = false,
                backlinks = emptyList(),
                onSelectBacklink = {},
                contentOverlay = {
                    val state = androidx.compose.runtime.remember { NoteInkState(json, fp) {} }
                    NoteInkOverlay(
                        state,
                        active = false,
                        tools = rememberNoteInkTools(),
                        modifier = Modifier.matchParentSize()
                    )
                },
                onContentWidth = {}
            )
        }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        outDir.mkdirs()
        FileOutputStream(File(outDir, "editor_ink_overlay.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val b = rule.onNodeWithTag("note_ink_overlay").fetchSemanticsNode().boundsInWindow
        var lavender = 0
        for (y in b.top.toInt() until b.bottom.toInt().coerceAtMost(bmp.height - 1)) {
            for (x in b.left.toInt() until b.right.toInt().coerceAtMost(bmp.width - 1)) {
                val px = bmp.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val bl = px and 0xFF
                // Lavender stroke (0xB4A7D6), alpha-blended over the page.
                if (kotlin.math.abs(r - 0xB4) < 45 && kotlin.math.abs(g - 0xA7) < 45 && kotlin.math.abs(bl - 0xD6) < 45) lavender++
            }
        }
        assertTrue("lavender stroke rendered over the content (lavender=$lavender)", lavender > 40)
    }
}
