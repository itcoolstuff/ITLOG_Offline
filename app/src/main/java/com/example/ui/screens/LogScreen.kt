package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.ActiveTagSuggestions
import com.example.domain.AttachmentBatchImportResult
import com.example.domain.AttachmentManager
import com.example.domain.TagAction
import com.example.domain.TagCategory
import com.example.domain.TagParser
import com.example.domain.TagSuggestion
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.UiState
import com.example.model.WorkLog
import com.example.model.WorkStatus
import com.example.ui.LogDrillFilter
import com.example.ui.PhotoImportProgress
import com.example.ui.components.AttachmentThumbnailStrip
import com.example.ui.components.EditWorkLogDialog
import com.example.ui.components.LocalReminderPickerDialog
import com.example.ui.components.OptionalEffortDialog
import com.example.ui.components.PhotoPreviewDialog
import com.example.ui.components.QuickAssignRoleDialog
import com.example.ui.components.TemplatesDialog
import com.example.ui.components.rememberPhotoAttachmentActions
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CrimsonEmergency
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PhifaLogTheme
import com.example.ui.theme.VioletProject
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private enum class LogFilter {
  ALL,
  TODAY,
  PENDING,
  REAL_EMERGENCY,
  MANUFACTURED,
  REMINDERS,
  ;

  fun label(s: AppStrings): String = when (this) {
    ALL -> s.filterAll
    TODAY -> s.filterToday
    PENDING -> s.filterPending
    REAL_EMERGENCY -> s.filterRealEmergency
    MANUFACTURED -> s.filterManufactured
    REMINDERS -> s.filterReminders
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
  logsState: UiState<List<WorkLog>>,
  colleaguesState: UiState<List<Colleague>>,
  departmentsState: UiState<List<DepartmentItem>>,
  rolesState: UiState<List<RoleItem>>,
  templatesState: UiState<List<QuickTemplate>>,
  drillFilter: LogDrillFilter?,
  onClearDrillFilter: () -> Unit,
  focusComposer: Boolean,
  onConsumeFocusComposer: () -> Unit,
  onSubmitChat: (
    rawInput: String,
    targetDate: LocalDate,
    targetTime: LocalTime?,
    overrideEffortSeconds: Long?,
    reminderTriggerAtEpochMs: Long?,
    attachmentPaths: List<String>,
  ) -> Unit,
  onToggleStatus: (WorkLog) -> Unit,
  onUpdateLog: (
    logId: String,
    rawText: String,
    summary: String,
    dateKey: String,
    department: String,
    issueType: IssueType,
    peopleTags: List<String>,
    customTags: List<String>,
    status: WorkStatus,
    effortSeconds: Long,
    reminderRequested: Boolean,
    reminderText: String?,
    reminderAddedToCalendar: Boolean,
    reminderTriggerAtEpochMs: Long?,
    attachmentPaths: List<String>,
    createdAtEpochMs: Long?,
  ) -> Unit,
  onDeleteLog: (String) -> Unit,
  onLaunchReminder: (WorkLog) -> Unit,
  onQuickSaveColleague: (name: String, roles: List<String>, department: String) -> Unit,
  onSaveTemplate: (title: String, promptText: String, defaultEffortSeconds: Long) -> Unit,
  onDeleteTemplate: (String) -> Unit,
  onAttachPhotoUri: suspend (Uri) -> String?,
  onAttachPhotosUris: suspend (List<Uri>, Int) -> AttachmentBatchImportResult = { uris, cap ->
    val imported = mutableListOf<String>()
    var failed = 0
    uris.take(cap).forEach { u ->
      val saved = onAttachPhotoUri(u)
      if (!saved.isNullOrBlank()) imported.add(saved) else failed++
    }
    AttachmentBatchImportResult(imported, uris.take(cap).size, failed, (uris.size - cap).coerceAtLeast(0))
  },
  onAttachCameraTempFile: suspend (File?, Int) -> String? = { tempFile, cap ->
    if (tempFile == null || cap <= 0) null else onAttachPhotoUri(Uri.fromFile(tempFile))
  },
  photoImportProgress: PhotoImportProgress? = null,
  onShowMessage: (String) -> Unit = {},
  onDeleteAttachmentFile: (String) -> Unit,
  onEnsureNotificationPermission: () -> Unit = {},
) {
  val s = LocalAppStrings.current
  val lang = LocalAppLanguage.current
  val composerFocusRequester = remember { FocusRequester() }

  val colleagues = (colleaguesState as? UiState.Success)?.data ?: emptyList()
  val customDepartments = (departmentsState as? UiState.Success)?.data ?: emptyList()
  val customRoles = (rolesState as? UiState.Success)?.data ?: emptyList()
  val templates = (templatesState as? UiState.Success)?.data ?: emptyList()

  val colleagueLookup = remember(colleagues) {
    colleagues.associateBy { it.mentionKey.uppercase() } +
      colleagues.associateBy { it.name.uppercase() }
  }

  var chatField by remember { mutableStateOf(TextFieldValue("")) }
  var dismissedPickerText by remember { mutableStateOf<String?>(null) }
  var selectedDate by remember { mutableStateOf(LocalDate.now()) }
  var selectedTime by remember { mutableStateOf<LocalTime?>(null) }
  var selectedEffortSeconds by remember { mutableStateOf<Long?>(null) }
  var selectedReminderTriggerMs by remember { mutableStateOf<Long?>(null) }
  var pendingAttachments by remember { mutableStateOf<List<String>>(emptyList()) }

  var searchQuery by remember { mutableStateOf("") }
  var activeFilter by remember { mutableStateOf(LogFilter.ALL) }
  var showSearch by remember { mutableStateOf(false) }

  var editingLog by remember { mutableStateOf<WorkLog?>(null) }
  var assignRolePersonName by remember { mutableStateOf<String?>(null) }
  var previewPhotoFile by remember { mutableStateOf<String?>(null) }
  var showDatePickerDialog by remember { mutableStateOf(false) }
  var showTimePickerDialog by remember { mutableStateOf(false) }
  var showEffortDialog by remember { mutableStateOf(false) }
  var showLocalAlarmDialog by remember { mutableStateOf(false) }
  var showTemplatesDialog by remember { mutableStateOf(false) }

  val composerPhotoActions = rememberPhotoAttachmentActions(
    currentAttachmentsCount = pendingAttachments.size,
    photoImportProgress = photoImportProgress,
    onAttachPhotosUris = onAttachPhotosUris,
    onAttachCameraTempFile = onAttachCameraTempFile,
    onPhotosAdded = { added ->
      pendingAttachments = (pendingAttachments + added).distinct().take(AttachmentManager.MAX_ATTACHMENTS_PER_LOG)
    },
    onShowMessage = onShowMessage,
  )

  LaunchedEffect(focusComposer) {
    if (focusComposer) {
      runCatching { composerFocusRequester.requestFocus() }
      onConsumeFocusComposer()
    }
  }

  val activeSuggestions = remember(
    chatField.text,
    chatField.selection.start,
    colleagues,
    customDepartments,
    customRoles,
    lang,
    dismissedPickerText,
  ) {
    if (dismissedPickerText == chatField.text) {
      null
    } else {
      TagParser.suggestionsForInput(
        text = chatField.text,
        cursorPosition = chatField.selection.start,
        colleagues = colleagues,
        customDepartments = customDepartments,
        customRoles = customRoles,
        language = lang,
      )
    }
  }

  fun submitCurrentInput() {
    val text = chatField.text.trim()
    if (text.isNotEmpty()) {
      chatField = TextFieldValue("")
      dismissedPickerText = null
      val effort = selectedEffortSeconds
      val time = selectedTime
      val alarm = selectedReminderTriggerMs
      val photos = pendingAttachments
      selectedEffortSeconds = null
      selectedTime = null
      selectedReminderTriggerMs = null
      pendingAttachments = emptyList()
      onSubmitChat(text, selectedDate, time, effort, alarm, photos)
    }
  }

  fun prefillFollowUp(log: WorkLog) {
    val deptTag = "@department:${log.department}"
    val peopleStr = log.peopleTags.joinToString(" ") { "@$it" }
    val issueTag = when (log.issueTypeEnum) {
      IssueType.REAL_EMERGENCY -> "/real"
      IssueType.MANUFACTURED_EMERGENCY -> "/manufactured"
      IssueType.PROJECT -> "/project"
      IssueType.ROUTINE -> ""
    }
    val draft = listOf(
      "Follow-up: ${log.summary}",
      deptTag,
      peopleStr,
      issueTag,
      "/status:IN_PROGRESS",
    ).filter { it.isNotBlank() }.joinToString(" ")
    chatField = TextFieldValue("$draft ", TextRange(draft.length + 1))
    dismissedPickerText = null
    runCatching { composerFocusRequester.requestFocus() }
  }

  fun stripTriggerToken(active: ActiveTagSuggestions) {
    val current = chatField.text
    val cursor = chatField.selection.start.coerceIn(0, current.length)
    val start = active.triggerIndex.coerceIn(0, cursor)
    val updated = (current.substring(0, start) + current.substring(cursor)).trimEnd()
    val finalText = if (updated.isNotEmpty() && !updated.endsWith(" ")) "$updated " else updated
    chatField = TextFieldValue(finalText, TextRange(finalText.length))
    dismissedPickerText = null
  }

  fun applyTagSuggestion(active: ActiveTagSuggestions, item: TagSuggestion) {
    when (item.action) {
      TagAction.PICK_DATE -> {
        stripTriggerToken(active)
        showDatePickerDialog = true
      }
      TagAction.PICK_TIME -> {
        stripTriggerToken(active)
        showTimePickerDialog = true
      }
      TagAction.PICK_EFFORT -> {
        stripTriggerToken(active)
        showEffortDialog = true
      }
      TagAction.NOOP -> {
        dismissedPickerText = chatField.text
      }
      TagAction.INSERT_TEXT -> {
        val current = chatField.text
        val cursor = chatField.selection.start.coerceIn(0, current.length)
        val start = active.triggerIndex.coerceIn(0, cursor)
        val prefix = current.substring(0, start)
        val suffix = current.substring(cursor)
        val updated = prefix + item.insertText + suffix
        val newCursor = prefix.length + item.insertText.length
        chatField = TextFieldValue(updated, TextRange(newCursor))
        dismissedPickerText = null
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .imePadding(),
  ) {
    // Filter, Active Drill-Down Banner & Search Strip
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surface)
        .padding(top = 6.dp, bottom = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          LogFilter.entries.forEach { filter ->
            FilterChip(
              selected = activeFilter == filter,
              onClick = { activeFilter = filter },
              label = { Text(filter.label(s), style = MaterialTheme.typography.bodySmall) },
            )
          }
        }
        IconButton(
          onClick = { showSearch = !showSearch },
          modifier = Modifier.testTag("toggle_search_button"),
        ) {
          Icon(
            imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
            contentDescription = s.searchPlaceholder,
          )
        }
      }

      if (drillFilter != null && drillFilter.isActive) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.Filled.FilterAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = drillFilter.describe(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            TextButton(
              onClick = onClearDrillFilter,
              modifier = Modifier.testTag("clear_drill_filter_button"),
            ) {
              Text(s.drillDownClearBtn)
            }
          }
        }
      }

      AnimatedVisibility(visible = showSearch) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text(s.searchPlaceholder) },
          singleLine = true,
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Filled.Close, contentDescription = s.close)
              }
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("search_logs_input"),
        )
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    // Main Feed
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      contentAlignment = Alignment.TopCenter,
    ) {
      when (logsState) {
        is UiState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is UiState.Error -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = logsState.message,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
        is UiState.Success -> {
          val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
          val filteredLogs = remember(logsState.data, activeFilter, drillFilter, searchQuery, todayKey) {
            logsState.data.filter { log ->
              val matchesFilter = when (activeFilter) {
                LogFilter.ALL -> true
                LogFilter.TODAY -> log.dateKey == todayKey
                LogFilter.PENDING -> log.statusEnum != WorkStatus.DONE
                LogFilter.REAL_EMERGENCY -> log.issueTypeEnum == IssueType.REAL_EMERGENCY
                LogFilter.MANUFACTURED -> log.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY
                LogFilter.REMINDERS -> log.reminderRequested || log.reminderTriggerAtEpochMs != null
              }
              val matchesDrill = if (drillFilter == null || !drillFilter.isActive) {
                true
              } else {
                val deptOk = drillFilter.department.isNullOrBlank() ||
                  log.department.equals(drillFilter.department, ignoreCase = true)
                val personOk = drillFilter.personName.isNullOrBlank() ||
                  log.peopleTags.any { it.equals(drillFilter.personName, ignoreCase = true) }
                val issueOk = drillFilter.issueType == null || log.issueTypeEnum == drillFilter.issueType
                val pendingOk = !drillFilter.pendingOnly || log.statusEnum != WorkStatus.DONE
                deptOk && personOk && issueOk && pendingOk
              }
              val q = searchQuery.trim().lowercase()
              val matchesQuery = q.isEmpty() ||
                log.summary.lowercase().contains(q) ||
                log.rawText.lowercase().contains(q) ||
                log.department.lowercase().contains(q) ||
                log.peopleTags.any { it.lowercase().contains(q) } ||
                log.customTags.any { it.lowercase().contains(q) }
              matchesFilter && matchesDrill && matchesQuery
            }
          }

          if (filteredLogs.isEmpty()) {
            EmptyLogState(
              hasAnyLogs = logsState.data.isNotEmpty(),
              onUseSamplePrompt = {
                val sample = "Requisition 3 batterie UPS /real /reminder"
                chatField = TextFieldValue(sample, TextRange(sample.length))
              },
            )
          } else {
            val grouped = remember(filteredLogs) {
              filteredLogs.groupBy { it.dateKey }
            }
            LazyColumn(
              modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              grouped.forEach { (dateKey, dayLogs) ->
                item(key = "header_$dateKey") {
                  DateSectionHeader(dateKey = dateKey, count = dayLogs.size)
                }
                items(dayLogs, key = { it.id }) { log ->
                  WorkLogCard(
                    log = log,
                    colleagueLookup = colleagueLookup,
                    onEditClick = { editingLog = log },
                    onToggleStatus = { onToggleStatus(log) },
                    onCalendarClick = { onLaunchReminder(log) },
                    onFollowUpClick = { prefillFollowUp(log) },
                    onPreviewPhoto = { fileName -> previewPhotoFile = fileName },
                    onPersonTagClick = { personName ->
                      if (!colleagueLookup.containsKey(personName.uppercase())) {
                        assignRolePersonName = personName
                      }
                    },
                  )
                }
              }
            }
          }
        }
      }
    }

    // Chat-style Quick Logger Composer
    Surface(
      tonalElevation = 3.dp,
      shadowElevation = 6.dp,
      color = MaterialTheme.colorScheme.surface,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 760.dp)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Vertical Chat Popup Tag List when typing '@' or '/'
        AnimatedVisibility(visible = activeSuggestions != null) {
          activeSuggestions?.let { active ->
            TagAutocompletePopup(
              active = active,
              header = if (active.triggerChar == '/') s.tagPickerHeaderSlash else s.tagPickerHeaderAt,
              onSelect = { item -> applyTagSuggestion(active, item) },
              onDismiss = { dismissedPickerText = chatField.text },
            )
          }
        }

        // Pending Photo Import Progress & Thumbnails in Composer
        if (photoImportProgress != null) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinearProgressIndicator(
              progress = {
                if (photoImportProgress.total > 0) {
                  (photoImportProgress.processed.toFloat() / photoImportProgress.total.toFloat()).coerceIn(0f, 1f)
                } else 0f
              },
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              text = s.photosImportingLabel(photoImportProgress.processed, photoImportProgress.total),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        if (pendingAttachments.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "${s.photosLabel} (${pendingAttachments.size}/${AttachmentManager.MAX_ATTACHMENTS_PER_LOG})",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AttachmentThumbnailStrip(
              paths = pendingAttachments,
              removable = true,
              onPreview = { fileName -> previewPhotoFile = fileName },
              onRemove = { fileName ->
                pendingAttachments = pendingAttachments.filterNot { it == fileName }
                onDeleteAttachmentFile(fileName)
              },
            )
          }
        }

        // Quick-tap helper strip: Date, Time, Effort, Alarm, Photo, Templates, @, /, /real, /reminder
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AssistChip(
            onClick = { showDatePickerDialog = true },
            label = {
              val label = if (selectedDate == LocalDate.now()) s.today
              else selectedDate.format(DateTimeFormatter.ofPattern("MMM dd", s.javaLocale))
              Text(label, style = MaterialTheme.typography.labelMedium)
            },
            leadingIcon = {
              Icon(
                Icons.Filled.CalendarToday,
                contentDescription = s.selectEntryDateTitle,
                modifier = Modifier.size(14.dp),
              )
            },
            modifier = Modifier.testTag("composer_date_chip"),
          )
          AssistChip(
            onClick = { showTimePickerDialog = true },
            label = {
              val label = selectedTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: s.nowAuto
              Text(label, style = MaterialTheme.typography.labelMedium)
            },
            leadingIcon = {
              Icon(
                Icons.Filled.AccessTime,
                contentDescription = s.selectTimeTitle,
                modifier = Modifier.size(14.dp),
              )
            },
            modifier = Modifier.testTag("composer_time_chip"),
          )
          AssistChip(
            onClick = { showEffortDialog = true },
            label = {
              val text = selectedEffortSeconds?.takeIf { it > 0L }
                ?.let { WorkLog.formatEffort(it) }
                ?: s.effortOptional
              Text(text, style = MaterialTheme.typography.labelMedium)
            },
            leadingIcon = {
              Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
            },
            modifier = Modifier.testTag("composer_effort_chip"),
          )
          AssistChip(
            onClick = {
              onEnsureNotificationPermission()
              showLocalAlarmDialog = true
            },
            label = {
              val text = selectedReminderTriggerMs?.let { ms ->
                runCatching {
                  Instant.ofEpochMilli(ms)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))
                }.getOrNull()
              } ?: s.localReminderBtn
              Text(text, style = MaterialTheme.typography.labelMedium)
            },
            leadingIcon = {
              Icon(
                Icons.Filled.NotificationsActive,
                contentDescription = s.localReminderTitle,
                tint = if (selectedReminderTriggerMs != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
              )
            },
            modifier = Modifier.testTag("composer_alarm_chip"),
          )
          AssistChip(
            onClick = { composerPhotoActions.launchTakePhoto() },
            enabled = pendingAttachments.size < AttachmentManager.MAX_ATTACHMENTS_PER_LOG && !composerPhotoActions.isBusy,
            label = {
              Text(s.takePhotoBtn, style = MaterialTheme.typography.labelMedium)
            },
            leadingIcon = {
              Icon(
                Icons.Filled.PhotoCamera,
                contentDescription = s.takePhotoBtn,
                modifier = Modifier.size(14.dp),
              )
            },
            modifier = Modifier.testTag("composer_take_photo_chip"),
          )
          AssistChip(
            onClick = { composerPhotoActions.launchChoosePhotos() },
            enabled = pendingAttachments.size < AttachmentManager.MAX_ATTACHMENTS_PER_LOG && !composerPhotoActions.isBusy,
            label = {
              val countText = if (pendingAttachments.isNotEmpty()) {
                "${s.choosePhotosBtn} (${pendingAttachments.size}/${AttachmentManager.MAX_ATTACHMENTS_PER_LOG})"
              } else {
                s.choosePhotosBtn
              }
              Text(countText, style = MaterialTheme.typography.labelMedium)
            },
            leadingIcon = {
              Icon(
                Icons.Filled.AddPhotoAlternate,
                contentDescription = s.choosePhotosBtn,
                modifier = Modifier.size(14.dp),
              )
            },
            modifier = Modifier.testTag("composer_photo_chip"),
          )
          AssistChip(
            onClick = { showTemplatesDialog = true },
            label = { Text(s.templatesBtn, style = MaterialTheme.typography.labelMedium) },
            leadingIcon = {
              Icon(Icons.Filled.Bookmarks, contentDescription = s.templatesTitle, modifier = Modifier.size(14.dp))
            },
            modifier = Modifier.testTag("composer_templates_chip"),
          )
          QuickInsertTagChip("@", testTag = "trigger_at_chip") {
            val next = appendTag(chatField.text, "@")
            dismissedPickerText = null
            chatField = TextFieldValue(next, TextRange(next.length))
          }
          QuickInsertTagChip("/", testTag = "trigger_slash_chip") {
            val next = appendTag(chatField.text, "/")
            dismissedPickerText = null
            chatField = TextFieldValue(next, TextRange(next.length))
          }
          QuickInsertTagChip("/real") {
            val next = appendTag(chatField.text, "/real ")
            chatField = TextFieldValue(next, TextRange(next.length))
          }
          QuickInsertTagChip("/reminder") {
            val next = appendTag(chatField.text, "/reminder ")
            chatField = TextFieldValue(next, TextRange(next.length))
          }
        }

        // Text Field + Send Button
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = chatField,
            onValueChange = { newVal ->
              if (newVal.text != chatField.text) {
                dismissedPickerText = null
              }
              chatField = newVal
            },
            placeholder = {
              Text(
                s.composerPlaceholder,
                style = MaterialTheme.typography.bodySmall,
              )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
              onSend = { submitCurrentInput() }
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .weight(1f)
              .focusRequester(composerFocusRequester)
              .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown &&
                  (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                ) {
                  submitCurrentInput()
                  true
                } else {
                  false
                }
              }
              .testTag("chat_log_input"),
          )
          Surface(
            color = if (chatField.text.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape,
            modifier = Modifier
              .size(50.dp)
              .testTag("send_log_button")
              .clip(CircleShape)
              .clickable(enabled = chatField.text.isNotBlank()) { submitCurrentInput() },
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Log work entry",
                tint = if (chatField.text.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }
  }

  // Calendar DatePickerDialog for entry date (/date)
  if (showDatePickerDialog) {
    val initialMillis = remember(selectedDate) {
      selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePickerDialog = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
            }
            showDatePickerDialog = false
          },
          modifier = Modifier.testTag("confirm_calendar_date_button"),
        ) {
          Text(s.save)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDatePickerDialog = false }) { Text(s.cancel) }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  // TimePickerDialog for hours & minutes (/time)
  if (showTimePickerDialog) {
    val initTime = selectedTime ?: LocalTime.now()
    val timePickerState = rememberTimePickerState(
      initialHour = initTime.hour,
      initialMinute = initTime.minute,
      is24Hour = true,
    )
    AlertDialog(
      onDismissRequest = { showTimePickerDialog = false },
      title = { Text(s.selectTimeTitle) },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
        ) {
          TimePicker(state = timePickerState)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
            showTimePickerDialog = false
          },
          modifier = Modifier.testTag("confirm_time_button"),
        ) {
          Text(s.save)
        }
      },
      dismissButton = {
        Row {
          TextButton(
            onClick = {
              selectedTime = null
              showTimePickerDialog = false
            }
          ) {
            Text(s.nowAuto)
          }
          TextButton(onClick = { showTimePickerDialog = false }) {
            Text(s.cancel)
          }
        }
      },
    )
  }

  // Optional Effort Dialog (s, mn, h)
  if (showEffortDialog) {
    OptionalEffortDialog(
      initialSeconds = selectedEffortSeconds ?: 0L,
      onDismiss = { showEffortDialog = false },
      onConfirm = { secs ->
        selectedEffortSeconds = secs.takeIf { it > 0L }
        showEffortDialog = false
      },
    )
  }

  // Local Notification Scheduler Dialog
  if (showLocalAlarmDialog) {
    LocalReminderPickerDialog(
      initialEpochMs = selectedReminderTriggerMs,
      onDismiss = { showLocalAlarmDialog = false },
      onConfirm = { epochMs ->
        if (epochMs != null) {
          onEnsureNotificationPermission()
        }
        selectedReminderTriggerMs = epochMs
        showLocalAlarmDialog = false
      },
    )
  }

  // Quick Templates Dialog
  if (showTemplatesDialog) {
    TemplatesDialog(
      templates = templates,
      draftPromptText = chatField.text.trim(),
      draftEffortSeconds = selectedEffortSeconds ?: 0L,
      onSelectTemplate = { tpl ->
        val txt = tpl.promptText.trimEnd() + " "
        chatField = TextFieldValue(txt, TextRange(txt.length))
        if (tpl.defaultEffortSeconds > 0L) {
          selectedEffortSeconds = tpl.defaultEffortSeconds
        }
        dismissedPickerText = null
      },
      onSaveTemplate = onSaveTemplate,
      onDeleteTemplate = onDeleteTemplate,
      onDismiss = { showTemplatesDialog = false },
    )
  }

  // Full Photo Preview Dialog
  previewPhotoFile?.let { fileName ->
    PhotoPreviewDialog(
      fileName = fileName,
      onDismiss = { previewPhotoFile = null },
    )
  }

  editingLog?.let { log ->
    EditWorkLogDialog(
      log = log,
      colleagues = colleagues,
      customDepartments = customDepartments,
      photoImportProgress = photoImportProgress,
      onAttachPhotoUri = onAttachPhotoUri,
      onAttachPhotosUris = onAttachPhotosUris,
      onAttachCameraTempFile = onAttachCameraTempFile,
      onDeleteAttachmentFile = onDeleteAttachmentFile,
      onPreviewPhoto = { fileName -> previewPhotoFile = fileName },
      onShowMessage = onShowMessage,
      onDismiss = { editingLog = null },
      onSave = { raw, summary, dateKey, dept, issue, people, custom, status, effortSec, remReq, remText, remCal, triggerMs, attachments, createdAt ->
        onUpdateLog(
          log.id, raw, summary, dateKey, dept, issue, people, custom, status, effortSec, remReq, remText, remCal, triggerMs, attachments, createdAt
        )
        editingLog = null
      },
      onDelete = {
        onDeleteLog(log.id)
        editingLog = null
      },
      onLaunchCalendar = { onLaunchReminder(log) },
    )
  }

  assignRolePersonName?.let { personName ->
    QuickAssignRoleDialog(
      personName = personName,
      customDepartments = customDepartments,
      customRoles = customRoles,
      onDismiss = { assignRolePersonName = null },
      onSave = { roles, dept ->
        onQuickSaveColleague(personName, roles, dept)
        assignRolePersonName = null
      },
    )
  }
}

