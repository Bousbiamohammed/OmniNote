package com.example.data.sync

import com.example.data.NoteEntity
import com.example.data.importer.ImportPlanner

/** A note as stored in the cloud. [id] is the Firestore document id. */
data class RemoteNote(
    val id: String,
    val title: String,
    val content: String,
    val emoji: String,
    val colorHex: String,
    val bannerColor: String?,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val isTrashed: Boolean,
    val tags: String,
    val folder: String,
    val createdAtMs: Long?,
    val updatedAtMs: Long?
) {
    /** Old app versions used "note_<local row id>" as the document id. Those ids are not stable across devices. */
    val isLegacyId: Boolean get() = id.startsWith("note_") && id.drop(5).all { it.isDigit() } && id.length > 5
}

/** What this device last saw for one note when it last synced. Keeps conflicts detectable without comparing device and server clocks. */
data class SyncMark(val localUpdatedAt: Long, val remoteUpdatedAt: Long?)

sealed class SyncAction {
    data class Upload(val syncId: String) : SyncAction()
    /** Remote note not on this device: create it locally with this sync id. */
    data class CreateLocal(val remote: RemoteNote, val syncId: String) : SyncAction()
    /** Remote changed, local did not: take the remote version. */
    data class UpdateLocal(val syncId: String, val remote: RemoteNote) : SyncAction()
    /** Both sides changed differently: keep the local note and save the cloud version as a separate local note. Nothing is lost. */
    data class KeepBoth(val syncId: String, val remote: RemoteNote, val newCopySyncId: String) : SyncAction()
    /** Another device recorded a permanent delete (tombstone) and this note is unchanged here: move to Trash (recoverable), never delete. */
    data class TrashLocal(val syncId: String) : SyncAction()
    /** A permanent delete made on this device while offline: remove the cloud copy. */
    data class DeleteRemote(val docId: String) : SyncAction()
    /** Nothing to change, but remember the state as in sync. */
    data class MarkSynced(val syncId: String, val remoteUpdatedAt: Long?) : SyncAction()
}

/**
 * Pure two-way merge decision. No I/O, so it is fully unit tested.
 * Principles: a note missing from the cloud is NOT treated as deleted (it may be permissions, network or an old
 * cloud layout); only an explicit tombstone moves a note to Trash, never delete a local note, never overwrite a
 * changed note on either side (keep both), never bring back a note permanently deleted on this device,
 * and match notes by sync id only (never by title).
 */
object SyncPlanner {
    fun plan(
        local: List<NoteEntity>,
        remote: List<RemoteNote>,
        marks: Map<String, SyncMark>,
        pendingRemoteDeletes: Set<String>,
        tombstones: Set<String> = emptySet(),
        newId: () -> String = { java.util.UUID.randomUUID().toString() },
        pristineDemo: Set<String> = emptySet()
    ): List<SyncAction> {
        val actions = ArrayList<SyncAction>()
        val localBySync = local.associateBy { it.syncId }
        val remoteById = remote.associateBy { it.id }
        val localKeys = local.associate { ImportPlanner.contentKey(it.title, it.content) to it.syncId }

        for (docId in pendingRemoteDeletes) {
            if (remoteById.containsKey(docId)) actions.add(SyncAction.DeleteRemote(docId))
        }

        for (r in remote) {
            if (r.id in pendingRemoteDeletes) continue
            if (r.id in tombstones && localBySync[r.id] == null) continue // deleted elsewhere: do not bring it back
            if (r.isLegacyId) {
                // Old-style cloud copy: adopt it only if no local note has the same text. The old doc is left alone.
                val same = localKeys[ImportPlanner.contentKey(r.title, r.content)]
                if (same == null && r.title.isNotBlank()) actions.add(SyncAction.CreateLocal(r, newId()))
                continue
            }
            val l = localBySync[r.id]
            if (l == null) {
                actions.add(SyncAction.CreateLocal(r, r.id))
                continue
            }
            val mark = marks[l.syncId]
            if (mark == null && l.syncId in pristineDemo) {
                // First-install sample, never synced and never edited here: the cloud copy (edited, trashed or equal) is authoritative.
                if (sameContent(l, r)) actions.add(SyncAction.MarkSynced(l.syncId, r.updatedAtMs)) else actions.add(SyncAction.UpdateLocal(l.syncId, r))
                continue
            }
            val remoteChanged = mark == null || r.updatedAtMs != mark.remoteUpdatedAt
            val localChanged = mark == null || l.updatedAt != mark.localUpdatedAt
            when {
                sameContent(l, r) -> if (mark == null || remoteChanged || localChanged) actions.add(SyncAction.MarkSynced(l.syncId, r.updatedAtMs))
                localChanged && remoteChanged -> {
                    actions.add(SyncAction.KeepBoth(l.syncId, r, newId()))
                    actions.add(SyncAction.Upload(l.syncId))
                }
                localChanged -> actions.add(SyncAction.Upload(l.syncId))
                remoteChanged -> actions.add(SyncAction.UpdateLocal(l.syncId, r))
            }
        }

        for (l in local) {
            if (remoteById.containsKey(l.syncId)) continue
            val mark = marks[l.syncId]
            val unchangedSinceSync = mark != null && l.updatedAt == mark.localUpdatedAt
            when {
                // Pristine sample deleted for good on another device: do not upload it back, move it to Trash.
                mark == null && l.syncId in pristineDemo && l.syncId in tombstones -> { if (!l.isTrashed) actions.add(SyncAction.TrashLocal(l.syncId)) }
                l.syncId in tombstones && unchangedSinceSync -> { if (!l.isTrashed) actions.add(SyncAction.TrashLocal(l.syncId)) }
                // Missing from the cloud with no tombstone: keep it here and put a copy back in the cloud.
                else -> actions.add(SyncAction.Upload(l.syncId))
            }
        }
        return actions
    }

    /** Without the user's consent for an account the sync may only download notes that are not on this device. */
    fun restrictToDownloads(actions: List<SyncAction>): List<SyncAction> = actions.filterIsInstance<SyncAction.CreateLocal>()

    fun sameContent(l: NoteEntity, r: RemoteNote): Boolean =
        l.title == r.title && l.content == r.content && l.emoji == r.emoji && l.colorHex == r.colorHex &&
            l.bannerColor == r.bannerColor && l.isPinned == r.isPinned && l.isArchived == r.isArchived &&
            l.isTrashed == r.isTrashed && l.tags == r.tags && l.folder == r.folder
}
