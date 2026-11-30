package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Remembers which database row a brand-new note was saved to while its editor is open.
 * Without it every edit of a new note (id 0) inserted another row.
 */
class NewNoteSession {
    @Volatile
    internal var rowId: Long = 0L

    private val lock = Any()
    private var pending = 0
    private val _status = MutableStateFlow(SaveStatus.Idle)

    /** Follows real persistence of this editor's saves only; other notes cannot change it. */
    val status: StateFlow<SaveStatus> = _status

    /** Call when a save is queued. */
    fun markQueued() = synchronized(lock) {
        pending++
        _status.value = SaveStatus.Saving
    }

    /** Call when a queued save finished. Stays Saving while newer saves are still queued. */
    fun markFinished(success: Boolean) = synchronized(lock) {
        if (pending > 0) pending--
        _status.value = when {
            pending > 0 -> SaveStatus.Saving
            success -> SaveStatus.Saved
            else -> SaveStatus.Failed
        }
    }
}

enum class SaveStatus { Idle, Saving, Saved, Failed }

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
                    trashedAt = existing.trashedAt,
                    syncId = existing.syncId,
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

    /**
     * Saves and updates the session status from the real result. Returns the row id, or null if the
     * local save failed. Cancellation is rethrown and leaves the status as Saving.
     */
    suspend fun saveAndTrack(note: NoteEntity, session: NewNoteSession?): Long? =
        try {
            val id = save(note, session)
            session?.markFinished(true)
            id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("NoteSaveCoordinator", "Saving a note failed", e)
            session?.markFinished(false)
            null
        }
}
