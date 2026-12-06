package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.WorkLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSettingsPayload(
  val languageCode: String? = null,
  val savedFolderUri: String? = null,
  val savedFolderLabel: String? = null,
  val githubUsername: String? = null,
)

data class BackupPayload(
  val schemaVersion: Int,
  val exportedAtEpochMs: Long,
  val workLogs: List<WorkLog>,
  val people: List<Colleague>,
  val departments: List<DepartmentItem>,
  val roles: List<RoleItem>,
  val templates: List<QuickTemplate> = emptyList(),
  val settings: BackupSettingsPayload? = null,
  val stagedAttachments: Map<String, File> = emptyMap(),
)

object BackupManager {
  private const val CURRENT_SCHEMA_VERSION = 3

  fun suggestBackupFileName(date: LocalDate = LocalDate.now(), asZip: Boolean = false): String {
    val ext = if (asZip) "zip" else "json"
    return "PhifaLog_Backup_${date.format(DateTimeFormatter.ISO_LOCAL_DATE)}.$ext"
  }

  fun exportToUri(context: Context, uri: Uri, payload: BackupPayload) {
    val json = serialize(payload)
    context.contentResolver.openOutputStream(uri)?.use { os ->
      os.write(json.toByteArray(Charsets.UTF_8))
      os.flush()
    } ?: error("Unable to open backup destination.")
  }

  fun exportZipToUri(context: Context, uri: Uri, payload: BackupPayload) {
    context.contentResolver.openOutputStream(uri)?.use { os ->
      writeZipBackup(context, os, payload)
    } ?: error("Unable to open ZIP backup destination.")
  }

  fun exportToCacheFile(context: Context, fileName: String, payload: BackupPayload): File {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(exportDir, fileName)
    val json = serialize(payload)
    FileOutputStream(file).use { fos ->
      fos.write(json.toByteArray(Charsets.UTF_8))
      fos.flush()
    }
    return file
  }

  fun exportZipToCacheFile(context: Context, fileName: String, payload: BackupPayload): File {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(exportDir, fileName)
    FileOutputStream(file).use { fos ->
      writeZipBackup(context, fos, payload)
    }
    return file
  }

  private fun writeZipBackup(context: Context, outputStream: OutputStream, payload: BackupPayload) {
    val json = serialize(payload)
    val referencedAttachments = payload.workLogs.flatMap { it.attachmentPaths }.distinct()
    val attachmentFiles = AttachmentManager.listExistingAttachmentFiles(context, referencedAttachments)

    ZipOutputStream(outputStream).use { zos ->
      zos.putNextEntry(ZipEntry("backup.json"))
      zos.write(json.toByteArray(Charsets.UTF_8))
      zos.closeEntry()

      attachmentFiles.forEach { file ->
        zos.putNextEntry(ZipEntry("attachments/${file.name}"))
        file.inputStream().use { it.copyTo(zos) }
        zos.closeEntry()
      }
    }
  }

  fun parseFromUri(context: Context, uri: Uri): BackupPayload {
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: error("Unable to read selected backup file.")

    if (rawBytes.size >= 4 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()) {
      return parseZipBytes(context, rawBytes)
    }

    val rawText = BufferedReader(InputStreamReader(ByteArrayInputStream(rawBytes), Charsets.UTF_8)).readText()
    return parseJsonText(rawText)
  }

