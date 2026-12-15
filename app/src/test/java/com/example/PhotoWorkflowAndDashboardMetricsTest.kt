package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.domain.AttachmentManager
import com.example.domain.DashboardAnalytics
import com.example.model.Colleague
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.WorkLog
import com.example.model.WorkStatus
import com.example.ui.DashboardTimeframe
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhotoWorkflowAndDashboardMetricsTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    AttachmentManager.attachmentsDir(context).deleteRecursively()
    AttachmentManager.cleanupStaleTempFiles(context)
  }

  @After
  fun tearDown() {
    AttachmentManager.attachmentsDir(context).deleteRecursively()
    AttachmentManager.cleanupStaleTempFiles(context)
  }

  private fun createTestImageFile(name: String, width: Int = 1600, height: Int = 900, color: Int = Color.BLUE): File {
    val file = File(context.cacheDir, name)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(color)
    FileOutputStream(file).use { out ->
      bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
    }
    bmp.recycle()
    return file
  }

  @Test
  fun camera_temp_creation_import_and_cleanup_work_safely() {
    val camTemp = AttachmentManager.createCameraTempFile(context)
    assertTrue(camTemp.parentFile?.name == "camera_temp")
    val captureUri = AttachmentManager.createCameraCaptureUri(context, camTemp)
    assertEquals("content", captureUri.scheme)
    assertTrue(captureUri.authority?.endsWith(".fileprovider") == true)

    // Write valid camera output into temp file
    val srcBmp = Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
    FileOutputStream(camTemp).use { out -> srcBmp.compress(Bitmap.CompressFormat.JPEG, 95, out) }
    srcBmp.recycle()

    val savedName = AttachmentManager.compressAndSaveCameraFile(context, camTemp)
    assertNotNull(savedName)
    assertFalse(camTemp.exists()) // Temp file removed after import
    assertTrue(AttachmentManager.isAttachmentReadable(context, savedName!!))
    val decoded = AttachmentManager.decodeScaledBitmap(AttachmentManager.resolveFile(context, savedName), maxEdgePx = 2000)
    assertNotNull(decoded)
    assertTrue(maxOf(decoded!!.width, decoded.height) <= 1280)
    decoded.recycle()
  }

  @Test
  fun camera_cancellation_with_empty_or_missing_file_cleans_up_without_creating_attachment() {
    val emptyCamTemp = AttachmentManager.createCameraTempFile(context).apply { writeBytes(byteArrayOf()) }
    assertTrue(emptyCamTemp.exists())

    val savedName = AttachmentManager.compressAndSaveCameraFile(context, emptyCamTemp)
    assertNull(savedName)
    assertFalse(emptyCamTemp.exists())
    assertTrue(AttachmentManager.attachmentsDir(context).listFiles()?.isEmpty() ?: true)
  }

  @Test
  fun sequential_multi_photo_import_enforces_capacity_keeps_partial_successes_and_reports_progress() {
    val valid1 = Uri.fromFile(createTestImageFile("pick_1.jpg", color = Color.RED))
    val corrupt = Uri.fromFile(File(context.cacheDir, "missing_or_unreadable.jpg"))
    val valid2 = Uri.fromFile(createTestImageFile("pick_2.jpg", color = Color.YELLOW))
    val valid3 = Uri.fromFile(createTestImageFile("pick_3.jpg", color = Color.CYAN))

    val progressEvents = mutableListOf<Pair<Int, Int>>()
    val batch1 = AttachmentManager.compressAndSaveUrisSequentially(
      context = context,
      uris = listOf(valid1, corrupt, valid2),
      remainingCapacity = 6,
      onProgress = { done, total -> progressEvents.add(done to total) },
    )

    assertEquals(3, batch1.attemptedCount)
    assertEquals(2, batch1.importedFileNames.size)
    assertEquals(1, batch1.failedCount)
    assertEquals(0, batch1.skippedOverLimitCount)
    assertTrue(progressEvents.contains(0 to 3))
    assertTrue(progressEvents.last() == (3 to 3))
    batch1.importedFileNames.forEach { fileName ->
      assertTrue(AttachmentManager.isAttachmentReadable(context, fileName))
    }

    // Subsequent pick when 4 of 6 slots are already filled -> remaining = 2
    val extra = AttachmentManager.compressAndSaveUrisSequentially(
      context = context,
      uris = listOf(valid1, valid2, valid3),
      remainingCapacity = 2,
    )
    assertEquals(2, extra.attemptedCount)
    assertEquals(2, extra.importedFileNames.size)
    assertEquals(1, extra.skippedOverLimitCount)

    // Zero capacity rejects further additions
    val atCap = AttachmentManager.compressAndSaveUrisSequentially(
      context = context,
      uris = listOf(valid1),
      remainingCapacity = 0,
    )
    assertEquals(0, atCap.attemptedCount)
    assertTrue(atCap.importedFileNames.isEmpty())
    assertEquals(1, atCap.skippedOverLimitCount)
  }

  @Test
  fun dashboard_today_metrics_effort_and_timeline_timestamps_are_accurate_and_never_fabricated() {
    val today = LocalDate.of(2026, 12, 16) // Wednesday
    val zone = ZoneId.of("UTC")
    val morningEpoch = LocalDateTime.of(today, LocalTime.of(8, 45)).atZone(zone).toInstant().toEpochMilli()
    val afternoonEpoch = LocalDateTime.of(today, LocalTime.of(14, 20)).atZone(zone).toInstant().toEpochMilli()
    val syntheticImportEpoch = LocalDateTime.of(today, LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli()

    val logs = listOf(
      WorkLog(
        id = "log_afternoon",
        summary = "Fixed POS printer in Showroom",
        dateKey = "2026-12-16",
        monthKey = "2026-12",
        department = "SHOWROOM",
        issueType = IssueType.ROUTINE.name,
        peopleTags = listOf("KARIM"),
        status = WorkStatus.DONE.name,
        effortSeconds = 1800L, // 30mn
        attachmentPaths = listOf("att_1.jpg"),
        source = LogSource.CHAT.name,
        createdAtEpochMs = afternoonEpoch,
      ),
      WorkLog(
        id = "log_morning",
        summary = "Replaced core UPS battery",
        dateKey = "2026-12-16",
        monthKey = "2026-12",
        department = "IT",
        issueType = IssueType.REAL_EMERGENCY.name,
        peopleTags = listOf("NADIA"),
        status = WorkStatus.IN_PROGRESS.name,
        effortSeconds = 2700L, // 45mn
        attachmentPaths = listOf("att_2.jpg", "att_3.jpg"),
        source = LogSource.CHAT.name,
        createdAtEpochMs = morningEpoch,
      ),
      WorkLog(
        id = "log_imported",
        summary = "Imported spreadsheet check",
        dateKey = "2026-12-16",
        monthKey = "2026-12",
        department = "FINANCE",
        issueType = IssueType.ROUTINE.name,
        status = WorkStatus.WAITING.name,
        effortSeconds = 0L,
        source = LogSource.IMPORT.name,
        createdAtEpochMs = syntheticImportEpoch,
      ),
      WorkLog(
        id = "log_yesterday",
        summary = "Switch firmware patch",
        dateKey = "2026-12-15",
        monthKey = "2026-12",
        department = "IT",
        issueType = IssueType.PROJECT.name,
        status = WorkStatus.DONE.name,
        effortSeconds = 3600L,
        source = LogSource.CHAT.name,
        createdAtEpochMs = LocalDateTime.of(today.minusDays(1), LocalTime.of(11, 10))
          .atZone(zone).toInstant().toEpochMilli(),
      ),
    )

    val metrics = DashboardAnalytics.computeMetrics(
      allLogs = logs,
      people = listOf(Colleague(id = "c1", name = "Nadia", mentionKey = "NADIA", roles = listOf("Finance Officer"), department = "FINANCE")),
      timeframe = DashboardTimeframe.WEEK,
      today = today,
      locale = Locale.ENGLISH,
      zoneId = zone,
    )

    // Today's At a Glance assertions
    assertEquals(3, metrics.todaySummary.logCount)
    assertEquals(4500L, metrics.todaySummary.totalEffortSeconds) // 30mn + 45mn = 1h 15mn
    assertEquals(1, metrics.todaySummary.completedCount)
    assertEquals(2, metrics.todaySummary.pendingCount)
    assertEquals(1, metrics.todaySummary.inProgressCount)
    assertEquals(1, metrics.todaySummary.waitingCount)
    assertEquals(1, metrics.todaySummary.emergencyCount)
    assertEquals(2, metrics.todaySummary.routineCount)
    assertEquals(2, metrics.todaySummary.photoEvidenceLogCount)

    // Timeline chronological & timestamp honesty assertions
    val todayTimeline = metrics.timelineEntries.filter { it.isToday }
    assertEquals(listOf("log_morning", "log_afternoon", "log_imported"), todayTimeline.map { it.logId })
    assertEquals("08:45", todayTimeline[0].timeLabel)
    assertEquals("14:20", todayTimeline[1].timeLabel)
    assertNull(todayTimeline[2].timeLabel) // Imported log must NOT present synthetic 09:00 timestamp

    // Personal workload insights assertions
    assertEquals(2, metrics.productivityInsights.activeDaysCount)
    assertEquals(2.0, metrics.productivityInsights.avgLogsPerActiveDay, 0.01)
    assertEquals("Wednesday", metrics.productivityInsights.mostActiveWeekday)
    assertEquals("IT", metrics.productivityInsights.mostSupportedDepartment)
    assertEquals(IssueType.ROUTINE, metrics.productivityInsights.mostCommonCategory)
    assertEquals(2, metrics.productivityInsights.completedCount)
    assertEquals(2, metrics.productivityInsights.pendingCount)
    assertEquals(50, metrics.productivityInsights.completionRatePercent)
  }

  @Test
  fun dashboard_period_comparisons_handle_zero_baselines_safely_and_build_complete_report() {
    val today = LocalDate.of(2026, 12, 16)
    val zone = ZoneId.of("UTC")
    val logsThisWeekOnly = listOf(
      WorkLog(
        id = "w1",
        summary = "Resolved ERP sync lock",
        dateKey = "2026-12-14",
        monthKey = "2026-12",
        department = "FINANCE",
        issueType = IssueType.REAL_EMERGENCY.name,
        peopleTags = listOf("NADIA"),
        status = WorkStatus.DONE.name,
        effortSeconds = 1800L,
        source = LogSource.CHAT.name,
        createdAtEpochMs = LocalDateTime.of(2026, 12, 14, 10, 0).atZone(zone).toInstant().toEpochMilli(),
      ),
      WorkLog(
        id = "w2",
        summary = "Configured finance scanner",
        dateKey = "2026-12-15",
        monthKey = "2026-12",
        department = "FINANCE",
        issueType = IssueType.ROUTINE.name,
        peopleTags = listOf("NADIA"),
        status = WorkStatus.IN_PROGRESS.name,
        effortSeconds = 900L,
        source = LogSource.CHAT.name,
        createdAtEpochMs = LocalDateTime.of(2026, 12, 15, 11, 0).atZone(zone).toInstant().toEpochMilli(),
      ),
    )

    val weekMetrics = DashboardAnalytics.computeMetrics(
      allLogs = logsThisWeekOnly,
      people = emptyList(),
      timeframe = DashboardTimeframe.WEEK,
      today = today,
      zoneId = zone,
    )

    // Previous week is 0 -> zero-safe comparisons return null percentChange instead of dividing by zero
    assertTrue(weekMetrics.periodComparison.hasComparison)
    assertEquals(2L, weekMetrics.periodComparison.volume.currentValue)
    assertEquals(0L, weekMetrics.periodComparison.volume.previousValue)
    assertEquals(2L, weekMetrics.periodComparison.volume.delta)
    assertNull(weekMetrics.periodComparison.volume.percentChange)
    assertNull(weekMetrics.periodComparison.effortSeconds.percentChange)
    assertNull(weekMetrics.periodComparison.completedTasks.percentChange)
    assertNull(weekMetrics.periodComparison.emergencies.percentChange)

    // IT Ops pulse detects recurring dept & requester cleanly
    assertEquals(listOf("FINANCE"), weekMetrics.opsPulse.recurringDepartments.map { it.department })
    assertEquals(listOf("NADIA"), weekMetrics.opsPulse.recurringRequesters.map { it.name })

    // All 10 executive summary sections present with real data
    val report = weekMetrics.bossReportText
    assertTrue(report.contains("1. Period:"))
    assertTrue(report.contains("2. Total Work Logs: 2"))
    assertTrue(report.contains("3. Total Recorded Effort: 45mn"))
    assertTrue(report.contains("4. Completion Status: Done 1 | Pending 1"))
    assertTrue(report.contains("5. Emergency Interventions: 1 total (Real: 1 | Manufactured: 0)"))
    assertTrue(report.contains("6. Departments Supported: FINANCE (2)"))
    assertTrue(report.contains("7. Main Issue Categories:"))
    assertTrue(report.contains("8. Key Highlights:"))
    assertTrue(report.contains("Resolved ERP sync lock"))
    assertTrue(report.contains("9. Outstanding / Pending Tasks:"))
    assertTrue(report.contains("Configured finance scanner"))
    assertTrue(report.contains("10. Period Change vs. previous week:"))
    assertFalse(report.contains("Infinity"))
    assertFalse(report.contains("NaN"))

    // ALL timeframe disables comparison
    val allMetrics = DashboardAnalytics.computeMetrics(
      allLogs = logsThisWeekOnly,
      people = emptyList(),
      timeframe = DashboardTimeframe.ALL,
      today = today,
      zoneId = zone,
    )
    assertFalse(allMetrics.periodComparison.hasComparison)

    // Non-zero previous period produces exact rounded percentage
    val withPrevWeek = logsThisWeekOnly + listOf(
      WorkLog(
        id = "prev1",
        summary = "Previous audit",
        dateKey = "2026-12-08",
        monthKey = "2026-12",
        department = "IT",
        issueType = IssueType.ROUTINE.name,
        status = WorkStatus.DONE.name,
        effortSeconds = 900L,
      )
    )
    val compared = DashboardAnalytics.computeMetrics(
      allLogs = withPrevWeek,
      people = emptyList(),
      timeframe = DashboardTimeframe.WEEK,
      today = today,
      zoneId = zone,
    )
    assertEquals(100, compared.periodComparison.volume.percentChange) // 2 vs 1 -> +100%
    assertEquals(200, compared.periodComparison.effortSeconds.percentChange) // 2700s vs 900s -> +200%
  }

  @Test
  fun app_strings_objects_initialize_and_resolve_cleanly() {
    val en = com.example.ui.i18n.stringsFor(com.example.data.local.AppLanguage.ENGLISH)
    val fr = com.example.ui.i18n.stringsFor(com.example.data.local.AppLanguage.FRENCH)
    assertEquals("Take Photo", en.takePhotoBtn)
    assertEquals("Prendre photo", fr.takePhotoBtn)
    assertTrue(en.dashTodayTitle.isNotBlank())
    assertTrue(fr.dashTodayTitle.isNotBlank())
    assertTrue(en.photosImportingLabel(2, 3).contains("2"))
    assertTrue(fr.photosAddedSuccess(2, 3).contains("2"))
    assertTrue(en.maxPhotosReachedMsg(6).contains("6"))
  }
}

