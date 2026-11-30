package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CanvasDatabase
import com.example.data.CanvasDocEntity
import com.example.ui.canvas.DrawingCodec
import com.example.ui.canvas.InkStroke
import com.example.ui.canvas.InkTool
import com.example.ui.canvas.MindMapCodec
import com.example.ui.canvas.NoteInkCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CanvasModelsTest {

    @Test
    fun `drawing strokes survive encode and decode`() {
        val strokes = listOf(
            InkStroke(0, 0.009f, listOf(0.1f, 0.2f, 0.3f, 0.4f)),
            InkStroke(-1, 0.018f, listOf(0.5f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f))
        )
        val back = DrawingCodec.decode(DrawingCodec.encode(strokes))
        assertEquals(strokes, back)
        assertTrue(DrawingCodec.decode("").isEmpty())
        assertTrue(DrawingCodec.decode("not json").isEmpty())
    }

    @Test
    fun `mind map add child sibling rename and delete`() {
        var m = MindMapCodec.newMap("Plan")
        val (m1, a) = m.addChild(0); m = m1
        val (m2, b) = m.addSibling(a); m = m2
        val (m3, c) = m.addChild(a); m = m3
        m = m.rename(a, "Alpha").rename(c, "Deep")
        assertEquals(listOf(a, b), m.children(0).map { it.id })
        assertEquals("Deep", m.nodes.first { it.id == c }.text)
        // sibling of the root is a child of the root
        val (m4, r) = m.addSibling(0)
        assertEquals(0, m4.nodes.first { it.id == r }.parent)
        // deleting a branch removes its children too, and the root cannot be deleted
        val d = m.delete(a)
        assertTrue(d.nodes.none { it.id == a || it.id == c })
        assertEquals(m, m.delete(0))
        // round trip keeps ids, parents and Arabic text
        val ar = m.rename(b, "فكرة رئيسية")
        assertEquals(ar, MindMapCodec.decode(MindMapCodec.encode(ar)))
    }

    @Test
    fun `mind map layout puts a parent between its children`() {
        var m = MindMapCodec.newMap("R")
        val (m1, a) = m.addChild(0); m = m1
        val (m2, b) = m.addChild(0); m = m2
        val (m3, c) = m.addChild(b); m = m3
        val pos = MindMapCodec.layout(m)
        assertEquals(0, pos.getValue(0).depth)
        assertEquals(1, pos.getValue(a).depth)
        assertEquals(2, pos.getValue(c).depth)
        assertEquals((pos.getValue(a).row + pos.getValue(b).row) / 2f, pos.getValue(0).row, 0.001f)
        assertTrue(pos.getValue(a).row < pos.getValue(b).row)
    }

    @Test
    fun `drawing tools and alpha survive encode and old saves still decode`() {
        val strokes = listOf(
            InkStroke(-1, 0.02f, listOf(0.1f, 0.1f, 0.9f, 0.9f), InkTool.MARKER, 0.45f),
            InkStroke(0xFF1E88E5.toInt(), 0.003f, listOf(0.2f, 0.2f, 0.8f, 0.8f), InkTool.PENCIL, 0.7f)
        )
        assertEquals(strokes, DrawingCodec.decode(DrawingCodec.encode(strokes)))
        // a drawing saved by the previous version (no tool/alpha) opens as an opaque pen stroke
        val old = DrawingCodec.decode("{\"v\":1,\"strokes\":[{\"c\":0,\"w\":0.009,\"p\":[0.1,0.2,0.3,0.4]}]}")
        assertEquals(1, old.size)
        assertEquals(InkTool.PEN, old[0].tool)
        assertEquals(1f, old[0].alpha)
    }

    @Test
    fun `mind map collapse move colour and outline survive encode`() {
        var m = MindMapCodec.newMap("Plan")
        val (m1, a) = m.addChild(0); m = m1
        val (m2, b) = m.addSibling(a); m = m2
        val (m3, c) = m.addChild(a); m = m3
        // collapse hides the subtree but keeps the node itself
        val collapsed = m.toggleCollapsed(a)
        assertTrue(a in collapsed.collapsed)
        assertFalse(collapsed.isVisible(c))
        assertTrue(collapsed.isVisible(a))
        assertEquals(listOf(0, a, b), collapsed.outlineOrder().map { it.id })
        assertEquals(1, collapsed.hiddenCount(a))
        // collapse state and a node colour survive a save round trip
        val coloured = collapsed.recolor(b, 0xFFE53935.toInt())
        assertEquals(coloured, MindMapCodec.decode(MindMapCodec.encode(coloured)))
        // old saves without collapse or colour decode unchanged
        val old = MindMapCodec.decode("{\"v\":1,\"next\":2,\"nodes\":[{\"i\":0,\"p\":-1,\"t\":\"R\"},{\"i\":1,\"p\":0,\"t\":\"x\"}]}")
        assertTrue(old.collapsed.isEmpty())
        assertEquals(0, old.nodes[1].color)
        // moving a branch re-parents it; cycles and the root are refused
        val moved = m.move(b, a)
        assertEquals(a, moved.nodes.first { it.id == b }.parent)
        assertEquals(m, m.move(a, c))
        assertEquals(m, m.move(0, a))
    }

    @Test
    fun `note ink fingerprint flags changed text but never legacy layers`() {
        val ink = listOf(InkStroke(0xFFB4A7D6.toInt(), 0.006f, listOf(0.1f, 0.1f, 0.4f, 0.1f)))
        val fp = "hash|8|2|360"
        val dec = NoteInkCodec.decode(NoteInkCodec.encode(ink, fp))
        assertEquals(ink, dec.strokes)
        assertEquals(fp, dec.fingerprint)
        assertFalse(NoteInkCodec.isStale(dec.fingerprint, fp))
        assertTrue(NoteInkCodec.isStale(dec.fingerprint, "hash|8|2|700"))
        // layers saved before fingerprints existed have unknown alignment: conservatively stale
        val legacy = NoteInkCodec.decode(DrawingCodec.encode(ink))
        assertEquals(ink, legacy.strokes)
        assertNull(legacy.fingerprint)
        assertTrue(NoteInkCodec.isStale(legacy.fingerprint, fp))
        assertTrue(NoteInkCodec.decode("").strokes.isEmpty())
    }

    @Test
    fun `canvas database v1 to v2 migration keeps drawings and adds note ink`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "canvas_migration_test"
        ctx.deleteDatabase(name)
        // Build a real v1 database file by hand: the v1 table as Room created it, plus Room's
        // bookkeeping row, so Room takes the migration path on open instead of a fresh create.
        val path = ctx.getDatabasePath(name)
        path.parentFile?.mkdirs()
        val raw = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(path, null)
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `canvas_docs` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        raw.execSQL("INSERT INTO `canvas_docs` (`kind`, `title`, `content`, `updatedAt`) VALUES ('DRAWING', 'keep me', '{}', 1)")
        raw.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
        raw.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'handmade-v1')")
        raw.version = 1
        raw.close()

        val db = Room.databaseBuilder(ctx, CanvasDatabase::class.java, name)
            .addMigrations(CanvasDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        // the pre-migration drawing survived
        val docs = db.dao().allForBackup()
        assertEquals(1, docs.size)
        assertEquals("keep me", docs[0].title)
        // and the new annotation table works
        db.noteInkDao().upsert(com.example.data.NoteInkEntity(3L, "{}", 2L))
        assertEquals("{}", db.noteInkDao().get(3L)!!.content)
        db.close()
        ctx.deleteDatabase(name)
        Unit
    }

    @Test
    fun `note annotations persist per note and survive reopening the database file`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "note_ink_test_reopen"
        ctx.deleteDatabase(name)
        var db = Room.databaseBuilder(ctx, CanvasDatabase::class.java, name).allowMainThreadQueries().build()
        val json = DrawingCodec.encode(listOf(InkStroke(0xFFB4A7D6.toInt(), 0.006f, listOf(0.1f, 0.1f, 0.4f, 0.1f))))
        db.noteInkDao().upsert(com.example.data.NoteInkEntity(7L, json, 1L))
        db.noteInkDao().upsert(com.example.data.NoteInkEntity(9L, "{}", 1L))
        db.close()
        db = Room.databaseBuilder(ctx, CanvasDatabase::class.java, name).allowMainThreadQueries().build()
        assertEquals(json, db.noteInkDao().get(7L)!!.content)
        // upsert replaces the note's layer without touching other notes
        val json2 = DrawingCodec.encode(emptyList())
        db.noteInkDao().upsert(com.example.data.NoteInkEntity(7L, json2, 2L))
        assertEquals(json2, db.noteInkDao().get(7L)!!.content)
        assertEquals("{}", db.noteInkDao().get(9L)!!.content)
        db.noteInkDao().delete(7L)
        assertNull(db.noteInkDao().get(7L))
        db.close()
        ctx.deleteDatabase(name)
        Unit
    }

    @Test
    fun `canvas documents persist across closing and reopening the database file`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "canvas_test_reopen"
        ctx.deleteDatabase(name)
        var db = Room.databaseBuilder(ctx, CanvasDatabase::class.java, name).allowMainThreadQueries().build()
        val json = DrawingCodec.encode(listOf(InkStroke(0, 0.009f, listOf(0.1f, 0.1f, 0.2f, 0.2f))))
        val id = db.dao().insert(CanvasDocEntity(kind = CanvasDocEntity.KIND_DRAWING, title = "Drawing", content = json, updatedAt = 1L))
        db.close()
        db = Room.databaseBuilder(ctx, CanvasDatabase::class.java, name).allowMainThreadQueries().build()
        val loaded = db.dao().get(id)
        assertNotNull(loaded)
        assertEquals(json, loaded!!.content)
        val mm = MindMapCodec.encode(MindMapCodec.newMap("Main"))
        db.dao().update(id, "Main", mm, 2L)
        assertEquals(mm, db.dao().get(id)!!.content)
        db.dao().delete(id)
        assertNull(db.dao().get(id))
        db.close()
        ctx.deleteDatabase(name)
        Unit
    }
}
