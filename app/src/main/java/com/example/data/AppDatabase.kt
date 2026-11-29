package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(entities = [NoteEntity::class, NoteLinkEntity::class, TaskEntity::class, DemoSeedStateEntity::class], version = 4, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun taskDao(): TaskDao
    abstract fun seedStateDao(): DemoSeedStateDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * v2 -> v3: adds trashedAt (null for every existing note, so nothing is ever treated as
         * expired by the 30 day option) and syncId (a unique id per existing note).
         * No rows are deleted or rewritten except for filling the new syncId column.
         * There is deliberately no destructive fallback: an unknown older version fails instead of
         * silently erasing notes.
         */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN trashedAt INTEGER")
                db.execSQL("ALTER TABLE notes ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE notes SET syncId = lower(hex(randomblob(16))) WHERE syncId = ''")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_notes_syncId ON notes (syncId)")
            }
        }

        /** v3 -> v4: adds the empty demo_seed_state marker table. Existing installs get no marker, so they are never seeded. */
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `demo_seed_state` (`k` TEXT NOT NULL, PRIMARY KEY(`k`))")
            }
        }

        fun getDatabase(context: Context, scope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "omninote_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .addCallback(DatabaseCallback(scope, context.applicationContext))
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class DatabaseCallback(
        private val scope: CoroutineScope,
        private val appContext: Context
    ) : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            DemoSeed.markPending(db)
            INSTANCE?.let { database ->
                scope.launch(Dispatchers.IO) {
                    populateInitialData(database.noteDao(), database.taskDao())
                                    }
            }
        }

        // Only runs when the database is first created (a fresh install). Existing notes and tasks
        // are never touched. A fresh install starts with one short note instead of sample projects.
        private suspend fun populateInitialData(dao: NoteDao, taskDao: TaskDao) {
            val now = System.currentTimeMillis()
            dao.upsertNoteWithExtractedLinks(
                NoteEntity(
                    title = "Welcome to OmniNote",
                    emoji = "📝",
                    isPinned = false,
                    tags = "welcome",
                    content = """
# Welcome

Your notes are saved on this device.

- [ ] Tap + to write a new note
- [ ] Use [[double brackets]] to link notes
- [ ] Add #tags to find notes later
- [ ] Turn on Typewriter paper inside a note for a distraction-free page

The notes in the Examples folder and the sample drawing and mind map are examples. Edit or delete them whenever you like. Nothing is uploaded unless you sign in and turn sync on.

Delete this note whenever you like.
                    """.trimIndent(),
                    updatedAt = now
                )
            )
        }
    }
}
