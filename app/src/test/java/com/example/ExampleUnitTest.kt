package com.example

import com.example.data.local.AppLanguage
import com.example.domain.DocxManager
import com.example.domain.ExportPeriod
import com.example.domain.ExportScope
import com.example.domain.TagAction
import com.example.domain.TagCategory
import com.example.domain.TagParser
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ExampleUnitTest {

  @Test
  fun parse_tags_and_effort_correctly() {
    val people = listOf(
      Colleague(
        id = "p1",
        name = "Nadia Benali",
        mentionKey = "NADIA BENALI",
        roles = listOf("Director"),
        department = "DIRECTION GENERALE",
      )
    )
    val depts = listOf(DepartmentItem(id = "d1", name = "DIRECTION GENERALE"))
    val roles = listOf(RoleItem(id = "r1", name = "Director"))

    val parsed = TagParser.parse(
      input = "Fix server UPS outage @Nadia Benali /real /effort:45mn /status:IN_PROGRESS",
      knownPeople = people,
      knownDepartments = depts,
      knownRoles = roles,
    )

    assertEquals("Fix server UPS outage", parsed.summary)
    assertEquals("DIRECTION GENERALE", parsed.department)
    assertEquals(IssueType.REAL_EMERGENCY, parsed.issueType)
    assertEquals(listOf("Nadia Benali"), parsed.peopleTags)
    assertEquals(2700L, parsed.effortSeconds)
    assertEquals(WorkStatus.IN_PROGRESS, parsed.status)
  }

  @Test
  fun parse_optional_effort_defaults_to_zero() {
    val parsed = TagParser.parse("Quick check printer /routine")
    assertEquals(0L, parsed.effortSeconds)
    assertEquals(IssueType.ROUTINE, parsed.issueType)
  }

  @Test
  fun at_suggestions_pull_from_existing_lists_and_filter_prefix() {
    val depts = listOf(
      DepartmentItem(id = "d1", name = "DIRECTION GENERALE"),
      DepartmentItem(id = "d2", name = "FINANCE"),
    )
    val people = listOf(
      Colleague(id = "p1", name = "Karim", mentionKey = "KARIM", roles = listOf("Seller"), department = "SHOWROOM")
    )
    val roles = listOf(RoleItem(id = "r1", name = "Director"))

    val input = "Meeting @direc"
    val active = TagParser.suggestionsForInput(
      text = input,
      cursorPosition = input.length,
      colleagues = people,
      customDepartments = depts,
      customRoles = roles,
      language = AppLanguage.ENGLISH,
    )

    assertNotNull(active)
    assertTrue(active!!.items.any { it.category == TagCategory.DEPARTMENT && it.title == "DIRECTION GENERALE" })
    assertTrue(active.items.any { it.category == TagCategory.ROLE && it.title == "Director" })
  }

  @Test
  fun slash_suggestions_include_date_time_and_effort_pickers() {
    val input = "Task /"
    val active = TagParser.suggestionsForInput(
      text = input,
      cursorPosition = input.length,
      colleagues = emptyList(),
      customDepartments = emptyList(),
      customRoles = emptyList(),
    )

    assertNotNull(active)
    assertTrue(active!!.items.any { it.title == "/date" && it.action == TagAction.PICK_DATE })
    assertTrue(active.items.any { it.title == "/time" && it.action == TagAction.PICK_TIME })
    assertTrue(active.items.any { it.title == "/effort" && it.action == TagAction.PICK_EFFORT })
  }

  @Test
  fun effort_formatting_handles_seconds_minutes_hours() {
    assertEquals("", WorkLog.formatEffort(0L))
    assertEquals("45s", WorkLog.formatEffort(45L))
    assertEquals("15mn", WorkLog.formatEffort(900L))
    assertEquals("1h 30mn", WorkLog.formatEffort(5400L))
  }

  @Test
  fun docx_week_bounds_cover_monday_to_saturday() {
    val wednesday = LocalDate.of(2026, 12, 2)
    val (mon, sat) = DocxManager.weekBoundsMonToSat(wednesday)
    assertEquals(DayOfWeek.MONDAY, mon.dayOfWeek)
    assertEquals(DayOfWeek.SATURDAY, sat.dayOfWeek)
    assertEquals(LocalDate.of(2026, 11, 30), mon)
    assertEquals(LocalDate.of(2026, 12, 5), sat)

    val logs = listOf(
      WorkLog(id = "1", dateKey = "2026-11-30", monthKey = "2026-11", department = "IT"),
      WorkLog(id = "2", dateKey = "2026-12-05", monthKey = "2026-12", department = "FINANCE"),
      WorkLog(id = "3", dateKey = "2026-12-06", monthKey = "2026-12", department = "IT"),
    )
    val weekly = DocxManager.filterLogsForExport(logs, wednesday, ExportPeriod.WEEK_MON_SAT, ExportScope())
    assertEquals(listOf("1", "2"), weekly.map { it.id })
  }
}
