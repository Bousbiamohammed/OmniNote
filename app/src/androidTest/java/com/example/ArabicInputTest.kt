package com.example

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Test-only: types Arabic through Compose text input, then checks save, recreate and reopen. No app code is changed. */
@RunWith(AndroidJUnit4::class)
class ArabicInputTest {
  @get:Rule
  val rule = createAndroidComposeRule<MainActivity>()

  private val title = "مرحبا بالعالم"
  private val body = "هذا نص عربي للتجربة ويجب أن يبقى بعد إعادة الفتح"

  private fun shot(name: String) {
    val inst = InstrumentationRegistry.getInstrumentation()
    val bmp = inst.uiAutomation.takeScreenshot() ?: return
    val dir = inst.targetContext.getExternalFilesDir(null) ?: return
    File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    Log.i("ArabicTest", "shot $name -> ${dir.absolutePath}")
  }

  private val failures = mutableListOf<String>()
  private fun check(label: String, ok: Boolean) { Log.i("ArabicTest", "CHECK $label = $ok"); if (!ok) failures.add(label) }

  private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

  private fun waitFor(ms: Long, cond: () -> Boolean) = rule.waitUntil(ms, cond)

  @Test
  fun arabicTypedSavedRecreatedAndReopened() {
    waitFor(25000) { rule.onAllNodesWithTag("fab_new_note").fetchSemanticsNodes().isNotEmpty() }
    shot("arabic-0-home")
    val untitledBefore = rule.onAllNodesWithText("Untitled", substring = true).fetchSemanticsNodes().size
    rule.onNodeWithTag("fab_new_note").performClick()
    waitFor(15000) { rule.onAllNodesWithTag("note_title_input").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("note_title_input").performTextInput(title)
    val fields = rule.onAllNodes(hasSetTextAction())
    val n = fields.fetchSemanticsNodes().size
    Log.i("ArabicTest", "text fields on editor: $n")
    fields[n - 1].performTextInput(body)
    rule.waitForIdle()
    Thread.sleep(2500)
    shot("arabic-1-typed")
    check("title typed", has(title))
    check("body typed", has(body))

    rule.activityRule.scenario.recreate()
    rule.waitForIdle()
    Thread.sleep(1500)
    shot("arabic-2-after-recreate")
    Log.i("ArabicTest", "after recreate: title=${has(title)} body=${has(body)}")
    check("title kept after recreate", has(title))
    check("body kept after recreate", has(body))

    try { Espresso.pressBack() } catch (e: Throwable) { Log.i("ArabicTest", "pressBack: $e") }
    try { waitFor(8000) { rule.onAllNodesWithText(title, substring = true).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { Log.i("ArabicTest", "no title on screen after back: $e") }
    Thread.sleep(800)
    shot("arabic-3-home-card")
    val untitled = rule.onAllNodesWithText("Untitled", substring = true).fetchSemanticsNodes().size
    val titleCards = rule.onAllNodesWithText(title, substring = true).fetchSemanticsNodes().size
    Log.i("ArabicTest", "home after recreate+back: untitled=$untitled titleCards=$titleCards")
    Log.i("ArabicTest", "untitled before=$untitledBefore after=$untitled")
    check("no extra Untitled note after recreate", untitled == untitledBefore)
    check("exactly one Arabic note card", titleCards == 1)
    if (rule.onAllNodesWithText(title, substring = true).fetchSemanticsNodes().isNotEmpty()) {
      rule.onAllNodesWithText(title, substring = true)[0].performClick()
      try { waitFor(8000) { rule.onAllNodesWithTag("note_title_input").fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { }
    }
    rule.waitForIdle()
    Thread.sleep(1000)
    shot("arabic-4-reopened")
    check("title kept after reopen", has(title))
    check("body kept after reopen", has(body))
    if (failures.isNotEmpty()) fail("Arabic checks failed: $failures")
  }

  /** Lamp motion: frames 200 ms apart; the lamp's own dark shade pixels must move sideways, with the lamp off they must not. */
  private fun lampStats(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int): Triple<Int, Double, Double> {
    var n = 0; var sx = 0.0; var sy = 0.0
    for (y in y0 until minOf(y1, bmp.height)) for (x in x0 until minOf(x1, bmp.width)) {
      val c = bmp.getPixel(x, y)
      val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
      if (Math.abs(r - 0x2B) < 14 && Math.abs(g - 0x22) < 14 && Math.abs(b - 0x30) < 14) { n++; sx += x; sy += y }
    }
    return if (n == 0) Triple(0, 0.0, 0.0) else Triple(n, sx / n, sy / n)
  }

  private fun lampFrames(tag: String): List<Triple<Int, Double, Double>> {
    val inst = InstrumentationRegistry.getInstrumentation()
    val dir = inst.targetContext.getExternalFilesDir(null)!!
    val node = rule.onNodeWithTag("typewriter_lamp").fetchSemanticsNode()
    val b = node.boundsInRoot
    val x0 = (b.left + (b.right - b.left) * 0.6f).toInt()
    val x1 = (b.left + (b.right - b.left) * 0.98f).toInt()
    val y0 = b.top.toInt()
    val y1 = (b.top + 70f * inst.targetContext.resources.displayMetrics.density).toInt()
    Log.i("ArabicTest", "lamp bounds=$b roi=$x0..$x1 x $y0..$y1")
    val out = mutableListOf<Triple<Int, Double, Double>>()
    for (i in 0 until 18) {
      val bmp = inst.uiAutomation.takeScreenshot() ?: continue
      val st = lampStats(bmp, x0, x1, y0, y1)
      out.add(st)
      Log.i("ArabicTest", "LAMP $tag frame $i count=${st.first} cx=${st.second} cy=${st.third}")
      File(dir, "lamp-$tag-%02d.png".format(i)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
      Thread.sleep(200)
    }
    return out
  }

  @Test
  fun lampMovesOnlyWhenOn() {
    waitFor(25000) { rule.onAllNodesWithTag("fab_more_create").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("fab_more_create").performClick()
    waitFor(8000) { rule.onAllNodesWithTag("create_typewriter").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("create_typewriter").performClick()
    waitFor(15000) { rule.onAllNodesWithTag("typewriter_lamp_toggle").fetchSemanticsNodes().isNotEmpty() }
    rule.waitForIdle()
    // lamp off first (control)
    Thread.sleep(500)
    val offHas = rule.onAllNodesWithTag("typewriter_lamp").fetchSemanticsNodes().isNotEmpty()
    Log.i("ArabicTest", "lamp node present while off: $offHas")
    check("lamp is not drawn while the switch is off", !offHas)
    rule.onNodeWithTag("typewriter_lamp_toggle").performClick()
    waitFor(8000) { rule.onAllNodesWithTag("typewriter_lamp").fetchSemanticsNodes().isNotEmpty() }
    Thread.sleep(300)
    val on = lampFrames("on")
    val withLamp = on.filter { it.first > 20 }
    Log.i("ArabicTest", "frames with lamp pixels: ${withLamp.size} of ${on.size}")
    check("lamp pixels found in most frames", withLamp.size >= on.size / 2)
    if (withLamp.size >= 2) {
      val xs = withLamp.map { it.second }
      val ys = withLamp.map { it.third }
      Log.i("ArabicTest", "lamp cx range ${xs.minOrNull()}..${xs.maxOrNull()} cy range ${ys.minOrNull()}..${ys.maxOrNull()}")
      check("lamp shade moves sideways by at least 1.5 px across frames", (xs.maxOrNull()!! - xs.minOrNull()!!) >= 1.5)
    }
    if (failures.isNotEmpty()) fail("Lamp checks failed: $failures")
  }
}
