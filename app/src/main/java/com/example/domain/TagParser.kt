package com.example.domain

import com.example.data.local.AppLanguage
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.WorkLog
import com.example.model.WorkStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ParsedLogResult(
  val rawText: String,
  val summary: String,
  val department: String,
  val issueType: IssueType,
  val peopleTags: List<String>,
  val customTags: List<String>,
  val effortMinutes: Long,
  val status: WorkStatus,
  val reminderRequested: Boolean,
  val reminderText: String?,
)

enum class TagCategory {
  PERSON,
  DEPARTMENT,
  ISSUE,
  CALENDAR,
  EFFORT,
  STATUS,
}

data class TagSuggestion(
  val insertText: String,
  val title: String,
  val subtitle: String,
  val category: TagCategory,
)

data class ActiveTagSuggestions(
  val triggerChar: Char,
  val triggerIndex: Int,
  val items: List<TagSuggestion>,
)

object TagParser {
  val DEFAULT_DEPARTMENTS = listOf(
    "FINANCE",
    "SHOWROOM",
    "WAREHOUSE",
    "MANAGEMENT",
    "IT",
    "HR",
    "SALES",
    "PROCUREMENT",
    "GENERAL",
  )

  val DEFAULT_ROLES = listOf(
    "Manager",
    "Showroom Seller",
    "Finance Officer",
    "Warehouse Staff",
    "Director",
    "Executive",
    "Accountant",
    "Technician",
    "HR Specialist",
  )

  private val AT_SEGMENT_REGEX = Regex("@([^@/]+)")
  private val SLASH_TOKEN_REGEX = Regex("(?:^|\\s)(/[A-Za-z][A-Za-z0-9_:\\-]*)")

