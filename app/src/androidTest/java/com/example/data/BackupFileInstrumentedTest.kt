package com.example.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.backup.BackupFiles
import com.example.data.backup.BackupFormatException
import com.example.data.backup.FullBackup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs on a real Android runtime: backup file write, byte-exact read back, damaged-file rejection, restore. */
@RunWith(AndroidJUnit4::class)
class BackupFileInstrumentedTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun app() = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
    private fun canvas() = Room.inMemoryDatabaseBuilder(ctx, CanvasDatabase::class.java).allowMainThreadQueries().build()

    @Test fun fileBackupRoundTripOnDevice(): Unit = runBlocking {
        val src = app(); val srcC = canvas(); val dst = app(); val dstC = canvas()
        try {
            val nd = src.noteDao()
            val b = nd.upsertNoteWithExtractedLinks(NoteEntity(title = "Beta", content = "plain"))
            nd.upsertNoteWithExtractedLinks(NoteEntity(title = "Alpha", content = "see [[Beta]]", isPinned = true))
            src.taskDao().insertTask(TaskEntity(title = "T1", parentNoteId = b, parentNoteTitle = "Beta"))
            srcC.dao().insert(CanvasDocEntity(kind = CanvasDocEntity.KIND_DRAWING, title = "Draw", content = """{"s":[1]}""", updatedAt = 1))
            val file = File(ctx.cacheDir, "omninote-backup-test.json")
            val uri = Uri.fromFile(file)
            val size = BackupFiles.writeVerified(ctx, uri, FullBackup.export(src, srcC, null))
            assertTrue(size > 0 && file.length().toInt() == size)

            val r = FullBackup.restore(dst, dstC, null, BackupFiles.read(ctx, uri))
            assertEquals(2, r.notesAdded); assertEquals(1, r.tasksAdded); assertEquals(1, r.canvasAdded)
            assertEquals(1, dst.noteDao().getAllLinksForBackup().size)

            // damaged and truncated files are refused and change nothing
            val bad = File(ctx.cacheDir, "omninote-bad.json").apply { writeText(file.readText().dropLast(40)) }
            try { FullBackup.restore(dst, dstC, null, BackupFiles.read(ctx, Uri.fromFile(bad))); fail("should reject") } catch (_: BackupFormatException) {}
            assertEquals(2, dst.noteDao().getAllNotesForExport().size)
            file.delete(); bad.delete()
        } finally { src.close(); srcC.close(); dst.close(); dstC.close() }
    }

    /** Real runtime export -> file -> read -> restore into empty databases whose row ids differ: each annotation lands on its own note. */
    @Test fun inkSurvivesFileBackupAndLandsOnTheCorrectRestoredNote(): Unit = runBlocking {
        val src = app(); val srcC = canvas(); val dst = app(); val dstC = canvas()
        try {
            // shift destination row ids so a wrong id mapping cannot pass by luck
            dst.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Existing", content = "keep me", syncId = "pre-existing-1"))
            dst.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Existing 2", content = "keep me too", syncId = "pre-existing-2"))
            val first = src.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Inked A", content = "alpha body"))
            val second = src.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Inked B", content = "beta body"))
            src.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "No ink", content = "plain"))
            val inkA = """{"v":1,"strokes":[{"c":1,"p":[0.1,0.2,0.3,0.4]}],"marker":"A"}"""
            val inkB = """{"v":1,"strokes":[{"c":2,"p":[0.5,0.6]}],"marker":"B"}"""
            srcC.noteInkDao().upsert(NoteInkEntity(first, inkA, 10))
            srcC.noteInkDao().upsert(NoteInkEntity(second, inkB, 20))
            val file = File(ctx.cacheDir, "omninote-ink-backup-test.json")
            val uri = Uri.fromFile(file)
            BackupFiles.writeVerified(ctx, uri, FullBackup.export(src, srcC, null))
            FullBackup.restore(dst, dstC, null, BackupFiles.read(ctx, uri))
            val all = dst.noteDao().getAllNotesForExport()
            assertEquals(5, all.size)
            val a = all.first { it.title == "Inked A" }; val b = all.first { it.title == "Inked B" }; val n = all.first { it.title == "No ink" }
            assertEquals(inkA, dstC.noteInkDao().get(a.id)!!.content)
            assertEquals(inkB, dstC.noteInkDao().get(b.id)!!.content)
            assertNull(dstC.noteInkDao().get(n.id))
            assertEquals(2, dstC.noteInkDao().allForBackup().size)
            // pre-existing notes untouched and without ink
            assertEquals("keep me", all.first { it.syncId == "pre-existing-1" }.content)
            file.delete()
        } finally { src.close(); srcC.close(); dst.close(); dstC.close() }
    }
}
