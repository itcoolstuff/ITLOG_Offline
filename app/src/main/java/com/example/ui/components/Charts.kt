package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.IssueType
import com.example.model.WorkLog
import com.example.ui.DayLoad
import com.example.ui.DepartmentLoad
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CrimsonEmergency
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.VioletProject

@Composable
fun DepartmentDemandChart(
  departments: List<DepartmentLoad>,
  onDepartmentClick: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (departments.isEmpty()) {
    Text(
      text = "Log entries with @department:NAME to visualize department demand.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }

  val palette = listOf(
    CobaltLight,
    CyanAccent,
    AmberManufactured,
    VioletProject,
    EmeraldSuccess,
    CrimsonEmergency,
  )
  val maxSeconds = departments.maxOf { it.seconds.coerceAtLeast(1L) }.toFloat()

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    departments.take(6).forEachIndexed { idx, item ->
      val barColor = palette[idx % palette.size]
      val ratio = (item.seconds.coerceAtLeast(1L).toFloat() / maxSeconds).coerceIn(0.06f, 1f)
      val durationText = WorkLog.formatEffort(item.seconds).ifEmpty { "0mn" }

      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .clickable { onDepartmentClick(item.department) }
          .padding(vertical = 2.dp)
          .testTag("chart_dept_row_${item.department}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = item.department,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = "${item.count} tasks • $durationText (${(item.fraction * 100).toInt()}%)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
          Canvas(
            modifier = Modifier
              .fillMaxWidth()
              .height(10.dp),
          ) {
            drawRoundRect(
              color = barColor,
              size = Size(width = size.width * ratio, height = size.height),
              cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
          }
        }
      }
    }
  }
}

@Composable
fun IssueSignalDonutChart(
  realCount: Int,
  manufacturedCount: Int,
  routineCount: Int,
  projectCount: Int,
  onIssueClick: (IssueType) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val total = realCount + manufacturedCount + routineCount + projectCount
  if (total == 0) {
    Text(
      text = "Tag entries with @ISSUE: REAL EMERGENCY or @ISSUE: MANUFACTURED EMERGENCY to track signal vs. noise.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }

  val segments = listOf(
    Triple(IssueType.REAL_EMERGENCY to "Real Emergency", realCount, CrimsonEmergency),
    Triple(IssueType.MANUFACTURED_EMERGENCY to "Manufactured", manufacturedCount, AmberManufactured),
    Triple(IssueType.ROUTINE to "Routine Ops", routineCount, CobaltLight),
    Triple(IssueType.PROJECT to "Projects", projectCount, VioletProject),
  )

  val trackColor = MaterialTheme.colorScheme.surfaceVariant

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Box(
      modifier = Modifier.size(124.dp),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.size(124.dp)) {
        val strokeWidth = 18.dp.toPx()
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        drawArc(
          color = trackColor,
          startAngle = 0f,
          sweepAngle = 360f,
          useCenter = false,
          topLeft = Offset(inset, inset),
          size = arcSize,
          style = Stroke(width = strokeWidth),
        )

        var startAngle = -90f
        segments.forEach { (_, count, color) ->
          if (count > 0) {
            val sweep = (count.toFloat() / total.toFloat()) * 360f
            drawArc(
              color = color,
              startAngle = startAngle,
              sweepAngle = (sweep - 3f).coerceAtLeast(2f),
              useCenter = false,
              topLeft = Offset(inset, inset),
              size = arcSize,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
            )
            startAngle += sweep
          }
        }
      }
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "$total",
          style = MaterialTheme.typography.headlineSmall,
        )
        Text(
          text = "entries",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      segments.forEach { (pair, count, color) ->
        val (issueType, label) = pair
        val pct = ((count * 100f) / total).toInt()
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable { onIssueClick(issueType) }
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag("chart_issue_row_${issueType.name}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
            )
            Text(text = label, style = MaterialTheme.typography.bodySmall)
          }
          Text(
            text = "$count ($pct%)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun WeeklyCadenceChart(
  days: List<DayLoad>,
  modifier: Modifier = Modifier,
) {
  if (days.isEmpty()) return
  val maxCount = days.maxOf { it.count }.coerceAtLeast(1)
  val barBg = MaterialTheme.colorScheme.surfaceVariant

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(130.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      days.forEach { day ->
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Bottom,
        ) {
          Text(
            text = if (day.count > 0) "${day.count}" else "·",
            style = MaterialTheme.typography.labelSmall,
            color = if (day.count > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Box(
            modifier = Modifier
              .width(24.dp)
              .height(86.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(barBg),
            contentAlignment = Alignment.BottomCenter,
          ) {
            if (day.count > 0) {
              val totalFraction = (day.count.toFloat() / maxCount.toFloat()).coerceIn(0.12f, 1f)
              val emergencyFraction = (day.realEmergencies + day.manufacturedEmergencies).toFloat() / day.count.toFloat()
              Canvas(
                modifier = Modifier
                  .width(24.dp)
                  .height(86.dp),
              ) {
                val barHeight = size.height * totalFraction
                val topY = size.height - barHeight
                drawRoundRect(
                  color = CobaltLight,
                  topLeft = Offset(0f, topY),
                  size = Size(size.width, barHeight),
                  cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                if (emergencyFraction > 0f) {
                  val emHeight = (barHeight * emergencyFraction).coerceAtLeast(6.dp.toPx())
                  drawRoundRect(
                    color = if (day.realEmergencies >= day.manufacturedEmergencies) CrimsonEmergency else AmberManufactured,
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, emHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                  )
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = day.dayShort,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      LegendDot(color = CobaltLight, label = "Routine / Project")
      LegendDot(color = CrimsonEmergency, label = "Real Emergency")
      LegendDot(color = AmberManufactured, label = "Manufactured")
    }
  }
}

@Composable
private fun LegendDot(color: Color, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(
      modifier = Modifier
        .size(8.dp)
        .clip(CircleShape)
        .background(color),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
