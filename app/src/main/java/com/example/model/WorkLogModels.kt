package com.example.model

enum class IssueType(
  val label: String,
  val shortLabel: String,
  val tagSyntax: String,
) {
  REAL_EMERGENCY("Real Emergency", "Real Emergency", "@ISSUE: REAL EMERGENCY"),
  MANUFACTURED_EMERGENCY("Manufactured Emergency", "Manufactured", "@ISSUE: MANUFACTURED EMERGENCY"),
  ROUTINE("Routine / Ops", "Routine", "@ISSUE: ROUTINE"),
  PROJECT("Planned Project", "Project", "@ISSUE: PROJECT");

  companion object {
    fun fromRaw(raw: String?): IssueType {
      return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ROUTINE
    }
  }
}

enum class WorkStatus(val label: String) {
  DONE("Done"),
  IN_PROGRESS("In Progress"),
  WAITING("Waiting");

  companion object {
    fun fromRaw(raw: String?): WorkStatus {
      return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: DONE
    }
  }
}

enum class LogSource {
  CHAT,
  IMPORT;

  companion object {
    fun fromRaw(raw: String?): LogSource {
      return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: CHAT
    }
  }
}

data class WorkLog(
  val id: String = "",
  val rawText: String = "",
  val summary: String = "",
  val dateKey: String = "",
  val monthKey: String = "",
  val department: String = "GENERAL",
  val issueType: String = IssueType.ROUTINE.name,
  val peopleTags: List<String> = emptyList(),
  val customTags: List<String> = emptyList(),
  val status: String = WorkStatus.DONE.name,
  val effortMinutes: Long = 0L,
  val effortSeconds: Long = 0L,
  val reminderRequested: Boolean = false,
  val reminderText: String? = null,
  val reminderAddedToCalendar: Boolean = false,
  val reminderTriggerAtEpochMs: Long? = null,
  val attachmentPaths: List<String> = emptyList(),
  val source: String = LogSource.CHAT.name,
  val createdAtEpochMs: Long = System.currentTimeMillis(),
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
) {
  val issueTypeEnum: IssueType
    get() = IssueType.fromRaw(issueType)

  val statusEnum: WorkStatus
    get() = WorkStatus.fromRaw(status)

  val sourceEnum: LogSource
    get() = LogSource.fromRaw(source)

  val effectiveEffortSeconds: Long
    get() = when {
      effortSeconds > 0L -> effortSeconds
      effortMinutes > 0L -> effortMinutes * 60L
      else -> 0L
    }

  companion object {
    fun formatEffort(seconds: Long): String {
      if (seconds <= 0L) return ""
      return when {
        seconds < 60L -> "${seconds}s"
        seconds < 3600L -> {
          val m = seconds / 60L
          val s = seconds % 60L
          if (s == 0L) "${m}mn" else "${m}mn ${s}s"
        }
        else -> {
          val h = seconds / 3600L
          val m = (seconds % 3600L) / 60L
          if (m == 0L) "${h}h" else "${h}h ${m}mn"
        }
      }
    }
  }
}

data class QuickTemplate(
  val id: String = "",
  val title: String = "",
  val promptText: String = "",
  val defaultEffortSeconds: Long = 0L,
  val createdAtEpochMs: Long = System.currentTimeMillis(),
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

data class Colleague(
  val id: String = "",
  val name: String = "",
  val mentionKey: String = "",
  val role: String = "Staff",
  val roles: List<String> = emptyList(),
  val department: String = "GENERAL",
  val notes: String? = null,
  val createdAtEpochMs: Long = System.currentTimeMillis(),
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
) {
  val effectiveRoles: List<String>
    get() = roles.ifEmpty { listOf(role).filter { it.isNotBlank() } }

  val rolesSummary: String
    get() = effectiveRoles.joinToString(" • ").ifEmpty { "Staff" }
}

data class DepartmentItem(
  val id: String = "",
  val name: String = "",
  val description: String? = null,
  val createdAtEpochMs: Long = System.currentTimeMillis(),
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

data class RoleItem(
  val id: String = "",
  val name: String = "",
  val description: String? = null,
  val createdAtEpochMs: Long = System.currentTimeMillis(),
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}