  private fun parseZipBytes(context: Context, rawBytes: ByteArray): BackupPayload {
    val stagingDir = File(context.cacheDir, "restore_staging").apply {
      deleteRecursively()
      mkdirs()
    }
    var backupJsonText: String? = null
    val stagedFiles = mutableMapOf<String, File>()

    ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val entryName = entry.name.replace('\\', '/')
          when {
            entryName == "backup.json" || entryName.endsWith("/backup.json") -> {
              backupJsonText = zis.readBytes().toString(Charsets.UTF_8)
            }
            entryName.startsWith("attachments/") -> {
              val fileName = File(entryName).name
              if (fileName.isNotBlank()) {
                val outFile = File(stagingDir, fileName)
                FileOutputStream(outFile).use { fos ->
                  zis.copyTo(fos)
                }
                stagedFiles[fileName] = outFile
              }
            }
          }
        }
        entry = zis.nextEntry
      }
    }

    val json = backupJsonText ?: error("ZIP backup does not contain backup.json")
    return parseJsonText(json).copy(stagedAttachments = stagedFiles)
  }

  private fun parseJsonText(rawText: String): BackupPayload {
    val root = runCatching { JSONObject(rawText) }.getOrNull()
      ?: error("Selected file is not a valid Phifa Log JSON backup.")

    val version = root.optInt("schemaVersion", 1)
    val exportedAt = root.optLong("exportedAtEpochMs", System.currentTimeMillis())

    val logsArr = root.optJSONArray("workLogs") ?: JSONArray()
    val logs = buildList {
      for (i in 0 until logsArr.length()) {
        val obj = logsArr.optJSONObject(i) ?: continue
        val raw = obj.optString("rawText").trim()
        val summary = obj.optString("summary").trim().ifEmpty { raw }
        if (summary.isEmpty()) continue
        val effortMin = obj.optLong("effortMinutes", 0L).coerceAtLeast(0L)
        val effortSec = obj.optLong("effortSeconds", effortMin * 60L).coerceAtLeast(0L)
        val triggerEpoch = if (obj.has("reminderTriggerAtEpochMs") && !obj.isNull("reminderTriggerAtEpochMs")) {
          obj.optLong("reminderTriggerAtEpochMs").takeIf { it > 0L }
        } else null
        add(
          WorkLog(
            id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() },
            rawText = raw.ifEmpty { summary },
            summary = summary,
            dateKey = obj.optString("dateKey").trim().ifEmpty { LocalDate.now().toString() },
            monthKey = obj.optString("monthKey").trim().ifEmpty { LocalDate.now().toString().substring(0, 7) },
            department = obj.optString("department", "GENERAL").trim().ifEmpty { "GENERAL" },
            issueType = obj.optString("issueType", "ROUTINE"),
            peopleTags = jsonArrayToList(obj.optJSONArray("peopleTags")),
            customTags = jsonArrayToList(obj.optJSONArray("customTags")),
            status = obj.optString("status", "DONE"),
            effortMinutes = effortSec / 60L,
            effortSeconds = effortSec,
            reminderRequested = obj.optBoolean("reminderRequested", false),
            reminderText = obj.optString("reminderText").takeIf { !obj.isNull("reminderText") && it.isNotBlank() },
            reminderAddedToCalendar = obj.optBoolean("reminderAddedToCalendar", false),
            reminderTriggerAtEpochMs = triggerEpoch,
            attachmentPaths = jsonArrayToList(obj.optJSONArray("attachmentPaths")),
            source = obj.optString("source", "IMPORT"),
            createdAtEpochMs = obj.optLong("createdAtEpochMs", System.currentTimeMillis()),
            updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis()),
          )
        )
      }
    }

    val peopleArr = root.optJSONArray("people") ?: JSONArray()
    val people = buildList {
      for (i in 0 until peopleArr.length()) {
        val obj = peopleArr.optJSONObject(i) ?: continue
        val name = obj.optString("name").trim()
        if (name.isEmpty()) continue
        val roles = jsonArrayToList(obj.optJSONArray("roles"))
          .ifEmpty { listOf(obj.optString("role", "Staff").trim()).filter { it.isNotEmpty() } }
          .ifEmpty { listOf("Staff") }
        add(
          Colleague(
            id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() },
            name = name,
            mentionKey = obj.optString("mentionKey").trim().ifEmpty { name.uppercase() },
            role = roles.joinToString(", "),
            roles = roles,
            department = obj.optString("department", "GENERAL").trim().ifEmpty { "GENERAL" },
            notes = obj.optString("notes").takeIf { !obj.isNull("notes") && it.isNotBlank() },
            createdAtEpochMs = obj.optLong("createdAtEpochMs", System.currentTimeMillis()),
            updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis()),
          )
        )
      }
    }

    val deptsArr = root.optJSONArray("departments") ?: JSONArray()
    val departments = buildList {
      for (i in 0 until deptsArr.length()) {
        val obj = deptsArr.optJSONObject(i) ?: continue
        val name = obj.optString("name").trim()
        if (name.isEmpty()) continue
        add(
          DepartmentItem(
            id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() },
            name = name.uppercase(),
            description = obj.optString("description").takeIf { !obj.isNull("description") && it.isNotBlank() },
            createdAtEpochMs = obj.optLong("createdAtEpochMs", System.currentTimeMillis()),
            updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis()),
          )
        )
      }
    }

    val rolesArr = root.optJSONArray("roles") ?: JSONArray()
    val roles = buildList {
      for (i in 0 until rolesArr.length()) {
        val obj = rolesArr.optJSONObject(i) ?: continue
        val name = obj.optString("name").trim()
        if (name.isEmpty()) continue
        add(
          RoleItem(
            id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() },
            name = name,
            description = obj.optString("description").takeIf { !obj.isNull("description") && it.isNotBlank() },
            createdAtEpochMs = obj.optLong("createdAtEpochMs", System.currentTimeMillis()),
            updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis()),
          )
        )
      }
    }

    val templatesArr = root.optJSONArray("templates") ?: JSONArray()
    val templates = buildList {
      for (i in 0 until templatesArr.length()) {
        val obj = templatesArr.optJSONObject(i) ?: continue
        val title = obj.optString("title").trim()
        val promptText = obj.optString("promptText").trim()
        if (title.isEmpty() || promptText.isEmpty()) continue
        add(
          QuickTemplate(
            id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() },
            title = title,
            promptText = promptText,
            defaultEffortSeconds = obj.optLong("defaultEffortSeconds", 0L).coerceAtLeast(0L),
            createdAtEpochMs = obj.optLong("createdAtEpochMs", System.currentTimeMillis()),
            updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis()),
          )
        )
      }
    }

    val settingsObj = root.optJSONObject("settings")
    val parsedSettings = settingsObj?.let { obj ->
      BackupSettingsPayload(
        languageCode = obj.optString("languageCode").takeIf { !obj.isNull("languageCode") && it.isNotBlank() },
        savedFolderUri = obj.optString("savedFolderUri").takeIf { !obj.isNull("savedFolderUri") && it.isNotBlank() },
        savedFolderLabel = obj.optString("savedFolderLabel").takeIf { !obj.isNull("savedFolderLabel") && it.isNotBlank() },
        githubUsername = obj.optString("githubUsername").takeIf { !obj.isNull("githubUsername") && it.isNotBlank() },
      )
    }

    return BackupPayload(
      schemaVersion = version,
      exportedAtEpochMs = exportedAt,
      workLogs = logs,
      people = people,
      departments = departments,
      roles = roles,
      templates = templates,
      settings = parsedSettings,
    )
  }

  private fun serialize(payload: BackupPayload): String {
    val root = JSONObject().apply {
      put("app", "PhifaLog")
      put("schemaVersion", CURRENT_SCHEMA_VERSION)
      put("exportedAtEpochMs", payload.exportedAtEpochMs)
      if (payload.settings != null) {
        put(
          "settings",
          JSONObject().apply {
            put("languageCode", payload.settings.languageCode ?: JSONObject.NULL)
            put("savedFolderUri", payload.settings.savedFolderUri ?: JSONObject.NULL)
            put("savedFolderLabel", payload.settings.savedFolderLabel ?: JSONObject.NULL)
            put("githubUsername", payload.settings.githubUsername ?: JSONObject.NULL)
          },
        )
      }
      put(
        "workLogs",
        JSONArray().apply {
          payload.workLogs.forEach { log ->
            put(
              JSONObject().apply {
                put("id", log.id)
                put("rawText", log.rawText)
                put("summary", log.summary)
                put("dateKey", log.dateKey)
                put("monthKey", log.monthKey)
                put("department", log.department)
                put("issueType", log.issueType)
                put("peopleTags", JSONArray(log.peopleTags))
                put("customTags", JSONArray(log.customTags))
                put("status", log.status)
                put("effortMinutes", log.effortMinutes)
                put("effortSeconds", log.effectiveEffortSeconds)
                put("reminderRequested", log.reminderRequested)
                put("reminderText", log.reminderText ?: JSONObject.NULL)
                put("reminderAddedToCalendar", log.reminderAddedToCalendar)
                put("reminderTriggerAtEpochMs", log.reminderTriggerAtEpochMs ?: JSONObject.NULL)
                put("attachmentPaths", JSONArray(log.attachmentPaths))
                put("source", log.source)
                put("createdAtEpochMs", log.createdAtEpochMs)
                put("updatedAtEpochMs", log.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "templates",
        JSONArray().apply {
          payload.templates.forEach { tpl ->
            put(
              JSONObject().apply {
                put("id", tpl.id)
                put("title", tpl.title)
                put("promptText", tpl.promptText)
                put("defaultEffortSeconds", tpl.defaultEffortSeconds)
                put("createdAtEpochMs", tpl.createdAtEpochMs)
                put("updatedAtEpochMs", tpl.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "people",
        JSONArray().apply {
          payload.people.forEach { person ->
            put(
              JSONObject().apply {
                put("id", person.id)
                put("name", person.name)
                put("mentionKey", person.mentionKey)
                put("role", person.role)
                put("roles", JSONArray(person.effectiveRoles))
                put("department", person.department)
                put("notes", person.notes ?: JSONObject.NULL)
                put("createdAtEpochMs", person.createdAtEpochMs)
                put("updatedAtEpochMs", person.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "departments",
        JSONArray().apply {
          payload.departments.forEach { dept ->
            put(
              JSONObject().apply {
                put("id", dept.id)
                put("name", dept.name)
                put("description", dept.description ?: JSONObject.NULL)
                put("createdAtEpochMs", dept.createdAtEpochMs)
                put("updatedAtEpochMs", dept.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "roles",
        JSONArray().apply {
          payload.roles.forEach { role ->
            put(
              JSONObject().apply {
                put("id", role.id)
                put("name", role.name)
                put("description", role.description ?: JSONObject.NULL)
                put("createdAtEpochMs", role.createdAtEpochMs)
                put("updatedAtEpochMs", role.updatedAtEpochMs)
              }
            )
          }
        },
      )
    }
    return root.toString(2)
  }

  private fun jsonArrayToList(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        val value = arr.optString(i).trim()
        if (value.isNotEmpty()) add(value)
      }
    }
  }
}

object SaveLocationHelper {

  fun takeFolderPermissionAndLabel(context: Context, treeUri: Uri): String {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
      context.contentResolver.takePersistableUriPermission(treeUri, flags)
    }
    return readableFolderLabel(treeUri)
  }

  fun readableFolderLabel(treeUri: Uri): String {
    return runCatching {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val clean = docId.substringAfter(':', docId).trim('/')
      if (clean.isEmpty()) "Internal Storage" else clean
    }.getOrElse {
      treeUri.lastPathSegment?.substringAfter(':', it.toString()) ?: "Custom Folder"
    }
  }

  fun createDocumentInTree(
    context: Context,
    treeUriString: String,
    mimeType: String,
    fileName: String,
  ): Uri? {
    return runCatching {
      val treeUri = Uri.parse(treeUriString)
      val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
        treeUri,
        DocumentsContract.getTreeDocumentId(treeUri),
      )
      DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, fileName)
    }.getOrNull()
  }

  fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return@use cursor.getString(idx)
          }
          null
        } ?: fallback
    }.getOrDefault(fallback)
  }
}