  fun parse(
    input: String,
    knownPeople: List<Colleague> = emptyList(),
    defaultEffortMinutes: Long? = null,
  ): ParsedLogResult {
    val raw = input.trim()
    if (raw.isEmpty()) {
      return ParsedLogResult(
        rawText = "",
        summary = "",
        department = "GENERAL",
        issueType = IssueType.ROUTINE,
        peopleTags = emptyList(),
        customTags = emptyList(),
        effortMinutes = defaultEffortMinutes ?: 15L,
        status = WorkStatus.DONE,
        reminderRequested = false,
        reminderText = null,
      )
    }

    val firstAtIndex = raw.indexOf('@').takeIf { it >= 0 }
    val firstSlashIndex = SLASH_TOKEN_REGEX.find(raw)?.let { m ->
      raw.indexOf('/', startIndex = m.range.first)
    }
    val firstTagIndex = listOfNotNull(firstAtIndex, firstSlashIndex).minOrNull()
    val baseSummary = if (firstTagIndex != null) raw.substring(0, firstTagIndex).trim() else raw

    var department: String? = null
    var issueType: IssueType? = null
    var status = WorkStatus.DONE
    var effortMinutes: Long? = defaultEffortMinutes
    var reminderRequested = false
    var reminderText: String? = null
    val people = mutableListOf<String>()
    val custom = mutableListOf<String>()
    val trailingNotes = mutableListOf<String>()

    // 1) Parse @ tags & mentions
    for (match in AT_SEGMENT_REGEX.findAll(raw)) {
      val segment = match.groupValues[1].trim().trimEnd(',', ';', '.')
      if (segment.isEmpty()) continue
      val upper = segment.uppercase()

      when {
        upper.startsWith("DEPARTMENT:") || upper.startsWith("DEPT:") -> {
          val value = segment.substringAfter(':').trim()
          if (value.isNotEmpty()) {
            department = value.uppercase().take(48)
          }
        }
        upper.startsWith("DEPARTMENT ") || upper.startsWith("DEPT ") -> {
          val value = segment.substringAfter(' ').trim()
          if (value.isNotEmpty()) {
            department = value.uppercase().take(48)
          }
        }
        upper.startsWith("ISSUE:") || upper.startsWith("ISSUE ") -> {
          val value = if (':' in segment) segment.substringAfter(':').trim() else segment.substringAfter(' ').trim()
          val upperVal = value.uppercase()
          issueType = when {
            "MANUFACTURED" in upperVal || "FAKE" in upperVal || "FALSE" in upperVal || "FABRIQU" in upperVal -> IssueType.MANUFACTURED_EMERGENCY
            "REAL" in upperVal || "CRITICAL" in upperVal || "OUTAGE" in upperVal || "URGENCE" in upperVal -> IssueType.REAL_EMERGENCY
            "PROJECT" in upperVal || "UPGRADE" in upperVal || "INSTALL" in upperVal || "PROJET" in upperVal -> IssueType.PROJECT
            "ROUTINE" in upperVal || "NORMAL" in upperVal || "MAINTENANCE" in upperVal -> IssueType.ROUTINE
            else -> {
              if (value.isNotEmpty()) custom.add("ISSUE:$value")
              issueType ?: IssueType.ROUTINE
            }
          }
        }
        upper.startsWith("SETREMINDER") || upper.startsWith("REMINDER") || upper.startsWith("RAPPEL") -> {
          reminderRequested = true
          val remainder = segment
            .removePrefix("SETREMINDER").removePrefix("setreminder")
            .removePrefix("REMINDER").removePrefix("reminder")
            .removePrefix("RAPPEL").removePrefix("rappel")
            .trimStart(':', ' ')
            .trim()
          if (remainder.isNotEmpty()) {
            reminderText = remainder.take(200)
          }
        }
        upper.startsWith("EFFORT:") || upper.startsWith("TIME:") || upper.startsWith("DURATION:") -> {
          val value = segment.substringAfter(':').trim().lowercase()
          effortMinutes = parseDurationMinutes(value) ?: effortMinutes
        }
        upper.startsWith("STATUS:") || upper.startsWith("STATUT:") -> {
          val value = segment.substringAfter(':').trim().uppercase()
          status = when {
            "PROGRESS" in value || "OPEN" in value || "COURS" in value -> WorkStatus.IN_PROGRESS
            "WAIT" in value || "HOLD" in value || "PENDING" in value || "ATTENTE" in value -> WorkStatus.WAITING
            else -> WorkStatus.DONE
          }
        }
        upper == "WAITING" || upper == "PENDING" || upper == "ATTENTE" -> {
          status = WorkStatus.WAITING
        }
        upper == "INPROGRESS" || upper == "WIP" || upper == "ENCOURS" -> {
          status = WorkStatus.IN_PROGRESS
        }
        else -> {
          val matchedColleague = knownPeople.firstOrNull {
            it.mentionKey.equals(upper, ignoreCase = true) ||
              it.name.equals(segment, ignoreCase = true) ||
              upper.startsWith(it.mentionKey)
          }
          if (matchedColleague != null) {
            people.add(matchedColleague.name)
            if (department == null && matchedColleague.department != "GENERAL") {
              department = matchedColleague.department
            }
            val leftover = segment.drop(matchedColleague.name.length).trim()
            if (leftover.isNotEmpty() && !matchedColleague.mentionKey.equals(upper, ignoreCase = true)) {
              trailingNotes.add(leftover)
            }
          } else {
            val words = segment.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size in 1..4 && words.all { w -> w.any { it.isLetter() } }) {
              people.add(segment.uppercase())
            } else {
              custom.add(segment)
            }
          }
        }
      }
    }

