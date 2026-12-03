package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.domain.ActiveTagSuggestions
import com.example.domain.TagAction
import com.example.domain.TagCategory
import com.example.domain.TagParser
import com.example.domain.TagSuggestion
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.RoleItem
import com.example.model.UiState
import com.example.model.WorkLog
import com.example.model.WorkStatus
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CrimsonEmergency
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.VioletProject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private enum class LogFilter {
  ALL,
  TODAY,
  REAL_EMERGENCY,
  MANUFACTURED,
  REMINDERS,
  ;

  fun label(s: AppStrings): String = when (this) {
    ALL -> s.filterAll
    TODAY -> s.filterToday
    REAL_EMERGENCY -> s.filterRealEmergency
    MANUFACTURED -> s.filterManufactured
    REMINDERS -> s.filterReminders
  }
}

private enum class EffortUnit(val suffix: String, val multiplierSec: Long) {
  SECONDS("s", 1L),
  MINUTES("mn", 60L),
  HOURS("h", 3600L),
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
  logsState: UiState<List<WorkLog>>,
  colleaguesState: UiState<List<Colleague>>,
  departmentsState: UiState<List<DepartmentItem>>,
  rolesState: UiState<List<RoleItem>>,
  onSubmitChat: (String, LocalDate, LocalTime?, Long?) -> Unit,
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
    createdAtEpochMs: Long?,
  ) -> Unit,
  onDeleteLog: (String) -> Unit,
  onLaunchReminder: (WorkLog) -> Unit,
  onQuickSaveColleague: (name: String, roles: List<String>, department: String) -> Unit,
) {
  val s = LocalAppStrings.current
  val lang = LocalAppLanguage.current
  val colleagues = (colleaguesState as? UiState.Success)?.data ?: emptyList()
  val customDepartments = (departmentsState as? UiState.Success)?.data ?: emptyList()
  val customRoles = (rolesState as? UiState.Success)?.data ?: emptyList()

  val colleagueLookup = remember(colleagues) {
    colleagues.associateBy { it.mentionKey.uppercase() } +
      colleagues.associateBy { it.name.uppercase() }
  }

  var chatField by remember { mutableStateOf(TextFieldValue("")) }
  var dismissedPickerText by remember { mutableStateOf<String?>(null) }
  var selectedDate by remember { mutableStateOf(LocalDate.now()) }
  var selectedTime by remember { mutableStateOf<LocalTime?>(null) }
  var selectedEffortSeconds by remember { mutableStateOf<Long?>(null) }
  var searchQuery by remember { mutableStateOf("") }
  var activeFilter by remember { mutableStateOf(LogFilter.ALL) }
  var showSearch by remember { mutableStateOf(false) }

  var editingLog by remember { mutableStateOf<WorkLog?>(null) }
  var assignRolePersonName by remember { mutableStateOf<String?>(null) }
  var showDatePickerDialog by remember { mutableStateOf(false) }
  var showTimePickerDialog by remember { mutableStateOf(false) }
  var showEffortDialog by remember { mutableStateOf(false) }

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
      selectedEffortSeconds = null
      selectedTime = null
      onSubmitChat(text, selectedDate, time, effort)
    }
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
    // Filter & Search Strip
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
          val filteredLogs = remember(logsState.data, activeFilter, searchQuery, todayKey) {
            logsState.data.filter { log ->
              val matchesFilter = when (activeFilter) {
                LogFilter.ALL -> true
                LogFilter.TODAY -> log.dateKey == todayKey
                LogFilter.REAL_EMERGENCY -> log.issueTypeEnum == IssueType.REAL_EMERGENCY
                LogFilter.MANUFACTURED -> log.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY
                LogFilter.REMINDERS -> log.reminderRequested
              }
              val q = searchQuery.trim().lowercase()
              val matchesQuery = q.isEmpty() ||
                log.summary.lowercase().contains(q) ||
                log.rawText.lowercase().contains(q) ||
                log.department.lowercase().contains(q) ||
                log.peopleTags.any { it.lowercase().contains(q) } ||
                log.customTags.any { it.lowercase().contains(q) }
              matchesFilter && matchesQuery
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

        // Quick-tap helper strip: Date (Calendar), Time (H:M), Optional Effort (s/mn/h), @, /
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
          modifier = Modifier.fillMaxWidth(),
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

  editingLog?.let { log ->
    EditWorkLogDialog(
      log = log,
      colleagues = colleagues,
      customDepartments = customDepartments,
      onDismiss = { editingLog = null },
      onSave = { raw, summary, dateKey, dept, issue, people, custom, status, effortSec, remReq, remText, remCal, createdAt ->
        onUpdateLog(
          log.id, raw, summary, dateKey, dept, issue, people, custom, status, effortSec, remReq, remText, remCal, createdAt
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionalEffortDialog(
  initialSeconds: Long,
  onDismiss: () -> Unit,
  onConfirm: (Long) -> Unit,
) {
  val s = LocalAppStrings.current
  val (initVal, initUnit) = remember(initialSeconds) {
    when {
      initialSeconds <= 0L -> "" to EffortUnit.MINUTES
      initialSeconds % 3600L == 0L -> (initialSeconds / 3600L).toString() to EffortUnit.HOURS
      initialSeconds % 60L == 0L -> (initialSeconds / 60L).toString() to EffortUnit.MINUTES
      else -> initialSeconds.toString() to EffortUnit.SECONDS
    }
  }
  var valueText by remember { mutableStateOf(initVal) }
  var selectedUnit by remember { mutableStateOf(initUnit) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.effortDialogTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = valueText,
          onValueChange = { input -> valueText = input.filter { it.isDigit() } },
          label = { Text(s.effortValueLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("effort_value_input"),
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          EffortUnit.entries.forEachIndexed { idx, unit ->
            SegmentedButton(
              selected = selectedUnit == unit,
              onClick = { selectedUnit = unit },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = EffortUnit.entries.size),
            ) {
              Text(unit.suffix)
            }
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(
            "30s" to 30L,
            "5mn" to 300L,
            "15mn" to 900L,
            "30mn" to 1800L,
            "1h" to 3600L,
          ).forEach { (label, secs) ->
            AssistChip(
              onClick = { onConfirm(secs) },
              label = { Text(label) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val num = valueText.toLongOrNull() ?: 0L
          onConfirm((num * selectedUnit.multiplierSec).coerceIn(0L, 86400L))
        },
        modifier = Modifier.testTag("confirm_effort_button"),
      ) {
        Text(s.save)
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = { onConfirm(0L) }) {
          Text(s.effortClearBtn)
        }
        TextButton(onClick = onDismiss) {
          Text(s.cancel)
        }
      }
    },
  )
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
        items(active.items, key = { "${it.category}_${it.title}_${it.insertText}" }) { item ->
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun EditWorkLogDialog(
  log: WorkLog,
  colleagues: List<Colleague>,
  customDepartments: List<DepartmentItem>,
  onDismiss: () -> Unit,
  onSave: (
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
    createdAtEpochMs: Long?,
  ) -> Unit,
  onDelete: () -> Unit,
  onLaunchCalendar: () -> Unit,
) {
  val str = LocalAppStrings.current
  var summary by remember { mutableStateOf(log.summary) }
  var rawText by remember { mutableStateOf(log.rawText) }
  var dateValue by remember {
    mutableStateOf(runCatching { LocalDate.parse(log.dateKey) }.getOrElse { LocalDate.now() })
  }
  var timeValue by remember {
    mutableStateOf(
      Instant.ofEpochMilli(log.createdAtEpochMs).atZone(ZoneId.systemDefault()).toLocalTime()
    )
  }
  var showEditDatePicker by remember { mutableStateOf(false) }
  var showEditTimePicker by remember { mutableStateOf(false) }
  var showEditEffortPicker by remember { mutableStateOf(false) }

  var department by remember { mutableStateOf(log.department) }
  var issueType by remember { mutableStateOf(log.issueTypeEnum) }
  var status by remember { mutableStateOf(log.statusEnum) }
  var effortSeconds by remember { mutableLongStateOf(log.effectiveEffortSeconds) }
  var peopleText by remember { mutableStateOf(log.peopleTags.joinToString(", ")) }
  var reminderRequested by remember { mutableStateOf(log.reminderRequested) }
  var reminderText by remember { mutableStateOf(log.reminderText ?: "") }

  val deptOptions = remember(customDepartments) {
    customDepartments.map { it.name.uppercase() }.distinct().take(10)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(str.editWorkEntryTitle) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = summary,
          onValueChange = { summary = it },
          label = { Text(str.detailedSummaryLabel) },
          maxLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = department,
          onValueChange = { department = it.uppercase() },
          label = { Text(str.departmentLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (deptOptions.isNotEmpty()) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            deptOptions.forEach { d ->
              FilterChip(
                selected = department == d,
                onClick = { department = d },
                label = { Text(d, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
        Text(str.issueClassificationLabel, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          IssueType.entries.forEach { t ->
            FilterChip(
              selected = issueType == t,
              onClick = { issueType = t },
              label = { Text(str.issueLabel(t), style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        Text(str.statusLabel, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          WorkStatus.entries.forEach { st ->
            FilterChip(
              selected = status == st,
              onClick = { status = st },
              label = { Text(str.statusText(st), style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { showEditDatePicker = true },
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(dateValue.toString(), style = MaterialTheme.typography.labelMedium)
          }
          OutlinedButton(
            onClick = { showEditTimePicker = true },
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(timeValue.format(DateTimeFormatter.ofPattern("HH:mm")), style = MaterialTheme.typography.labelMedium)
          }
        }
        OutlinedButton(
          onClick = { showEditEffortPicker = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = "${str.minutesLabel}: ${WorkLog.formatEffort(effortSeconds).ifEmpty { str.effortClearBtn }}",
          )
        }
        OutlinedTextField(
          value = peopleText,
          onValueChange = { peopleText = it },
          label = { Text(str.peopleCommaLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (colleagues.isNotEmpty()) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            colleagues.take(8).forEach { person ->
              AssistChip(
                onClick = {
                  val current = peopleText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
                  if (current.none { it.equals(person.name, ignoreCase = true) }) {
                    current.add(person.name)
                    peopleText = current.joinToString(", ")
                  }
                },
                label = { Text("+ ${person.name}", style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
        OutlinedTextField(
          value = reminderText,
          onValueChange = {
            reminderText = it
            if (it.isNotBlank()) reminderRequested = true
          },
          label = { Text(str.reminderNoteLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(onClick = onLaunchCalendar) {
            Icon(Icons.Filled.EventAvailable, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(str.googleCalendarBtn)
          }
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          ) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(str.delete)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val peopleList = peopleText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
          val validDateKey = dateValue.format(DateTimeFormatter.ISO_LOCAL_DATE)
          val updatedCreatedMs = LocalDateTime.of(dateValue, timeValue)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
          onSave(
            rawText,
            summary.trim().ifEmpty { log.summary },
            validDateKey,
            department.trim().ifEmpty { "GENERAL" },
            issueType,
            peopleList,
            log.customTags,
            status,
            effortSeconds,
            reminderRequested,
            reminderText.trim().takeIf { it.isNotEmpty() },
            log.reminderAddedToCalendar,
            updatedCreatedMs,
          )
        },
      ) {
        Text(str.save)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(str.cancel) }
    },
  )

  if (showEditDatePicker) {
    val initMillis = dateValue.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initMillis)
    DatePickerDialog(
      onDismissRequest = { showEditDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            state.selectedDateMillis?.let { m ->
              dateValue = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate()
            }
            showEditDatePicker = false
          }
        ) { Text(str.save) }
      },
      dismissButton = {
        TextButton(onClick = { showEditDatePicker = false }) { Text(str.cancel) }
      },
    ) {
      DatePicker(state = state)
    }
  }

  if (showEditTimePicker) {
    val state = rememberTimePickerState(
      initialHour = timeValue.hour,
      initialMinute = timeValue.minute,
      is24Hour = true,
    )
    AlertDialog(
      onDismissRequest = { showEditTimePicker = false },
      title = { Text(str.selectTimeTitle) },
      text = {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          TimePicker(state = state)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            timeValue = LocalTime.of(state.hour, state.minute)
            showEditTimePicker = false
          }
        ) { Text(str.save) }
      },
      dismissButton = {
        TextButton(onClick = { showEditTimePicker = false }) { Text(str.cancel) }
      },
    )
  }

  if (showEditEffortPicker) {
    OptionalEffortDialog(
      initialSeconds = effortSeconds,
      onDismiss = { showEditEffortPicker = false },
      onConfirm = { secs ->
        effortSeconds = secs
        showEditEffortPicker = false
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAssignRoleDialog(
  personName: String,
  customDepartments: List<DepartmentItem>,
  customRoles: List<RoleItem>,
  onDismiss: () -> Unit,
  onSave: (roles: List<String>, department: String) -> Unit,
) {
  val str = LocalAppStrings.current
  val availableRoles = remember(customRoles) {
    if (customRoles.isNotEmpty()) customRoles.map { it.name }.distinct()
    else TagParser.DEFAULT_ROLES
  }
  val availableDepts = remember(customDepartments) {
    if (customDepartments.isNotEmpty()) customDepartments.map { it.name.uppercase() }.distinct()
    else TagParser.DEFAULT_DEPARTMENTS
  }

  var selectedRoles by remember {
    mutableStateOf(setOf(availableRoles.firstOrNull() ?: "Staff"))
  }
  var customRoleInput by remember { mutableStateOf("") }
  var department by remember { mutableStateOf(availableDepts.firstOrNull() ?: "GENERAL") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(str.linkPersonTitle(personName)) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(str.departmentLabel, style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
          value = department,
          onValueChange = { department = it.uppercase() },
          label = { Text(str.departmentLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          availableDepts.take(8).forEach { d ->
            FilterChip(
              selected = department == d,
              onClick = { department = d },
              label = { Text(d, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        Text(str.rolesSelectMultiple, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          availableRoles.take(10).forEach { r ->
            val checked = r in selectedRoles
            FilterChip(
              selected = checked,
              onClick = {
                selectedRoles = if (checked && selectedRoles.size > 1) selectedRoles - r else selectedRoles + r
              },
              label = { Text(r, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        OutlinedTextField(
          value = customRoleInput,
          onValueChange = { customRoleInput = it },
          label = { Text(str.customRoleOptional) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val finalRoles = (selectedRoles + customRoleInput.trim()).filter { it.isNotBlank() }.toList()
          onSave(finalRoles, department)
        }
      ) {
        Text(str.saveAndLinkBtn)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(str.cancel) }
    },
  )
}
