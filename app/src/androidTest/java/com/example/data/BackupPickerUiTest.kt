package com.example.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.example.data.backup.FullBackup
import com.example.ui.components.VaultSyncDialog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Drives the REAL Vault dialog and the REAL system file picker (DocumentsUI) with UiAutomator:
 * Save backup to file -> pick "Save" -> file appears in Downloads -> Restore from backup file -> pick it.
 * Screenshots go to the app's external files dir (pulled by CI).
 */
@RunWith(AndroidJUnit4::class)
class BackupPickerUiTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val device: UiDevice get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private fun shot(name: String) {
        val inst = InstrumentationRegistry.getInstrumentation()
        // additionalTestOutputDir is set by the AGP runner on API 29+. Otherwise fall back to the media dir that AGP
        // itself pulls from (/sdcard/Android/media/<test package>/additional_test_output). getExternalFilesDir on the
        // test context is NOT used: it threw SecurityException in CI.
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { File(it) }
            ?: File("/sdcard/Android/media/" + inst.context.packageName + "/additional_test_output")
        try { dir.mkdirs(); device.takeScreenshot(File(dir, "picker-$name.png")) } catch (e: Throwable) { android.util.Log.e("shot", "screenshot $name failed: $e") }
    }

    /** Everything we can see about where the picker put the file, so a failure is diagnosable from the log alone. */
    private fun diagnose(): String {
        val sb = StringBuilder("package=" + device.currentPackageName + "\n")
        try {
            val c = ctx.contentResolver.query(MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.SIZE),
                MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?", arrayOf("%omninote%"), null)
            c?.use { while (it.moveToNext()) sb.append("mediastore: ${it.getString(0)} | ${it.getString(1)} | ${it.getLong(2)}\n") }
        } catch (e: Throwable) { sb.append("mediastore query failed: $e\n") }
        for (cmd in listOf("ls -la /sdcard/Download", "ls -la /sdcard/Documents", "ls -la /sdcard")) {
            try { sb.append("$cmd:\n").append(device.executeShellCommand(cmd)).append("\n") } catch (e: Throwable) { sb.append("$cmd failed: $e\n") }
        }
        try {
            val f = File(ctx.cacheDir, "hierarchy.xml"); device.dumpWindowHierarchy(f)
            sb.append("hierarchy:\n").append(f.readText().take(3000))
        } catch (e: Throwable) { sb.append("hierarchy failed: $e\n") }
        android.util.Log.e("BackupPickerUiTest", sb.toString())
        return sb.toString()
    }

    private fun clickText(t: String, timeout: Long = 15000): Boolean {
        val o = device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("(?i)$t"))), timeout) ?: return false
        o.click(); return true
    }

    @Test fun saveToFileThroughPickerThenRestoreThroughPicker() {
        org.junit.Assume.assumeTrue("MediaStore.Downloads needs API 29+", android.os.Build.VERSION.SDK_INT >= 29)
        device.executeShellCommand("rm -f /sdcard/Download/omninote-backup.json /sdcard/Download/omninote-backup*.json")
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val cdb = Room.inMemoryDatabaseBuilder(ctx, CanvasDatabase::class.java).allowMainThreadQueries().build()
        try {
            val tag = "PK" + (System.nanoTime() % 1000000)
            runBlocking {
                val bId = db.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Beta$tag", content = "plain"))
                db.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Alpha$tag", content = "see [[Beta$tag]]", isPinned = true))
                db.taskDao().insertTask(TaskEntity(title = "Task$tag", parentNoteId = bId, parentNoteTitle = "Beta$tag"))
                cdb.dao().insert(CanvasDocEntity(kind = CanvasDocEntity.KIND_DRAWING, title = "Draw$tag", content = """{"s":[1]}""", updatedAt = 1))
            }
            var restored: String? = null
            val exported = runBlocking { FullBackup.export(db, cdb, null) }
            rule.setContent {
                VaultSyncDialog(
                    totalNotes = 1, totalLinks = 1, currentUser = null, isSyncing = false, lastSyncTime = null,
                    onSignInWithGoogle = {}, onSignOutGoogle = {}, onSyncNow = {},
                    onExportVault = { exported }, onImportVault = { restored = it }, onDismiss = {}
                )
            }
            shot("01-dialog")
            // Every action must be reachable by scrolling on this small screen (the dialog body scrolls).
            rule.onNodeWithTag("import_vault_button").performScrollTo().assertIsDisplayed()
            shot("01b-dialog-scrolled-to-bottom")
            rule.onNodeWithTag("export_file_button").performScrollTo()
            rule.onNodeWithTag("export_file_button").performClick()
            shot("02-save-picker-opening")
            assertTrue("save picker did not show a Save button", clickText("save"))
            Thread.sleep(2500)
            shot("03-after-save")

            // The file must now exist in Downloads with exactly the exported bytes. CI evidence (run 46272446264):
            // the picker DID write /sdcard/Download/omninote-backup.json but MediaStore had not indexed it yet and the
            // test app cannot read another provider's file, so read it as the shell user instead.
            val path = "/sdcard/Download/omninote-backup.json"
            var onDisk = ""
            val deadline = System.currentTimeMillis() + 15000
            while (System.currentTimeMillis() < deadline) {
                onDisk = device.executeShellCommand("cat $path")
                if (onDisk.isNotEmpty()) break
                Thread.sleep(500)
            }
            if (onDisk.isEmpty()) { shot("99-file-missing"); fail("backup file not found at $path. " + diagnose()) }
            assertEquals(exported.trim(), onDisk.trim())
            FullBackup.verify(onDisk)

            rule.onNodeWithTag("import_file_button").performClick()
            Thread.sleep(2000)
            shot("04-open-picker")
            assertTrue("could not select the backup file in the picker", clickText(".*omninote-backup.*"))
            Thread.sleep(2500)
            shot("05-after-restore-pick")
            rule.waitUntil(10000) { restored != null }
            assertEquals(exported, restored)

            // The text the real dialog handed back must persist through the app's own restore path
            // (NotesViewModel.importVaultJson, the same call MainActivity makes), into the REAL app databases.
            val app = ctx.applicationContext as android.app.Application
            val vm = androidx.lifecycle.ViewModelProvider(androidx.lifecycle.ViewModelStore(),
                androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app))[com.example.ui.viewmodel.NotesViewModel::class.java]
            val real = AppDatabase.getDatabase(app, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO))
            val realC = CanvasDatabase.get(app)
            fun snapshot() = runBlocking {
                listOf(
                    real.noteDao().getAllNotesForExport().count { it.title.endsWith(tag) },
                    real.taskDao().getAllTasksList().count { it.title == "Task$tag" },
                    realC.dao().allForBackup().count { it.title == "Draw$tag" }
                )
            }
            assertEquals(listOf(0, 0, 0), snapshot())
            val added = vm.importVaultJson(restored!!)
            assertEquals(2, added)
            assertEquals(listOf(2, 1, 1), snapshot())
            runBlocking {
                val notes = real.noteDao().getAllNotesForExport().filter { it.title.endsWith(tag) }.associateBy { it.title }
                val task = real.taskDao().getAllTasksList().first { it.title == "Task$tag" }
                assertEquals("task still points at its note after restore", notes["Beta$tag"]!!.id, task.parentNoteId)
                assertTrue(notes["Alpha$tag"]!!.isPinned)
                val link = real.noteDao().getAllLinksForBackup().first { it.targetTitle == "Beta$tag" }
                assertEquals(notes["Alpha$tag"]!!.id, link.sourceNoteId)
                assertEquals(notes["Beta$tag"]!!.id, link.targetNoteId)
            }
            // Restoring the same file again adds nothing.
            assertEquals(0, vm.importVaultJson(restored!!))
            assertEquals(listOf(2, 1, 1), snapshot())
            // clean up what this test added to the real app databases
            runBlocking {
                real.noteDao().getAllNotesForExport().filter { it.title.endsWith(tag) }.forEach { real.noteDao().deletePermanently(it.id) }
                real.taskDao().getAllTasksList().filter { it.title == "Task$tag" }.forEach { real.taskDao().deleteTaskById(it.id) }
                realC.dao().allForBackup().filter { it.title == "Draw$tag" }.forEach { realC.dao().delete(it.id) }
            }
        } finally { db.close(); cdb.close() }
    }
}
