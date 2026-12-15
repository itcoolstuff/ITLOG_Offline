package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AttachmentBatchImportResult
import com.example.domain.AttachmentManager
import com.example.domain.TagParser
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import com.example.ui.PhotoImportProgress
import com.example.ui.i18n.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private enum class EffortUnit(val suffix: String, val multiplierSec: Long) {
  SECONDS("s", 1L),
  MINUTES("mn", 60L),
  HOURS("h", 3600L),
}

data class PhotoAttachmentActions(
  val launchTakePhoto: () -> Unit,
  val launchChoosePhotos: () -> Unit,
  val isBusy: Boolean,
)

@Composable
fun rememberPhotoAttachmentActions(
  currentAttachmentsCount: Int,
  photoImportProgress: PhotoImportProgress?,
  onAttachPhotosUris: suspend (uris: List<Uri>, remainingCapacity: Int) -> AttachmentBatchImportResult,
  onAttachCameraTempFile: suspend (tempFile: File?, remainingCapacity: Int) -> String?,
  onPhotosAdded: (List<String>) -> Unit,
  onShowMessage: (String) -> Unit,
): PhotoAttachmentActions {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  val scope = rememberCoroutineScope()

  val latestCount by rememberUpdatedState(currentAttachmentsCount)
  val latestOnPhotosAdded by rememberUpdatedState(onPhotosAdded)
  val latestOnShowMessage by rememberUpdatedState(onShowMessage)

  var pendingCameraTempPath by rememberSaveable { mutableStateOf<String?>(null) }
  var isLocalProcessing by remember { mutableStateOf(false) }
  val isBusy = isLocalProcessing || photoImportProgress != null

  val handleSelectedUris: (List<Uri>) -> Unit = { uris ->
    if (uris.isEmpty() || isLocalProcessing) {
      // Cancelled by user or already processing
    } else {
      val remaining = (AttachmentManager.MAX_ATTACHMENTS_PER_LOG - latestCount).coerceAtLeast(0)
      if (remaining <= 0) {
        latestOnShowMessage(s.maxPhotosReachedMsg(AttachmentManager.MAX_ATTACHMENTS_PER_LOG))
      } else {
        isLocalProcessing = true
        scope.launch {
          try {
            val result = onAttachPhotosUris(uris, remaining)
            if (result.importedFileNames.isNotEmpty()) {
              latestOnPhotosAdded(result.importedFileNames)
              latestOnShowMessage(s.photosAddedSuccess(result.importedFileNames.size, result.attemptedCount))
            } else if (result.attemptedCount > 0) {
              latestOnShowMessage(s.photosFailedAllMsg)
            }
          } finally {
            isLocalProcessing = false
          }
        }
      }
    }
  }

  val takePictureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicture()
  ) { success ->
    val path = pendingCameraTempPath
    pendingCameraTempPath = null
    val tempFile = path?.let { File(it) }
    if (!success) {
      if (tempFile != null) {
        scope.launch(Dispatchers.IO) {
          runCatching { if (tempFile.exists()) tempFile.delete() }
        }
      }
      if (path != null) {
        latestOnShowMessage(s.cameraCancelledMsg)
      }
      return@rememberLauncherForActivityResult
    }
    if (tempFile == null || isLocalProcessing) return@rememberLauncherForActivityResult
    val remaining = (AttachmentManager.MAX_ATTACHMENTS_PER_LOG - latestCount).coerceAtLeast(0)
    if (remaining <= 0) {
      scope.launch(Dispatchers.IO) {
        runCatching { if (tempFile.exists()) tempFile.delete() }
      }
      latestOnShowMessage(s.maxPhotosReachedMsg(AttachmentManager.MAX_ATTACHMENTS_PER_LOG))
      return@rememberLauncherForActivityResult
    }
    isLocalProcessing = true
    scope.launch {
      try {
        val savedName = onAttachCameraTempFile(tempFile, remaining)
        if (!savedName.isNullOrBlank()) {
          latestOnPhotosAdded(listOf(savedName))
          latestOnShowMessage(s.cameraPhotoAddedMsg)
        } else {
          latestOnShowMessage(s.cameraCaptureFailedMsg)
        }
      } finally {
        isLocalProcessing = false
      }
    }
  }

  val pickSingleLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      handleSelectedUris(listOf(uri))
    }
  }

  val pickTwoLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(2)
  ) { uris ->
    handleSelectedUris(uris)
  }

  val pickThreeLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(AttachmentManager.MAX_MULTI_PICK_COUNT)
  ) { uris ->
    handleSelectedUris(uris)
  }

  return PhotoAttachmentActions(
    launchTakePhoto = {
      if (!isBusy) {
        if (latestCount >= AttachmentManager.MAX_ATTACHMENTS_PER_LOG) {
          latestOnShowMessage(s.maxPhotosReachedMsg(AttachmentManager.MAX_ATTACHMENTS_PER_LOG))
        } else {
          var createdFile: File? = null
          runCatching {
            val file = AttachmentManager.createCameraTempFile(context)
            createdFile = file
            val uri = AttachmentManager.createCameraCaptureUri(context, file)
            pendingCameraTempPath = file.absolutePath
            takePictureLauncher.launch(uri)
          }.onFailure {
            pendingCameraTempPath = null
            createdFile?.let { f -> runCatching { if (f.exists()) f.delete() } }
            latestOnShowMessage(s.cameraCaptureFailedMsg)
          }
        }
      }
    },
    launchChoosePhotos = {
      if (!isBusy) {
        val remaining = (AttachmentManager.MAX_ATTACHMENTS_PER_LOG - latestCount).coerceAtLeast(0)
        if (remaining <= 0) {
          latestOnShowMessage(s.maxPhotosReachedMsg(AttachmentManager.MAX_ATTACHMENTS_PER_LOG))
        } else {
          val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
          runCatching {
            when (remaining.coerceAtMost(AttachmentManager.MAX_MULTI_PICK_COUNT)) {
              1 -> pickSingleLauncher.launch(req)
              2 -> pickTwoLauncher.launch(req)
              else -> pickThreeLauncher.launch(req)
            }
          }.onFailure {
            latestOnShowMessage(s.photosFailedAllMsg)
          }
        }
      }
    },
    isBusy = isBusy,
  )
}

