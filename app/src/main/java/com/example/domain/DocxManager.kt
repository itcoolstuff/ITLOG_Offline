package com.example.domain

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.model.Colleague
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.WorkLog
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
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

object DocxManager {

  fun weekBoundsMonToSat(anchor: LocalDate): Pair<LocalDate, LocalDate> {
    val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val saturday = monday.plusDays(5)
    return monday to saturday
  }

  fun suggestMonthFolderName(date: LocalDate): String {
    val monthName = date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return "${date.year}-${date.monthValue.toString().padStart(2, '0')}_$monthName"
  }

  fun suggestWeeklyFileName(anchor: LocalDate): String {
    val (monday, saturday) = weekBoundsMonToSat(anchor)
    val monthName = saturday.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return if (monday.month == saturday.month) {
      val monDay = monday.dayOfMonth.toString().padStart(2, '0')
      val satDay = saturday.dayOfMonth.toString().padStart(2, '0')
      "${monthName}_Mon${monDay}-Sat${satDay}_${saturday.year}.docx"
    } else {
      val monShort = monday.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
      val satShort = saturday.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
      "${monthName}_Mon${monday.dayOfMonth}${monShort}-Sat${saturday.dayOfMonth}${satShort}_${saturday.year}.docx"
    }
  }

  fun suggestMonthlyFileName(yearMonth: YearMonth): String {
    val monthName = yearMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return "${monthName}_FullMonth_${yearMonth.year}.docx"
  }

  fun filterLogsForExport(
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
  ): List<WorkLog> {
    return when (period) {
      ExportPeriod.WEEK_MON_SAT -> {
        val (mon, sat) = weekBoundsMonToSat(anchor)
        val monStr = mon.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val satStr = sat.format(DateTimeFormatter.ISO_LOCAL_DATE)
        logs.filter { it.dateKey in monStr..satStr }
          .sortedWith(compareBy<WorkLog> { it.dateKey }.thenBy { it.createdAtEpochMs })
      }
      ExportPeriod.FULL_MONTH -> {
        val monthKey = anchor.format(DateTimeFormatter.ofPattern("yyyy-MM"))
        logs.filter { it.monthKey == monthKey }
          .sortedWith(compareBy<WorkLog> { it.dateKey }.thenBy { it.createdAtEpochMs })
      }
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
      writeDocx(fos, logs, anchor, period, userEmail)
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
      writeDocx(os, logs, anchor, period, userEmail)
    } ?: error("Unable to open destination file for writing.")
  }

  private fun writeDocx(
    outputStream: OutputStream,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    userEmail: String?,
  ) {
    val (mon, sat) = weekBoundsMonToSat(anchor)
    val periodLabel = when (period) {
      ExportPeriod.WEEK_MON_SAT ->
        "Week (Mon–Sat): ${mon.format(DateTimeFormatter.ISO_LOCAL_DATE)} to ${sat.format(DateTimeFormatter.ISO_LOCAL_DATE)}"
      ExportPeriod.FULL_MONTH ->
        "Month: ${anchor.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${anchor.year}"
    }
    val folderLabel = suggestMonthFolderName(anchor)

    val totalEntries = logs.size
    val totalMinutes = logs.sumOf { it.effortMinutes }
    val totalHours = String.format(Locale.US, "%.1f", totalMinutes / 60.0)
    val realEmergencies = logs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
    val manufacturedEmergencies = logs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }
    val deptBreakdown = logs.groupingBy { it.department }.eachCount()
      .entries.sortedByDescending { it.value }
      .joinToString(" | ") { "${it.key}: ${it.value}" }
      .ifEmpty { "None" }

    val docXml = buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
      append("""<w:body>""")

      // Title
      appendParagraph("PHIFA IT OPERATIONS LOG — dipcoparts.sa", bold = true, sizeHalfPoints = 32, colorHex = "0F172A", spaceAfter = 80)
      appendParagraph("$periodLabel   |   Folder: $folderLabel", bold = false, sizeHalfPoints = 20, colorHex = "475569", spaceAfter = 40)
      if (!userEmail.isNullOrBlank()) {
        appendParagraph("Prepared by: $userEmail   |   Exported: ${LocalDate.now()}", bold = false, sizeHalfPoints = 18, colorHex = "64748B", spaceAfter = 160)
      }

