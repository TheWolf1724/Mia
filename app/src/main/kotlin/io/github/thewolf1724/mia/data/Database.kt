package io.github.thewolf1724.mia.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/* Tablas internas. Todo (incluidos ajustes y recordatorios) vive en la base cifrada con SQLCipher. */

@Entity(tableName = "categories", indices = [Index("key")])
data class CategoryRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String, val emoji: String, val kind: String, val unit: String,
    val builtin: Boolean, val hidden: Boolean, val position: Int, val key: String,
)

@Entity(tableName = "options", indices = [Index("categoryId"), Index("key")])
data class OptionRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val categoryId: Long, val name: String, val emoji: String,
    val builtin: Boolean, val hidden: Boolean, val key: String,
)

/** optionId = 0 significa "sin opción" (NUMBER, COUNTER, TEXT); así la clave primaria no lleva nulos. */
@Entity(tableName = "entries", primaryKeys = ["date", "categoryId", "optionId"], indices = [Index("categoryId")])
data class EntryRow(
    val date: Long, val categoryId: Long, val optionId: Long,
    val intensity: Int, val value: Double?, val text: String?,
)

@Entity(tableName = "period_days")
data class PeriodDayRow(@PrimaryKey val date: Long)

@Entity(tableName = "reminders")
data class ReminderRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val title: String, val hour: Int, val minute: Int, val days: String, val enabled: Boolean,
)

@Entity(tableName = "settings")
data class SettingRow(@PrimaryKey val key: String, val value: String)

@Dao
interface MiaDao {
    // Ajustes
    @Query("SELECT * FROM settings") fun settingsFlow(): Flow<List<SettingRow>>
    @Query("SELECT * FROM settings") suspend fun settings(): List<SettingRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSettings(rows: List<SettingRow>)
    @Query("DELETE FROM settings") suspend fun clearSettings()

    // Días de regla
    @Query("SELECT date FROM period_days ORDER BY date") fun periodDaysFlow(): Flow<List<Long>>
    @Query("SELECT date FROM period_days ORDER BY date") suspend fun periodDays(): List<Long>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addPeriodDays(rows: List<PeriodDayRow>)
    @Query("DELETE FROM period_days WHERE date = :date") suspend fun removePeriodDay(date: Long)
    @Query("DELETE FROM period_days") suspend fun clearPeriodDays()

    // Categorías
    @Query("SELECT * FROM categories ORDER BY position, id") fun categoriesFlow(): Flow<List<CategoryRow>>
    @Query("SELECT * FROM categories ORDER BY position, id") suspend fun categories(): List<CategoryRow>
    @Query("SELECT * FROM categories WHERE id = :id") suspend fun category(id: Long): CategoryRow?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCategory(row: CategoryRow): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCategories(rows: List<CategoryRow>)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: Long)
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("SELECT COALESCE(MAX(position), -1) FROM categories") suspend fun maxPosition(): Int

    // Opciones
    @Query("SELECT * FROM options ORDER BY categoryId, builtin DESC, id") fun optionsFlow(): Flow<List<OptionRow>>
    @Query("SELECT * FROM options ORDER BY categoryId, id") suspend fun options(): List<OptionRow>
    @Query("SELECT * FROM options WHERE id = :id") suspend fun option(id: Long): OptionRow?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putOption(row: OptionRow): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putOptions(rows: List<OptionRow>)
    @Query("DELETE FROM options WHERE id = :id") suspend fun deleteOption(id: Long)
    @Query("DELETE FROM options WHERE categoryId = :categoryId") suspend fun deleteOptionsOf(categoryId: Long)
    @Query("DELETE FROM options") suspend fun clearOptions()

    // Registros
    @Query("SELECT * FROM entries WHERE date BETWEEN :from AND :to ORDER BY date")
    fun entriesFlow(from: Long, to: Long): Flow<List<EntryRow>>
    @Query("SELECT * FROM entries ORDER BY date") suspend fun allEntries(): List<EntryRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEntry(row: EntryRow)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEntries(rows: List<EntryRow>)
    @Query("DELETE FROM entries WHERE date = :date AND categoryId = :categoryId AND optionId = :optionId")
    suspend fun deleteEntry(date: Long, categoryId: Long, optionId: Long)
    @Query("DELETE FROM entries WHERE categoryId = :categoryId") suspend fun deleteEntriesOfCategory(categoryId: Long)
    @Query("DELETE FROM entries WHERE optionId = :optionId") suspend fun deleteEntriesOfOption(optionId: Long)
    @Query("DELETE FROM entries") suspend fun clearEntries()

    // Recordatorios propios
    @Query("SELECT * FROM reminders ORDER BY hour, minute, id") fun remindersFlow(): Flow<List<ReminderRow>>
    @Query("SELECT * FROM reminders ORDER BY id") suspend fun reminders(): List<ReminderRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putReminder(row: ReminderRow): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putReminders(rows: List<ReminderRow>)
    @Query("DELETE FROM reminders WHERE id = :id") suspend fun deleteReminder(id: Long)
    @Query("DELETE FROM reminders") suspend fun clearReminders()
}

@Database(
    entities = [CategoryRow::class, OptionRow::class, EntryRow::class, PeriodDayRow::class, ReminderRow::class, SettingRow::class],
    version = 1, exportSchema = false,
)
abstract class MiaDatabase : RoomDatabase() {
    abstract fun dao(): MiaDao
}
