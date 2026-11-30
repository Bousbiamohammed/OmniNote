package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.example.data.importer.ImportedNote

/** Real Room database (in memory): trash timing, import and purge must not touch other notes, their links or their tasks. */
@RunWith(RobolectricTestRunner::class)
class NoteDataSafetyTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: NoteDao
    private lateinit var tasks: TaskDao
    private lateinit var repo: NoteRepository
    private val day = TrashPolicy.DAY_MS

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.noteDao(); tasks = db.taskDao(); repo = NoteRepository(dao)
    }
    @After fun tearDown() = db.close()

    private fun linksOf(id: Long) = runBlocking { db.query("SELECT COUNT(*) FROM note_links WHERE sourceNoteId = $id", null).use { c -> c.moveToFirst(); c.getInt(0) } }

    @Test fun purgeDeletesOnlyExpiredTrashAndKeepsEverythingElse() = runBlocking {
        val now = 2_000_000_000_000L
        val keep = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "Keep", content = "see [[Old]] and [[Fresh]]\n<!--omni-style:2,3,1-->"))
        val old = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "Old", content = "has [[Keep]]", isTrashed = true, trashedAt = now - 31 * day))
        val edge = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "Edge", content = "x", isTrashed = true, trashedAt = now - 30 * day))
        val fresh = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "Fresh", content = "x", isTrashed = true, trashedAt = now - 29 * day))
        val unknown = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "Unknown", content = "x", isTrashed = true, trashedAt = null))
        val future = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "Future", content = "x", isTrashed = true, trashedAt = now + 9 * day))
        val taskOnOld = tasks.insertTask(TaskEntity(title = "t-old", parentNoteId = old))
        val taskOnKeep = tasks.insertTask(TaskEntity(title = "t-keep", parentNoteId = keep))

        val deleted = repo.purgeExpiredTrash(now)
        assertEquals(2, deleted.size)
        assertNull(dao.getNoteById(old)); assertNull(dao.getNoteById(edge))
        for (id in listOf(keep, fresh, unknown, future)) assertNotNull(dao.getNoteById(id))
        assertEquals("see [[Old]] and [[Fresh]]\n<!--omni-style:2,3,1-->", dao.getNoteById(keep)!!.content)
        assertEquals(2, linksOf(keep))                       // links of untouched notes retained
        assertEquals(0, linksOf(old))                        // only the deleted note's own links go
        assertNotNull(tasks.getTaskById(taskOnKeep))
        assertNull(tasks.getTaskById(taskOnOld)!!.parentNoteId) // task survives (SET_NULL), it is not cascaded away
    }

    @Test fun turningOnStampsUnknownTrashWithoutDeletingAnything() = runBlocking {
        val now = 2_000_000_000_000L
        val a = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "A", content = "x", isTrashed = true, trashedAt = null, updatedAt = 1L))
        assertEquals(1, repo.stampUnknownTrashTimes(now))
        assertEquals(now, dao.getNoteById(a)!!.trashedAt)
        assertTrue(repo.purgeExpiredTrash(now + 29 * day).isEmpty())
        assertEquals(1, repo.purgeExpiredTrash(now + 30 * day).size)
    }

    @Test fun trashAndRestoreSetAndClearTrashedAtAndKeepSyncId() = runBlocking {
        val id = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "N", content = "c", syncId = "sid-1"))
        dao.moveToTrash(id, 5000L)
        assertEquals(5000L, dao.getNoteById(id)!!.trashedAt)
        dao.restoreFromTrash(id, 6000L)
        val n = dao.getNoteById(id)!!
        assertNull(n.trashedAt); assertEquals("sid-1", n.syncId); assertEquals(false, n.isTrashed)
    }

    @Test fun importNeverTouchesExistingNotesLinksOrTasks() = runBlocking {
        val a = dao.upsertNoteWithExtractedLinks(NoteEntity(title = "A", content = "link [[B]]\n<!--omni-style:1,1,0-->"))
        val t = tasks.insertTask(TaskEntity(title = "t", parentNoteId = a))
        val incoming = listOf(ImportedNote("A", "different"), ImportedNote("A", "link [[B]]\n<!--omni-style:1,1,0-->"), ImportedNote("New", "n"))
        val plan = repo.importNotes(incoming)
        assertEquals(2, plan.toAdd.size)
        assertEquals(1, plan.duplicates)
        assertEquals("link [[B]]\n<!--omni-style:1,1,0-->", dao.getNoteById(a)!!.content)
        assertEquals(1, linksOf(a))
        assertEquals(a, tasks.getTaskById(t)!!.parentNoteId)
        assertEquals(3, dao.getEverything().size)
        assertEquals(3, dao.getEverything().map { it.syncId }.toSet().size)
        // second import of the same files adds nothing
        assertEquals(0, repo.importNotes(incoming).toAdd.size)
    }
}
