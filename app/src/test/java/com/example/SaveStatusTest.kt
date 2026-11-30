package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.NewNoteSession
import com.example.data.NoteDao
import com.example.data.NoteEntity
import com.example.data.NoteRepository
import com.example.data.NoteSaveCoordinator
import com.example.data.SaveStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SaveStatusTest {
    private fun newDb(): AppDatabase =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @Test
    fun startsIdle_thenSavingWhenQueued_thenSavedOnlyAfterRealSuccess() = runBlocking {
        val db = newDb()
        val coordinator = NoteSaveCoordinator(NoteRepository(db.noteDao()))
        val session = NewNoteSession()
        assertEquals(SaveStatus.Idle, session.status.value)
        session.markQueued()
        assertEquals(SaveStatus.Saving, session.status.value)
        assertNotNull(coordinator.saveAndTrack(NoteEntity(title = "A", content = "a"), session))
        assertEquals(SaveStatus.Saved, session.status.value)
        db.close()
    }

    @Test
    fun olderSaveFinishingDoesNotShowSavedWhileNewerEditIsQueued() {
        val session = NewNoteSession()
        session.markQueued()
        session.markQueued()
        session.markFinished(true)
        assertEquals(SaveStatus.Saving, session.status.value)
        session.markFinished(true)
        assertEquals(SaveStatus.Saved, session.status.value)
    }

    private fun failingRepository(): NoteRepository {
        val dao = java.lang.reflect.Proxy.newProxyInstance(
            NoteDao::class.java.classLoader,
            arrayOf(NoteDao::class.java)
        ) { _, method, _ ->
            if (method.name.startsWith("upsert") || method.name.startsWith("insert") || method.name.startsWith("update")) {
                throw IllegalStateException("simulated disk failure")
            }
            null
        } as NoteDao
        return NoteRepository(dao)
    }

    @Test
    fun failureIsShown_andNotOverwrittenByAnotherNotesSuccess() = runBlocking {
        val failing = NewNoteSession()
        val other = NewNoteSession()
        failing.markQueued()
        assertNull(NoteSaveCoordinator(failingRepository()).saveAndTrack(NoteEntity(title = "X", content = "x"), failing))
        assertEquals(SaveStatus.Failed, failing.status.value)
        val okDb = newDb()
        val okCoordinator = NoteSaveCoordinator(NoteRepository(okDb.noteDao()))
        other.markQueued()
        assertNotNull(okCoordinator.saveAndTrack(NoteEntity(title = "Y", content = "y"), other))
        assertEquals(SaveStatus.Saved, other.status.value)
        assertEquals(SaveStatus.Failed, failing.status.value)
        okDb.close()
    }

    @Test
    fun failedOlderSaveWhileNewerQueuedStaysSaving_thenNewerResultWins() {
        val session = NewNoteSession()
        session.markQueued()
        session.markQueued()
        session.markFinished(false)
        assertEquals(SaveStatus.Saving, session.status.value)
        session.markFinished(true)
        assertEquals(SaveStatus.Saved, session.status.value)
    }
}
