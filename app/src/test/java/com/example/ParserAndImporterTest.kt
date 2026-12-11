package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.domain.DocxManager
import com.example.domain.OrgImportMode
import com.example.domain.OrgImporter
import com.example.domain.TagParser
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.RoleItem
import com.example.model.WorkStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ParserAndImporterTest {

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun tag_parser_handles_invalid_incomplete_and_rich_inputs() {
    val empty = TagParser.parse("   ")
    assertEquals("", empty.summary)
    assertEquals("GENERAL", empty.department)
    assertEquals(0L, empty.effortSeconds)

    val rich = TagParser.parse(
      input = "Rewire rack B @Sara Noor @ROLE:Engineer @reminder:Verify fiber tomorrow /project /effort:1.5h /status:WAITING",
      knownPeople = listOf(Colleague(id = "p1", name = "Sara Noor", mentionKey = "SARA NOOR", roles = listOf("Engineer"), department = "NETWORK")),
      knownDepartments = listOf(DepartmentItem(id = "d1", name = "NETWORK")),
      knownRoles = listOf(RoleItem(id = "r1", name = "Engineer")),
    )
    assertEquals("Rewire rack B", rich.summary)
    assertEquals("NETWORK", rich.department)
    assertEquals(IssueType.PROJECT, rich.issueType)
    assertEquals(WorkStatus.WAITING, rich.status)
    assertEquals(5400L, rich.effortSeconds)
    assertEquals(45L, TagParser.parseDurationSeconds("45s"))
    assertEquals(null, TagParser.parseDurationSeconds("not-a-duration"))
    assertTrue(rich.reminderRequested)
    assertEquals("Verify fiber tomorrow", rich.reminderText)
    assertTrue(rich.customTags.contains("ROLE:Engineer"))
  }

  @Test
  fun org_importer_handles_quoted_csv_sections_and_mode_filters() {
    val sectionedFile = File(context.cacheDir, "org_sectioned.txt").apply {
      writeText(
        """
        # DEPARTMENTS
        FINANCE, Accounting
        SHOWROOM

        # ROLES
        Manager
        Cashier

        # PEOPLE
        "Pharah, Boss", MANAGEMENT, Manager|Director, "Approves IT, budgets"
        """.trimIndent()
      )
    }
    val preview = OrgImporter.parseOrgFile(context, Uri.fromFile(sectionedFile), OrgImportMode.PEOPLE_AND_ORG)
    assertTrue(preview.departments.any { it.name == "MANAGEMENT" })
    assertTrue(preview.departments.any { it.name.startsWith("FINANCE") })
    assertTrue(preview.roles.any { it.name == "Director" })
    assertEquals(1, preview.people.size)
    assertEquals("Pharah, Boss", preview.people.first().name)
    assertEquals("Approves IT, budgets", preview.people.first().notes)

    val rolesOnlyFile = File(context.cacheDir, "roles.csv").apply {
      writeText("Role\nTechnician, Support Lead\nTechnician\nBuyer")
    }
    val rolesPreview = OrgImporter.parseOrgFile(context, Uri.fromFile(rolesOnlyFile), OrgImportMode.ROLES_ONLY)
    assertEquals(listOf("Technician", "Support Lead", "Buyer"), rolesPreview.roles.map { it.name })
  }

  @Test
  fun docx_and_xlsx_importers_handle_date_headings_short_lines_and_invalid_archives() {
    val txtLog = File(context.cacheDir, "work_notes.txt").apply {
      writeText(
        """
        PHIFA IT OPERATIONS
        2026-12-03
        • Fixed firewall port @IT /real /effort:20mn
        x
        [09:30] Checked receipt printer
        """.trimIndent()
      )
    }
    val items = DocxManager.importFromUri(context, Uri.fromFile(txtLog), emptyList())
    assertEquals(2, items.size)
    assertEquals("2026-12-03", items[0].date.toString())
    assertEquals(1200L, items[0].parsed.effortSeconds)
    assertEquals("Checked receipt printer", items[1].parsed.summary)

    val corruptXlsx = File(context.cacheDir, "not_xlsx.xlsx").apply { writeText("plain text not zip") }
    assertThrows(IllegalArgumentException::class.java) {
      OrgImporter.parseWorkLogsFromXlsx(context, Uri.fromFile(corruptXlsx), emptyList())
    }
  }
}
