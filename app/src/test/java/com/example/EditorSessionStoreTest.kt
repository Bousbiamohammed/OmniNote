package com.example

import com.example.data.EditorGate
import com.example.data.EditorSessionStore
import com.example.data.editorGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class EditorSessionStoreTest {
    @Test
    fun sameScreenKeepsSessionAndRowId() {
        EditorSessionStore.clear()
        val a = EditorSessionStore.sessionFor("editor-new")
        a.rowId = 42L
        val b = EditorSessionStore.sessionFor("editor-new")
        assertSame(a, b)
        assertEquals(42L, b.rowId)
    }

    @Test
    fun otherScreenOrClearStartsFresh() {
        EditorSessionStore.clear()
        val a = EditorSessionStore.sessionFor("editor-new")
        a.rowId = 7L
        assertNotSame(a, EditorSessionStore.sessionFor("editor-other"))
        EditorSessionStore.sessionFor("editor-new").rowId = 9L
        EditorSessionStore.clear() // leaving the editor (Home) clears it
        assertEquals(0L, EditorSessionStore.sessionFor("editor-new").rowId)
    }

    @Test
    fun accountOwnerRules() {
        EditorSessionStore.clear()
        val a = EditorSessionStore.sessionFor("editor-new", "A")
        a.rowId = 5L
        assertSame(a, EditorSessionStore.sessionFor("editor-new", null)) // A -> null (auth not ready or expired)
        assertSame(a, EditorSessionStore.sessionFor("editor-new", "A")) // null -> A: no duplicate
        assertNotSame(a, EditorSessionStore.sessionFor("editor-new", "B")) // A -> B: separate
        EditorSessionStore.clear()
        val x = EditorSessionStore.sessionFor("editor-new", "A"); x.rowId = 6L
        EditorSessionStore.sessionFor("editor-new", null) // A -> null
        assertNotSame(x, EditorSessionStore.sessionFor("editor-new", "B")) // A -> null -> B must not adopt A's row
        EditorSessionStore.clear()
        val n = EditorSessionStore.sessionFor("editor-new", null); n.rowId = 3L
        assertSame(n, EditorSessionStore.sessionFor("editor-new", "A")) // null -> A while restoring
    }

    /** Deterministic delayed-load sequence: DB list empty, then the row arrives. */
    @Test
    fun gateNeverShowsEditorForKnownRowUntilLoaded() {
        assertEquals(EditorGate.Show, editorGate(noteId = null, restoredRowId = 0L, noteLoaded = false))
        assertEquals(EditorGate.Loading, editorGate(null, 42L, false))
        assertEquals(EditorGate.Loading, editorGate(null, 42L, false))
        assertEquals(EditorGate.Show, editorGate(null, 42L, true))
        assertEquals(EditorGate.Loading, editorGate(5L, 0L, false))
        assertEquals(EditorGate.Show, editorGate(5L, 0L, true))
    }
}
