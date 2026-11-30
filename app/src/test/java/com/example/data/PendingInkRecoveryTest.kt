package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.FullBackup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Failure injection for the interrupted two-database restore. The crash is simulated by throwing from the
 * test hook after the notes transaction committed and before ink is attached; that leaves exactly the state a
 * killed process leaves behind (notes + journal committed, no ink). Recovery is then run the way app start runs it.
 */
@RunWith(RobolectricTestRunner::class)
class PendingInkRecoveryTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var src: AppDatabase
    private lateinit var srcC: CanvasDatabase
    private lateinit var dst: AppDatabase
    private lateinit var dstC: CanvasDatabase
    private val inkA = """{"strokes":[{"c":1,"p":[1,2,3]}],"fp":"A"}"""
    private val inkB = """{"strokes":[{"c":2,"p":[4,5]}],"fp":"B"}"""

    @Before fun setUp() {
        fun app() = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        fun canvas() = Room.inMemoryDatabaseBuilder(ctx, CanvasDatabase::class.java).allowMainThreadQueries().build()
        src = app(); srcC = canvas(); dst = app(); dstC = canvas()
    }

    @After fun tearDown() {
        FullBackup.afterNotesWrittenForTest = null
        src.close(); srcC.close(); dst.close(); dstC.close()
    }

    /** Two notes with ink in the source; returns the backup text. Styled content proves the style header is part of the fingerprint input. */
    private fun backupWithInk(): String = runBlocking {
        val a = src.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "A", content = "alpha body", syncId = "sync-a"))
        val b = src.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "B", content = "beta body", syncId = "sync-b"))
        srcC.noteInkDao().upsert(NoteInkEntity(a, inkA, 11))
        srcC.noteInkDao().upsert(NoteInkEntity(b, inkB, 22))
        FullBackup.export(src, srcC, null)
    }

    private fun crashRestore(text: String) = runBlocking {
        FullBackup.afterNotesWrittenForTest = { throw IllegalStateException("simulated kill after notes commit") }
        try { FullBackup.restore(dst, dstC, null, text); fail("hook must interrupt the restore") } catch (_: IllegalStateException) { }
        FullBackup.afterNotesWrittenForTest = null
    }

    private fun recover() = runBlocking { NoteLifecycle.lock.withLockForTest { NoteLifecycle.applyPendingInk(dst, dstC) } }
    private suspend fun <T> kotlinx.coroutines.sync.Mutex.withLockForTest(f: suspend () -> T): T { lock(); try { return f() } finally { unlock() } }
    private fun noteBySync(s: String) = runBlocking { dst.noteDao().getAllNotesForExport().first { it.syncId == s } }

    @Test fun crashAfterNotesCommit_journalExistsAndNoInk_thenRecoveryAttachesExactInk() = runBlocking {
        crashRestore(backupWithInk())
        assertEquals(2, dst.restoreInkPendingDao().count())
        assertEquals(0, dstC.noteInkDao().allForBackup().size)
        val rep = recover()
        assertEquals(2, rep.applied); assertEquals(0, rep.notAttached)
        assertEquals(inkA, dstC.noteInkDao().get(noteBySync("sync-a").id)!!.content)
        assertEquals(22L, dstC.noteInkDao().get(noteBySync("sync-b").id)!!.updatedAt)
        assertEquals(0, dst.restoreInkPendingDao().count())
        // notes themselves are exactly what the backup had
        assertEquals("alpha body", noteBySync("sync-a").content)
    }

    @Test fun recoveryIsIdempotent() = runBlocking {
        crashRestore(backupWithInk())
        assertEquals(2, recover().applied)
        val again = recover()
        assertTrue(again.isEmpty)
        assertEquals(2, dstC.noteInkDao().allForBackup().size)
    }

    @Test fun noteEditedAfterCrash_inkIsNotAttachedAndIsCounted() = runBlocking {
        crashRestore(backupWithInk())
        val a = noteBySync("sync-a")
        dst.noteDao().upsertNoteWithExtractedLinks(a.copy(content = "alpha body, edited by the user"))
        val rep = recover()
        assertEquals(1, rep.noteEdited); assertEquals(1, rep.applied)
        assertNull(dstC.noteInkDao().get(a.id))
        assertNotNull(dstC.noteInkDao().get(noteBySync("sync-b").id))
        assertEquals("alpha body, edited by the user", noteBySync("sync-a").content)
        assertEquals(0, dst.restoreInkPendingDao().count())
    }

    @Test fun styleHeaderChangeCountsAsEdited() = runBlocking {
        crashRestore(backupWithInk())
        val a = noteBySync("sync-a")
        dst.noteDao().upsertNoteWithExtractedLinks(a.copy(content = com.example.ui.components.NoteStyle.join(com.example.ui.components.NoteStyle(size = 2, font = 3), a.content)))
        assertEquals(1, recover().noteEdited) // font/size live in the stored content header, so a style change is detected
        assertNull(dstC.noteInkDao().get(a.id))
    }

    @Test fun noteDeletedAfterCrash_noOrphanInk() = runBlocking {
        crashRestore(backupWithInk())
        val a = noteBySync("sync-a")
        dst.noteDao().deletePermanently(a.id)
        val rep = recover()
        assertEquals(1, rep.noteGone); assertEquals(1, rep.applied)
        assertNull(dstC.noteInkDao().get(a.id))
        assertEquals(0, NoteLifecycle.pruneOrphanInk(dst, dstC))
    }

    @Test fun crashAfterInkCommitBeforeJournalDelete_identicalInkIsReportedAsAlreadyApplied() = runBlocking {
        crashRestore(backupWithInk())
        val a = noteBySync("sync-a")
        dstC.noteInkDao().upsert(NoteInkEntity(a.id, inkA, 11)) // the ink commit that happened before the kill
        val rep = recover()
        assertEquals(1, rep.alreadyApplied); assertEquals(0, rep.conflictingInkKept); assertEquals(1, rep.applied)
        assertEquals(inkA, dstC.noteInkDao().get(a.id)!!.content)
        assertEquals(0, dst.restoreInkPendingDao().count())
    }

    @Test fun conflictingExistingInkAlwaysWins() = runBlocking {
        crashRestore(backupWithInk())
        val a = noteBySync("sync-a")
        val mine = """{"strokes":[],"fp":"mine"}"""
        dstC.noteInkDao().upsert(NoteInkEntity(a.id, mine, 99))
        val rep = recover()
        assertEquals(1, rep.conflictingInkKept); assertEquals(0, rep.alreadyApplied)
        assertEquals(mine, dstC.noteInkDao().get(a.id)!!.content)
    }

    @Test fun preExistingNoteWithoutInkNeverGetsJournalOrInk() = runBlocking {
        val text = backupWithInk()
        // the destination already has note A (same syncId) with no ink, and it was changed locally
        dst.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "A (mine)", content = "my own text", syncId = "sync-a"))
        FullBackup.restore(dst, dstC, null, text)
        val a = noteBySync("sync-a")
        assertEquals("my own text", a.content)
        assertNull("pre-existing note must not receive backup ink", dstC.noteInkDao().get(a.id))
        assertNotNull(dstC.noteInkDao().get(noteBySync("sync-b").id))
        assertEquals(0, dst.restoreInkPendingDao().count())
        // and a later recovery pass cannot attach it either
        assertTrue(recover().isEmpty)
        assertNull(dstC.noteInkDao().get(a.id))
    }

    @Test fun syncIdMismatchOnRecycledIdIsNeverWritten() = runBlocking {
        val id = dst.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Other", content = "x", syncId = "other-sync"))
        dst.restoreInkPendingDao().insertAll(listOf(RestoreInkPendingEntity(id, "sync-a", NoteLifecycle.contentFingerprint("x"), inkA, 1, 1)))
        val rep = recover()
        assertEquals(1, rep.syncIdMismatch)
        assertNull(dstC.noteInkDao().get(id))
        assertEquals(0, dst.restoreInkPendingDao().count())
    }

    @Test fun normalRestoreLeavesNoJournalAndAttachesInk() = runBlocking {
        val r = FullBackup.restore(dst, dstC, null, backupWithInk())
        assertEquals(2, r.notesAdded)
        assertEquals(2, dstC.noteInkDao().allForBackup().size)
        assertEquals(0, dst.restoreInkPendingDao().count())
        assertTrue(r.warnings.none { it.contains("annotation", ignoreCase = true) })
    }

    @Test fun journalAndNoteInsertShareOneTransaction() = runBlocking {
        try {
            dst.withTransaction {
                val id = dst.noteDao().insertNoteIgnore(NoteEntity(title = "T", content = "c", syncId = "tx-1"))
                dst.restoreInkPendingDao().insertAll(listOf(RestoreInkPendingEntity(id, "tx-1", "fp", inkA, 1, 1)))
                throw IllegalStateException("rollback")
            }
        } catch (_: IllegalStateException) { }
        assertEquals(0, dst.restoreInkPendingDao().count())
        assertTrue(dst.noteDao().getAllNotesForExport().none { it.syncId == "tx-1" })
    }

    @Test fun colourOrTypewriterChangeDoesNotMoveTextSoInkStillAttaches() = runBlocking {
        crashRestore(backupWithInk())
        val a = noteBySync("sync-a")
        dst.noteDao().upsertNoteWithExtractedLinks(a.copy(content = com.example.ui.components.NoteStyle.join(com.example.ui.components.NoteStyle(color = 2, tw = 1), a.content)))
        assertEquals(0, recover().noteEdited)
        assertNotNull(dstC.noteInkDao().get(a.id))
    }

    @Test fun fingerprintUsesTheSameInputsAsTheEditorInkFingerprint() {
        // Same body text + font + size => same value; any of the three differing => different value.
        val s = com.example.ui.components.NoteStyle(size = 2, font = 3)
        val base = NoteLifecycle.contentFingerprint(com.example.ui.components.NoteStyle.join(s, "hello"))
        assertEquals(base, NoteLifecycle.contentFingerprint(com.example.ui.components.NoteStyle.join(s.copy(color = 5, bg = 1, tw = 2), "hello")))
        assertTrue(base != NoteLifecycle.contentFingerprint(com.example.ui.components.NoteStyle.join(s, "hello!")))
        assertTrue(base != NoteLifecycle.contentFingerprint(com.example.ui.components.NoteStyle.join(s.copy(font = 4), "hello")))
        assertTrue(base != NoteLifecycle.contentFingerprint(com.example.ui.components.NoteStyle.join(s.copy(size = 3), "hello")))
    }

    @Test fun summaryIsStoredDurablyInTheNotesDatabase() = runBlocking {
        crashRestore(backupWithInk())
        val a = noteBySync("sync-a")
        dst.noteDao().upsertNoteWithExtractedLinks(a.copy(content = "changed"))
        recover()
        val sum = dst.restoreInkPendingDao().summary()
        assertNotNull(sum)
        assertEquals(1, sum!!.applied); assertEquals(1, sum.noteEdited); assertEquals(0, sum.stillPending)
    }

    @Test fun summaryAccumulatesUnseenOutcomesUntilAcknowledged() = runBlocking {
        crashRestore(backupWithInk())
        dst.noteDao().upsertNoteWithExtractedLinks(noteBySync("sync-a").copy(content = "changed"))
        recover() // 1 applied, 1 edited
        // a second pass with new work must not erase the first outcome
        val id = dst.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Other", content = "x", syncId = "other-sync"))
        dst.restoreInkPendingDao().insertAll(listOf(RestoreInkPendingEntity(id, "sync-zzz", "f", inkA, 1, 1)))
        recover() // 1 syncId mismatch
        val sum = dst.restoreInkPendingDao().summary()!!
        assertEquals(1, sum.applied); assertEquals(1, sum.noteEdited); assertEquals(1, sum.syncIdMismatch)
        dst.restoreInkPendingDao().acknowledgeSummary()
        assertNull(dst.restoreInkPendingDao().summary())
    }
}
