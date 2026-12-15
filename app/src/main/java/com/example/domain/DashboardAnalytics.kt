package com.example.domain

import com.example.model.Colleague
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.WorkLog
import com.example.model.WorkStatus
import com.example.ui.DashboardMetrics
import com.example.ui.DashboardTimeframe
import com.example.ui.DayLoad
import com.example.ui.DepartmentLoad
import com.example.ui.PersonLoad
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

data class TodayActivitySummary(
  val dateKey: String = "",
  val logCount: Int = 0,
  val totalEffortSeconds: Long = 0L,
  val completedCount: Int = 0,
  val inProgressCount: Int = 0,
  val waitingCount: Int = 0,
  val pendingCount: Int = 0,
  val realEmergencyCount: Int = 0,
  val manufacturedEmergencyCount: Int = 0,
  val emergencyCount: Int = 0,
  val routineCount: Int = 0,
  val projectCount: Int = 0,
  val photoEvidenceLogCount: Int = 0,
)

data class DailyTimelineEntry(
  val logId: String,
  val summary: String,
  val dateKey: String,
  val isToday: Boolean,
  val department: String,
  val peopleTags: List<String>,
  val issueType: IssueType,
  val status: WorkStatus,
  val effortSeconds: Long,
  val attachmentCount: Int,
  val timeLabel: String?,
  val sortOrderEpochMs: Long,
)

data class ProductivityInsights(
  val activeDaysCount: Int = 0,
  val avgLogsPerActiveDay: Double = 0.0,
  val totalEffortSeconds: Long = 0L,
  val mostActiveWeekday: String? = null,
  val mostActiveWeekdayCount: Int = 0,
  val mostSupportedDepartment: String? = null,
  val mostSupportedDepartmentCount: Int = 0,
  val mostCommonCategory: IssueType? = null,
  val mostCommonCategoryCount: Int = 0,
  val completedCount: Int = 0,
  val pendingCount: Int = 0,
  val completionRatePercent: Int? = null,
)

data class MetricComparison(
  val currentValue: Long = 0L,
  val previousValue: Long = 0L,
  val delta: Long = 0L,
  val percentChange: Int? = null,
)

data class PeriodComparisonSummary(
  val hasComparison: Boolean = false,
  val volume: MetricComparison = MetricComparison(),
  val effortSeconds: MetricComparison = MetricComparison(),
  val emergencies: MetricComparison = MetricComparison(),
  val completedTasks: MetricComparison = MetricComparison(),
)

data class CategoryLoad(
  val issueType: IssueType,
  val count: Int,
  val seconds: Long,
  val fraction: Float,
)

data class OpsPulseSummary(
  val topDepartments: List<DepartmentLoad> = emptyList(),
  val topCategories: List<CategoryLoad> = emptyList(),
  val emergencyCount: Int = 0,
  val routineAndProjectCount: Int = 0,
  val emergencySharePercent: Int? = null,
  val recurringDepartments: List<DepartmentLoad> = emptyList(),
  val recurringRequesters: List<PersonLoad> = emptyList(),
)

object DashboardAnalytics {

  private val DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE
  private val MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM")
  private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

  fun calculateSafePercentChange(current: Long, previous: Long): Int? {
    if (previous <= 0L) return null
    val diff = current - previous
    return ((diff.toDouble() * 100.0) / previous.toDouble()).roundToInt()
  }

