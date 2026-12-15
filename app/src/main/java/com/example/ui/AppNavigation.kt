package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.WorkLogRepository
import com.example.data.local.AppPreferences
import com.example.data.local.UserSettings
import com.example.domain.CalendarHelper
import com.example.domain.ReminderNotifier
import com.example.domain.SaveLocationHelper
import com.example.model.UiState
import com.example.ui.components.EditWorkLogDialog
import com.example.ui.components.ImportGuideDialog
import com.example.ui.components.PhotoPreviewDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.BackupCompressionReportBlock
import com.example.ui.screens.BackupRestoreReviewDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DocsSyncScreen
import com.example.ui.screens.LogScreen
import com.example.ui.screens.PeopleScreen
import com.example.ui.theme.EmeraldSuccess
import kotlinx.coroutines.launch

const val ROUTE_LOG = "log"
const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_PEOPLE = "people"
const val ROUTE_DOCS = "docs"

private data class NavDestinationItem(
  val route: String,
  val labelOf: (AppStrings) -> String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

private val NAV_ITEMS = listOf(
  NavDestinationItem(ROUTE_LOG, { it.navLog }, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
  NavDestinationItem(ROUTE_DASHBOARD, { it.navDashboard }, Icons.Filled.Analytics, Icons.Outlined.Analytics),
  NavDestinationItem(ROUTE_PEOPLE, { it.navPeople }, Icons.Filled.Badge, Icons.Outlined.Badge),
  NavDestinationItem(ROUTE_DOCS, { it.navDocs }, Icons.Filled.Description, Icons.Outlined.Description),
)

@Composable
fun AppNavigation(
  startQuickLog: Boolean = false,
  onConsumeQuickLog: () -> Unit = {},
) {
  val context = LocalContext.current
  val appPrefs = remember(context) { AppPreferences(context.applicationContext) }
  val userSettings by appPrefs.settingsFlow.collectAsStateWithLifecycle(initialValue = UserSettings())
  val strings = remember(userSettings.language) { stringsFor(userSettings.language) }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { _ ->
    ReminderNotifier.ensureChannel(context)
  }

  val requestNotificationsIfNeeded: () -> Unit = remember(context, notificationPermissionLauncher) {
    {
      ReminderNotifier.ensureChannel(context)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
      ) {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  LaunchedEffect(Unit) {
    ReminderNotifier.ensureChannel(context)
  }

  CompositionLocalProvider(
    LocalAppLanguage provides userSettings.language,
    LocalAppStrings provides strings,
  ) {
    MainAppShell(
      appPrefs = appPrefs,
      userSettings = userSettings,
      startQuickLog = startQuickLog,
      onConsumeQuickLog = onConsumeQuickLog,
      onEnsureNotificationPermission = requestNotificationsIfNeeded,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppShell(
  appPrefs: AppPreferences,
  userSettings: UserSettings,
  startQuickLog: Boolean,
  onConsumeQuickLog: () -> Unit,
  onEnsureNotificationPermission: () -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var showImportGuideFromSettings by remember { mutableStateOf(false) }
  var savedDocumentEvent by remember { mutableStateOf<UiEvent.DocumentSaved?>(null) }
  var focusLogComposer by remember { mutableStateOf(false) }
  var dashboardInspectLogId by remember { mutableStateOf<String?>(null) }
  var dashboardPreviewPhoto by remember { mutableStateOf<String?>(null) }

  val viewModel: MainViewModel = viewModel(
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        MainViewModel(
          appContext = app.applicationContext,
          repository = WorkLogRepository(app),
        )
      }
    },
  )

  val logsState by viewModel.workLogsState.collectAsStateWithLifecycle()
  val colleaguesState by viewModel.colleaguesState.collectAsStateWithLifecycle()
  val departmentsState by viewModel.departmentsState.collectAsStateWithLifecycle()
  val rolesState by viewModel.rolesState.collectAsStateWithLifecycle()
  val templatesState by viewModel.templatesState.collectAsStateWithLifecycle()
  val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
  val timeframe by viewModel.timeframe.collectAsStateWithLifecycle()
  val drillFilter by viewModel.drillFilter.collectAsStateWithLifecycle()
  val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
  val orgImportPreview by viewModel.orgImportPreview.collectAsStateWithLifecycle()
  val backupPreview by viewModel.backupPreview.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
  val photoImportProgress by viewModel.photoImportProgress.collectAsStateWithLifecycle()
  val backupProgress by viewModel.backupProgress.collectAsStateWithLifecycle()
  val lastBackupReport by viewModel.lastBackupReport.collectAsStateWithLifecycle()

  val allLogs = (logsState as? UiState.Success)?.data ?: emptyList()
  val attachmentPhotoCount = remember(allLogs) { allLogs.sumOf { it.attachmentPaths.size } }
  val colleaguesList = (colleaguesState as? UiState.Success)?.data ?: emptyList()
  val departmentsList = (departmentsState as? UiState.Success)?.data ?: emptyList()
  val peopleCount = colleaguesList.size
  val departmentsCount = departmentsList.size
  val rolesCount = (rolesState as? UiState.Success)?.data?.size ?: 0

  val createZipBackupFromSettingsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/zip")
  ) { uri ->
    if (uri != null) {
      viewModel.exportBackupToUri(context, uri, userSettings)
    }
  }

  val createJsonBackupFromSettingsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    if (uri != null) {
      viewModel.exportBackupToUri(context, uri, userSettings)
    }
  }

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination

  LaunchedEffect(startQuickLog) {
    if (startQuickLog) {
      navController.navigate(ROUTE_LOG) {
        popUpTo(navController.graph.findStartDestination().id) {
          saveState = true
        }
        launchSingleTop = true
        restoreState = true
      }
      focusLogComposer = true
      onConsumeQuickLog()
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is UiEvent.ShowMessage -> {
          snackbarHostState.showSnackbar(event.message)
        }
        is UiEvent.LaunchCalendarReminder -> {
          ReminderNotifier.showReminderNotification(
            context = context,
            title = "Reminder: ${event.log.department}",
            body = event.log.reminderText ?: event.log.summary,
          )
          val launched = CalendarHelper.launchGoogleCalendarReminder(context, event.log)
          if (launched) {
            viewModel.markCalendarReminderLaunched(event.log)
          } else {
            snackbarHostState.showSnackbar(s.noCalendarAppMsg)
          }
        }
        is UiEvent.ShareDocumentFile -> {
          runCatching {
            val uri = FileProvider.getUriForFile(
              context,
              "${context.packageName}.fileprovider",
              event.file,
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
              type = event.mimeType
              putExtra(Intent.EXTRA_STREAM, uri)
              putExtra(Intent.EXTRA_SUBJECT, event.fileName)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "${s.shareFileBtn} ${event.fileName}"))
          }.onFailure {
            snackbarHostState.showSnackbar("Unable to share file on this device")
          }
        }
        is UiEvent.DocumentSaved -> {
          savedDocumentEvent = event
        }
      }
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 680.dp

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text(
                text = "Phifa Log",
                style = MaterialTheme.typography.titleLarge,
              )
              Text(
                text = s.subtitleOps,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          },
          actions = {
            Surface(
              color = EmeraldSuccess.copy(alpha = 0.14f),
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier.padding(end = 4.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Storage,
                  contentDescription = s.localVaultBadge,
                  tint = EmeraldSuccess,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = s.localVaultBadge,
                  style = MaterialTheme.typography.labelSmall,
                  color = EmeraldSuccess,
                )
              }
            }
            IconButton(
              onClick = { showSettingsDialog = true },
              modifier = Modifier.testTag("settings_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = s.openSettingsCd,
              )
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
          ),
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            windowInsets = WindowInsets.navigationBars,
          ) {
            NAV_ITEMS.forEach { item ->
              val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
              val label = item.labelOf(s)
              NavigationBarItem(
                selected = selected,
                onClick = {
                  navController.navigate(item.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                      saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("nav_${item.route}"),
              )
            }
          }
        }
      },
      snackbarHost = { SnackbarHost(snackbarHostState) },
      contentWindowInsets = WindowInsets.statusBars,
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail(
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
          ) {
            NAV_ITEMS.forEach { item ->
              val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
              val label = item.labelOf(s)
              NavigationRailItem(
                selected = selected,
                onClick = {
                  navController.navigate(item.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                      saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("rail_${item.route}"),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = ROUTE_LOG,
          modifier = Modifier.weight(1f),
        ) {
          composable(ROUTE_LOG) {
            LogScreen(
              logsState = logsState,
              colleaguesState = colleaguesState,
              departmentsState = departmentsState,
              rolesState = rolesState,
              templatesState = templatesState,
              drillFilter = drillFilter,
              onClearDrillFilter = { viewModel.clearDrillFilter() },
              focusComposer = focusLogComposer,
              onConsumeFocusComposer = { focusLogComposer = false },
              onSubmitChat = { text, date, time, effortSec, alarmMs, attachments ->
                viewModel.submitChatEntry(
                  rawInput = text,
                  targetDate = date,
                  targetTime = time,
                  overrideEffortSeconds = effortSec,
                  reminderTriggerAtEpochMs = alarmMs,
                  attachmentPaths = attachments,
                )
              },
              onToggleStatus = { viewModel.toggleWorkLogStatus(it) },
              onUpdateLog = { logId, raw, summary, dateKey, dept, issue, people, custom, status, effortSec, remReq, remText, remCal, triggerMs, attachments, createdAt ->
                viewModel.updateWorkLog(
                  logId = logId,
                  rawText = raw,
                  summary = summary,
                  dateKey = dateKey,
                  department = dept,
                  issueType = issue,
                  peopleTags = people,
                  customTags = custom,
                  status = status,
                  effortSeconds = effortSec,
                  reminderRequested = remReq,
                  reminderText = remText,
                  reminderAddedToCalendar = remCal,
                  reminderTriggerAtEpochMs = triggerMs,
                  attachmentPaths = attachments,
                  createdAtEpochMs = createdAt,
                )
              },
              onDeleteLog = { viewModel.deleteWorkLog(it) },
              onLaunchReminder = { log ->
                val launched = CalendarHelper.launchGoogleCalendarReminder(context, log)
                if (launched) {
                  viewModel.markCalendarReminderLaunched(log)
                } else {
                  scope.launch {
                    snackbarHostState.showSnackbar(s.noCalendarAppMsg)
                  }
                }
              },
              onQuickSaveColleague = { name, roles, dept ->
                viewModel.saveColleague(null, name, roles, dept, null)
              },
              onSaveTemplate = { title, prompt, effortSec ->
                viewModel.saveQuickTemplate(title, prompt, effortSec)
              },
              onDeleteTemplate = { tplId ->
                viewModel.deleteQuickTemplate(tplId)
              },
              onAttachPhotoUri = { uri ->
                viewModel.attachPhotoFromUri(uri)
              },
              onAttachPhotosUris = { uris, remaining ->
                viewModel.attachPhotosFromUris(uris, remaining)
              },
              onAttachCameraTempFile = { tempFile, remaining ->
                viewModel.attachCameraPhotoFromFile(tempFile, remaining)
              },
              photoImportProgress = photoImportProgress,
              onShowMessage = { msg ->
                viewModel.showToastMessage(msg)
              },
              onDeleteAttachmentFile = { fileName ->
                viewModel.deleteAttachmentFile(fileName)
              },
              onEnsureNotificationPermission = onEnsureNotificationPermission,
            )
          }

          composable(ROUTE_DASHBOARD) {
            DashboardScreen(
              metrics = metrics,
              timeframe = timeframe,
              onSelectTimeframe = { viewModel.setTimeframe(it) },
              onDrillDown = { filter ->
                viewModel.setDrillFilter(filter.takeIf { it.isActive })
                navController.navigate(ROUTE_LOG) {
                  popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                  }
                  launchSingleTop = true
                  restoreState = true
                }
              },
              onOpenLogDetail = { logId ->
                dashboardInspectLogId = logId
              },
              onShowMessage = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
              },
            )
          }

          composable(ROUTE_PEOPLE) {
            PeopleScreen(
              colleaguesState = colleaguesState,
              departmentsState = departmentsState,
              rolesState = rolesState,
              logsState = logsState,
              orgImportPreview = orgImportPreview,
              onSaveColleague = { id, name, roles, dept, notes ->
                viewModel.saveColleague(id, name, roles, dept, notes)
              },
              onDeleteColleague = { viewModel.deleteColleague(it) },
              onSaveDepartment = { id, name, desc ->
                viewModel.saveDepartment(id, name, desc)
              },
              onDeleteDepartment = { viewModel.deleteDepartment(it) },
              onSaveRole = { id, name, desc ->
                viewModel.saveRole(id, name, desc)
              },
              onDeleteRole = { viewModel.deleteRole(it) },
              onParseOrgImportUri = { uri, mode ->
                viewModel.parseOrgImportFile(context, uri, mode)
              },
              onConfirmOrgImport = { viewModel.confirmOrgImport() },
              onDismissOrgImport = { viewModel.dismissOrgImportPreview() },
            )
          }

          composable(ROUTE_DOCS) {
            DocsSyncScreen(
              logsState = logsState,
              userSettings = userSettings,
              peopleCount = peopleCount,
              departmentsCount = departmentsCount,
              rolesCount = rolesCount,
              importPreview = importPreview,
              orgImportPreview = orgImportPreview,
              isBusy = isBusy,
              backupProgress = backupProgress,
              lastBackupReport = lastBackupReport,
              onSelectCompressionProfile = { profile ->
                scope.launch { appPrefs.setBackupCompressionProfile(profile) }
              },
              onCancelBackup = {
                viewModel.cancelActiveBackup(s.backupCancelledMsg)
              },
              onDismissBackupReport = {
                viewModel.clearLastBackupReport()
              },
              onParseImportUri = { uri -> viewModel.parseImportFile(context, uri) },
              onToggleImportSelection = { id -> viewModel.toggleImportItemSelection(id) },
              onConfirmImport = { viewModel.confirmImportSelected() },
              onDismissImport = { viewModel.dismissImportPreview() },
              onParseOrgImportUri = { uri, mode ->
                viewModel.parseOrgImportFile(context, uri, mode)
              },
              onConfirmOrgImport = { viewModel.confirmOrgImport() },
              onDismissOrgImport = { viewModel.dismissOrgImportPreview() },
              onExportDocxToUri = { uri, anchor, period, exportScope ->
                viewModel.exportDocxToUri(context, uri, anchor, period, exportScope)
              },
              onSaveDocxToFolder = { anchor, period, exportScope, onFallbackPicker ->
                val folderUri = userSettings.savedFolderUri
                if (!folderUri.isNullOrBlank()) {
                  viewModel.exportDocxToSavedFolder(
                    context = context,
                    folderUri = folderUri,
                    folderLabel = userSettings.savedFolderLabel,
                    anchorDate = anchor,
                    period = period,
                    scope = exportScope,
                    onFallbackNeedPicker = onFallbackPicker,
                  )
                }
              },
              onExportAndShareDocx = { anchor, period, exportScope ->
                viewModel.exportAndShareDocx(context, anchor, period, exportScope)
              },
              onExportPdfToUri = { uri, anchor, period, exportScope ->
                viewModel.exportPdfToUri(context, uri, anchor, period, exportScope)
              },
              onSavePdfToFolder = { anchor, period, exportScope, onFallbackPicker ->
                val folderUri = userSettings.savedFolderUri
                if (!folderUri.isNullOrBlank()) {
                  viewModel.exportPdfToSavedFolder(
                    context = context,
                    folderUri = folderUri,
                    folderLabel = userSettings.savedFolderLabel,
                    anchorDate = anchor,
                    period = period,
                    scope = exportScope,
                    onFallbackNeedPicker = onFallbackPicker,
                  )
                }
              },
              onExportAndSharePdf = { anchor, period, exportScope ->
                viewModel.exportAndSharePdf(context, anchor, period, exportScope)
              },
              onExportXlsxToUri = { uri, anchor, period, exportScope ->
                viewModel.exportXlsxToUri(context, uri, anchor, period, exportScope)
              },
              onSaveXlsxToFolder = { anchor, period, exportScope, onFallbackPicker ->
                val folderUri = userSettings.savedFolderUri
                if (!folderUri.isNullOrBlank()) {
                  viewModel.exportXlsxToSavedFolder(
                    context = context,
                    folderUri = folderUri,
                    folderLabel = userSettings.savedFolderLabel,
                    anchorDate = anchor,
                    period = period,
                    scope = exportScope,
                    onFallbackNeedPicker = onFallbackPicker,
                  )
                }
              },
              onExportAndShareXlsx = { anchor, period, exportScope ->
                viewModel.exportAndShareXlsx(context, anchor, period, exportScope)
              },
              onExportBackupToUri = { uri ->
                viewModel.exportBackupToUri(
                  context = context,
                  uri = uri,
                  userSettings = userSettings,
                  cancelledMessage = s.backupCancelledMsg,
                )
              },
              onSaveBackupToFolder = { onFallbackPicker ->
                viewModel.exportBackupToSavedFolder(context, userSettings, onFallbackPicker)
              },
              onExportAndShareBackup = {
                viewModel.exportAndShareBackup(
                  context = context,
                  userSettings = userSettings,
                  cancelledMessage = s.backupCancelledMsg,
                )
              },
              onParseBackupUri = { uri ->
                viewModel.parseBackupFile(context, uri)
              },
              onShowMessage = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
              },
            )
          }
        }
      }
    }
  }

  if (showSettingsDialog) {
    SettingsDialog(
      userSettings = userSettings,
      attachmentPhotoCount = attachmentPhotoCount,
      isBusy = isBusy,
      onSelectLanguage = { lang ->
        scope.launch { appPrefs.setLanguage(lang) }
      },
      onSelectCompressionProfile = { profile ->
        scope.launch { appPrefs.setBackupCompressionProfile(profile) }
      },
      onFolderSelected = { uri ->
        val label = SaveLocationHelper.takeFolderPermissionAndLabel(context, uri)
        scope.launch {
          appPrefs.setSavedFolder(uri.toString(), label)
          snackbarHostState.showSnackbar("${s.savedToLabel}: $label")
        }
      },
      onClearFolder = {
        scope.launch { appPrefs.setSavedFolder(null, null) }
      },
      onExportBackup = {
        viewModel.exportBackupToSavedFolder(context, userSettings) { fallbackName, isZip ->
          if (isZip) createZipBackupFromSettingsLauncher.launch(fallbackName)
          else createJsonBackupFromSettingsLauncher.launch(fallbackName)
        }
      },
      onRestoreBackupUri = { uri ->
        viewModel.parseBackupFile(context, uri)
      },
      onUpdateGithubUsername = { handle ->
        scope.launch { appPrefs.setGithubUsername(handle) }
      },
      onOpenImportGuide = {
        showSettingsDialog = false
        showImportGuideFromSettings = true
      },
      onDismiss = { showSettingsDialog = false },
    )
  }

  if (showImportGuideFromSettings) {
    ImportGuideDialog(
      initialSection = 0,
      onDismiss = { showImportGuideFromSettings = false },
    )
  }

  val activeBackupPreview = backupPreview
  if (activeBackupPreview != null) {
    BackupRestoreReviewDialog(
      preview = activeBackupPreview,
      isBusy = isBusy,
      onMerge = {
        viewModel.confirmBackupRestore(replaceExisting = false) { restoredSettings ->
          appPrefs.applyRestoredParameters(
            languageCode = restoredSettings.languageCode,
            savedFolderUri = restoredSettings.savedFolderUri,
            savedFolderLabel = restoredSettings.savedFolderLabel,
            githubUsername = restoredSettings.githubUsername,
            backupCompressionProfile = restoredSettings.backupCompressionProfile,
          )
        }
      },
      onReplace = {
        viewModel.confirmBackupRestore(replaceExisting = true) { restoredSettings ->
          appPrefs.applyRestoredParameters(
            languageCode = restoredSettings.languageCode,
            savedFolderUri = restoredSettings.savedFolderUri,
            savedFolderLabel = restoredSettings.savedFolderLabel,
            githubUsername = restoredSettings.githubUsername,
            backupCompressionProfile = restoredSettings.backupCompressionProfile,
          )
        }
      },
      onDismiss = { viewModel.dismissBackupPreview() },
    )
  }

  val inspectedDashboardLog = dashboardInspectLogId?.let { id -> allLogs.firstOrNull { it.id == id } }
  if (inspectedDashboardLog != null) {
    EditWorkLogDialog(
      log = inspectedDashboardLog,
      colleagues = colleaguesList,
      customDepartments = departmentsList,
      photoImportProgress = photoImportProgress,
      onAttachPhotoUri = { uri -> viewModel.attachPhotoFromUri(uri) },
      onAttachPhotosUris = { uris, remaining -> viewModel.attachPhotosFromUris(uris, remaining) },
      onAttachCameraTempFile = { tempFile, remaining -> viewModel.attachCameraPhotoFromFile(tempFile, remaining) },
      onDeleteAttachmentFile = { fileName -> viewModel.deleteAttachmentFile(fileName) },
      onPreviewPhoto = { fileName -> dashboardPreviewPhoto = fileName },
      onShowMessage = { msg -> viewModel.showToastMessage(msg) },
      onDismiss = { dashboardInspectLogId = null },
      onSave = { raw, summary, dateKey, dept, issue, people, custom, status, effortSec, remReq, remText, remCal, triggerMs, attachments, createdAt ->
        viewModel.updateWorkLog(
          logId = inspectedDashboardLog.id,
          rawText = raw,
          summary = summary,
          dateKey = dateKey,
          department = dept,
          issueType = issue,
          peopleTags = people,
          customTags = custom,
          status = status,
          effortSeconds = effortSec,
          reminderRequested = remReq,
          reminderText = remText,
          reminderAddedToCalendar = remCal,
          reminderTriggerAtEpochMs = triggerMs,
          attachmentPaths = attachments,
          createdAtEpochMs = createdAt,
        )
        dashboardInspectLogId = null
      },
      onDelete = {
        viewModel.deleteWorkLog(inspectedDashboardLog.id)
        dashboardInspectLogId = null
      },
      onLaunchCalendar = {
        val launched = CalendarHelper.launchGoogleCalendarReminder(context, inspectedDashboardLog)
        if (launched) {
          viewModel.markCalendarReminderLaunched(inspectedDashboardLog)
        } else {
          scope.launch { snackbarHostState.showSnackbar(s.noCalendarAppMsg) }
        }
      },
    )
  }

  dashboardPreviewPhoto?.let { fileName ->
    PhotoPreviewDialog(
      fileName = fileName,
      onDismiss = { dashboardPreviewPhoto = null },
    )
  }

  val docSaved = savedDocumentEvent
  if (docSaved != null) {
    FileSavedDialog(
      event = docSaved,
      onOpenWith = {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(docSaved.uri, docSaved.mimeType)
          clipData = ClipData.newRawUri(docSaved.fileName, docSaved.uri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val launched = runCatching {
          context.startActivity(Intent.createChooser(viewIntent, s.openWithAppBtn))
          true
        }.getOrElse {
          runCatching {
            val exportDir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
            val tempCopy = java.io.File(exportDir, docSaved.fileName)
            context.contentResolver.openInputStream(docSaved.uri)?.use { input ->
              java.io.FileOutputStream(tempCopy).use { out -> input.copyTo(out) }
            }
            val fpUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempCopy)
            val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
              setDataAndType(fpUri, docSaved.mimeType)
              clipData = ClipData.newRawUri(docSaved.fileName, fpUri)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(fallbackIntent, s.openWithAppBtn))
            true
          }.getOrDefault(false)
        }
        if (!launched) {
          scope.launch { snackbarHostState.showSnackbar(s.noViewerAppMsg) }
        }
        savedDocumentEvent = null
      },
      onShare = {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
          type = docSaved.mimeType
          putExtra(Intent.EXTRA_STREAM, docSaved.uri)
          putExtra(Intent.EXTRA_SUBJECT, docSaved.fileName)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
          context.startActivity(Intent.createChooser(shareIntent, "${s.shareFileBtn} ${docSaved.fileName}"))
        }.onFailure {
          scope.launch { snackbarHostState.showSnackbar("Unable to share file on this device") }
        }
        savedDocumentEvent = null
      },
      onDismiss = { savedDocumentEvent = null },
    )
  }
}

@Composable
private fun FileSavedDialog(
  event: UiEvent.DocumentSaved,
  onOpenWith: () -> Unit,
  onShare: () -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalAppStrings.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = null,
          tint = EmeraldSuccess,
        )
        Text(s.fileSavedTitle)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
              text = event.fileName,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "${s.savedToLabel}: ${event.locationLabel}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = s.entriesReady(event.entryCount),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
        if (event.compressionReport != null && event.compressionReport.processedCount > 0) {
          BackupCompressionReportBlock(report = event.compressionReport)
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onOpenWith,
            modifier = Modifier
              .weight(1f)
              .testTag("open_saved_file_button"),
          ) {
            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.openWithAppBtn)
          }
          OutlinedButton(
            onClick = onShare,
            modifier = Modifier
              .weight(1f)
              .testTag("share_saved_file_button"),
          ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.shareFileBtn)
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("close_file_saved_button"),
      ) {
        Text(s.close)
      }
    },
  )
}
