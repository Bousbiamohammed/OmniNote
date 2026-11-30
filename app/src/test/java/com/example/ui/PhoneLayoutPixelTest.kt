package com.example.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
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

/**
 * Phone-size layout proof: renders the typewriter note at a realistic phone screen (360x780dp,
 * xxhdpi) with and without a simulated system-keyboard area (adjustResize: app shrinks to 480dp).
 * Checks the machine/paper proportions against the reference clip (~45% machine share) and that the
 * paper stays readable with the IME open. PNGs land in app/build/outputs/pixel/.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneLayoutPixelTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("build/outputs/pixel")

    private fun save(bmp: Bitmap, name: String) {
        outDir.mkdirs()
        FileOutputStream(File(outDir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun snap(name: String): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        save(bmp, name)
        return bmp
    }

    private val twelveLines = (1..12).joinToString("\n") { "typed line number $it of the note" }

    private val paper: @androidx.compose.runtime.Composable () -> Unit = {
        TypewriterPaperView(
        title = "My note",
        onTitleChange = {},
        contentValue = TextFieldValue(twelveLines, TextRange(twelveLines.length)),
        onContentChange = {},
        machine = true,
        lamp = false,
        paperIdx = 5,
        sound = false,
        dark = false,
        onToggleDark = {}
        )
    }

    // v4 photo machine: width / 1.54 (whole typebar fan), capped at 38% of the container, at least 84dp.
    private fun expectedMachineDp(containerDp: Float, widthDp: Float = 360f) = minOf(widthDp / 1.54f, containerDp * 0.38f).coerceAtLeast(84f)

    @Test
    fun imeOpenKeepsPaperReadableAndMachineVisible() {
        rule.setContent {
            Column(Modifier.fillMaxSize()) {
                // 300dp stand-in for the system keyboard (typical IME height at this screen size).
                Box(Modifier.fillMaxWidth().height(480.dp).testTag("paper_area")) { paper() }
                Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF303030)))
            }
        }
        val root = snap("phone_ime_open.png")
        val d = rule.density.density
        val area = rule.onNodeWithTag("paper_area").fetchSemanticsNode().boundsInRoot
        val machine = rule.onNodeWithTag("typewriter_machine").fetchSemanticsNode().boundsInRoot
        val bar = rule.onNodeWithTag("typewriter_guide_bar").fetchSemanticsNode().boundsInRoot

        assertEquals(480f, area.height / d, 2f)
        assertEquals(expectedMachineDp(area.height / d), machine.height / d, 3f)
        assertEquals("machine flush with the bottom of the shrunk app area", area.bottom, machine.bottom, 4f)
        assertTrue("guide bar stays in the paper area above the machine", bar.bottom <= machine.top + 2f)
        // Title row measures ~35dp; require at least 4 full text lines above the guide bar.
        val linesAboveBar = ((bar.top - area.top) / d - 35f) / 26f
        assertTrue("at least 4 text lines stay visible above the bar with IME open, got $linesAboveBar", linesAboveBar >= 4f)
        assertTrue("render captured", root.width > 0)
    }

    @Test
    fun imeClosedKeepsMachineCappedAndPaperLarge() {
        rule.setContent {
            Box(Modifier.fillMaxSize().testTag("paper_area")) { paper() }
        }
        val root = snap("phone_ime_closed.png")
        val d = rule.density.density
        val area = rule.onNodeWithTag("paper_area").fetchSemanticsNode().boundsInRoot
        val machine = rule.onNodeWithTag("typewriter_machine").fetchSemanticsNode().boundsInRoot

        assertEquals(expectedMachineDp(area.height / d), machine.height / d, 3f)
        assertTrue("machine capped so paper dominates with IME closed", machine.height / d <= 236f)  // v4: whole fan = width/1.54 = ~234dp at 360dp wide
        assertEquals(area.bottom, machine.bottom, 4f)
        assertTrue("render captured", root.width > 0)
    }
}
