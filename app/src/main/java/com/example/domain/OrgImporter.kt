package com.example.domain

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStreamReader
import java.time.LocalDate
import java.util.zip.ZipInputStream

enum class OrgImportMode {
  PEOPLE_AND_ORG,
  DEPARTMENTS_ONLY,
  ROLES_ONLY,
}

data class OrgImportPreview(
  val departments: List<DepartmentItem>,
  val roles: List<RoleItem>,
  val people: List<Colleague>,
  val sourceFormat: String,
)

object OrgImporter {

  const val IMPORT_SYNTAX_GUIDE = """Supported File Formats (.txt, .csv, .xlsx):

1) PEOPLE + ROLES (.txt / .csv / .xlsx):
Columns: Name, Department, Roles (pipe | or semicolon ; for multiple), Notes
Example:
Name, Department, Roles, Notes
Boss Pharah, MANAGEMENT, Manager|Approver, Approves IT budgets
Ahmed Ali, SHOWROOM, Showroom Seller|POS Operator, Main showroom desk

2) DEPARTMENTS ONLY (.txt / .csv / .xlsx):
One department per line (or comma-separated / Name, Description):
DIRECTION GENERALE
FINANCE
SHOWROOM
WAREHOUSE

3) ROLES ONLY (.txt / .csv / .xlsx):
One role per line (or comma-separated):
Manager
Showroom Seller
Finance Officer

4) SECTIONED TEXT (.txt):
# DEPARTMENTS
FINANCE
SHOWROOM

# ROLES
Manager

# PEOPLE
Boss Pharah, MANAGEMENT, Manager|Director"""

  const val SAMPLE_ORG_TEMPLATE = """Name, Department, Roles, Notes
Boss Pharah, MANAGEMENT, Manager|Director, Approves IT purchases
Ahmed Ali, SHOWROOM, Showroom Seller|Cashier, Main counter POS
Sara Noor, FINANCE, Finance Officer|Accountant, Invoice & UPS requisitions
Khalid Omar, WAREHOUSE, Warehouse Staff, Barcode scanner & dispatch
"""

  fun parseOrgFile(
    context: Context,
    uri: Uri,
    mode: OrgImportMode = OrgImportMode.PEOPLE_AND_ORG,
  ): OrgImportPreview {
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: error("Unable to open selected file.")

    val isXlsx = isZipArchive(rawBytes)
    if (isXlsx) {
      val rows = readXlsxRows(rawBytes)
      return when (mode) {
        OrgImportMode.DEPARTMENTS_ONLY -> parseRowsAsDepartmentsOnly(rows, "Excel (.xlsx)")
        OrgImportMode.ROLES_ONLY -> parseRowsAsRolesOnly(rows, "Excel (.xlsx)")
        OrgImportMode.PEOPLE_AND_ORG -> parseTableRowsToOrg(rows, "Excel (.xlsx)")
      }
    }

    val lines = BufferedReader(InputStreamReader(ByteArrayInputStream(rawBytes), Charsets.UTF_8))
      .readLines()
    return when (mode) {
      OrgImportMode.ROLES_ONLY -> {
        val roleNames = lines
          .flatMap { it.split(',') }
          .map { it.trim().trim('"', '\'') }
          .filter {
            it.isNotEmpty() && !it.startsWith("#") &&
              !it.equals("role", true) && !it.equals("roles", true)
          }
          .distinctBy { it.lowercase() }
        OrgImportPreview(
          departments = emptyList(),
          roles = roleNames.map { RoleItem(name = it.take(60)) },
          people = emptyList(),
          sourceFormat = "Roles (.txt/.csv)",
        )
      }
      OrgImportMode.DEPARTMENTS_ONLY -> {
        val rows = lines
          .map { it.trim() }
          .filter { it.isNotEmpty() && !it.startsWith("#") }
          .flatMap { line ->
            val cols = parseCsvLine(line)
            if (cols.size == 1) listOf(cols)
            else if (cols.size == 2 && !cols[1].contains("|")) listOf(cols)
            else cols.map { listOf(it) }
          }
        parseRowsAsDepartmentsOnly(rows, "Departments (.txt/.csv)")
      }
      OrgImportMode.PEOPLE_AND_ORG -> parseTextLinesToOrg(lines)
    }
  }

