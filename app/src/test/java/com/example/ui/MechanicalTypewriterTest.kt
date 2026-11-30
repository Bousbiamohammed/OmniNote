package com.example.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.screens.TypewriterPaperView
import org.junit.Assert.assertEquals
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
class MechanicalTypewriterRenderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun snap(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        File("build/outputs/pixel").mkdirs()
        FileOutputStream(File("build/outputs/pixel", name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(text: String) = rule.setContent {
        TypewriterPaperView(
            title = "My note", onTitleChange = {},
            contentValue = TextFieldValue(text, TextRange(text.length)), onContentChange = {},
            machine = true, paperIdx = 5, sound = false
        )
    }

    @Test fun carriageAndMachineRender() {
        show("Dear diary,\nthe quick brown fox jumps")
        snap("mech_system_keyboard_mode.png")
        val bar = rule.onNodeWithTag("typewriter_guide_bar").fetchSemanticsNode().boundsInRoot
        val machine = rule.onNodeWithTag("typewriter_machine").fetchSemanticsNode().boundsInRoot
        assertTrue("carriage bar sits above the machine", bar.bottom <= machine.top + 2f)
    }

    // System keyboard open: adjustResize leaves about 470dp of a 780dp screen for the app.
    @Config(sdk = [36], qualifiers = "w360dp-h470dp-xxhdpi")
    @Test fun keyboardOpenFrame() {
        show("Dear diary,\nthe quick brown fox jumps")
        snap("mech_keyboard_open.png")
        val machine = rule.onNodeWithTag("typewriter_machine").fetchSemanticsNode().boundsInRoot
        assertTrue("machine strip is visible and non-empty", machine.height > 100f)
    }
}
