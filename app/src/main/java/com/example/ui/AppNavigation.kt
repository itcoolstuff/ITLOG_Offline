package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.local.AppLanguage
import com.example.data.local.AppPreferences
import com.example.domain.CalendarHelper
import com.example.domain.ReminderNotifier
import com.example.model.UiState
import com.example.ui.components.SettingsDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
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
fun AppNavigation() {
  val context = LocalContext.current
  val appPrefs = remember(context) { AppPreferences(context.applicationContext) }
  val currentLanguage by appPrefs.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.ENGLISH)
  val strings = remember(currentLanguage) { stringsFor(currentLanguage) }
  val scope = rememberCoroutineScope()

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { _ ->
    ReminderNotifier.ensureChannel(context)
  }

  LaunchedEffect(Unit) {
    ReminderNotifier.ensureChannel(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  CompositionLocalProvider(
    LocalAppLanguage provides currentLanguage,
    LocalAppStrings provides strings,
  ) {
    MainAppShell(
      currentLanguage = currentLanguage,
      onSelectLanguage = { lang ->
        scope.launch { appPrefs.setLanguage(lang) }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppShell(
  currentLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var showSettingsDialog by remember { mutableStateOf(false) }

  val viewModel: MainViewModel = viewModel(
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        MainViewModel(repository = WorkLogRepository(app))
      }
    },
  )

  val logsState by viewModel.workLogsState.collectAsStateWithLifecycle()
  val colleaguesState by viewModel.colleaguesState.collectAsStateWithLifecycle()
  val departmentsState by viewModel.departmentsState.collectAsStateWithLifecycle()
  val rolesState by viewModel.rolesState.collectAsStateWithLifecycle()
  val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
  val timeframe by viewModel.timeframe.collectAsStateWithLifecycle()
  val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
  val orgImportPreview by viewModel.orgImportPreview.collectAsStateWithLifecycle()
  val backupPreview by viewModel.backupPreview.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

  val peopleCount = (colleaguesState as? UiState.Success)?.data?.size ?: 0
  val departmentsCount = (departmentsState as? UiState.Success)?.data?.size ?: 0
  val rolesCount = (rolesState as? UiState.Success)?.data?.size ?: 0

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
            snackbarHostState.showSnackbar("No calendar app available on device")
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
            context.startActivity(Intent.createChooser(shareIntent, "Share ${event.fileName}"))
          }.onFailure {
            snackbarHostState.showSnackbar("Unable to share file on this device")
          }
        }
      }
    }
  }

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination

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
              onSubmitChat = { text, date, effort ->
                viewModel.submitChatEntry(text, date, effort)
              },
              onToggleStatus = { viewModel.toggleWorkLogStatus(it) },
              onUpdateLog = { logId, raw, summary, dateKey, dept, issue, people, custom, status, effort, remReq, remText, remCal ->
                viewModel.updateWorkLog(
                  logId, raw, summary, dateKey, dept, issue, people, custom, status, effort, remReq, remText, remCal
                )
              },
              onDeleteLog = { viewModel.deleteWorkLog(it) },
              onLaunchReminder = { log ->
                val launched = CalendarHelper.launchGoogleCalendarReminder(context, log)
                if (launched) {
                  viewModel.markCalendarReminderLaunched(log)
                } else {
                  scope.launch {
                    snackbarHostState.showSnackbar("No calendar app available on device")
                  }
                }
              },
              onQuickSaveColleague = { name, roles, dept ->
                viewModel.saveColleague(null, name, roles, dept, null)
              },
            )
          }

          composable(ROUTE_DASHBOARD) {
            DashboardScreen(
              metrics = metrics,
              timeframe = timeframe,
              onSelectTimeframe = { viewModel.setTimeframe(it) },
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
              onParseOrgImportUri = { uri, rolesOnly ->
                viewModel.parseOrgImportFile(context, uri, rolesOnly)
              },
              onConfirmOrgImport = { viewModel.confirmOrgImport() },
              onDismissOrgImport = { viewModel.dismissOrgImportPreview() },
            )
          }

          composable(ROUTE_DOCS) {
            DocsSyncScreen(
              logsState = logsState,
              peopleCount = peopleCount,
              departmentsCount = departmentsCount,
              rolesCount = rolesCount,
              importPreview = importPreview,
              orgImportPreview = orgImportPreview,
              backupPreview = backupPreview,
              isBusy = isBusy,
              onParseImportUri = { uri -> viewModel.parseImportFile(context, uri) },
              onToggleImportSelection = { id -> viewModel.toggleImportItemSelection(id) },
              onConfirmImport = { viewModel.confirmImportSelected() },
              onDismissImport = { viewModel.dismissImportPreview() },
              onParseOrgImportUri = { uri, rolesOnly ->
                viewModel.parseOrgImportFile(context, uri, rolesOnly)
              },
              onConfirmOrgImport = { viewModel.confirmOrgImport() },
              onDismissOrgImport = { viewModel.dismissOrgImportPreview() },
              onExportDocxToUri = { uri, anchor, period ->
                viewModel.exportDocxToUri(context, uri, anchor, period, null)
              },
              onExportAndShareDocx = { anchor, period ->
                viewModel.exportAndShareDocx(context, anchor, period, null)
              },
              onExportPdfToUri = { uri, anchor, period ->
                viewModel.exportPdfToUri(context, uri, anchor, period, null)
              },
              onExportAndSharePdf = { anchor, period ->
                viewModel.exportAndSharePdf(context, anchor, period, null)
              },
              onExportBackupToUri = { uri ->
                viewModel.exportBackupToUri(context, uri)
              },
              onExportAndShareBackup = {
                viewModel.exportAndShareBackup(context)
              },
              onParseBackupUri = { uri ->
                viewModel.parseBackupFile(context, uri)
              },
              onConfirmBackupRestore = { replaceExisting ->
                viewModel.confirmBackupRestore(replaceExisting)
              },
              onDismissBackupPreview = {
                viewModel.dismissBackupPreview()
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
      currentLanguage = currentLanguage,
      onSelectLanguage = onSelectLanguage,
      onDismiss = { showSettingsDialog = false },
    )
  }
}
