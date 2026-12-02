package com.example.alarms

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import java.util.TimeZone

/**
 * One alarm. repeatMask is 0 for "once" (the next time the clock reaches hour:minute), otherwise one bit per weekday:
 * bit (Calendar.DAY_OF_WEEK - 1), so Sunday = 1, Monday = 2 ... Saturday = 64.
 */
@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val emoji: String = "\u23F0",
    val category: String = AlarmCategory.GENERAL,
    val hour: Int,
    val minute: Int,
    @ColumnInfo(defaultValue = "0") val repeatMask: Int = 0,
    @ColumnInfo(defaultValue = "1") val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

object AlarmCategory {
    const val IMPORTANT = "Important"
    const val GENERAL = "General"
    const val DAILY = "Daily"
    val ALL = listOf(IMPORTANT, GENERAL, DAILY)
}

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC, id ASC")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms")
    suspend fun getAllList(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun getById(id: Long): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alarm: AlarmEntity): Long

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE alarms SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)
}

/** Separate small database (like the canvas one), so the notes database and its migrations are untouched. */
@Database(entities = [AlarmEntity::class], version = 1, exportSchema = false)
abstract class AlarmDatabase : RoomDatabase() {
    abstract fun dao(): AlarmDao

    companion object {
        @Volatile private var INSTANCE: AlarmDatabase? = null
        fun get(context: Context): AlarmDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(context.applicationContext, AlarmDatabase::class.java, "omninote_alarms")
                    .build().also { INSTANCE = it }
            }
    }
}

/** Pure time maths, no Android classes, so it is unit tested on the JVM. */
object AlarmTime {
    const val MON = 2
    const val TUE = 4
    const val WED = 8
    const val THU = 16
    const val FRI = 32
    const val SAT = 64
    const val SUN = 1
    const val WEEKDAYS = MON or TUE or WED or THU or FRI
    const val WEEKENDS = SAT or SUN
    const val EVERY_DAY = 127

    /** Bit for a Calendar.DAY_OF_WEEK value (1 = Sunday ... 7 = Saturday). */
    fun bitFor(calendarDay: Int): Int = 1 shl (calendarDay - 1)

    /** Next time (epoch millis) strictly after [nowMillis] at which the alarm should ring. */
    fun nextTrigger(hour: Int, minute: Int, repeatMask: Int, nowMillis: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        for (d in 0..7) {
            val c = Calendar.getInstance(tz)
            c.timeInMillis = nowMillis
            c.add(Calendar.DAY_OF_YEAR, d)
            c.set(Calendar.HOUR_OF_DAY, hour)
            c.set(Calendar.MINUTE, minute)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            val dayOk = repeatMask == 0 || (repeatMask and bitFor(c.get(Calendar.DAY_OF_WEEK))) != 0
            if (dayOk && c.timeInMillis > nowMillis) return c.timeInMillis
        }
        // Unreachable: within 8 days every weekday occurs. Fallback keeps the type total.
        return nowMillis + 24L * 60 * 60 * 1000
    }
}