      // Executive Summary
      appendParagraph("EXECUTIVE SUMMARY", bold = true, sizeHalfPoints = 24, colorHex = "1D4ED8", spaceAfter = 60)
      appendParagraph("• Total Logged Tasks: $totalEntries   |   Total Effort: $totalHours hrs ($totalMinutes min)", sizeHalfPoints = 20, spaceAfter = 40)
      appendParagraph("• Real Emergencies: $realEmergencies   |   Manufactured Emergencies: $manufacturedEmergencies", sizeHalfPoints = 20, spaceAfter = 40)
      appendParagraph("• Department Demand: $deptBreakdown", sizeHalfPoints = 20, spaceAfter = 180)

      if (logs.isEmpty()) {
        appendParagraph("No work log entries recorded for this period.", sizeHalfPoints = 20, colorHex = "64748B", spaceAfter = 120)
      } else {
        val groupedByDate = logs.groupBy { it.dateKey }.toSortedMap()
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        for ((dateKey, dayLogs) in groupedByDate) {
          val parsedDate = runCatching { LocalDate.parse(dateKey) }.getOrNull()
          val heading = if (parsedDate != null) {
            val dayName = parsedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            "$dayName, $dateKey (${dayLogs.size} ${if (dayLogs.size == 1) "entry" else "entries"})"
          } else {
            "$dateKey (${dayLogs.size} entries)"
          }
          appendParagraph(heading, bold = true, sizeHalfPoints = 24, colorHex = "0F172A", spaceBefore = 120, spaceAfter = 60)

          for (entry in dayLogs) {
            val timeStr = Instant.ofEpochMilli(entry.createdAtEpochMs)
              .atZone(ZoneId.systemDefault())
              .toLocalTime()
              .format(timeFmt)
            val peopleStr = if (entry.peopleTags.isNotEmpty()) {
              " | People: ${entry.peopleTags.joinToString(", ") { "@$it" }}"
            } else ""
            val reminderStr = if (entry.reminderRequested) " | @SETREMINDER" else ""

            val mainLine = "[$timeStr] ${entry.summary}"
            val metaLine = "    Dept: ${entry.department} | Type: ${entry.issueTypeEnum.label} | Status: ${entry.statusEnum.label} | Effort: ${entry.effortMinutes}m$peopleStr$reminderStr"

            appendParagraph("• $mainLine", bold = true, sizeHalfPoints = 20, colorHex = "1E293B", spaceAfter = 20)
            appendParagraph(metaLine, bold = false, sizeHalfPoints = 18, colorHex = "475569", spaceAfter = 80)
          }
        }
      }

      append("""<w:sectPr><w:pgSz w:w="12240" w:h="15840"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/></w:sectPr>""")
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
  private val DAY_NAME_REGEX = Regex(
    "(?i)^(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b.*"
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

      // Skip boilerplate export headers or pure metadata lines
      val upper = line.uppercase()
      if (upper.startsWith("PHIFA IT OPERATIONS LOG") ||
        upper.startsWith("WEEK (MON") ||
        upper.startsWith("PREPARED BY:") ||
        upper == "EXECUTIVE SUMMARY" ||
        upper.startsWith("• TOTAL LOGGED TASKS:") ||
        upper.startsWith("• REAL EMERGENCIES:") ||
        upper.startsWith("• DEPARTMENT DEMAND:") ||
        upper.startsWith("DEPT:")
      ) {
        continue
      }

      // Check if line is a date header
      val detectedDate = tryParseDateHeading(line, activeDate.year)
      if (detectedDate != null && isLikelyDateHeading(line)) {
        activeDate = detectedDate
        continue
      }

      // Clean leading bullets and optional [HH:mm] timestamp
      var cleaned = line
        .removePrefix("•").removePrefix("-").removePrefix("*")
        .trim()
        .replace(Regex("^\\d+\\.\\s+"), "")
        .replace(Regex("^\\[\\d{1,2}:\\d{2}\\]\\s*"), "")
        .trim()

      if (cleaned.length < 3) continue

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
      ISO_DATE_REGEX.matches(line.trim()) ||
      SLASH_DATE_REGEX.matches(line.trim()) ||
      MONTH_DAY_REGEX.matches(line.trim())
  }

  private fun tryParseDateHeading(line: String, defaultYear: Int): LocalDate? {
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
      val month = when (monthAbbr) {
        "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
        "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
        else -> null
      }
      if (month != null && day != null) {
        runCatching { return LocalDate.of(year, month, day) }
      }
    }
    return null
  }

  private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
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
