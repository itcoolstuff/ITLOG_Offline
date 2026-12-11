package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.WorkLogRepository
import com.example.data.local.AppPreferences
import com.example.data.local.PhifaDatabase
import com.example.domain.AttachmentManager
import com.example.domain.BackupCompressionProfile
import com.example.domain.BackupImageCompressor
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupImageCompressionTest {

  private lateinit var context: Context
  private lateinit var db: PhifaDatabase
  private lateinit var repository: WorkLogRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    BackupManager.cleanupStaging(context)
    AttachmentManager.attachmentsDir(context).deleteRecursively()
    File(context.cacheDir, "exports").deleteRecursively()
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
    File(context.cacheDir, "exports").deleteRecursively()
  }

  @Test
  fun original_profile_preserves_exact_image_bytes() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val photo = createDetailedJpeg(File(attDir, "photo_orig.jpg"), 1800, 1200, quality = 96, seed = 101L)
    val originalBytes = photo.readBytes()

    val payload = buildPayload(listOf(makeLog("l1", listOf(photo.name))))
    val zipBytes = ByteArrayOutputStream()
    val report = BackupManager.writeZipBackup(
      context = context,
      outputStream = zipBytes,
      payload = payload,
      profile = BackupCompressionProfile.ORIGINAL,
    )

    assertEquals(BackupCompressionProfile.ORIGINAL, report.profile)
    assertEquals(1, report.processedCount)
    assertEquals(0, report.optimizedCount)
    assertEquals(1, report.retainedUnchangedCount)
    assertEquals(0L, report.spaceSavedBytes)

    val archivedBytes = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${photo.name}")
    assertArrayEquals(originalBytes, archivedBytes)
  }

  @Test
  fun balanced_profile_optimizes_suitable_high_res_photo() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val photo = createDetailedJpeg(File(attDir, "photo_hi.jpg"), 1920, 1440, quality = 98, seed = 202L)
    val originalBytes = photo.readBytes()

    val payload = buildPayload(listOf(makeLog("l1", listOf(photo.name))))
    val zipBytes = ByteArrayOutputStream()
    val report = BackupManager.writeZipBackup(
      context = context,
      outputStream = zipBytes,
      payload = payload,
      profile = BackupCompressionProfile.BALANCED,
    )

    assertEquals(1, report.processedCount)
    assertEquals(1, report.optimizedCount)
    assertTrue("Expected compressed bytes < original", report.finalImageBytes < originalBytes.size)
    assertTrue(report.reductionPercent >= 5.0)

    val archivedBytes = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${photo.name}")
    val decoded = BitmapFactory.decodeByteArray(archivedBytes, 0, archivedBytes.size)
    assertNotNull(decoded)
    assertTrue("Longest edge should be <= 1280px", maxOf(decoded!!.width, decoded.height) <= 1280)
    assertEquals(4, decoded.width * 3 / decoded.height) // preserves 4:3 aspect ratio (1280x960)
    decoded.recycle()
  }

  @Test
  fun compact_profile_produces_smaller_output_than_balanced() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val photo = createDetailedJpeg(File(attDir, "photo_cmp.jpg"), 2000, 1500, quality = 98, seed = 303L)

    val payload = buildPayload(listOf(makeLog("l1", listOf(photo.name))))
    val balancedZip = ByteArrayOutputStream()
    val balancedReport = BackupManager.writeZipBackup(
      context,
      balancedZip,
      payload,
      profile = BackupCompressionProfile.BALANCED,
    )

    val compactZip = ByteArrayOutputStream()
    val compactReport = BackupManager.writeZipBackup(
      context,
      compactZip,
      payload,
      profile = BackupCompressionProfile.COMPACT,
    )

    assertTrue(
      "Compact finalImageBytes (${compactReport.finalImageBytes}) should be < Balanced (${balancedReport.finalImageBytes})",
      compactReport.finalImageBytes < balancedReport.finalImageBytes,
    )
    assertTrue(compactZip.size() < balancedZip.size())

    val compactBytes = readZipEntryBytes(compactZip.toByteArray(), "attachments/${photo.name}")
    val decoded = BitmapFactory.decodeByteArray(compactBytes, 0, compactBytes.size)
    assertNotNull(decoded)
    assertTrue("Compact longest edge should be <= 1024px", maxOf(decoded!!.width, decoded.height) <= 1024)
    decoded.recycle()
  }

  @Test
  fun png_transparency_is_preserved_during_backup_compression() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val pngFile = createTransparentPng(File(attDir, "diagram_alpha.png"), 1600, 1000, seed = 424L)

    val payload = buildPayload(listOf(makeLog("l1", listOf(pngFile.name))))
    val zipBytes = ByteArrayOutputStream()
    BackupManager.writeZipBackup(
      context,
      zipBytes,
      payload,
      profile = BackupCompressionProfile.BALANCED,
    )

    val archivedBytes = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${pngFile.name}")
    assertEquals(BackupImageCompressor.detectImageFormat(pngFile), com.example.domain.DetectedImageFormat.PNG)
    assertTrue(
      "Compressed output must remain valid PNG",
      archivedBytes.size >= 8 && archivedBytes[0] == 0x89.toByte() && archivedBytes[1] == 0x50.toByte(),
    )
    val restored = BitmapFactory.decodeByteArray(archivedBytes, 0, archivedBytes.size)
    assertNotNull(restored)
    val topLeftAlpha = Color.alpha(restored!!.getPixel(5, 5))
    assertEquals("Transparent background pixel must stay transparent", 0, topLeftAlpha)
    val rectCenterX = restored.width / 2
    val rectCenterY = restored.height / 2
    assertTrue("Opaque shape pixels must stay visible", Color.alpha(restored.getPixel(rectCenterX, rectCenterY)) > 200)
    restored.recycle()
  }

  @Test
  fun webp_photo_optimizes_cleanly_and_remains_decodable() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val webpFile = File(attDir, "diagram_hi.webp")
    val bmp = Bitmap.createBitmap(1800, 1200, Bitmap.Config.ARGB_8888)
    val rand = Random(1212L)
    val row = IntArray(1800)
    for (y in 0 until 1200) {
      for (x in 0 until 1800) {
        row[x] = Color.rgb((x + rand.nextInt(90)) % 256, (y + rand.nextInt(90)) % 256, rand.nextInt(180))
      }
      bmp.setPixels(row, 0, 1800, 0, y, 1800, 1)
    }
    FileOutputStream(webpFile).use { fos ->
      bmp.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, fos)
    }
    bmp.recycle()

    val payload = buildPayload(listOf(makeLog("l1", listOf(webpFile.name))))
    val zipBytes = ByteArrayOutputStream()
    val report = BackupManager.writeZipBackup(
      context,
      zipBytes,
      payload,
      profile = BackupCompressionProfile.COMPACT,
    )

    assertEquals(1, report.processedCount)
    val archived = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${webpFile.name}")
    val restored = BitmapFactory.decodeByteArray(archived, 0, archived.size)
    assertNotNull(restored)
    assertTrue(maxOf(restored!!.width, restored.height) <= 1024)
    restored.recycle()
  }

  @Test
  fun exif_orientation_is_preserved_after_optimization() {
    val attDir = AttachmentManager.attachmentsDir(context)
    // Raw bitmap is landscape (1800x900) with distinct red top-half & blue bottom-half,
    // tagged EXIF ORIENTATION_ROTATE_90 so visually it is tall portrait (900x1800).
    val photo = File(attDir, "rotated_exif.jpg")
    val raw = Bitmap.createBitmap(1800, 900, Bitmap.Config.ARGB_8888)
    val rand = Random(404L)
    val pixels = IntArray(1800 * 900)
    for (y in 0 until 900) {
      for (x in 0 until 1800) {
        val noise = rand.nextInt(35)
        pixels[y * 1800 + x] = if (x < 900) {
          Color.rgb(210 - noise, 30 + noise, 30 + noise)
        } else {
          Color.rgb(30 + noise, 40 + noise, 210 - noise)
        }
      }
    }
    raw.setPixels(pixels, 0, 1800, 0, 0, 1800, 900)
    FileOutputStream(photo).use { raw.compress(Bitmap.CompressFormat.JPEG, 96, it) }
    raw.recycle()

    val exif = ExifInterface(photo.absolutePath)
    exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
    exif.saveAttributes()

    val payload = buildPayload(listOf(makeLog("l1", listOf(photo.name))))
    val zipBytes = ByteArrayOutputStream()
    BackupManager.writeZipBackup(
      context,
      zipBytes,
      payload,
      profile = BackupCompressionProfile.BALANCED,
    )

    val archivedBytes = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${photo.name}")
    val decoded = BitmapFactory.decodeByteArray(archivedBytes, 0, archivedBytes.size)
    assertNotNull(decoded)
    assertTrue(
      "Oriented image should be portrait (height > width), got ${decoded!!.width}x${decoded.height}",
      decoded.height > decoded.width,
    )
    assertTrue(maxOf(decoded.width, decoded.height) <= 1280)
    decoded.recycle()
  }

  @Test
  fun small_images_are_not_upscaled() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val small = createDetailedJpeg(File(attDir, "small_icon.jpg"), 320, 200, quality = 98, seed = 505L)

    val payload = buildPayload(listOf(makeLog("l1", listOf(small.name))))
    val zipBytes = ByteArrayOutputStream()
    BackupManager.writeZipBackup(
      context,
      zipBytes,
      payload,
      profile = BackupCompressionProfile.BALANCED,
    )

    val archivedBytes = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${small.name}")
    val decoded = BitmapFactory.decodeByteArray(archivedBytes, 0, archivedBytes.size)
    assertNotNull(decoded)
    assertTrue("Width must not exceed original 320, got ${decoded!!.width}", decoded.width <= 320)
    assertTrue("Height must not exceed original 200, got ${decoded.height}", decoded.height <= 200)
    decoded.recycle()
  }

  @Test
  fun compression_output_larger_than_original_is_rejected() {
    assertFalse(BackupImageCompressor.isMeaningfullySmaller(originalBytes = 1000L, candidateBytes = 1050L))
    assertFalse(BackupImageCompressor.isMeaningfullySmaller(originalBytes = 1000L, candidateBytes = 1000L))

    val attDir = AttachmentManager.attachmentsDir(context)
    // Solid small already-low-quality JPEG compresses bigger when re-encoded at higher/balanced quality
    val tinyPhoto = File(attDir, "already_tiny.jpg")
    val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(Color.rgb(120, 130, 140))
    FileOutputStream(tinyPhoto).use { bmp.compress(Bitmap.CompressFormat.JPEG, 25, it) }
    bmp.recycle()
    val origBytes = tinyPhoto.readBytes()

    val tempDir = File(context.cacheDir, "cmp_test_temp")
    val outcome = BackupImageCompressor.processImageForBackup(
      sourceFile = tinyPhoto,
      tempDir = tempDir,
      profile = BackupCompressionProfile.BALANCED,
    )

    assertFalse(outcome.wasOptimized)
    assertEquals(origBytes.size.toLong(), outcome.finalBytes)
    assertArrayEquals(origBytes, outcome.outputFile.readBytes())
    tempDir.deleteRecursively()
  }

  @Test
  fun compression_below_five_percent_threshold_retains_original() {
    assertFalse(BackupImageCompressor.isMeaningfullySmaller(1000L, 960L)) // 4.0% < 5%
    assertFalse(BackupImageCompressor.isMeaningfullySmaller(1000L, 951L)) // 4.9% < 5%
    assertTrue(BackupImageCompressor.isMeaningfullySmaller(1000L, 950L))  // 5.0% exact threshold
    assertTrue(BackupImageCompressor.isMeaningfullySmaller(1000L, 700L))  // 30.0%
  }

  @Test
  fun unsupported_image_is_included_unchanged_without_losing_attachment() {
    val attDir = AttachmentManager.attachmentsDir(context)
    // BMP magic header saved under .jpg extension -> unsupported by JPEG/PNG/WEBP detector
    val bmpHeaderBytes = byteArrayOf('B'.code.toByte(), 'M'.code.toByte(), 0x42, 0x00, 0x10, 0x20, 0x30)
    val unsupported = File(attDir, "legacy_scan.jpg").apply { writeBytes(bmpHeaderBytes) }

    val payload = buildPayload(listOf(makeLog("l1", listOf(unsupported.name))))
    val zipBytes = ByteArrayOutputStream()
    val report = BackupManager.writeZipBackup(
      context,
      zipBytes,
      payload,
      profile = BackupCompressionProfile.BALANCED,
    )

    assertEquals(1, report.processedCount)
    assertEquals(0, report.optimizedCount)
    assertEquals(1, report.retainedUnchangedCount)
    assertEquals(listOf(unsupported.name), report.unoptimizedNames)

    val archivedBytes = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${unsupported.name}")
    assertArrayEquals(bmpHeaderBytes, archivedBytes)
  }

  @Test
  fun corrupted_image_does_not_cause_backup_to_lose_valid_or_corrupted_attachments() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val validPhoto = createDetailedJpeg(File(attDir, "valid_photo.jpg"), 1800, 1200, quality = 98, seed = 606L)
    val corruptBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x00, 0x99.toByte(), 0x11)
    val corruptPhoto = File(attDir, "corrupt_photo.jpg").apply { writeBytes(corruptBytes) }

    val payload = buildPayload(
      listOf(
        makeLog("l1", listOf(validPhoto.name, corruptPhoto.name)),
      )
    )
    val zipBytes = ByteArrayOutputStream()
    val report = BackupManager.writeZipBackup(
      context,
      zipBytes,
      payload,
      profile = BackupCompressionProfile.BALANCED,
    )

    assertEquals(2, report.processedCount)
    assertEquals(1, report.optimizedCount)
    assertEquals(1, report.retainedUnchangedCount)
    assertTrue(corruptPhoto.name in report.unoptimizedNames)

    val archivedValid = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${validPhoto.name}")
    val archivedCorrupt = readZipEntryBytes(zipBytes.toByteArray(), "attachments/${corruptPhoto.name}")
    assertNotNull(BitmapFactory.decodeByteArray(archivedValid, 0, archivedValid.size))
    assertArrayEquals(corruptBytes, archivedCorrupt)
  }

  @Test
  fun older_existing_zip_backup_still_restores_cleanly() = runTest {
    val attDir = AttachmentManager.attachmentsDir(context)
    val oldPhotoBytes = createDetailedJpegBytes(900, 600, quality = 85, seed = 707L)
    val legacyV2Json = """
      {
        "schemaVersion": 2,
        "exportedAtEpochMs": 1730000000000,
        "workLogs": [
          {
            "id": "legacy-log-1",
            "rawText": "Legacy task @IT",
            "summary": "Legacy task",
            "dateKey": "2025-10-05",
            "monthKey": "2025-10",
            "department": "IT",
            "issueType": "ROUTINE",
            "status": "DONE",
            "effortSeconds": 900,
            "attachmentPaths": ["legacy_att.jpg"]
          }
        ],
        "people": [],
        "departments": [],
        "roles": []
      }
    """.trimIndent()

    val legacyZip = ByteArrayOutputStream().use { baos ->
      ZipOutputStream(baos).use { zos ->
        zos.putNextEntry(ZipEntry("backup.json"))
        zos.write(legacyV2Json.toByteArray())
        zos.closeEntry()
        zos.putNextEntry(ZipEntry("attachments/legacy_att.jpg"))
        zos.write(oldPhotoBytes)
        zos.closeEntry()
      }
      baos.toByteArray()
    }

    val parsed = BackupManager.parseFromStream(context, ByteArrayInputStream(legacyZip))
    assertEquals(2, parsed.schemaVersion)
    assertTrue(parsed.validation.isZipArchive)
    assertTrue(parsed.validation.missingAttachments.isEmpty())

    val res = repository.restoreBackup(context, parsed, replaceExisting = true)
    assertTrue(res.isSuccess)
    val restoredLogs = db.workLogDao().getAllOnce()
    assertEquals(1, restoredLogs.size)
    assertEquals(listOf("legacy_att.jpg"), restoredLogs.first().attachmentPaths)
    val restoredFile = File(attDir, "legacy_att.jpg")
    assertTrue(restoredFile.exists())
    assertArrayEquals(oldPhotoBytes, restoredFile.readBytes())
  }

  @Test
  fun originals_and_room_db_remain_completely_unchanged_after_backup() = runTest {
    val attDir = AttachmentManager.attachmentsDir(context)
    val photo1 = createDetailedJpeg(File(attDir, "orig_a.jpg"), 1800, 1200, quality = 98, seed = 808L)
    val photo2 = createDetailedJpeg(File(attDir, "orig_b.jpg"), 1600, 1200, quality = 96, seed = 809L)
    val hash1Before = sha256(photo1.readBytes())
    val hash2Before = sha256(photo2.readBytes())
    val len1Before = photo1.length()
    val len2Before = photo2.length()

    val log1 = makeLog("log-a", listOf(photo1.name), summary = "Server upgrade")
    val log2 = makeLog("log-b", listOf(photo2.name), summary = "Firewall audit")
    repository.addWorkLog(log1)
    repository.addWorkLog(log2)
    val dbLogsBefore = db.workLogDao().getAllOnce()

    val exported = repository.exportSnapshot()
    val zipOut = ByteArrayOutputStream()
    val report = BackupManager.writeZipBackup(
      context,
      zipOut,
      exported,
      profile = BackupCompressionProfile.COMPACT,
    )

    assertEquals(2, report.processedCount)
    assertEquals(2, report.optimizedCount)

    // Originals on disk must be byte-for-byte identical
    assertEquals(len1Before, photo1.length())
    assertEquals(len2Before, photo2.length())
    assertEquals(hash1Before, sha256(photo1.readBytes()))
    assertEquals(hash2Before, sha256(photo2.readBytes()))

    // Live Room DB rows must be identical
    val dbLogsAfter = db.workLogDao().getAllOnce()
    assertEquals(dbLogsBefore, dbLogsAfter)
  }

  @Test
  fun temporary_files_are_cleaned_after_success_and_failure() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val photo = createDetailedJpeg(File(attDir, "temp_clean.jpg"), 1700, 1200, quality = 97, seed = 909L)
    val payload = buildPayload(listOf(makeLog("l1", listOf(photo.name))))

    val destFile = File(context.cacheDir, "dest_ok.zip")
    BackupManager.exportZipToUri(
      context = context,
      uri = Uri.fromFile(destFile),
      payload = payload,
      profile = BackupCompressionProfile.BALANCED,
    )
    assertTrue(destFile.exists() && destFile.length() > 0L)
    assertFalse(BackupImageCompressor.tempCompressRoot(context).exists())
    assertTrue(listTempZipBuilds(context).isEmpty())
    destFile.delete()

    // Failure case (read-only / invalid URI triggers error after writing temp files)
    val badUri = Uri.parse("content://nonexistent.authority.test/invalid/backup.zip")
    val threw = runCatching {
      BackupManager.exportZipToUri(
        context = context,
        uri = badUri,
        payload = payload,
        profile = BackupCompressionProfile.BALANCED,
      )
    }.isFailure
    assertTrue(threw)
    assertFalse(BackupImageCompressor.tempCompressRoot(context).exists())
    assertTrue(listTempZipBuilds(context).isEmpty())
  }

  @Test
  fun cancellation_aborts_cleanly_and_removes_partial_files() {
    val attDir = AttachmentManager.attachmentsDir(context)
    val photo1 = createDetailedJpeg(File(attDir, "cancel_1.jpg"), 1600, 1200, quality = 95, seed = 1010L)
    val photo2 = createDetailedJpeg(File(attDir, "cancel_2.jpg"), 1600, 1200, quality = 95, seed = 1011L)
    val payload = buildPayload(listOf(makeLog("l1", listOf(photo1.name, photo2.name))))

    // Cancel after processing first image
    var processedCountObserved = 0
    val destFile = File(context.cacheDir, "cancelled_dest.zip").apply { delete() }
    var caughtCancellation = false
    try {
      BackupManager.exportZipToUri(
        context = context,
        uri = Uri.fromFile(destFile),
        payload = payload,
        profile = BackupCompressionProfile.BALANCED,
        onProgress = { done, _, _ -> processedCountObserved = done },
        isCancelled = { processedCountObserved >= 1 },
      )
    } catch (_: CancellationException) {
      caughtCancellation = true
    }

    assertTrue("Expected CancellationException when cancelled mid-backup", caughtCancellation)
    assertFalse("Incomplete destination ZIP must not remain after cancellation", destFile.exists())
    assertFalse(BackupImageCompressor.tempCompressRoot(context).exists())
    assertTrue(listTempZipBuilds(context).isEmpty())

    // Also verify exportZipToCacheFile deletes incomplete export file on cancellation
    var cacheCancelled = false
    val cacheFileName = "Cancelled_Share.zip"
    val cacheExportTarget = File(File(context.cacheDir, "exports"), cacheFileName)
    var seen2 = 0
    try {
      BackupManager.exportZipToCacheFile(
        context = context,
        fileName = cacheFileName,
        payload = payload,
        profile = BackupCompressionProfile.COMPACT,
        onProgress = { done, _, _ -> seen2 = done },
        isCancelled = { seen2 >= 1 },
      )
    } catch (_: CancellationException) {
      cacheCancelled = true
    }
    assertTrue(cacheCancelled)
    assertFalse("Incomplete share ZIP must be deleted on cancellation", cacheExportTarget.exists())
    assertTrue(listTempZipBuilds(context).isEmpty())
  }

  @Test
  fun realistic_end_to_end_multi_image_backup_compare_and_fresh_install_restore() = runTest {
    val attDir = AttachmentManager.attachmentsDir(context)
    val serverPhoto = createDetailedJpeg(File(attDir, "rack_repair.jpg"), 2048, 1536, quality = 98, seed = 1111L)
    val upsPhoto = createDetailedJpeg(File(attDir, "ups_battery.jpg"), 1800, 1200, quality = 97, seed = 1112L)
    val diagramPng = createTransparentPng(File(attDir, "vlan_map.png"), 1500, 900, seed = 1114L)
    val smallThumb = createDetailedJpeg(File(attDir, "serial_tag.jpg"), 300, 220, quality = 96, seed = 1113L)

    repository.addDepartment(DepartmentItem(id = "d-it", name = "IT", description = "Infrastructure"))
    repository.addRole(RoleItem(id = "r-sys", name = "SysAdmin"))
    repository.addColleague(
      Colleague(
        id = "p-karim",
        name = "Karim",
        mentionKey = "KARIM",
        roles = listOf("SysAdmin"),
        department = "IT",
      )
    )
    val log1 = makeLog("e2e-1", listOf(serverPhoto.name, diagramPng.name), summary = "Core switch rack repair")
    val log2 = makeLog("e2e-2", listOf(upsPhoto.name, smallThumb.name), summary = "Replaced 3 UPS batteries")
    repository.addWorkLog(log1)
    repository.addWorkLog(log2)

    val snapshot = repository.exportSnapshot().copy(
      settings = BackupSettingsPayload(
        languageCode = "en",
        githubUsername = "itcoolstuff",
        backupCompressionProfile = BackupCompressionProfile.BALANCED.code,
      )
    )

    // 1. Export Original, Balanced, and Compact ZIP backups and compare real sizes
    val (originalFile, originalReport) = BackupManager.exportZipToCacheFile(
      context, "e2e_original.zip", snapshot, BackupCompressionProfile.ORIGINAL
    )
    val (balancedFile, balancedReport) = BackupManager.exportZipToCacheFile(
      context, "e2e_balanced.zip", snapshot, BackupCompressionProfile.BALANCED
    )
    val (compactFile, compactReport) = BackupManager.exportZipToCacheFile(
      context, "e2e_compact.zip", snapshot, BackupCompressionProfile.COMPACT
    )

    assertEquals(4, originalReport.processedCount)
    assertEquals(4, balancedReport.processedCount)
    assertEquals(4, compactReport.processedCount)
    assertTrue("Balanced ZIP (${balancedFile.length()}) < Original ZIP (${originalFile.length()})", balancedFile.length() < originalFile.length())
    assertTrue("Compact ZIP (${compactFile.length()}) < Balanced ZIP (${balancedFile.length()})", compactFile.length() < balancedFile.length())

    // 2. Simulate fresh install: wipe DB and delete all attachment files
    db.close()
    attDir.deleteRecursively()
    assertFalse(serverPhoto.exists())
    assertFalse(diagramPng.exists())

    val freshDb = Room.inMemoryDatabaseBuilder(context, PhifaDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val freshRepo = WorkLogRepository(freshDb)

    // 3. Restore Compact ZIP backup onto fresh database
    val parsedCompact = BackupManager.parseFromUri(context, Uri.fromFile(compactFile))
    assertTrue(parsedCompact.validation.isZipArchive)
    assertTrue(parsedCompact.validation.missingAttachments.isEmpty())
    assertEquals("balanced", parsedCompact.settings?.backupCompressionProfile)
    assertEquals(4, parsedCompact.stagedAttachments.size)

    val restoreRes = freshRepo.restoreBackup(context, parsedCompact, replaceExisting = true)
    assertTrue(restoreRes.isSuccess)

    val restoredLogs = freshDb.workLogDao().getAllOnce().sortedBy { it.id }
    assertEquals(2, restoredLogs.size)
    assertEquals(listOf(serverPhoto.name, diagramPng.name), restoredLogs[0].attachmentPaths)
    assertEquals(listOf(upsPhoto.name, smallThumb.name), restoredLogs[1].attachmentPaths)
    assertEquals(1, freshDb.colleagueDao().getAllOnce().size)
    assertEquals(1, freshDb.departmentDao().getAllOnce().size)
    assertEquals(1, freshDb.roleDao().getAllOnce().size)

    // Verify every single restored attachment exists on disk, is non-empty, and decodes cleanly
    listOf(serverPhoto.name, upsPhoto.name, diagramPng.name, smallThumb.name).forEach { name ->
      val restoredFile = File(AttachmentManager.attachmentsDir(context), name)
      assertTrue("Restored attachment $name missing", restoredFile.exists() && restoredFile.length() > 0L)
      val bmp = BitmapFactory.decodeFile(restoredFile.absolutePath)
      assertNotNull("Restored attachment $name failed to decode", bmp)
      if (name == diagramPng.name) {
        assertEquals(0, Color.alpha(bmp!!.getPixel(5, 5)))
        assertEquals(255, Color.alpha(bmp.getPixel(bmp.width / 2, bmp.height / 2)))
      }
      if (name == smallThumb.name) {
        assertTrue("Small attachment must not have been enlarged", bmp!!.width <= 300 && bmp.height <= 220)
      } else {
        assertTrue("Compact restored image must be <= 1024px", maxOf(bmp!!.width, bmp.height) <= 1024)
      }
      bmp.recycle()
    }

    // 4. Also verify restoring Balanced ZIP replaces cleanly and decodes up to 1280px
    val parsedBalanced = BackupManager.parseFromUri(context, Uri.fromFile(balancedFile))
    val balancedRestore = freshRepo.restoreBackup(context, parsedBalanced, replaceExisting = true)
    assertTrue(balancedRestore.isSuccess)
    val balancedServerBmp = BitmapFactory.decodeFile(
      File(AttachmentManager.attachmentsDir(context), serverPhoto.name).absolutePath
    )
    assertNotNull(balancedServerBmp)
    assertTrue(maxOf(balancedServerBmp!!.width, balancedServerBmp.height) <= 1280)
    balancedServerBmp.recycle()

    freshDb.close()
  }

  @Test
  fun compression_profile_preference_persists_and_restores_safely() = runTest {
    val prefs = AppPreferences(context)
    assertEquals(BackupCompressionProfile.BALANCED, prefs.settingsFlow.first().backupCompressionProfile)

    prefs.setBackupCompressionProfile(BackupCompressionProfile.COMPACT)
    assertEquals(BackupCompressionProfile.COMPACT, prefs.settingsFlow.first().backupCompressionProfile)

    prefs.applyRestoredParameters(
      languageCode = "fr",
      savedFolderUri = null,
      savedFolderLabel = null,
      githubUsername = "itcoolstuff",
      backupCompressionProfile = "original",
    )
    assertEquals(BackupCompressionProfile.ORIGINAL, prefs.settingsFlow.first().backupCompressionProfile)
  }

  private fun createTransparentPng(
    destFile: File,
    width: Int,
    height: Int,
    seed: Long,
  ): File {
    destFile.parentFile?.mkdirs()
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val rand = Random(seed)
    val row = IntArray(width)
    val marginX = width / 5
    val marginY = height / 5
    for (y in 0 until height) {
      for (x in 0 until width) {
        row[x] = if (x >= marginX && x < width - marginX && y >= marginY && y < height - marginY) {
          Color.argb(
            255,
            (20 + rand.nextInt(120)),
            (100 + rand.nextInt(120)),
            (160 + rand.nextInt(90)),
          )
        } else {
          Color.TRANSPARENT
        }
      }
      bmp.setPixels(row, 0, width, 0, y, width, 1)
    }
    FileOutputStream(destFile).use { fos ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
    }
    bmp.recycle()
    return destFile
  }

  private fun createDetailedJpeg(
    destFile: File,
    width: Int,
    height: Int,
    quality: Int,
    seed: Long,
  ): File {
    destFile.parentFile?.mkdirs()
    destFile.writeBytes(createDetailedJpegBytes(width, height, quality, seed))
    return destFile
  }

  private fun createDetailedJpegBytes(
    width: Int,
    height: Int,
    quality: Int,
    seed: Long,
  ): ByteArray {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val rand = Random(seed)
    val row = IntArray(width)
    for (y in 0 until height) {
      for (x in 0 until width) {
        val noise = rand.nextInt(96)
        val r = ((x * 255) / width + noise).coerceIn(0, 255)
        val g = ((y * 255) / height + rand.nextInt(64)).coerceIn(0, 255)
        val b = (((x + y) % 180) + rand.nextInt(75)).coerceIn(0, 255)
        row[x] = Color.rgb(r, g, b)
      }
      bmp.setPixels(row, 0, width, 0, y, width, 1)
    }
    return ByteArrayOutputStream().use { out ->
      bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
      bmp.recycle()
      out.toByteArray()
    }
  }

  private fun makeLog(
    id: String,
    attachments: List<String>,
    summary: String = "Work entry $id",
  ): WorkLog {
    return WorkLog(
      id = id,
      rawText = "$summary @IT /routine",
      summary = summary,
      dateKey = "2026-12-10",
      monthKey = "2026-12",
      department = "IT",
      issueType = IssueType.ROUTINE.name,
      peopleTags = listOf("Karim"),
      status = WorkStatus.DONE.name,
      effortMinutes = 25L,
      effortSeconds = 1500L,
      attachmentPaths = attachments,
    )
  }

  private fun buildPayload(logs: List<WorkLog>): BackupPayload {
    return BackupPayload(
      schemaVersion = BackupManager.CURRENT_SCHEMA_VERSION,
      exportedAtEpochMs = 1765000000000L,
      workLogs = logs,
      people = emptyList(),
      departments = emptyList(),
      roles = emptyList(),
      templates = emptyList(),
      settings = BackupSettingsPayload(languageCode = "en"),
    )
  }

  private fun readZipEntryBytes(zipBytes: ByteArray, entryName: String): ByteArray {
    ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
      while (true) {
        val entry = zis.nextEntry ?: break
        if (entry.name == entryName) {
          return zis.readBytes()
        }
        zis.closeEntry()
      }
    }
    error("Entry '$entryName' not found in ZIP archive.")
  }

  private fun listTempZipBuilds(context: Context): List<File> {
    return context.cacheDir.listFiles()?.filter {
      it.name.startsWith("backup_zip_build_") && it.name.endsWith(".zip")
    } ?: emptyList()
  }

  private fun sha256(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }
}
