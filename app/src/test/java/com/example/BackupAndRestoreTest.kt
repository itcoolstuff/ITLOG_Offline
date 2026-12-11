package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.WorkLogRepository
import com.example.data.local.PhifaDatabase
import com.example.domain.AttachmentManager
import com.example.domain.BackupLimits
import com.example.domain.BackupManager
import com.example.domain.BackupPayload
import com.example.domain.BackupSettingsPayload
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupAndRestoreTest {

  private lateinit var context: Context
  private lateinit var db: PhifaDatabase
  private lateinit var repository: WorkLogRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    BackupManager.cleanupStaging(context)
    AttachmentManager.attachmentsDir(context).deleteRecursively()
    db = Room.inMemoryDatabaseBuilder(context, PhifaDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repository = WorkLogRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
    BackupManager.cleanupStaging(context)
    AttachmentManager.attachmentsDir(context).deleteRecursively()
  }

  @Test
  fun json_backup_roundtrip_preserves_all_entities_and_settings() = runTest {
    val payload = samplePayload()
    val json = BackupManager.serialize(payload)
    val parsed = BackupManager.parseFromStream(context, ByteArrayInputStream(json.toByteArray()))

    assertEquals(BackupManager.CURRENT_SCHEMA_VERSION, parsed.schemaVersion)
    assertEquals(1, parsed.workLogs.size)
    assertEquals("log-1", parsed.workLogs.first().id)
    assertEquals(1, parsed.people.size)
    assertEquals(1, parsed.departments.size)
    assertEquals(1, parsed.roles.size)
    assertEquals(1, parsed.templates.size)
    assertEquals("fr", parsed.settings?.languageCode)
    assertEquals(0, parsed.validation.skippedRecords)
  }

  @Test
  fun zip_backup_export_and_import_restores_attachments_cleanly() = runTest {
    val attDir = AttachmentManager.attachmentsDir(context)
    val photoFile = File(attDir, "att_sample.jpg").apply {
      writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x11, 0x22, 0xFF.toByte(), 0xD9.toByte()))
    }
    val payload = samplePayload(attachmentPaths = listOf(photoFile.name))
    val zipOut = ByteArrayOutputStream()
    BackupManager.writeZipBackup(context, zipOut, payload)

    // Remove on-device attachment to ensure restore extracts and promotes from archive
    assertTrue(photoFile.delete())
    assertFalse(photoFile.exists())

    val parsed = BackupManager.parseFromStream(context, ByteArrayInputStream(zipOut.toByteArray()))
    assertTrue(parsed.validation.isZipArchive)
    assertTrue(parsed.validation.missingAttachments.isEmpty())
    assertTrue(parsed.stagedAttachments.containsKey("att_sample.jpg"))

    val restoreResult = repository.restoreBackup(context, parsed, replaceExisting = true)
    assertTrue(restoreResult.isSuccess)
    assertTrue(photoFile.exists())
    assertEquals(6, photoFile.length().toInt())
    assertFalse(BackupManager.stagingDir(context).exists())
  }

  @Test
  fun missing_attachment_in_zip_is_reported_in_validation() {
    val payload = samplePayload(attachmentPaths = listOf("att_missing.jpg"))
    val zipBytes = ByteArrayOutputStream().use { out ->
      ZipOutputStream(out).use { zos ->
        zos.putNextEntry(ZipEntry("backup.json"))
        zos.write(BackupManager.serialize(payload).toByteArray())
        zos.closeEntry()
      }
      out.toByteArray()
    }

    val parsed = BackupManager.parseFromStream(context, ByteArrayInputStream(zipBytes))
    assertEquals(listOf("att_missing.jpg"), parsed.validation.missingAttachments)
    assertTrue(parsed.validation.warnings.any { "missing" in it.lowercase() })
  }

  @Test
  fun corrupted_and_non_object_json_are_rejected() {
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(context, ByteArrayInputStream("{broken json".toByteArray()))
    }
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(context, ByteArrayInputStream("[1, 2, 3]".toByteArray()))
    }
  }

  @Test
  fun empty_stream_and_invalid_zip_are_rejected_with_cleanup() {
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(context, ByteArrayInputStream(ByteArray(0)))
    }
    // ZIP archive missing backup.json
    val noJsonZip = ByteArrayOutputStream().use { out ->
      ZipOutputStream(out).use { zos ->
        zos.putNextEntry(ZipEntry("attachments/a.jpg"))
        zos.write(byteArrayOf(1, 2, 3))
        zos.closeEntry()
      }
      out.toByteArray()
    }
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(context, ByteArrayInputStream(noJsonZip))
    }
    assertFalse(BackupManager.stagingDir(context).exists())
  }

  @Test
  fun unsupported_future_schema_version_is_rejected() {
    val json = """{"schemaVersion": 99, "workLogs": []}"""
    val err = assertThrows(IllegalStateException::class.java) {
      BackupManager.parseJsonText(json)
    }
    assertTrue(err.message.orEmpty().contains("Unsupported backup schema version"))
  }

  @Test
  fun older_supported_schema_v1_imports_cleanly_with_derived_fields() {
    val legacyV1 = """
      {
        "schemaVersion": 1,
        "exportedAtEpochMs": 1700000000000,
        "workLogs": [
          {
            "id": "legacy-1",
            "summary": "Replaced switch fan",
            "dateKey": "2025-11-10",
            "department": "IT",
            "issueType": "ROUTINE",
            "status": "DONE",
            "effortMinutes": 20
          }
        ],
        "people": [],
        "departments": [],
        "roles": []
      }
    """.trimIndent()

    val parsed = BackupManager.parseJsonText(legacyV1)
    assertEquals(1, parsed.schemaVersion)
    assertEquals(1, parsed.workLogs.size)
    val log = parsed.workLogs.first()
    assertEquals(1200L, log.effortSeconds)
    assertEquals("2025-11", log.monthKey)
    assertTrue(parsed.templates.isEmpty())
    assertEquals(0, parsed.validation.skippedRecords)
  }

  @Test
  fun invalid_and_duplicate_records_are_skipped_and_reported() {
    val json = """
      {
        "schemaVersion": 3,
        "workLogs": [
          {"id": "ok-1", "summary": "Valid log", "dateKey": "2026-12-01", "department": "IT"},
          {"id": "ok-1", "summary": "Duplicate ID log", "dateKey": "2026-12-01", "department": "IT"},
          {"id": "bad-date", "summary": "Bad date log", "dateKey": "2026/12/01", "department": "IT"},
          {"id": "empty-text", "summary": "", "rawText": "", "dateKey": "2026-12-01"}
        ],
        "people": [{"id": "p1", "name": ""}],
        "departments": [],
        "roles": []
      }
    """.trimIndent()

    val parsed = BackupManager.parseJsonText(json)
    assertEquals(1, parsed.workLogs.size)
    assertEquals(4, parsed.validation.skippedRecords)
    assertEquals(4, parsed.validation.skippedReasons.size)
  }

  @Test
  fun zip_rejects_path_traversal_unexpected_entries_and_duplicate_attachments() {
    val traversalZip = singleEntryZip("../evil.jpg", byteArrayOf(1, 2, 3))
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(context, ByteArrayInputStream(traversalZip))
    }

    val unexpectedZip = ByteArrayOutputStream().use { out ->
      ZipOutputStream(out).use { zos ->
        zos.putNextEntry(ZipEntry("backup.json"))
        zos.write("""{"schemaVersion":3,"workLogs":[]}""".toByteArray())
        zos.closeEntry()
        zos.putNextEntry(ZipEntry("notes/secret.txt"))
        zos.write("nope".toByteArray())
        zos.closeEntry()
      }
      out.toByteArray()
    }
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(context, ByteArrayInputStream(unexpectedZip))
    }

    val baseDuplicateZip = ByteArrayOutputStream().use { out ->
      ZipOutputStream(out).use { zos ->
        zos.putNextEntry(ZipEntry("backup.json"))
        zos.write("""{"schemaVersion":3,"workLogs":[]}""".toByteArray())
        zos.closeEntry()
        zos.putNextEntry(ZipEntry("attachments/dup_1.jpg"))
        zos.write(byteArrayOf(1, 2))
        zos.closeEntry()
        zos.putNextEntry(ZipEntry("attachments/dup_2.jpg"))
        zos.write(byteArrayOf(3, 4))
        zos.closeEntry()
      }
      out.toByteArray()
    }
    val rawZipString = String(baseDuplicateZip, Charsets.ISO_8859_1)
      .replace("attachments/dup_2.jpg", "attachments/dup_1.jpg")
    val duplicatePhotoZip = rawZipString.toByteArray(Charsets.ISO_8859_1)
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(context, ByteArrayInputStream(duplicatePhotoZip))
    }
  }

  @Test
  fun zip_enforces_oversized_archive_and_entry_limits() {
    val payload = samplePayload()
    val zipOut = ByteArrayOutputStream()
    ZipOutputStream(zipOut).use { zos ->
      zos.putNextEntry(ZipEntry("backup.json"))
      zos.write(BackupManager.serialize(payload).toByteArray())
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("attachments/big.jpg"))
      zos.write(ByteArray(2048) { 7 })
      zos.closeEntry()
    }
    val bytes = zipOut.toByteArray()

    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(
        context,
        ByteArrayInputStream(bytes),
        limits = BackupLimits(maxSingleAttachmentBytes = 512L),
      )
    }
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(
        context,
        ByteArrayInputStream(bytes),
        limits = BackupLimits(maxArchiveEntries = 1),
      )
    }
    assertThrows(Exception::class.java) {
      BackupManager.parseFromStream(
        context,
        ByteArrayInputStream(bytes),
        limits = BackupLimits(maxBackupFileBytes = 64L),
      )
    }
  }

  @Test
  fun merge_vs_replace_and_filename_collision_handled_safely() = runTest {
    val attDir = AttachmentManager.attachmentsDir(context)
    val existingPhoto = File(attDir, "shared.jpg").apply { writeBytes("EXISTING".toByteArray()) }
    val existingLog = WorkLog(
      id = "existing-1",
      rawText = "Existing task",
      summary = "Existing task",
      dateKey = "2026-12-01",
      monthKey = "2026-12",
      department = "IT",
      attachmentPaths = listOf("shared.jpg"),
    )
    repository.addWorkLog(existingLog)

    val stagedPhoto = File(context.cacheDir, "staged_shared.jpg").apply { writeBytes("INCOMING".toByteArray()) }
    val incomingPayload = BackupPayload(
      schemaVersion = 3,
      exportedAtEpochMs = System.currentTimeMillis(),
      workLogs = listOf(
        WorkLog(
          id = "incoming-2",
          rawText = "Incoming task",
          summary = "Incoming task",
          dateKey = "2026-12-02",
          monthKey = "2026-12",
          department = "FINANCE",
          attachmentPaths = listOf("shared.jpg"),
        )
      ),
      people = emptyList(),
      departments = emptyList(),
      roles = emptyList(),
      templates = emptyList(),
      stagedAttachments = mapOf("shared.jpg" to stagedPhoto),
    )

    // 1. Merge keeps both logs and renames incoming colliding file to shared_1.jpg
    val mergeRes = repository.restoreBackup(context, incomingPayload, replaceExisting = false)
    assertTrue(mergeRes.isSuccess)
    val mergedLogs = db.workLogDao().getAllOnce()
    assertEquals(2, mergedLogs.size)
    assertEquals("EXISTING", existingPhoto.readText())
    val incomingStored = mergedLogs.first { it.id == "incoming-2" }
    val renamedName = incomingStored.attachmentPaths.first()
    assertNotEquals("shared.jpg", renamedName)
    assertEquals("INCOMING", File(attDir, renamedName).readText())

    // 2. Replace All clears existing logs & removes orphaned attachment files
    val replaceRes = repository.restoreBackup(context, incomingPayload, replaceExisting = true)
    assertTrue(replaceRes.isSuccess)
    val replacedLogs = db.workLogDao().getAllOnce()
    assertEquals(1, replacedLogs.size)
    assertEquals("incoming-2", replacedLogs.first().id)
    assertEquals(listOf("shared.jpg"), replacedLogs.first().attachmentPaths)
    assertEquals("INCOMING", existingPhoto.readText())
    assertFalse(File(attDir, renamedName).exists())
  }

  @Test
  fun partial_attachment_copy_failure_and_db_failure_both_rollback_cleanly() = runTest {
    val attDir = AttachmentManager.attachmentsDir(context)
    val originalPhoto = File(attDir, "keep.jpg").apply { writeBytes("ORIGINAL".toByteArray()) }
    repository.addWorkLog(
      WorkLog(
        id = "keep-log",
        rawText = "Keep me",
        summary = "Keep me",
        dateKey = "2026-12-01",
        monthKey = "2026-12",
        department = "IT",
        attachmentPaths = listOf("keep.jpg"),
      )
    )

    // Case A: Staged attachment disappears before promotion -> fails before DB wipe
    val missingStaged = File(context.cacheDir, "does_not_exist.jpg")
    val badAttachmentPayload = samplePayload(attachmentPaths = listOf("does_not_exist.jpg")).copy(
      stagedAttachments = mapOf("does_not_exist.jpg" to missingStaged)
    )
    val resA = repository.restoreBackup(context, badAttachmentPayload, replaceExisting = true)
    assertTrue(resA.isFailure)
    assertEquals("ORIGINAL", originalPhoto.readText())
    assertEquals(listOf("keep-log"), db.workLogDao().getAllOnce().map { it.id })

    // Case B: DB restore fails after attachment promotion -> attachments rolled back completely
    val fileDbFile = context.getDatabasePath("rollback_test.db").apply { delete() }
    val fileDb = Room.databaseBuilder(context, PhifaDatabase::class.java, fileDbFile.name)
      .allowMainThreadQueries()
      .build()
    val repoOnFileDb = WorkLogRepository(fileDb)
    // Inject trigger that forces an SQLite error during transaction
    fileDb.openHelper.writableDatabase.execSQL(
      "CREATE TRIGGER fail_insert BEFORE INSERT ON work_logs BEGIN SELECT RAISE(ABORT, 'simulated db failure'); END;"
    )

    val stagedReplace = File(context.cacheDir, "keep_new.jpg").apply { writeBytes("NEW_BYTES".toByteArray()) }
    val stagedExtra = File(context.cacheDir, "brand_new.jpg").apply { writeBytes("EXTRA_BYTES".toByteArray()) }
    val dbFailPayload = samplePayload(attachmentPaths = listOf("keep.jpg", "brand_new.jpg")).copy(
      stagedAttachments = mapOf(
        "keep.jpg" to stagedReplace,
        "brand_new.jpg" to stagedExtra,
      )
    )
    val resB = repoOnFileDb.restoreBackup(context, dbFailPayload, replaceExisting = true)
    assertTrue(resB.isFailure)
    assertEquals("ORIGINAL", originalPhoto.readText())
    assertFalse(File(attDir, "brand_new.jpg").exists())
    assertFalse(BackupManager.stagingDir(context).exists())

    fileDb.close()
    fileDbFile.delete()
  }

  private fun singleEntryZip(entryName: String, content: ByteArray): ByteArray {
    return ByteArrayOutputStream().use { out ->
      ZipOutputStream(out).use { zos ->
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(content)
        zos.closeEntry()
      }
      out.toByteArray()
    }
  }

  private fun samplePayload(attachmentPaths: List<String> = emptyList()): BackupPayload {
    return BackupPayload(
      schemaVersion = 3,
      exportedAtEpochMs = 1765000000000L,
      workLogs = listOf(
        WorkLog(
          id = "log-1",
          rawText = "Replaced firewall PSU @Karim /real /effort:30mn",
          summary = "Replaced firewall PSU",
          dateKey = "2026-12-03",
          monthKey = "2026-12",
          department = "IT",
          issueType = IssueType.REAL_EMERGENCY.name,
          peopleTags = listOf("Karim"),
          customTags = listOf("NETWORK"),
          status = WorkStatus.DONE.name,
          effortMinutes = 30L,
          effortSeconds = 1800L,
          attachmentPaths = attachmentPaths,
        )
      ),
      people = listOf(
        Colleague(id = "p-1", name = "Karim", mentionKey = "KARIM", roles = listOf("Admin"), department = "IT")
      ),
      departments = listOf(DepartmentItem(id = "d-1", name = "IT", description = "Systems")),
      roles = listOf(RoleItem(id = "r-1", name = "Admin")),
      templates = listOf(QuickTemplate(id = "t-1", title = "Check", promptText = "Check server /routine")),
      settings = BackupSettingsPayload(languageCode = "fr", githubUsername = "itcoolstuff"),
    )
  }
}