  private fun parseRowsAsDepartmentsOnly(rows: List<List<String>>, format: String): OrgImportPreview {
    val seen = linkedSetOf<String>()
    val depts = mutableListOf<DepartmentItem>()
    for ((index, row) in rows.withIndex()) {
      val first = row.firstOrNull()?.trim()?.trim('"', '\'').orEmpty()
      if (first.isEmpty() || first.startsWith("#")) continue
      val lower = first.lowercase()
      if (index == 0 && lower in listOf("department", "departments", "dept", "département", "départements", "name", "nom")) {
        continue
      }
      val upperName = first.uppercase().take(48)
      if (seen.add(upperName)) {
        val desc = row.getOrNull(1)?.trim()?.trim('"', '\'')?.take(200)?.takeIf { it.isNotEmpty() }
        depts.add(DepartmentItem(name = upperName, description = desc))
      }
    }
    return OrgImportPreview(
      departments = depts,
      roles = emptyList(),
      people = emptyList(),
      sourceFormat = format,
    )
  }

  private fun parseRowsAsRolesOnly(rows: List<List<String>>, format: String): OrgImportPreview {
    val seen = linkedSetOf<String>()
    val roles = mutableListOf<RoleItem>()
    for ((index, row) in rows.withIndex()) {
      val first = row.firstOrNull()?.trim()?.trim('"', '\'').orEmpty()
      if (first.isEmpty() || first.startsWith("#")) continue
      val lower = first.lowercase()
      if (index == 0 && lower in listOf("role", "roles", "rôle", "rôles", "name", "title")) {
        continue
      }
      val cleanName = first.take(60)
      if (seen.add(cleanName.lowercase())) {
        val desc = row.getOrNull(1)?.trim()?.trim('"', '\'')?.take(200)?.takeIf { it.isNotEmpty() }
        roles.add(RoleItem(name = cleanName, description = desc))
      }
    }
    return OrgImportPreview(
      departments = emptyList(),
      roles = roles,
      people = emptyList(),
      sourceFormat = format,
    )
  }

