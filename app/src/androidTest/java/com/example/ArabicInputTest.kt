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

  private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

  private fun waitFor(ms: Long, cond: () -> Boolean) = rule.waitUntil(ms, cond)

  @Test
  fun arabicTypedSavedRecreatedAndReopened() {
    waitFor(25000) { rule.onAllNodesWithTag("fab_new_note").fetchSemanticsNodes().isNotEmpty() }
    shot("arabic-0-home")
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
    assertTrue("title typed", has(title))
    assertTrue("body typed", has(body))

    rule.activityRule.scenario.recreate()
    rule.waitForIdle()
    Thread.sleep(1500)
    shot("arabic-2-after-recreate")
    Log.i("ArabicTest", "after recreate: title=${has(title)} body=${has(body)}")
    assertTrue("title kept after recreate", has(title))
    assertTrue("body kept after recreate", has(body))

    Espresso.pressBack()
    waitFor(15000) { rule.onAllNodesWithText(title, substring = true).fetchSemanticsNodes().isNotEmpty() }
    Thread.sleep(800)
    shot("arabic-3-home-card")
    rule.onAllNodesWithText(title, substring = true)[0].performClick()
    waitFor(15000) { rule.onAllNodesWithTag("note_title_input").fetchSemanticsNodes().isNotEmpty() }
    rule.waitForIdle()
    Thread.sleep(1000)
    shot("arabic-4-reopened")
    assertTrue("title kept after reopen", has(title))
    assertTrue("body kept after reopen", has(body))
  }
}
