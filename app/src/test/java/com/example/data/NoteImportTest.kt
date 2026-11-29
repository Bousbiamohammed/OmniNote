package com.example.data

import com.example.data.importer.ImportPlanner
import com.example.data.importer.ImportedNote
import com.example.data.importer.NoteImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoteImportTest {
    @Test fun keepNote() {
        val json = """{"title":"Shop","textContent":"milk","listContent":[{"text":"eggs","isChecked":true},{"text":"tea","isChecked":false}],
            "labels":[{"name":"home life"}],"isTrashed":false,"isPinned":true,"createdTimestampUsec":1600000000000000,"userEditedTimestampUsec":1600000100000000}"""
        val r = NoteImport.parse("Shop.json", json)
        assertNull(r.error)
        val n = r.notes.single()
        assertEquals("Shop", n.title)
        assertEquals("milk\n- [x] eggs\n- [ ] tea", n.content)
        assertEquals(listOf("home-life"), n.tags)
        assertEquals(1600000000000L, n.createdAt)
        assertTrue(n.isPinned)
    }

    @Test fun enex() {
        val enex = """<?xml version="1.0"?><en-export><note><title>Plan &amp; goals</title>
            <content><![CDATA[<?xml version="1.0"?><en-note><div>Line one</div><div><en-todo checked="true"/>done</div><div><en-todo/>todo</div></en-note>]]></content>
            <created>20200102T030405Z</created><tag>work</tag></note><note><title>Two</title><content><![CDATA[<en-note>x</en-note>]]></content></note></en-export>"""
        val r = NoteImport.parse("a.enex", enex)
        assertEquals(2, r.notes.size)
        assertEquals("Plan & goals", r.notes[0].title)
        assertEquals("Line one\n- [x] done\n- [ ] todo", r.notes[0].content)
        assertEquals(listOf("work"), r.notes[0].tags)
        assertNotNull(r.notes[0].createdAt)
    }

    @Test fun markdownKeepsEverything() {
        val md = "---\ntitle: Hello\ntags:\n  - a\n  - b\n---\nBody [[Link]]"
        val n = NoteImport.parse("x.md", md).notes.single()
        assertEquals("Hello", n.title)
        assertEquals(md, n.content)
        assertEquals(listOf("a", "b"), n.tags)
        assertEquals("fallback", NoteImport.parse("fallback.txt", "no heading").notes.single().title)
    }

    @Test fun badAndUnsupportedFilesReportErrors() {
        assertNotNull(NoteImport.parse("a.docx", "x").error)
        assertNotNull(NoteImport.parse("a.json", "{not json").error)
        assertNotNull(NoteImport.parse("a.json", """{"vaultName":"x","notes":5}""").error)
        assertNotNull(NoteImport.parse("a.enex", "<en-export></en-export>").error)
    }

    @Test fun planSkipsDuplicatesAndNeverReplaces() {
        val existing = listOf(NoteEntity(id = 1, title = "A", content = "same"), NoteEntity(id = 2, title = "B", content = "old", isTrashed = true))
        val incoming = listOf(
            ImportedNote("a", "same"),            // duplicate of existing (title case ignored)
            ImportedNote("B", "new text"),        // same title, other text
            ImportedNote("B", "new text"),        // duplicate within batch
            ImportedNote("C", "c", isTrashed = true)
        )
        val plan = ImportPlanner.plan(incoming, existing, 1000L)
        assertEquals(2, plan.duplicates)
        assertEquals(listOf("B (imported)", "C"), plan.toAdd.map { it.title })
        assertTrue(plan.toAdd.all { it.id == 0L && it.syncId.isNotEmpty() })
        assertEquals(1000L, plan.toAdd[1].trashedAt)
        assertEquals(2, plan.toAdd.map { it.syncId }.toSet().size)
        // running the same plan again against the result adds nothing
        val again = ImportPlanner.plan(incoming, existing + plan.toAdd, 2000L)
        assertTrue(again.toAdd.isEmpty())
    }
}