@Composable
fun AttachmentThumbnailStrip(
  paths: List<String>,
  removable: Boolean,
  onPreview: (String) -> Unit,
  onRemove: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  if (paths.isEmpty()) return

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    paths.forEach { fileName ->
      val bmp by produceState<Bitmap?>(initialValue = null, key1 = fileName) {
        value = withContext(Dispatchers.IO) {
          AttachmentManager.decodeScaledBitmap(
            AttachmentManager.resolveFile(context, fileName),
            maxEdgePx = 280,
          )
        }
      }
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant)
          .clickable { onPreview(fileName) },
      ) {
        if (bmp != null) {
          Image(
            bitmap = bmp!!.asImageBitmap(),
            contentDescription = "Attached photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
          )
        }
        if (removable && onRemove != null) {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
            shape = CircleShape,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(3.dp)
              .size(20.dp)
              .clip(CircleShape)
              .clickable { onRemove(fileName) },
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove photo",
                modifier = Modifier.size(12.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun PhotoPreviewDialog(
  fileName: String,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  val decodeState by produceState<Pair<Boolean, Bitmap?>>(initialValue = true to null, key1 = fileName) {
    val decoded = withContext(Dispatchers.IO) {
      AttachmentManager.decodeScaledBitmap(
        AttachmentManager.resolveFile(context, fileName),
        maxEdgePx = 1280,
      )
    }
    value = false to decoded
  }
  val (isLoading, bmp) = decodeState

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.photosLabel) },
    text = {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 180.dp, max = 420.dp),
        contentAlignment = Alignment.Center,
      ) {
        when {
          isLoading -> CircularProgressIndicator()
          bmp != null -> {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = "Attached work log photo",
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp)),
            )
          }
          else -> {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.AddPhotoAlternate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
              )
              Text(
                text = "Photo unavailable: $fileName",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(s.close)
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OptionalEffortDialog(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalReminderPickerDialog(
  initialEpochMs: Long?,
  onDismiss: () -> Unit,
  onConfirm: (Long?) -> Unit,
) {
  val s = LocalAppStrings.current
  val initZdt = remember(initialEpochMs) {
    if (initialEpochMs != null && initialEpochMs > System.currentTimeMillis()) {
      Instant.ofEpochMilli(initialEpochMs).atZone(ZoneId.systemDefault()).toLocalDateTime()
    } else {
      LocalDateTime.now().plusHours(1)
    }
  }
  var pickDate by remember { mutableStateOf(initZdt.toLocalDate()) }
  var pickTime by remember { mutableStateOf(initZdt.toLocalTime().withSecond(0)) }
  var showDateModal by remember { mutableStateOf(false) }

  val timeState = rememberTimePickerState(
    initialHour = pickTime.hour,
    initialMinute = pickTime.minute,
    is24Hour = true,
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.localReminderTitle) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        OutlinedButton(
          onClick = { showDateModal = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(8.dp))
          Text(pickDate.toString())
        }
        TimePicker(state = timeState)
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val dt = LocalDateTime.of(pickDate, LocalTime.of(timeState.hour, timeState.minute))
          val millis = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
          onConfirm(millis)
        },
        modifier = Modifier.testTag("confirm_local_alarm_button"),
      ) {
        Text(s.save)
      }
    },
    dismissButton = {
      Row {
        if (initialEpochMs != null) {
          TextButton(onClick = { onConfirm(null) }) {
            Text(s.localReminderClear)
          }
        }
        TextButton(onClick = onDismiss) {
          Text(s.cancel)
        }
      }
    },
  )

  if (showDateModal) {
    val initMs = pickDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initMs)
    DatePickerDialog(
      onDismissRequest = { showDateModal = false },
      confirmButton = {
        TextButton(
          onClick = {
            state.selectedDateMillis?.let { m ->
              pickDate = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate()
            }
            showDateModal = false
          }
        ) { Text(s.save) }
      },
      dismissButton = {
        TextButton(onClick = { showDateModal = false }) { Text(s.cancel) }
      },
    ) {
      DatePicker(state = state)
    }
  }
}

