package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.local.AppLanguage
import com.example.data.local.UserSettings
import com.example.domain.BackupCompressionProfile
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.EmeraldSuccess

@Composable
fun SettingsDialog(
  userSettings: UserSettings,
  attachmentPhotoCount: Int = 0,
  isBusy: Boolean,
  onSelectLanguage: (AppLanguage) -> Unit,
  onSelectCompressionProfile: (BackupCompressionProfile) -> Unit = {},
  onFolderSelected: (Uri) -> Unit,
  onClearFolder: () -> Unit,
  onExportBackup: () -> Unit,
  onRestoreBackupUri: (Uri) -> Unit,
  onUpdateGithubUsername: (String) -> Unit,
  onOpenImportGuide: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  var showGithubEditDialog by remember { mutableStateOf(false) }

  val folderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree()
  ) { uri ->
    if (uri != null) {
      onFolderSelected(uri)
    }
  }

  val restoreBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      onRestoreBackupUri(uri)
    }
  }

  val notificationsAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
      NotificationManagerCompat.from(context).areNotificationsEnabled()
  } else {
    NotificationManagerCompat.from(context).areNotificationsEnabled()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.settingsTitle) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // 1. Language Selector (English / Français)
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(s.settingsLanguageSection, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              text = s.settingsLanguageHint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              AppLanguage.entries.forEachIndexed { index, lang ->
                SegmentedButton(
                  selected = userSettings.language == lang,
                  onClick = { onSelectLanguage(lang) },
                  shape = SegmentedButtonDefaults.itemShape(index = index, count = AppLanguage.entries.size),
                  modifier = Modifier.testTag("language_${lang.code}_button"),
                ) {
                  Text(lang.nativeName)
                }
              }
            }
          }
        }

        // 2. Default Save Folder (Reports & Backups)
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(s.settingsSaveFolderSection, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              text = s.settingsSaveFolderHint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = userSettings.savedFolderLabel ?: s.settingsFolderNotSet,
              style = MaterialTheme.typography.labelMedium,
              color = if (userSettings.savedFolderLabel != null) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { folderPickerLauncher.launch(null) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("choose_save_folder_button"),
              ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.settingsChooseFolderBtn)
              }
              if (userSettings.savedFolderUri != null) {
                TextButton(
                  onClick = onClearFolder,
                  modifier = Modifier.testTag("clear_save_folder_button"),
                ) {
                  Text(s.settingsResetFolderBtn)
                }
              }
            }
          }
        }

        // 3. Database & Parameters Backup (.zip / .json)
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Storage,
                contentDescription = null,
                tint = EmeraldSuccess,
                modifier = Modifier.size(18.dp),
              )
              Text(s.settingsBackupSection, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              text = s.settingsBackupHint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (attachmentPhotoCount > 0) {
              Text(
                text = s.backupZipNote(attachmentPhotoCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text = s.backupCompressionTitle,
              style = MaterialTheme.typography.labelMedium,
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
                  modifier = Modifier.testTag("settings_backup_profile_${profile.code}"),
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
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = onExportBackup,
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("settings_export_backup_button"),
              ) {
                Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.saveBackupBtn)
              }
              OutlinedButton(
                onClick = {
                  restoreBackupLauncher.launch(arrayOf("application/zip", "application/json", "text/plain", "*/*"))
                },
                enabled = !isBusy,
                modifier = Modifier
                  .weight(1f)
                  .testTag("settings_restore_backup_button"),
              ) {
                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.mergeNewBtn)
              }
            }
          }
        }

        // 4. Notifications Status (Galaxy A06 / Android 16 / One UI 8)
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = if (notificationsAllowed) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                contentDescription = null,
                tint = if (notificationsAllowed) EmeraldSuccess else AmberManufactured,
                modifier = Modifier.size(18.dp),
              )
              Text(s.settingsNotificationsSection, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              text = if (notificationsAllowed) s.settingsNotificationsAllowed else s.settingsNotificationsBlocked,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                  putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                runCatching { context.startActivity(intent) }
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("open_notification_settings_button"),
            ) {
              Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.settingsOpenSystemNotifications)
            }
          }
        }

        // 5. Info & About + Credits + Import Guide Index
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(s.settingsAboutSection, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              text = "${s.settingsVersionLabel}: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              text = "${s.settingsAuthorEmailLabel}: itphifa00@gmail.com",
              style = MaterialTheme.typography.bodySmall,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              val githubDisplay = if (userSettings.githubUsername.isNotBlank()) {
                "@${userSettings.githubUsername}"
              } else {
                s.settingsGithubPlaceholder
              }
              Text(
                text = "${s.settingsGithubLabel}: $githubDisplay",
                style = MaterialTheme.typography.bodySmall,
                color = if (userSettings.githubUsername.isNotBlank()) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = { showGithubEditDialog = true },
                modifier = Modifier.testTag("edit_github_credit_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Edit,
                  contentDescription = s.settingsGithubPlaceholder,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Text(
              text = s.settingsStorageSummary,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = onOpenImportGuide,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_open_import_guide_button"),
            ) {
              Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.howImportWorksBtn)
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("close_settings_button"),
      ) {
        Text(s.close)
      }
    },
  )

  if (showGithubEditDialog) {
    var githubInput by remember(userSettings.githubUsername) {
      mutableStateOf(userSettings.githubUsername)
    }
    AlertDialog(
      onDismissRequest = { showGithubEditDialog = false },
      title = { Text(s.settingsGithubLabel) },
      text = {
        OutlinedTextField(
          value = githubInput,
          onValueChange = { githubInput = it },
          label = { Text(s.settingsGithubPlaceholder) },
          prefix = { Text("@") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("github_username_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onUpdateGithubUsername(githubInput)
            showGithubEditDialog = false
          },
          modifier = Modifier.testTag("save_github_username_button"),
        ) {
          Text(s.save)
        }
      },
      dismissButton = {
        TextButton(onClick = { showGithubEditDialog = false }) {
          Text(s.cancel)
        }
      },
    )
  }
}
