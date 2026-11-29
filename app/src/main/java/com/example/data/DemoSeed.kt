package com.example.data

import android.content.Context
import androidx.room.withTransaction
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.first
import java.util.UUID

/** Room-owned marker table (AppDatabase v4, migration 3->4 creates it empty, so existing installs are never seeded). */
@Entity(tableName = "demo_seed_state")
data class DemoSeedStateEntity(@PrimaryKey val k: String)

@Dao
interface DemoSeedStateDao {
    @Query("SELECT COUNT(*) FROM demo_seed_state WHERE k = :k")
    suspend fun has(k: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun put(e: DemoSeedStateEntity)

    @Query("DELETE FROM demo_seed_state WHERE k = :k")
    suspend fun remove(k: String)
}

/**
 * First-install examples. They are created only when AppDatabase is created for the first time
 * (Room's onCreate), never from "the library looks empty", so an upgrade over an existing install,
 * a restore or a sign-in never adds them. The two pending flags are set when the database file is
 * created and cleared only after the rows are committed, so a crash in between is retried without
 * duplicates (fixed sync ids for notes, title checks for tasks and drawings). Once they are
 * cleared nothing is ever added again, so deleting an example keeps it deleted.
 */
/**
 * First-install examples. The "pending" markers live INSIDE the databases, not in SharedPreferences, so they commit or
 * roll back together with the rows they describe:
 *  - AppDatabase.onCreate (only when the database file is first created) writes the row 'seed_pending' into
 *    demo_seed_state. An upgrade, restore or sign-in never writes it, so nothing is ever seeded from "looks empty".
 *  - The notes+tasks seed deletes that row in the same transaction that inserts the rows: all or nothing.
 *  - The canvas samples live in the separate canvas database, which has its own 'seeded' row written in the same
 *    transaction as the two documents; the app database row is removed afterwards (a crash in between is repaired
 *    on the next start without inserting again).
 * Once a marker is gone nothing is added again, so a sample the user deleted stays deleted.
 * Notes use fixed sync ids so a reinstall that signs in converges on the same ids; SyncPlanner treats a pristine
 * sample as "cloud wins" (see its pristineDemo parameter).
 */
object DemoSeed {
    const val PENDING = "seed_pending"
    const val CANVAS_ID_DRAWING = 9_000_000_001L
    const val CANVAS_ID_MINDMAP = 9_000_000_002L

    /** Called from AppDatabase.onCreate only (file creation, tables already exist). */
    fun markPending(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT OR IGNORE INTO demo_seed_state (k) VALUES ('$PENDING')")
    }

    private fun syncIdFor(index: Int): String =
        UUID.nameUUIDFromBytes("omninote-demo-note-$index".toByteArray()).toString()

    /** Sync ids of sample notes that are still exactly as seeded. Used by the sync planner so the cloud copy wins on a first pairing. */
    fun pristineIds(local: List<NoteEntity>): Set<String> {
        val bySync = local.associateBy { it.syncId }
        return DemoSeedData.notes.mapIndexedNotNull { i, n ->
            val l = bySync[syncIdFor(i)]
            if (l != null && l.title == n.title && l.content == n.content) l.syncId else null
        }.toSet()
    }

    /**
     * Notes and tasks plus the marker removal are ONE Room transaction. The two canvas samples use fixed ids with
     * "insert if absent", so a retry after a crash between the two databases changes nothing; the retry happens
     * before the UI is shown (see NotesViewModel.seedSettled), so nobody can delete a sample in between.
     * Must be called off the main thread.
     */
    suspend fun seedIfPending(db: AppDatabase, canvasDb: CanvasDatabase) {
        val state = db.seedStateDao()
        if (state.has(PENDING) == 0) return
        val noteDao = db.noteDao()
        val taskDao = db.taskDao()
        db.withTransaction {
            DemoSeedData.notes.forEachIndexed { i, n ->
                val sid = syncIdFor(i)
                if (noteDao.getBySyncId(sid) == null) {
                    noteDao.upsertNoteWithExtractedLinks(
                        NoteEntity(
                            title = n.title, content = n.content, emoji = n.emoji, colorHex = n.colorHex,
                            tags = n.tags, folder = n.folder, syncId = sid
                        )
                    )
                }
            }
            // Second pass so [[links]] to notes created later in the list resolve too.
            DemoSeedData.notes.indices.forEach { i ->
                noteDao.getBySyncId(syncIdFor(i))?.let { noteDao.upsertNoteWithExtractedLinks(it) }
            }
            val have = taskDao.getAllTasksList().map { it.title }.toSet()
            DemoSeedData.tasks.filter { it.title !in have }
                .forEach { taskDao.insertTask(TaskEntity(title = it.title, tag = it.tag)) }
        }
        // Canvas samples next (separate database, insert-if-absent), marker last.
        val now = System.currentTimeMillis()
        val cdao = canvasDb.dao()
        cdao.insertIfAbsent(CanvasDocEntity(CANVAS_ID_DRAWING, CanvasDocEntity.KIND_DRAWING, DemoSeedData.DRAWING_TITLE, DemoSeedData.drawingJson, now))
        cdao.insertIfAbsent(CanvasDocEntity(CANVAS_ID_MINDMAP, CanvasDocEntity.KIND_MINDMAP, DemoSeedData.MINDMAP_TITLE, DemoSeedData.mindMapJson, now))
        state.remove(PENDING)
    }
}