@Composable
private fun TagAutocompletePopup(
  active: ActiveTagSuggestions,
  header: String,
  onSelect: (TagSuggestion) -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalAppStrings.current
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 6.dp,
    shadowElevation = 8.dp,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("tag_autocomplete_popup"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
          .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "$header (${active.items.size})",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .size(32.dp)
            .testTag("dismiss_tag_popup_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = s.close,
            modifier = Modifier.size(16.dp),
          )
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 240.dp),
      ) {
        itemsIndexed(
          items = active.items,
          key = { index, item -> "${index}_${item.category}_${item.title}" },
        ) { _, item ->
          val (icon, tint) = when (item.category) {
            TagCategory.PERSON -> Icons.Filled.Person to MaterialTheme.colorScheme.secondary
            TagCategory.DEPARTMENT -> Icons.Filled.Apartment to MaterialTheme.colorScheme.primary
            TagCategory.ROLE -> Icons.Filled.WorkOutline to VioletProject
            TagCategory.DATE -> Icons.Filled.CalendarToday to MaterialTheme.colorScheme.primary
            TagCategory.TIME -> Icons.Filled.AccessTime to CobaltLight
            TagCategory.ISSUE -> Icons.Filled.Warning to CrimsonEmergency
            TagCategory.CALENDAR -> Icons.Filled.NotificationAdd to EmeraldSuccess
            TagCategory.EFFORT -> Icons.Filled.Schedule to CobaltLight
            TagCategory.STATUS -> Icons.Filled.Flag to VioletProject
            TagCategory.EMPTY_HINT -> Icons.Filled.Info to MaterialTheme.colorScheme.onSurfaceVariant
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelect(item) }
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag("tag_option_${item.title}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              color = tint.copy(alpha = 0.14f),
              shape = CircleShape,
              modifier = Modifier.size(32.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = icon,
                  contentDescription = null,
                  tint = tint,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (item.action != TagAction.NOOP) {
              Icon(
                imageVector = if (active.triggerChar == '/') Icons.Filled.Tag else Icons.Filled.AlternateEmail,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
              )
            }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
      }
    }
  }
}

