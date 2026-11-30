package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Migrates a database created from the EXACT version 2 schema (app/schemas/.../2.json, captured from the
 * repo's own v2 entities by CI, identityHash 882fc8d5...) and validates the result against 3.json.
 * It proves the migration from the schema the repo built. It does not prove what any individual
 * phone already has: no schema JSON was ever committed before, so older installs are unverified.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val dbName = "migration-test"

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun schemaFile(version: Int): File {
        val rel = "schemas/com.example.data.AppDatabase/$version.json"
        return listOf(File(rel), File("app/$rel")).firstOrNull { it.exists() }
            ?: error("exported Room schema $rel not found from ${File(".").absolutePath}")
    }

    /** Creates the database exactly as Room v2 did, from the exported v2 schema JSON (no copy of the SQL here). */
    private fun createV2(): SupportSQLiteDatabase {
        context.deleteDatabase(dbName)
        val json = JSONObject(schemaFile(2).readText()).getJSONObject("database")
        val statements = mutableListOf<String>()
        val entities = json.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            statements += e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName"))
            val idx = e.optJSONArray("indices")
            if (idx != null) for (j in 0 until idx.length())
                statements += idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName"))
        }
        val setup = json.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) statements += setup.getString(i)
        assertEquals(2, json.getInt("version"))
        val cb = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) { statements.forEach { db.execSQL(it) } }
            override fun onUpgrade(db: SupportSQLiteDatabase, o: Int, n: Int) {}
        }
        val h = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(dbName).callback(cb).build())
        return h.writableDatabase
    }

    /** Opens the file with the real Room database + MIGRATION_2_3 and MIGRATION_3_4; Room validates it against the current v4 schema. */
    private fun migrate(): SupportSQLiteDatabase {
        val room = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        return room.openHelper.writableDatabase
    }

    private fun insertV2(db: androidx.sqlite.db.SupportSQLiteDatabase, n: Int) {
        for (i in 1..n) {
            db.execSQL("INSERT INTO notes (id, title, content, emoji, colorHex, bannerColor, isPinned, isArchived, isTrashed, tags, folder, createdAt, updatedAt) VALUES ($i, 't$i', 'c$i', 'x', '#202124', ${if (i % 3 == 0) "'#112233'" else "NULL"}, ${i % 2}, 0, ${i % 2}, 'a,b', 'Vault', 10, 20)")
        }
    }

    @Test fun migrationKeepsEveryRowAndRelatedTables() {
        createV2().use { db ->
            insertV2(db, 50)
            db.execSQL("INSERT INTO note_links (linkId, sourceNoteId, targetTitle, targetNoteId, alias, contextSnippet, createdAt) VALUES (1, 1, 't2', 2, 'al', 'ctx', 5)")
            db.execSQL("INSERT INTO note_links (linkId, sourceNoteId, targetTitle, targetNoteId, alias, contextSnippet, createdAt) VALUES (2, 3, 'missing', NULL, NULL, 'ctx2', 6)")
            db.execSQL("INSERT INTO tasks (id, title, isCompleted, priority, dueDateMillis, tag, parentNoteId, parentNoteTitle, createdAt, completedAt) VALUES (1, 'task1', 0, 'HIGH', 99, 'tg', 4, 't4', 7, NULL)")
            db.execSQL("INSERT INTO tasks (id, title, isCompleted, priority, dueDateMillis, tag, parentNoteId, parentNoteTitle, createdAt, completedAt) VALUES (2, 'loose', 1, 'LOW', NULL, '', NULL, NULL, 8, 9)")
        }
        val db = migrate()

        db.query("SELECT COUNT(*), COUNT(DISTINCT syncId), SUM(CASE WHEN syncId = '' THEN 1 ELSE 0 END), SUM(CASE WHEN trashedAt IS NULL THEN 1 ELSE 0 END), SUM(isTrashed) FROM notes").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(50, c.getInt(0)); assertEquals(50, c.getInt(1)); assertEquals(0, c.getInt(2)); assertEquals(50, c.getInt(3)); assertEquals(25, c.getInt(4))
        }
        db.query("SELECT title, content, bannerColor, isPinned, isTrashed, tags, folder, createdAt, updatedAt FROM notes WHERE id = 9").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("t9", c.getString(0)); assertEquals("c9", c.getString(1)); assertEquals("#112233", c.getString(2))
            assertEquals(1, c.getInt(3)); assertEquals(1, c.getInt(4)); assertEquals("a,b", c.getString(5)); assertEquals("Vault", c.getString(6))
            assertEquals(10L, c.getLong(7)); assertEquals(20L, c.getLong(8))
        }
        db.query("SELECT COUNT(*), SUM(targetNoteId IS NULL) FROM note_links").use { c ->
            assertTrue(c.moveToFirst()); assertEquals(2, c.getInt(0)); assertEquals(1, c.getInt(1))
        }
        db.query("SELECT title, priority, dueDateMillis, parentNoteId, parentNoteTitle, completedAt FROM tasks ORDER BY id").use { c ->
            assertTrue(c.moveToFirst()); assertEquals("task1", c.getString(0)); assertEquals("HIGH", c.getString(1)); assertEquals(99L, c.getLong(2)); assertEquals(4, c.getInt(3)); assertEquals("t4", c.getString(4)); assertTrue(c.isNull(5))
            assertTrue(c.moveToNext()); assertEquals("loose", c.getString(0)); assertTrue(c.isNull(3)); assertEquals(9L, c.getLong(5))
        }
        try { db.execSQL("UPDATE notes SET syncId = (SELECT syncId FROM notes WHERE id = 1) WHERE id = 2"); fail("duplicate syncId must be rejected") } catch (e: Exception) { /* expected */ }
        db.close()
    }

    @Test fun emptyDatabaseMigrates() {
        createV2().close()
        val db = migrate()
        db.query("SELECT COUNT(*) FROM notes").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.close()
    }

    @Test fun v4ToV5AddsEmptyPendingTableAndKeepsNotes() {
        createV2().use { db -> insertV2(db, 5) }
        val db = migrate() // Room validates the result against the current v5 schema and throws on any mismatch
        db.query("SELECT COUNT(*) FROM notes").use { c -> c.moveToFirst(); assertEquals(5, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM restore_ink_pending").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.execSQL("INSERT INTO restore_ink_pending (noteId, syncId, fp, inkContent, inkUpdatedAt, createdAt) VALUES (1, 's', 'f', '{}', 1, 2)")
        db.query("SELECT COUNT(*) FROM restore_ink_pending").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM restore_ink_summary").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.close()
    }
}
