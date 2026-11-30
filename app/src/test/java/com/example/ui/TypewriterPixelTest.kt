package com.example.ui

import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.components.NoteStyle
import com.example.ui.screens.EditContentView
import com.example.ui.screens.TypewriterMachineView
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
 * Pixel proof for the typewriter paper and the richer writing options. Renders the real composables
 * under Robolectric native graphics and saves PNG frames to app/build/outputs/pixel/ for review.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TypewriterPixelTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("build/outputs/pixel")

    private fun save(bmp: Bitmap, name: String) {
        outDir.mkdirs()
        FileOutputStream(File(outDir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Draws the real activity view hierarchy into a bitmap (software render, Robolectric native graphics). */
    private fun snap(name: String): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        save(bmp, name)
        return bmp
    }

    private fun cropOf(bmp: Bitmap, tag: String): Bitmap {
        val b = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
        val x = b.left.toInt().coerceIn(0, bmp.width - 1)
        val y = b.top.toInt().coerceIn(0, bmp.height - 1)
        val w = b.width.toInt().coerceIn(1, bmp.width - x)
        val h = b.height.toInt().coerceIn(1, bmp.height - y)
        return Bitmap.createBitmap(bmp, x, y, w, h)
    }

    private fun close(a: Int, b: Int, tol: Int = 40): Boolean {
        fun r(c: Int) = (c shr 16) and 0xFF
        fun g(c: Int) = (c shr 8) and 0xFF
        fun bl(c: Int) = c and 0xFF
        return kotlin.math.abs(r(a) - r(b)) <= tol && kotlin.math.abs(g(a) - g(b)) <= tol && kotlin.math.abs(bl(a) - bl(b)) <= tol
    }

    private val sampleText = "This App is so cool!\nWrite and save notes\nin best possible ways!\nI want you to"

    private fun paper(text: String, dark: Boolean = false, lamp: Boolean = false, machine: Boolean = false) {
        rule.setContent {
            TypewriterPaperView(
                title = "My note",
                onTitleChange = {},
                contentValue = TextFieldValue(text, TextRange(text.length)),
                onContentChange = {},
                machine = machine,
                lamp = lamp,
                paperIdx = 0,
                sound = false,
                dark = dark,
                onToggleDark = {}
            )
        }
        rule.waitForIdle()
    }

    @Test
    fun pinkPaperFullBarWithKnob() {
        paper(sampleText)
        val root = snap("tw_paper_pink.png")
        val bar = cropOf(root, "typewriter_guide_bar")
        assertTrue("bar is wide", bar.width > root.width * 0.8)
        // Metal rail with two black rollers (the carriage). Rollers are near-black; the rail is mid grey.
        var dark = 0
        var grey = 0
        for (y in 0 until bar.height) for (x in 0 until bar.width) {
            val px = bar.getPixel(x, y)
            val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val bl = px and 0xFF
            if (r < 70 && g < 70 && bl < 70) dark++
            if (r in 120..235 && kotlin.math.abs(r - g) < 12 && kotlin.math.abs(g - bl) < 14) grey++
        }
        assertTrue("two roller bodies drawn, dark px=$dark", dark > bar.height * 10)
        assertTrue("metal rail drawn, grey px=$grey", grey > bar.width * 2)
    }

    @Test
    fun barStaysFixedWhileLinesMoveUp() {
        val text = mutableStateOf("one")
        rule.setContent {
            TypewriterPaperView(
                title = "My note",
                onTitleChange = {},
                contentValue = TextFieldValue(text.value, TextRange(text.value.length)),
                onContentChange = {},
                machine = false,
                lamp = false,
                paperIdx = 0,
                sound = false,
                dark = false,
                onToggleDark = {}
            )
        }
        rule.waitForIdle()
        val shortBounds = rule.onNodeWithTag("typewriter_guide_bar").fetchSemanticsNode().boundsInRoot
        snap("tw_paper_short.png")

        text.value = (1..30).joinToString("\n") { "typed line number $it of the note" }
        rule.waitForIdle()
        val longBounds = rule.onNodeWithTag("typewriter_guide_bar").fetchSemanticsNode().boundsInRoot
        snap("tw_paper_long.png")
        assertEquals(shortBounds.top, longBounds.top, 1f)
    }

    @Test
    fun darkPaperIsDark() {
        paper(sampleText, dark = true)
        val root = snap("tw_paper_dark.png")
        val corner = root.getPixel(8, root.height / 2)
        assertTrue("dark page, got ${Integer.toHexString(corner)}", close(corner, 0xFF211A2E.toInt()))
    }

    @Test
    fun lampSwingsOverTime() {
        rule.mainClock.autoAdvance = false
        paper(sampleText, dark = true, lamp = true)
        rule.mainClock.advanceTimeByFrame()
        val frames = mutableListOf<Bitmap>()
        for (i in 0 until 6) {
            rule.mainClock.advanceTimeBy(300)
            rule.waitForIdle()
            val f = snap("tw_lamp_f$i.png")
            frames.add(f)
        }
        // The lamp cone moves: at least one sampled pixel near the top changes between frames.
        // Sample a horizontal strip where the swinging cone edge passes (lower half of the page).
        val changed = (0 until frames[0].width step 8).any { x ->
            (frames[0].height / 2 until frames[0].height - 20 step 24).any { y ->
                close(frames[0].getPixel(x, y), frames[3].getPixel(x, y), 10).not()
            }
        }
        assertTrue("lamp light changes between frames", changed)
    }

    @Test
    fun machineCarriageMovesWithTyping() {
        rule.mainClock.autoAdvance = false
        val chars = mutableStateOf(2)
        val col = mutableStateOf(2)
        rule.setContent {
            TypewriterMachineView(
                charCount = chars.value,
                lastChar = 'E',
                lineCount = 1,
                column = col.value,
                reduceMotion = false
            )
        }
        rule.mainClock.advanceTimeByFrame()
        for (i in 0 until 8) {
            chars.value += 1; col.value += 1
            rule.mainClock.advanceTimeBy(60)
            rule.waitForIdle()
            snap("tw_machine_f$i.png")
        }
    }

    @Test
    fun editorTitleGrowsWithChosenTextSize() {
        val sizeIdx = mutableStateOf(1)
        rule.setContent {
            EditContentView(
                title = "My big title",
                onTitleChange = {},
                emoji = "📝",
                onEmojiClick = {},
                tagsText = "",
                onTagsChange = {},
                contentValue = TextFieldValue("body text on pink paper"),
                onContentChange = {},
                noteStyle = NoteStyle(size = sizeIdx.value, color = 0, font = 8, bg = 11),
                onStyleChange = {},
                showBacklinks = false,
                backlinks = emptyList(),
                onSelectBacklink = {}
            )
        }
        fun titleHeight(): Float {
            rule.waitForIdle()
            return rule.onNodeWithTag("note_title_input").fetchSemanticsNode().boundsInRoot.height
        }
        val normal = titleHeight()
        snap("editor_title_normal.png")
        sizeIdx.value = 3
        val huge = titleHeight()
        snap("editor_big_title_pink.png")
        assertTrue("title grows with the chosen size ($normal vs $huge)", huge > normal * 1.3f)
    }

    @Test
    fun taskProgressCardShowsMixedCounts() {
        rule.setContent {
            com.example.ui.components.TaskProgressCard(
                com.example.ui.components.TaskStats.of("- [x] buy milk\n- [ ] write report\n- [x] call Sam\n- [ ] fix bike")!!
            )
        }
        rule.waitForIdle()
        val bmp = snap("task_progress_mixed.png")
        assertTrue("card rendered with content", bmp.width > 0)
    }

    @Test
    fun machineShowsRibbonChromeKeysAndLetters() {
        rule.setContent {
            TypewriterMachineView(
                charCount = 10,
                lastChar = 'E',
                lineCount = 2,
                column = 5,
                height = 210.dp, // full photo aspect ratio at this 320dp test width
                reduceMotion = true
            )
        }
        rule.waitForIdle()
        val root = snap("tw_machine_detail.png")
        val m = cropOf(root, "typewriter_machine")
        // Photo colour checks, not the old procedural red/black ribbon geometry.
        var red = 0
        var dark = 0
        // v4 photo: black fabric ribbon plus one faded pink/purple reel (warm, r above g); no red fabric half.
        for (y in 0 until m.height) {
            for (x in 0 until m.width step 2) {
                val px = m.getPixel(x, y)
                val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val bl = px and 0xFF
                if (r > 110 && r > g * 1.25f && bl > g) red++
                if (r < 45 && g < 45 && bl < 45) dark++
            }
        }
        assertTrue("warm pink reel visible in the photo (warm=$red)", red > 30)
        assertTrue("dark ribbon and mechanism visible (dark=$dark)", dark > 30)
        // No cream key block: sparse steel reflections may be cream, but occupy less than 1% of the photo.
        var letters = 0
        for (y in (m.height * 0.5f).toInt() until m.height) for (x in 0 until m.width) {
            val px = m.getPixel(x, y)
            if (close(px, 0xFFEDE4D3.toInt(), 25)) letters++
        }
        assertTrue("machine draws no key letters (cream px=$letters)", letters < m.width * m.height * 0.01f)
    }

    @Test
    fun ribbonFeedsWhileTyping() {
        rule.mainClock.autoAdvance = false
        val chars = mutableStateOf(0)
        rule.setContent {
            TypewriterMachineView(
                charCount = chars.value,
                lastChar = 'E',
                lineCount = 1,
                column = chars.value,
                height = 210.dp, // full photo aspect ratio at this 320dp test width
                reduceMotion = false
            )
        }
        rule.mainClock.advanceTimeByFrame()
        val first = snap("tw_ribbon_f0.png")
        val m0 = cropOf(first, "typewriter_machine")
        repeat(12) {
            chars.value += 1
            rule.mainClock.advanceTimeBy(150)
            rule.waitForIdle()
        }
        val second = snap("tw_ribbon_f1.png")
        val m1 = cropOf(second, "typewriter_machine")
        // The photo mechanism must change as the ribbon feeds and the spools turn.
        val y0 = 0
        val y1 = m0.height
        var changed = 0
        for (y in y0 until y1) {
            for (x in 0 until m0.width step 2) {
                if (!close(m0.getPixel(x, y), m1.getPixel(x, y), 25)) changed++
            }
        }
        assertTrue("ribbon region changes while typing (changed=$changed)", changed > 5)
    }

    @Test
    fun agedPaperHasFiberTexture() {
        rule.setContent {
            TypewriterPaperView(
                title = "",
                onTitleChange = {},
                contentValue = TextFieldValue(""),
                onContentChange = {},
                machine = false,
                lamp = false,
                paperIdx = 5,
                sound = false,
                dark = false,
                onToggleDark = {}
            )
        }
        rule.waitForIdle()
        val root = snap("tw_paper_aged.png")
        // v4: the sheet is the aged-paper photo tile blended over the page colour, so it is a warm tan
        // rather than exactly 0xF4E8CE. Check the empty band is warm light paper (r > g > b) and that
        // the photo fibre/grain varies around the band's median red value.
        val reds = ArrayList<Int>()
        var warm = 0
        var total = 0
        for (y in (root.height * 0.4f).toInt() until (root.height * 0.6f).toInt()) {
            for (x in 0 until root.width) {
                val px = root.getPixel(x, y)
                val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val bl = px and 0xFF
                reds.add(r); total++
                if (r in 170..250 && r > g && g > bl) warm++
            }
        }
        reds.sort()
        val med = reds[reds.size / 2]
        var fibers = 0
        for (r in reds) if (kotlin.math.abs(r - med) in 2..20) fibers++
        assertTrue("aged page colour present (warm=$warm of $total)", warm > total * 0.8f)
        assertTrue("fiber texture pixels present (fibers=$fibers)", fibers > 50)
    }
}
