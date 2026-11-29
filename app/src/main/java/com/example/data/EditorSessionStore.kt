package com.example.data

import com.example.ui.viewmodel.Screen

/**
 * Keeps the save session of the brand-new note that is open in the editor, so that when the
 * activity is recreated (low memory, "don't keep activities") the editor reopens the row it
 * already saved instead of starting a second empty note. Cleared as soon as the editor is left.
 */
object EditorSessionStore {
    private var screen: Screen? = null
    private var session: NewNoteSession? = null

    @Synchronized
    fun sessionFor(s: Screen): NewNoteSession {
        val current = session
        if (current != null && screen == s) return current
        val fresh = NewNoteSession()
        screen = s
        session = fresh
        return fresh
    }

    @Synchronized
    fun clear() {
        screen = null
        session = null
    }
}
