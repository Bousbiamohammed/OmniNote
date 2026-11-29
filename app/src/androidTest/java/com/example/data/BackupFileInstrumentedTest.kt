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
}