  fun parseWorkLogsFromXlsx(
    context: Context,
    uri: Uri,
    knownPeople: List<Colleague>,
  ): List<ParsedImportItem> {
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: error("Unable to open Excel file.")
    require(isZipArchive(rawBytes)) { "Selected file is not a valid .xlsx Excel workbook." }

    val rows = readXlsxRows(rawBytes)
    if (rows.isEmpty()) return emptyList()

    val header = rows.first().map { it.trim().lowercase() }
    val hasHeader = header.any {
      it in listOf("summary", "task", "description", "work", "date", "department", "issue")
    }
    val dataRows = if (hasHeader) rows.drop(1) else rows

    val dateCol = header.indexOfFirst { "date" in it }.takeIf { hasHeader && it >= 0 } ?: 0
    val taskCol = header.indexOfFirst { "summary" in it || "task" in it || "desc" in it || "work" in it }
      .takeIf { hasHeader && it >= 0 } ?: 1
    val deptCol = header.indexOfFirst { "dept" in it || "department" in it }
      .takeIf { hasHeader && it >= 0 } ?: 2
    val issueCol = header.indexOfFirst { "issue" in it || "type" in it || "emerg" in it }
      .takeIf { hasHeader && it >= 0 } ?: 3
    val peopleCol = header.indexOfFirst { "people" in it || "person" in it || "who" in it }
      .takeIf { hasHeader && it >= 0 } ?: 4
    val effortCol = header.indexOfFirst { "effort" in it || "min" in it || "time" in it || "dur" in it }
      .takeIf { hasHeader && it >= 0 } ?: 5

    return dataRows.mapIndexedNotNull { idx, row ->
      val taskText = row.getOrNull(taskCol)?.trim().orEmpty()
      if (taskText.length < 2) return@mapIndexedNotNull null

      val dateRaw = row.getOrNull(dateCol)?.trim().orEmpty()
      val parsedDate = runCatching { LocalDate.parse(dateRaw.take(10)) }.getOrNull() ?: LocalDate.now()

      val deptRaw = row.getOrNull(deptCol)?.trim().orEmpty()
      val issueRaw = row.getOrNull(issueCol)?.trim().orEmpty()
      val peopleRaw = row.getOrNull(peopleCol)?.trim().orEmpty()
      val effortRawStr = row.getOrNull(effortCol)?.trim().orEmpty()
      val effortSeconds = TagParser.parseDurationSeconds(effortRawStr)
        ?: effortRawStr.toLongOrNull()?.let { it.coerceAtLeast(0L) * 60L }

      val syntheticLine = buildString {
        append(taskText)
        if (deptRaw.isNotEmpty() && "@" !in taskText) append(" @department:${deptRaw.uppercase()}")
        if (issueRaw.isNotEmpty()) append(" @ISSUE: $issueRaw")
        if (peopleRaw.isNotEmpty()) {
          peopleRaw.split('|', ';', ',').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
            append(" @$it")
          }
        }
      }
      val parsed = TagParser.parse(
        input = syntheticLine,
        knownPeople = knownPeople,
        defaultEffortSeconds = effortSeconds,
      )
      ParsedImportItem(
        id = "xlsx_log_$idx",
        date = parsedDate,
        parsed = parsed,
        selected = true,
      )
    }
  }

  private fun parseTextLinesToOrg(lines: List<String>): OrgImportPreview {
    val deptSet = linkedSetOf<String>()
    val roleSet = linkedSetOf<String>()
    val peopleList = mutableListOf<Colleague>()

    var activeSection = "AUTO"
    val csvRows = mutableListOf<List<String>>()

    for (raw in lines) {
      val line = raw.trim()
      if (line.isEmpty()) continue
      val upper = line.uppercase()

      if (upper.startsWith("#")) {
        activeSection = when {
          "DEPARTMENT" in upper || "DEPT" in upper -> "DEPARTMENTS"
          "ROLE" in upper -> "ROLES"
          "PEOPLE" in upper || "PERSON" in upper || "STAFF" in upper -> "PEOPLE"
          else -> activeSection
        }
        continue
      }

      when (activeSection) {
        "DEPARTMENTS" -> {
          line.split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }.forEach { deptSet.add(it) }
        }
        "ROLES" -> {
          line.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { roleSet.add(it) }
        }
        else -> {
          csvRows.add(parseCsvLine(line))
        }
      }
    }

    val fromTable = parseTableRowsToOrg(csvRows, "Comma-Separated (.txt/.csv)")
    fromTable.departments.forEach { deptSet.add(it.name) }
    fromTable.roles.forEach { roleSet.add(it.name) }
    peopleList.addAll(fromTable.people)

    return OrgImportPreview(
      departments = deptSet.map { DepartmentItem(name = it.take(48)) },
      roles = roleSet.map { RoleItem(name = it.take(60)) },
      people = peopleList,
      sourceFormat = "Comma-Separated / Sectioned (.txt/.csv)",
    )
  }

  private fun parseTableRowsToOrg(rows: List<List<String>>, format: String): OrgImportPreview {
    if (rows.isEmpty()) return OrgImportPreview(emptyList(), emptyList(), emptyList(), format)

    val firstRowLower = rows.first().map { it.trim().lowercase() }
    val hasHeader = firstRowLower.any {
      it in listOf("name", "person", "staff", "department", "dept", "role", "roles")
    }
    val dataRows = if (hasHeader) rows.drop(1) else rows

    val nameIdx = firstRowLower.indexOfFirst { "name" in it || "person" in it || "staff" in it }
      .takeIf { hasHeader && it >= 0 } ?: 0
    val deptIdx = firstRowLower.indexOfFirst { "dept" in it || "department" in it }
      .takeIf { hasHeader && it >= 0 } ?: 1
    val roleIdx = firstRowLower.indexOfFirst { "role" in it || "title" in it || "position" in it }
      .takeIf { hasHeader && it >= 0 } ?: 2
    val notesIdx = firstRowLower.indexOfFirst { "note" in it || "comment" in it }
      .takeIf { hasHeader && it >= 0 } ?: 3

    val deptSet = linkedSetOf<String>()
    val roleSet = linkedSetOf<String>()
    val people = mutableListOf<Colleague>()

    for (row in dataRows) {
      val name = row.getOrNull(nameIdx)?.trim().orEmpty()
      val dept = row.getOrNull(deptIdx)?.trim()?.uppercase()?.take(48).orEmpty().ifEmpty { "GENERAL" }
      val rolesRaw = row.getOrNull(roleIdx)?.trim().orEmpty()
      val notes = row.getOrNull(notesIdx)?.trim()?.takeIf { it.isNotEmpty() }

      if (name.isEmpty()) continue

      val roles = rolesRaw.split('|', ';', '/')
        .map { it.trim().take(60) }
        .filter { it.isNotEmpty() }
        .distinct()
        .ifEmpty { listOf("Staff") }

      if (dept != "GENERAL") deptSet.add(dept)
      roles.forEach { roleSet.add(it) }

      people.add(
        Colleague(
          name = name.take(80),
          mentionKey = name.uppercase().take(80),
          role = roles.joinToString(", ").take(120),
          roles = roles,
          department = dept,
          notes = notes?.take(300),
        )
      )
    }

    return OrgImportPreview(
      departments = deptSet.map { DepartmentItem(name = it) },
      roles = roleSet.map { RoleItem(name = it) },
      people = people,
      sourceFormat = format,
    )
  }

  private fun parseCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    for (ch in line) {
      when {
        ch == '"' -> inQuotes = !inQuotes
        ch == ',' && !inQuotes -> {
          result.add(current.toString().trim())
          current.clear()
        }
        else -> current.append(ch)
      }
    }
    result.add(current.toString().trim())
    return result
  }

  fun isZipArchive(bytes: ByteArray): Boolean {
    return bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
  }

  // Pure Kotlin XLSX reader (sharedStrings.xml + sheet1.xml)
  private fun readXlsxRows(bytes: ByteArray): List<List<String>> {
    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          entries[entry.name] = zis.readBytes()
        }
        entry = zis.nextEntry
      }
    }

    val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
    val sheetBytes = entries["xl/worksheets/sheet1.xml"]
      ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }?.value
      ?: error("No worksheet found inside Excel (.xlsx) file.")

    return parseSheetXml(sheetBytes, sharedStrings)
  }

  private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
    val strings = mutableListOf<String>()
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

    var event = parser.eventType
    var currentSi: StringBuilder? = null
    var insideT = false
    while (event != XmlPullParser.END_DOCUMENT) {
      val name = parser.name?.substringAfter(':') ?: ""
      when (event) {
        XmlPullParser.START_TAG -> {
          if (name == "si") currentSi = StringBuilder()
          else if (name == "t" && currentSi != null) insideT = true
        }
        XmlPullParser.TEXT -> {
          if (insideT) currentSi?.append(parser.text ?: "")
        }
        XmlPullParser.END_TAG -> {
          if (name == "t") insideT = false
          else if (name == "si") {
            strings.add(currentSi?.toString().orEmpty())
            currentSi = null
          }
        }
      }
      event = parser.next()
    }
    return strings
  }

  private fun parseSheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

    var event = parser.eventType
    var currentRow: MutableMap<Int, String>? = null
    var currentColIndex = 0
    var currentType = ""
    var insideValue = false
    var valueBuilder = StringBuilder()

    while (event != XmlPullParser.END_DOCUMENT) {
      val name = parser.name?.substringAfter(':') ?: ""
      when (event) {
        XmlPullParser.START_TAG -> {
          when (name) {
            "row" -> {
              currentRow = mutableMapOf()
              currentColIndex = 0
            }
            "c" -> {
              val ref = parser.getAttributeValue(null, "r") ?: ""
              currentColIndex = if (ref.isNotEmpty()) columnRefToIndex(ref) else currentColIndex + 1
              currentType = parser.getAttributeValue(null, "t") ?: ""
              valueBuilder = StringBuilder()
            }
            "v", "t" -> {
              if (currentRow != null) insideValue = true
            }
          }
        }
        XmlPullParser.TEXT -> {
          if (insideValue) valueBuilder.append(parser.text ?: "")
        }
        XmlPullParser.END_TAG -> {
          when (name) {
            "v", "t" -> insideValue = false
            "c" -> {
              val rawVal = valueBuilder.toString().trim()
              val resolved = when (currentType) {
                "s" -> rawVal.toIntOrNull()?.let { idx -> sharedStrings.getOrNull(idx) } ?: rawVal
                else -> rawVal
              }
              currentRow?.put(currentColIndex, resolved)
            }
            "row" -> {
              val map = currentRow
              if (map != null && map.isNotEmpty()) {
                val maxCol = map.keys.maxOrNull() ?: 0
                val list = (0..maxCol).map { col -> map[col].orEmpty() }
                if (list.any { it.isNotBlank() }) rows.add(list)
              }
              currentRow = null
            }
          }
        }
      }
      event = parser.next()
    }
    return rows
  }

  private fun columnRefToIndex(cellRef: String): Int {
    var col = 0
    for (ch in cellRef) {
      if (ch in 'A'..'Z') {
        col = col * 26 + (ch - 'A' + 1)
      } else if (ch in 'a'..'z') {
        col = col * 26 + (ch - 'a' + 1)
      } else {
        break
      }
    }
    return (col - 1).coerceAtLeast(0)
  }
}
