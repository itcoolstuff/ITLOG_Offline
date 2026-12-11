package com.example.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.data.local.PhifaDatabase
import com.example.data.local.toEntity
import com.example.data.local.toModel
import com.example.domain.AttachmentManager
import com.example.domain.BackupManager
import com.example.domain.BackupPayload
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WorkLogRepository(
  private val db: PhifaDatabase,
) {
  constructor(context: Context) : this(PhifaDatabase.getInstance(context))

  private val workLogDao = db.workLogDao()
  private val templateDao = db.quickTemplateDao()
  private val colleagueDao = db.colleagueDao()
  private val departmentDao = db.departmentDao()
  private val roleDao = db.roleDao()

  fun observeWorkLogs(): Flow<List<WorkLog>> {
    return workLogDao.observeAll().map { rows -> rows.map { it.toModel() } }
  }

  fun observeQuickTemplates(): Flow<List<QuickTemplate>> {
    return templateDao.observeAll().map { rows -> rows.map { it.toModel() } }
  }

  fun observeColleagues(): Flow<List<Colleague>> {
    return colleagueDao.observeAll().map { rows -> rows.map { it.toModel() } }
  }

  fun observeDepartments(): Flow<List<DepartmentItem>> {
    return departmentDao.observeAll().map { rows -> rows.map { it.toModel() } }
  }

  fun observeRoles(): Flow<List<RoleItem>> {
    return roleDao.observeAll().map { rows -> rows.map { it.toModel() } }
  }

  suspend fun addWorkLog(log: WorkLog): Result<String> {
    return try {
      val now = System.currentTimeMillis()
      val effectiveCreated = if (log.createdAtEpochMs > 0L) log.createdAtEpochMs else now
      val entity = log.copy(createdAtEpochMs = effectiveCreated, updatedAtEpochMs = now).toEntity()
      workLogDao.upsert(entity)
      Result.success(entity.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to insert work log", e)
      Result.failure(e)
    }
  }

  suspend fun addWorkLogsBatch(logs: List<WorkLog>): Result<Int> {
    return try {
      val now = System.currentTimeMillis()
      val entities = logs.mapIndexed { index, item ->
        item.copy(createdAtEpochMs = now + index, updatedAtEpochMs = now + index).toEntity()
      }
      workLogDao.upsertAll(entities)
      Result.success(entities.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to batch insert work logs", e)
      Result.failure(e)
    }
  }

  suspend fun updateWorkLog(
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
  ): Result<Unit> {
    return try {
      require(logId.isNotBlank()) { "Log ID must not be blank" }
      require(dateKey.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Date must be YYYY-MM-DD" }
      val existing = workLogDao.getById(logId) ?: error("Work log not found")
      val cleanSummary = summary.trim().take(500).ifEmpty { rawText.trim().take(500) }
      val cleanRaw = rawText.trim().take(2000).ifEmpty { cleanSummary }
      val safeSeconds = effortSeconds.coerceIn(0L, 86400L)
      val safeMinutes = (safeSeconds / 60L).coerceIn(0L, 1440L)
      val updated = existing.copy(
        rawText = cleanRaw,
        summary = cleanSummary,
        dateKey = dateKey,
        monthKey = dateKey.substring(0, 7),
        department = department.trim().uppercase().take(48).ifEmpty { "GENERAL" },
        issueType = issueType.name,
        peopleTags = peopleTags.map { it.trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(15),
        customTags = customTags.map { it.trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(15),
        status = status.name,
        effortMinutes = safeMinutes,
        effortSeconds = safeSeconds,
        reminderRequested = reminderRequested,
        reminderText = reminderText?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
        reminderAddedToCalendar = reminderAddedToCalendar,
        reminderTriggerAtEpochMs = reminderTriggerAtEpochMs,
        attachmentPaths = attachmentPaths
          ?.let { AttachmentManager.sanitizeAttachmentList(it) }
          ?: existing.attachmentPaths,
        createdAtEpochMs = createdAtEpochMs ?: existing.createdAtEpochMs,
        updatedAtEpochMs = System.currentTimeMillis(),
      )
      workLogDao.upsert(updated)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to update work log", e)
      Result.failure(e)
    }
  }

  suspend fun markReminderAdded(logId: String): Result<Unit> {
    return try {
      require(logId.isNotBlank()) { "Log ID must not be blank" }
      workLogDao.markReminderAdded(logId, System.currentTimeMillis())
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to mark reminder", e)
      Result.failure(e)
    }
  }

  suspend fun deleteWorkLog(logId: String, context: Context? = null): Result<Unit> {
    return try {
      require(logId.isNotBlank()) { "Log ID must not be blank" }
      workLogDao.deleteById(logId)
      if (context != null) {
        cleanupOrphanedAttachments(context)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to delete work log", e)
      Result.failure(e)
    }
  }

  suspend fun cleanupOrphanedAttachments(context: Context): Int {
    val referenced = workLogDao.getAllOnce()
      .flatMap { it.attachmentPaths }
      .toSet()
    return AttachmentManager.cleanupOrphanedAttachments(context, referenced)
  }

  suspend fun saveQuickTemplate(template: QuickTemplate): Result<Unit> {
    return try {
      require(template.title.isNotBlank() && template.promptText.isNotBlank()) {
        "Template title and task prompt are required"
      }
      val now = System.currentTimeMillis()
      val created = if (template.createdAtEpochMs > 0L) template.createdAtEpochMs else now
      templateDao.upsert(template.copy(createdAtEpochMs = created, updatedAtEpochMs = now).toEntity())
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to save template", e)
      Result.failure(e)
    }
  }

  suspend fun deleteQuickTemplate(templateId: String): Result<Unit> {
    return try {
      require(templateId.isNotBlank())
      templateDao.deleteById(templateId)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to delete template", e)
      Result.failure(e)
    }
  }

  suspend fun addColleague(colleague: Colleague): Result<Unit> {
    return try {
      require(colleague.name.isNotBlank()) { "Name is required" }
      val now = System.currentTimeMillis()
      colleagueDao.upsert(colleague.copy(createdAtEpochMs = now, updatedAtEpochMs = now).toEntity())
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to add person", e)
      Result.failure(e)
    }
  }

  suspend fun updateColleague(
    personId: String,
    name: String,
    mentionKey: String,
    roles: List<String>,
    department: String,
    notes: String?,
  ): Result<Unit> {
    return try {
      require(personId.isNotBlank()) { "Person ID is required" }
      require(name.isNotBlank()) { "Name is required" }
      val existing = colleagueDao.getById(personId) ?: error("Person not found")
      val cleanRoles = roles.map { it.trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(15)
        .ifEmpty { listOf("Staff") }
      val updated = existing.copy(
        name = name.trim().take(80),
        mentionKey = mentionKey.trim().uppercase().take(80).ifEmpty { name.trim().uppercase().take(80) },
        role = cleanRoles.joinToString(", ").take(120),
        roles = cleanRoles,
        department = department.trim().uppercase().take(48).ifEmpty { "GENERAL" },
        notes = notes?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
        updatedAtEpochMs = System.currentTimeMillis(),
      )
      colleagueDao.upsert(updated)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to update person", e)
      Result.failure(e)
    }
  }

  suspend fun deleteColleague(personId: String): Result<Unit> {
    return try {
      require(personId.isNotBlank()) { "Person ID is required" }
      colleagueDao.deleteById(personId)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to delete person", e)
      Result.failure(e)
    }
  }

  suspend fun addDepartment(dept: DepartmentItem): Result<Unit> {
    return try {
      require(dept.name.isNotBlank()) { "Department name is required" }
      val now = System.currentTimeMillis()
      departmentDao.upsert(dept.copy(createdAtEpochMs = now, updatedAtEpochMs = now).toEntity())
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to add department", e)
      Result.failure(e)
    }
  }

  suspend fun updateDepartment(deptId: String, name: String, description: String?): Result<Unit> {
    return try {
      require(deptId.isNotBlank()) { "Department ID is required" }
      require(name.isNotBlank()) { "Department name is required" }
      val existing = departmentDao.getById(deptId) ?: error("Department not found")
      departmentDao.upsert(
        existing.copy(
          name = name.trim().uppercase().take(48),
          description = description?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
          updatedAtEpochMs = System.currentTimeMillis(),
        )
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to update department", e)
      Result.failure(e)
    }
  }

  suspend fun deleteDepartment(deptId: String): Result<Unit> {
    return try {
      require(deptId.isNotBlank()) { "Department ID is required" }
      departmentDao.deleteById(deptId)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to delete department", e)
      Result.failure(e)
    }
  }

  suspend fun addRole(role: RoleItem): Result<Unit> {
    return try {
      require(role.name.isNotBlank()) { "Role name is required" }
      val now = System.currentTimeMillis()
      roleDao.upsert(role.copy(createdAtEpochMs = now, updatedAtEpochMs = now).toEntity())
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to add role", e)
      Result.failure(e)
    }
  }

  suspend fun updateRole(roleId: String, name: String, description: String?): Result<Unit> {
    return try {
      require(roleId.isNotBlank()) { "Role ID is required" }
      require(name.isNotBlank()) { "Role name is required" }
      val existing = roleDao.getById(roleId) ?: error("Role not found")
      roleDao.upsert(
        existing.copy(
          name = name.trim().take(60),
          description = description?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
          updatedAtEpochMs = System.currentTimeMillis(),
        )
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to update role", e)
      Result.failure(e)
    }
  }

  suspend fun deleteRole(roleId: String): Result<Unit> {
    return try {
      require(roleId.isNotBlank()) { "Role ID is required" }
      roleDao.deleteById(roleId)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to delete role", e)
      Result.failure(e)
    }
  }

  suspend fun importOrgBatch(
    departments: List<DepartmentItem>,
    roles: List<RoleItem>,
    people: List<Colleague>,
  ): Result<Int> {
    return try {
      val now = System.currentTimeMillis()
      db.withTransaction {
        departmentDao.upsertAll(departments.map { it.copy(createdAtEpochMs = now, updatedAtEpochMs = now).toEntity() })
        roleDao.upsertAll(roles.map { it.copy(createdAtEpochMs = now, updatedAtEpochMs = now).toEntity() })
        colleagueDao.upsertAll(people.map { it.copy(createdAtEpochMs = now, updatedAtEpochMs = now).toEntity() })
      }
      Result.success(departments.size + roles.size + people.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Failed to batch import org", e)
      Result.failure(e)
    }
  }

  suspend fun exportSnapshot(): BackupPayload {
    return BackupPayload(
      schemaVersion = 3,
      exportedAtEpochMs = System.currentTimeMillis(),
      workLogs = workLogDao.getAllOnce().map { it.toModel() },
      people = colleagueDao.getAllOnce().map { it.toModel() },
      departments = departmentDao.getAllOnce().map { it.toModel() },
      roles = roleDao.getAllOnce().map { it.toModel() },
      templates = templateDao.getAllOnce().map { it.toModel() },
    )
  }

  suspend fun restoreBackup(
    context: Context,
    payload: BackupPayload,
    replaceExisting: Boolean,
    cleanupStagingOnFinish: Boolean = true,
  ): Result<Int> {
    var promotionSession: AttachmentManager.PromotionSession? = null
    return try {
      val existingLogIds = if (replaceExisting) emptySet() else workLogDao.getAllOnce().map { it.id }.toSet()
      val candidateLogs = if (replaceExisting) {
        payload.workLogs
      } else {
        payload.workLogs.filter { it.id !in existingLogIds }
      }
      val neededAttachments = if (replaceExisting) {
        payload.stagedAttachments
      } else {
        val neededNames = candidateLogs.flatMap { it.attachmentPaths }.toSet()
        payload.stagedAttachments.filterKeys { it in neededNames }
      }

      promotionSession = AttachmentManager.promoteStagedAttachments(
        context = context,
        stagedAttachments = neededAttachments,
        avoidOverwriteCollision = !replaceExisting,
      )
      val renameMap = promotionSession.renamedMapping
      val adjustedLogs = payload.workLogs.map { log ->
        val remappedPaths = log.attachmentPaths
          .map { path -> renameMap[path] ?: path }
          .let { AttachmentManager.sanitizeAttachmentList(it) }
        if (remappedPaths == log.attachmentPaths) log else log.copy(attachmentPaths = remappedPaths)
      }

      var restoredCount = 0
      db.withTransaction {
        if (replaceExisting) {
          workLogDao.clearAll()
          colleagueDao.clearAll()
          departmentDao.clearAll()
          roleDao.clearAll()
          templateDao.clearAll()
          val deptEntities = payload.departments.map { it.toEntity() }
          val roleEntities = payload.roles.map { it.toEntity() }
          val peopleEntities = payload.people.map { it.toEntity() }
          val logEntities = adjustedLogs.map { it.toEntity() }
          val tplEntities = payload.templates.map { it.toEntity() }
          departmentDao.upsertAll(deptEntities)
          roleDao.upsertAll(roleEntities)
          colleagueDao.upsertAll(peopleEntities)
          workLogDao.upsertAll(logEntities)
          templateDao.upsertAll(tplEntities)
          restoredCount = deptEntities.size + roleEntities.size + peopleEntities.size + logEntities.size + tplEntities.size
        } else {
          val existingDeptNames = departmentDao.getAllOnce().map { it.name.uppercase() }.toSet()
          val existingRoleNames = roleDao.getAllOnce().map { it.name.lowercase() }.toSet()
          val existingPeopleKeys = colleagueDao.getAllOnce().map { it.mentionKey.uppercase() }.toSet()
          val existingLogIds = workLogDao.getAllOnce().map { it.id }.toSet()
          val existingTemplateTitles = templateDao.getAllOnce().map { it.title.lowercase() }.toSet()

          val newDepts = payload.departments.filter { it.name.uppercase() !in existingDeptNames }.map { it.toEntity() }
          val newRoles = payload.roles.filter { it.name.lowercase() !in existingRoleNames }.map { it.toEntity() }
          val newPeople = payload.people.filter { it.mentionKey.uppercase() !in existingPeopleKeys }.map { it.toEntity() }
          val newLogs = adjustedLogs.filter { it.id !in existingLogIds }.map { it.toEntity() }
          val newTemplates = payload.templates.filter { it.title.lowercase() !in existingTemplateTitles }.map { it.toEntity() }

          departmentDao.upsertAll(newDepts)
          roleDao.upsertAll(newRoles)
          colleagueDao.upsertAll(newPeople)
          workLogDao.upsertAll(newLogs)
          templateDao.upsertAll(newTemplates)
          restoredCount = newDepts.size + newRoles.size + newPeople.size + newLogs.size + newTemplates.size
        }
      }

      promotionSession.commit()
      if (replaceExisting) {
        cleanupOrphanedAttachments(context)
      }
      Result.success(restoredCount)
    } catch (e: CancellationException) {
      promotionSession?.rollback()
      throw e
    } catch (e: Exception) {
      promotionSession?.rollback()
      Log.e(TAG, "Failed to restore backup", e)
      Result.failure(e)
    } finally {
      if (cleanupStagingOnFinish) {
        BackupManager.cleanupStaging(context)
      }
    }
  }

  private companion object {
    const val TAG = "WorkLogRepo"
  }
}