  fun extractReliableTimeLabel(
    log: WorkLog,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String? {
    // Imported historical logs use a synthetic placeholder 09:00 in MainViewModel; do not present it as real event time.
    if (log.sourceEnum != LogSource.CHAT) return null
    if (log.createdAtEpochMs <= 0L) return null
    val zdt = runCatching {
      Instant.ofEpochMilli(log.createdAtEpochMs).atZone(zoneId)
    }.getOrNull() ?: return null
    val createdDateKey = zdt.toLocalDate().format(DATE_FMT)
    if (log.dateKey.isNotBlank() && createdDateKey != log.dateKey) return null
    return zdt.toLocalTime().format(TIME_FMT)
  }

  fun computeMetrics(
    allLogs: List<WorkLog>,
    people: List<Colleague>,
    timeframe: DashboardTimeframe,
    today: LocalDate = LocalDate.now(),
    locale: Locale = Locale.ENGLISH,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): DashboardMetrics {
    val todayStr = today.format(DATE_FMT)
    val (mon, sat) = DocxManager.weekBoundsMonToSat(today)
    val monStr = mon.format(DATE_FMT)
    val satStr = sat.format(DATE_FMT)
    val prevMon = mon.minusWeeks(1)
    val prevSat = sat.minusWeeks(1)
    val prevMonStr = prevMon.format(DATE_FMT)
    val prevSatStr = prevSat.format(DATE_FMT)

    val currentMonthKey = today.format(MONTH_FMT)
    val prevMonthKey = YearMonth.from(today).minusMonths(1).format(MONTH_FMT)

    val filtered = when (timeframe) {
      DashboardTimeframe.WEEK -> allLogs.filter { it.dateKey in monStr..satStr }
      DashboardTimeframe.MONTH -> allLogs.filter { logMonthKey(it) == currentMonthKey }
      DashboardTimeframe.ALL -> allLogs
    }

    val prevLogs = when (timeframe) {
      DashboardTimeframe.WEEK -> allLogs.filter { it.dateKey in prevMonStr..prevSatStr }
      DashboardTimeframe.MONTH -> allLogs.filter { logMonthKey(it) == prevMonthKey }
      DashboardTimeframe.ALL -> emptyList()
    }
    val hasComparison = timeframe != DashboardTimeframe.ALL && (filtered.isNotEmpty() || prevLogs.isNotEmpty())

    val totalSec = filtered.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L)
    val totalMin = totalSec / 60L
    val realLogs = filtered.filter { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
    val manufLogs = filtered.filter { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }
    val routineLogs = filtered.filter { it.issueTypeEnum == IssueType.ROUTINE }
    val projectLogs = filtered.filter { it.issueTypeEnum == IssueType.PROJECT }
    val realSec = realLogs.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L)

    val completedLogs = filtered.filter { it.statusEnum == WorkStatus.DONE }
    val pendingLogs = filtered.filter { it.statusEnum != WorkStatus.DONE }

    val deptGroups = filtered.groupBy { it.department.ifBlank { "GENERAL" } }
      .map { (dept, list) ->
        val secs = list.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L)
        DepartmentLoad(
          department = dept,
          count = list.size,
          minutes = secs / 60L,
          seconds = secs,
          fraction = if (filtered.isNotEmpty()) list.size.toFloat() / filtered.size else 0f,
        )
      }
      .sortedWith(compareByDescending<DepartmentLoad> { it.count }.thenByDescending { it.seconds }.thenBy { it.department })

