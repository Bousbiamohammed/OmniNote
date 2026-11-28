package com.example.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Remembers which database row a brand-new note was saved to while its editor is open.
 * Without it every edit of a new note (id 0) inserted another row.
 */
class NewNoteSession {
    @Volatile
    internal var rowId: Long = 0L
}

/**
 * Saves notes one at a time. The first save of a new note inserts a row; later saves from the
 * same [NewNoteSession] update that same row and keep its created time, archive/trash flags and folder.
 * Saves of notes that already have an id behave exactly as before.
 */
class NoteSaveCoordinator(private val repository: NoteRepository) {
    private val mutex = Mutex()

    suspend fun save(note: NoteEntity, session: NewNoteSession? = null): Long = mutex.withLock {
        val now = System.currentTimeMillis()
        val knownRowId = if (note.id == 0L && session != null) session.rowId else 0L
        if (note.id == 0L && knownRowId == 0L) {
            val id = repository.insert(note.copy(createdAt = now, updatedAt = now))
            session?.rowId = id
            id
        } else if (note.id != 0L) {
            repository.update(note.copy(updatedAt = now))
            note.id
        } else {
            val existing = repository.getNoteById(knownRowId)
            val merged = if (existing != null) {
                note.copy(
                    id = knownRowId,
                    createdAt = existing.createdAt,
                    isArchived = existing.isArchived,
                    isTrashed = existing.isTrashed,
                    folder = existing.folder,
                    updatedAt = now
                )
            } else {
                note.copy(id = knownRowId, updatedAt = now)
            }
            repository.update(merged)
            knownRowId
        }
    }
}
