package com.example.data.sync

import com.example.data.NoteEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSyncConvergenceTest {
    private fun local(id: String, content: String = "seed") = NoteEntity(title = "Sample", content = content, syncId = id, updatedAt = 5L)
    private fun remote(id: String, content: String, trashed: Boolean = false) = NoteEntity(title = "Sample", content = content).let { d ->
        RemoteNote(id, "Sample", content, d.emoji, d.colorHex, d.bannerColor, d.isPinned, d.isArchived, trashed, d.tags, d.folder, 1L, 9L)
    }

    @Test fun pristineSampleTakesEditedCloudCopyInsteadOfOverwritingIt() {
        val a = SyncPlanner.plan(listOf(local("d1")), listOf(remote("d1", "edited in cloud")), emptyMap(), emptySet(), pristineDemo = setOf("d1"))
        assertTrue(a.single() is SyncAction.UpdateLocal)
        assertTrue(a.none { it is SyncAction.Upload || it is SyncAction.KeepBoth })
    }

    @Test fun pristineSampleDeletedElsewhereIsNotUploadedBack() {
        val a = SyncPlanner.plan(listOf(local("d1")), emptyList(), emptyMap(), emptySet(), tombstones = setOf("d1"), pristineDemo = setOf("d1"))
        assertEquals(listOf<SyncAction>(SyncAction.TrashLocal("d1")), a)
    }

    @Test fun editedLocalSampleStillKeepsBothAndNothingIsLost() {
        val a = SyncPlanner.plan(listOf(local("d1", "my edit")), listOf(remote("d1", "cloud edit")), emptyMap(), emptySet())
        assertTrue(a.any { it is SyncAction.KeepBoth })
    }

    @Test fun identicalSampleJustMarksSynced() {
        val a = SyncPlanner.plan(listOf(local("d1")), listOf(remote("d1", "seed")), emptyMap(), emptySet(), pristineDemo = setOf("d1"))
        assertTrue(a.single() is SyncAction.MarkSynced)
    }
}
