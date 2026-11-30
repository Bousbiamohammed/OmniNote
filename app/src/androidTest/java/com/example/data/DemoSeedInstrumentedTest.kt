package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.RoomDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.backup.FullBackup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** First-install samples on a real Android runtime, with real database files (create, reopen, delete, crash retry, upgrade). */
@RunWith(AndroidJUnit4::class)
class DemoSeedInstrumentedTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val appName = "seedtest_app"
    private val canvasName = "seedtest_canvas"

    @Before @After fun wipe() { ctx.deleteDatabase(appName); ctx.deleteDatabase(canvasName) }

    private fun openApp(): AppDatabase = Room.databaseBuilder(ctx, AppDatabase::class.java, appName)
        .addMigrations(AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
        .addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) { DemoSeed.markPending(db) } // same call as production
        }).build()

    private fun openCanvas() = Room.databaseBuilder(ctx, CanvasDatabase::class.java, canvasName).build()

    @Test fun freshReopenDeleteAndCrashRetry(): Unit = runBlocking {
        var app = openApp(); var cv = openCanvas()
        DemoSeed.seedIfPending(app, cv)
        assertEquals(DemoSeedData.notes.size, app.noteDao().getEverything().size)
        assertEquals(DemoSeedData.tasks.size, app.taskDao().getAllTasksList().size)
        assertEquals(2, cv.dao().allForBackup().size)
        assertEquals(0, app.seedStateDao().has(DemoSeed.PENDING))
        // the sample drawing and mind map decode with the real codecs
        val docs = cv.dao().allForBackup()
        assertTrue(docs.any { it.kind == CanvasDocEntity.KIND_MINDMAP && com.example.ui.canvas.MindMapCodec.decode(it.content).nodes.size > 3 })
        val dr = docs.first { it.kind == CanvasDocEntity.KIND_DRAWING }
        assertTrue(com.example.ui.canvas.DrawingCodec.decode(dr.content).isNotEmpty())
        // every [[link]] in a sample resolves to a sample note title
        val titles = app.noteDao().getEverything().map { it.title }.toSet()
        Regex("\\[\\[([^\\]]+)\\]\\]").findAll(app.noteDao().getEverything().joinToString("\n") { it.content }).forEach {
            val t = it.groupValues[1].substringBefore("|")
            assertTrue("dangling link: $t", t in titles || t == "double brackets")
        }

        // reopen: nothing is added again
        app.close(); cv.close(); app = openApp(); cv = openCanvas()
        DemoSeed.seedIfPending(app, cv)
        assertEquals(DemoSeedData.notes.size, app.noteDao().getEverything().size)
        assertEquals(2, cv.dao().allForBackup().size)

        // delete one of each, reopen and seed again: deleted samples stay deleted
        val victim = app.noteDao().getEverything().first()
        app.noteDao().deletePermanently(victim.id)
        app.taskDao().getAllTasksList().first().let { app.taskDao().deleteTask(it) }
        cv.dao().delete(cv.dao().allForBackup().first().id)
        app.close(); cv.close(); app = openApp(); cv = openCanvas()
        DemoSeed.seedIfPending(app, cv)
        assertEquals(DemoSeedData.notes.size - 1, app.noteDao().getEverything().size)
        assertEquals(DemoSeedData.tasks.size - 1, app.taskDao().getAllTasksList().size)
        assertEquals(1, cv.dao().allForBackup().size)

        // backup round trip including the samples
        val text = FullBackup.export(app, cv, null)
        val dst = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val dstC = Room.inMemoryDatabaseBuilder(ctx, CanvasDatabase::class.java).allowMainThreadQueries().build()
        val r = FullBackup.restore(dst, dstC, null, text)
        assertEquals(DemoSeedData.notes.size - 1, r.notesAdded); assertEquals(1, r.canvasAdded)
        dst.close(); dstC.close(); app.close(); cv.close()
    }

    @Test fun crashAfterCommitBeforeMarkerRemovalAddsNothing(): Unit = runBlocking {
        val app = openApp(); val cv = openCanvas()
        DemoSeed.seedIfPending(app, cv)
        // simulate: rows are committed but the marker is still there (process died before removing it)
        app.seedStateDao().put(DemoSeedStateEntity(DemoSeed.PENDING))
        DemoSeed.seedIfPending(app, cv)
        assertEquals(DemoSeedData.notes.size, app.noteDao().getEverything().size)
        assertEquals(DemoSeedData.tasks.size, app.taskDao().getAllTasksList().size)
        assertEquals(2, cv.dao().allForBackup().size)
        assertEquals(0, app.seedStateDao().has(DemoSeed.PENDING))
        app.close(); cv.close()
    }

    @Test fun upgradeFromV3KeepsNotesAndNeverSeeds(): Unit = runBlocking {
        var app = openApp()
        app.noteDao().upsertNoteWithExtractedLinks(NoteEntity(title = "Mine", content = "keep me"))
        app.close()
        // make the file look like an installed v3 database (no marker table, version 3)
        val raw = android.database.sqlite.SQLiteDatabase.openDatabase(ctx.getDatabasePath(appName).path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)
        raw.execSQL("DROP TABLE demo_seed_state"); raw.execSQL("PRAGMA user_version = 3"); raw.close()
        app = openApp() // Room runs MIGRATION_3_4 and validates the schema; it throws if the table does not match
        val cv = openCanvas()
        DemoSeed.seedIfPending(app, cv)
        assertEquals(listOf("Mine"), app.noteDao().getEverything().map { it.title })
        assertEquals(0, app.taskDao().getAllTasksList().size)
        assertEquals(0, cv.dao().allForBackup().size)
        app.close(); cv.close()
    }
}
