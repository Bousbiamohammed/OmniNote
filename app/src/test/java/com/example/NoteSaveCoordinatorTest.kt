package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.NewNoteSession
import com.example.data.NoteEntity
import com.example.data.NoteRepository
import com.example.data.NoteSaveCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteSaveCoordinatorTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: NoteRepository
    private lateinit var coordinator: NoteSaveCoordinator

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NoteRepository(db.noteDao())
        coordinator = NoteSaveCoordinator(repository)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun rowCount(): Int = db.noteDao().getAllNotesForExport().size

    @Test
    fun rapidSequentialEditsOfNewNote_leaveExactlyOneRowWithLatestText() = runBlocking {
        val before = rowCount()
        val session = NewNoteSession()
        var lastId = 0L
        val title = "Clean demo note"
        for (i in 1..40) {
            lastId = coordinator.save(
                NoteEntity(title = title.take(minOf(i, title.length)), content = "body " + "x".repeat(i)),
                session
            )
        }
        assertEquals(before + 1, rowCount())
        val saved = repository.getNoteById(lastId)!!
        assertEquals("Clean demo note", saved.title)
        assertEquals("body " + "x".repeat(40), saved.content)
    }

    @Test
    fun concurrentEditsOfNewNote_leaveExactlyOneRow() = runBlocking {
        val before = rowCount()
        val session = NewNoteSession()
        val ids = coroutineScope {
            (1..30).map { i ->
                async(Dispatchers.Default) {
                    coordinator.save(NoteEntity(title = "T$i", content = "c$i"), session)
                }
            }.awaitAll()
        }
        assertEquals(1, ids.toSet().size)
        assertEquals(before + 1, rowCount())
    }

    @Test
    fun reopenedNoteKeepsStableIdAndCreatedTime() = runBlocking {
        val session = NewNoteSession()
        val id = coordinator.save(NoteEntity(title = "First", content = "one"), session)
        val created = repository.getNoteById(id)!!.createdAt
        Thread.sleep(5)
        coordinator.save(NoteEntity(title = "Second", content = "two"), session)
        val reopened = repository.getNoteById(id)!!
        assertEquals("Second", reopened.title)
        assertEquals("two", reopened.content)
        assertEquals(created, reopened.createdAt)
    }

    @Test
    fun existingNoteStillUpdatesInPlace() = runBlocking {
        val id = repository.insert(NoteEntity(title = "Old", content = "old"))
        val before = rowCount()
        coordinator.save(NoteEntity(id = id, title = "New", content = "new"), null)
        assertEquals(before, rowCount())
        assertEquals("New", repository.getNoteById(id)!!.title)
    }

    @Test
    fun twoNewNoteSessionsCreateTwoSeparateNotes() = runBlocking {
        val a = coordinator.save(NoteEntity(title = "A", content = "a"), NewNoteSession())
        val b = coordinator.save(NoteEntity(title = "B", content = "b"), NewNoteSession())
        assertNotEquals(a, b)
    }
}
