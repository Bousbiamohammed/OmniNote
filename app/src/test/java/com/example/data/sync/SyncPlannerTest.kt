package com.example.data.sync

import com.example.data.NoteEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPlannerTest {
    private var n = 0
    private fun id() = "gen-${n++}"
    private fun local(sync: String, title: String = "T", content: String = "c", updated: Long = 100, trashed: Boolean = false) =
        NoteEntity(id = 1, title = title, content = content, updatedAt = updated, syncId = sync, isTrashed = trashed)
    private fun remote(id: String, title: String = "T", content: String = "c", updated: Long? = 500, trashed: Boolean = false) =
        RemoteNote(id, title, content, "📝", "#202124", null, false, false, trashed, "", "Vault", 1, updated)
    private fun plan(l: List<NoteEntity>, r: List<RemoteNote>, m: Map<String, SyncMark> = emptyMap(), del: Set<String> = emptySet()) =
        SyncPlanner.plan(l, r, m, del, newId = ::id)

    @Test fun twoDevicesSameTitleDistinctIdsKeepBoth() {
        val a = plan(listOf(local("A", "Ideas", "mine")), listOf(remote("B", "Ideas", "theirs")))
        assertTrue(a.contains(SyncAction.Upload("A")))
        assertTrue(a.any { it is SyncAction.CreateLocal && it.syncId == "B" })
        assertEquals(2, a.size)
    }

    @Test fun firstPairingWithDifferentTextKeepsBoth() {
        val a = plan(listOf(local("A", content = "mine")), listOf(remote("A", content = "theirs")))
        assertTrue(a.any { it is SyncAction.KeepBoth })
        assertTrue(a.contains(SyncAction.Upload("A")))
    }

    @Test fun localOnlyEditUploads_remoteOnlyEditUpdatesLocal() {
        val mark = mapOf("A" to SyncMark(100, 500))
        assertEquals(listOf<SyncAction>(SyncAction.Upload("A")), plan(listOf(local("A", content = "new", updated = 200)), listOf(remote("A", content = "c")), mark))
        val r = plan(listOf(local("A")), listOf(remote("A", content = "new", updated = 900)), mark)
        assertTrue(r.single() is SyncAction.UpdateLocal)
    }

    @Test fun bothChangedKeepsBoth() {
        val mark = mapOf("A" to SyncMark(100, 500))
        val a = plan(listOf(local("A", content = "L", updated = 200)), listOf(remote("A", content = "R", updated = 900)), mark)
        assertTrue(a.any { it is SyncAction.KeepBoth })
    }

    @Test fun trashRestoreAreContentChangesNotDeletes() {
        val mark = mapOf("A" to SyncMark(100, 500))
        val a = plan(listOf(local("A")), listOf(remote("A", trashed = true, updated = 900)), mark)
        val u = a.single() as SyncAction.UpdateLocal
        assertTrue(u.remote.isTrashed)
    }

    @Test fun missingCloudDocAloneNeverTrashesOrDeletesLocal() {
        val mark = mapOf("A" to SyncMark(100, 500))
        assertEquals(listOf<SyncAction>(SyncAction.Upload("A")), plan(listOf(local("A")), emptyList(), mark))
        assertEquals(listOf<SyncAction>(SyncAction.Upload("A")), plan(listOf(local("A", updated = 300)), emptyList(), mark))
        assertEquals(listOf<SyncAction>(SyncAction.Upload("A")), plan(listOf(local("A")), emptyList()))
    }

    @Test fun tombstoneTrashesOnlyUnchangedLocalNotes() {
        val mark = mapOf("A" to SyncMark(100, 500))
        val t = setOf("A")
        assertEquals(listOf<SyncAction>(SyncAction.TrashLocal("A")), SyncPlanner.plan(listOf(local("A")), emptyList(), mark, emptySet(), t, ::id))
        // edited after the last sync: kept and uploaded again
        assertEquals(listOf<SyncAction>(SyncAction.Upload("A")), SyncPlanner.plan(listOf(local("A", updated = 300)), emptyList(), mark, emptySet(), t, ::id))
        // never synced here: never trashed by a tombstone
        assertEquals(listOf<SyncAction>(SyncAction.Upload("A")), SyncPlanner.plan(listOf(local("A")), emptyList(), emptyMap(), emptySet(), t, ::id))
        // stale cloud doc of a tombstoned note is not recreated locally
        assertTrue(SyncPlanner.plan(emptyList(), listOf(remote("A")), emptyMap(), emptySet(), t, ::id).isEmpty())
    }

    @Test fun noResurrectionAfterOfflinePermanentDelete() {
        val a = plan(emptyList(), listOf(remote("A")), pendingRemoteDeletes())
        assertEquals(listOf<SyncAction>(SyncAction.DeleteRemote("A")), a)
    }
    private fun pendingRemoteDeletes() = emptyMap<String, SyncMark>() to setOf("A")
    private fun plan(l: List<NoteEntity>, r: List<RemoteNote>, p: Pair<Map<String, SyncMark>, Set<String>>) = plan(l, r, p.first, p.second)

    @Test fun legacyIdsAreAdoptedOnceAndNeverMatchedByTitleAlone() {
        val legacy = remote("note_12", "Old", "text")
        assertTrue(plan(emptyList(), listOf(legacy)).single() is SyncAction.CreateLocal)
        assertTrue(plan(listOf(local("A", "Old", "text")), listOf(legacy)).none { it is SyncAction.CreateLocal })
        // same title, different text: kept as a separate note, not merged by title
        assertTrue(plan(listOf(local("A", "Old", "other")), listOf(legacy)).any { it is SyncAction.CreateLocal })
    }

    @Test fun identicalNotesJustGetMarked() {
        val a = plan(listOf(local("A")), listOf(remote("A")))
        assertTrue(a.single() is SyncAction.MarkSynced)
        assertTrue(plan(listOf(local("A")), listOf(remote("A")), mapOf("A" to SyncMark(100, 500))).isEmpty())
    }

    @Test fun withoutConsentOnlyNewNotesAreDownloaded() {
        val planned = plan(listOf(local("A", content = "mine"), local("C")), listOf(remote("A", content = "theirs"), remote("B")))
        val limited = SyncPlanner.restrictToDownloads(planned)
        assertTrue(limited.isNotEmpty() && limited.all { it is SyncAction.CreateLocal })
        assertEquals("B", (limited.single() as SyncAction.CreateLocal).syncId)
    }
}
