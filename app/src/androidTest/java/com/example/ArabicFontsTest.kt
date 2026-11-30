package com.example

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.res.ResourcesCompat
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Test-only. Arabic fonts: glyph coverage, visible difference per font, persistence after reopen, and multi-script fallback. */
@RunWith(AndroidJUnit4::class)
class ArabicFontsTest {
  @get:Rule
  val rule = createAndroidComposeRule<MainActivity>()

  private val title = "خطوط عربية للتجربة"
  private val body = "بسم الله الرحمن الرحيم. هذا نص عربي مع English 123 وأرقام ٠١٢٣ في سطر واحد."
  private val failures = mutableListOf<String>()
  private fun check(label: String, ok: Boolean) { Log.i("FontsTest", "CHECK $label = $ok"); if (!ok) failures.add(label) }

  private fun shot(name: String) {
    val inst = InstrumentationRegistry.getInstrumentation()
    val bmp = inst.uiAutomation.takeScreenshot() ?: return
    writePng(name, bmp)
  }

  // Evidence output is best effort: on API 23 the test app has no storage permission, and a failed PNG write must never fail a test.
  private fun writePng(name: String, bmp: Bitmap) {
    try {
      File(outDir(), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    } catch (e: Throwable) { Log.i("FontsTest", "PNG $name not written: $e") }
  }

  // Same directory the backup picker test uses: AGP pulls it, and CI uploads it. getExternalFilesDir is wiped on uninstall.
  private fun outDir(): File {
    val inst = InstrumentationRegistry.getInstrumentation()
    val d = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { File(it) }
      ?: File("/sdcard/Android/media/" + inst.targetContext.packageName + ".test/additional_test_output")
    try { d.mkdirs() } catch (_: Throwable) {}
    return d
  }

  private fun save(name: String, bmp: Bitmap) {
    writePng(name, bmp)
  }

  private fun diff(a: Bitmap, b: Bitmap): Double {
    val w = minOf(a.width, b.width); val h = minOf(a.height, b.height)
    var n = 0
    for (y in 0 until h) for (x in 0 until w) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
    return n.toDouble() / (w * h)
  }

  // Compose captureToImage uses PixelCopy and fails to load on API < 26: pixel comparisons are API 26+ only, everything else runs everywhere.
  private val pixels = android.os.Build.VERSION.SDK_INT >= 26

  private fun body(): Bitmap = rule.onNodeWithTag("note_content_input").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)

  /** Opens the Text style sheet, picks a font chip, closes the sheet (so the note is measured unobscured). */
  private fun pickFont(i: Int) {
    rule.onNodeWithTag("style_open").performScrollTo().performClick()
    rule.waitUntil(8000) { rule.onAllNodesWithTag("style_font_$i").fetchSemanticsNodes().isNotEmpty() }
    if (i == 4) shot("font-style-sheet-open")
    rule.onNodeWithTag("style_font_$i").performScrollTo().performClick()
    rule.waitForIdle()
    rule.onNodeWithTag("style_done").performClick()
    rule.waitUntil(8000) { rule.onAllNodesWithTag("style_font_$i").fetchSemanticsNodes().isEmpty() }
    rule.waitForIdle(); Thread.sleep(900)
  }

