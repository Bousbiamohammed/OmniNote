package com.example.data.sync

import android.content.Context
import com.example.data.NoteDao
import com.example.data.NoteEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Runs one sync: reads both sides, asks [SyncPlanner] what to do, applies it, and records what it saw.
 * Sync state is kept per signed-in account, so switching accounts never mixes marks or pending deletes.
 * Notes on this device are never deleted by a sync (a note missing from the cloud goes to Trash).
 */
class SyncEngine(
    context: Context,
    private val dao: NoteDao,
    private val cloud: FirestoreSyncRepository,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val prefs = context.applicationContext.getSharedPreferences("omninote_sync", Context.MODE_PRIVATE)

    data class Report(
        val uploaded: Int, val downloaded: Int, val updatedHere: Int, val keptBoth: Int, val movedToTrash: Int,
        val errors: List<String>,
        /** False when the user has not allowed uploading to this account: the sync only downloaded. */
        val uploadAllowed: Boolean,
        /** False when the cloud rules for delete records are not deployed: permanent deletes stay on this device. */
        val crossDeviceDeletes: Boolean
    )

    /** null = not asked yet, true = user allowed uploading this device's notes to this account, false = user declined. */
    fun uploadConsent(uid: String): Boolean? = when (prefs.getString(key(uid, "upload"), null)) { "yes" -> true; "no" -> false; else -> null }

    fun setUploadConsent(uid: String, allowed: Boolean) {
        prefs.edit().putString(key(uid, "upload"), if (allowed) "yes" else "no").apply()
    }

    private fun key(uid: String, what: String) = "$what.$uid"

    private fun loadMarks(uid: String): MutableMap<String, SyncMark> {
        val out = HashMap<String, SyncMark>()
        val raw = prefs.getString(key(uid, "marks"), null) ?: return out
        try {
            val o = JSONObject(raw)
            for (k in o.keys()) {
                val m = o.getJSONObject(k)
                out[k] = SyncMark(m.getLong("l"), if (m.has("r")) m.getLong("r") else null)
            }
        } catch (e: Exception) { out.clear() }  // unreadable state only means "treat as first sync": nothing is lost
        return out
    }

    private fun saveMarks(uid: String, marks: Map<String, SyncMark>) {
        val o = JSONObject()
        for ((k, v) in marks) o.put(k, JSONObject().put("l", v.localUpdatedAt).also { j -> v.remoteUpdatedAt?.let { j.put("r", it) } })
        prefs.edit().putString(key(uid, "marks"), o.toString()).apply()
    }

    private fun loadPending(uid: String): MutableSet<String> {
        val raw = prefs.getString(key(uid, "pendingDeletes"), null) ?: return HashSet()
        return try { val a = JSONArray(raw); (0 until a.length()).map { a.getString(it) }.toMutableSet() } catch (e: Exception) { HashSet() }
    }

    private fun savePending(uid: String, set: Set<String>) {
        prefs.edit().putString(key(uid, "pendingDeletes"), JSONArray(set.toList()).toString()).apply()
    }

    /**
     * Call after a note was permanently deleted on this device. Removes the cloud copy now, or remembers
     * to do it at the next sync if offline, so the note is not brought back.
     */
    suspend fun onPermanentlyDeleted(syncId: String) {
        if (!cloud.isUserSignedIn()) return
        val uid = cloud.requireUserId()
        if (uploadConsent(uid) != true) return  // this device never uploaded to this account, so there is nothing of ours to remove
        val tomb = cloud.writeTombstone(syncId)
        prefs.edit().putBoolean(key(uid, "tombstones"), tomb.isSuccess).apply()
        if (cloud.deleteNote(syncId).isFailure) {
            val p = loadPending(uid); p.add(syncId); savePending(uid, p)
        }
    }

    /**
     * Full two-way sync, only when the user turned sync on for this account. When it is off or not answered
     * yet, nothing is read from or sent to the cloud. [downloadOnly] is the separate explicit "download this
     * account's notes" action: it only adds notes that are not on this phone and uploads nothing.
     */
    suspend fun sync(downloadOnly: Boolean = false): Result<Report> {
        if (!cloud.isUserSignedIn()) return Result.failure(IllegalStateException("Not signed in"))
        val uid = cloud.requireUserId()
        if (!downloadOnly && uploadConsent(uid) != true) {
            return Result.success(Report(0, 0, 0, 0, 0, emptyList(), uploadAllowed = false, crossDeviceDeletes = true))
        }
        val remoteResult = cloud.getCloudNotes()
        if (remoteResult.isFailure) return Result.failure(remoteResult.exceptionOrNull() ?: IllegalStateException("Could not read the cloud"))
        val remote = remoteResult.getOrThrow().map { it.toRemote() }
        val local = dao.getEverything()
        val marks = loadMarks(uid)
        val pending = loadPending(uid)
        val consent = !downloadOnly
        val tombResult = cloud.getTombstones()
        val tombstonesWork = tombResult.isSuccess
        val tombstones = tombResult.getOrNull() ?: emptySet()
        val planned = SyncPlanner.plan(local, remote, marks, pending, tombstones, pristineDemo = com.example.data.DemoSeed.pristineIds(local))
        // Without the user's go-ahead for this account the sync only downloads new notes: nothing is uploaded or changed here.
        val actions = if (consent) planned else SyncPlanner.restrictToDownloads(planned)

        var up = 0; var down = 0; var upd = 0; var both = 0; var trash = 0
        val errors = ArrayList<String>()
        val now = clock()
        for (a in actions) {
            try {
                when (a) {
                    is SyncAction.DeleteRemote -> { if (cloud.deleteNote(a.docId).isSuccess) pending.remove(a.docId) else errors.add("Could not remove a deleted note from the cloud") }
                    is SyncAction.Upload -> { val n = dao.getBySyncId(a.syncId); if (n != null) { val r = cloud.uploadNote(n); if (r.isSuccess) up++ else errors.add(r.exceptionOrNull()?.localizedMessage ?: "Upload failed") } }
                    is SyncAction.CreateLocal -> { dao.upsertNoteWithExtractedLinks(a.remote.toEntity(a.syncId, now)); down++ }
                    is SyncAction.UpdateLocal -> {
                        val cur = dao.getBySyncId(a.syncId)
                        if (cur != null) {
                            val r = a.remote
                            val trashedNow = r.isTrashed
                            dao.upsertNoteWithExtractedLinks(cur.copy(
                                title = r.title, content = r.content, emoji = r.emoji, colorHex = r.colorHex, bannerColor = r.bannerColor,
                                isPinned = r.isPinned, isArchived = r.isArchived, isTrashed = trashedNow, tags = r.tags, folder = r.folder,
                                trashedAt = if (trashedNow) (cur.trashedAt ?: now) else null,
                                updatedAt = now
                            ))
                            upd++
                        }
                    }
                    is SyncAction.KeepBoth -> {
                        val copy = a.remote.toEntity(a.newCopySyncId, now)
                        dao.upsertNoteWithExtractedLinks(copy.copy(title = (copy.title + " (sync conflict)").take(200)))
                        both++
                    }
                    is SyncAction.TrashLocal -> {
                        val cur = dao.getBySyncId(a.syncId)
                        if (cur != null && !cur.isTrashed) { dao.upsertNoteWithExtractedLinks(cur.copy(isTrashed = true, isArchived = false, trashedAt = now, updatedAt = now)); trash++ }
                    }
                    is SyncAction.MarkSynced -> {}
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                errors.add(e.localizedMessage ?: "Sync step failed")
            }
        }

        // Record what both sides look like now. Only notes that really match get a mark, so a failed upload is retried.
        val after = if (consent) cloud.getCloudNotes().getOrNull()?.map { it.toRemote() } else null
        if (after != null) {
            val remoteById = after.associateBy { it.id }
            val newMarks = HashMap<String, SyncMark>()
            for (l in dao.getEverything()) {
                val r = remoteById[l.syncId]
                if (r == null) {
                    // Gone from the cloud. A note now in Trash because of that is remembered so it is not uploaded again.
                    val old = marks[l.syncId]
                    if (old != null) newMarks[l.syncId] = if (l.isTrashed) SyncMark(l.updatedAt, null) else old
                    continue
                }
                if (SyncPlanner.sameContent(l, r)) newMarks[l.syncId] = SyncMark(l.updatedAt, r.updatedAtMs)
                else marks[l.syncId]?.let { newMarks[l.syncId] = it }
            }
            // A note that vanished from the cloud keeps its old mark so TrashLocal logic still applies next time; drop marks for notes gone locally.
            saveMarks(uid, newMarks)
            pending.removeAll { !remoteById.containsKey(it) }
        }
        if (consent) savePending(uid, pending)
        return Result.success(Report(up, down, upd, both, trash, errors, consent, tombstonesWork))
    }

    private fun FirestoreNote.toRemote() = RemoteNote(
        id = id, title = title, content = content, emoji = emoji, colorHex = colorHex, bannerColor = bannerColor,
        isPinned = isPinned, isArchived = isArchived, isTrashed = isTrashed, tags = tags, folder = folder,
        createdAtMs = createdAt?.toDate()?.time, updatedAtMs = updatedAt?.toDate()?.time
    )

    private fun RemoteNote.toEntity(syncId: String, now: Long) = NoteEntity(
        title = title.ifBlank { "Untitled" }, content = content, emoji = emoji, colorHex = colorHex, bannerColor = bannerColor,
        isPinned = isPinned, isArchived = isArchived && !isTrashed, isTrashed = isTrashed, tags = tags, folder = folder,
        createdAt = createdAtMs ?: now, updatedAt = now, trashedAt = if (isTrashed) now else null, syncId = syncId
    )
}
