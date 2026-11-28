package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CanvasDatabase
import com.example.data.CanvasDocEntity
import com.example.ui.canvas.DrawingCodec
import com.example.ui.canvas.InkStroke
import com.example.ui.canvas.MindMapCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
