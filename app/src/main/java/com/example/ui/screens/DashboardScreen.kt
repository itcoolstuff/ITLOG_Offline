package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.DashboardMetrics
import com.example.ui.DashboardTimeframe
import com.example.ui.components.DepartmentDemandChart
import com.example.ui.components.IssueSignalDonutChart
import com.example.ui.components.WeeklyCadenceChart
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CrimsonEmergency
import com.example.ui.theme.EmeraldSuccess
import java.util.Locale

@Composable
fun DashboardScreen(
  metrics: DashboardMetrics,
  timeframe: DashboardTimeframe,
  onSelectTimeframe: (DashboardTimeframe) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current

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
        val totalHours = String.format(Locale.US, "%.1fh", metrics.filteredEffortMinutes / 60.0)
        val totalEmergencies = metrics.realEmergencies + metrics.manufacturedEmergencies
        val manufacturedPct = if (totalEmergencies > 0) {
          (metrics.manufacturedEmergencies * 100) / totalEmergencies
        } else 0

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            KpiCard(
              title = s.kpiTodayWeek,
              value = "${metrics.todayCount} / ${metrics.weekCount}",
              subtitle = s.kpiMonSatLogged,
              accent = CobaltLight,
              modifier = Modifier.weight(1f),
            )
            KpiCard(
              title = s.kpiFocusEffort,
              value = totalHours,
              subtitle = s.kpiTasksInPeriod(metrics.filteredCount),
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
              subtitle = s.kpiCriticalLoad(metrics.realMinutes),
              accent = CrimsonEmergency,
              modifier = Modifier.weight(1f),
            )
            KpiCard(
              title = s.kpiManufactured,
              value = "${metrics.manufacturedEmergencies}",
              subtitle = if (totalEmergencies > 0) s.kpiPctOfEmergencies(manufacturedPct) else s.kpiNoNoiseYet,
              accent = AmberManufactured,
              modifier = Modifier.weight(1f),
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

      // Signal vs Noise Donut Chart
      item {
        ChartCard(
          title = s.chartSignalTitle,
          subtitle = s.chartSignalSubtitle,
        ) {
          IssueSignalDonutChart(
            realCount = metrics.realEmergencies,
            manufacturedCount = metrics.manufacturedEmergencies,
            routineCount = metrics.routineCount,
            projectCount = metrics.projectCount,
          )
        }
      }

      // Department Demand Chart
      item {
        ChartCard(
          title = s.chartDeptTitle,
          subtitle = s.chartDeptSubtitle,
        ) {
          DepartmentDemandChart(departments = metrics.departmentLoads)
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

      // Top Requesters & Roles
      item {
        ChartCard(
          title = s.chartPeopleTitle,
          subtitle = s.chartPeopleSubtitle,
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
                  modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun KpiCard(
  title: String,
  value: String,
  subtitle: String,
  accent: Color,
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
