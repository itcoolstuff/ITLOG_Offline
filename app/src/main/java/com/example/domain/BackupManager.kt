package com.example.domain

import android.content.Context
import android.net.Uri
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.RoleItem
import com.example.model.WorkLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

data class BackupPayload(
  val schemaVersion: Int,
  val exportedAtEpochMs: Long,
  val workLogs: List<WorkLog>,
  val people: List<Colleague>,
  val departments: List<DepartmentItem>,
  val roles: List<RoleItem>,
)

object BackupManager {
  private const val CURRENT_SCHEMA_VERSION = 1

  fun suggestBackupFileName(date: LocalDate = LocalDate.now()): String {
    return "PhifaLog_Backup_${date.format(DateTimeFormatter.ISO_LOCAL_DATE)}.json"
  }

  fun exportToUri(context: Context, uri: Uri, payload: BackupPayload) {
    val json = serialize(payload)
    context.contentResolver.openOutputStream(uri)?.use { os ->
      os.write(json.toByteArray(Charsets.UTF_8))
      os.flush()
    } ?: error("Unable to open backup destination.")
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

  fun parseFromUri(context: Context, uri: Uri): BackupPayload {
    val rawText = context.contentResolver.openInputStream(uri)?.use { input ->
      BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
    } ?: error("Unable to read selected backup file.")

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
            effortMinutes = obj.optLong("effortMinutes", 15L),
            reminderRequested = obj.optBoolean("reminderRequested", false),
            reminderText = obj.optString("reminderText").takeIf { !obj.isNull("reminderText") && it.isNotBlank() },
            reminderAddedToCalendar = obj.optBoolean("reminderAddedToCalendar", false),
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

    return BackupPayload(
      schemaVersion = version,
      exportedAtEpochMs = exportedAt,
      workLogs = logs,
      people = people,
      departments = departments,
      roles = roles,
    )
  }

  private fun serialize(payload: BackupPayload): String {
    val root = JSONObject().apply {
      put("app", "PhifaLog")
      put("schemaVersion", CURRENT_SCHEMA_VERSION)
      put("exportedAtEpochMs", payload.exportedAtEpochMs)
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
                put("reminderRequested", log.reminderRequested)
                put("reminderText", log.reminderText ?: JSONObject.NULL)
                put("reminderAddedToCalendar", log.reminderAddedToCalendar)
                put("source", log.source)
                put("createdAtEpochMs", log.createdAtEpochMs)
                put("updatedAtEpochMs", log.updatedAtEpochMs)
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