    // 2) Parse / slash commands
    for (match in SLASH_TOKEN_REGEX.findAll(raw)) {
      val token = match.groupValues[1].trim()
      val cmd = token.removePrefix("/")
      val upper = cmd.uppercase()

      when {
        upper.startsWith("DEPT:") || upper.startsWith("DEPARTMENT:") -> {
          val value = cmd.substringAfter(':').trim()
          if (value.isNotEmpty()) department = value.uppercase().take(48)
        }
        upper == "REAL" || upper == "EMERGENCY" || upper == "URGENCE" -> {
          issueType = IssueType.REAL_EMERGENCY
        }
        upper == "MANUFACTURED" || upper == "MFG" || upper == "FABRIQUEE" -> {
          issueType = IssueType.MANUFACTURED_EMERGENCY
        }
        upper == "ROUTINE" -> {
          issueType = IssueType.ROUTINE
        }
        upper == "PROJECT" || upper == "PROJET" -> {
          issueType = IssueType.PROJECT
        }
        upper.startsWith("ISSUE:") -> {
          val value = cmd.substringAfter(':').uppercase()
          issueType = when {
            "MANUFACTURED" in value || "MFG" in value || "FABRIQU" in value -> IssueType.MANUFACTURED_EMERGENCY
            "REAL" in value || "URGENCE" in value || "EMERGENCY" in value -> IssueType.REAL_EMERGENCY
            "PROJECT" in value || "PROJET" in value -> IssueType.PROJECT
            else -> IssueType.ROUTINE
          }
        }
        upper == "REMINDER" || upper == "SETREMINDER" || upper == "REM" || upper == "RAPPEL" -> {
          reminderRequested = true
        }
        upper.startsWith("EFFORT:") || upper.startsWith("TIME:") -> {
          effortMinutes = parseDurationMinutes(cmd.substringAfter(':').lowercase()) ?: effortMinutes
        }
        upper.startsWith("STATUS:") || upper.startsWith("STATUT:") -> {
          val value = cmd.substringAfter(':').uppercase()
          status = when {
            "PROGRESS" in value || "OPEN" in value || "COURS" in value -> WorkStatus.IN_PROGRESS
            "WAIT" in value || "HOLD" in value || "PENDING" in value || "ATTENTE" in value -> WorkStatus.WAITING
            else -> WorkStatus.DONE
          }
        }
        upper == "WAITING" || upper == "ATTENTE" -> {
          status = WorkStatus.WAITING
        }
        upper == "INPROGRESS" || upper == "WIP" -> {
          status = WorkStatus.IN_PROGRESS
        }
        upper.startsWith("PERSON:") -> {
          val name = cmd.substringAfter(':').trim()
          if (name.isNotEmpty()) {
            val matched = knownPeople.firstOrNull {
              it.mentionKey.equals(name, ignoreCase = true) || it.name.equals(name, ignoreCase = true)
            }
            people.add(matched?.name ?: name.uppercase())
          }
        }
        else -> {
          val matchedDept = DEFAULT_DEPARTMENTS.firstOrNull { it == upper }
          if (matchedDept != null) {
            department = matchedDept
          } else {
            val matchedPerson = knownPeople.firstOrNull {
              it.mentionKey.equals(upper, ignoreCase = true) || it.name.equals(cmd, ignoreCase = true)
            }
            if (matchedPerson != null) {
              people.add(matchedPerson.name)
              if (department == null && matchedPerson.department != "GENERAL") {
                department = matchedPerson.department
              }
            }
          }
        }
      }
    }

    val inferredDept = department ?: inferDepartmentFromText(raw)
    val inferredIssue = issueType ?: inferIssueTypeFromText(raw)
    val finalEffort = effortMinutes ?: when (inferredIssue) {
      IssueType.REAL_EMERGENCY -> 45L
      IssueType.PROJECT -> 60L
      IssueType.MANUFACTURED_EMERGENCY -> 20L
      IssueType.ROUTINE -> 15L
    }

    val finalSummary = buildString {
      append(baseSummary)
      if (trailingNotes.isNotEmpty()) {
        if (isNotEmpty()) append(" — ")
        append(trailingNotes.joinToString("; "))
      }
    }.trim().ifEmpty {
      raw.replace(Regex("@\\S+"), "")
        .replace(SLASH_TOKEN_REGEX, " ")
        .trim()
        .ifEmpty { raw }
    }.take(500)