@Composable
fun TemplatesDialog(
  templates: List<QuickTemplate>,
  draftPromptText: String,
  draftEffortSeconds: Long,
  onSelectTemplate: (QuickTemplate) -> Unit,
  onSaveTemplate: (title: String, promptText: String, defaultEffortSeconds: Long) -> Unit,
  onDeleteTemplate: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalAppStrings.current
  var showCreate by remember { mutableStateOf(false) }
  var titleInput by remember { mutableStateOf("") }
  var promptInput by remember(draftPromptText) { mutableStateOf(draftPromptText) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.templatesTitle) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (!showCreate) {
          OutlinedButton(
            onClick = {
              if (promptInput.isBlank()) promptInput = draftPromptText
              showCreate = true
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("open_create_template_button"),
          ) {
            Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.saveAsTemplateBtn)
          }

          if (templates.isEmpty()) {
            Text(
              text = "Save recurring IT requests (e.g. Password reset, UPS check, Showroom POS) for 1-tap logging.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            templates.forEach { tpl ->
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    onSelectTemplate(tpl)
                    onDismiss()
                  },
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(tpl.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                      text = tpl.promptText,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (tpl.defaultEffortSeconds > 0L) {
                      Text(
                        text = WorkLog.formatEffort(tpl.defaultEffortSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                  IconButton(onClick = { onDeleteTemplate(tpl.id) }) {
                    Icon(
                      imageVector = Icons.Filled.DeleteOutline,
                      contentDescription = s.delete,
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
        } else {
          OutlinedTextField(
            value = titleInput,
            onValueChange = { titleInput = it },
            label = { Text(s.templateTitleLabel) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("template_title_input"),
          )
          OutlinedTextField(
            value = promptInput,
            onValueChange = { promptInput = it },
            label = { Text(s.templatePromptLabel) },
            maxLines = 3,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("template_prompt_input"),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { showCreate = false },
              modifier = Modifier.weight(1f),
            ) {
              Text(s.cancel)
            }
            Button(
              onClick = {
                if (titleInput.isNotBlank() && promptInput.isNotBlank()) {
                  onSaveTemplate(titleInput, promptInput, draftEffortSeconds)
                  titleInput = ""
                  showCreate = false
                }
              },
              enabled = titleInput.isNotBlank() && promptInput.isNotBlank(),
              modifier = Modifier
                .weight(1f)
                .testTag("save_template_confirm_button"),
            ) {
              Text(s.save)
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(s.close)
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EditWorkLogDialog(
  log: WorkLog,
  colleagues: List<Colleague>,
  customDepartments: List<DepartmentItem>,
  photoImportProgress: PhotoImportProgress? = null,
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
  onDeleteAttachmentFile: (String) -> Unit,
  onPreviewPhoto: (String) -> Unit,
  onShowMessage: (String) -> Unit = {},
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
    reminderTriggerAtEpochMs: Long?,
    attachmentPaths: List<String>,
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
  var showEditLocalAlarmPicker by remember { mutableStateOf(false) }

  var department by remember { mutableStateOf(log.department) }
  var issueType by remember { mutableStateOf(log.issueTypeEnum) }
  var status by remember { mutableStateOf(log.statusEnum) }
  var effortSeconds by remember { mutableLongStateOf(log.effectiveEffortSeconds) }
  var peopleText by remember { mutableStateOf(log.peopleTags.joinToString(", ")) }
  var reminderRequested by remember { mutableStateOf(log.reminderRequested) }
  var reminderText by remember { mutableStateOf(log.reminderText ?: "") }
  var localAlarmEpochMs by remember { mutableStateOf(log.reminderTriggerAtEpochMs) }
  var attachments by remember { mutableStateOf(log.attachmentPaths) }

  val photoActions = rememberPhotoAttachmentActions(
    currentAttachmentsCount = attachments.size,
    photoImportProgress = photoImportProgress,
    onAttachPhotosUris = onAttachPhotosUris,
    onAttachCameraTempFile = onAttachCameraTempFile,
    onPhotosAdded = { added ->
      attachments = (attachments + added).distinct().take(AttachmentManager.MAX_ATTACHMENTS_PER_LOG)
    },
    onShowMessage = onShowMessage,
  )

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

        // Photo Attachments inside Edit Dialog
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "${str.photosLabel} (${attachments.size}/${AttachmentManager.MAX_ATTACHMENTS_PER_LOG})",
            style = MaterialTheme.typography.labelLarge,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { photoActions.launchTakePhoto() },
              enabled = attachments.size < AttachmentManager.MAX_ATTACHMENTS_PER_LOG && !photoActions.isBusy,
              modifier = Modifier
                .weight(1f)
                .testTag("edit_take_photo_button"),
            ) {
              Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(str.takePhotoBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { photoActions.launchChoosePhotos() },
              enabled = attachments.size < AttachmentManager.MAX_ATTACHMENTS_PER_LOG && !photoActions.isBusy,
              modifier = Modifier
                .weight(1f)
                .testTag("edit_choose_photos_button"),
            ) {
              Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(str.choosePhotosBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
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
                text = str.photosImportingLabel(photoImportProgress.processed, photoImportProgress.total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          AttachmentThumbnailStrip(
            paths = attachments,
            removable = true,
            onPreview = onPreviewPhoto,
            onRemove = { fileName ->
              attachments = attachments.filterNot { it == fileName }
              onDeleteAttachmentFile(fileName)
            },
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

        // Local scheduled notification
        val alarmText = remember(localAlarmEpochMs) {
          localAlarmEpochMs?.let { ms ->
            runCatching {
              Instant.ofEpochMilli(ms)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("MMM dd, HH:mm"))
            }.getOrNull()
          }
        }
        OutlinedButton(
          onClick = { showEditLocalAlarmPicker = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (alarmText != null) "${str.localReminderBtn}: $alarmText" else "${str.localReminderBtn}: ${str.localReminderClear}",
          )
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
            reminderRequested || localAlarmEpochMs != null,
            reminderText.trim().takeIf { it.isNotEmpty() },
            log.reminderAddedToCalendar,
            localAlarmEpochMs,
            attachments,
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

  if (showEditLocalAlarmPicker) {
    LocalReminderPickerDialog(
      initialEpochMs = localAlarmEpochMs,
      onDismiss = { showEditLocalAlarmPicker = false },
      onConfirm = { epochMs ->
        localAlarmEpochMs = epochMs
        if (epochMs != null) reminderRequested = true
        showEditLocalAlarmPicker = false
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAssignRoleDialog(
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
