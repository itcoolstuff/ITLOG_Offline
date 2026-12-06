package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.model.WorkLog
import com.example.ui.DashboardMetrics
import com.example.ui.DashboardTimeframe
import com.example.ui.DayLoad
import com.example.ui.DepartmentLoad
import com.example.ui.LogDrillFilter
import com.example.ui.PersonLoad
import com.example.ui.components.DepartmentDemandChart
import com.example.ui.components.IssueSignalDonutChart
import com.example.ui.components.WeeklyCadenceChart
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CrimsonEmergency
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PhifaLogTheme

@Composable
fun DashboardScreen(
  metrics: DashboardMetrics,
  timeframe: DashboardTimeframe,
  onSelectTimeframe: (DashboardTimeframe) -> Unit,
  onDrillDown: (LogDrillFilter) -> Unit = {},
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
                imageVector = Icons.Filled.TrendingUp,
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

