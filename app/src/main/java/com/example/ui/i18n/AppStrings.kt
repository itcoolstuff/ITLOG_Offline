package com.example.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import com.example.data.local.AppLanguage
import com.example.domain.BackupCompressionProfile
import com.example.model.IssueType
import com.example.model.WorkStatus
import java.util.Locale

@Immutable
interface AppStrings {
  val language: AppLanguage
  val javaLocale: Locale

  // Navigation & Top Bar
  val navLog: String
  val navDashboard: String
  val navPeople: String
  val navDocs: String
  val subtitleOps: String
  val localVaultBadge: String
  val openSettingsCd: String

  // Settings Dialog
  val settingsTitle: String
  val settingsLanguageSection: String
  val settingsLanguageHint: String
  val settingsSaveFolderSection: String
  val settingsSaveFolderHint: String
  val settingsFolderNotSet: String
  val settingsChooseFolderBtn: String
  val settingsResetFolderBtn: String
  val settingsBackupSection: String
  val settingsBackupHint: String
  val settingsNotificationsSection: String
  val settingsNotificationsAllowed: String
  val settingsNotificationsBlocked: String
  val settingsOpenSystemNotifications: String
  val settingsStorageSection: String
  val settingsStorageSummary: String
  val settingsAboutSection: String
  val settingsVersionLabel: String
  val settingsAuthorEmailLabel: String
  val settingsGithubLabel: String
  val settingsGithubPlaceholder: String
  val howImportWorksBtn: String
  val close: String
  val cancel: String
  val save: String
  val delete: String

  // File Saved / Open With Dialog
  val fileSavedTitle: String
  val savedToLabel: String
  val openWithAppBtn: String
  val shareFileBtn: String
  val noViewerAppMsg: String

  // Issue & Status labels
  val issueRealEmergency: String
  val issueManufactured: String
  val issueRoutine: String
  val issueProject: String
  val statusDone: String
  val statusInProgress: String
  val statusWaiting: String

  // Log Screen
  val filterAll: String
  val filterToday: String
  val filterRealEmergency: String
  val filterManufactured: String
  val filterReminders: String
  val filterPending: String
  val drillDownClearBtn: String
  val followUpBtn: String
  val templatesBtn: String
  val templatesTitle: String
  val saveAsTemplateBtn: String
  val templateTitleLabel: String
  val templatePromptLabel: String
  val attachPhotoBtn: String
  val takePhotoBtn: String
  val choosePhotosBtn: String
  val photosLabel: String
  val photosImportingLabel: (Int, Int) -> String
  val photosAddedSuccess: (Int, Int) -> String
  val photosFailedAllMsg: String
  val cameraPhotoAddedMsg: String
  val cameraCancelledMsg: String
  val cameraCaptureFailedMsg: String
  val maxPhotosReachedMsg: (Int) -> String
  val localReminderBtn: String
  val localReminderTitle: String
  val localReminderClear: String
  val searchPlaceholder: String
  val today: String
  val yesterday: String
  val nowAuto: String
  val effortOptional: String
  val effortDialogTitle: String
  val effortValueLabel: String
  val effortClearBtn: String
  val selectTimeTitle: String
  val timeLabel: String
  val composerPlaceholder: String
  val tagPickerHeaderAt: String
  val tagPickerHeaderSlash: String
  val emptyTitleAny: String
  val emptyTitleFresh: String
  val emptyBodyAny: String
  val emptyBodyFresh: String
  val emptySampleBtn: String
  val loggedCount: (Int) -> String
  val calendarAdded: String
  val addToCalendar: String
  val selectEntryDateTitle: String
  val editWorkEntryTitle: String
  val detailedSummaryLabel: String
  val departmentLabel: String
  val issueClassificationLabel: String
  val statusLabel: String
  val dateLabel: String
  val minutesLabel: String
  val peopleCommaLabel: String
  val reminderNoteLabel: String
  val googleCalendarBtn: String
  val linkPersonTitle: (String) -> String
  val rolesSelectMultiple: String
  val customRoleOptional: String
  val saveAndLinkBtn: String
  val noCalendarAppMsg: String

  // Dashboard Screen
  val tfWeek: String
  val tfMonth: String
  val tfAll: String
  val kpiTodayWeek: String
  val kpiMonSatLogged: String
  val kpiFocusEffort: String
  val kpiTasksInPeriod: (Int) -> String
  val kpiRealEmergencies: String
  val kpiCriticalLoad: (String) -> String
  val kpiManufactured: String
  val kpiPctOfEmergencies: (Int) -> String
  val kpiNoNoiseYet: String
  val vsPrevWeek: String
  val vsPrevMonth: String
  val tapToDrillHint: String
  val bossCardTitle: String
  val bossCardSubtitle: String
  val shareReportBtn: String
  val copyBriefBtn: String
  val bossCopiedMsg: String
  val chartSignalTitle: String
  val chartSignalSubtitle: String
  val chartDeptTitle: String
  val chartDeptSubtitle: String
  val chartCadenceTitle: String
  val chartCadenceSubtitle: String
  val chartPeopleTitle: String
  val chartPeopleSubtitle: String
  val chartPeopleEmpty: String
  val dashTodayTitle: String
  val dashTodayLogsLabel: String
  val dashTodayEffortLabel: String
  val dashTodayDoneLabel: String
  val dashTodayPendingLabel: String
  val dashTodayEmergencyLabel: String
  val dashTodayRoutineLabel: String
  val dashTodayPhotosLabel: String
  val dashEffortNote: String
  val dashTimelineTitle: String
  val dashTimelineSubtitle: String
  val dashTimelineEmpty: String
  val dashTimelineShowMore: (Int) -> String
  val dashTimelineShowLess: String
  val dashInsightsTitle: String
  val dashInsightsSubtitle: String
  val dashInsightsActiveDays: String
  val dashInsightsAvgPerDay: String
  val dashInsightsPeakWeekday: String
  val dashInsightsTopDept: String
  val dashInsightsTopCategory: String
  val dashInsightsDonePending: String
  val dashComparisonTitle: String
  val dashComparisonCompletedLabel: String
  val dashComparisonVolumeLabel: String
  val dashComparisonEffortLabel: String
  val dashComparisonEmergenciesLabel: String
  val dashComparisonNoBaseline: String
  val dashPulseTitle: String
  val dashPulseSubtitle: String
  val dashPulseEmergencyVsRoutine: String
  val dashPulseSupportedDepts: String
  val dashPulseCategories: String
  val dashPulseRecurringDepts: String
  val dashPulseRecurringPeople: String
  val dashPulseNoneRecurring: String