  @Test
  fun arabicFontsHaveGlyphsAndPersist() {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val ids = listOf("tajawal" to R.font.tajawal_regular, "amiri" to R.font.amiri_regular, "aref_ruqaa" to R.font.aref_ruqaa_regular, "reem_kufi" to R.font.reem_kufi)
    for ((n, id) in ids) {
      val tf = ResourcesCompat.getFont(ctx, id)
      val p = Paint().apply { typeface = tf }
      val ok = tf != null && p.coversAll("مرحبا") && p.coversAll("ب") && p.coversAll("A")
      Log.i("FontsTest", "font $n loaded=${tf != null} arabicGlyphs=$ok")
      check("font $n loads and has Arabic + Latin glyphs", ok)
    }

    rule.waitUntil(25000) { rule.onAllNodesWithTag("fab_new_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("fab_new_note").performClick()
    rule.waitUntil(15000) { rule.onAllNodesWithTag("note_title_input").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("note_title_input").performTextInput(title)
    rule.onNodeWithTag("note_content_input").performTextInput(body)
    rule.waitForIdle(); Thread.sleep(1500)
    shot("font-0-default")
    val images = mutableListOf<Bitmap>()
    if (pixels) { images.add(body()); save("fontbody-0-default", images[0]) } else Log.i("FontsTest", "pixel capture unavailable below API 26: font pixel comparisons not run")
    val names = listOf("default", "serif", "mono", "cursive", "tajawal", "amiri", "aref_ruqaa", "reem_kufi")
    for (i in 4..7) {
      pickFont(i)
      rule.waitForIdle(); Thread.sleep(900)
      shot("font-$i-${names[i]}")
      if (pixels) { val b = body(); save("fontbody-$i-${names[i]}", b); images.add(b) }
    }
    // each Arabic font must look different from default and from each other
    if (pixels) for (i in 1..4) {
      val d = diff(images[0], images[i])
      Log.i("FontsTest", "diff default vs ${names[i + 3]} = $d")
      check("${names[i + 3]} renders differently from default", d > 0.004)
      for (j in i + 1..4) {
        val dd = diff(images[i], images[j])
        Log.i("FontsTest", "diff ${names[i + 3]} vs ${names[j + 3]} = $dd")
        check("${names[i + 3]} differs from ${names[j + 3]}", dd > 0.004)
      }
    }
    // last choice stays aref_ruqaa? choose index 6 as final before closing
    pickFont(6)
    val before = if (pixels) body().also { save("fontbody-final-before-close", it) } else null
    try { Espresso.pressBack() } catch (e: Throwable) { Log.i("FontsTest", "pressBack: $e") }
    rule.waitUntil(8000) { rule.onAllNodesWithText(title, substring = true).fetchSemanticsNodes().isNotEmpty() }
    Thread.sleep(800)
    shot("font-home-card")
    rule.onAllNodesWithText(title, substring = true)[0].performClick()
    rule.waitUntil(8000) { rule.onAllNodesWithTag("note_title_input").fetchSemanticsNodes().isNotEmpty() }
    rule.waitForIdle(); Thread.sleep(1200)
    shot("font-reopened")
    if (pixels && before != null) {
      val after = body(); save("fontbody-final-after-reopen", after)
      val same = diff(before, after)
      val vsRuqaa = diff(images[3], after)
      val vsTajawal = diff(images[1], after)
      Log.i("FontsTest", "after reopen: vs before-close=$same vs aref_ruqaa=$vsRuqaa vs tajawal=$vsTajawal")
      check("reopened note keeps the chosen Arabic font (pixels near-identical to before close)", same < 0.002)
      check("reopened note is not the default or another font", vsTajawal > 0.004)
    }
    // Saved style marker straight from the app database (works on every API, no pixels): font index 6 = aref_ruqaa must be stored with the note.
    try {
      val dbFile = InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath("omninote_database")
      val db = android.database.sqlite.SQLiteDatabase.openDatabase(dbFile.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
      db.use {
        it.rawQuery("select substr(content,1,40) from notes where title like ?", arrayOf(title + "%")).use { c ->
          val first = if (c.moveToFirst()) c.getString(0) else ""
          Log.i("FontsTest", "saved marker prefix: " + first.lineSequence().firstOrNull())
          check("saved note stores font index 6 (omni-style marker)", Regex("^<!--omni-style:\\d+,\\d+,6[,-]").containsMatchIn(first))
        }
      }
    } catch (e: Throwable) { Log.i("FontsTest", "marker read failed: $e"); check("saved style marker readable from the database", false) }
    check("title and body kept after reopen", rule.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty())
    if (failures.isNotEmpty()) fail("Font checks failed: $failures")
  }

  /** Representative scripts: does the system fallback chain have a glyph for each sample? Logged, only Latin/Arabic gate. */
  @Test
  fun scriptCoverageViaSystemFallback() {
    val samples = linkedMapOf(
      "Latin" to "Hello world", "Latin-Vietnamese" to "Xin chào Việt Nam", "Cyrillic" to "Привет мир", "Greek" to "Γειά σου κόσμε",
      "Arabic" to "مرحبا بالعالم", "Persian-Urdu" to "سلام دنیا ٹ پ چ گ", "Hebrew" to "שלום עולם", "Devanagari" to "नमस्ते दुनिया",
      "Bengali" to "হ্যালো বিশ্ব", "Tamil" to "வணக்கம் உலகம்", "Thai" to "สวัสดีชาวโลก", "Korean" to "안녕하세요 세계",
      "Japanese" to "こんにちは世界 日本語", "Chinese-Simplified" to "你好，世界", "Armenian" to "Բարեւ աշխարհ", "Georgian" to "გამარჯობა მსოფლიო",
      "Ethiopic" to "ሰላም ልዑል", "Tifinagh-Amazigh" to "ⴰⵣⵓⵍ ⴰⴼⵍⵍⴰ"
    )
    val p = Paint()
    p.typeface = Typeface.DEFAULT
    val missing = mutableListOf<String>()
    for ((k, v) in samples) {
      val ok = p.coversAll(v)
      Log.i("FontsTest", "SCRIPT $k hasGlyphViaFallback=$ok sdk=${android.os.Build.VERSION.SDK_INT}")
      if (!ok) missing.add(k)
    }
    Log.i("FontsTest", "SCRIPTS missing: $missing")
    check("Latin and Arabic covered by system fallback", "Latin" !in missing && "Arabic" !in missing)
    if (failures.isNotEmpty()) fail("Script checks failed: $failures")
  }

  // Paint.hasGlyph(String) is true only for one grapheme/ligature, so check each code point on its own.
  private fun Paint.coversAll(s: String): Boolean =
    codePointList(s).filter { !Character.isWhitespace(it) && it != 0x200D && it != 0x200C }
      .all { hasGlyph(String(Character.toChars(it))) }

  // String.codePoints() needs API 24; the app supports API 23.
  private fun codePointList(s: String): List<Int> {
    val out = ArrayList<Int>()
    var i = 0
    while (i < s.length) { val cp = s.codePointAt(i); out.add(cp); i += Character.charCount(cp) }
    return out
  }
}
