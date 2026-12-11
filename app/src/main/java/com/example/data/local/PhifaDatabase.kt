package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.AttachmentManager
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.WorkLog
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import java.util.UUID

class PhifaTypeConverters {
  @TypeConverter
  fun fromStringList(list: List<String>?): String {
    val arr = JSONArray()
    list.orEmpty().forEach { arr.put(it) }
    return arr.toString()
  }

  @TypeConverter
  fun toStringList(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val item = arr.optString(i).trim()
          if (item.isNotEmpty()) add(item)
        }
      }
    }.getOrDefault(emptyList())
  }
}

@Entity(tableName = "work_logs")
data class WorkLogEntity(
  @PrimaryKey val id: String,
  val rawText: String,
  val summary: String,
  val dateKey: String,
  val monthKey: String,
  val department: String,
  val issueType: String,
  val peopleTags: List<String>,
  val customTags: List<String>,
  val status: String,
  val effortMinutes: Long,
  val effortSeconds: Long = 0L,
  val reminderRequested: Boolean,
  val reminderText: String?,
  val reminderAddedToCalendar: Boolean,
  val reminderTriggerAtEpochMs: Long? = null,
  val attachmentPaths: List<String> = emptyList(),
  val source: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(tableName = "quick_templates")
data class QuickTemplateEntity(
  @PrimaryKey val id: String,
  val title: String,
  val promptText: String,
  val defaultEffortSeconds: Long = 0L,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(tableName = "people")
data class ColleagueEntity(
  @PrimaryKey val id: String,
  val name: String,
  val mentionKey: String,
  val role: String,
  val roles: List<String>,
  val department: String,
  val notes: String?,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(tableName = "departments")
data class DepartmentEntity(
  @PrimaryKey val id: String,
  val name: String,
  val description: String?,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(tableName = "roles")
data class RoleEntity(
  @PrimaryKey val id: String,
  val name: String,
  val description: String?,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

fun WorkLogEntity.toModel() = WorkLog(
  id = id,
  rawText = rawText,
  summary = summary,
  dateKey = dateKey,
  monthKey = monthKey,
  department = department,
  issueType = issueType,
  peopleTags = peopleTags,
  customTags = customTags,
  status = status,
  effortMinutes = effortMinutes,
  effortSeconds = if (effortSeconds > 0L) effortSeconds else effortMinutes * 60L,
  reminderRequested = reminderRequested,
  reminderText = reminderText,
  reminderAddedToCalendar = reminderAddedToCalendar,
  reminderTriggerAtEpochMs = reminderTriggerAtEpochMs,
  attachmentPaths = attachmentPaths,
  source = source,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

fun WorkLog.toEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }): WorkLogEntity {
  val cleanRaw = rawText.trim().take(2000).ifEmpty { summary.trim().take(2000) }
  val cleanSummary = summary.trim().take(500).ifEmpty { cleanRaw.take(500) }
  val safeSeconds = effectiveEffortSeconds.coerceIn(0L, 86400L)
  val safeMinutes = (safeSeconds / 60L).coerceIn(0L, 1440L)
  return WorkLogEntity(
    id = generatedId,
    rawText = cleanRaw,
    summary = cleanSummary,
    dateKey = dateKey.trim().take(10),
    monthKey = monthKey.trim().take(7),
    department = department.trim().uppercase().take(48).ifEmpty { "GENERAL" },
    issueType = issueTypeEnum.name,
    peopleTags = peopleTags.map { it.trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(15),
    customTags = customTags.map { it.trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(15),
    status = statusEnum.name,
    effortMinutes = safeMinutes,
    effortSeconds = safeSeconds,
    reminderRequested = reminderRequested,
    reminderText = reminderText?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
    reminderAddedToCalendar = reminderAddedToCalendar,
    reminderTriggerAtEpochMs = reminderTriggerAtEpochMs,
    attachmentPaths = AttachmentManager.sanitizeAttachmentList(attachmentPaths),
    source = sourceEnum.name,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
  )
}

fun QuickTemplateEntity.toModel() = QuickTemplate(
  id = id,
  title = title,
  promptText = promptText,
  defaultEffortSeconds = defaultEffortSeconds,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

fun QuickTemplate.toEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }) = QuickTemplateEntity(
  id = generatedId,
  title = title.trim().take(80),
  promptText = promptText.trim().take(1000),
  defaultEffortSeconds = defaultEffortSeconds.coerceIn(0L, 86400L),
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

fun ColleagueEntity.toModel() = Colleague(
  id = id,
  name = name,
  mentionKey = mentionKey,
  role = role,
  roles = roles,
  department = department,
  notes = notes,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

fun Colleague.toEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }): ColleagueEntity {
  val cleanName = name.trim().take(80)
  val cleanRoles = effectiveRoles.map { it.trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(15)
    .ifEmpty { listOf("Staff") }
  return ColleagueEntity(
    id = generatedId,
    name = cleanName,
    mentionKey = mentionKey.trim().uppercase().take(80).ifEmpty { cleanName.uppercase() },
    role = cleanRoles.joinToString(", ").take(120).ifEmpty { "Staff" },
    roles = cleanRoles,
    department = department.trim().uppercase().take(48).ifEmpty { "GENERAL" },
    notes = notes?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
  )
}

fun DepartmentEntity.toModel() = DepartmentItem(
  id = id,
  name = name,
  description = description,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

fun DepartmentItem.toEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }) = DepartmentEntity(
  id = generatedId,
  name = name.trim().uppercase().take(48),
  description = description?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

fun RoleEntity.toModel() = RoleItem(
  id = id,
  name = name,
  description = description,
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

fun RoleItem.toEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }) = RoleEntity(
  id = generatedId,
  name = name.trim().take(60),
  description = description?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
  createdAtEpochMs = createdAtEpochMs,
  updatedAtEpochMs = updatedAtEpochMs,
)

@Dao
interface WorkLogDao {
  @Query("SELECT * FROM work_logs ORDER BY dateKey DESC, createdAtEpochMs DESC")
  fun observeAll(): Flow<List<WorkLogEntity>>

  @Query("SELECT * FROM work_logs ORDER BY dateKey DESC, createdAtEpochMs DESC")
  suspend fun getAllOnce(): List<WorkLogEntity>

  @Query("SELECT * FROM work_logs WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): WorkLogEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: WorkLogEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<WorkLogEntity>)

  @Query("UPDATE work_logs SET reminderRequested = 1, reminderAddedToCalendar = 1, updatedAtEpochMs = :now WHERE id = :id")
  suspend fun markReminderAdded(id: String, now: Long)

  @Query("DELETE FROM work_logs WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM work_logs")
  suspend fun clearAll()
}

@Dao
interface QuickTemplateDao {
  @Query("SELECT * FROM quick_templates ORDER BY title COLLATE NOCASE ASC")
  fun observeAll(): Flow<List<QuickTemplateEntity>>

  @Query("SELECT * FROM quick_templates ORDER BY title COLLATE NOCASE ASC")
  suspend fun getAllOnce(): List<QuickTemplateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: QuickTemplateEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<QuickTemplateEntity>)

  @Query("DELETE FROM quick_templates WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM quick_templates")
  suspend fun clearAll()
}

@Dao
interface ColleagueDao {
  @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE ASC")
  fun observeAll(): Flow<List<ColleagueEntity>>

  @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE ASC")
  suspend fun getAllOnce(): List<ColleagueEntity>

  @Query("SELECT * FROM people WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): ColleagueEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: ColleagueEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<ColleagueEntity>)

  @Query("DELETE FROM people WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM people")
  suspend fun clearAll()
}

@Dao
interface DepartmentDao {
  @Query("SELECT * FROM departments ORDER BY name COLLATE NOCASE ASC")
  fun observeAll(): Flow<List<DepartmentEntity>>

  @Query("SELECT * FROM departments ORDER BY name COLLATE NOCASE ASC")
  suspend fun getAllOnce(): List<DepartmentEntity>

  @Query("SELECT * FROM departments WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): DepartmentEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: DepartmentEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<DepartmentEntity>)

  @Query("DELETE FROM departments WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM departments")
  suspend fun clearAll()
}

@Dao
interface RoleDao {
  @Query("SELECT * FROM roles ORDER BY name COLLATE NOCASE ASC")
  fun observeAll(): Flow<List<RoleEntity>>

  @Query("SELECT * FROM roles ORDER BY name COLLATE NOCASE ASC")
  suspend fun getAllOnce(): List<RoleEntity>

  @Query("SELECT * FROM roles WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): RoleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: RoleEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<RoleEntity>)

  @Query("DELETE FROM roles WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM roles")
  suspend fun clearAll()
}

@Database(
  entities = [
    WorkLogEntity::class,
    QuickTemplateEntity::class,
    ColleagueEntity::class,
    DepartmentEntity::class,
    RoleEntity::class,
  ],
  version = 3,
  exportSchema = true,
)
@TypeConverters(PhifaTypeConverters::class)
abstract class PhifaDatabase : RoomDatabase() {
  abstract fun workLogDao(): WorkLogDao
  abstract fun quickTemplateDao(): QuickTemplateDao
  abstract fun colleagueDao(): ColleagueDao
  abstract fun departmentDao(): DepartmentDao
  abstract fun roleDao(): RoleDao

  companion object {
    @Volatile
    private var INSTANCE: PhifaDatabase? = null

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE work_logs ADD COLUMN effortSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE work_logs SET effortSeconds = effortMinutes * 60 WHERE effortMinutes > 0")
      }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE work_logs ADD COLUMN reminderTriggerAtEpochMs INTEGER")
        db.execSQL("ALTER TABLE work_logs ADD COLUMN attachmentPaths TEXT NOT NULL DEFAULT '[]'")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS quick_templates (
            id TEXT NOT NULL PRIMARY KEY,
            title TEXT NOT NULL,
            promptText TEXT NOT NULL,
            defaultEffortSeconds INTEGER NOT NULL DEFAULT 0,
            createdAtEpochMs INTEGER NOT NULL,
            updatedAtEpochMs INTEGER NOT NULL
          )
          """.trimIndent()
        )
      }
    }

    fun getInstance(context: Context): PhifaDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          PhifaDatabase::class.java,
          "phifa_log_local.db",
        )
          .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