  // People Screen
  val tabPeople: String
  val tabDepartments: String
  val tabRoles: String
  val sortName: String
  val sortLogs: String
  val sortAssigned: String
  val groupNone: String
  val groupByDept: String
  val groupByRole: String
  val peopleIntro: String
  val importTxtExcelBtn: String
  val importDeptsBtn: String
  val detectedMentionsTitle: String
  val linkDeptRolesBtn: String
  val noPeopleTitle: String
  val noPeopleSubtitle: String
  val deptsIntro: String
  val noDeptsTitle: String
  val noDeptsSubtitle: String
  val rolesIntro: String
  val importRolesTxtBtn: String
  val noRolesTitle: String
  val noRolesSubtitle: String
  val addPersonTitle: String
  val editPersonTitle: String
  val addDeptTitle: String
  val editDeptTitle: String
  val addRoleTitle: String
  val editRoleTitle: String
  val removePersonBtn: String
  val importAllBtn: String

  // OPS Screen (Reports, Imports & Backup)
  val exportReportsTitle: String
  val exportReportsSubtitle: String
  val periodWeek: String
  val periodMonth: String
  val scopeFilterAll: String
  val scopeDeptLabel: String
  val scopePersonLabel: String
  val scopeTypeLabel: String
  val previousBtn: String
  val nextBtn: String
  val entriesReady: (Int) -> String
  val saveDocxBtn: String
  val shareWordBtn: String
  val savePdfBtn: String
  val sharePdfBtn: String
  val saveXlsxBtn: String
  val shareXlsxBtn: String
  val importLogsTitle: String
  val importLogsSubtitle: String
  val importLogsExplain: String
  val importLogsBtn: String
  val processingBtn: String
  val importOrgTitle: String
  val importOrgSubtitle: String
  val importOrgPeopleBtn: String
  val importOrgDeptsBtn: String
  val importOrgRolesBtn: String
  val viewSyntaxBtn: String
  val hideSyntaxBtn: String
  val copySampleBtn: String
  val sampleCopiedMsg: String
  val backupTitle: String
  val backupSubtitle: String
  val backupZipNote: (Int) -> String
  val backupCompressionTitle: String
  val backupProfileOriginal: String
  val backupProfileOriginalHint: String
  val backupProfileBalanced: String
  val backupProfileBalancedHint: String
  val backupProfileCompact: String
  val backupProfileCompactHint: String
  val backupProgressLabel: (Int, Int) -> String
  val backupPreparingZipLabel: String
  val backupCancelledMsg: String
  val backupStatsTitle: String
  val backupStatsProfileLabel: String
  val backupStatsOriginalImages: String
  val backupStatsCompressedImages: String
  val backupStatsZipSize: String
  val backupStatsSpaceSaved: String
  val backupStatsCountsLabel: (Int, Int, Int) -> String
  val backupStatsUnoptimizedLabel: (String) -> String
  val backupStatsMissingOnDisk: (Int) -> String
  val saveBackupBtn: String
  val shareBackupBtn: String
  val restoreBackupBtn: String
  val restoreDialogTitle: String
  val restoreDialogHint: String
  val restoreMergeExplain: String
  val restoreReplaceExplain: String
  val restoreWarningsTitle: String
  val restoreSkippedCountLabel: (Int) -> String
  val restoreMissingAttachmentsLabel: (Int) -> String
  val replaceAllBtn: String
  val mergeNewBtn: String

  fun issueLabel(type: IssueType): String = when (type) {
    IssueType.REAL_EMERGENCY -> issueRealEmergency
    IssueType.MANUFACTURED_EMERGENCY -> issueManufactured
    IssueType.ROUTINE -> issueRoutine
    IssueType.PROJECT -> issueProject
  }

  fun statusText(status: WorkStatus): String = when (status) {
    WorkStatus.DONE -> statusDone
    WorkStatus.IN_PROGRESS -> statusInProgress
    WorkStatus.WAITING -> statusWaiting
  }

  fun profileLabel(profile: BackupCompressionProfile): String = when (profile) {
    BackupCompressionProfile.ORIGINAL -> backupProfileOriginal
    BackupCompressionProfile.BALANCED -> backupProfileBalanced
    BackupCompressionProfile.COMPACT -> backupProfileCompact
  }

  fun profileHint(profile: BackupCompressionProfile): String = when (profile) {
    BackupCompressionProfile.ORIGINAL -> backupProfileOriginalHint
    BackupCompressionProfile.BALANCED -> backupProfileBalancedHint
    BackupCompressionProfile.COMPACT -> backupProfileCompactHint
  }
}

