package com.example.domain

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.model.IssueType
import com.example.model.WorkLog
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object PdfExporter {

  private const val PAGE_WIDTH = 595
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 40f
  private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)

  fun suggestPdfFileName(anchor: LocalDate, period: ExportPeriod): String {
    return when (period) {
      ExportPeriod.WEEK_MON_SAT -> DocxManager.suggestWeeklyFileName(anchor).replace(".docx", ".pdf")
      ExportPeriod.FULL_MONTH -> DocxManager.suggestMonthlyFileName(YearMonth.from(anchor)).replace(".docx", ".pdf")
    }
  }

  fun exportToCacheFile(
    context: Context,
    fileName: String,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    userEmail: String?,
  ): File {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(exportDir, fileName)
    FileOutputStream(outFile).use { fos ->
      writePdf(fos, logs, anchor, period, userEmail)
    }
    return outFile
  }

  fun exportToUri(
    context: Context,
    uri: Uri,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    userEmail: String?,
  ) {
    context.contentResolver.openOutputStream(uri)?.use { os ->
      writePdf(os, logs, anchor, period, userEmail)
    } ?: error("Unable to open PDF destination for writing.")
  }

  private fun writePdf(
    outputStream: OutputStream,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    userEmail: String?,
  ) {
    val pdf = PdfDocument()
    try {
      var pageNumber = 1
      var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
      var canvas = page.canvas
      var y = MARGIN

      val headerBgPaint = Paint().apply { color = Color.rgb(15, 23, 42) }
      val titlePaint = Paint().apply {
        color = Color.WHITE
        textSize = 17f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val subHeaderPaint = Paint().apply {
        color = Color.rgb(148, 163, 184)
        textSize = 10f
        isAntiAlias = true
      }
      val sectionPaint = Paint().apply {
        color = Color.rgb(29, 78, 216)
        textSize = 12f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val dayHeaderPaint = Paint().apply {
        color = Color.rgb(15, 23, 42)
        textSize = 11.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val bodyBoldPaint = Paint().apply {
        color = Color.rgb(30, 41, 59)
        textSize = 10f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val bodyPaint = Paint().apply {
        color = Color.rgb(51, 65, 85)
        textSize = 9.5f
        isAntiAlias = true
      }
      val metaPaint = Paint().apply {
        color = Color.rgb(100, 116, 139)
        textSize = 8.5f
        isAntiAlias = true
      }
      val dividerPaint = Paint().apply {
        color = Color.rgb(226, 232, 240)
        strokeWidth = 1f
      }
      val summaryBoxPaint = Paint().apply {
        color = Color.rgb(241, 245, 249)
      }

      fun startNewPage() {
        pdf.finishPage(page)
        pageNumber++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        canvas = page.canvas
        y = MARGIN
      }

      fun ensureSpace(neededHeight: Float) {
        if (y + neededHeight > PAGE_HEIGHT - MARGIN) {
          startNewPage()
        }
      }

      // Header Banner
      val (mon, sat) = DocxManager.weekBoundsMonToSat(anchor)
      val periodLabel = when (period) {
        ExportPeriod.WEEK_MON_SAT ->
          "Week (Mon–Sat): ${mon.format(DateTimeFormatter.ISO_LOCAL_DATE)} to ${sat.format(DateTimeFormatter.ISO_LOCAL_DATE)}"
        ExportPeriod.FULL_MONTH ->
          "Month: ${anchor.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${anchor.year}"
      }
      canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 66f, 8f, 8f, headerBgPaint)
      canvas.drawText("PHIFA IT OPERATIONS LOG — dipcoparts.sa", MARGIN + 14f, y + 26f, titlePaint)
      canvas.drawText(
        "$periodLabel   |   Folder: ${DocxManager.suggestMonthFolderName(anchor)}",
        MARGIN + 14f,
        y + 42f,
        subHeaderPaint,
      )
      canvas.drawText(
        "Prepared by: ${userEmail ?: "IT Operations"}   |   Exported: ${LocalDate.now()}",
        MARGIN + 14f,
        y + 56f,
        subHeaderPaint,
      )
      y += 82f

      // Executive Summary Box
      val totalMinutes = logs.sumOf { it.effortMinutes }
      val totalHours = String.format(Locale.US, "%.1f", totalMinutes / 60.0)
      val realCount = logs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
      val mfgCount = logs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }
      val deptSummary = logs.groupingBy { it.department }.eachCount()
        .entries.sortedByDescending { it.value }
        .take(5)
        .joinToString("  |  ") { "${it.key}: ${it.value}" }
        .ifEmpty { "None" }

      canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 70f, 6f, 6f, summaryBoxPaint)
      canvas.drawText("EXECUTIVE SUMMARY", MARGIN + 12f, y + 18f, sectionPaint)
      canvas.drawText(
        "Tasks: ${logs.size}   •   Effort: $totalHours hrs ($totalMinutes min)   •   Real Emergencies: $realCount   •   Manufactured: $mfgCount",
        MARGIN + 12f,
        y + 36f,
        bodyBoldPaint,
      )
      canvas.drawText("Top Departments: $deptSummary", MARGIN + 12f, y + 54f, bodyPaint)
      y += 86f

      if (logs.isEmpty()) {
        canvas.drawText("No work log entries recorded for this period.", MARGIN, y + 16f, bodyPaint)
      } else {
        val grouped = logs.groupBy { it.dateKey }.toSortedMap()
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

        for ((dateKey, dayLogs) in grouped) {
          ensureSpace(46f)
          val parsedDate = runCatching { LocalDate.parse(dateKey) }.getOrNull()
          val dayHeading = if (parsedDate != null) {
            "${parsedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, $dateKey (${dayLogs.size})"
          } else {
            "$dateKey (${dayLogs.size})"
          }

          canvas.drawText(dayHeading, MARGIN, y + 14f, dayHeaderPaint)
          y += 20f
          canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
          y += 10f

          for (entry in dayLogs) {
            val timeStr = Instant.ofEpochMilli(entry.createdAtEpochMs)
              .atZone(ZoneId.systemDefault())
              .toLocalTime()
              .format(timeFmt)
            val summaryLines = wrapText("[$timeStr] ${entry.summary}", bodyBoldPaint, CONTENT_WIDTH - 10f)
            val peopleStr = if (entry.peopleTags.isNotEmpty()) {
              "  |  People: ${entry.peopleTags.joinToString(", ") { "@$it" }}"
            } else ""
            val remStr = if (entry.reminderRequested) "  |  @SETREMINDER" else ""
            val metaText = "Dept: ${entry.department}  |  ${entry.issueTypeEnum.label}  |  ${entry.statusEnum.label}  |  ${entry.effortMinutes}m$peopleStr$remStr"
            val metaLines = wrapText(metaText, metaPaint, CONTENT_WIDTH - 16f)

            val blockHeight = (summaryLines.size * 13f) + (metaLines.size * 11f) + 10f
            ensureSpace(blockHeight)

            for (line in summaryLines) {
              canvas.drawText(line, MARGIN + 6f, y + 10f, bodyBoldPaint)
              y += 13f
            }
            for (line in metaLines) {
              canvas.drawText(line, MARGIN + 12f, y + 9f, metaPaint)
              y += 11f
            }
            y += 6f
          }
          y += 8f
        }
      }

      pdf.finishPage(page)
      pdf.writeTo(outputStream)
    } finally {
      pdf.close()
    }
  }

  private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    if (text.isBlank()) return listOf("")
    val words = text.split(Regex("\\s+"))
    val lines = mutableListOf<String>()
    var current = StringBuilder()

    for (word in words) {
      val candidate = if (current.isEmpty()) word else "$current $word"
      if (paint.measureText(candidate) <= maxWidth) {
        current = StringBuilder(candidate)
      } else {
        if (current.isNotEmpty()) {
          lines.add(current.toString())
        }
        current = StringBuilder(word)
      }
    }
    if (current.isNotEmpty()) lines.add(current.toString())
    return lines
  }
}