    return ParsedLogResult(
      rawText = raw.take(2000),
      summary = finalSummary,
      department = inferredDept,
      issueType = inferredIssue,
      peopleTags = people.distinct().take(15),
      customTags = custom.distinct().take(15),
      effortMinutes = finalEffort.coerceIn(5L, 1440L),
      status = status,
      reminderRequested = reminderRequested,
      reminderText = reminderText ?: if (reminderRequested) finalSummary.take(200) else null,
    )
  }

  fun toWorkLog(
    parsed: ParsedLogResult,
    date: LocalDate = LocalDate.now(),
    source: LogSource = LogSource.CHAT,
  ): WorkLog {
    val dateKey = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val monthKey = dateKey.substring(0, 7)
    return WorkLog(
      rawText = parsed.rawText,
      summary = parsed.summary,
      dateKey = dateKey,
      monthKey = monthKey,
      department = parsed.department,
      issueType = parsed.issueType.name,
      peopleTags = parsed.peopleTags,
      customTags = parsed.customTags,
      status = parsed.status.name,
      effortMinutes = parsed.effortMinutes,
      reminderRequested = parsed.reminderRequested,
      reminderText = parsed.reminderText,
      reminderAddedToCalendar = false,
      source = source.name,
    )
  }

  fun suggestionsForInput(
    text: String,
    cursorPosition: Int,
    colleagues: List<Colleague>,
    customDepartments: List<DepartmentItem> = emptyList(),
    language: AppLanguage = AppLanguage.ENGLISH,
  ): ActiveTagSuggestions? {
    val safeCursor = cursorPosition.coerceIn(0, text.length)
    val beforeCursor = text.substring(0, safeCursor)

    val triggerIndex = findActiveTriggerIndex(beforeCursor) ?: return null
    val triggerChar = beforeCursor[triggerIndex]
    val fragment = beforeCursor.substring(triggerIndex + 1)

    // Close menu once tag finishes with trailing space or multi-word prose after '/'
    if (fragment.endsWith(" ")) return null
    if (triggerChar == '/' && ' ' in fragment) return null
    if (fragment.count { it == ' ' } > 2) return null

    val isFrench = language == AppLanguage.FRENCH
    val mergedDepartments = (customDepartments.map { it.name.uppercase() } + DEFAULT_DEPARTMENTS).distinct()

    val pool = if (triggerChar == '/') {
      buildList {
        add(
          TagSuggestion(
            insertText = "/real ",
            title = "/real",
            subtitle = if (isFrench) "Urgence réelle (panne / critique)" else "Real Emergency (critical outage)",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "/manufactured ",
            title = "/manufactured",
            subtitle = if (isFrench) "Urgence fabriquée / évitable" else "Manufactured / avoidable urgency",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "/routine ",
            title = "/routine",
            subtitle = if (isFrench) "Maintenance / tâche courante" else "Routine / maintenance task",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "/project ",
            title = "/project",
            subtitle = if (isFrench) "Projet planifié / installation" else "Planned project / upgrade",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "/reminder ",
            title = "/reminder",
            subtitle = if (isFrench) "Créer un rappel Google Agenda" else "Set Google Calendar reminder",
            category = TagCategory.CALENDAR,
          )
        )
        add(
          TagSuggestion(
            insertText = "/effort:30m ",
            title = "/effort:30m",
            subtitle = if (isFrench) "Durée 30 minutes" else "Effort duration 30 min",
            category = TagCategory.EFFORT,
          )
        )
        add(
          TagSuggestion(
            insertText = "/effort:1h ",
            title = "/effort:1h",
            subtitle = if (isFrench) "Durée 1 heure" else "Effort duration 1 hour",
            category = TagCategory.EFFORT,
          )
        )
        add(
          TagSuggestion(
            insertText = "/status:IN_PROGRESS ",
            title = "/status:IN_PROGRESS",
            subtitle = if (isFrench) "Statut : En cours" else "Status: In Progress",
            category = TagCategory.STATUS,
          )
        )
        add(
          TagSuggestion(
            insertText = "/status:WAITING ",
            title = "/status:WAITING",
            subtitle = if (isFrench) "Statut : En attente" else "Status: Waiting",
            category = TagCategory.STATUS,
          )
        )
        mergedDepartments.forEach { dept ->
          add(
            TagSuggestion(
              insertText = "/dept:$dept ",
              title = "/dept:$dept",
              subtitle = if (isFrench) "Département : $dept" else "Department: $dept",
              category = TagCategory.DEPARTMENT,
            )
          )
        }
        colleagues.forEach { person ->
          add(
            TagSuggestion(
              insertText = "@${person.mentionKey} ",
              title = "@${person.mentionKey}",
              subtitle = "${person.name} • ${person.department} • ${person.rolesSummary}",
              category = TagCategory.PERSON,
            )
          )
        }
      }
    } else {
      buildList {
        colleagues.forEach { person ->
          add(
            TagSuggestion(
              insertText = "@${person.mentionKey} ",
              title = "@${person.mentionKey}",
              subtitle = "${person.name} • ${person.department} • ${person.rolesSummary}",
              category = TagCategory.PERSON,
            )
          )
        }
        mergedDepartments.forEach { dept ->
          add(
            TagSuggestion(
              insertText = "@department:$dept ",
              title = "@department:$dept",
              subtitle = if (isFrench) "Département : $dept" else "Department: $dept",
              category = TagCategory.DEPARTMENT,
            )
          )
        }
        add(
          TagSuggestion(
            insertText = "@ISSUE: REAL EMERGENCY ",
            title = "@ISSUE: REAL EMERGENCY",
            subtitle = if (isFrench) "Urgence réelle" else "Real Emergency",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "@ISSUE: MANUFACTURED EMERGENCY ",
            title = "@ISSUE: MANUFACTURED EMERGENCY",
            subtitle = if (isFrench) "Urgence fabriquée" else "Manufactured Emergency",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "@ISSUE: ROUTINE ",
            title = "@ISSUE: ROUTINE",
            subtitle = if (isFrench) "Maintenance / routine" else "Routine / Maintenance",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "@ISSUE: PROJECT ",
            title = "@ISSUE: PROJECT",
            subtitle = if (isFrench) "Projet planifié" else "Planned Project",
            category = TagCategory.ISSUE,
          )
        )
        add(
          TagSuggestion(
            insertText = "@SETREMINDER ",
            title = "@SETREMINDER",
            subtitle = if (isFrench) "Créer un rappel Google Agenda" else "Set Google Calendar Reminder",
            category = TagCategory.CALENDAR,
          )
        )
        add(
          TagSuggestion(
            insertText = "@effort:30m ",
            title = "@effort:30m",
            subtitle = if (isFrench) "Durée 30 min" else "Effort: 30m",
            category = TagCategory.EFFORT,
          )
        )
        add(
          TagSuggestion(
            insertText = "@effort:1h ",
            title = "@effort:1h",
            subtitle = if (isFrench) "Durée 1 heure" else "Effort: 1h",
            category = TagCategory.EFFORT,
          )
        )
        add(
          TagSuggestion(
            insertText = "@status:IN_PROGRESS ",
            title = "@status:IN_PROGRESS",
            subtitle = if (isFrench) "Statut : En cours" else "Status: In Progress",
            category = TagCategory.STATUS,
          )
        )
        add(
          TagSuggestion(
            insertText = "@status:WAITING ",
            title = "@status:WAITING",
            subtitle = if (isFrench) "Statut : En attente" else "Status: Waiting",
            category = TagCategory.STATUS,
          )
        )
      }
    }

    val query = fragment.trim().uppercase()
    val filtered = if (query.isEmpty()) {
      pool
    } else {
      pool.filter {
        it.title.uppercase().contains(query) ||
          it.subtitle.uppercase().contains(query) ||
          it.insertText.uppercase().contains(query)
      }
    }

    if (filtered.isEmpty()) return null
    return ActiveTagSuggestions(
      triggerChar = triggerChar,
      triggerIndex = triggerIndex,
      items = filtered,
    )
  }

  private fun findActiveTriggerIndex(beforeCursor: String): Int? {
    for (i in beforeCursor.length - 1 downTo 0) {
      val ch = beforeCursor[i]
      if (ch == '@' || ch == '/') {
        val validStart = i == 0 || beforeCursor[i - 1].isWhitespace()
        if (validStart) return i
        if (ch == '/') return null
      }
      if (ch == '\n') return null
    }
    return null
  }

  private fun parseDurationMinutes(raw: String): Long? {
    val digits = Regex("(\\d+)").find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: return null
    return when {
      "h" in raw -> (digits * 60L).coerceIn(5L, 1440L)
      else -> digits.coerceIn(5L, 1440L)
    }
  }

  private fun inferDepartmentFromText(raw: String): String {
    val u = raw.uppercase()
    return when {
      "FINANCE" in u || "INVOICE" in u || "FACTURE" in u || "ACCOUNT" in u || "PAYROLL" in u || "REQUISITION" in u -> "FINANCE"
      "SHOWROOM" in u || "POS" in u || "CASHIER" in u || "CAISSE" in u || "SELLER" in u || "COUNTER" in u -> "SHOWROOM"
      "WAREHOUSE" in u || "ENTREPOT" in u || "STOCK" in u || "BARCODE" in u || "SCANNER" in u || "DISPATCH" in u -> "WAREHOUSE"
      "BOSS" in u || "DIRECTOR" in u || "MANAGER" in u || "PHARAH" in u -> "MANAGEMENT"
      "UPS" in u || "SERVER" in u || "SERVEUR" in u || "NETWORK" in u || "RESEAU" in u || "ROUTER" in u || "BACKUP" in u || "SWITCH" in u -> "IT"
      "HR" in u || "RH" in u || "ONBOARD" in u || "BIOMETRIC" in u -> "HR"
      else -> "GENERAL"
    }
  }

  private fun inferIssueTypeFromText(raw: String): IssueType {
    val u = raw.uppercase()
    return when {
      "DOWN" in u || "OUTAGE" in u || "PANNE" in u || "UPS" in u || "SERVER" in u || "CRASH" in u -> IssueType.REAL_EMERGENCY
      "UPGRADE" in u || "MIGRATE" in u || "SETUP" in u || "DEPLOY" in u -> IssueType.PROJECT
      else -> IssueType.ROUTINE
    }
  }
}
