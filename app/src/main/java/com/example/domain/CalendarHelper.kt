package com.example.domain

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.example.model.WorkLog
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object CalendarHelper {

  fun launchGoogleCalendarReminder(context: Context, log: WorkLog): Boolean {
    val startDateTime = resolveReminderTime(log.reminderText)
    val startMillis = startDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val endMillis = startDateTime.plusMinutes(30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val description = buildString {
      append("Phifa IT Ops Reminder\n")
      append("Task: ${log.summary}\n")
      append("Department: ${log.department}\n")
      append("Classification: ${log.issueTypeEnum.label}\n")
      if (log.peopleTags.isNotEmpty()) {
        append("People: ${log.peopleTags.joinToString(", ") { "@$it" }}\n")
      }
      if (!log.reminderText.isNullOrBlank()) {
        append("Note: ${log.reminderText}")
      }
    }

    val intent = Intent(Intent.ACTION_INSERT).apply {
      data = CalendarContract.Events.CONTENT_URI
      putExtra(CalendarContract.Events.TITLE, "[Phifa IT] ${log.summary.take(80)}")
      putExtra(CalendarContract.Events.DESCRIPTION, description)
      putExtra(CalendarContract.Events.EVENT_LOCATION, "Phifa (dipcoparts.sa) - ${log.department}")
      putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
      putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
      putExtra(CalendarContract.Events.HAS_ALARM, true)
    }

    return runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  private fun resolveReminderTime(hint: String?): LocalDateTime {
    val now = LocalDateTime.now()
    val lower = hint?.lowercase().orEmpty()

    var targetDate = when {
      "today" in lower -> LocalDate.now()
      "tomorrow" in lower -> LocalDate.now().plusDays(1)
      "monday" in lower -> LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
      "tuesday" in lower -> LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.TUESDAY))
      "wednesday" in lower -> LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY))
      "thursday" in lower -> LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.THURSDAY))
      "friday" in lower -> LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.FRIDAY))
      "saturday" in lower -> LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
      else -> if (now.hour >= 16) LocalDate.now().plusDays(1) else LocalDate.now()
    }

    // Extract time like "9am", "14:30", "3:15pm"
    val timeMatch = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\b").find(lower)
    val targetTime = if (timeMatch != null) {
      var hour = timeMatch.groupValues[1].toIntOrNull() ?: 9
      val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
      val amPm = timeMatch.groupValues[3]
      if (amPm == "pm" && hour in 1..11) hour += 12
      if (amPm == "am" && hour == 12) hour = 0
      if (hour in 0..23 && minute in 0..59) {
        LocalTime.of(hour, minute)
      } else {
        LocalTime.of(9, 0)
      }
    } else if (targetDate == LocalDate.now()) {
      now.plusHours(1).toLocalTime().withSecond(0).withNano(0)
    } else {
      LocalTime.of(9, 0)
    }

    return LocalDateTime.of(targetDate, targetTime)
  }
}