@Composable
private fun QuickInsertTagChip(
  label: String,
  testTag: String? = null,
  onClick: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSecondaryContainer,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}

private fun appendTag(current: String, tag: String): String {
  return if (current.isBlank() || current.endsWith(" ")) {
    current + tag
  } else {
    "$current $tag"
  }
}

@Composable
private fun DateSectionHeader(dateKey: String, count: Int) {
  val s = LocalAppStrings.current
  val today = LocalDate.now()
  val parsed = runCatching { LocalDate.parse(dateKey) }.getOrNull()
  val label = when {
    parsed == today -> "${s.today} • ${parsed.dayOfWeek.getDisplayName(TextStyle.SHORT, s.javaLocale)}, $dateKey"
    parsed == today.minusDays(1) -> "${s.yesterday} • ${parsed.dayOfWeek.getDisplayName(TextStyle.SHORT, s.javaLocale)}, $dateKey"
    parsed != null -> "${parsed.dayOfWeek.getDisplayName(TextStyle.FULL, s.javaLocale)}, $dateKey"
    else -> dateKey
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 6.dp, bottom = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
    )
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer,
      shape = RoundedCornerShape(999.dp),
    ) {
      Text(
        text = s.loggedCount(count),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkLogCard(
  log: WorkLog,
  colleagueLookup: Map<String, Colleague>,
  onEditClick: () -> Unit,
  onToggleStatus: () -> Unit,
  onCalendarClick: () -> Unit,
  onFollowUpClick: () -> Unit,
  onPreviewPhoto: (String) -> Unit,
  onPersonTagClick: (String) -> Unit,
) {
  val s = LocalAppStrings.current
  val issueColor = when (log.issueTypeEnum) {
    IssueType.REAL_EMERGENCY -> CrimsonEmergency
    IssueType.MANUFACTURED_EMERGENCY -> AmberManufactured
    IssueType.PROJECT -> VioletProject
    IssueType.ROUTINE -> CobaltLight
  }
  val statusColor = when (log.statusEnum) {
    WorkStatus.DONE -> EmeraldSuccess
    WorkStatus.IN_PROGRESS -> CobaltLight
    WorkStatus.WAITING -> AmberManufactured
  }
  val timeStr = remember(log.createdAtEpochMs) {
    runCatching {
      Instant.ofEpochMilli(log.createdAtEpochMs)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrNull() ?: "Just now"
  }
  val effortDisplay = remember(log.effortSeconds, log.effortMinutes) {
    WorkLog.formatEffort(log.effectiveEffortSeconds)
  }
  val localAlarmStr = remember(log.reminderTriggerAtEpochMs) {
    log.reminderTriggerAtEpochMs?.let { ms ->
      runCatching {
        Instant.ofEpochMilli(ms)
          .atZone(ZoneId.systemDefault())
          .format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))
      }.getOrNull()
    }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onEditClick)
      .testTag("work_log_card_${log.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = timeStr,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            color = issueColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              if (log.issueTypeEnum == IssueType.REAL_EMERGENCY || log.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY) {
                Icon(
                  imageVector = Icons.Filled.Warning,
                  contentDescription = null,
                  tint = issueColor,
                  modifier = Modifier.size(12.dp),
                )
              }
              Text(
                text = s.issueLabel(log.issueTypeEnum),
                style = MaterialTheme.typography.labelSmall,
                color = issueColor,
              )
            }
          }
          if (effortDisplay.isNotEmpty()) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = effortDisplay,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
              )
            }
          }
        }

        Surface(
          color = statusColor.copy(alpha = 0.14f),
          shape = RoundedCornerShape(999.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onToggleStatus),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = when (log.statusEnum) {
                WorkStatus.DONE -> Icons.Filled.CheckCircle
                WorkStatus.IN_PROGRESS -> Icons.Filled.HourglassTop
                WorkStatus.WAITING -> Icons.Filled.Schedule
              },
              contentDescription = "Cycle status",
              tint = statusColor,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = s.statusText(log.statusEnum),
              style = MaterialTheme.typography.labelSmall,
              color = statusColor,
            )
          }
        }
      }

      Text(
        text = log.summary,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )

      if (log.attachmentPaths.isNotEmpty()) {
        AttachmentThumbnailStrip(
          paths = log.attachmentPaths,
          removable = false,
          onPreview = onPreviewPhoto,
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            text = "@dept:${log.department}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

        log.peopleTags.forEach { person ->
          val known = colleagueLookup[person.uppercase()]
          val chipText = if (known != null) {
            "@${known.name} • ${known.rolesSummary}"
          } else {
            "@$person (+Role)"
          }
          Surface(
            color = if (known != null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable { onPersonTagClick(person) },
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              if (known == null) {
                Icon(
                  imageVector = Icons.Filled.PersonAdd,
                  contentDescription = "Assign role",
                  modifier = Modifier.size(11.dp),
                )
              }
              Text(
                text = chipText,
                style = MaterialTheme.typography.labelSmall,
                color = if (known != null) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        log.customTags.forEach { tag ->
          val label = if (tag.startsWith("ROLE:", ignoreCase = true)) {
            "@role:${tag.substringAfter(':')}"
          } else {
            "#$tag"
          }
          Surface(
            color = VioletProject.copy(alpha = 0.12f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelSmall,
              color = VioletProject,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        if (localAlarmStr != null) {
          Surface(
            color = CobaltLight.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = s.localReminderTitle,
                tint = CobaltLight,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = localAlarmStr,
                style = MaterialTheme.typography.labelSmall,
                color = CobaltLight,
              )
            }
          }
        }

        if (log.reminderRequested) {
          Surface(
            color = if (log.reminderAddedToCalendar) EmeraldSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiaryContainer,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onCalendarClick),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = if (log.reminderAddedToCalendar) Icons.Filled.EventAvailable else Icons.Filled.NotificationAdd,
                contentDescription = "Add to Google Calendar",
                tint = if (log.reminderAddedToCalendar) EmeraldSuccess else MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = if (log.reminderAddedToCalendar) s.calendarAdded else s.addToCalendar,
                style = MaterialTheme.typography.labelSmall,
                color = if (log.reminderAddedToCalendar) EmeraldSuccess else MaterialTheme.colorScheme.onTertiaryContainer,
              )
            }
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onFollowUpClick)
            .testTag("follow_up_chip_${log.id}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Replay,
              contentDescription = s.followUpBtn,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = s.followUpBtn,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyLogState(
  hasAnyLogs: Boolean,
  onUseSamplePrompt: () -> Unit,
) {
  val s = LocalAppStrings.current
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(28.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer,
      shape = CircleShape,
      modifier = Modifier.size(64.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Filled.Edit,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(30.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text = if (hasAnyLogs) s.emptyTitleAny else s.emptyTitleFresh,
      style = MaterialTheme.typography.titleLarge,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = if (hasAnyLogs) s.emptyBodyAny else s.emptyBodyFresh,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!hasAnyLogs) {
      Spacer(modifier = Modifier.height(14.dp))
      OutlinedButton(onClick = onUseSamplePrompt) {
        Text(s.emptySampleBtn)
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun LogScreenPreview() {
  val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
  val sampleLogs = listOf(
    WorkLog(
      id = "preview_1",
      rawText = "Replaced main showroom UPS battery @department:SHOWROOM /real /effort:45mn",
      summary = "Replaced main showroom UPS battery",
      dateKey = todayKey,
      monthKey = todayKey.substring(0, 7),
      department = "SHOWROOM",
      issueType = IssueType.REAL_EMERGENCY.name,
      peopleTags = listOf("NADIA"),
      status = WorkStatus.DONE.name,
      effortSeconds = 2700L,
    ),
    WorkLog(
      id = "preview_2",
      rawText = "Configure warehouse barcode scanner @department:WAREHOUSE /project /status:IN_PROGRESS",
      summary = "Configure warehouse barcode scanner",
      dateKey = todayKey,
      monthKey = todayKey.substring(0, 7),
      department = "WAREHOUSE",
      issueType = IssueType.PROJECT.name,
      status = WorkStatus.IN_PROGRESS.name,
    ),
  )
  PhifaLogTheme {
    LogScreen(
      logsState = UiState.Success(sampleLogs),
      colleaguesState = UiState.Success(emptyList()),
      departmentsState = UiState.Success(emptyList()),
      rolesState = UiState.Success(emptyList()),
      templatesState = UiState.Success(emptyList()),
      drillFilter = null,
      onClearDrillFilter = {},
      focusComposer = false,
      onConsumeFocusComposer = {},
      onSubmitChat = { _, _, _, _, _, _ -> },
      onToggleStatus = {},
      onUpdateLog = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
      onDeleteLog = {},
      onLaunchReminder = {},
      onQuickSaveColleague = { _, _, _ -> },
      onSaveTemplate = { _, _, _ -> },
      onDeleteTemplate = {},
      onAttachPhotoUri = { null },
      onDeleteAttachmentFile = {},
    )
  }
}

