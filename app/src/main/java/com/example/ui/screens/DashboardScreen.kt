package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.DailyTimelineEntry
import com.example.domain.MetricComparison
import com.example.domain.OpsPulseSummary
import com.example.domain.PeriodComparisonSummary
import com.example.domain.ProductivityInsights
import com.example.domain.TodayActivitySummary
import com.example.model.IssueType
import com.example.model.WorkLog
import com.example.model.WorkStatus
import com.example.ui.DashboardMetrics
import com.example.ui.DashboardTimeframe
import com.example.ui.DayLoad
import com.example.ui.DepartmentLoad
import com.example.ui.LogDrillFilter
import com.example.ui.PersonLoad
import com.example.ui.components.DepartmentDemandChart
import com.example.ui.components.IssueSignalDonutChart
import com.example.ui.components.WeeklyCadenceChart
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CrimsonEmergency
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PhifaLogTheme
import com.example.ui.theme.VioletProject
import java.util.Locale

@Composable
fun DashboardScreen(
  metrics: DashboardMetrics,
  timeframe: DashboardTimeframe,
  onSelectTimeframe: (DashboardTimeframe) -> Unit,
  onDrillDown: (LogDrillFilter) -> Unit = {},
  onOpenLogDetail: (String) -> Unit = {},
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current

  val compLabel = when (timeframe) {
    DashboardTimeframe.WEEK -> s.vsPrevWeek
    DashboardTimeframe.MONTH -> s.vsPrevMonth
    DashboardTimeframe.ALL -> ""
  }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 760.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Timeframe selector
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DashboardTimeframe.entries.forEach { tf ->
            val tfLabel = when (tf) {
              DashboardTimeframe.WEEK -> s.tfWeek
              DashboardTimeframe.MONTH -> s.tfMonth
              DashboardTimeframe.ALL -> s.tfAll
            }
            FilterChip(
              selected = timeframe == tf,
              onClick = { onSelectTimeframe(tf) },
              label = { Text(tfLabel) },
            )
          }
        }
      }

      // KPI Grid
      item {
        val effortDisplay = WorkLog.formatEffort(metrics.filteredTotalSeconds).ifEmpty { "0mn" }
        val realEffortDisplay = WorkLog.formatEffort(metrics.realSeconds).ifEmpty { "0mn" }
        val totalEmergencies = metrics.realEmergencies + metrics.manufacturedEmergencies
        val manufacturedPct = if (totalEmergencies > 0) {
          (metrics.manufacturedEmergencies * 100) / totalEmergencies
        } else 0

        val countDelta = metrics.filteredCount - metrics.previousCount
        val realDelta = metrics.realEmergencies - metrics.previousRealEmergencies
        val manufDelta = metrics.manufacturedEmergencies - metrics.previousManufacturedEmergencies
        val effortDeltaSec = metrics.filteredTotalSeconds - metrics.previousEffortSeconds

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            KpiCard(
              title = s.kpiTodayWeek,
              value = "${metrics.todayCount} / ${metrics.weekCount}",
              subtitle = s.kpiMonSatLogged,
              deltaText = if (metrics.hasComparison && compLabel.isNotEmpty()) {
                formatSignedCountDelta(countDelta, compLabel)
              } else null,
              deltaColor = if (countDelta >= 0) EmeraldSuccess else AmberManufactured,
              accent = CobaltLight,
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onDrillDown(LogDrillFilter(pendingOnly = false)) },
            )
            KpiCard(
              title = s.kpiFocusEffort,
              value = effortDisplay,
              subtitle = s.kpiTasksInPeriod(metrics.filteredCount),
              deltaText = if (metrics.hasComparison && compLabel.isNotEmpty()) {
                formatSignedEffortDelta(effortDeltaSec, compLabel)
              } else null,
              deltaColor = if (effortDeltaSec >= 0L) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
              accent = EmeraldSuccess,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            KpiCard(
              title = s.kpiRealEmergencies,
              value = "${metrics.realEmergencies}",
              subtitle = s.kpiCriticalLoad(realEffortDisplay),
              deltaText = if (metrics.hasComparison && compLabel.isNotEmpty()) {
                formatSignedCountDelta(realDelta, compLabel)
              } else null,
              deltaColor = if (realDelta <= 0) EmeraldSuccess else CrimsonEmergency,
              accent = CrimsonEmergency,
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  onDrillDown(LogDrillFilter(issueType = com.example.model.IssueType.REAL_EMERGENCY))
                },
            )
            KpiCard(
              title = s.kpiManufactured,
              value = "${metrics.manufacturedEmergencies}",
              subtitle = if (totalEmergencies > 0) s.kpiPctOfEmergencies(manufacturedPct) else s.kpiNoNoiseYet,
              deltaText = if (metrics.hasComparison && compLabel.isNotEmpty()) {
                formatSignedCountDelta(manufDelta, compLabel)
              } else null,
              deltaColor = if (manufDelta <= 0) EmeraldSuccess else AmberManufactured,
              accent = AmberManufactured,
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  onDrillDown(LogDrillFilter(issueType = com.example.model.IssueType.MANUFACTURED_EMERGENCY))
                },
            )
          }
        }
      }

      // Executive Boss Visibility Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = s.bossCardTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            Text(
              text = s.bossCardSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = {
                  val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Phifa IT Progress Report")
                    putExtra(Intent.EXTRA_TEXT, metrics.bossReportText)
                  }
                  context.startActivity(Intent.createChooser(sendIntent, s.shareReportBtn))
                },
                modifier = Modifier.testTag("share_boss_report_button"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.shareReportBtn)
              }
              OutlinedButton(
                onClick = {
                  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("Phifa Boss Report", metrics.bossReportText))
                  onShowMessage(s.bossCopiedMsg)
                },
                modifier = Modifier.testTag("copy_boss_report_button"),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.copyBriefBtn)
              }
            }
          }
        }
      }

      // 2.1 Today's Activity — At a Glance
      item {
        TodayAtAGlanceCard(
          summary = metrics.todaySummary,
          onPendingClick = { onDrillDown(LogDrillFilter(pendingOnly = true)) },
          onEmergencyClick = { onDrillDown(LogDrillFilter(issueType = IssueType.REAL_EMERGENCY)) },
        )
      }

      // 2.2 Daily Activity Timeline (Chronological, stored dates/timestamps only)
      item {
        DailyTimelineCard(
          entries = metrics.timelineEntries,
          onOpenLogDetail = onOpenLogDetail,
        )
      }

      // Signal vs Noise Donut Chart (Tap to drill down by Issue Type)
      item {
        ChartCard(
          title = s.chartSignalTitle,
          subtitle = "${s.chartSignalSubtitle} • ${s.tapToDrillHint}",
        ) {
          IssueSignalDonutChart(
            realCount = metrics.realEmergencies,
            manufacturedCount = metrics.manufacturedEmergencies,
            routineCount = metrics.routineCount,
            projectCount = metrics.projectCount,
            onIssueClick = { issue ->
              onDrillDown(LogDrillFilter(issueType = issue))
            },
          )
        }
      }

      // Department Demand Chart (Tap to drill down by Department)
      item {
        ChartCard(
          title = s.chartDeptTitle,
          subtitle = "${s.chartDeptSubtitle} • ${s.tapToDrillHint}",
        ) {
          DepartmentDemandChart(
            departments = metrics.departmentLoads,
            onDepartmentClick = { dept ->
              onDrillDown(LogDrillFilter(department = dept))
            },
          )
        }
      }

      // Mon-Sat Weekly Cadence Chart
      item {
        ChartCard(
          title = s.chartCadenceTitle,
          subtitle = s.chartCadenceSubtitle,
        ) {
          WeeklyCadenceChart(days = metrics.weeklyCadence)
        }
      }

      // Top Requesters & Roles (Tap to drill down by Person)
      item {
        ChartCard(
          title = s.chartPeopleTitle,
          subtitle = "${s.chartPeopleSubtitle} • ${s.tapToDrillHint}",
        ) {
          if (metrics.topPeople.isEmpty()) {
            Text(
              text = s.chartPeopleEmpty,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              metrics.topPeople.forEach { person ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                      onDrillDown(LogDrillFilter(personName = person.name))
                    }
                    .padding(vertical = 4.dp)
                    .testTag("chart_person_row_${person.name}"),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(person.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                      text = person.role,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (person.manufacturedEmergencies > 0) {
                      Surface(
                        color = AmberManufactured.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                          Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberManufactured, modifier = Modifier.size(11.dp))
                          Text(
                            text = "${person.manufacturedEmergencies} mfg",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberManufactured,
                          )
                        }
                      }
                    }
                    Surface(
                      color = MaterialTheme.colorScheme.secondaryContainer,
                      shape = RoundedCornerShape(6.dp),
                    ) {
                      Text(
                        text = "${person.count} reqs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      )
                    }
                    Icon(
                      imageVector = Icons.Filled.ChevronRight,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // 2.4 Period-over-Period Comparison (only when a valid previous period applies)
      if (metrics.periodComparison.hasComparison && compLabel.isNotEmpty()) {
        item {
          PeriodComparisonCard(
            comparison = metrics.periodComparison,
            comparisonPeriodLabel = compLabel,
          )
        }
      }

      // 2.3 Personal Workload & Activity Insights
      item {
        ProductivityInsightsCard(insights = metrics.productivityInsights)
      }

      // 2.5 IT Operations Pulse
      item {
        OpsPulseCard(
          pulse = metrics.opsPulse,
          onDepartmentClick = { dept -> onDrillDown(LogDrillFilter(department = dept)) },
          onPersonClick = { person -> onDrillDown(LogDrillFilter(personName = person)) },
          onCategoryClick = { issue -> onDrillDown(LogDrillFilter(issueType = issue)) },
        )
      }
    }
  }
}

private fun formatSignedCountDelta(delta: Int, suffix: String): String {
  val sign = if (delta >= 0) "+" else ""
  return "$sign$delta $suffix"
}

private fun formatSignedEffortDelta(deltaSeconds: Long, suffix: String): String {
  val abs = kotlin.math.abs(deltaSeconds)
  val formatted = WorkLog.formatEffort(abs).ifEmpty { "0mn" }
  val sign = if (deltaSeconds >= 0L) "+" else "-"
  return "$sign$formatted $suffix"
}

@Composable
private fun TodayAtAGlanceCard(
  summary: TodayActivitySummary,
  onPendingClick: () -> Unit,
  onEmergencyClick: () -> Unit,
) {
  val s = LocalAppStrings.current
  val effortStr = WorkLog.formatEffort(summary.totalEffortSeconds).ifEmpty { "0mn" }
  ChartCard(
    title = s.dashTodayTitle,
    subtitle = summary.dateKey,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CompactStatBox(
          label = s.dashTodayLogsLabel,
          value = "${summary.logCount}",
          accent = CobaltLight,
          modifier = Modifier
            .weight(1f)
            .testTag("today_stat_logs"),
        )
        CompactStatBox(
          label = s.dashTodayEffortLabel,
          value = effortStr,
          accent = MaterialTheme.colorScheme.primary,
          modifier = Modifier
            .weight(1f)
            .testTag("today_stat_effort"),
        )
        CompactStatBox(
          label = s.dashTodayPhotosLabel,
          value = "${summary.photoEvidenceLogCount}",
          accent = CobaltLight,
          modifier = Modifier
            .weight(1f)
            .testTag("today_stat_photos"),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CompactStatBox(
          label = s.dashTodayDoneLabel,
          value = "${summary.completedCount}",
          accent = EmeraldSuccess,
          modifier = Modifier
            .weight(1f)
            .testTag("today_stat_completed"),
        )
        CompactStatBox(
          label = s.dashTodayPendingLabel,
          value = "${summary.pendingCount}",
          accent = if (summary.pendingCount > 0) AmberManufactured else EmeraldSuccess,
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = summary.pendingCount > 0) { onPendingClick() }
            .testTag("today_stat_pending"),
        )
        CompactStatBox(
          label = "${s.dashTodayEmergencyLabel} / ${s.dashTodayRoutineLabel}",
          value = "${summary.emergencyCount} / ${summary.routineCount}",
          accent = if (summary.realEmergencyCount > 0) CrimsonEmergency else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = summary.emergencyCount > 0) { onEmergencyClick() }
            .testTag("today_stat_emergency_routine"),
        )
      }
      Text(
        text = s.dashEffortNote,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyTimelineCard(
  entries: List<DailyTimelineEntry>,
  onOpenLogDetail: (String) -> Unit,
) {
  val s = LocalAppStrings.current
  var expanded by remember { mutableStateOf(false) }
  val visibleEntries = if (expanded) entries else entries.take(5)

  ChartCard(
    title = s.dashTimelineTitle,
    subtitle = s.dashTimelineSubtitle,
  ) {
    if (entries.isEmpty()) {
      Text(
        text = s.dashTimelineEmpty,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visibleEntries.forEachIndexed { idx, entry ->
          val issueColor = when (entry.issueType) {
            IssueType.REAL_EMERGENCY -> CrimsonEmergency
            IssueType.MANUFACTURED_EMERGENCY -> AmberManufactured
            IssueType.PROJECT -> VioletProject
            IssueType.ROUTINE -> CobaltLight
          }
          val statusColor = when (entry.status) {
            WorkStatus.DONE -> EmeraldSuccess
            WorkStatus.IN_PROGRESS -> CobaltLight
            WorkStatus.WAITING -> AmberManufactured
          }
          val dateOrTimePrefix = buildString {
            append(if (entry.isToday) s.today else entry.dateKey)
            if (!entry.timeLabel.isNullOrBlank()) {
              append(" • ")
              append(entry.timeLabel)
            }
          }
          val effortStr = WorkLog.formatEffort(entry.effortSeconds)

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
              .clickable { onOpenLogDetail(entry.logId) }
              .padding(horizontal = 10.dp, vertical = 9.dp)
              .testTag("timeline_row_${entry.logId}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = dateOrTimePrefix,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.SemiBold,
                )
                Surface(
                  color = statusColor.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(6.dp),
                ) {
                  Text(
                    text = s.statusText(entry.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
              Text(
                text = entry.summary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = entry.department,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "• ${s.issueLabel(entry.issueType)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = issueColor,
                )
                if (entry.peopleTags.isNotEmpty()) {
                  Text(
                    text = "• @${entry.peopleTags.take(2).joinToString(", @")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (effortStr.isNotEmpty()) {
                  Text(
                    text = "• $effortStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (entry.attachmentCount > 0) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.PhotoLibrary,
                      contentDescription = s.photosLabel,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(12.dp),
                    )
                    Text(
                      text = "${entry.attachmentCount}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
            Icon(
              imageVector = Icons.Filled.ChevronRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          }
          if (idx == visibleEntries.lastIndex && entries.size > 5) {
            TextButton(
              onClick = { expanded = !expanded },
              modifier = Modifier
                .align(Alignment.End)
                .testTag("timeline_toggle_expand_button"),
            ) {
              Text(if (expanded) s.dashTimelineShowLess else s.dashTimelineShowMore(entries.size))
              Spacer(Modifier.width(4.dp))
              Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PeriodComparisonCard(
  comparison: PeriodComparisonSummary,
  comparisonPeriodLabel: String,
) {
  val s = LocalAppStrings.current
  ChartCard(
    title = s.dashComparisonTitle,
    subtitle = comparisonPeriodLabel,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      ComparisonRow(
        label = s.dashComparisonVolumeLabel,
        comp = comparison.volume,
        isEffort = false,
        higherIsBetter = true,
        noBaselineLabel = s.dashComparisonNoBaseline,
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      ComparisonRow(
        label = s.dashComparisonEffortLabel,
        comp = comparison.effortSeconds,
        isEffort = true,
        higherIsBetter = null,
        noBaselineLabel = s.dashComparisonNoBaseline,
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      ComparisonRow(
        label = s.dashComparisonCompletedLabel,
        comp = comparison.completedTasks,
        isEffort = false,
        higherIsBetter = true,
        noBaselineLabel = s.dashComparisonNoBaseline,
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      ComparisonRow(
        label = s.dashComparisonEmergenciesLabel,
        comp = comparison.emergencies,
        isEffort = false,
        higherIsBetter = false,
        noBaselineLabel = s.dashComparisonNoBaseline,
      )
    }
  }
}

@Composable
private fun ComparisonRow(
  label: String,
  comp: MetricComparison,
  isEffort: Boolean,
  higherIsBetter: Boolean?,
  noBaselineLabel: String,
) {
  val curStr = if (isEffort) WorkLog.formatEffort(comp.currentValue).ifEmpty { "0mn" } else "${comp.currentValue}"
  val prevStr = if (isEffort) WorkLog.formatEffort(comp.previousValue).ifEmpty { "0mn" } else "${comp.previousValue}"
  val deltaText = if (isEffort) {
    val sign = if (comp.delta >= 0L) "+" else "-"
    "$sign${WorkLog.formatEffort(kotlin.math.abs(comp.delta)).ifEmpty { "0mn" }}"
  } else {
    val sign = if (comp.delta >= 0L) "+" else ""
    "$sign${comp.delta}"
  }
  val pctSuffix = comp.percentChange?.let { pct ->
    val sign = if (pct > 0) "+" else ""
    " ($sign$pct%)"
  } ?: if (comp.previousValue <= 0L) " ($noBaselineLabel)" else ""

  val deltaColor = when (higherIsBetter) {
    null -> MaterialTheme.colorScheme.onSurfaceVariant
    true -> if (comp.delta >= 0L) EmeraldSuccess else AmberManufactured
    false -> if (comp.delta <= 0L) EmeraldSuccess else CrimsonEmergency
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.bodyMedium)
      Text(
        text = "$curStr vs $prevStr",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = "$deltaText$pctSuffix",
      style = MaterialTheme.typography.labelMedium,
      color = deltaColor,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun ProductivityInsightsCard(insights: ProductivityInsights) {
  val s = LocalAppStrings.current
  val avgText = String.format(Locale.US, "%.1f", insights.avgLogsPerActiveDay)
  val totalEffortStr = WorkLog.formatEffort(insights.totalEffortSeconds).ifEmpty { "0mn" }
  val ratioText = buildString {
    append("${insights.completedCount} / ${insights.pendingCount}")
    insights.completionRatePercent?.let { append(" ($it%)") }
  }

  ChartCard(
    title = s.dashInsightsTitle,
    subtitle = s.dashInsightsSubtitle,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CompactStatBox(
          label = s.dashInsightsActiveDays,
          value = "${insights.activeDaysCount}",
          accent = CobaltLight,
          modifier = Modifier.weight(1f),
        )
        CompactStatBox(
          label = s.dashInsightsAvgPerDay,
          value = avgText,
          accent = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        CompactStatBox(
          label = s.dashTodayEffortLabel,
          value = totalEffortStr,
          accent = EmeraldSuccess,
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CompactStatBox(
          label = s.dashInsightsPeakWeekday,
          value = insights.mostActiveWeekday?.let { "$it (${insights.mostActiveWeekdayCount})" } ?: "—",
          accent = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
          compactValue = true,
        )
        CompactStatBox(
          label = s.dashInsightsTopDept,
          value = insights.mostSupportedDepartment?.let { "$it (${insights.mostSupportedDepartmentCount})" } ?: "—",
          accent = CobaltLight,
          modifier = Modifier.weight(1f),
          compactValue = true,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CompactStatBox(
          label = s.dashInsightsTopCategory,
          value = insights.mostCommonCategory?.let { "${s.issueLabel(it)} (${insights.mostCommonCategoryCount})" } ?: "—",
          accent = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
          compactValue = true,
        )
        CompactStatBox(
          label = s.dashInsightsDonePending,
          value = ratioText,
          accent = EmeraldSuccess,
          modifier = Modifier.weight(1f),
          compactValue = true,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpsPulseCard(
  pulse: OpsPulseSummary,
  onDepartmentClick: (String) -> Unit,
  onPersonClick: (String) -> Unit,
  onCategoryClick: (IssueType) -> Unit,
) {
  val s = LocalAppStrings.current
  ChartCard(
    title = s.dashPulseTitle,
    subtitle = s.dashPulseSubtitle,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // Emergency vs Routine/Project split
      val shareStr = pulse.emergencySharePercent?.let { " ($it%)" } ?: ""
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = s.dashPulseEmergencyVsRoutine,
            style = MaterialTheme.typography.labelMedium,
          )
          Text(
            text = "${pulse.emergencyCount}$shareStr vs ${pulse.routineAndProjectCount}",
            style = MaterialTheme.typography.labelLarge,
            color = if (pulse.emergencyCount > pulse.routineAndProjectCount) CrimsonEmergency else CobaltLight,
          )
        }
      }

      if (pulse.topDepartments.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = s.dashPulseSupportedDepts,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            pulse.topDepartments.forEach { dept ->
              FilterChip(
                selected = false,
                onClick = { onDepartmentClick(dept.department) },
                label = { Text("${dept.department} (${dept.count})", style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
      }

      if (pulse.topCategories.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = s.dashPulseCategories,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            pulse.topCategories.forEach { cat ->
              FilterChip(
                selected = false,
                onClick = { onCategoryClick(cat.issueType) },
                label = { Text("${s.issueLabel(cat.issueType)} (${cat.count})", style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
      }

      if (pulse.recurringDepartments.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = s.dashPulseRecurringDepts,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = pulse.recurringDepartments.joinToString(" • ") { "${it.department} (${it.count})" },
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }

      if (pulse.recurringRequesters.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = s.dashPulseRecurringPeople,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            pulse.recurringRequesters.forEach { person ->
              FilterChip(
                selected = false,
                onClick = { onPersonClick(person.name) },
                label = { Text("${person.name} (${person.count})", style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
      }

      if (pulse.recurringDepartments.isEmpty() && pulse.recurringRequesters.isEmpty()) {
        Text(
          text = s.dashPulseNoneRecurring,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun CompactStatBox(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
  compactValue: Boolean = false,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = if (compactValue) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun KpiCard(
  title: String,
  value: String,
  subtitle: String,
  accent: Color,
  deltaText: String? = null,
  deltaColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  modifier: Modifier = Modifier,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium,
        color = accent,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!deltaText.isNullOrBlank()) {
        Text(
          text = deltaText,
          style = MaterialTheme.typography.labelSmall,
          color = deltaColor,
        )
      }
    }
  }
}

@Composable
private fun ChartCard(
  title: String,
  subtitle: String,
  content: @Composable () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      content()
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenPreview() {
  val sampleMetrics = DashboardMetrics(
    todayCount = 4,
    weekCount = 14,
    filteredCount = 14,
    filteredTotalSeconds = 16200L,
    realEmergencies = 3,
    manufacturedEmergencies = 2,
    routineCount = 6,
    projectCount = 3,
    realSeconds = 5400L,
    departmentLoads = listOf(
      DepartmentLoad("SHOWROOM", 6, 120L, 7200L, 0.43f),
      DepartmentLoad("FINANCE", 5, 90L, 5400L, 0.36f),
      DepartmentLoad("WAREHOUSE", 3, 60L, 3600L, 0.21f),
    ),
    weeklyCadence = listOf(
      DayLoad("Mon", "2026-11-30", 3, 1, 0),
      DayLoad("Tue", "2026-12-01", 4, 1, 1),
      DayLoad("Wed", "2026-12-02", 2, 0, 1),
      DayLoad("Thu", "2026-12-03", 3, 1, 0),
      DayLoad("Fri", "2026-12-04", 2, 0, 0),
      DayLoad("Sat", "2026-12-05", 0, 0, 0),
    ),
    topPeople = listOf(
      PersonLoad("Nadia", "Finance Officer", 5, 1, 1),
      PersonLoad("Karim", "Showroom Seller", 4, 0, 1),
    ),
    bossReportText = "Weekly ops summary",
  )
  PhifaLogTheme {
    DashboardScreen(
      metrics = sampleMetrics,
      timeframe = DashboardTimeframe.WEEK,
      onSelectTimeframe = {},
      onDrillDown = {},
      onShowMessage = {},
    )
  }
}

