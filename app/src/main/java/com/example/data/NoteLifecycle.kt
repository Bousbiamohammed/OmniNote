package com.example.data

import kotlinx.coroutines.sync.Mutex

/**
 * Notes and ink annotations live in two database files, so no single transaction covers both.
 * Every path that deletes notes, saves ink or restores a backup takes this one lock, so these steps
 * run one after the other and no ink layer can be written for a note that is being deleted.
 */
object NoteLifecycle {
    val lock = Mutex()

    /**
     * Removes annotation layers whose note row no longer exists. Call only while holding [lock].
     * Trashed notes still have a row, so they keep their layer.
     */
    suspend fun pruneOrphanInk(db: AppDatabase, canvas: CanvasDatabase): Int {
        val live = db.noteDao().getEverything().map { it.id }.toSet()
        val dao = canvas.noteInkDao()
        var removed = 0
        for (id in dao.allNoteIds()) if (id !in live) { dao.delete(id); removed++ }
        return removed
    }
}