object EnglishStrings : AppStrings {
  override val language = AppLanguage.ENGLISH
  override val javaLocale: Locale = Locale.ENGLISH
  override val navLog = "Log"
  override val navDashboard = "Dashboard"
  override val navPeople = "People"
  override val navDocs = "OPS"
  override val subtitleOps = "dipcoparts.sa • IT Operations"
  override val localVaultBadge = "Local Vault"
  override val openSettingsCd = "Open settings"
  override val settingsTitle = "Settings"
  override val settingsLanguageSection = "Language"
  override val settingsLanguageHint = "Switch interface text immediately between English and French."
  override val settingsSaveFolderSection = "Default Save Folder"
  override val settingsSaveFolderHint = "Choose a folder where Word, PDF reports and JSON backups save automatically."
  override val settingsFolderNotSet = "Default: Ask save location each time"
  override val settingsChooseFolderBtn = "Choose Folder"
  override val settingsResetFolderBtn = "Clear"
  override val settingsBackupSection = "Database & Parameters Backup"
  override val settingsBackupHint = "Export your entire SQLite vault and app preferences to JSON or restore them on any phone."
  override val settingsNotificationsSection = "Notifications (Galaxy A06 / One UI 8)"
  override val settingsNotificationsAllowed = "Notifications are allowed on this device."
  override val settingsNotificationsBlocked = "Notifications are blocked. Allow them in Android Settings for reminders."
  override val settingsOpenSystemNotifications = "Notification Settings"
  override val settingsStorageSection = "Offline Storage"
  override val settingsStorageSummary = "All work logs, people, departments, and roles are stored locally on your device. Use OPS or Backup above to move data between phones."
  override val settingsAboutSection = "Info & About"
  override val settingsVersionLabel = "Version"
  override val settingsAuthorEmailLabel = "Email"
  override val settingsGithubLabel = "GitHub Credit"
  override val settingsGithubPlaceholder = "Set GitHub username"
  override val howImportWorksBtn = "Import Guide & Index"
  override val close = "Close"
  override val cancel = "Cancel"
  override val save = "Save"
  override val delete = "Delete"
  override val fileSavedTitle = "File Saved"
  override val savedToLabel = "Location"
  override val openWithAppBtn = "Open With..."
  override val shareFileBtn = "Share"
  override val noViewerAppMsg = "No app found on device to open this file"
  override val issueRealEmergency = "Real Emergency"
  override val issueManufactured = "Manufactured"
  override val issueRoutine = "Routine"
  override val issueProject = "Project"
  override val statusDone = "Done"
  override val statusInProgress = "In Progress"
  override val statusWaiting = "Waiting"
  override val filterAll = "All"
  override val filterToday = "Today"
  override val filterRealEmergency = "Real Emergency"
  override val filterManufactured = "Manufactured"
  override val filterReminders = "Reminders"
  override val filterPending = "Pending"
  override val drillDownClearBtn = "Clear Filter"
  override val followUpBtn = "Follow Up"
  override val templatesBtn = "Templates"
  override val templatesTitle = "Quick Task Templates"
  override val saveAsTemplateBtn = "Save as Template"
  override val templateTitleLabel = "Template Name"
  override val templatePromptLabel = "Task Text (@tags & /commands)"
  override val attachPhotoBtn = "Photo"
  override val takePhotoBtn = "Take Photo"
  override val choosePhotosBtn = "Choose Photos"
  override val photosLabel = "Photos"
  override val photosImportingLabel: (Int, Int) -> String = { done, total -> "Importing $done of $total..." }
  override val photosAddedSuccess: (Int, Int) -> String = { added, attempted -> "$added of $attempted photo(s) added" }
  override val photosFailedAllMsg = "Unable to import selected photos."
  override val cameraPhotoAddedMsg = "Photo captured and attached."
  override val cameraCancelledMsg = "Camera capture cancelled."
  override val cameraCaptureFailedMsg = "Could not launch camera or save captured photo."
  override val maxPhotosReachedMsg: (Int) -> String = { max -> "Maximum $max photos per work log reached." }
  override val localReminderBtn = "Alarm"
  override val localReminderTitle = "Local Reminder Alarm"
  override val localReminderClear = "No Alarm"
  override val searchPlaceholder = "Search task, @department, or person..."
  override val today = "Today"
  override val yesterday = "Yesterday"
  override val nowAuto = "Time: Now"
  override val effortOptional = "Effort (Opt.)"
  override val effortDialogTitle = "Optional Effort Time"
  override val effortValueLabel = "Duration"
  override val effortClearBtn = "No Effort"
  override val selectTimeTitle = "Select Entry Time"
  override val timeLabel = "Time (HH:mm)"
  override val composerPlaceholder = "Type a task... @ for people/dept/role, / for commands"
  override val tagPickerHeaderAt = "@ People, Departments & Roles"
  override val tagPickerHeaderSlash = "/ Commands"
  override val emptyTitleAny = "No matching entries"
  override val emptyTitleFresh = "Your Phifa Ops Log is ready"
  override val emptyBodyAny = "Try clearing the filter or search query."
  override val emptyBodyFresh = "Type what you did below like a chat message. Use @ for your saved people, departments & roles, or / for date, time, effort & commands."
  override val emptySampleBtn = "Try example: Requisition 3 batterie UPS"
  override val loggedCount: (Int) -> String = { count -> "$count logged" }
  override val calendarAdded = "Calendar Added"
  override val addToCalendar = "Add to Calendar"
  override val selectEntryDateTitle = "Select Entry Date"
  override val editWorkEntryTitle = "Edit Work Entry"
  override val detailedSummaryLabel = "Detailed Summary"
  override val departmentLabel = "Department"
  override val issueClassificationLabel = "Issue Classification"
  override val statusLabel = "Status"
  override val dateLabel = "Date (YYYY-MM-DD)"
  override val minutesLabel = "Effort"
  override val peopleCommaLabel = "People (comma separated)"
  override val reminderNoteLabel = "Calendar Reminder Note (@SETREMINDER)"
  override val googleCalendarBtn = "Google Calendar"
  override val linkPersonTitle: (String) -> String = { name -> "Link @$name" }
  override val rolesSelectMultiple = "Roles (select one or multiple)"
  override val customRoleOptional = "Or add custom role (optional)"
  override val saveAndLinkBtn = "Save & Link"
  override val noCalendarAppMsg = "No calendar app available on device"
  override val tfWeek = "This Week (Mon–Sat)"
  override val tfMonth = "This Month"
  override val tfAll = "All Time"
  override val kpiTodayWeek = "Today / Week"
  override val kpiMonSatLogged = "Mon–Sat logged"
  override val kpiFocusEffort = "Focus Effort"
  override val kpiTasksInPeriod: (Int) -> String = { count -> "$count tasks in period" }
  override val kpiRealEmergencies = "Real Emergencies"
  override val kpiCriticalLoad: (String) -> String = { dur -> "$dur critical load" }
  override val kpiManufactured = "Manufactured"
  override val kpiPctOfEmergencies: (Int) -> String = { pct -> "$pct% of emergencies" }
  override val kpiNoNoiseYet = "No noise yet"
  override val vsPrevWeek = "vs last wk"
  override val vsPrevMonth = "vs last mo"
  override val tapToDrillHint = "Tap any item to inspect logs"
  override val bossCardTitle = "Management Progress Brief"
  override val bossCardSubtitle = "Show leadership exactly what IT resolved, where department demand concentrates, and which emergencies were real vs. avoidable."
  override val shareReportBtn = "Share Report"
  override val copyBriefBtn = "Copy Brief"
  override val bossCopiedMsg = "Boss progress brief copied to clipboard"
  override val chartSignalTitle = "Signal vs. Noise (Issue Classification)"
  override val chartSignalSubtitle = "Separate real IT emergencies from manufactured urgency so you can manage more and firefight less."
  override val chartDeptTitle = "Effort & Demand by Department"
  override val chartDeptSubtitle = "Where your IT capacity is pulled most across Phifa."
  override val chartCadenceTitle = "Monday–Saturday Workweek Cadence"
  override val chartCadenceSubtitle = "Daily volume and emergency spikes for your active workweek."
  override val chartPeopleTitle = "Top Requesters & Roles"
  override val chartPeopleSubtitle = "People & roles driving tickets and escalations."
  override val chartPeopleEmpty = "Tag people with @NAME (e.g. @BOSS PHARAH) to track demand by person and role."
  override val dashTodayTitle = "Today's Activity — At a Glance"
  override val dashTodayLogsLabel = "Logs Today"
  override val dashTodayEffortLabel = "Recorded Effort"
  override val dashTodayDoneLabel = "Completed"
  override val dashTodayPendingLabel = "Pending / Ongoing"
  override val dashTodayEmergencyLabel = "Emergencies"
  override val dashTodayRoutineLabel = "Routine Ops"
  override val dashTodayPhotosLabel = "With Photo Evidence"
  override val dashEffortNote = "Recorded effort reflects optional logged durations, not total shift length."
  override val dashTimelineTitle = "Daily Activity Timeline"
  override val dashTimelineSubtitle = "Organized by log date & stored time • Tap to view log details"
  override val dashTimelineEmpty = "No entries recorded for this period yet."
  override val dashTimelineShowMore: (Int) -> String = { total -> "Show all ($total)" }
  override val dashTimelineShowLess = "Show fewer"
  override val dashInsightsTitle = "Personal Workload Insights"
  override val dashInsightsSubtitle = "Derived strictly from stored logs in the active timeframe."
  override val dashInsightsActiveDays = "Active Days"
  override val dashInsightsAvgPerDay = "Avg / Active Day"
  override val dashInsightsPeakWeekday = "Most Active Weekday"
  override val dashInsightsTopDept = "Most Supported Dept"
  override val dashInsightsTopCategory = "Most Common Category"
  override val dashInsightsDonePending = "Completed vs Pending"
  override val dashComparisonTitle = "Period-over-Period Comparison"
  override val dashComparisonCompletedLabel = "Completed Tasks"
  override val dashComparisonVolumeLabel = "Work Logs"
  override val dashComparisonEffortLabel = "Recorded Effort"
  override val dashComparisonEmergenciesLabel = "Emergencies"
  override val dashComparisonNoBaseline = "0 prior"
  override val dashPulseTitle = "IT Operations Pulse"
  override val dashPulseSubtitle = "Workload patterns and recurring support demand across Phifa."
  override val dashPulseEmergencyVsRoutine = "Emergency vs. Routine/Project"
  override val dashPulseSupportedDepts = "Most Supported Departments"
  override val dashPulseCategories = "Frequent Request Categories"
  override val dashPulseRecurringDepts = "Recurring Dept Requests"
  override val dashPulseRecurringPeople = "Repeated Support Requests"
  override val dashPulseNoneRecurring = "No recurring multi-request patterns in this period yet."
  override val tabPeople = "People"
  override val tabDepartments = "Departments"
  override val tabRoles = "Roles"
  override val sortName = "Name"
  override val sortLogs = "Most Logs"
  override val sortAssigned = "Most Assigned"
  override val groupNone = "All"
  override val groupByDept = "By Dept"
  override val groupByRole = "By Role"
  override val peopleIntro = "People linked to Departments & Multi-Roles"
  override val importTxtExcelBtn = "Import TXT/Excel"
  override val importDeptsBtn = "Import Dept"
  override val detectedMentionsTitle = "Detected @mentions to link"
  override val linkDeptRolesBtn = "Link Dept & Roles"
  override val noPeopleTitle = "No people linked yet"
  override val noPeopleSubtitle = "Tap + to add people and link them to a department and multiple roles, or import from a TXT/CSV/Excel file."
  override val deptsIntro = "Create, import, and manage departments, then tag them with @."
  override val noDeptsTitle = "No custom departments yet"
  override val noDeptsSubtitle = "Tap + to add departments like DIRECTION GENERALE, FINANCE, SHOWROOM, or IT, or import a file."
  override val rolesIntro = "Manage roles independently. A person can hold multiple roles."
  override val importRolesTxtBtn = "Import Roles"
  override val noRolesTitle = "No custom roles yet"
  override val noRolesSubtitle = "Tap + to add roles (Manager, Showroom Seller, Approver) or import them from a .txt/.xlsx file."
  override val addPersonTitle = "Add & Link Person"
  override val editPersonTitle = "Edit Person Links"
  override val addDeptTitle = "Add Department"
  override val editDeptTitle = "Edit Department"
  override val addRoleTitle = "Add Role"
  override val editRoleTitle = "Edit Role"
  override val removePersonBtn = "Remove Person"
  override val importAllBtn = "Import All"
  override val exportReportsTitle = "Export Word, PDF & Excel Reports"
  override val exportReportsSubtitle = "Clean Mon–Sat weekly or paginated monthly reports"
  override val periodWeek = "Week (Mon–Sat)"
  override val periodMonth = "Full Month"
  override val scopeFilterAll = "All Scope"
  override val scopeDeptLabel = "Dept"
  override val scopePersonLabel = "Person"
  override val scopeTypeLabel = "Type"
  override val previousBtn = "Previous"
  override val nextBtn = "Next"
  override val entriesReady: (Int) -> String = { count -> "$count entries ready" }
  override val saveDocxBtn = "Save .docx"
  override val shareWordBtn = "Share Word"
  override val savePdfBtn = "Save .pdf"
  override val sharePdfBtn = "Share PDF"
  override val saveXlsxBtn = "Save .xlsx"
  override val shareXlsxBtn = "Share Excel"
  override val importLogsTitle = "Import Previous Work Logs"
  override val importLogsSubtitle = "Word (.docx), Excel (.xlsx), or plain text (.txt)"
  override val importLogsExplain = "Bring historical daily tasks from Word reports, Excel sheets, or text notes into Phifa Log with a preview checklist before saving."
  override val importLogsBtn = "Import .docx / .xlsx / .txt Work Logs"
  override val processingBtn = "Processing..."
  override val importOrgTitle = "Import People, Departments & Roles"
  override val importOrgSubtitle = "Bulk import from .txt / .csv or Excel (.xlsx). Separate multiple roles by | or ;"
  override val importOrgPeopleBtn = "People + Roles"
  override val importOrgDeptsBtn = "Departments"
  override val importOrgRolesBtn = "Roles Only"
  override val viewSyntaxBtn = "View Import Syntax"
  override val hideSyntaxBtn = "Hide Syntax"
  override val copySampleBtn = "Copy Sample"
  override val sampleCopiedMsg = "Sample CSV/TXT template copied to clipboard"
  override val backupTitle = "Database & Parameters Backup (.zip / .json)"
  override val backupSubtitle = "Offline SQLite Vault + Photos + Settings • Portable archive"
  override val backupZipNote: (Int) -> String = { count -> "$count photo(s) bundled into .zip archive (originals on phone unchanged)" }
  override val backupCompressionTitle = "Backup Image Compression"
  override val backupProfileOriginal = "Original"
  override val backupProfileOriginalHint = "Keeps exact original photo files unchanged (largest ZIP)"
  override val backupProfileBalanced = "Balanced"
  override val backupProfileBalancedHint = "Max 1280 px • Crisp quality & smaller ZIP (recommended)"
  override val backupProfileCompact = "Compact"
  override val backupProfileCompactHint = "Max 1024 px • Smallest ZIP size for fast sharing"
  override val backupProgressLabel: (Int, Int) -> String = { done, total -> "Optimizing backup images ($done/$total)..." }
  override val backupPreparingZipLabel = "Preparing backup archive..."
  override val backupCancelledMsg = "Backup cancelled. Temporary files cleaned up."
  override val backupStatsTitle = "Backup Compression Report"
  override val backupStatsProfileLabel = "Profile"
  override val backupStatsOriginalImages = "Original images"
  override val backupStatsCompressedImages = "Final backup images"
  override val backupStatsZipSize = "Total ZIP backup"
  override val backupStatsSpaceSaved = "Saved"
  override val backupStatsCountsLabel: (Int, Int, Int) -> String = { processed, optimized, unchanged ->
    "$processed processed • $optimized optimized • $unchanged retained unchanged"
  }
  override val backupStatsUnoptimizedLabel: (String) -> String = { names -> "Kept original (unoptimized): $names" }
  override val backupStatsMissingOnDisk: (Int) -> String = { count -> "$count referenced photo(s) missing on device" }
  override val saveBackupBtn = "Save Backup"
  override val shareBackupBtn = "Share Backup"
  override val restoreBackupBtn = "Restore Backup (.zip / .json)"
  override val restoreDialogTitle = "Restore Database & Parameters"
  override val restoreDialogHint = "Review backup contents before restoring. Existing local records are untouched unless you choose Replace All."
  override val restoreMergeExplain = "Merge New: Keeps current phone records and adds only non-duplicate items from backup."
  override val restoreReplaceExplain = "Replace All: Permanently overwrites current local logs, directory, templates, and unreferenced photos."
  override val restoreWarningsTitle = "Validation Notices"
  override val restoreSkippedCountLabel: (Int) -> String = { count -> "$count invalid record(s) skipped during validation:" }
  override val restoreMissingAttachmentsLabel: (Int) -> String = { count -> "$count referenced photo(s) missing from backup" }
  override val replaceAllBtn = "Replace All"
  override val mergeNewBtn = "Merge New"
}

