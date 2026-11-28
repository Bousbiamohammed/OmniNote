package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(entities = [NoteEntity::class, NoteLinkEntity::class, TaskEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context, scope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "omninote_database"
                )
                    .fallbackToDestructiveMigration()
                    .addCallback(DatabaseCallback(scope))
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class DatabaseCallback(
        private val scope: CoroutineScope
    ) : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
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

Delete this note whenever you like.
                    """.trimIndent(),
                    updatedAt = now
                )
            )
        }
    }
}
