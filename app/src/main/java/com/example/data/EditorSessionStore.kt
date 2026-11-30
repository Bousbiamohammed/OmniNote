package com.example.data

/**
 * Keeps the save session of the brand-new note that is open in the editor, so that when the
 * activity is recreated (low memory, "don't keep activities") the editor reopens the row it already
 * saved instead of starting a second empty note.
 *
 * Scope: the session is bound to the screen and to the last known account id (see [sessionFor]). It holds a
 * row id and nothing else, is never written to disk or the cloud, and [clear] is called whenever the current
 * screen is not an editor (MainActivity does this), so a later new note never reuses an earlier note's row.
 * Notes live in one local database whatever the sign-in state; cloud sync is a separate path that is off
 * until the user consents, so this store never uploads anything.
 */
object EditorSessionStore {
    private var key: Any? = null
    private var owner: String? = null // last KNOWN account id; a null (auth not ready, or signed out) never erases it
    private var session: NewNoteSession? = null

    /**
     * [ownerKey] is the signed-in account id, or null when unknown or signed out. The session is reused
     * for the same screen unless two DIFFERENT known accounts are involved (A then B), in which case a
     * fresh session starts. A -> null -> A and null -> A keep the session, A -> null -> B does not.
     */
    @Synchronized
    fun sessionFor(screenKey: Any, ownerKey: String? = null): NewNoteSession {
        val current = session
        val differentKnownOwner = owner != null && ownerKey != null && owner != ownerKey
        if (current != null && key == screenKey && !differentKnownOwner) {
            if (ownerKey != null) owner = ownerKey
            return current
        }
        val fresh = NewNoteSession()
        key = screenKey
        owner = ownerKey
        session = fresh
        return fresh
    }

    @Synchronized
    fun clear() {
        key = null
        owner = null
        session = null
    }
}

enum class EditorGate { Show, Loading }

/**
 * An editor for a known row (an opened note, or a new note whose session already saved a row) must not
 * show an editable editor until that row is loaded: the editor reads its initial note once, so an empty
 * one would later autosave over the row.
 */
fun editorGate(noteId: Long?, restoredRowId: Long, noteLoaded: Boolean): EditorGate =
    if ((noteId != null || restoredRowId != 0L) && !noteLoaded) EditorGate.Loading else EditorGate.Show