object FrenchStrings : AppStrings {
  override val language = AppLanguage.FRENCH
  override val javaLocale: Locale = Locale.FRENCH
  override val navLog = "Journal"
  override val navDashboard = "Tableau"
  override val navPeople = "Équipe"
  override val navDocs = "OPS"
  override val subtitleOps = "dipcoparts.sa • Opérations IT"
  override val localVaultBadge = "Coffre local"
  override val openSettingsCd = "Ouvrir les paramètres"
  override val settingsTitle = "Paramètres"
  override val settingsLanguageSection = "Langue"
  override val settingsLanguageHint = "Basculer immédiatement l'interface entre le français et l'anglais."
  override val settingsSaveFolderSection = "Dossier de sauvegarde par défaut"
  override val settingsSaveFolderHint = "Choisissez un dossier pour enregistrer directement vos rapports Word, PDF et sauvegardes JSON."
  override val settingsFolderNotSet = "Par défaut : demander l'emplacement à chaque fois"
  override val settingsChooseFolderBtn = "Choisir dossier"
  override val settingsResetFolderBtn = "Effacer"
  override val settingsBackupSection = "Sauvegarde base et paramètres"
  override val settingsBackupHint = "Exportez tout votre coffre SQLite et vos paramètres en JSON ou restaurez-les sur un autre téléphone."
  override val settingsNotificationsSection = "Notifications (Galaxy A06 / One UI 8)"
  override val settingsNotificationsAllowed = "Les notifications sont autorisées sur cet appareil."
  override val settingsNotificationsBlocked = "Les notifications sont bloquées. Autorisez-les dans les paramètres Android pour les rappels."
  override val settingsOpenSystemNotifications = "Paramètres de notification"
  override val settingsStorageSection = "Stockage hors ligne"
  override val settingsStorageSummary = "Tous vos journaux, contacts, départements et rôles sont enregistrés localement. Utilisez OPS ou la sauvegarde ci-dessus pour transférer vos données."
  override val settingsAboutSection = "Infos et À propos"
  override val settingsVersionLabel = "Version"
  override val settingsAuthorEmailLabel = "E-mail"
  override val settingsGithubLabel = "Crédit GitHub"
  override val settingsGithubPlaceholder = "Définir votre nom GitHub"
  override val howImportWorksBtn = "Guide d'import & Index"
  override val close = "Fermer"
  override val cancel = "Annuler"
  override val save = "Enregistrer"
  override val delete = "Supprimer"
  override val fileSavedTitle = "Fichier enregistré"
  override val savedToLabel = "Emplacement"
  override val openWithAppBtn = "Ouvrir avec..."
  override val shareFileBtn = "Partager"
  override val noViewerAppMsg = "Aucune application trouvée pour ouvrir ce fichier"
  override val issueRealEmergency = "Urgence réelle"
  override val issueManufactured = "Fabriquée"
  override val issueRoutine = "Routine"
  override val issueProject = "Projet"
  override val statusDone = "Terminé"
  override val statusInProgress = "En cours"
  override val statusWaiting = "En attente"
  override val filterAll = "Tous"
  override val filterToday = "Aujourd'hui"
  override val filterRealEmergency = "Urgence réelle"
  override val filterManufactured = "Fabriquée"
  override val filterReminders = "Rappels"
  override val filterPending = "En attente"
  override val drillDownClearBtn = "Effacer filtre"
  override val followUpBtn = "Relancer"
  override val templatesBtn = "Modèles"
  override val templatesTitle = "Modèles rapides"
  override val saveAsTemplateBtn = "Enreg. modèle"
  override val templateTitleLabel = "Nom du modèle"
  override val templatePromptLabel = "Texte (@tags & /commandes)"
  override val attachPhotoBtn = "Photo"
  override val takePhotoBtn = "Prendre photo"
  override val choosePhotosBtn = "Choisir photos"
  override val photosLabel = "Photos"
  override val photosImportingLabel: (Int, Int) -> String = { done, total -> "Import $done sur $total..." }
  override val photosAddedSuccess: (Int, Int) -> String = { added, attempted -> "$added sur $attempted photo(s) ajoutée(s)" }
  override val photosFailedAllMsg = "Impossible d'importer les photos sélectionnées."
  override val cameraPhotoAddedMsg = "Photo capturée et jointe."
  override val cameraCancelledMsg = "Prise de photo annulée."
  override val cameraCaptureFailedMsg = "Impossible d'ouvrir la caméra ou d'enregistrer la photo."
  override val maxPhotosReachedMsg: (Int) -> String = { max -> "Maximum $max photos par intervention atteint." }
  override val localReminderBtn = "Alarme"
  override val localReminderTitle = "Planifier une alarme locale"
  override val localReminderClear = "Aucune alarme"
  override val searchPlaceholder = "Rechercher tâche, @département ou personne..."
  override val today = "Aujourd'hui"
  override val yesterday = "Hier"
  override val nowAuto = "Heure : Maint."
  override val effortOptional = "Durée (Opt.)"
  override val effortDialogTitle = "Durée optionnelle"
  override val effortValueLabel = "Durée"
  override val effortClearBtn = "Aucune durée"
  override val selectTimeTitle = "Choisir l'heure"
  override val timeLabel = "Heure (HH:mm)"
  override val composerPlaceholder = "Saisir une tâche... @ pour équipe/dépt/rôle, / pour commandes"
  override val tagPickerHeaderAt = "@ Personnes, Départements & Rôles"
  override val tagPickerHeaderSlash = "/ Commandes"
  override val emptyTitleAny = "Aucune entrée correspondante"
  override val emptyTitleFresh = "Votre journal IT Phifa est prêt"
  override val emptyBodyAny = "Essayez d'effacer le filtre ou la recherche."
  override val emptyBodyFresh = "Écrivez vos interventions ci-dessous. Tapez @ pour vos listes (personnes, départements, rôles) ou / pour date, heure, durée et commandes."
  override val emptySampleBtn = "Essayer : Réquisition 3 batteries UPS"
  override val loggedCount: (Int) -> String = { count -> "$count saisies" }
  override val calendarAdded = "Ajouté à l'agenda"
  override val addToCalendar = "Ajouter à l'agenda"
  override val selectEntryDateTitle = "Choisir la date"
  override val editWorkEntryTitle = "Modifier l'intervention"
  override val detailedSummaryLabel = "Résumé détaillé"
  override val departmentLabel = "Département"
  override val issueClassificationLabel = "Classification de l'incident"
  override val statusLabel = "Statut"
  override val dateLabel = "Date (AAAA-MM-JJ)"
  override val minutesLabel = "Durée"
  override val peopleCommaLabel = "Personnes (séparées par des virgules)"
  override val reminderNoteLabel = "Note de rappel (@SETREMINDER)"
  override val googleCalendarBtn = "Google Agenda"
  override val linkPersonTitle: (String) -> String = { name -> "Associer @$name" }
  override val rolesSelectMultiple = "Rôles (un ou plusieurs)"
  override val customRoleOptional = "Ou ajouter un rôle personnalisé (optionnel)"
  override val saveAndLinkBtn = "Enregistrer et lier"
  override val noCalendarAppMsg = "Aucune application d'agenda trouvée sur l'appareil"
  override val tfWeek = "Cette semaine (Lun–Sam)"
  override val tfMonth = "Ce mois-ci"
  override val tfAll = "Tout l'historique"
  override val kpiTodayWeek = "Auj. / Semaine"
  override val kpiMonSatLogged = "Lun–Sam saisis"
  override val kpiFocusEffort = "Temps investi"
  override val kpiTasksInPeriod: (Int) -> String = { count -> "$count tâches sur la période" }
  override val kpiRealEmergencies = "Urgences réelles"
  override val kpiCriticalLoad: (String) -> String = { dur -> "$dur charge critique" }
  override val kpiManufactured = "Fabriquées"
  override val kpiPctOfEmergencies: (Int) -> String = { pct -> "$pct% des urgences" }
  override val kpiNoNoiseYet = "Aucun bruit signalé"
  override val vsPrevWeek = "vs sem. préc."
  override val vsPrevMonth = "vs mois préc."
  override val tapToDrillHint = "Touchez un élément pour voir ses journaux"
  override val bossCardTitle = "Rapport de synthèse Direction"
  override val bossCardSubtitle = "Montrez à la direction ce que l'IT a résolu, la charge par département et les vraies urgences face aux fausses alertes."
  override val shareReportBtn = "Partager le bilan"
  override val copyBriefBtn = "Copier"
  override val bossCopiedMsg = "Bilan copié dans le presse-papiers"
  override val chartSignalTitle = "Signal vs. Bruit (Classification)"
  override val chartSignalSubtitle = "Distinguez les vraies urgences IT des fausses urgences pour mieux piloter l'activité."
  override val chartDeptTitle = "Effort et demandes par département"
  override val chartDeptSubtitle = "Où votre capacité IT est la plus sollicitée chez Phifa."
  override val chartCadenceTitle = "Rythme hebdomadaire (Lundi–Samedi)"
  override val chartCadenceSubtitle = "Volume quotidien et pics d'urgences sur la semaine active."
  override val chartPeopleTitle = "Principaux demandeurs et rôles"
  override val chartPeopleSubtitle = "Personnes et rôles générant le plus de demandes."
  override val chartPeopleEmpty = "Mentionnez avec @NOM (ex. @BOSS PHARAH) pour suivre la demande par personne."
  override val dashTodayTitle = "Activité du jour — Aperçu"
  override val dashTodayLogsLabel = "Saisies auj."
  override val dashTodayEffortLabel = "Effort saisi"
  override val dashTodayDoneLabel = "Terminées"
  override val dashTodayPendingLabel = "En cours / Attente"
  override val dashTodayEmergencyLabel = "Urgences"
  override val dashTodayRoutineLabel = "Routine"
  override val dashTodayPhotosLabel = "Avec photo"
  override val dashEffortNote = "L'effort saisi correspond aux durées facultatives notées, pas aux heures travaillées."
  override val dashTimelineTitle = "Chronologie des interventions"
  override val dashTimelineSubtitle = "Classé par date et heure enregistrée • Touchez pour ouvrir la fiche"
  override val dashTimelineEmpty = "Aucune intervention sur cette période pour l'instant."
  override val dashTimelineShowMore: (Int) -> String = { total -> "Tout afficher ($total)" }
  override val dashTimelineShowLess = "Réduire"
  override val dashInsightsTitle = "Indicateurs d'activité"
  override val dashInsightsSubtitle = "Calculés uniquement à partir des journaux saisis sur la période."
  override val dashInsightsActiveDays = "Jours actifs"
  override val dashInsightsAvgPerDay = "Moy. / jour actif"
  override val dashInsightsPeakWeekday = "Jour le plus actif"
  override val dashInsightsTopDept = "Dépt le plus appuyé"
  override val dashInsightsTopCategory = "Catégorie principale"
  override val dashInsightsDonePending = "Terminées vs En attente"
  override val dashComparisonTitle = "Comparaison de périodes"
  override val dashComparisonCompletedLabel = "Tâches terminées"
  override val dashComparisonVolumeLabel = "Interventions"
  override val dashComparisonEffortLabel = "Effort saisi"
  override val dashComparisonEmergenciesLabel = "Urgences"
  override val dashComparisonNoBaseline = "0 préc."
  override val dashPulseTitle = "Pouls des opérations IT"
  override val dashPulseSubtitle = "Tendances de charge et demandes de support récurrentes chez Phifa."
  override val dashPulseEmergencyVsRoutine = "Urgences vs Routine/Projet"
  override val dashPulseSupportedDepts = "Départements les plus appuyés"
  override val dashPulseCategories = "Catégories fréquentes"
  override val dashPulseRecurringDepts = "Demandes récurrentes (Dépts)"
  override val dashPulseRecurringPeople = "Demandes de support répétées"
  override val dashPulseNoneRecurring = "Aucun motif récurrent sur cette période pour l'instant."
  override val tabPeople = "Personnes"
  override val tabDepartments = "Départements"
  override val tabRoles = "Rôles"
  override val sortName = "Nom"
  override val sortLogs = "Plus de journaux"
  override val sortAssigned = "Plus d'assignations"
  override val groupNone = "Tous"
  override val groupByDept = "Par Dépt"
  override val groupByRole = "Par Rôle"
  override val peopleIntro = "Personnes liées aux départements et multi-rôles"
  override val importTxtExcelBtn = "Importer TXT/Excel"
  override val importDeptsBtn = "Importer Dépt"
  override val detectedMentionsTitle = "Mentions @ détectées à lier"
  override val linkDeptRolesBtn = "Lier Dépt & Rôles"
  override val noPeopleTitle = "Aucune personne enregistrée"
  override val noPeopleSubtitle = "Appuyez sur + pour ajouter des personnes avec un département et des rôles, ou importez un fichier TXT/CSV/Excel."
  override val deptsIntro = "Créez, importez et gérez vos départements pour les mentionner avec @."
  override val noDeptsTitle = "Aucun département personnalisé"
  override val noDeptsSubtitle = "Appuyez sur + pour ajouter DIRECTION GENERALE, FINANCE, SHOWROOM ou IT, ou importez un fichier."
  override val rolesIntro = "Gérez les rôles indépendamment. Une personne peut cumuler plusieurs rôles."
  override val importRolesTxtBtn = "Importer Rôles"
  override val noRolesTitle = "Aucun rôle personnalisé"
  override val noRolesSubtitle = "Appuyez sur + pour ajouter des rôles ou importez-les depuis un fichier .txt/.xlsx."
  override val addPersonTitle = "Ajouter et lier une personne"
  override val editPersonTitle = "Modifier les liens"
  override val addDeptTitle = "Ajouter un département"
  override val editDeptTitle = "Modifier le département"
  override val addRoleTitle = "Ajouter un rôle"
  override val editRoleTitle = "Modifier le rôle"
  override val removePersonBtn = "Supprimer la personne"
  override val importAllBtn = "Tout importer"
  override val exportReportsTitle = "Exporter rapports Word, PDF et Excel"
  override val exportReportsSubtitle = "Rapports hebdomadaires (Lun–Sam) ou mensuels paginés"
  override val periodWeek = "Semaine (Lun–Sam)"
  override val periodMonth = "Mois complet"
  override val scopeFilterAll = "Tout"
  override val scopeDeptLabel = "Dépt"
  override val scopePersonLabel = "Pers."
  override val scopeTypeLabel = "Type"
  override val previousBtn = "Précédent"
  override val nextBtn = "Suivant"
  override val entriesReady: (Int) -> String = { count -> "$count entrées prêtes" }
  override val saveDocxBtn = "Enreg. .docx"
  override val shareWordBtn = "Partager Word"
  override val savePdfBtn = "Enreg. .pdf"
  override val sharePdfBtn = "Partager PDF"
  override val saveXlsxBtn = "Enreg. .xlsx"
  override val shareXlsxBtn = "Partager Excel"
  override val importLogsTitle = "Importer d'anciens journaux"
  override val importLogsSubtitle = "Word (.docx), Excel (.xlsx) ou texte (.txt)"
  override val importLogsExplain = "Importe vos anciennes interventions depuis des rapports Word, tableaux Excel ou fichiers texte avec un aperçu avant validation."
  override val importLogsBtn = "Importer journaux .docx / .xlsx / .txt"
  override val processingBtn = "Traitement..."
  override val importOrgTitle = "Importer personnes, départements et rôles"
  override val importOrgSubtitle = "Import depuis .txt / .csv ou Excel (.xlsx). Séparez plusieurs rôles par | ou ;"
  override val importOrgPeopleBtn = "Équipe + Rôles"
  override val importOrgDeptsBtn = "Départements"
  override val importOrgRolesBtn = "Rôles seuls"
  override val viewSyntaxBtn = "Voir la syntaxe"
  override val hideSyntaxBtn = "Masquer la syntaxe"
  override val copySampleBtn = "Copier l'exemple"
  override val sampleCopiedMsg = "Modèle CSV/TXT copié dans le presse-papiers"
  override val backupTitle = "Sauvegarde base et paramètres (.zip / .json)"
  override val backupSubtitle = "Coffre SQLite + Photos + Réglages • Archive portable"
  override val backupZipNote: (Int) -> String = { count -> "$count photo(s) incluse(s) dans l'archive .zip (originaux inchangés)" }
  override val backupCompressionTitle = "Compression des images (sauvegarde)"
  override val backupProfileOriginal = "Original"
  override val backupProfileOriginalHint = "Conserve les fichiers photo d'origine exacts (archive plus grande)"
  override val backupProfileBalanced = "Équilibré"
  override val backupProfileBalancedHint = "Max 1280 px • Haute netteté et archive réduite (recommandé)"
  override val backupProfileCompact = "Compact"
  override val backupProfileCompactHint = "Max 1024 px • Archive la plus légère pour le partage"
  override val backupProgressLabel: (Int, Int) -> String = { done, total -> "Optimisation des images ($done/$total)..." }
  override val backupPreparingZipLabel = "Préparation de l'archive de sauvegarde..."
  override val backupCancelledMsg = "Sauvegarde annulée. Fichiers temporaires supprimés."
  override val backupStatsTitle = "Rapport de compression"
  override val backupStatsProfileLabel = "Profil"
  override val backupStatsOriginalImages = "Images d'origine"
  override val backupStatsCompressedImages = "Images finales"
  override val backupStatsZipSize = "Taille totale .zip"
  override val backupStatsSpaceSaved = "Gain"
  override val backupStatsCountsLabel: (Int, Int, Int) -> String = { processed, optimized, unchanged ->
    "$processed traitées • $optimized optimisées • $unchanged conservées telles quelles"
  }
  override val backupStatsUnoptimizedLabel: (String) -> String = { names -> "Conservées d'origine (non optimisées) : $names" }
  override val backupStatsMissingOnDisk: (Int) -> String = { count -> "$count photo(s) référencée(s) introuvable(s) sur l'appareil" }
  override val saveBackupBtn = "Enregistrer"
  override val shareBackupBtn = "Partager"
  override val restoreBackupBtn = "Restaurer une sauvegarde (.zip / .json)"
  override val restoreDialogTitle = "Restaurer la base et les paramètres"
  override val restoreDialogHint = "Vérifiez le contenu avant de restaurer. Vos données locales restent intactes sauf si vous choisissez Tout remplacer."
  override val restoreMergeExplain = "Fusionner : Conserve vos données actuelles et ajoute uniquement les nouveaux éléments."
  override val restoreReplaceExplain = "Tout remplacer : Écrase la base locale actuelle, l'équipe, les modèles et les photos obsolètes."
  override val restoreWarningsTitle = "Avertissements de validation"
  override val restoreSkippedCountLabel: (Int) -> String = { count -> "$count enregistrement(s) invalide(s) ignoré(s) :" }
  override val restoreMissingAttachmentsLabel: (Int) -> String = { count -> "$count photo(s) référencée(s) manquante(s)" }
  override val replaceAllBtn = "Tout remplacer"
  override val mergeNewBtn = "Fusionner"
}

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
  AppLanguage.ENGLISH -> EnglishStrings
  AppLanguage.FRENCH -> FrenchStrings
}

val LocalAppStrings = compositionLocalOf<AppStrings> { EnglishStrings }
val LocalAppLanguage = compositionLocalOf { AppLanguage.ENGLISH }
