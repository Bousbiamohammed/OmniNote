package com.example.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.screens.TypewriterPaperView
import com.example.ui.screens.applyRoundKey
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

class RoundKeyLogicTest {
    @Test fun insertBackspaceReturn() {
        var v = TextFieldValue("", TextRange(0))
        v = applyRoundKey(v, "a"); v = applyRoundKey(v, "b"); v = applyRoundKey(v, "\n"); v = applyRoundKey(v, "c")
        assertEquals("ab\nc", v.text)
        v = applyRoundKey(v, "\b")
        assertEquals("ab\n", v.text)
        assertEquals(3, v.selection.start)
        assertEquals("", applyRoundKey(TextFieldValue("", TextRange(0)), "\b").text)
    }
}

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

    private fun show(text: String, keys: Boolean) = rule.setContent {
        TypewriterPaperView(
            title = "My note", onTitleChange = {},
            contentValue = TextFieldValue(text, TextRange(text.length)), onContentChange = {},
            machine = true, paperIdx = 5, sound = false, roundKeys = keys
        )
    }

    @Test fun carriageAndMachineRender() {
        show("Dear diary,\nthe quick brown fox jumps", false)
        snap("mech_system_keyboard_mode.png")
        val bar = rule.onNodeWithTag("typewriter_guide_bar").fetchSemanticsNode().boundsInRoot
        val machine = rule.onNodeWithTag("typewriter_machine").fetchSemanticsNode().boundsInRoot
        assertTrue("carriage bar sits above the machine", bar.bottom <= machine.top + 2f)
    }

    @Test fun machineKeysAreTheInput() {
        val typed = androidx.compose.runtime.mutableStateOf(TextFieldValue("", TextRange(0)))
        rule.setContent {
            TypewriterPaperView(
                title = "My note", onTitleChange = {},
                contentValue = typed.value, onContentChange = { typed.value = it },
                machine = false, paperIdx = 5, sound = false, roundKeys = true
            )
        }
        snap("mech_machine_keys_default.png")
        val node = rule.onNodeWithTag("typewriter_machine")
        val b = node.fetchSemanticsNode().boundsInRoot
        val d = rule.density.density
        val sc = b.height / (124 * d)
        val layout = com.example.ui.screens.machineKeyLayout(b.width / sc, d)
        fun tap(label: String) {
            val k = layout.first { it.label == label }
            node.performTouchInput { click(androidx.compose.ui.geometry.Offset(k.cx * sc, k.cy * sc)) }
            rule.waitForIdle()
        }
        tap("Q"); tap("A"); tap("\u21B5"); tap("B"); tap("\u232B"); tap("M")
        assertEquals("qa\nm", typed.value.text)
        // space bar
        val sp = com.example.ui.screens.machineSpaceBar(b.width / sc, d)
        node.performTouchInput { click(androidx.compose.ui.geometry.Offset((sp[0] + sp[2] / 2) * sc, (sp[1] + 4 * d) * sc)) }
        rule.waitForIdle()
        assertEquals("qa\nm ", typed.value.text)
        snap("mech_machine_keys_typed.png")
        assertTrue("machine is tall enough for touch, key pitch ${(b.width / sc - 36 * d) / 10f * sc / d}dp", (b.width / sc - 36 * d) / 10f * sc / d >= 26f)
    }
}
