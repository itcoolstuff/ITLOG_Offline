package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.WorkLogRepository
import com.example.data.local.UserSettings
import com.example.domain.AttachmentManager
import com.example.domain.BackupCompressionProfile
import com.example.domain.BackupCompressionReport
import com.example.domain.BackupManager
import com.example.domain.BackupPayload
import com.example.domain.BackupSettingsPayload
import com.example.domain.DocxManager
import com.example.domain.ExcelExporter
import com.example.domain.ExportPeriod
import com.example.domain.ExportScope
import com.example.domain.OrgImportMode
import com.example.domain.OrgImportPreview
import com.example.domain.OrgImporter
import com.example.domain.ParsedImportItem
import com.example.domain.PdfExporter
import com.example.domain.ReminderScheduler
import com.example.domain.SaveLocationHelper
import com.example.domain.TagParser
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.UiState
import com.example.model.WorkLog
import com.example.model.WorkStatus
import com.example.widget.PhifaWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class DashboardTimeframe(val label: String) {
  WEEK("This Week (Mon–Sat)"),
  MONTH("This Month"),
  ALL("All Time"),
}

data class LogDrillFilter(
  val department: String? = null,
  val personName: String? = null,
  val issueType: IssueType? = null,
  val pendingOnly: Boolean = false,
) {
  val isActive: Boolean
    get() = !department.isNullOrBlank() || !personName.isNullOrBlank() || issueType != null || pendingOnly

  fun describe(): String = buildList {
    if (pendingOnly) add("Pending")
    department?.takeIf { it.isNotBlank() }?.let { add("@$it") }
    personName?.takeIf { it.isNotBlank() }?.let { add("@$it") }
    issueType?.let { add(it.shortLabel) }
  }.joinToString(" • ")
}

data class DepartmentLoad(
  val department: String,
  val count: Int,
  val minutes: Long,
  val seconds: Long,
  val fraction: Float,
)

data class DayLoad(
  val dayShort: String,
  val dateKey: String,
  val count: Int,
  val realEmergencies: Int,
  val manufacturedEmergencies: Int,
)

data class PersonLoad(
  val name: String,
  val role: String,
  val count: Int,
  val realEmergencies: Int,
  val manufacturedEmergencies: Int,
)

data class DashboardMetrics(
  val todayCount: Int = 0,
  val weekCount: Int = 0,
  val filteredCount: Int = 0,
  val filteredEffortMinutes: Long = 0L,
  val filteredTotalSeconds: Long = 0L,
  val realEmergencies: Int = 0,
  val manufacturedEmergencies: Int = 0,
  val routineCount: Int = 0,
  val projectCount: Int = 0,
  val realMinutes: Long = 0L,
  val realSeconds: Long = 0L,
  val manufacturedMinutes: Long = 0L,
  val routineMinutes: Long = 0L,
  val projectMinutes: Long = 0L,
  val openRemindersCount: Int = 0,
  val departmentLoads: List<DepartmentLoad> = emptyList(),
  val weeklyCadence: List<DayLoad> = emptyList(),
  val topPeople: List<PersonLoad> = emptyList(),
  val bossReportText: String = "",
  val previousCount: Int = 0,
  val previousEffortSeconds: Long = 0L,
  val previousRealEmergencies: Int = 0,
  val previousManufacturedEmergencies: Int = 0,
  val hasComparison: Boolean = false,
)

data class BackupProgressState(
  val processed: Int,
  val total: Int,
  val currentFileName: String = "",
)

sealed interface UiEvent {
  data class ShowMessage(val message: String) : UiEvent
  data class LaunchCalendarReminder(val log: WorkLog) : UiEvent
  data class ShareDocumentFile(val file: File, val fileName: String, val mimeType: String) : UiEvent
  data class DocumentSaved(
    val uri: Uri,
    val fileName: String,
    val locationLabel: String,
    val mimeType: String,
    val entryCount: Int,
    val compressionReport: BackupCompressionReport? = null,
  ) : UiEvent
}

