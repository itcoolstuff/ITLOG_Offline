package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.WorkLogRepository
import com.example.data.local.PhifaDatabase
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhifaDatabaseAndMigrationTest {

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun room_crud_operations_for_all_entities() = runTest {
    val db = Room.inMemoryDatabaseBuilder(context, PhifaDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val repo = WorkLogRepository(db)

      val logId = repo.addWorkLog(
        WorkLog(
          id = "crud-log-1",
          rawText = "Replace POS terminal",
          summary = "Replace POS terminal",
          dateKey = "2026-12-05",
          monthKey = "2026-12",
          department = "SHOWROOM",
          effortSeconds = 900L,
          attachmentPaths = listOf("att_pos.jpg", "../evil.jpg"),
        )
      ).getOrThrow()
      assertEquals("crud-log-1", logId)

      val fetchedLog = db.workLogDao().getById("crud-log-1")
      assertEquals(listOf("att_pos.jpg"), fetchedLog?.attachmentPaths)

      repo.updateWorkLog(
        logId = "crud-log-1",
        rawText = "Replaced POS terminal",
        summary = "Replaced POS terminal",
        dateKey = "2026-12-05",
        department = "SHOWROOM",
        issueType = IssueType.ROUTINE,
        peopleTags = listOf("Ahmed"),
        customTags = emptyList(),
        status = WorkStatus.DONE,
        effortSeconds = 1200L,
        reminderRequested = false,
        reminderText = null,
        reminderAddedToCalendar = false,
      ).getOrThrow()
      assertEquals(WorkStatus.DONE.name, db.workLogDao().getById("crud-log-1")?.status)

      repo.addColleague(Colleague(id = "c1", name = "Ahmed", mentionKey = "AHMED", roles = listOf("Seller"), department = "SHOWROOM")).getOrThrow()
      repo.addDepartment(DepartmentItem(id = "d1", name = "SHOWROOM")).getOrThrow()
      repo.addRole(RoleItem(id = "r1", name = "Seller")).getOrThrow()
      repo.saveQuickTemplate(QuickTemplate(id = "t1", title = "POS Check", promptText = "Check POS")).getOrThrow()

      assertEquals(1, db.colleagueDao().getAllOnce().size)
      assertEquals(1, db.departmentDao().getAllOnce().size)
      assertEquals(1, db.roleDao().getAllOnce().size)
      assertEquals(1, db.quickTemplateDao().getAllOnce().size)

      repo.deleteWorkLog("crud-log-1").getOrThrow()
      assertTrue(db.workLogDao().getAllOnce().isEmpty())
    } finally {
      db.close()
    }
  }

  @Test
  fun migrate_v1_to_v3_preserves_existing_records_nulls_and_defaults() = runTest {
    val dbName = "migration_v1_v3.db"
    context.deleteDatabase(dbName)
    createV1Database(dbName)

    val migratedDb = Room.databaseBuilder(context, PhifaDatabase::class.java, dbName)
      .addMigrations(PhifaDatabase.MIGRATION_1_2, PhifaDatabase.MIGRATION_2_3)
      .allowMainThreadQueries()
      .build()

    try {
      val logs = migratedDb.workLogDao().getAllOnce().associateBy { it.id }
      assertEquals(2, logs.size)

      val logWithEffort = logs.getValue("v1-log-1")
      assertEquals("Printer offline", logWithEffort.summary)
      assertEquals(25L, logWithEffort.effortMinutes)
      assertEquals(1500L, logWithEffort.effortSeconds)
      assertEquals(emptyList<String>(), logWithEffort.attachmentPaths)
      assertNull(logWithEffort.reminderText)
      assertNull(logWithEffort.reminderTriggerAtEpochMs)

      val zeroEffortLog = logs.getValue("v1-log-2")
      assertEquals(0L, zeroEffortLog.effortSeconds)
      assertEquals("Follow up tomorrow", zeroEffortLog.reminderText)

      val person = migratedDb.colleagueDao().getAllOnce().single()
      assertEquals("Nadia", person.name)
      assertNull(person.notes)

      migratedDb.quickTemplateDao().upsert(
        QuickTemplate(
          id = "tpl-migrated",
          title = "Daily Check",
          promptText = "Check switches",
        ).let {
          com.example.data.local.QuickTemplateEntity(
            id = it.id,
            title = it.title,
            promptText = it.promptText,
            defaultEffortSeconds = 0L,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
          )
        }
      )
      assertEquals(1, migratedDb.quickTemplateDao().getAllOnce().size)
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun migrate_v2_to_v3_preserves_seconds_and_creates_templates_table() = runTest {
    val dbName = "migration_v2_v3.db"
    context.deleteDatabase(dbName)
    createV2Database(dbName)

    val migratedDb = Room.databaseBuilder(context, PhifaDatabase::class.java, dbName)
      .addMigrations(PhifaDatabase.MIGRATION_1_2, PhifaDatabase.MIGRATION_2_3)
      .allowMainThreadQueries()
      .build()

    try {
      val row = migratedDb.workLogDao().getById("v2-log-1")!!
      assertEquals(90L, row.effortSeconds)
      assertEquals(1L, row.effortMinutes)
      assertEquals(emptyList<String>(), row.attachmentPaths)
      assertNull(row.reminderTriggerAtEpochMs)
      assertTrue(migratedDb.quickTemplateDao().getAllOnce().isEmpty())
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  private fun createV1Database(dbName: String) {
    val helper = openHelper(dbName, version = 1)
    val db = helper.writableDatabase
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `work_logs` (
        `id` TEXT NOT NULL PRIMARY KEY,
        `rawText` TEXT NOT NULL,
        `summary` TEXT NOT NULL,
        `dateKey` TEXT NOT NULL,
        `monthKey` TEXT NOT NULL,
        `department` TEXT NOT NULL,
        `issueType` TEXT NOT NULL,
        `peopleTags` TEXT NOT NULL,
        `customTags` TEXT NOT NULL,
        `status` TEXT NOT NULL,
        `effortMinutes` INTEGER NOT NULL,
        `reminderRequested` INTEGER NOT NULL,
        `reminderText` TEXT,
        `reminderAddedToCalendar` INTEGER NOT NULL,
        `source` TEXT NOT NULL,
        `createdAtEpochMs` INTEGER NOT NULL,
        `updatedAtEpochMs` INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `people` (
        `id` TEXT NOT NULL PRIMARY KEY,
        `name` TEXT NOT NULL,
        `mentionKey` TEXT NOT NULL,
        `role` TEXT NOT NULL,
        `roles` TEXT NOT NULL,
        `department` TEXT NOT NULL,
        `notes` TEXT,
        `createdAtEpochMs` INTEGER NOT NULL,
        `updatedAtEpochMs` INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `departments` (
        `id` TEXT NOT NULL PRIMARY KEY,
        `name` TEXT NOT NULL,
        `description` TEXT,
        `createdAtEpochMs` INTEGER NOT NULL,
        `updatedAtEpochMs` INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS `roles` (
        `id` TEXT NOT NULL PRIMARY KEY,
        `name` TEXT NOT NULL,
        `description` TEXT,
        `createdAtEpochMs` INTEGER NOT NULL,
        `updatedAtEpochMs` INTEGER NOT NULL
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      INSERT INTO work_logs VALUES (
        'v1-log-1', 'Printer offline @FINANCE', 'Printer offline', '2025-10-12', '2025-10',
        'FINANCE', 'ROUTINE', '[]', '[]', 'DONE', 25, 0, NULL, 0, 'CHAT', 1000, 1000
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      INSERT INTO work_logs VALUES (
        'v1-log-2', 'Check backup', 'Check backup', '2025-10-13', '2025-10',
        'IT', 'PROJECT', '[]', '[]', 'WAITING', 0, 1, 'Follow up tomorrow', 0, 'CHAT', 2000, 2000
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      INSERT INTO people VALUES ('p1', 'Nadia', 'NADIA', 'Director', '["Director"]', 'FINANCE', NULL, 1000, 1000)
      """.trimIndent()
    )
    db.close()
    helper.close()
  }

  private fun createV2Database(dbName: String) {
    createV1Database(dbName)
    val dbFile = context.getDatabasePath(dbName)
    SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { sqlDb ->
      sqlDb.execSQL("ALTER TABLE work_logs ADD COLUMN effortSeconds INTEGER NOT NULL DEFAULT 0")
      sqlDb.execSQL("DELETE FROM work_logs")
      sqlDb.execSQL(
        """
        INSERT INTO work_logs (
          id, rawText, summary, dateKey, monthKey, department, issueType,
          peopleTags, customTags, status, effortMinutes, effortSeconds,
          reminderRequested, reminderText, reminderAddedToCalendar,
          source, createdAtEpochMs, updatedAtEpochMs
        ) VALUES (
          'v2-log-1', 'Fix barcode cable', 'Fix barcode cable', '2026-01-15', '2026-01',
          'WAREHOUSE', 'ROUTINE', '[]', '[]', 'DONE', 1, 90, 0, NULL, 0, 'CHAT', 3000, 3000
        )
        """.trimIndent()
      )
      sqlDb.version = 2
    }
  }

  private fun openHelper(dbName: String, version: Int): SupportSQLiteOpenHelper {
    val config = SupportSQLiteOpenHelper.Configuration.builder(context)
      .name(dbName)
      .callback(object : SupportSQLiteOpenHelper.Callback(version) {
        override fun onCreate(db: SupportSQLiteDatabase) = Unit
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
      })
      .build()
    return FrameworkSQLiteOpenHelperFactory().create(config)
  }
}
