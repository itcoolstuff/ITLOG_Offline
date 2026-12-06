package com.example.domain

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.model.IssueType
import com.example.model.WorkLog
import com.example.model.WorkStatus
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
  private const val MARGIN = 38f
  private const val FOOTER_HEIGHT = 28f
  private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)

  private val INK_PRIMARY = Color.rgb(15, 23, 42)
  private val INK_BODY = Color.rgb(30, 41, 59)
  private val INK_MUTED = Color.rgb(100, 116, 139)
  private val BORDER_LIGHT = Color.rgb(226, 232, 240)
  private val SURFACE_SUBTLE = Color.rgb(248, 250, 252)

  private val ACCENT_COBALT = Color.rgb(29, 78, 216)
  private val ACCENT_CRIMSON = Color.rgb(220, 38, 38)
  private val ACCENT_AMBER = Color.rgb(217, 119, 6)
  private val ACCENT_VIOLET = Color.rgb(109, 40, 217)
  private val ACCENT_EMERALD = Color.rgb(5, 150, 105)

  fun suggestPdfFileName(anchor: LocalDate, period: ExportPeriod, scope: ExportScope = ExportScope()): String {
    return when (period) {
      ExportPeriod.WEEK_MON_SAT -> DocxManager.suggestWeeklyFileName(anchor, scope).replace(".docx", ".pdf")
      ExportPeriod.FULL_MONTH -> DocxManager.suggestMonthlyFileName(YearMonth.from(anchor), scope).replace(".docx", ".pdf")
    }
  }

  fun exportToCacheFile(
    context: Context,
    fileName: String,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    userEmail: String?,
    scope: ExportScope = ExportScope(),
  ): File {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(exportDir, fileName)
    FileOutputStream(outFile).use { fos ->
      writePdf(context, fos, logs, anchor, period, userEmail, scope)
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
    scope: ExportScope = ExportScope(),
  ) {
    context.contentResolver.openOutputStream(uri)?.use { os ->
      writePdf(context, os, logs, anchor, period, userEmail, scope)
    } ?: error("Unable to open PDF destination for writing.")
  }

  private fun writePdf(
    context: Context,
    outputStream: OutputStream,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    userEmail: String?,
    scope: ExportScope,
  ) {
    val pdf = PdfDocument()
    try {
      val titlePaint = Paint().apply {
        color = INK_PRIMARY
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val subtitlePaint = Paint().apply {
        color = INK_MUTED
        textSize = 9.5f
        isAntiAlias = true
      }
      val sectionPaint = Paint().apply {
        color = ACCENT_COBALT
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.05f
        isAntiAlias = true
      }
      val kpiValPaint = Paint().apply {
        color = INK_PRIMARY
        textSize = 15f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val kpiLabelPaint = Paint().apply {
        color = INK_MUTED
        textSize = 8.5f
        isAntiAlias = true
      }
      val dayHeaderPaint = Paint().apply {
        color = INK_PRIMARY
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val bodyBoldPaint = Paint().apply {
        color = INK_PRIMARY
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val bodyPaint = Paint().apply {
        color = INK_BODY
        textSize = 9f
        isAntiAlias = true
      }
      val metaPaint = Paint().apply {
        color = INK_MUTED
        textSize = 8.2f
        isAntiAlias = true
      }
      val tableHeaderPaint = Paint().apply {
        color = INK_MUTED
        textSize = 8.2f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }
      val borderPaint = Paint().apply {
        color = BORDER_LIGHT
        strokeWidth = 0.9f
        style = Paint.Style.STROKE
      }
      val fillSubtlePaint = Paint().apply {
        color = SURFACE_SUBTLE
        style = Paint.Style.FILL
      }
      val accentBarPaint = Paint().apply {
        color = ACCENT_COBALT
        style = Paint.Style.FILL
      }
      val stripePaint = Paint().apply {
        style = Paint.Style.FILL
      }
      val badgeTextPaint = Paint().apply {
        textSize = 8.2f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }

      var pageNumber = 0
      lateinit var page: PdfDocument.Page
      lateinit var canvas: android.graphics.Canvas
      var y = MARGIN

      fun drawFooter() {
        val footerY = PAGE_HEIGHT - 22f
        canvas.drawLine(MARGIN, footerY - 12f, PAGE_WIDTH - MARGIN, footerY - 12f, borderPaint)
        canvas.drawText("Phifa Log  •  dipcoparts.sa", MARGIN, footerY, metaPaint)
        val pageStr = "Page $pageNumber"
        val w = metaPaint.measureText(pageStr)
        canvas.drawText(pageStr, PAGE_WIDTH - MARGIN - w, footerY, metaPaint)
      }

      fun startNewPage() {
        if (pageNumber > 0) {
          drawFooter()
          pdf.finishPage(page)
        }
        pageNumber++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        y = MARGIN
      }

      fun ensureSpace(neededHeight: Float) {
        if (y + neededHeight > PAGE_HEIGHT - MARGIN - FOOTER_HEIGHT) {
          startNewPage()
        }
      }

      fun drawDocumentHeader(periodTitle: String, periodSub: String) {
        canvas.drawRect(MARGIN, y, MARGIN + 3.5f, y + 40f, accentBarPaint)
        canvas.drawText("PHIFA IT OPERATIONS REPORT", MARGIN + 12f, y + 15f, titlePaint)
        canvas.drawText("dipcoparts.sa  •  $periodTitle", MARGIN + 12f, y + 30f, subtitlePaint)
        val rightDate = "Exported ${DocxManager.formatShortDate(LocalDate.now())}"
        val rw = subtitlePaint.measureText(rightDate)
        canvas.drawText(rightDate, PAGE_WIDTH - MARGIN - rw, y + 15f, subtitlePaint)
        val authorText = userEmail?.takeIf { it.isNotBlank() } ?: "IT Operations"
        val aw = metaPaint.measureText(authorText)
        canvas.drawText(authorText, PAGE_WIDTH - MARGIN - aw, y + 30f, metaPaint)
        y += 48f
        val subLine = if (scope.isFiltered) {
          val scopeStr = scope.describe()
          if (periodSub.isNotBlank()) "$periodSub  •  $scopeStr" else scopeStr
        } else periodSub
        if (subLine.isNotBlank()) {
          canvas.drawText(subLine, MARGIN, y + 6f, metaPaint)
          y += 14f
        }
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, borderPaint)
        y += 14f
      }

      fun drawKpiRow(periodLogs: List<WorkLog>) {
        val totalSec = periodLogs.sumOf { it.effectiveEffortSeconds }
        val effortDisplay = WorkLog.formatEffort(totalSec).ifEmpty { "0mn" }
        val realCount = periodLogs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
        val mfgCount = periodLogs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }

        val cardW = (CONTENT_WIDTH - 24f) / 4f
        val cardH = 44f
        val items = listOf(
          Triple("${periodLogs.size}", "TOTAL TASKS", INK_PRIMARY),
          Triple(effortDisplay, "LOGGED EFFORT", ACCENT_COBALT),
          Triple("$realCount", "REAL EMERG.", if (realCount > 0) ACCENT_CRIMSON else INK_PRIMARY),
          Triple("$mfgCount", "MANUFACTURED", if (mfgCount > 0) ACCENT_AMBER else INK_PRIMARY),
        )

        items.forEachIndexed { idx, (value, label, color) ->
          val x = MARGIN + idx * (cardW + 8f)
          canvas.drawRoundRect(x, y, x + cardW, y + cardH, 6f, 6f, fillSubtlePaint)
          canvas.drawRoundRect(x, y, x + cardW, y + cardH, 6f, 6f, borderPaint)
          kpiValPaint.color = color
          canvas.drawText(value, x + 10f, y + 21f, kpiValPaint)
          canvas.drawText(label, x + 10f, y + 35f, kpiLabelPaint)
        }
        kpiValPaint.color = INK_PRIMARY
        y += cardH + 16f
      }

      fun drawSectionLabel(title: String) {
        ensureSpace(26f)
        canvas.drawText(title.uppercase(), MARGIN, y + 10f, sectionPaint)
        y += 18f
      }

      fun drawDayAndEntries(dayLogsGroup: Map<String, List<WorkLog>>) {
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        for ((dateKey, dayLogs) in dayLogsGroup) {
          ensureSpace(42f)
          val parsedDate = runCatching { LocalDate.parse(dateKey) }.getOrNull()
          val dayHeading = if (parsedDate != null) {
            DocxManager.formatElegantDay(parsedDate)
          } else {
            dateKey
          }
          val countStr = "${dayLogs.size} ${if (dayLogs.size == 1) "entry" else "entries"}"

          canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 20f, fillSubtlePaint)
          canvas.drawLine(MARGIN, y + 20f, PAGE_WIDTH - MARGIN, y + 20f, borderPaint)
          canvas.drawText(dayHeading, MARGIN + 8f, y + 13.5f, dayHeaderPaint)
          val cw = metaPaint.measureText(countStr)
          canvas.drawText(countStr, PAGE_WIDTH - MARGIN - cw - 8f, y + 13.5f, metaPaint)
          y += 26f

          for (entry in dayLogs) {
            val timeStr = Instant.ofEpochMilli(entry.createdAtEpochMs)
              .atZone(ZoneId.systemDefault())
              .toLocalTime()
              .format(timeFmt)

            val issueColor = when (entry.issueTypeEnum) {
              IssueType.REAL_EMERGENCY -> ACCENT_CRIMSON
              IssueType.MANUFACTURED_EMERGENCY -> ACCENT_AMBER
              IssueType.PROJECT -> ACCENT_VIOLET
              IssueType.ROUTINE -> Color.TRANSPARENT
            }
            val issueLabelColor = when (entry.issueTypeEnum) {
              IssueType.REAL_EMERGENCY -> ACCENT_CRIMSON
              IssueType.MANUFACTURED_EMERGENCY -> ACCENT_AMBER
              IssueType.PROJECT -> ACCENT_VIOLET
              IssueType.ROUTINE -> INK_MUTED
            }
            val statusColor = when (entry.statusEnum) {
              WorkStatus.DONE -> ACCENT_EMERALD
              WorkStatus.IN_PROGRESS -> ACCENT_COBALT
              WorkStatus.WAITING -> ACCENT_AMBER
            }

            val summaryLines = wrapText("$timeStr  •  ${entry.summary}", bodyBoldPaint, CONTENT_WIDTH - 18f)
            val effortText = WorkLog.formatEffort(entry.effectiveEffortSeconds)
            val peopleStr = if (entry.peopleTags.isNotEmpty()) {
              "  •  ${entry.peopleTags.joinToString(", ") { "@$it" }}"
            } else ""
            val remStr = if (entry.reminderRequested) "  •  Reminder" else ""
            val detailParts = buildList {
              add(entry.department)
              if (effortText.isNotEmpty()) add(effortText)
            }.joinToString("  •  ") + peopleStr + remStr
            val detailLines = wrapText(detailParts, metaPaint, CONTENT_WIDTH - 18f)

            val thumbFiles = AttachmentManager.listExistingAttachmentFiles(context, entry.attachmentPaths).take(4)
            val thumbExtraH = if (thumbFiles.isNotEmpty()) 58f else 0f
            val blockHeight = (summaryLines.size * 13f) + 14f + (detailLines.size * 11f) + thumbExtraH + 10f
            ensureSpace(blockHeight)

            val blockTop = y
            for (line in summaryLines) {
              canvas.drawText(line, MARGIN + 10f, y + 10f, bodyBoldPaint)
              y += 13f
            }

            badgeTextPaint.color = issueLabelColor
            val typeText = entry.issueTypeEnum.shortLabel.uppercase()
            canvas.drawText(typeText, MARGIN + 10f, y + 10f, badgeTextPaint)
            val typeWidth = badgeTextPaint.measureText(typeText)

            canvas.drawText("  |  ", MARGIN + 10f + typeWidth, y + 10f, metaPaint)
            val sepWidth = metaPaint.measureText("  |  ")

            badgeTextPaint.color = statusColor
            val stText = entry.statusEnum.label
            canvas.drawText(stText, MARGIN + 10f + typeWidth + sepWidth, y + 10f, badgeTextPaint)
            y += 14f

            for (line in detailLines) {
              canvas.drawText(line, MARGIN + 10f, y + 9f, metaPaint)
              y += 11f
            }

            if (thumbFiles.isNotEmpty()) {
              y += 4f
              var tx = MARGIN + 10f
              val thumbSize = 48f
              thumbFiles.forEach { file ->
                val bmp = AttachmentManager.decodeScaledBitmap(file, 220)
                if (bmp != null) {
                  val ratio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                  val drawW = (thumbSize * ratio).coerceIn(36f, 82f)
                  val dest = RectF(tx, y, tx + drawW, y + thumbSize)
                  canvas.drawBitmap(bmp, null, dest, null)
                  canvas.drawRect(dest, borderPaint)
                  bmp.recycle()
                  tx += drawW + 6f
                }
              }
              y += thumbSize + 4f
            }

            if (issueColor != Color.TRANSPARENT) {
              stripePaint.color = issueColor
              canvas.drawRect(MARGIN + 1f, blockTop + 1f, MARGIN + 3.5f, y - 2f, stripePaint)
            }

            y += 4f
            canvas.drawLine(MARGIN + 10f, y, PAGE_WIDTH - MARGIN, y, borderPaint)
            y += 6f
          }
          y += 6f
        }
      }

      startNewPage()

      when (period) {
        ExportPeriod.WEEK_MON_SAT -> {
          val weekLabel = DocxManager.formatWeekRangeElegant(anchor)
          drawDocumentHeader(
            periodTitle = "Weekly Report ($weekLabel)",
            periodSub = "Monday to Saturday Operational Log",
          )
          drawKpiRow(logs)

          if (logs.isNotEmpty()) {
            val deptTop = logs.groupingBy { it.department }.eachCount()
              .entries.sortedByDescending { it.value }
              .take(5)
              .joinToString("  •  ") { "${it.key} (${it.value})" }
            canvas.drawText("Departments: $deptTop", MARGIN, y + 4f, metaPaint)
            y += 16f
          }

          if (logs.isEmpty()) {
            canvas.drawText("No work log entries recorded for this selection.", MARGIN, y + 16f, bodyPaint)
          } else {
            drawDayAndEntries(logs.groupBy { it.dateKey }.toSortedMap())
          }
        }

        ExportPeriod.FULL_MONTH -> {
          val ym = YearMonth.from(anchor)
          val monthTitle = "${ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${ym.year}"
          val startDay = ym.atDay(1)
          val endDay = ym.atEndOfMonth()
          drawDocumentHeader(
            periodTitle = "Monthly Summary — $monthTitle",
            periodSub = "${DocxManager.formatShortDate(startDay)} – ${DocxManager.formatShortDate(endDay)}  •  Page 1: Full Month Overview",
          )
          drawKpiRow(logs)

          drawSectionLabel("Issue Classification Summary")
          val issueRows = IssueType.entries.map { t ->
            val subset = logs.filter { it.issueTypeEnum == t }
            val pct = if (logs.isNotEmpty()) "${(subset.size * 100) / logs.size}%" else "0%"
            val eff = WorkLog.formatEffort(subset.sumOf { it.effectiveEffortSeconds }).ifEmpty { "—" }
            listOf(t.label, "${subset.size}", pct, eff)
          }
          val issueColors = mapOf(
            0 to ACCENT_CRIMSON,
            1 to ACCENT_AMBER,
            2 to INK_BODY,
            3 to ACCENT_VIOLET,
          )
          drawSimpleTable(
            canvas = canvas,
            headers = listOf("CATEGORY", "TASKS", "SHARE", "EFFORT"),
            colWidths = floatArrayOf(220f, 90f, 90f, CONTENT_WIDTH - 400f),
            rows = issueRows,
            firstColColors = issueColors,
            startY = y,
            headerPaint = tableHeaderPaint,
            cellPaint = bodyPaint,
            borderPaint = borderPaint,
            fillSubtlePaint = fillSubtlePaint,
          ).also { y = it + 14f }

          val deptGroups = logs.groupBy { it.department }
            .entries.sortedByDescending { it.value.size }
            .take(10)
          if (deptGroups.isNotEmpty()) {
            drawSectionLabel("Department Workload Summary")
            val deptRows = deptGroups.map { (dept, list) ->
              val real = list.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
              val eff = WorkLog.formatEffort(list.sumOf { it.effectiveEffortSeconds }).ifEmpty { "—" }
              listOf(dept, "${list.size}", "$real", eff)
            }
            y = drawSimpleTable(
              canvas = canvas,
              headers = listOf("DEPARTMENT", "TASKS", "REAL EMERG.", "EFFORT"),
              colWidths = floatArrayOf(220f, 90f, 100f, CONTENT_WIDTH - 410f),
              rows = deptRows,
              firstColColors = emptyMap(),
              startY = y,
              headerPaint = tableHeaderPaint,
              cellPaint = bodyPaint,
              borderPaint = borderPaint,
              fillSubtlePaint = fillSubtlePaint,
            ) + 14f
          }

          val weeklyBuckets = DocxManager.groupMonthLogsByWeek(logs, ym)
          if (weeklyBuckets.isNotEmpty()) {
            drawSectionLabel("Weeks Breakdown in $monthTitle")
            val weekRows = weeklyBuckets.mapIndexed { idx, bucket ->
              val real = bucket.logs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
              val eff = WorkLog.formatEffort(bucket.logs.sumOf { it.effectiveEffortSeconds }).ifEmpty { "—" }
              listOf("Week ${idx + 1}: ${bucket.label}", "${bucket.logs.size}", "$real", eff)
            }
            ensureSpace(30f + weekRows.size * 20f)
            y = drawSimpleTable(
              canvas = canvas,
              headers = listOf("WEEK (MON–SAT)", "TASKS", "REAL EMERG.", "EFFORT"),
              colWidths = floatArrayOf(240f, 80f, 95f, CONTENT_WIDTH - 415f),
              rows = weekRows,
              firstColColors = emptyMap(),
              startY = y,
              headerPaint = tableHeaderPaint,
              cellPaint = bodyPaint,
              borderPaint = borderPaint,
              fillSubtlePaint = fillSubtlePaint,
            ) + 14f
          }

          if (logs.isEmpty()) {
            ensureSpace(30f)
            canvas.drawText("No work log entries recorded for this selection.", MARGIN, y + 12f, bodyPaint)
          } else {
            weeklyBuckets.forEachIndexed { idx, bucket ->
              startNewPage()
              drawDocumentHeader(
                periodTitle = "$monthTitle — Week ${idx + 1}",
                periodSub = "${bucket.label}  •  ${bucket.logs.size} ${if (bucket.logs.size == 1) "entry" else "entries"}",
              )
              drawDayAndEntries(bucket.logs.groupBy { it.dateKey }.toSortedMap())
            }
          }
        }
      }

      drawFooter()
      pdf.finishPage(page)
      pdf.writeTo(outputStream)
    } finally {
      pdf.close()
    }
  }

  private fun drawSimpleTable(
    canvas: android.graphics.Canvas,
    headers: List<String>,
    colWidths: FloatArray,
    rows: List<List<String>>,
    firstColColors: Map<Int, Int>,
    startY: Float,
    headerPaint: Paint,
    cellPaint: Paint,
    borderPaint: Paint,
    fillSubtlePaint: Paint,
  ): Float {
    var curY = startY
    val rowH = 19f
    canvas.drawRect(MARGIN, curY, PAGE_WIDTH - MARGIN, curY + rowH, fillSubtlePaint)
    canvas.drawLine(MARGIN, curY, PAGE_WIDTH - MARGIN, curY, borderPaint)
    canvas.drawLine(MARGIN, curY + rowH, PAGE_WIDTH - MARGIN, curY + rowH, borderPaint)
    var x = MARGIN + 6f
    headers.forEachIndexed { idx, h ->
      canvas.drawText(h, x, curY + 13f, headerPaint)
      x += colWidths[idx]
    }
    curY += rowH

    val origColor = cellPaint.color
    rows.forEachIndexed { rowIdx, row ->
      canvas.drawLine(MARGIN, curY + rowH, PAGE_WIDTH - MARGIN, curY + rowH, borderPaint)
      var cx = MARGIN + 6f
      row.forEachIndexed { colIdx, text ->
        cellPaint.color = if (colIdx == 0 && firstColColors.containsKey(rowIdx)) {
          firstColColors.getValue(rowIdx)
        } else {
          origColor
        }
        canvas.drawText(text, cx, curY + 13f, cellPaint)
        cx += colWidths[colIdx]
      }
      curY += rowH
    }
    cellPaint.color = origColor
    return curY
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