    val weeklyCadence = (0L..5L).map { offset ->
      val d = mon.plusDays(offset)
      val dKey = d.format(DATE_FMT)
      val dayLogs = allLogs.filter { it.dateKey == dKey }
      DayLoad(
        dayShort = d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
        dateKey = dKey,
        count = dayLogs.size,
        realEmergencies = dayLogs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY },
        manufacturedEmergencies = dayLogs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY },
      )
    }

    val peopleByKey = people.associateBy { it.mentionKey.uppercase() }
    val peopleByName = people.associateBy { it.name.uppercase() }
    val personCounts = mutableMapOf<String, MutableList<WorkLog>>()
    for (log in filtered) {
      for (tag in log.peopleTags) {
        val key = tag.trim().uppercase()
        if (key.isNotEmpty()) {
          personCounts.getOrPut(key) { mutableListOf() }.add(log)
        }
      }
    }
    val allPersonLoads = personCounts.map { (key, list) ->
      val matched = peopleByKey[key] ?: peopleByName[key]
      PersonLoad(
        name = matched?.name ?: key,
        role = matched?.let { "${it.department} • ${it.rolesSummary}" } ?: "Unassigned Role",
        count = list.size,
        realEmergencies = list.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY },
        manufacturedEmergencies = list.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY },
      )
    }.sortedWith(compareByDescending<PersonLoad> { it.count }.thenBy { it.name })
    val topPeople = allPersonLoads.take(8)

    // 2.1 Today's activity — at a glance
    val todayLogs = allLogs.filter { it.dateKey == todayStr }
    val todayInProgress = todayLogs.count { it.statusEnum == WorkStatus.IN_PROGRESS }
    val todayWaiting = todayLogs.count { it.statusEnum == WorkStatus.WAITING }
    val todayReal = todayLogs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
    val todayManuf = todayLogs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }
    val todaySummary = TodayActivitySummary(
      dateKey = todayStr,
      logCount = todayLogs.size,
      totalEffortSeconds = todayLogs.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L),
      completedCount = todayLogs.count { it.statusEnum == WorkStatus.DONE },
      inProgressCount = todayInProgress,
      waitingCount = todayWaiting,
      pendingCount = todayInProgress + todayWaiting,
      realEmergencyCount = todayReal,
      manufacturedEmergencyCount = todayManuf,
      emergencyCount = todayReal + todayManuf,
      routineCount = todayLogs.count { it.issueTypeEnum == IssueType.ROUTINE },
      projectCount = todayLogs.count { it.issueTypeEnum == IssueType.PROJECT },
      photoEvidenceLogCount = todayLogs.count { it.attachmentPaths.isNotEmpty() },
    )

    // 2.2 Daily activity timeline (chronological per date, real timestamps only)
    val timelineSource = when (timeframe) {
      DashboardTimeframe.WEEK -> (todayLogs + filtered).distinctBy { it.id }
      else -> filtered
    }
    val timelineEntries = timelineSource
      .map { log ->
        val timeLabel = extractReliableTimeLabel(log, zoneId)
        val sortEpoch = if (timeLabel != null && log.createdAtEpochMs > 0L) {
          log.createdAtEpochMs
        } else {
          Long.MAX_VALUE
        }
        DailyTimelineEntry(
          logId = log.id,
          summary = log.summary.ifBlank { log.rawText },
          dateKey = log.dateKey,
          isToday = log.dateKey == todayStr,
          department = log.department.ifBlank { "GENERAL" },
          peopleTags = log.peopleTags,
          issueType = log.issueTypeEnum,
          status = log.statusEnum,
          effortSeconds = log.effectiveEffortSeconds,
          attachmentCount = log.attachmentPaths.size,
          timeLabel = timeLabel,
          sortOrderEpochMs = sortEpoch,
        )
      }
      .sortedWith(
        compareByDescending<DailyTimelineEntry> { it.dateKey }
          .thenBy { it.sortOrderEpochMs }
          .thenBy { it.logId }
      )

    // 2.3 Personal productivity insights
    val parsedDates = filtered.mapNotNull { entry ->
      runCatching { LocalDate.parse(entry.dateKey, DATE_FMT) }.getOrNull()
    }
    val activeDaysCount = parsedDates.distinct().size
    val avgLogsPerActiveDay = if (activeDaysCount > 0) {
      filtered.size.toDouble() / activeDaysCount.toDouble()
    } else 0.0
    val topWeekdayGroup = parsedDates.groupBy { it.dayOfWeek }
      .maxWithOrNull(
        compareBy<Map.Entry<java.time.DayOfWeek, List<LocalDate>>> { it.value.size }
          .thenByDescending { -it.key.value }
      )
    val categoryLoads = IssueType.entries
      .map { type ->
        val matching = filtered.filter { it.issueTypeEnum == type }
        val secs = matching.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L)
        CategoryLoad(
          issueType = type,
          count = matching.size,
          seconds = secs,
          fraction = if (filtered.isNotEmpty()) matching.size.toFloat() / filtered.size.toFloat() else 0f,
        )
      }
      .filter { it.count > 0 }
      .sortedWith(compareByDescending<CategoryLoad> { it.count }.thenByDescending { it.seconds })

    val topDept = deptGroups.firstOrNull()
    val topCategory = categoryLoads.firstOrNull()
    val completionPct = if (filtered.isNotEmpty()) {
      ((completedLogs.size * 100.0) / filtered.size.toDouble()).roundToInt()
    } else null

    val productivityInsights = ProductivityInsights(
      activeDaysCount = activeDaysCount,
      avgLogsPerActiveDay = avgLogsPerActiveDay,
      totalEffortSeconds = totalSec,
      mostActiveWeekday = topWeekdayGroup?.key?.getDisplayName(TextStyle.FULL, locale),
      mostActiveWeekdayCount = topWeekdayGroup?.value?.size ?: 0,
      mostSupportedDepartment = topDept?.department,
      mostSupportedDepartmentCount = topDept?.count ?: 0,
      mostCommonCategory = topCategory?.issueType,
      mostCommonCategoryCount = topCategory?.count ?: 0,
      completedCount = completedLogs.size,
      pendingCount = pendingLogs.size,
      completionRatePercent = completionPct,
    )

    // 2.4 Period comparisons
    val prevSec = prevLogs.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L)
    val prevReal = prevLogs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
    val prevManuf = prevLogs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }
    val prevCompleted = prevLogs.count { it.statusEnum == WorkStatus.DONE }
    val curEmergencies = realLogs.size + manufLogs.size
    val prevEmergencies = prevReal + prevManuf

    val periodComparison = PeriodComparisonSummary(
      hasComparison = hasComparison,
      volume = buildComparison(filtered.size.toLong(), prevLogs.size.toLong()),
      effortSeconds = buildComparison(totalSec, prevSec),
      emergencies = buildComparison(curEmergencies.toLong(), prevEmergencies.toLong()),
      completedTasks = buildComparison(completedLogs.size.toLong(), prevCompleted.toLong()),
    )

    // 2.5 IT Operations Pulse
    val routineAndProjectCount = routineLogs.size + projectLogs.size
    val emergencySharePct = if (filtered.isNotEmpty()) {
      ((curEmergencies * 100.0) / filtered.size.toDouble()).roundToInt()
    } else null

    val opsPulse = OpsPulseSummary(
      topDepartments = deptGroups.take(4),
      topCategories = categoryLoads,
      emergencyCount = curEmergencies,
      routineAndProjectCount = routineAndProjectCount,
      emergencySharePercent = emergencySharePct,
      recurringDepartments = deptGroups.filter { it.count >= 2 }.take(4),
      recurringRequesters = allPersonLoads.filter { it.count >= 2 }.take(4),
    )

    // 2.6 Executive Summary (10 data-backed sections)
    val periodRangeLabel = when (timeframe) {
      DashboardTimeframe.WEEK -> "${timeframe.label}: $monStr to $satStr"
      DashboardTimeframe.MONTH -> "${timeframe.label}: $currentMonthKey"
      DashboardTimeframe.ALL -> {
        val dates = filtered.mapNotNull { it.dateKey.takeIf { d -> d.length >= 10 } }.sorted()
        if (dates.isNotEmpty()) "${timeframe.label}: ${dates.first()} to ${dates.last()}" else timeframe.label
      }
    }
    val effortText = WorkLog.formatEffort(totalSec).ifEmpty { "0mn" }
    val deptText = deptGroups.take(5).joinToString(", ") { "${it.department} (${it.count})" }
      .ifEmpty { "None recorded" }
    val categoryText = categoryLoads.joinToString(", ") { "${it.issueType.shortLabel}: ${it.count}" }
      .ifEmpty { "None recorded" }

    val highlightLogs = filtered
      .sortedWith(
        compareBy<WorkLog> {
          when (it.issueTypeEnum) {
            IssueType.REAL_EMERGENCY -> 0
            IssueType.PROJECT -> 1
            IssueType.MANUFACTURED_EMERGENCY -> 2
            IssueType.ROUTINE -> 3
          }
        }.thenByDescending { it.dateKey }.thenByDescending { it.createdAtEpochMs }
      )
      .take(5)

    val bossReport = buildString {
      appendLine("PHIFA IT PROGRESS REPORT")
      appendLine("Company: Phifa (dipcoparts.sa)")
      appendLine("1. Period: $periodRangeLabel")
      appendLine("2. Total Work Logs: ${filtered.size}")
      appendLine("3. Total Recorded Effort: $effortText (sum of optional logged durations)")
      appendLine("4. Completion Status: Done ${completedLogs.size} | Pending ${pendingLogs.size}")
      appendLine("5. Emergency Interventions: $curEmergencies total (Real: ${realLogs.size} | Manufactured: ${manufLogs.size})")
      appendLine("6. Departments Supported: $deptText")
      appendLine("7. Main Issue Categories: $categoryText")
      appendLine("8. Key Highlights:")
      if (highlightLogs.isEmpty()) {
        appendLine("   • No entries recorded in this period.")
      } else {
        highlightLogs.forEach { entry ->
          val eff = WorkLog.formatEffort(entry.effectiveEffortSeconds)
          val effNote = if (eff.isNotEmpty()) " [$eff]" else ""
          appendLine("   • [${entry.dateKey}] ${entry.summary} (${entry.department})$effNote")
        }
      }
      appendLine("9. Outstanding / Pending Tasks:")
      if (pendingLogs.isEmpty()) {
        appendLine("   • None outstanding in this period.")
      } else {
        pendingLogs.take(5).forEach { entry ->
          appendLine("   • [${entry.dateKey}] ${entry.summary} (${entry.statusEnum.label}, ${entry.department})")
        }
      }
      if (hasComparison) {
        val prevLabel = if (timeframe == DashboardTimeframe.WEEK) "previous week" else "previous month"
        appendLine("10. Period Change vs. $prevLabel:")
        appendLine("   • Volume: ${formatComparisonForReport(periodComparison.volume, isEffort = false)}")
        appendLine("   • Recorded Effort: ${formatComparisonForReport(periodComparison.effortSeconds, isEffort = true)}")
        appendLine("   • Emergencies: ${formatComparisonForReport(periodComparison.emergencies, isEffort = false)}")
        appendLine("   • Completed: ${formatComparisonForReport(periodComparison.completedTasks, isEffort = false)}")
      }
    }.trimEnd()

    return DashboardMetrics(
      todayCount = todayLogs.size,
      weekCount = allLogs.count { it.dateKey in monStr..satStr },
      filteredCount = filtered.size,
      filteredEffortMinutes = totalMin,
      filteredTotalSeconds = totalSec,
      realEmergencies = realLogs.size,
      manufacturedEmergencies = manufLogs.size,
      routineCount = routineLogs.size,
      projectCount = projectLogs.size,
      realMinutes = realSec / 60L,
      realSeconds = realSec,
      manufacturedMinutes = manufLogs.sumOf { it.effectiveEffortSeconds } / 60L,
      routineMinutes = routineLogs.sumOf { it.effectiveEffortSeconds } / 60L,
      projectMinutes = projectLogs.sumOf { it.effectiveEffortSeconds } / 60L,
      openRemindersCount = allLogs.count { it.reminderRequested && !it.reminderAddedToCalendar },
      departmentLoads = deptGroups,
      weeklyCadence = weeklyCadence,
      topPeople = topPeople,
      bossReportText = bossReport,
      previousCount = prevLogs.size,
      previousEffortSeconds = prevSec,
      previousRealEmergencies = prevReal,
      previousManufacturedEmergencies = prevManuf,
      hasComparison = hasComparison,
      completedCount = completedLogs.size,
      pendingCount = pendingLogs.size,
      previousCompletedCount = prevCompleted,
      todaySummary = todaySummary,
      timelineEntries = timelineEntries,
      productivityInsights = productivityInsights,
      periodComparison = periodComparison,
      opsPulse = opsPulse,
    )
  }

  private fun logMonthKey(log: WorkLog): String {
    return log.monthKey.ifBlank { log.dateKey.take(7) }
  }

  private fun buildComparison(current: Long, previous: Long): MetricComparison {
    return MetricComparison(
      currentValue = current,
      previousValue = previous,
      delta = current - previous,
      percentChange = calculateSafePercentChange(current, previous),
    )
  }

  private fun formatComparisonForReport(comp: MetricComparison, isEffort: Boolean): String {
    val curText = if (isEffort) WorkLog.formatEffort(comp.currentValue).ifEmpty { "0mn" } else "${comp.currentValue}"
    val prevText = if (isEffort) WorkLog.formatEffort(comp.previousValue).ifEmpty { "0mn" } else "${comp.previousValue}"
    val deltaText = if (isEffort) {
      val sign = if (comp.delta >= 0L) "+" else "-"
      "$sign${WorkLog.formatEffort(kotlin.math.abs(comp.delta)).ifEmpty { "0mn" }}"
    } else {
      val sign = if (comp.delta >= 0L) "+" else ""
      "$sign${comp.delta}"
    }
    val pctText = comp.percentChange?.let { pct ->
      val sign = if (pct > 0) "+" else ""
      ", $sign$pct%"
    } ?: ""
    return "$curText vs $prevText ($deltaText$pctText)"
  }
}
