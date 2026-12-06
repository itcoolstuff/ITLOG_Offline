package com.example.domain

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.model.Colleague
import com.example.model.IssueType
import com.example.model.WorkLog
import com.example.model.WorkStatus
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ParsedImportItem(
  val id: String,
  val date: LocalDate,
  val parsed: ParsedLogResult,
  val selected: Boolean = true,
)

enum class ExportPeriod {
  WEEK_MON_SAT,
  FULL_MONTH,
}

data class ExportScope(
  val department: String? = null,
  val personName: String? = null,
  val issueType: IssueType? = null,
) {
  val isFiltered: Boolean
    get() = !department.isNullOrBlank() || !personName.isNullOrBlank() || issueType != null

  fun describe(): String {
    val parts = buildList {
      department?.takeIf { it.isNotBlank() }?.let { add("Dept: $it") }
      personName?.takeIf { it.isNotBlank() }?.let { add("Person: @$it") }
      issueType?.let { add("Type: ${it.shortLabel}") }
    }
    return parts.joinToString("  •  ")
  }

  fun fileSuffix(): String {
    val parts = buildList {
      department?.takeIf { it.isNotBlank() }?.let { add(it.replace(Regex("[^A-Za-z0-9]+"), "_").take(14)) }
      personName?.takeIf { it.isNotBlank() }?.let { add(it.replace(Regex("[^A-Za-z0-9]+"), "_").take(14)) }
      issueType?.let { add(it.shortLabel.replace(Regex("[^A-Za-z0-9]+"), "_").take(12)) }
    }
    return if (parts.isEmpty()) "" else "_" + parts.joinToString("_")
  }
}

data class WeekBucket(
  val monday: LocalDate,
  val saturday: LocalDate,
  val label: String,
  val logs: List<WorkLog>,
)

object DocxManager {

  fun weekBoundsMonToSat(anchor: LocalDate): Pair<LocalDate, LocalDate> {
    val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val saturday = monday.plusDays(5)
    return monday to saturday
  }

  fun formatWeekRangeElegant(anchor: LocalDate): String {
    val (mon, sat) = weekBoundsMonToSat(anchor)
    val monDay = mon.dayOfMonth.toString().padStart(2, '0')
    val satDay = sat.dayOfMonth.toString().padStart(2, '0')
    val satMonth = sat.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    return if (mon.month == sat.month) {
      "Mon $monDay – Sat $satDay $satMonth ${sat.year}"
    } else {
      val monMonth = mon.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
      "Mon $monDay $monMonth – Sat $satDay $satMonth ${sat.year}"
    }
  }

  fun formatElegantDay(date: LocalDate): String {
    val dayShort = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    val monthShort = date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    val dd = date.dayOfMonth.toString().padStart(2, '0')
    return "$dayShort, $dd $monthShort ${date.year}"
  }

  fun formatShortDate(date: LocalDate): String {
    val monthShort = date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    val dd = date.dayOfMonth.toString().padStart(2, '0')
    return "$dd $monthShort ${date.year}"
  }

  fun groupMonthLogsByWeek(logs: List<WorkLog>, ym: YearMonth): List<WeekBucket> {
    val groupedByMon = logs.groupBy { log ->
      val d = runCatching { LocalDate.parse(log.dateKey) }.getOrElse { ym.atDay(1) }
      weekBoundsMonToSat(d).first
    }
    return groupedByMon.entries
      .sortedBy { it.key }
      .map { (monday, list) ->
        val saturday = monday.plusDays(5)
        WeekBucket(
          monday = monday,
          saturday = saturday,
          label = formatWeekRangeElegant(monday),
          logs = list.sortedWith(compareBy<WorkLog> { it.dateKey }.thenBy { it.createdAtEpochMs }),
        )
      }
  }

  fun suggestMonthFolderName(date: LocalDate): String {
    val monthName = date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return "${date.year}-${date.monthValue.toString().padStart(2, '0')}_$monthName"
  }

