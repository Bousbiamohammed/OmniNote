package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** A hand drawing or a mind map. The content is a small JSON document (see CanvasCodec). */
@Entity(tableName = "canvas_docs")
data class CanvasDocEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    val content: String,
    val updatedAt: Long
) {
    companion object {
        const val KIND_DRAWING = "DRAWING"
        const val KIND_MINDMAP = "MINDMAP"
    }
}

@Dao
interface CanvasDao {
    @Query("SELECT * FROM canvas_docs ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CanvasDocEntity>>

    @Query("SELECT * FROM canvas_docs")
    suspend fun allForBackup(): List<CanvasDocEntity>

    @Query("SELECT * FROM canvas_docs WHERE id = :id")
    suspend fun get(id: Long): CanvasDocEntity?

    @Insert
    suspend fun insert(doc: CanvasDocEntity): Long

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(doc: CanvasDocEntity): Long

    @Query("UPDATE canvas_docs SET title = :title, content = :content, updatedAt = :now WHERE id = :id")
    suspend fun update(id: Long, title: String, content: String, now: Long)

    @Query("DELETE FROM canvas_docs WHERE id = :id")
    suspend fun delete(id: Long)
}

/**
 * Separate database file for drawings and mind maps. It is deliberately not part of AppDatabase, so
 * the notes and tasks database (and its upgrade path) is not touched by this feature.
 * There is no destructive fallback here: a future version bump needs a real Migration.
 */
@Database(entities = [CanvasDocEntity::class], version = 1, exportSchema = true)
abstract class CanvasDatabase : RoomDatabase() {
    abstract fun dao(): CanvasDao

    companion object {
        @Volatile
        private var INSTANCE: CanvasDatabase? = null

        fun get(context: Context): CanvasDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CanvasDatabase::class.java,
                    "omninote_canvas"
                ).build().also { INSTANCE = it }
            }
    }
}