class MainViewModel(
  private val appContext: Context,
  private val repository: WorkLogRepository,
) : ViewModel() {

  private val safeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
    if (throwable is CancellationException) return@CoroutineExceptionHandler
    Log.e(TAG, "Caught unhandled coroutine exception", throwable)
    _events.tryEmit(UiEvent.ShowMessage(throwable.localizedMessage ?: "An unexpected error occurred"))
  }

  val workLogsState: StateFlow<UiState<List<WorkLog>>> = repository.observeWorkLogs()
    .map<List<WorkLog>, UiState<List<WorkLog>>> { logs ->
      val sorted = logs.sortedWith(
        compareByDescending<WorkLog> { it.dateKey }
          .thenByDescending { it.createdAtEpochMs }
      )
      UiState.Success(sorted)
    }
    .catch { error ->
      if (error is CancellationException) throw error
      Log.w(TAG, "Error observing work logs", error)
      emit(UiState.Error(error.message ?: "Failed to load local work logs"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val templatesState: StateFlow<UiState<List<QuickTemplate>>> = repository.observeQuickTemplates()
    .map<List<QuickTemplate>, UiState<List<QuickTemplate>>> { list ->
      UiState.Success(list)
    }
    .catch { error ->
      if (error is CancellationException) throw error
      Log.w(TAG, "Error observing templates", error)
      emit(UiState.Error(error.message ?: "Failed to load quick templates"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val colleaguesState: StateFlow<UiState<List<Colleague>>> = repository.observeColleagues()
    .map<List<Colleague>, UiState<List<Colleague>>> { people ->
      UiState.Success(people.sortedBy { it.name.lowercase() })
    }
    .catch { error ->
      if (error is CancellationException) throw error
      Log.w(TAG, "Error observing colleagues", error)
      emit(UiState.Error(error.message ?: "Failed to load people directory"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val departmentsState: StateFlow<UiState<List<DepartmentItem>>> = repository.observeDepartments()
    .map<List<DepartmentItem>, UiState<List<DepartmentItem>>> { depts ->
      UiState.Success(depts.sortedBy { it.name.lowercase() })
    }
    .catch { error ->
      if (error is CancellationException) throw error
      Log.w(TAG, "Error observing departments", error)
      emit(UiState.Error(error.message ?: "Failed to load departments"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val rolesState: StateFlow<UiState<List<RoleItem>>> = repository.observeRoles()
    .map<List<RoleItem>, UiState<List<RoleItem>>> { roles ->
      UiState.Success(roles.sortedBy { it.name.lowercase() })
    }
    .catch { error ->
      if (error is CancellationException) throw error
      Log.w(TAG, "Error observing roles", error)
      emit(UiState.Error(error.message ?: "Failed to load roles"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  private val _timeframe = MutableStateFlow(DashboardTimeframe.WEEK)
  val timeframe: StateFlow<DashboardTimeframe> = _timeframe.asStateFlow()

  private val _drillFilter = MutableStateFlow<LogDrillFilter?>(null)
  val drillFilter: StateFlow<LogDrillFilter?> = _drillFilter.asStateFlow()

  private val _importPreview = MutableStateFlow<List<ParsedImportItem>?>(null)
  val importPreview: StateFlow<List<ParsedImportItem>?> = _importPreview.asStateFlow()

  private val _orgImportPreview = MutableStateFlow<OrgImportPreview?>(null)
  val orgImportPreview: StateFlow<OrgImportPreview?> = _orgImportPreview.asStateFlow()

  private val _backupPreview = MutableStateFlow<BackupPayload?>(null)
  val backupPreview: StateFlow<BackupPayload?> = _backupPreview.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _backupProgress = MutableStateFlow<BackupProgressState?>(null)
  val backupProgress: StateFlow<BackupProgressState?> = _backupProgress.asStateFlow()

  private val _lastBackupReport = MutableStateFlow<BackupCompressionReport?>(null)
  val lastBackupReport: StateFlow<BackupCompressionReport?> = _lastBackupReport.asStateFlow()

  private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
  val events = _events.asSharedFlow()

  private var activeBackupJob: Job? = null
  private var lastSubmitText: String = ""
  private var lastSubmitMs: Long = 0L

  init {
    viewModelScope.launch(Dispatchers.IO) {
      BackupManager.cleanupStaging(appContext)
    }
  }

  val dashboardMetrics: StateFlow<DashboardMetrics> = combine(
    workLogsState,
    colleaguesState,
    _timeframe,
  ) { logsUi, peopleUi, tf ->
    val allLogs = (logsUi as? UiState.Success)?.data ?: emptyList()
    val people = (peopleUi as? UiState.Success)?.data ?: emptyList()
    runCatching { computeMetrics(allLogs, people, tf) }.getOrDefault(DashboardMetrics())
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
    initialValue = DashboardMetrics(),
  )

  fun setTimeframe(tf: DashboardTimeframe) {
    _timeframe.value = tf
  }

  fun setDrillFilter(filter: LogDrillFilter?) {
    _drillFilter.value = filter
  }

  fun clearDrillFilter() {
    _drillFilter.value = null
  }

  suspend fun attachPhotoFromUri(uri: Uri): String? {
    val saved = withContext(Dispatchers.IO) {
      AttachmentManager.compressAndSaveUri(appContext, uri)
    }
    if (saved == null) {
      _events.emit(UiEvent.ShowMessage("Unable to attach selected photo."))
    }
    return saved
  }

  fun deleteAttachmentFile(fileName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val currentLogs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
      val isStillReferenced = currentLogs.any { fileName in it.attachmentPaths }
      if (!isStillReferenced) {
        AttachmentManager.deleteAttachmentIfExists(appContext, fileName)
      }
    }
  }

  fun saveQuickTemplate(title: String, promptText: String, defaultEffortSeconds: Long = 0L) {
    val cleanTitle = title.trim()
    val cleanPrompt = promptText.trim()
    if (cleanTitle.isEmpty() || cleanPrompt.isEmpty()) return
    viewModelScope.launch(safeExceptionHandler) {
      repository.saveQuickTemplate(
        QuickTemplate(
          title = cleanTitle,
          promptText = cleanPrompt,
          defaultEffortSeconds = defaultEffortSeconds.coerceAtLeast(0L),
        )
      ).onSuccess {
        _events.emit(UiEvent.ShowMessage("Saved template \"$cleanTitle\""))
      }.onFailure { err ->
        _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to save template"))
      }
    }
  }

  fun deleteQuickTemplate(templateId: String) {
    viewModelScope.launch(safeExceptionHandler) {
      repository.deleteQuickTemplate(templateId)
        .onFailure { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to remove template"))
        }
    }
  }

  fun submitChatEntry(
    rawInput: String,
    targetDate: LocalDate = LocalDate.now(),
    targetTime: LocalTime? = null,
    overrideEffortSeconds: Long? = null,
    reminderTriggerAtEpochMs: Long? = null,
    attachmentPaths: List<String> = emptyList(),
  ) {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return

    val nowMs = System.currentTimeMillis()
    if (trimmed == lastSubmitText && (nowMs - lastSubmitMs) < 900L) {
      return
    }
    lastSubmitText = trimmed
    lastSubmitMs = nowMs

    viewModelScope.launch(safeExceptionHandler) {
      try {
        val colleagues = (colleaguesState.value as? UiState.Success)?.data ?: emptyList()
        val depts = (departmentsState.value as? UiState.Success)?.data ?: emptyList()
        val roles = (rolesState.value as? UiState.Success)?.data ?: emptyList()
        val parsed = withContext(Dispatchers.Default) {
          TagParser.parse(trimmed, colleagues, depts, roles, overrideEffortSeconds)
        }
        val effectiveTime = targetTime ?: LocalTime.now()
        val baseLog = TagParser.toWorkLog(parsed, targetDate, effectiveTime, LogSource.CHAT)
        val newLog = baseLog.copy(
          reminderRequested = baseLog.reminderRequested || reminderTriggerAtEpochMs != null,
          reminderTriggerAtEpochMs = reminderTriggerAtEpochMs,
          attachmentPaths = attachmentPaths,
        )
        val result = repository.addWorkLog(newLog)
        result.onSuccess { docId ->
          val saved = newLog.copy(id = docId)
          if (saved.reminderTriggerAtEpochMs != null) {
            ReminderScheduler.schedule(appContext, saved)
          }
          PhifaWidgetProvider.requestRefresh(appContext)
          if (parsed.reminderRequested) {
            _events.emit(UiEvent.LaunchCalendarReminder(saved))
          } else {
            _events.emit(UiEvent.ShowMessage("Work log saved locally"))
          }
        }.onFailure { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to save log entry"))
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error submitting chat entry", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to process log entry"))
      }
    }
  }

  fun updateWorkLog(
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
    reminderTriggerAtEpochMs: Long? = null,
    attachmentPaths: List<String>? = null,
    createdAtEpochMs: Long? = null,
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      val result = repository.updateWorkLog(
        logId = logId,
        rawText = rawText,
        summary = summary,
        dateKey = dateKey,
        department = department,
        issueType = issueType,
        peopleTags = peopleTags,
        customTags = customTags,
        status = status,
        effortSeconds = effortSeconds,
        reminderRequested = reminderRequested || reminderTriggerAtEpochMs != null,
        reminderText = reminderText,
        reminderAddedToCalendar = reminderAddedToCalendar,
        reminderTriggerAtEpochMs = reminderTriggerAtEpochMs,
        attachmentPaths = attachmentPaths,
        createdAtEpochMs = createdAtEpochMs,
      )
      result.onSuccess {
        withContext(Dispatchers.IO) {
          repository.cleanupOrphanedAttachments(appContext)
        }
        if (reminderTriggerAtEpochMs != null && status != WorkStatus.DONE) {
          ReminderScheduler.schedule(
            appContext,
            WorkLog(
              id = logId,
              summary = summary,
              department = department,
              reminderText = reminderText,
              reminderTriggerAtEpochMs = reminderTriggerAtEpochMs,
              status = status.name,
            )
          )
        } else {
          ReminderScheduler.cancel(appContext, logId)
        }
        PhifaWidgetProvider.requestRefresh(appContext)
        _events.emit(UiEvent.ShowMessage("Entry updated"))
      }.onFailure { err ->
        _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to update entry"))
      }
    }
  }

  fun toggleWorkLogStatus(log: WorkLog) {
    val next = when (log.statusEnum) {
      WorkStatus.DONE -> WorkStatus.IN_PROGRESS
      WorkStatus.IN_PROGRESS -> WorkStatus.WAITING
      WorkStatus.WAITING -> WorkStatus.DONE
    }
    updateWorkLog(
      logId = log.id,
      rawText = log.rawText,
      summary = log.summary,
      dateKey = log.dateKey,
      department = log.department,
      issueType = log.issueTypeEnum,
      peopleTags = log.peopleTags,
      customTags = log.customTags,
      status = next,
      effortSeconds = log.effectiveEffortSeconds,
      reminderRequested = log.reminderRequested,
      reminderText = log.reminderText,
      reminderAddedToCalendar = log.reminderAddedToCalendar,
      reminderTriggerAtEpochMs = log.reminderTriggerAtEpochMs,
      attachmentPaths = log.attachmentPaths,
    )
  }

  fun markCalendarReminderLaunched(log: WorkLog) {
    viewModelScope.launch(safeExceptionHandler) {
      if (log.id.isNotBlank()) {
        repository.markReminderAdded(log.id)
      }
    }
  }

  fun deleteWorkLog(logId: String) {
    viewModelScope.launch(safeExceptionHandler) {
      repository.deleteWorkLog(logId, appContext)
        .onSuccess {
          ReminderScheduler.cancel(appContext, logId)
          PhifaWidgetProvider.requestRefresh(appContext)
          _events.emit(UiEvent.ShowMessage("Entry removed"))
        }
        .onFailure { _events.emit(UiEvent.ShowMessage(it.localizedMessage ?: "Delete failed")) }
    }
  }

  // --- INDEPENDENT PEOPLE, ROLES, DEPARTMENTS ---

  fun saveColleague(
    existingId: String?,
    name: String,
    roles: List<String>,
    department: String,
    notes: String?,
  ) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    val mentionKey = cleanName.uppercase()
    val cleanRoles = roles.map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { listOf("Staff") }
    val cleanDept = department.trim().uppercase().ifEmpty { "GENERAL" }

    viewModelScope.launch(safeExceptionHandler) {
      val existingDepts = (departmentsState.value as? UiState.Success)?.data?.map { it.name.uppercase() }?.toSet() ?: emptySet()
      val existingRoles = (rolesState.value as? UiState.Success)?.data?.map { it.name.lowercase() }?.toSet() ?: emptySet()
      if (cleanDept != "GENERAL" && cleanDept !in existingDepts) {
        repository.addDepartment(DepartmentItem(name = cleanDept))
      }
      cleanRoles.forEach { roleName ->
        if (roleName.lowercase() !in existingRoles) {
          repository.addRole(RoleItem(name = roleName))
        }
      }

      val result = if (existingId.isNullOrBlank()) {
        repository.addColleague(
          Colleague(
            name = cleanName,
            mentionKey = mentionKey,
            role = cleanRoles.joinToString(", "),
            roles = cleanRoles,
            department = cleanDept,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
          )
        )
      } else {
        repository.updateColleague(
          personId = existingId,
          name = cleanName,
          mentionKey = mentionKey,
          roles = cleanRoles,
          department = cleanDept,
          notes = notes,
        )
      }
      result.onSuccess {
        _events.emit(UiEvent.ShowMessage("Saved $cleanName (${cleanRoles.joinToString(", ")})"))
      }.onFailure {
        _events.emit(UiEvent.ShowMessage(it.localizedMessage ?: "Failed to save person"))
      }
    }
  }

  fun deleteColleague(personId: String) {
    viewModelScope.launch(safeExceptionHandler) {
      repository.deleteColleague(personId)
        .onSuccess { _events.emit(UiEvent.ShowMessage("Person removed")) }
        .onFailure { _events.emit(UiEvent.ShowMessage(it.localizedMessage ?: "Failed to remove person")) }
    }
  }

  fun saveDepartment(existingId: String?, name: String, description: String?) {
    val cleanName = name.trim().uppercase()
    if (cleanName.isEmpty()) return
    viewModelScope.launch(safeExceptionHandler) {
      val result = if (existingId.isNullOrBlank()) {
        repository.addDepartment(DepartmentItem(name = cleanName, description = description))
      } else {
        repository.updateDepartment(existingId, cleanName, description)
      }
      result.onSuccess {
        _events.emit(UiEvent.ShowMessage("Saved department $cleanName"))
      }.onFailure {
        _events.emit(UiEvent.ShowMessage(it.localizedMessage ?: "Failed to save department"))
      }
    }
  }

  fun deleteDepartment(deptId: String) {
    viewModelScope.launch(safeExceptionHandler) {
      repository.deleteDepartment(deptId)
        .onSuccess { _events.emit(UiEvent.ShowMessage("Department removed")) }
        .onFailure { _events.emit(UiEvent.ShowMessage(it.localizedMessage ?: "Failed to remove department")) }
    }
  }

  fun saveRole(existingId: String?, name: String, description: String?) {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    viewModelScope.launch(safeExceptionHandler) {
      val result = if (existingId.isNullOrBlank()) {
        repository.addRole(RoleItem(name = cleanName, description = description))
      } else {
        repository.updateRole(existingId, cleanName, description)
      }
      result.onSuccess {
        _events.emit(UiEvent.ShowMessage("Saved role $cleanName"))
      }.onFailure {
        _events.emit(UiEvent.ShowMessage(it.localizedMessage ?: "Failed to save role"))
      }
    }
  }

  fun deleteRole(roleId: String) {
    viewModelScope.launch(safeExceptionHandler) {
      repository.deleteRole(roleId)
        .onSuccess { _events.emit(UiEvent.ShowMessage("Role removed")) }
        .onFailure { _events.emit(UiEvent.ShowMessage(it.localizedMessage ?: "Failed to remove role")) }
    }
  }

  // --- WORK LOG IMPORT (.DOCX / .XLSX / .TXT) ---

  fun parseImportFile(context: Context, uri: Uri) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val people = (colleaguesState.value as? UiState.Success)?.data ?: emptyList()
        val parsed = withContext(Dispatchers.IO) {
          DocxManager.importFromUri(context, uri, people)
        }
        if (parsed.isEmpty()) {
          _events.emit(UiEvent.ShowMessage("No work entries found in that file."))
        } else {
          _importPreview.value = parsed
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Import parse failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to read file"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun toggleImportItemSelection(itemId: String) {
    _importPreview.value = _importPreview.value?.map {
      if (it.id == itemId) it.copy(selected = !it.selected) else it
    }
  }

  fun dismissImportPreview() {
    _importPreview.value = null
  }

  fun confirmImportSelected() {
    val selected = _importPreview.value?.filter { it.selected } ?: return
    if (selected.isEmpty()) {
      _importPreview.value = null
      return
    }
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val logs = selected.map { item ->
          TagParser.toWorkLog(item.parsed, item.date, LocalTime.of(9, 0), LogSource.IMPORT)
        }
        val result = repository.addWorkLogsBatch(logs)
        result.onSuccess { count ->
          _importPreview.value = null
          PhifaWidgetProvider.requestRefresh(appContext)
          _events.emit(UiEvent.ShowMessage("Imported $count work entries"))
        }.onFailure { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Import failed"))
        }
      } finally {
        _isBusy.value = false
      }
    }
  }

  // --- ORG IMPORT (PEOPLE, DEPARTMENTS, ROLES FROM .TXT / .CSV / .XLSX) ---

  fun parseOrgImportFile(context: Context, uri: Uri, mode: OrgImportMode = OrgImportMode.PEOPLE_AND_ORG) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val preview = withContext(Dispatchers.IO) {
          OrgImporter.parseOrgFile(context, uri, mode = mode)
        }
        if (preview.departments.isEmpty() && preview.roles.isEmpty() && preview.people.isEmpty()) {
          _events.emit(UiEvent.ShowMessage("No people, roles, or departments found. Check the import guide."))
        } else {
          _orgImportPreview.value = preview
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Org import parse failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Could not parse organization file"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun dismissOrgImportPreview() {
    _orgImportPreview.value = null
  }

  fun confirmOrgImport() {
    val preview = _orgImportPreview.value ?: return
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val existingDepts = (departmentsState.value as? UiState.Success)?.data?.map { it.name.uppercase() }?.toSet() ?: emptySet()
        val existingRoles = (rolesState.value as? UiState.Success)?.data?.map { it.name.lowercase() }?.toSet() ?: emptySet()
        val existingPeople = (colleaguesState.value as? UiState.Success)?.data?.map { it.mentionKey.uppercase() }?.toSet() ?: emptySet()

        val newDepts = preview.departments.filter { it.name.uppercase() !in existingDepts }
        val newRoles = preview.roles.filter { it.name.lowercase() !in existingRoles }
        val newPeople = preview.people.filter { it.mentionKey.uppercase() !in existingPeople }

        if (newDepts.isEmpty() && newRoles.isEmpty() && newPeople.isEmpty()) {
          _orgImportPreview.value = null
          _events.emit(UiEvent.ShowMessage("All imported items already exist in your directory."))
          return@launch
        }

        val result = repository.importOrgBatch(newDepts, newRoles, newPeople)
        result.onSuccess { count ->
          _orgImportPreview.value = null
          _events.emit(
            UiEvent.ShowMessage(
              "Imported ${newPeople.size} people, ${newRoles.size} roles, ${newDepts.size} departments ($count total)"
            )
          )
        }.onFailure { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Org import failed"))
        }
      } finally {
        _isBusy.value = false
      }
    }
  }

  // --- WORD (.DOCX), PDF (.PDF) & EXCEL (.XLSX) SCOPED EXPORTS WITH "OPEN WITH" ---

  fun exportDocxToUri(
    context: Context,
    uri: Uri,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    userEmail: String? = null,
    locationHint: String? = null,
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val allLogs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
        val filtered = DocxManager.filterLogsForExport(allLogs, anchorDate, period, scope)
        val fallbackName = when (period) {
          ExportPeriod.WEEK_MON_SAT -> DocxManager.suggestWeeklyFileName(anchorDate, scope)
          ExportPeriod.FULL_MONTH -> DocxManager.suggestMonthlyFileName(YearMonth.from(anchorDate), scope)
        }
        withContext(Dispatchers.IO) {
          DocxManager.exportToUri(context, uri, filtered, anchorDate, period, userEmail, scope)
        }
        val fileName = SaveLocationHelper.resolveDisplayName(context, uri, fallbackName)
        _events.emit(
          UiEvent.DocumentSaved(
            uri = uri,
            fileName = fileName,
            locationLabel = locationHint ?: fileName,
            mimeType = DOCX_MIME,
            entryCount = filtered.size,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "DOCX export failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Word export failed"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun exportDocxToSavedFolder(
    context: Context,
    folderUri: String,
    folderLabel: String?,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    userEmail: String? = null,
    onFallbackNeedPicker: (String) -> Unit,
  ) {
    val fileName = when (period) {
      ExportPeriod.WEEK_MON_SAT -> DocxManager.suggestWeeklyFileName(anchorDate, scope)
      ExportPeriod.FULL_MONTH -> DocxManager.suggestMonthlyFileName(YearMonth.from(anchorDate), scope)
    }
    viewModelScope.launch(safeExceptionHandler) {
      val createdUri = withContext(Dispatchers.IO) {
        SaveLocationHelper.createDocumentInTree(context, folderUri, DOCX_MIME, fileName)
      }
      if (createdUri != null) {
        exportDocxToUri(
          context = context,
          uri = createdUri,
          anchorDate = anchorDate,
          period = period,
          scope = scope,
          userEmail = userEmail,
          locationHint = "${folderLabel ?: "Selected Folder"}/$fileName",
        )
      } else {
        onFallbackNeedPicker(fileName)
      }
    }
  }

  fun exportAndShareDocx(
    context: Context,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    userEmail: String? = null,
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val allLogs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
        val filtered = DocxManager.filterLogsForExport(allLogs, anchorDate, period, scope)
        val fileName = when (period) {
          ExportPeriod.WEEK_MON_SAT -> DocxManager.suggestWeeklyFileName(anchorDate, scope)
          ExportPeriod.FULL_MONTH -> DocxManager.suggestMonthlyFileName(YearMonth.from(anchorDate), scope)
        }
        val file = withContext(Dispatchers.IO) {
          DocxManager.exportToCacheFile(context, fileName, filtered, anchorDate, period, userEmail, scope)
        }
        _events.emit(UiEvent.ShareDocumentFile(file = file, fileName = fileName, mimeType = DOCX_MIME))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "DOCX share failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Word share failed"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun exportPdfToUri(
    context: Context,
    uri: Uri,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    userEmail: String? = null,
    locationHint: String? = null,
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val allLogs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
        val filtered = DocxManager.filterLogsForExport(allLogs, anchorDate, period, scope)
        val fallbackName = PdfExporter.suggestPdfFileName(anchorDate, period, scope)
        withContext(Dispatchers.IO) {
          PdfExporter.exportToUri(context, uri, filtered, anchorDate, period, userEmail, scope)
        }
        val fileName = SaveLocationHelper.resolveDisplayName(context, uri, fallbackName)
        _events.emit(
          UiEvent.DocumentSaved(
            uri = uri,
            fileName = fileName,
            locationLabel = locationHint ?: fileName,
            mimeType = PDF_MIME,
            entryCount = filtered.size,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "PDF export failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "PDF export failed"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun exportPdfToSavedFolder(
    context: Context,
    folderUri: String,
    folderLabel: String?,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    userEmail: String? = null,
    onFallbackNeedPicker: (String) -> Unit,
  ) {
    val fileName = PdfExporter.suggestPdfFileName(anchorDate, period, scope)
    viewModelScope.launch(safeExceptionHandler) {
      val createdUri = withContext(Dispatchers.IO) {
        SaveLocationHelper.createDocumentInTree(context, folderUri, PDF_MIME, fileName)
      }
      if (createdUri != null) {
        exportPdfToUri(
          context = context,
          uri = createdUri,
          anchorDate = anchorDate,
          period = period,
          scope = scope,
          userEmail = userEmail,
          locationHint = "${folderLabel ?: "Selected Folder"}/$fileName",
        )
      } else {
        onFallbackNeedPicker(fileName)
      }
    }
  }

  fun exportAndSharePdf(
    context: Context,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    userEmail: String? = null,
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val allLogs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
        val filtered = DocxManager.filterLogsForExport(allLogs, anchorDate, period, scope)
        val fileName = PdfExporter.suggestPdfFileName(anchorDate, period, scope)
        val file = withContext(Dispatchers.IO) {
          PdfExporter.exportToCacheFile(context, fileName, filtered, anchorDate, period, userEmail, scope)
        }
        _events.emit(UiEvent.ShareDocumentFile(file = file, fileName = fileName, mimeType = PDF_MIME))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "PDF share failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "PDF share failed"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun exportXlsxToUri(
    context: Context,
    uri: Uri,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    locationHint: String? = null,
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val allLogs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
        val filtered = DocxManager.filterLogsForExport(allLogs, anchorDate, period, scope)
        val fallbackName = ExcelExporter.suggestXlsxFileName(anchorDate, period, scope)
        withContext(Dispatchers.IO) {
          ExcelExporter.exportToUri(context, uri, filtered, anchorDate, period, scope)
        }
        val fileName = SaveLocationHelper.resolveDisplayName(context, uri, fallbackName)
        _events.emit(
          UiEvent.DocumentSaved(
            uri = uri,
            fileName = fileName,
            locationLabel = locationHint ?: fileName,
            mimeType = ExcelExporter.XLSX_MIME,
            entryCount = filtered.size,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Excel export failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Excel export failed"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun exportXlsxToSavedFolder(
    context: Context,
    folderUri: String,
    folderLabel: String?,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
    onFallbackNeedPicker: (String) -> Unit,
  ) {
    val fileName = ExcelExporter.suggestXlsxFileName(anchorDate, period, scope)
    viewModelScope.launch(safeExceptionHandler) {
      val createdUri = withContext(Dispatchers.IO) {
        SaveLocationHelper.createDocumentInTree(context, folderUri, ExcelExporter.XLSX_MIME, fileName)
      }
      if (createdUri != null) {
        exportXlsxToUri(
          context = context,
          uri = createdUri,
          anchorDate = anchorDate,
          period = period,
          scope = scope,
          locationHint = "${folderLabel ?: "Selected Folder"}/$fileName",
        )
      } else {
        onFallbackNeedPicker(fileName)
      }
    }
  }

  fun exportAndShareXlsx(
    context: Context,
    anchorDate: LocalDate,
    period: ExportPeriod,
    scope: ExportScope = ExportScope(),
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val allLogs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
        val filtered = DocxManager.filterLogsForExport(allLogs, anchorDate, period, scope)
        val fileName = ExcelExporter.suggestXlsxFileName(anchorDate, period, scope)
        val file = withContext(Dispatchers.IO) {
          ExcelExporter.exportToCacheFile(context, fileName, filtered, anchorDate, period, scope)
        }
        _events.emit(UiEvent.ShareDocumentFile(file = file, fileName = fileName, mimeType = ExcelExporter.XLSX_MIME))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Excel share failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Excel share failed"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  // --- PORTABLE BACKUP & RESTORE (.ZIP WITH IMAGES OR .JSON) ---

  fun cancelActiveBackup(cancelMessage: String = "Backup cancelled. Temporary files cleaned up.") {
    val running = activeBackupJob
    if (running != null && running.isActive) {
      running.cancel(CancellationException(cancelMessage))
    }
  }

  fun clearLastBackupReport() {
    _lastBackupReport.value = null
  }

  fun exportBackupToUri(
    context: Context,
    uri: Uri,
    userSettings: UserSettings,
    locationHint: String? = null,
    cancelledMessage: String = "Backup cancelled. Temporary files cleaned up.",
  ) {
    activeBackupJob?.cancel()
    activeBackupJob = viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val profile = userSettings.backupCompressionProfile
        val baseSnapshot = withContext(Dispatchers.IO) { repository.exportSnapshot() }
        val snapshot = baseSnapshot.copy(
          settings = BackupSettingsPayload(
            languageCode = userSettings.language.code,
            savedFolderUri = userSettings.savedFolderUri,
            savedFolderLabel = userSettings.savedFolderLabel,
            githubUsername = userSettings.githubUsername.takeIf { it.isNotBlank() },
            backupCompressionProfile = profile.code,
          )
        )
        val totalPhotos = snapshot.workLogs.flatMap { it.attachmentPaths }.distinct().size
        val hasPhotos = totalPhotos > 0
        val fallbackName = BackupManager.suggestBackupFileName(asZip = hasPhotos)
        val mime = if (hasPhotos) "application/zip" else "application/json"
        if (hasPhotos) {
          _backupProgress.value = BackupProgressState(0, totalPhotos)
        }
        val report: BackupCompressionReport? = withContext(Dispatchers.IO) {
          if (hasPhotos) {
            BackupManager.exportZipToUri(
              context = context,
              uri = uri,
              payload = snapshot,
              profile = profile,
              onProgress = { done, total, currentName ->
                _backupProgress.value = BackupProgressState(done, total, currentName)
              },
              isCancelled = { !isActive },
            )
          } else {
            BackupManager.exportToUri(context, uri, snapshot)
            null
          }
        }
        _lastBackupReport.value = report
        val fileName = SaveLocationHelper.resolveDisplayName(context, uri, fallbackName)
        _events.emit(
          UiEvent.DocumentSaved(
            uri = uri,
            fileName = fileName,
            locationLabel = locationHint ?: fileName,
            mimeType = mime,
            entryCount = snapshot.workLogs.size + snapshot.people.size + snapshot.departments.size + snapshot.roles.size + snapshot.templates.size,
            compressionReport = report,
          )
        )
      } catch (e: CancellationException) {
        withContext(NonCancellable) {
          BackupManager.cleanupStaging(appContext)
        }
        _events.tryEmit(UiEvent.ShowMessage(e.message ?: cancelledMessage))
      } catch (e: Exception) {
        Log.e(TAG, "Backup export failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Backup save failed"))
      } finally {
        _backupProgress.value = null
        _isBusy.value = false
        activeBackupJob = null
      }
    }
  }

  fun exportBackupToSavedFolder(
    context: Context,
    userSettings: UserSettings,
    onFallbackNeedPicker: (fileName: String, isZip: Boolean) -> Unit,
  ) {
    viewModelScope.launch(safeExceptionHandler) {
      val logs = (workLogsState.value as? UiState.Success)?.data ?: emptyList()
      val hasPhotos = logs.any { it.attachmentPaths.isNotEmpty() }
      val fileName = BackupManager.suggestBackupFileName(asZip = hasPhotos)
      val mime = if (hasPhotos) "application/zip" else "application/json"
      val folderUri = userSettings.savedFolderUri
      if (folderUri.isNullOrBlank()) {
        onFallbackNeedPicker(fileName, hasPhotos)
        return@launch
      }
      val createdUri = withContext(Dispatchers.IO) {
        SaveLocationHelper.createDocumentInTree(context, folderUri, mime, fileName)
      }
      if (createdUri != null) {
        exportBackupToUri(
          context = context,
          uri = createdUri,
          userSettings = userSettings,
          locationHint = "${userSettings.savedFolderLabel ?: "Selected Folder"}/$fileName",
        )
      } else {
        onFallbackNeedPicker(fileName, hasPhotos)
      }
    }
  }

  fun exportAndShareBackup(
    context: Context,
    userSettings: UserSettings,
    cancelledMessage: String = "Backup cancelled. Temporary files cleaned up.",
  ) {
    activeBackupJob?.cancel()
    activeBackupJob = viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val profile = userSettings.backupCompressionProfile
        val baseSnapshot = withContext(Dispatchers.IO) { repository.exportSnapshot() }
        val snapshot = baseSnapshot.copy(
          settings = BackupSettingsPayload(
            languageCode = userSettings.language.code,
            savedFolderUri = userSettings.savedFolderUri,
            savedFolderLabel = userSettings.savedFolderLabel,
            githubUsername = userSettings.githubUsername.takeIf { it.isNotBlank() },
            backupCompressionProfile = profile.code,
          )
        )
        val totalPhotos = snapshot.workLogs.flatMap { it.attachmentPaths }.distinct().size
        val hasPhotos = totalPhotos > 0
        val fileName = BackupManager.suggestBackupFileName(asZip = hasPhotos)
        val mime = if (hasPhotos) "application/zip" else "application/json"
        if (hasPhotos) {
          _backupProgress.value = BackupProgressState(0, totalPhotos)
        }
        val (file, report) = withContext(Dispatchers.IO) {
          if (hasPhotos) {
            BackupManager.exportZipToCacheFile(
              context = context,
              fileName = fileName,
              payload = snapshot,
              profile = profile,
              onProgress = { done, total, currentName ->
                _backupProgress.value = BackupProgressState(done, total, currentName)
              },
              isCancelled = { !isActive },
            )
          } else {
            BackupManager.exportToCacheFile(context, fileName, snapshot) to null
          }
        }
        _lastBackupReport.value = report
        _events.emit(UiEvent.ShareDocumentFile(file = file, fileName = fileName, mimeType = mime))
      } catch (e: CancellationException) {
        withContext(NonCancellable) {
          BackupManager.cleanupStaging(appContext)
        }
        _events.tryEmit(UiEvent.ShowMessage(e.message ?: cancelledMessage))
      } catch (e: Exception) {
        Log.e(TAG, "Backup share failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Backup share failed"))
      } finally {
        _backupProgress.value = null
        _isBusy.value = false
        activeBackupJob = null
      }
    }
  }

  fun parseBackupFile(context: Context, uri: Uri) {
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val payload = withContext(Dispatchers.IO) {
          BackupManager.parseFromUri(context, uri)
        }
        val hasAnyContent = payload.workLogs.isNotEmpty() ||
          payload.people.isNotEmpty() ||
          payload.departments.isNotEmpty() ||
          payload.roles.isNotEmpty() ||
          payload.templates.isNotEmpty() ||
          payload.settings != null
        if (!hasAnyContent) {
          withContext(Dispatchers.IO) { BackupManager.cleanupStaging(appContext) }
          val msg = if (payload.validation.skippedRecords > 0) {
            "Backup contains no valid records (${payload.validation.skippedRecords} invalid record(s) skipped)."
          } else {
            "Backup file is empty."
          }
          _events.emit(UiEvent.ShowMessage(msg))
        } else {
          _backupPreview.value = payload
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        withContext(Dispatchers.IO) { BackupManager.cleanupStaging(appContext) }
        Log.e(TAG, "Backup parse failed", e)
        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Invalid backup file"))
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun dismissBackupPreview() {
    _backupPreview.value = null
    viewModelScope.launch(Dispatchers.IO) {
      BackupManager.cleanupStaging(appContext)
    }
  }

  fun confirmBackupRestore(
    replaceExisting: Boolean,
    onApplySettings: suspend (BackupSettingsPayload) -> Unit = {},
  ) {
    val payload = _backupPreview.value ?: return
    viewModelScope.launch(safeExceptionHandler) {
      _isBusy.value = true
      try {
        val result = withContext(Dispatchers.IO) {
          repository.restoreBackup(appContext, payload, replaceExisting)
        }
        result.onSuccess { restored ->
          payload.settings?.let { onApplySettings(it) }
          ReminderScheduler.rescheduleUpcoming(appContext, payload.workLogs)
          PhifaWidgetProvider.requestRefresh(appContext)
          _backupPreview.value = null
          val modeLabel = if (replaceExisting) "Restored" else "Merged"
          val extras = buildList {
            if (payload.validation.skippedRecords > 0) add("${payload.validation.skippedRecords} invalid skipped")
            if (payload.validation.missingAttachments.isNotEmpty()) add("${payload.validation.missingAttachments.size} missing photo(s)")
          }
          val extraNote = if (extras.isNotEmpty()) " (${extras.joinToString(", ")})" else ""
          _events.emit(UiEvent.ShowMessage("$modeLabel $restored items from backup$extraNote"))
        }.onFailure { err ->
          _backupPreview.value = null
          _events.emit(
            UiEvent.ShowMessage(
              "Restore failed (existing vault kept intact): ${err.localizedMessage ?: "Unknown error"}"
            )
          )
        }
      } finally {
        withContext(Dispatchers.IO) {
          BackupManager.cleanupStaging(appContext)
        }
        _isBusy.value = false
      }
    }
  }

  private fun computeMetrics(
    allLogs: List<WorkLog>,
    people: List<Colleague>,
    timeframe: DashboardTimeframe,
  ): DashboardMetrics {
    val today = LocalDate.now()
    val todayStr = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val (mon, sat) = DocxManager.weekBoundsMonToSat(today)
    val monStr = mon.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val satStr = sat.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val prevMonStr = mon.minusWeeks(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
    val prevSatStr = sat.minusWeeks(1).format(DateTimeFormatter.ISO_LOCAL_DATE)

    val currentMonthKey = today.format(DateTimeFormatter.ofPattern("yyyy-MM"))
    val prevMonthKey = today.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"))

    val filtered = when (timeframe) {
      DashboardTimeframe.WEEK -> allLogs.filter { it.dateKey in monStr..satStr }
      DashboardTimeframe.MONTH -> allLogs.filter { it.monthKey == currentMonthKey }
      DashboardTimeframe.ALL -> allLogs
    }

    val prevLogs = when (timeframe) {
      DashboardTimeframe.WEEK -> allLogs.filter { it.dateKey in prevMonStr..prevSatStr }
      DashboardTimeframe.MONTH -> allLogs.filter { it.monthKey == prevMonthKey }
      DashboardTimeframe.ALL -> emptyList()
    }
    val hasComparison = timeframe != DashboardTimeframe.ALL && allLogs.isNotEmpty()

    val totalSec = filtered.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L)
    val totalMin = totalSec / 60L
    val realLogs = filtered.filter { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
    val manufLogs = filtered.filter { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }
    val routineLogs = filtered.filter { it.issueTypeEnum == IssueType.ROUTINE }
    val projectLogs = filtered.filter { it.issueTypeEnum == IssueType.PROJECT }
    val realSec = realLogs.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L)

    val deptGroups = filtered.groupBy { it.department }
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
      .sortedByDescending { it.count }

    val weeklyCadence = (0L..5L).map { offset ->
      val d = mon.plusDays(offset)
      val dKey = d.format(DateTimeFormatter.ISO_LOCAL_DATE)
      val dayLogs = allLogs.filter { it.dateKey == dKey }
      DayLoad(
        dayShort = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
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
        personCounts.getOrPut(key) { mutableListOf() }.add(log)
      }
    }
    val topPeople = personCounts.map { (key, list) ->
      val matched = peopleByKey[key] ?: peopleByName[key]
      PersonLoad(
        name = matched?.name ?: key,
        role = matched?.let { "${it.department} • ${it.rolesSummary}" } ?: "Unassigned Role",
        count = list.size,
        realEmergencies = list.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY },
        manufacturedEmergencies = list.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY },
      )
    }.sortedByDescending { it.count }.take(8)

    val hoursStr = WorkLog.formatEffort(totalSec).ifEmpty { "0mn" }
    val topDeptText = deptGroups.take(3).joinToString(", ") { "${it.department} (${it.count})" }
      .ifEmpty { "None yet" }
    val bossReport = buildString {
      appendLine("PHIFA IT PROGRESS REPORT (${timeframe.label})")
      appendLine("Company: Phifa (dipcoparts.sa)")
      appendLine("Tasks Completed/Logged: ${filtered.size} ($hoursStr logged effort)")
      appendLine("Real Emergencies: ${realLogs.size} | Manufactured Urgencies: ${manufLogs.size}")
      appendLine("Routine Ops: ${routineLogs.size} | Projects: ${projectLogs.size}")
      appendLine("Top Department Demand: $topDeptText")
      if (filtered.isNotEmpty()) {
        appendLine("\nRecent Highlights:")
        filtered.take(5).forEach { entry ->
          appendLine("• [${entry.dateKey}] ${entry.summary} (${entry.department})")
        }
      }
    }

    return DashboardMetrics(
      todayCount = allLogs.count { it.dateKey == todayStr },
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
      previousEffortSeconds = prevLogs.sumOf { it.effectiveEffortSeconds }.coerceAtLeast(0L),
      previousRealEmergencies = prevLogs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY },
      previousManufacturedEmergencies = prevLogs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY },
      hasComparison = hasComparison,
    )
  }

  private companion object {
    const val TAG = "MainVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
    const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val PDF_MIME = "application/pdf"
  }
}