  fun suggestWeeklyFileName(anchor: LocalDate, scope: ExportScope = ExportScope()): String {
    val (monday, saturday) = weekBoundsMonToSat(anchor)
    val monthName = saturday.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val base = if (monday.month == saturday.month) {
      val monDay = monday.dayOfMonth.toString().padStart(2, '0')
      val satDay = saturday.dayOfMonth.toString().padStart(2, '0')
      "${monthName}_Mon${monDay}-Sat${satDay}_${saturday.year}"
    } else {
      val monShort = monday.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
      val satShort = saturday.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
      "${monthName}_Mon${monday.dayOfMonth}${monShort}-Sat${saturday.dayOfMonth}${satShort}_${saturday.year}"
    }
    return "$base${scope.fileSuffix()}.docx"
  }

  fun suggestMonthlyFileName(yearMonth: YearMonth, scope: ExportScope = ExportScope()): String {
    val monthName = yearMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return "${monthName}_FullMonth_${yearMonth.year}${scope.fileSuffix()}.docx"
  }

  fun filterLogsForExport(
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
  ): List<WorkLog> {
    val periodLogs = when (period) {
      ExportPeriod.WEEK_MON_SAT -> {
        val (mon, sat) = weekBoundsMonToSat(anchor)
        val monStr = mon.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val satStr = sat.format(DateTimeFormatter.ISO_LOCAL_DATE)
        logs.filter { it.dateKey in monStr..satStr }
      }
      ExportPeriod.FULL_MONTH -> {
        val monthKey = anchor.format(DateTimeFormatter.ofPattern("yyyy-MM"))
        logs.filter { it.monthKey == monthKey }
      }
    }

    return periodLogs.filter { entry ->
      val deptMatch = scope.department.isNullOrBlank() ||
        entry.department.equals(scope.department, ignoreCase = true)
      val personMatch = scope.personName.isNullOrBlank() ||
        entry.peopleTags.any { it.equals(scope.personName, ignoreCase = true) }
      val issueMatch = scope.issueType == null || entry.issueTypeEnum == scope.issueType
      deptMatch && personMatch && issueMatch
    }.sortedWith(compareBy<WorkLog> { it.dateKey }.thenBy { it.createdAtEpochMs })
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
      writeDocx(fos, logs, anchor, period, userEmail, scope)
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
      writeDocx(os, logs, anchor, period, userEmail, scope)
    } ?: error("Unable to open destination file for writing.")
  }

  private fun writeDocx(
    outputStream: OutputStream,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    userEmail: String?,
    scope: ExportScope,
  ) {
    val ym = YearMonth.from(anchor)
    val periodTitle = when (period) {
      ExportPeriod.WEEK_MON_SAT -> "Weekly Report — ${formatWeekRangeElegant(anchor)}"
      ExportPeriod.FULL_MONTH ->
        "Monthly Report — ${ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${ym.year}"
    }
    val preparedMeta = buildString {
      append("dipcoparts.sa")
      if (!userEmail.isNullOrBlank()) append("  •  $userEmail")
      append("  •  Exported ${formatShortDate(LocalDate.now())}")
      if (scope.isFiltered) append("  •  ${scope.describe()}")
    }

    val totalSec = logs.sumOf { it.effectiveEffortSeconds }
    val effortText = WorkLog.formatEffort(totalSec).ifEmpty { "0mn" }
    val realEmergencies = logs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
    val manufacturedEmergencies = logs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }

    val docXml = buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
      append("""<w:body>""")

      // Crisp Document Header
      appendParagraph("PHIFA IT OPERATIONS REPORT", bold = true, sizeHalfPoints = 32, colorHex = "0F172A", spaceAfter = 40)
      appendParagraph(periodTitle, bold = true, sizeHalfPoints = 22, colorHex = "1D4ED8", spaceAfter = 30)
      appendParagraph(preparedMeta, bold = false, sizeHalfPoints = 17, colorHex = "64748B", spaceAfter = 160)

      // 4-Column KPI Table
      appendCleanTable(
        colWidthsTwips = listOf(2520, 2520, 2520, 2520),
        headers = listOf("TOTAL TASKS", "LOGGED EFFORT", "REAL EMERG.", "MANUFACTURED"),
        rows = listOf(
          listOf(
            TableCell("${logs.size}", bold = true, colorHex = "0F172A"),
            TableCell(effortText, bold = true, colorHex = "1D4ED8"),
            TableCell("$realEmergencies", bold = true, colorHex = if (realEmergencies > 0) "DC2626" else "0F172A"),
            TableCell("$manufacturedEmergencies", bold = true, colorHex = if (manufacturedEmergencies > 0) "D97706" else "0F172A"),
          )
        ),
      )

      if (period == ExportPeriod.FULL_MONTH) {
        // Monthly Executive Summary Page (Page 1)
        appendParagraph("ISSUE CLASSIFICATION", bold = true, sizeHalfPoints = 20, colorHex = "1D4ED8", spaceBefore = 180, spaceAfter = 60)
        val issueRows = IssueType.entries.map { t ->
          val subset = logs.filter { it.issueTypeEnum == t }
          val pct = if (logs.isNotEmpty()) "${(subset.size * 100) / logs.size}%" else "0%"
          val eff = WorkLog.formatEffort(subset.sumOf { it.effectiveEffortSeconds }).ifEmpty { "—" }
          val c = when (t) {
            IssueType.REAL_EMERGENCY -> "DC2626"
            IssueType.MANUFACTURED_EMERGENCY -> "D97706"
            IssueType.PROJECT -> "6D28D9"
            IssueType.ROUTINE -> "334155"
          }
          listOf(
            TableCell(t.label, bold = t != IssueType.ROUTINE, colorHex = c),
            TableCell("${subset.size}"),
            TableCell(pct),
            TableCell(eff),
          )
        }
        appendCleanTable(
          colWidthsTwips = listOf(4200, 1800, 1800, 2280),
          headers = listOf("CATEGORY", "TASKS", "SHARE", "EFFORT"),
          rows = issueRows,
        )

        val deptGroups = logs.groupBy { it.department }.entries.sortedByDescending { it.value.size }
        if (deptGroups.isNotEmpty()) {
          appendParagraph("DEPARTMENT WORKLOAD", bold = true, sizeHalfPoints = 20, colorHex = "1D4ED8", spaceBefore = 180, spaceAfter = 60)
          appendCleanTable(
            colWidthsTwips = listOf(4200, 1800, 1800, 2280),
            headers = listOf("DEPARTMENT", "TASKS", "REAL EMERG.", "EFFORT"),
            rows = deptGroups.map { (dept, list) ->
              val real = list.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
              val eff = WorkLog.formatEffort(list.sumOf { it.effectiveEffortSeconds }).ifEmpty { "—" }
              listOf(
                TableCell(dept, bold = true),
                TableCell("${list.size}"),
                TableCell("$real", bold = real > 0, colorHex = if (real > 0) "DC2626" else "334155"),
                TableCell(eff),
              )
            },
          )
        }

        val weeklyBuckets = groupMonthLogsByWeek(logs, ym)
        if (weeklyBuckets.isNotEmpty()) {
          appendParagraph("WEEKS OVERVIEW", bold = true, sizeHalfPoints = 20, colorHex = "1D4ED8", spaceBefore = 180, spaceAfter = 60)
          appendCleanTable(
            colWidthsTwips = listOf(4600, 1600, 1800, 2080),
            headers = listOf("WEEK (MON–SAT)", "TASKS", "REAL EMERG.", "EFFORT"),
            rows = weeklyBuckets.mapIndexed { idx, b ->
              val real = b.logs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
              val eff = WorkLog.formatEffort(b.logs.sumOf { it.effectiveEffortSeconds }).ifEmpty { "—" }
              listOf(
                TableCell("Week ${idx + 1}: ${b.label}", bold = true),
                TableCell("${b.logs.size}"),
                TableCell("$real"),
                TableCell(eff),
              )
            },
          )
        }

        if (logs.isEmpty()) {
          appendParagraph("No work log entries recorded for this selection.", sizeHalfPoints = 20, colorHex = "64748B", spaceBefore = 140)
        } else {
          weeklyBuckets.forEachIndexed { idx, bucket ->
            appendPageBreak()
            appendParagraph("WEEK ${idx + 1} — ${bucket.label}", bold = true, sizeHalfPoints = 26, colorHex = "0F172A", spaceAfter = 40)
            appendParagraph("${bucket.logs.size} ${if (bucket.logs.size == 1) "entry" else "entries"}", sizeHalfPoints = 18, colorHex = "64748B", spaceAfter = 120)
            appendDayTables(bucket.logs)
          }
        }
      } else {
        if (logs.isEmpty()) {
          appendParagraph("No work log entries recorded for this selection.", sizeHalfPoints = 20, colorHex = "64748B", spaceBefore = 140)
        } else {
          appendDayTables(logs)
        }
      }

      append("""<w:sectPr><w:pgSz w:w="12240" w:h="15840"/><w:pgMar w:top="960" w:right="960" w:bottom="960" w:left="960"/></w:sectPr>""")
      append("""</w:body></w:document>""")
    }

    ZipOutputStream(outputStream).use { zos ->
      zos.putNextEntry(ZipEntry("[Content_Types].xml"))
      zos.write(CONTENT_TYPES_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("_rels/.rels"))
      zos.write(ROOT_RELS_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("word/_rels/document.xml.rels"))
      zos.write(DOC_RELS_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("word/document.xml"))
      zos.write(docXml.toByteArray(Charsets.UTF_8))
      zos.closeEntry()
    }
  }

  private data class TableCell(
    val text: String,
    val bold: Boolean = false,
    val colorHex: String = "334155",
  )

  private fun StringBuilder.appendDayTables(logs: List<WorkLog>) {
    val grouped = logs.groupBy { it.dateKey }.toSortedMap()
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
    for ((dateKey, dayLogs) in grouped) {
      val parsedDate = runCatching { LocalDate.parse(dateKey) }.getOrNull()
      val heading = if (parsedDate != null) formatElegantDay(parsedDate) else dateKey
      appendParagraph("$heading (${dayLogs.size})", bold = true, sizeHalfPoints = 22, colorHex = "0F172A", spaceBefore = 140, spaceAfter = 60)

      val rows = dayLogs.map { entry ->
        val timeStr = Instant.ofEpochMilli(entry.createdAtEpochMs)
          .atZone(ZoneId.systemDefault())
          .toLocalTime()
          .format(timeFmt)
        val peopleSuffix = if (entry.peopleTags.isNotEmpty()) {
          " (${entry.peopleTags.joinToString(", ") { "@$it" }})"
        } else ""
        val photoSuffix = if (entry.attachmentPaths.isNotEmpty()) {
          " [${entry.attachmentPaths.size} photo${if (entry.attachmentPaths.size > 1) "s" else ""}]"
        } else ""
        val typeColor = when (entry.issueTypeEnum) {
          IssueType.REAL_EMERGENCY -> "DC2626"
          IssueType.MANUFACTURED_EMERGENCY -> "D97706"
          IssueType.PROJECT -> "6D28D9"
          IssueType.ROUTINE -> "475569"
        }
        val statusColor = when (entry.statusEnum) {
          WorkStatus.DONE -> "059669"
          WorkStatus.IN_PROGRESS -> "2563EB"
          WorkStatus.WAITING -> "D97706"
        }
        val effort = WorkLog.formatEffort(entry.effectiveEffortSeconds).ifEmpty { "—" }

        listOf(
          TableCell(timeStr, colorHex = "64748B"),
          TableCell("${entry.summary}$peopleSuffix$photoSuffix", bold = true, colorHex = "0F172A"),
          TableCell(entry.department, colorHex = "334155"),
          TableCell(entry.issueTypeEnum.shortLabel, bold = entry.issueTypeEnum != IssueType.ROUTINE, colorHex = typeColor),
          TableCell(entry.statusEnum.label, bold = true, colorHex = statusColor),
          TableCell(effort, colorHex = "475569"),
        )
      }
      appendCleanTable(
        colWidthsTwips = listOf(850, 4400, 1500, 1350, 1180, 800),
        headers = listOf("TIME", "TASK & PEOPLE", "DEPT", "TYPE", "STATUS", "EFFORT"),
        rows = rows,
      )
    }
  }

  private fun StringBuilder.appendCleanTable(
    colWidthsTwips: List<Int>,
    headers: List<String>,
    rows: List<List<TableCell>>,
  ) {
    append("<w:tbl>")
    append("<w:tblPr>")
    append("""<w:tblW w:w="${colWidthsTwips.sum()}" w:type="dxa"/>""")
    append("""<w:tblBorders>""")
    append("""<w:top w:val="single" w:sz="4" w:space="0" w:color="CBD5E1"/>""")
    append("""<w:bottom w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>""")
    append("""<w:insideH w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>""")
    append("""<w:left w:val="none"/><w:right w:val="none"/><w:insideV w:val="none"/>""")
    append("""</w:tblBorders>""")
    append("</w:tblPr>")
    append("<w:tblGrid>")
    colWidthsTwips.forEach { w -> append("""<w:gridCol w:w="$w"/>""") }
    append("</w:tblGrid>")

    append("<w:tr>")
    headers.forEachIndexed { idx, title ->
      val w = colWidthsTwips[idx]
      append("<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F8FAFC\"/><w:tcMar><w:top w:w=\"90\" w:type=\"dxa\"/><w:bottom w:w=\"90\" w:type=\"dxa\"/><w:left w:w=\"100\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tcMar></w:tcPr>")
      appendParagraph(title, bold = true, sizeHalfPoints = 16, colorHex = "64748B", spaceAfter = 0)
      append("</w:tc>")
    }
    append("</w:tr>")

    rows.forEach { row ->
      append("<w:tr>")
      row.forEachIndexed { idx, cell ->
        val w = colWidthsTwips.getOrElse(idx) { 1500 }
        append("<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/><w:tcMar><w:top w:w=\"90\" w:type=\"dxa\"/><w:bottom w:w=\"90\" w:type=\"dxa\"/><w:left w:w=\"100\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tcMar></w:tcPr>")
        appendParagraph(cell.text, bold = cell.bold, sizeHalfPoints = 18, colorHex = cell.colorHex, spaceAfter = 0)
        append("</w:tc>")
      }
      append("</w:tr>")
    }
    append("</w:tbl>")
  }

  private fun StringBuilder.appendPageBreak() {
    append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
  }

  private fun StringBuilder.appendParagraph(
    text: String,
    bold: Boolean = false,
    sizeHalfPoints: Int = 22,
    colorHex: String = "0F172A",
    spaceBefore: Int = 0,
    spaceAfter: Int = 60,
  ) {
    append("<w:p>")
    append("""<w:pPr><w:spacing w:before="$spaceBefore" w:after="$spaceAfter"/></w:pPr>""")
    append("<w:r>")
    append("<w:rPr>")
    append("""<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/>""")
    if (bold) append("<w:b/>")
    append("""<w:color w:val="$colorHex"/>""")
    append("""<w:sz w:val="$sizeHalfPoints"/>""")
    append("""<w:szCs w:val="$sizeHalfPoints"/>""")
    append("</w:rPr>")
    append("""<w:t xml:space="preserve">${escapeXml(text)}</w:t>""")
    append("</w:r>")
    append("</w:p>")
  }

  private fun escapeXml(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      when (ch) {
        '&' -> sb.append("&amp;")
        '<' -> sb.append("&lt;")
        '>' -> sb.append("&gt;")
        '"' -> sb.append("&quot;")
        '\'' -> sb.append("&apos;")
        else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n') sb.append(ch)
      }
    }
    return sb.toString()
  }

  // --- IMPORT FROM .DOCX OR .TXT ---

  fun importFromUri(
    context: Context,
    uri: Uri,
    knownPeople: List<Colleague>,
    fallbackDate: LocalDate = LocalDate.now(),
  ): List<ParsedImportItem> {
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: error("Unable to open selected file.")

    if (isZipArchive(rawBytes)) {
      if (isXlsxArchive(rawBytes)) {
        return OrgImporter.parseWorkLogsFromXlsx(context, uri, knownPeople)
      }
      val paragraphs = extractDocxParagraphs(rawBytes)
      return parseParagraphsToImportItems(paragraphs, knownPeople, fallbackDate)
    }

    val lines = BufferedReader(InputStreamReader(ByteArrayInputStream(rawBytes), Charsets.UTF_8))
      .readLines()
    return parseParagraphsToImportItems(lines, knownPeople, fallbackDate)
  }

  private fun isZipArchive(bytes: ByteArray): Boolean {
    return bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
  }

  private fun isXlsxArchive(bytes: ByteArray): Boolean {
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (entry.name.startsWith("xl/")) return true
        entry = zis.nextEntry
      }
    }
    return false
  }

  private fun extractDocxParagraphs(bytes: ByteArray): List<String> {
    val paragraphs = mutableListOf<String>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (entry.name == "word/document.xml") {
          val xmlBytes = zis.readBytes()
          val parser = Xml.newPullParser()
          parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
          parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

          var eventType = parser.eventType
          var currentParagraph: StringBuilder? = null
          var insideText = false

          while (eventType != XmlPullParser.END_DOCUMENT) {
            val tagName = parser.name?.substringAfter(':') ?: ""
            when (eventType) {
              XmlPullParser.START_TAG -> {
                when (tagName) {
                  "p" -> currentParagraph = StringBuilder()
                  "t" -> insideText = true
                  "br", "cr" -> currentParagraph?.append('\n')
                  "tab" -> currentParagraph?.append(' ')
                }
              }
              XmlPullParser.TEXT -> {
                if (insideText) {
                  currentParagraph?.append(parser.text ?: "")
                }
              }
              XmlPullParser.END_TAG -> {
                when (tagName) {
                  "t" -> insideText = false
                  "p" -> {
                    val line = currentParagraph?.toString()?.trim().orEmpty()
                    if (line.isNotEmpty()) {
                      paragraphs.addAll(line.lines().map { it.trim() }.filter { it.isNotEmpty() })
                    }
                    currentParagraph = null
                  }
                }
              }
            }
            eventType = parser.next()
          }
          break
        }
        entry = zis.nextEntry
      }
    }
    return paragraphs
  }

  private val ISO_DATE_REGEX = Regex("(\\d{4}-\\d{2}-\\d{2})")
  private val SLASH_DATE_REGEX = Regex("(\\d{1,2})/(\\d{1,2})/(\\d{2,4})")
  private val MONTH_DAY_REGEX = Regex(
    "(?i)(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\s+(\\d{1,2})(?:,?\\s+(\\d{4}))?"
  )
  private val DAY_MONTH_YEAR_REGEX = Regex(
    "(?i)(?:mon|tue|wed|thu|fri|sat|sun)[a-z]*,?\\s+(\\d{1,2})\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\s+(\\d{4}).*"
  )
  private val DAY_NAME_REGEX = Regex(
    "(?i)^(monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon,|tue,|wed,|thu,|fri,|sat,|sun,)\\b.*"
  )

  private fun parseParagraphsToImportItems(
    paragraphs: List<String>,
    knownPeople: List<Colleague>,
    fallbackDate: LocalDate,
  ): List<ParsedImportItem> {
    val results = mutableListOf<ParsedImportItem>()
    var activeDate = fallbackDate
    var idx = 0

    for (rawLine in paragraphs) {
      val line = rawLine.trim()
      if (line.isEmpty()) continue

      val upper = line.uppercase()
      if (upper.startsWith("PHIFA IT OPERATIONS") ||
        upper.startsWith("WEEKLY REPORT") ||
        upper.startsWith("MONTHLY REPORT") ||
        upper.startsWith("DIPCOPARTS.SA") ||
        upper.startsWith("WEEK (MON") ||
        upper.startsWith("PREPARED BY:") ||
        upper == "EXECUTIVE SUMMARY" ||
        upper == "ISSUE CLASSIFICATION" ||
        upper == "DEPARTMENT WORKLOAD" ||
        upper == "WEEKS OVERVIEW" ||
        upper in listOf("TOTAL TASKS", "LOGGED EFFORT", "REAL EMERG.", "MANUFACTURED", "CATEGORY", "TASKS", "SHARE", "EFFORT", "DEPARTMENT", "TIME", "TASK & PEOPLE", "DEPT", "TYPE", "STATUS") ||
        upper.startsWith("• TOTAL LOGGED TASKS:") ||
        upper.startsWith("• REAL EMERGENCIES:") ||
        upper.startsWith("• DEPARTMENT DEMAND:") ||
        upper.startsWith("DEPT:")
      ) {
        continue
      }

      val detectedDate = tryParseDateHeading(line, activeDate.year)
      if (detectedDate != null && isLikelyDateHeading(line)) {
        activeDate = detectedDate
        continue
      }

      val cleaned = line
        .removePrefix("•").removePrefix("-").removePrefix("*")
        .trim()
        .replace(Regex("^\\d+\\.\\s+"), "")
        .replace(Regex("^\\[\\d{1,2}:\\d{2}\\]\\s*"), "")
        .trim()

      if (cleaned.length < 3) continue
      if (cleaned.matches(Regex("^\\d{1,2}:\\d{2}$"))) continue

      val parsed = TagParser.parse(cleaned, knownPeople)
      if (parsed.summary.isNotBlank()) {
        results.add(
          ParsedImportItem(
            id = "import_${idx++}",
            date = detectedDate ?: activeDate,
            parsed = parsed,
            selected = true,
          )
        )
      }
    }
    return results
  }

  private fun isLikelyDateHeading(line: String): Boolean {
    if (line.length > 60) return false
    return DAY_NAME_REGEX.matches(line) ||
      DAY_MONTH_YEAR_REGEX.matches(line) ||
      ISO_DATE_REGEX.matches(line.trim()) ||
      SLASH_DATE_REGEX.matches(line.trim()) ||
      MONTH_DAY_REGEX.matches(line.trim())
  }

  private fun tryParseDateHeading(line: String, defaultYear: Int): LocalDate? {
    DAY_MONTH_YEAR_REGEX.find(line)?.let { match ->
      val day = match.groupValues[1].toIntOrNull()
      val monthAbbr = match.groupValues[2].lowercase().take(3)
      val year = match.groupValues[3].toIntOrNull() ?: defaultYear
      val month = monthIndex(monthAbbr)
      if (month != null && day != null) {
        runCatching { return LocalDate.of(year, month, day) }
      }
    }
    ISO_DATE_REGEX.find(line)?.let { match ->
      runCatching { return LocalDate.parse(match.groupValues[1]) }
    }
    SLASH_DATE_REGEX.find(line)?.let { match ->
      val d = match.groupValues[1].toIntOrNull()
      val m = match.groupValues[2].toIntOrNull()
      var y = match.groupValues[3].toIntOrNull()
      if (d != null && m != null && y != null) {
        if (y < 100) y += 2000
        runCatching {
          return if (m <= 12 && d <= 31) LocalDate.of(y, m, d) else LocalDate.of(y, d, m)
        }
      }
    }
    MONTH_DAY_REGEX.find(line)?.let { match ->
      val monthAbbr = match.groupValues[1].lowercase().take(3)
      val day = match.groupValues[2].toIntOrNull()
      val year = match.groupValues[3].toIntOrNull() ?: defaultYear
      val month = monthIndex(monthAbbr)
      if (month != null && day != null) {
        runCatching { return LocalDate.of(year, month, day) }
      }
    }
    return null
  }

  private fun monthIndex(abbr: String): Int? = when (abbr) {
    "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
    "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
    else -> null
  }

  private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

  private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

  private const val DOC_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"/>"""
}
