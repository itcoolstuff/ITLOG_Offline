package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserSettings
import com.example.domain.BackupCompressionProfile
import com.example.domain.BackupCompressionReport
import com.example.domain.BackupImageCompressor
import com.example.domain.BackupManager
import com.example.domain.BackupPayload
import com.example.domain.DocxManager
import com.example.domain.ExcelExporter
import com.example.domain.ExportPeriod
import com.example.domain.ExportScope
import com.example.domain.OrgImportMode
import com.example.domain.OrgImportPreview
import com.example.domain.OrgImporter
import com.example.domain.ParsedImportItem
import com.example.domain.PdfExporter
import com.example.model.IssueType
import com.example.model.UiState
import com.example.model.WorkLog
import com.example.ui.BackupProgressState
import com.example.ui.components.ImportGuideDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CrimsonEmergency
import com.example.ui.theme.EmeraldSuccess
import java.util.Locale
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocsSyncScreen(
  logsState: UiState<List<WorkLog>>,
  userSettings: UserSettings,
  peopleCount: Int,
  departmentsCount: Int,
  rolesCount: Int,
  importPreview: List<ParsedImportItem>?,
  orgImportPreview: OrgImportPreview?,
  isBusy: Boolean,
  backupProgress: BackupProgressState? = null,
  lastBackupReport: BackupCompressionReport? = null,
  onSelectCompressionProfile: (BackupCompressionProfile) -> Unit = {},
  onCancelBackup: () -> Unit = {},
  onDismissBackupReport: () -> Unit = {},
  onParseImportUri: (Uri) -> Unit,
  onToggleImportSelection: (String) -> Unit,
  onConfirmImport: () -> Unit,
  onDismissImport: () -> Unit,
  onParseOrgImportUri: (Uri, OrgImportMode) -> Unit,
  onConfirmOrgImport: () -> Unit,
  onDismissOrgImport: () -> Unit,
  onExportDocxToUri: (Uri, LocalDate, ExportPeriod, ExportScope) -> Unit,
  onSaveDocxToFolder: (LocalDate, ExportPeriod, ExportScope, (String) -> Unit) -> Unit,
  onExportAndShareDocx: (LocalDate, ExportPeriod, ExportScope) -> Unit,
  onExportPdfToUri: (Uri, LocalDate, ExportPeriod, ExportScope) -> Unit,
  onSavePdfToFolder: (LocalDate, ExportPeriod, ExportScope, (String) -> Unit) -> Unit,
  onExportAndSharePdf: (LocalDate, ExportPeriod, ExportScope) -> Unit,
  onExportXlsxToUri: (Uri, LocalDate, ExportPeriod, ExportScope) -> Unit,
  onSaveXlsxToFolder: (LocalDate, ExportPeriod, ExportScope, (String) -> Unit) -> Unit,
  onExportAndShareXlsx: (LocalDate, ExportPeriod, ExportScope) -> Unit,
  onExportBackupToUri: (Uri) -> Unit,
  onSaveBackupToFolder: ((String, Boolean) -> Unit) -> Unit,
  onExportAndShareBackup: () -> Unit,
  onParseBackupUri: (Uri) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  var exportPeriod by remember { mutableStateOf(ExportPeriod.WEEK_MON_SAT) }
  var anchorDate by remember { mutableStateOf(LocalDate.now()) }
  var exportScope by remember { mutableStateOf(ExportScope()) }
  var showDeptMenu by remember { mutableStateOf(false) }
  var showPersonMenu by remember { mutableStateOf(false) }
  var showTypeMenu by remember { mutableStateOf(false) }
  var showSyntaxGuide by remember { mutableStateOf(false) }
  var showImportGuideSection by remember { mutableStateOf<Int?>(null) }
  var pendingOrgMode by remember { mutableStateOf(OrgImportMode.PEOPLE_AND_ORG) }

  val allLogs = (logsState as? UiState.Success)?.data ?: emptyList()
  val photoCount = remember(allLogs) { allLogs.sumOf { it.attachmentPaths.size } }

  val deptOptions = remember(allLogs) {
    allLogs.map { it.department }.filter { it.isNotBlank() }.distinct().sorted()
  }
  val personOptions = remember(allLogs) {
    allLogs.flatMap { it.peopleTags }.map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
  }

  val suggestedDocxName = remember(anchorDate, exportPeriod, exportScope) {
    when (exportPeriod) {
      ExportPeriod.WEEK_MON_SAT -> DocxManager.suggestWeeklyFileName(anchorDate, exportScope)
      ExportPeriod.FULL_MONTH -> DocxManager.suggestMonthlyFileName(YearMonth.from(anchorDate), exportScope)
    }
  }
  val suggestedPdfName = remember(anchorDate, exportPeriod, exportScope) {
    PdfExporter.suggestPdfFileName(anchorDate, exportPeriod, exportScope)
  }
  val suggestedXlsxName = remember(anchorDate, exportPeriod, exportScope) {
    ExcelExporter.suggestXlsxFileName(anchorDate, exportPeriod, exportScope)
  }
  val suggestedFolderDisplay = remember(anchorDate, userSettings.savedFolderLabel) {
    userSettings.savedFolderLabel ?: DocxManager.suggestMonthFolderName(anchorDate)
  }
  val suggestedBackupName = remember(photoCount) {
    BackupManager.suggestBackupFileName(asZip = photoCount > 0)
  }

  val exportCount = remember(allLogs, anchorDate, exportPeriod, exportScope) {
    DocxManager.filterLogsForExport(allLogs, anchorDate, exportPeriod, exportScope).size
  }

  val createDocxLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    )
  ) { uri ->
    if (uri != null) onExportDocxToUri(uri, anchorDate, exportPeriod, exportScope)
  }

  val createPdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf")
  ) { uri ->
    if (uri != null) onExportPdfToUri(uri, anchorDate, exportPeriod, exportScope)
  }

  val createXlsxLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(ExcelExporter.XLSX_MIME)
  ) { uri ->
    if (uri != null) onExportXlsxToUri(uri, anchorDate, exportPeriod, exportScope)
  }

  val createZipBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/zip")
  ) { uri ->
    if (uri != null) onExportBackupToUri(uri)
  }

  val createJsonBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    if (uri != null) onExportBackupToUri(uri)
  }

  val openWorkLogLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) onParseImportUri(uri)
  }

  val openOrgLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) onParseOrgImportUri(uri, pendingOrgMode)
  }

  val openBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) onParseBackupUri(uri)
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
      // Export Card: Word (.docx) + PDF (.pdf) + Excel (.xlsx) with Scoped Filter
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Column {
                Text(s.exportReportsTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = s.exportReportsSubtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = exportPeriod == ExportPeriod.WEEK_MON_SAT,
                onClick = { exportPeriod = ExportPeriod.WEEK_MON_SAT },
                label = { Text(s.periodWeek) },
              )
              FilterChip(
                selected = exportPeriod == ExportPeriod.FULL_MONTH,
                onClick = { exportPeriod = ExportPeriod.FULL_MONTH },
                label = { Text(s.periodMonth) },
              )
            }

            // Scoped Export Filter Strip
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              FilterChip(
                selected = !exportScope.isFiltered,
                onClick = { exportScope = ExportScope() },
                label = { Text(s.scopeFilterAll, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("export_scope_all_chip"),
              )
              Box {
                FilterChip(
                  selected = !exportScope.department.isNullOrBlank(),
                  onClick = { showDeptMenu = true },
                  label = {
                    Text(
                      exportScope.department ?: s.scopeDeptLabel,
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  modifier = Modifier.testTag("export_scope_dept_chip"),
                )
                DropdownMenu(expanded = showDeptMenu, onDismissRequest = { showDeptMenu = false }) {
                  DropdownMenuItem(
                    text = { Text(s.scopeFilterAll) },
                    onClick = {
                      exportScope = exportScope.copy(department = null)
                      showDeptMenu = false
                    },
                  )
                  deptOptions.forEach { dept ->
                    DropdownMenuItem(
                      text = { Text(dept) },
                      onClick = {
                        exportScope = exportScope.copy(department = dept)
                        showDeptMenu = false
                      },
                    )
                  }
                }
              }
              Box {
                FilterChip(
                  selected = !exportScope.personName.isNullOrBlank(),
                  onClick = { showPersonMenu = true },
                  label = {
                    Text(
                      exportScope.personName?.let { "@$it" } ?: s.scopePersonLabel,
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  modifier = Modifier.testTag("export_scope_person_chip"),
                )
                DropdownMenu(expanded = showPersonMenu, onDismissRequest = { showPersonMenu = false }) {
                  DropdownMenuItem(
                    text = { Text(s.scopeFilterAll) },
                    onClick = {
                      exportScope = exportScope.copy(personName = null)
                      showPersonMenu = false
                    },
                  )
                  personOptions.forEach { person ->
                    DropdownMenuItem(
                      text = { Text("@$person") },
                      onClick = {
                        exportScope = exportScope.copy(personName = person)
                        showPersonMenu = false
                      },
                    )
                  }
                }
              }
              Box {
                FilterChip(
                  selected = exportScope.issueType != null,
                  onClick = { showTypeMenu = true },
                  label = {
                    Text(
                      exportScope.issueType?.let { s.issueLabel(it) } ?: s.scopeTypeLabel,
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  modifier = Modifier.testTag("export_scope_type_chip"),
                )
                DropdownMenu(expanded = showTypeMenu, onDismissRequest = { showTypeMenu = false }) {
                  DropdownMenuItem(
                    text = { Text(s.scopeFilterAll) },
                    onClick = {
                      exportScope = exportScope.copy(issueType = null)
                      showTypeMenu = false
                    },
                  )
                  IssueType.entries.forEach { type ->
                    DropdownMenuItem(
                      text = { Text(s.issueLabel(type)) },
                      onClick = {
                        exportScope = exportScope.copy(issueType = type)
                        showTypeMenu = false
                      },
                    )
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedButton(
                onClick = {
                  anchorDate = when (exportPeriod) {
                    ExportPeriod.WEEK_MON_SAT -> anchorDate.minusWeeks(1)
                    ExportPeriod.FULL_MONTH -> anchorDate.minusMonths(1)
                  }
                },
              ) { Text(s.previousBtn) }

              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  text = when (exportPeriod) {
                    ExportPeriod.WEEK_MON_SAT -> DocxManager.formatWeekRangeElegant(anchorDate)
                    ExportPeriod.FULL_MONTH -> "${anchorDate.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${anchorDate.year}"
                  },
                  style = MaterialTheme.typography.labelMedium,
                )
                Text(
                  text = s.entriesReady(exportCount),
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
              }

              OutlinedButton(
                onClick = {
                  anchorDate = when (exportPeriod) {
                    ExportPeriod.WEEK_MON_SAT -> anchorDate.plusWeeks(1)
                    ExportPeriod.FULL_MONTH -> anchorDate.plusMonths(1)
                  }
                },
              ) { Text(s.nextBtn) }
            }

            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                  Text("${s.savedToLabel}: $suggestedFolderDisplay/", style = MaterialTheme.typography.labelMedium)
                }
                Text(
                  text = "Word: $suggestedDocxName",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "PDF: $suggestedPdfName",
                  style = MaterialTheme.typography.labelSmall,
                  color = CrimsonEmergency,
                )
                Text(
                  text = "Excel: $suggestedXlsxName",
                  style = MaterialTheme.typography.labelSmall,
                  color = EmeraldSuccess,
                )
              }
            }

            // Word Buttons
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  if (!userSettings.savedFolderUri.isNullOrBlank()) {
                    onSaveDocxToFolder(anchorDate, exportPeriod, exportScope) { name ->
                      createDocxLauncher.launch(name)
                    }
                  } else {
                    createDocxLauncher.launch(suggestedDocxName)
                  }
                },
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_save_docx_button"),
              ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.saveDocxBtn)
              }
              OutlinedButton(
                onClick = { onExportAndShareDocx(anchorDate, exportPeriod, exportScope) },
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_share_docx_button"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.shareWordBtn)
              }
            }

            // PDF Buttons
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  if (!userSettings.savedFolderUri.isNullOrBlank()) {
                    onSavePdfToFolder(anchorDate, exportPeriod, exportScope) { name ->
                      createPdfLauncher.launch(name)
                    }
                  } else {
                    createPdfLauncher.launch(suggestedPdfName)
                  }
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonEmergency),
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_save_pdf_button"),
              ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.savePdfBtn)
              }
              OutlinedButton(
                onClick = { onExportAndSharePdf(anchorDate, exportPeriod, exportScope) },
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_share_pdf_button"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.sharePdfBtn)
              }
            }

            // Excel (.xlsx) Buttons
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  if (!userSettings.savedFolderUri.isNullOrBlank()) {
                    onSaveXlsxToFolder(anchorDate, exportPeriod, exportScope) { name ->
                      createXlsxLauncher.launch(name)
                    }
                  } else {
                    createXlsxLauncher.launch(suggestedXlsxName)
                  }
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_save_xlsx_button"),
              ) {
                Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.saveXlsxBtn)
              }
              OutlinedButton(
                onClick = { onExportAndShareXlsx(anchorDate, exportPeriod, exportScope) },
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_share_xlsx_button"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.shareXlsxBtn)
              }
            }
          }
        }
      }

      // Import Previous Work Logs (.docx, .xlsx, .txt)
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.UploadFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(s.importLogsTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = s.importLogsSubtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Text(
              text = s.importLogsExplain,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
              onClick = {
                openWorkLogLauncher.launch(
                  arrayOf(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "text/plain",
                    "text/csv",
                    "*/*",
                  )
                )
              },
              enabled = !isBusy,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("import_docx_button"),
            ) {
              if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(s.processingBtn)
              } else {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.importLogsBtn)
              }
            }

            TextButton(onClick = { showImportGuideSection = 0 }) {
              Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.howImportWorksBtn)
            }
          }
        }
      }

      // Import People, Departments & Roles (.txt, .csv, .xlsx) + Guide
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(s.importOrgTitle, style = MaterialTheme.typography.titleMedium)
            Text(
              text = s.importOrgSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  pendingOrgMode = OrgImportMode.PEOPLE_AND_ORG
                  openOrgLauncher.launch(
                    arrayOf(
                      "text/plain",
                      "text/csv",
                      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                      "*/*",
                    )
                  )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("import_org_button"),
              ) {
                Text(s.importOrgPeopleBtn)
              }
              OutlinedButton(
                onClick = {
                  pendingOrgMode = OrgImportMode.DEPARTMENTS_ONLY
                  openOrgLauncher.launch(
                    arrayOf(
                      "text/plain",
                      "text/csv",
                      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                      "*/*",
                    )
                  )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("import_depts_only_button"),
              ) {
                Text(s.importOrgDeptsBtn)
              }
              OutlinedButton(
                onClick = {
                  pendingOrgMode = OrgImportMode.ROLES_ONLY
                  openOrgLauncher.launch(
                    arrayOf(
                      "text/plain",
                      "text/csv",
                      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                      "*/*",
                    )
                  )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("import_roles_only_button"),
              ) {
                Text(s.importOrgRolesBtn)
              }
            }

            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              TextButton(onClick = { showImportGuideSection = 1 }) {
                Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.howImportWorksBtn)
              }
              TextButton(onClick = { showSyntaxGuide = !showSyntaxGuide }) {
                Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (showSyntaxGuide) s.hideSyntaxBtn else s.viewSyntaxBtn)
              }
              TextButton(
                onClick = {
                  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("Phifa Org Template", OrgImporter.SAMPLE_ORG_TEMPLATE))
                  onShowMessage(s.sampleCopiedMsg)
                },
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.copySampleBtn)
              }
            }

            AnimatedVisibility(visible = showSyntaxGuide) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = OrgImporter.IMPORT_SYNTAX_GUIDE,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(12.dp),
                )
              }
            }
          }
        }
      }

      // Device Backup & Restore (.zip with photos / .json) Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                color = EmeraldSuccess.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = EmeraldSuccess,
                  )
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(s.backupTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = s.backupSubtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = "${allLogs.size} logs • $peopleCount ${s.tabPeople.lowercase()} • $departmentsCount ${s.tabDepartments.lowercase()} • $rolesCount ${s.tabRoles.lowercase()}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                if (photoCount > 0) {
                  Text(
                    text = s.backupZipNote(photoCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                Text(
                  text = suggestedBackupName,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }

            // Compression Profile Selector (Backup-only; originals untouched)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = s.backupCompressionTitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                BackupCompressionProfile.entries.forEachIndexed { index, profile ->
                  SegmentedButton(
                    selected = userSettings.backupCompressionProfile == profile,
                    onClick = { onSelectCompressionProfile(profile) },
                    enabled = !isBusy,
                    shape = SegmentedButtonDefaults.itemShape(
                      index = index,
                      count = BackupCompressionProfile.entries.size,
                    ),
                    modifier = Modifier.testTag("backup_profile_${profile.code}"),
                  ) {
                    Text(
                      text = s.profileLabel(profile),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
              Text(
                text = s.profileHint(userSettings.backupCompressionProfile),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (backupProgress != null) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = if (backupProgress.total > 0) {
                        s.backupProgressLabel(backupProgress.processed, backupProgress.total)
                      } else {
                        s.backupPreparingZipLabel
                      },
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(
                      onClick = onCancelBackup,
                      modifier = Modifier.testTag("cancel_backup_button"),
                    ) {
                      Text(s.cancel)
                    }
                  }
                  if (backupProgress.total > 0) {
                    LinearProgressIndicator(
                      progress = {
                        (backupProgress.processed.toFloat() / backupProgress.total.toFloat())
                          .coerceIn(0f, 1f)
                      },
                      modifier = Modifier.fillMaxWidth(),
                    )
                  } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                  }
                  if (backupProgress.currentFileName.isNotBlank()) {
                    Text(
                      text = backupProgress.currentFileName,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }

            if (lastBackupReport != null && backupProgress == null && lastBackupReport.processedCount > 0) {
              BackupCompressionReportBlock(
                report = lastBackupReport,
                onDismiss = onDismissBackupReport,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  onSaveBackupToFolder { name, isZip ->
                    if (isZip) createZipBackupLauncher.launch(name)
                    else createJsonBackupLauncher.launch(name)
                  }
                },
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_save_backup_button"),
              ) {
                Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.saveBackupBtn)
              }
              OutlinedButton(
                onClick = onExportAndShareBackup,
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("export_share_backup_button"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.shareBackupBtn)
              }
            }

            OutlinedButton(
              onClick = {
                openBackupLauncher.launch(arrayOf("application/zip", "application/json", "text/plain", "*/*"))
              },
              enabled = !isBusy,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("restore_backup_button"),
            ) {
              Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(8.dp))
              Text(s.restoreBackupBtn)
            }
          }
        }
      }
    }
  }

  if (importPreview != null) {
    val selectedCount = importPreview.count { it.selected }
    AlertDialog(
      onDismissRequest = onDismissImport,
      title = { Text("Review Work Log Import ($selectedCount/${importPreview.size})") },
      text = {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(340.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(importPreview, key = { it.id }) { item ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.Top,
            ) {
              Checkbox(
                checked = item.selected,
                onCheckedChange = { onToggleImportSelection(item.id) },
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${item.date} • @${item.parsed.department} • ${item.parsed.issueType.shortLabel}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = item.parsed.summary,
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = onConfirmImport,
          enabled = selectedCount > 0 && !isBusy,
          modifier = Modifier.testTag("confirm_import_button"),
        ) {
          Text("Import $selectedCount")
        }
      },
      dismissButton = {
        TextButton(onClick = onDismissImport) { Text(s.cancel) }
      },
    )
  }

  if (orgImportPreview != null) {
    OrgImportReviewDialog(
      preview = orgImportPreview,
      onConfirm = onConfirmOrgImport,
      onDismiss = onDismissOrgImport,
    )
  }

  showImportGuideSection?.let { sectionIdx ->
    ImportGuideDialog(
      initialSection = sectionIdx,
      onDismiss = { showImportGuideSection = null },
    )
  }
}

@Composable
fun BackupRestoreReviewDialog(
  preview: BackupPayload,
  isBusy: Boolean,
  onMerge: () -> Unit,
  onReplace: () -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalAppStrings.current
  val exportedDate = remember(preview.exportedAtEpochMs) {
    runCatching {
      Instant.ofEpochMilli(preview.exportedAtEpochMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }.getOrDefault("—")
  }
  val formatLabel = if (preview.validation.isZipArchive) "ZIP" else "JSON"
  val totalReferencedPhotos = remember(preview.workLogs) {
    preview.workLogs.sumOf { it.attachmentPaths.size }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.restoreDialogTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "$formatLabel • Schema v${preview.schemaVersion} • $exportedDate",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text("• ${preview.workLogs.size} logs", style = MaterialTheme.typography.labelLarge)
            Text("• ${preview.people.size} ${s.tabPeople}", style = MaterialTheme.typography.labelLarge)
            Text("• ${preview.departments.size} ${s.tabDepartments}", style = MaterialTheme.typography.labelLarge)
            Text("• ${preview.roles.size} ${s.tabRoles}", style = MaterialTheme.typography.labelLarge)
            Text("• ${preview.templates.size} ${s.templatesBtn}", style = MaterialTheme.typography.labelLarge)
            val attLabel = if (preview.validation.isZipArchive || totalReferencedPhotos == 0) {
              "• ${preview.stagedAttachments.size} ${s.photosLabel}"
            } else {
              "• ${preview.stagedAttachments.size} staged / $totalReferencedPhotos referenced ${s.photosLabel}"
            }
            Text(attLabel, style = MaterialTheme.typography.labelLarge)
          }
        }
        if (preview.validation.hasIssues) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = s.restoreWarningsTitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              if (preview.validation.skippedRecords > 0) {
                Text(
                  text = s.restoreSkippedCountLabel(preview.validation.skippedRecords),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
                preview.validation.skippedReasons.take(3).forEach { reason ->
                  Text(
                    text = "  - $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                  )
                }
              }
              if (preview.validation.missingAttachments.isNotEmpty()) {
                Text(
                  text = s.restoreMissingAttachmentsLabel(preview.validation.missingAttachments.size),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
              preview.validation.warnings.take(2).forEach { warning ->
                Text(
                  text = "• $warning",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = s.restoreDialogHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = s.restoreMergeExplain,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = s.restoreReplaceExplain,
            style = MaterialTheme.typography.labelSmall,
            color = CrimsonEmergency,
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onReplace,
            enabled = !isBusy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonEmergency),
            modifier = Modifier
              .weight(1f)
              .testTag("confirm_restore_replace_button"),
          ) {
            Text(s.replaceAllBtn)
          }
          Button(
            onClick = onMerge,
            enabled = !isBusy,
            modifier = Modifier
              .weight(1f)
              .testTag("confirm_restore_merge_button"),
          ) {
            Text(s.mergeNewBtn)
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !isBusy,
        modifier = Modifier.testTag("cancel_restore_button"),
      ) {
        Text(s.cancel)
      }
    },
  )
}

@Composable
fun BackupCompressionReportBlock(
  report: BackupCompressionReport,
  onDismiss: (() -> Unit)? = null,
) {
  val s = LocalAppStrings.current
  val pctFormatted = String.format(Locale.US, "%.1f%%", report.reductionPercent)
  Surface(
    color = EmeraldSuccess.copy(alpha = 0.09f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("backup_compression_report_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "${s.backupStatsTitle} • ${s.profileLabel(report.profile)}",
          style = MaterialTheme.typography.labelLarge,
          color = EmeraldSuccess,
          modifier = Modifier.weight(1f),
        )
        if (onDismiss != null) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .size(28.dp)
              .testTag("dismiss_backup_report_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = s.close,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
      Text(
        text = "${s.backupStatsOriginalImages}: ${BackupImageCompressor.formatBytes(report.originalImageBytes)}",
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text = "${s.backupStatsCompressedImages}: ${BackupImageCompressor.formatBytes(report.finalImageBytes)}",
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        text = "${s.backupStatsSpaceSaved}: ${BackupImageCompressor.formatBytes(report.spaceSavedBytes)} ($pctFormatted)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      if (report.totalBackupBytes > 0L) {
        Text(
          text = "${s.backupStatsZipSize}: ${BackupImageCompressor.formatBytes(report.totalBackupBytes)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = s.backupStatsCountsLabel(
          report.processedCount,
          report.optimizedCount,
          report.retainedUnchangedCount,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (report.unoptimizedNames.isNotEmpty()) {
        Text(
          text = s.backupStatsUnoptimizedLabel(report.unoptimizedNames.take(3).joinToString(", ")),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
      if (report.missingOnDiskCount > 0) {
        Text(
          text = s.backupStatsMissingOnDisk(report.missingOnDiskCount),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}
