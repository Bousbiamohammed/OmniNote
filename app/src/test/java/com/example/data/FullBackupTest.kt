package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupFormatException
import com.example.data.backup.FullBackup
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FullBackupTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var src: AppDatabase
    private lateinit var srcCanvas: CanvasDatabase
    private lateinit var dst: AppDatabase
    private lateinit var dstCanvas: CanvasDatabase

    @Before fun setUp() {
        fun app() = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        fun canvas() = Room.inMemoryDatabaseBuilder(ctx, CanvasDatabase::class.java).allowMainThreadQueries().build()
        src = app(); srcCanvas = canvas(); dst = app(); dstCanvas = canvas()
    }

    @After fun tearDown() { src.close(); srcCanvas.close(); dst.close(); dstCanvas.close() }

    private val canvasJson = """{"strokes":[{"c":1,"p":[1,2,3]}]}"""
    private val mapJson = """{"nodes":[{"id":1,"t":"root"}]}"""

    private fun seed() = runBlocking {
        val nd = src.noteDao()
        val b = nd.upsertNoteWithExtractedLinks(NoteEntity(title = "Beta", content = "plain", createdAt = 101, updatedAt = 201, isArchived = true))
        val a = nd.upsertNoteWithExtractedLinks(NoteEntity(title = "Alpha", content = "see [[Beta]] and [[Missing]]", emoji = "A", bannerColor = "#112233", isPinned = true, tags = "x,y", folder = "F", createdAt = 100, updatedAt = 200))
        val c = nd.upsertNoteWithExtractedLinks(NoteEntity(title = "Gone", content = "t", isTrashed = true, trashedAt = 5000, createdAt = 102, updatedAt = 202))
        src.taskDao().insertTask(TaskEntity(title = "T1", priority = TaskPriority.HIGH, dueDateMillis = 99, tag = "tg", parentNoteId = b, parentNoteTitle = "Beta", createdAt = 7))
        src.taskDao().insertTask(TaskEntity(title = "Loose", isCompleted = true, completedAt = 9, createdAt = 8))
        srcCanvas.dao().insert(CanvasDocEntity(kind = CanvasDocEntity.KIND_DRAWING, title = "Draw", content = canvasJson, updatedAt = 11))
        srcCanvas.dao().insert(CanvasDocEntity(kind = CanvasDocEntity.KIND_MINDMAP, title = "Map", content = mapJson, updatedAt = 12))
        listOf(a, b, c)
    }

    private fun prefs(vararg kv: Pair<String, Any>) = ctx.getSharedPreferences("bk-" + System.nanoTime(), Context.MODE_PRIVATE).also {
        val e = it.edit(); kv.forEach { (k, v) -> when (v) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is Long -> e.putLong(k, v); else -> e.putString(k, v as String) } }; e.apply()
    }

    private fun counts(db: AppDatabase, c: CanvasDatabase) = runBlocking {
        listOf(db.noteDao().getAllNotesForExport().size, db.taskDao().getAllTasksList().size, db.noteDao().getAllLinksForBackup().size, c.dao().allForBackup().size)
    }

    @Test fun roundTripKeepsEverythingAndRemapsRelations() = runBlocking {
        seed()
        val sp = prefs("typewriter_sound" to true, "typewriter_paper" to 2, "default_paper" to "cream", "auth_token" to "SECRET123", "user_email" to "a@b.c", "trash_auto_delete_30d" to true, "typewriter_new_note" to true)
        val text = FullBackup.export(src, srcCanvas, sp)
        assertFalse("secrets must stay out", text.contains("SECRET123") || text.contains("a@b.c") || text.contains("auth_token"))
        assertTrue(FullBackup.isFullBackup(text))

        val dp = prefs()
        // make destination ids differ from source ids so remapping is really exercised
        dst.noteDao().insertNoteIgnore(NoteEntity(title = "pre-existing", content = "keep me", syncId = "pre-1"))
        val r = FullBackup.restore(dst, dstCanvas, dp, text)
        assertEquals(3, r.notesAdded); assertEquals(2, r.tasksAdded); assertEquals(2, r.canvasAdded); assertEquals(2, r.settingsApplied)
        assertEquals(1, dst.noteDao().getAllNotesForExport().count { it.title == "pre-existing" })

        val s = src.noteDao().getAllNotesForExport().associateBy { it.syncId }
        val d = dst.noteDao().getAllNotesForExport().associateBy { it.syncId }
        for ((sid, n) in s) {
            val m = d[sid]; assertNotNull("note $sid restored", m)
            assertEquals(n.copy(id = 0), m!!.copy(id = 0)) // every field incl. times, trash state, banner, tags
        }
        val dTitleToId = dst.noteDao().getAllNotesForExport().associate { it.title to it.id }
        val t1 = dst.taskDao().getAllTasksList().first { it.title == "T1" }
        assertEquals(dTitleToId["Beta"], t1.parentNoteId); assertEquals(TaskPriority.HIGH, t1.priority); assertEquals(99L, t1.dueDateMillis)
        val loose = dst.taskDao().getAllTasksList().first { it.title == "Loose" }
        assertEquals(null, loose.parentNoteId); assertTrue(loose.isCompleted); assertEquals(9L, loose.completedAt)
        val links = dst.noteDao().getAllLinksForBackup()
        assertEquals(src.noteDao().getAllLinksForBackup().size, links.size)
        assertTrue(links.all { it.sourceNoteId == dTitleToId["Alpha"] })
        val srcSync = src.noteDao().getAllNotesForExport().associate { it.id to it.syncId }
        val dstBySync = dst.noteDao().getAllNotesForExport().associate { it.syncId to it.id }
        val srcLinks = src.noteDao().getAllLinksForBackup()
        assertTrue("at least one resolved link must exist to test remapping", srcLinks.any { it.targetNoteId != null })
        for (sl in srcLinks) {
            val dl = links.first { it.targetTitle == sl.targetTitle }
            assertEquals(sl.targetNoteId?.let { dstBySync[srcSync[it]] }, dl.targetNoteId)
            assertEquals(sl.alias, dl.alias); assertEquals(sl.contextSnippet, dl.contextSnippet); assertEquals(sl.createdAt, dl.createdAt)
        }
        assertEquals(setOf(canvasJson, mapJson), dstCanvas.dao().allForBackup().map { it.content }.toSet())
        assertEquals(2, dp.getInt("typewriter_paper", 0)); assertTrue(dp.getBoolean("typewriter_sound", false)); assertFalse(dp.contains("auth_token"))
        assertFalse(dp.contains("default_paper")); assertFalse(dp.contains("trash_auto_delete_30d")); assertFalse(dp.contains("typewriter_new_note"))
    }

    @Test fun settingsAreAnAllowlistOnExportAndOnRestore() = runBlocking {
        seed()
        val text = FullBackup.export(src, srcCanvas, prefs("typewriter_machine" to true, "cloud_sync_enabled" to true, "future_api_key" to "K", "typewriter_paper" to "notAnInt"))
        assertFalse(text.contains("cloud_sync_enabled") || text.contains("future_api_key") || text.contains("notAnInt"))
        // a hand-edited file that tries to set other preferences: ignored, with a warning, nothing else affected
        val o = org.json.JSONObject(text)
        val st = o.getJSONObject("settings")
        st.put("trash_auto_delete_30d", org.json.JSONObject().put("t", "b").put("v", true))
        st.put("cloud_sync_enabled", org.json.JSONObject().put("t", "b").put("v", true))
        st.put("typewriter_sound", org.json.JSONObject().put("t", "s").put("v", "wrong type"))
        o.getJSONObject("counts").put("settings", st.length()) // keep the file self-consistent so only the allowlist is under test
        val dp = prefs()
        val r = FullBackup.restore(dst, dstCanvas, dp, o.toString())
        assertFalse(dp.contains("trash_auto_delete_30d")); assertFalse(dp.contains("cloud_sync_enabled")); assertFalse(dp.contains("typewriter_sound"))
        assertTrue(dp.getBoolean("typewriter_machine", false)) // the legitimate key still restores
        assertTrue(r.warnings.any { it.contains("ignored") })
    }

    @Test fun restoreTwiceAddsNothingAndNeverEditsExisting() = runBlocking {
        seed()
        val text = FullBackup.export(src, srcCanvas, null)
        FullBackup.restore(dst, dstCanvas, null, text)
        // user edits a restored note on the phone, then restores the same backup again
        val n = dst.noteDao().getAllNotesForExport().first { it.title == "Alpha" }
        dst.noteDao().upsertNoteWithExtractedLinks(n.copy(content = "edited on phone", updatedAt = 999))
        val linksAfterEdit = dst.noteDao().getAllLinksForBackup().map { Triple(it.sourceNoteId, it.targetTitle, it.alias) }.toSet()
        assertTrue("editing the note removed its old links", linksAfterEdit.none { it.second.isNotEmpty() && it.first == n.id })
        val before = counts(dst, dstCanvas) // taken after the edit, which re-extracts links from the new text
        val r = FullBackup.restore(dst, dstCanvas, null, text)
        assertEquals(0, r.notesAdded); assertEquals(3, r.notesAlreadyPresent); assertEquals(0, r.tasksAdded); assertEquals(0, r.canvasAdded)
        assertEquals(before, counts(dst, dstCanvas))
        assertEquals("edited on phone", dst.noteDao().getAllNotesForExport().first { it.title == "Alpha" }.content)
        // old links are not resurrected: links are only added together with a newly added note
        assertEquals(linksAfterEdit, dst.noteDao().getAllLinksForBackup().map { Triple(it.sourceNoteId, it.targetTitle, it.alias) }.toSet())
        assertEquals(0, r.linksAdded)
    }

    @Test fun existingNoteWithSameSyncIdIsKeptNotOverwritten() = runBlocking {
        seed()
        val text = FullBackup.export(src, srcCanvas, null)
        val sid = src.noteDao().getAllNotesForExport().first { it.title == "Alpha" }.syncId
        dst.noteDao().insertNoteIgnore(NoteEntity(title = "Alpha", content = "phone version", syncId = sid, updatedAt = 1))
        val r = FullBackup.restore(dst, dstCanvas, null, text)
        assertEquals(2, r.notesAdded); assertEquals(1, r.notesAlreadyPresent)
        assertEquals("phone version", dst.noteDao().getBySyncId(sid)!!.content)
        // links of the skipped note are not duplicated onto it; the other notes' tasks still attach
        assertEquals(0, dst.noteDao().getAllLinksForBackup().size)
        assertEquals(dst.noteDao().getAllNotesForExport().first { it.title == "Beta" }.id, dst.taskDao().getAllTasksList().first { it.title == "T1" }.parentNoteId)
    }

    @Test fun damagedBackupsAreRejectedBeforeAnyWrite() = runBlocking {
        seed()
        val good = FullBackup.export(src, srcCanvas, null)
        dst.noteDao().insertNoteIgnore(NoteEntity(title = "mine", syncId = "m1"))
        val before = counts(dst, dstCanvas)
        fun mutate(f: (JSONObject) -> Unit) = JSONObject(good).also(f).toString()
        val bad = listOf(
            good.substring(0, good.length / 2), // truncated clipboard paste
            mutate { it.getJSONObject("counts").put("notes", 99) },
            mutate { it.getJSONArray("notes").remove(0) }, // count mismatch
            mutate { it.getJSONArray("notes").getJSONObject(1).put("id", it.getJSONArray("notes").getJSONObject(0).getLong("id")) },
            mutate { it.getJSONArray("notes").getJSONObject(1).put("syncId", it.getJSONArray("notes").getJSONObject(0).getString("syncId")) },
            mutate { it.getJSONArray("tasks").getJSONObject(0).put("priority", "URGENT!") },
            mutate { it.getJSONArray("canvases").getJSONObject(0).put("content", "not json") },
            mutate { it.getJSONArray("links").getJSONObject(0).put("sourceNoteId", 424242) },
            mutate { it.put("version", 1) }
        )
        for (b in bad) {
            try { FullBackup.restore(dst, dstCanvas, null, b); fail("must reject") } catch (e: BackupFormatException) { /* expected */ }
            assertEquals(before, counts(dst, dstCanvas))
        }
    }

    @Test fun failureAfterDrawingsRemovesOnlyWhatThisRestoreAdded() = runBlocking {
        seed()
        val text = FullBackup.export(src, srcCanvas, null)
        dstCanvas.dao().insert(CanvasDocEntity(kind = CanvasDocEntity.KIND_DRAWING, title = "old", content = canvasJson, updatedAt = 1))
        val before = counts(dst, dstCanvas)
        try { FullBackup.restore(dst, dstCanvas, null, text, failAfterCanvasForTest = true); fail("must fail") } catch (e: IllegalStateException) { /* expected */ }
        assertEquals(before, counts(dst, dstCanvas))
        assertEquals("old", dstCanvas.dao().allForBackup().single().title)
    }

    private val inkJson = """{"strokes":[{"c":1,"p":[1,2,3]}],"fp":"fp-1"}"""

    @Test fun noteInkRoundTripsByNoteSyncIdNotRowId() = runBlocking {
        val ids = seed()
        val alphaId = ids[0]
        srcCanvas.noteInkDao().upsert(NoteInkEntity(alphaId, inkJson, 77))
        val text = FullBackup.export(src, srcCanvas, null)
        val o = JSONObject(text)
        assertEquals(1, o.getJSONArray("noteInk").length()); assertEquals(1, o.getJSONObject("counts").getInt("noteInk"))
        // destination row ids differ from the source ids
        dst.noteDao().insertNoteIgnore(NoteEntity(title = "pre-existing", content = "keep me", syncId = "pre-1"))
        FullBackup.restore(dst, dstCanvas, null, text)
        val alphaSync = src.noteDao().getAllNotesForExport().first { it.id == alphaId }.syncId
        val newAlpha = dst.noteDao().getAllNotesForExport().first { it.syncId == alphaSync }
        val restored = dstCanvas.noteInkDao().get(newAlpha.id)
        assertNotNull("ink restored for the remapped note id", restored)
        assertEquals(inkJson, restored!!.content); assertEquals(77L, restored.updatedAt)
        assertEquals(1, dstCanvas.noteInkDao().allForBackup().size)
        // restoring again must not duplicate or overwrite
        dstCanvas.noteInkDao().upsert(NoteInkEntity(newAlpha.id, """{"strokes":[]}""", 99))
        FullBackup.restore(dst, dstCanvas, null, text)
        assertEquals("""{"strokes":[]}""", dstCanvas.noteInkDao().get(newAlpha.id)!!.content)
    }

    @Test fun backupWithoutNoteInkSectionStillRestores() = runBlocking {
        seed()
        val o = JSONObject(FullBackup.export(src, srcCanvas, null))
        o.remove("noteInk"); o.getJSONObject("counts").remove("noteInk")
        val r = FullBackup.restore(dst, dstCanvas, null, o.toString())
        assertEquals(3, r.notesAdded)
        assertEquals(0, dstCanvas.noteInkDao().allForBackup().size)
    }

    @Test fun annotationPointingAtMissingNoteIsRejectedBeforeAnyWrite() = runBlocking {
        seed()
        val o = JSONObject(FullBackup.export(src, srcCanvas, null))
        o.put("noteInk", org.json.JSONArray().put(JSONObject().put("noteSyncId", "nope").put("content", inkJson).put("updatedAt", 1)))
        o.getJSONObject("counts").put("noteInk", 1)
        try { FullBackup.restore(dst, dstCanvas, null, o.toString()); fail("must reject") } catch (e: BackupFormatException) { /* expected */ }
        assertEquals(0, dst.noteDao().getAllNotesForExport().size)
        assertEquals(0, dstCanvas.dao().allForBackup().size)
    }

    @Test fun restoreHoldsTheLifecycleLockSoNoDeleteCanInterleave() = runBlocking {
        val ids = seed()
        srcCanvas.noteInkDao().upsert(NoteInkEntity(ids[0], inkJson, 1))
        val text = FullBackup.export(src, srcCanvas, null)
        var lockFreeDuringRestore: Boolean? = null
        FullBackup.afterNotesWrittenForTest = {
            // A delete or ink save would need this same lock; it must be unavailable in the window between notes and ink.
            val got = NoteLifecycle.lock.tryLock()
            if (got) NoteLifecycle.lock.unlock()
            lockFreeDuringRestore = got
        }
        try { FullBackup.restore(dst, dstCanvas, null, text) } finally { FullBackup.afterNotesWrittenForTest = null }
        assertEquals("lock must be held during restore", false, lockFreeDuringRestore)
        assertTrue("lock released after restore", NoteLifecycle.lock.tryLock().also { if (it) NoteLifecycle.lock.unlock() })
    }

    @Test fun pruneRemovesOnlyInkWhoseNoteRowIsGone() = runBlocking {
        val ids = seed() // ids[2] is a trashed note: it keeps its layer
        val cd = srcCanvas.noteInkDao()
        cd.upsert(NoteInkEntity(ids[0], inkJson, 1)); cd.upsert(NoteInkEntity(ids[2], inkJson, 2)); cd.upsert(NoteInkEntity(9999L, inkJson, 3))
        val removed = NoteLifecycle.pruneOrphanInk(src, srcCanvas)
        assertEquals(1, removed)
        assertEquals(setOf(ids[0], ids[2]), cd.allNoteIds().toSet())
        // deleted for good: the layer goes on the next prune, and a later save cannot recreate it without a row
        src.noteDao().deletePermanently(ids[0])
        assertEquals(1, NoteLifecycle.pruneOrphanInk(src, srcCanvas))
        assertEquals(setOf(ids[2]), cd.allNoteIds().toSet())
    }
}
