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

    /**
     * Restore-time validity fingerprint. It uses the same inputs as the editor's noteInkFingerprint
     * (note body text without the style header, font index, size index) so "unchanged for ink" means the
     * same thing in both places. Layout width and system font scale are device state: the editor compares
     * those when the note is opened and marks the ink stale there. Colour, background and typewriter flags
     * do not move text, so they are deliberately not part of it.
     */
    fun contentFingerprint(content: String): String {
        val (style, body) = com.example.ui.components.NoteStyle.split(content)
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(body.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return hash + "|" + style.font + "|" + style.size
    }

    /** What one pass over the pending-restore journal did. Nothing is dropped without being counted here. */
    data class PendingInkReport(
        val applied: Int = 0,
        /** The note already had exactly this ink (a crash after the ink commit): journal row cleared, nothing written. */
        val alreadyApplied: Int = 0,
        /** The note has different ink: existing ink wins, the backup's layer is not attached. */
        val conflictingInkKept: Int = 0,
        val noteGone: Int = 0,
        /** The note's content changed after the restore inserted it, so the backup's ink could be stale. */
        val noteEdited: Int = 0,
        val syncIdMismatch: Int = 0,
        /** A row could not be processed (error). It stays in the journal and is retried. */
        val failedKept: Int = 0
    ) {
        val notAttached get() = conflictingInkKept + noteGone + noteEdited + syncIdMismatch
        val isEmpty get() = this == PendingInkReport()
    }

    /** Last report from a startup or restore pass that had work to do, for the UI and diagnostics. */
    @Volatile var lastPendingReport: PendingInkReport? = null

    /**
     * Attaches annotation layers for notes that an interrupted or just-finished restore inserted.
     * Call only while holding [lock]. Idempotent. Never overwrites ink, never touches notes, and a
     * row is cleared only after its ink is committed or its outcome is counted in the report.
     */
    suspend fun applyPendingInk(db: AppDatabase, canvas: CanvasDatabase): PendingInkReport {
        val pdao = db.restoreInkPendingDao()
        val rows = pdao.all()
        if (rows.isEmpty()) return PendingInkReport()
        val notes = db.noteDao().getEverything().associateBy { it.id }
        val idao = canvas.noteInkDao()
        var r = PendingInkReport()
        for (row in rows) {
            try {
                val note = notes[row.noteId]
                if (note == null) { r = r.copy(noteGone = r.noteGone + 1); pdao.delete(row.noteId); continue }
                if (note.syncId != row.syncId) { r = r.copy(syncIdMismatch = r.syncIdMismatch + 1); pdao.delete(row.noteId); continue }
                val existing = idao.get(row.noteId)
                if (existing != null) {
                    r = if (existing.content == row.inkContent) r.copy(alreadyApplied = r.alreadyApplied + 1)
                    else r.copy(conflictingInkKept = r.conflictingInkKept + 1)
                    pdao.delete(row.noteId); continue
                }
                if (contentFingerprint(note.content) != row.fp) { r = r.copy(noteEdited = r.noteEdited + 1); pdao.delete(row.noteId); continue }
                idao.upsert(NoteInkEntity(row.noteId, row.inkContent, row.inkUpdatedAt))
                pdao.delete(row.noteId)
                r = r.copy(applied = r.applied + 1)
            } catch (e: Exception) {
                r = r.copy(failedKept = r.failedKept + 1)
            }
        }
        lastPendingReport = r
        try {
            val d = db.restoreInkPendingDao()
            d.saveSummary(RestoreInkSummaryEntity.from(r, d.count()).plusEarlierUnseen(d.summary()))
        } catch (_: Exception) { }
        return r
    }
}
