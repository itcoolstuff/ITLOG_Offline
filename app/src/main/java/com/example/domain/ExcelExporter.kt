package com.example.domain

import android.content.Context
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ExcelExporter {

  const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

  fun suggestXlsxFileName(anchor: LocalDate, period: ExportPeriod, scope: ExportScope = ExportScope()): String {
    return when (period) {
      ExportPeriod.WEEK_MON_SAT -> DocxManager.suggestWeeklyFileName(anchor, scope).replace(".docx", ".xlsx")
      ExportPeriod.FULL_MONTH -> DocxManager.suggestMonthlyFileName(YearMonth.from(anchor), scope).replace(".docx", ".xlsx")
    }
  }

  fun exportToCacheFile(
    context: Context,
    fileName: String,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
  ): File {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(exportDir, fileName)
    FileOutputStream(outFile).use { fos ->
      writeXlsx(fos, logs, anchor, period, scope)
    }
    return outFile
  }

  fun exportToUri(
    context: Context,
    uri: Uri,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
  ) {
    context.contentResolver.openOutputStream(uri)?.use { os ->
      writeXlsx(os, logs, anchor, period, scope)
    } ?: error("Unable to open Excel destination.")
  }

  private fun writeXlsx(
    outputStream: OutputStream,
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    scope: ExportScope,
  ) {
    val sheet1Xml = buildLogsSheetXml(logs)
    val sheet2Xml = buildSummarySheetXml(logs, anchor, period, scope)

    ZipOutputStream(outputStream).use { zos ->
      zos.putNextEntry(ZipEntry("[Content_Types].xml"))
      zos.write(CONTENT_TYPES_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("_rels/.rels"))
      zos.write(ROOT_RELS_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("xl/workbook.xml"))
      zos.write(WORKBOOK_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
      zos.write(WORKBOOK_RELS_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("xl/styles.xml"))
      zos.write(STYLES_XML.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
      zos.write(sheet1Xml.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("xl/worksheets/sheet2.xml"))
      zos.write(sheet2Xml.toByteArray(Charsets.UTF_8))
      zos.closeEntry()
    }
  }

  private fun buildLogsSheetXml(logs: List<WorkLog>): String {
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
    val rows = mutableListOf<Pair<List<String>, Int>>()
    rows.add(
      listOf(
        "Date",
        "Time",
        "Summary",
        "Department",
        "Classification",
        "Status",
        "Effort",
        "Effort (min)",
        "People",
        "Tags",
        "Reminder",
        "Photos",
      ) to 1
    )

    logs.forEach { log ->
      val timeStr = runCatching {
        Instant.ofEpochMilli(log.createdAtEpochMs)
          .atZone(ZoneId.systemDefault())
          .toLocalTime()
          .format(timeFmt)
      }.getOrDefault("")
      val effortText = WorkLog.formatEffort(log.effectiveEffortSeconds).ifEmpty { "0mn" }
      val minsText = (log.effectiveEffortSeconds / 60L).toString()
      val peopleText = log.peopleTags.joinToString(", ")
      val tagsText = log.customTags.joinToString(", ")
      val remText = if (log.reminderRequested) (log.reminderText ?: "Yes") else ""
      val photosText = log.attachmentPaths.size.takeIf { it > 0 }?.toString() ?: ""

      rows.add(
        listOf(
          log.dateKey,
          timeStr,
          log.summary,
          log.department,
          log.issueTypeEnum.shortLabel,
          log.statusEnum.label,
          effortText,
          minsText,
          peopleText,
          tagsText,
          remText,
          photosText,
        ) to 0
      )
    }

    return buildWorksheetXml(
      colWidths = listOf(12, 8, 44, 20, 18, 14, 12, 12, 24, 20, 24, 9),
      rows = rows,
    )
  }

  private fun buildSummarySheetXml(
    logs: List<WorkLog>,
    anchor: LocalDate,
    period: ExportPeriod,
    scope: ExportScope,
  ): String {
    val rows = mutableListOf<Pair<List<String>, Int>>()
    val periodLabel = when (period) {
      ExportPeriod.WEEK_MON_SAT -> "Week (Mon–Sat): ${DocxManager.formatWeekRangeElegant(anchor)}"
      ExportPeriod.FULL_MONTH -> "Full Month: ${YearMonth.from(anchor)}"
    }

    rows.add(listOf("Phifa IT Operations Summary", "", "", "") to 1)
    rows.add(listOf("Period", periodLabel, "", "") to 0)
    if (scope.isFiltered) {
      rows.add(listOf("Active Filter", scope.describe(), "", "") to 0)
    }
    rows.add(listOf("Total Tasks", logs.size.toString(), "", "") to 0)
    rows.add(
      listOf(
        "Total Logged Effort",
        WorkLog.formatEffort(logs.sumOf { it.effectiveEffortSeconds }).ifEmpty { "0mn" },
        "",
        "",
      ) to 0
    )
    rows.add(listOf("", "", "", "") to 0)

    rows.add(listOf("Issue Classification", "Tasks", "Share", "Effort") to 1)
    IssueType.entries.forEach { t ->
      val subset = logs.filter { it.issueTypeEnum == t }
      val pct = if (logs.isNotEmpty()) "${(subset.size * 100) / logs.size}%" else "0%"
      val eff = WorkLog.formatEffort(subset.sumOf { it.effectiveEffortSeconds }).ifEmpty { "0mn" }
      rows.add(listOf(t.label, subset.size.toString(), pct, eff) to 0)
    }

    rows.add(listOf("", "", "", "") to 0)
    rows.add(listOf("Department Workload", "Tasks", "Real Emerg.", "Effort") to 1)
    logs.groupBy { it.department }
      .entries.sortedByDescending { it.value.size }
      .forEach { (dept, list) ->
        val real = list.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
        val eff = WorkLog.formatEffort(list.sumOf { it.effectiveEffortSeconds }).ifEmpty { "0mn" }
        rows.add(listOf(dept, list.size.toString(), real.toString(), eff) to 0)
      }

    return buildWorksheetXml(
      colWidths = listOf(30, 14, 16, 16),
      rows = rows,
    )
  }

  private fun buildWorksheetXml(
    colWidths: List<Int>,
    rows: List<Pair<List<String>, Int>>,
  ): String {
    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
      append("<cols>")
      colWidths.forEachIndexed { idx, w ->
        val colIdx = idx + 1
        append("""<col min="$colIdx" max="$colIdx" width="$w" customWidth="1"/>""")
      }
      append("</cols>")
      append("<sheetData>")
      rows.forEachIndexed { rowIdx, (cells, styleId) ->
        val rNum = rowIdx + 1
        append("""<row r="$rNum">""")
        cells.forEachIndexed { colIdx, value ->
          val ref = "${colLetter(colIdx)}$rNum"
          append("""<c r="$ref" t="inlineStr" s="$styleId"><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>""")
        }
        append("</row>")
      }
      append("</sheetData>")
      append("</worksheet>")
    }
  }

  private fun colLetter(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
      sb.insert(0, ('A' + (n % 26)))
      n = (n / 26) - 1
    }
    return sb.toString()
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

  private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

  private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

  private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Work Logs" sheetId="1" r:id="rId1"/>
    <sheet name="Summary" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

  private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

  private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF1F5F9"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border/>
    <border><bottom style="thin"><color rgb="FFCBD5E1"/></bottom></border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
  </cellXfs>
</styleSheet>"""
}
