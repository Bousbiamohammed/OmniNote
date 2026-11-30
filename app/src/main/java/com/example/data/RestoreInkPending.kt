package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Provenance for annotation layers that a backup restore still has to attach. A row is written in the
 * SAME notes-database transaction that inserts the note, with the real generated id, so a row exists
 * only for a note this restore actually added. Rows are removed only after the ink was committed,
 * or after the row was resolved and counted (see NoteLifecycle.applyPendingInk).
 * [fp] is the SHA-256 of the note's stored content (text plus its style header) as it was inserted.
 */
@Entity(tableName = "restore_ink_pending")
data class RestoreInkPendingEntity(
    @PrimaryKey val noteId: Long,
    val syncId: String,
    val fp: String,
    val inkContent: String,
    val inkUpdatedAt: Long,
    val createdAt: Long
)

@Dao
interface RestoreInkPendingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<RestoreInkPendingEntity>)

    @Query("SELECT * FROM restore_ink_pending ORDER BY noteId")
    suspend fun all(): List<RestoreInkPendingEntity>

    @Query("DELETE FROM restore_ink_pending WHERE noteId = :noteId")
    suspend fun delete(noteId: Long)

    @Query("SELECT COUNT(*) FROM restore_ink_pending")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSummary(row: RestoreInkSummaryEntity)

    @Query("SELECT * FROM restore_ink_summary WHERE id = 1")
    suspend fun summary(): RestoreInkSummaryEntity?

    /** Called when a user-visible notice has shown the summary: earlier counts stop accumulating. */
    @Query("DELETE FROM restore_ink_summary")
    suspend fun acknowledgeSummary()
}

/**
 * Durable record of the last recovery pass that had work (survives app restarts), so a restore or status notice
 * can say truthfully how many annotation layers were attached, are still waiting, or were NOT attached and why.
 * Counts add up over passes (an earlier unseen outcome is never replaced) until acknowledgeSummary() is called.
 * stillPending is always the live journal size, so rows kept for retry after an error stay visible.
 */
@Entity(tableName = "restore_ink_summary")
data class RestoreInkSummaryEntity(
    @PrimaryKey val id: Int = 1,
    val applied: Int,
    val alreadyApplied: Int,
    val conflictingInkKept: Int,
    val noteGone: Int,
    val noteEdited: Int,
    val syncIdMismatch: Int,
    val stillPending: Int,
    val updatedAt: Long
) {
    fun plusEarlierUnseen(old: RestoreInkSummaryEntity?): RestoreInkSummaryEntity =
        if (old == null) this else copy(
            applied = applied + old.applied, alreadyApplied = alreadyApplied + old.alreadyApplied,
            conflictingInkKept = conflictingInkKept + old.conflictingInkKept, noteGone = noteGone + old.noteGone,
            noteEdited = noteEdited + old.noteEdited, syncIdMismatch = syncIdMismatch + old.syncIdMismatch
        )

    companion object {
        fun from(r: NoteLifecycle.PendingInkReport, stillPending: Int) = RestoreInkSummaryEntity(
            applied = r.applied, alreadyApplied = r.alreadyApplied, conflictingInkKept = r.conflictingInkKept,
            noteGone = r.noteGone, noteEdited = r.noteEdited, syncIdMismatch = r.syncIdMismatch,
            stillPending = stillPending, updatedAt = System.currentTimeMillis()
        )
    }
}
