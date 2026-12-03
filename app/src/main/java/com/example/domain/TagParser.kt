package com.example.domain

import com.example.data.local.AppLanguage
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ParsedLogResult(
  val rawText: String,
  val summary: String,
  val department: String,
  val issueType: IssueType,
  val peopleTags: List<String>,
  val customTags: List<String>,
  val effortSeconds: Long,
  val status: WorkStatus,
  val reminderRequested: Boolean,
  val reminderText: String?,
)

enum class TagCategory {
  PERSON,
  DEPARTMENT,
  ROLE,
  DATE,
  TIME,
  ISSUE,
  CALENDAR,
  EFFORT,
  STATUS,
  EMPTY_HINT,
}

enum class TagAction {
  INSERT_TEXT,
  PICK_DATE,
  PICK_TIME,
  PICK_EFFORT,
  NOOP,
}

data class TagSuggestion(
  val insertText: String,
  val title: String,
  val subtitle: String,
  val category: TagCategory,
  val action: TagAction = TagAction.INSERT_TEXT,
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
  private val SLASH_TOKEN_REGEX = Regex("(?:^|\\s)(/[A-Za-z][A-Za-z0-9_:\\-.]*)")

  fun parse(
    input: String,
    knownPeople: List<Colleague> = emptyList(),
    knownDepartments: List<DepartmentItem> = emptyList(),
    knownRoles: List<RoleItem> = emptyList(),
    defaultEffortSeconds: Long? = null,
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
        effortSeconds = (defaultEffortSeconds ?: 0L).coerceAtLeast(0L),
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
    var effortSeconds: Long? = defaultEffortSeconds
    var reminderRequested = false
    var reminderText: String? = null
    val people = mutableListOf<String>()
    val custom = mutableListOf<String>()
    val trailingNotes = mutableListOf<String>()

    // 1) Parse @ tags (People, Departments, Roles)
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
        upper.startsWith("ROLE:") -> {
          val value = segment.substringAfter(':').trim()
          if (value.isNotEmpty()) {
            custom.add("ROLE:${value.take(50)}")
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
          effortSeconds = parseDurationSeconds(value) ?: effortSeconds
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
          val matchedDept = knownDepartments.firstOrNull {
            it.name.equals(upper, ignoreCase = true)
          }
          val matchedRole = knownRoles.firstOrNull {
            it.name.equals(segment, ignoreCase = true)
          }
          when {
            matchedColleague != null -> {
              people.add(matchedColleague.name)
              if (department == null && matchedColleague.department != "GENERAL") {
                department = matchedColleague.department
              }
              val leftover = segment.drop(matchedColleague.name.length).trim()
              if (leftover.isNotEmpty() && !matchedColleague.mentionKey.equals(upper, ignoreCase = true)) {
                trailingNotes.add(leftover)
              }
            }
            matchedDept != null -> {
              department = matchedDept.name.uppercase()
            }
            matchedRole != null -> {
              custom.add("ROLE:${matchedRole.name}")
            }
            else -> {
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
          effortSeconds = parseDurationSeconds(cmd.substringAfter(':').lowercase()) ?: effortSeconds
        }
        upper.startsWith("STATUS:") || upper.startsWith("STATUT:") -> {
          val value = cmd.substringAfter(':').uppercase()
          status = when {
            "PROGRESS" in value || "OPEN" in value || "COURS" in value -> WorkStatus.IN_PROGRESS
            "WAIT" in value || "HOLD" in value || "PENDING" in value || "ATTENTE" in value -> WorkStatus.WAITING
            else -> WorkStatus.DONE
          }
        }
        upper == "DONE" || upper == "TERMINE" -> {
          status = WorkStatus.DONE
        }
        upper == "WAITING" || upper == "ATTENTE" -> {
          status = WorkStatus.WAITING
        }
        upper == "INPROGRESS" || upper == "WIP" -> {
          status = WorkStatus.IN_PROGRESS
        }
      }
    }

    val inferredDept = department ?: inferDepartmentFromText(raw, knownDepartments)
    val inferredIssue = issueType ?: inferIssueTypeFromText(raw)
    // Effort is now strictly optional: default 0L when omitted
    val finalEffortSeconds = (effortSeconds ?: 0L).coerceIn(0L, 86400L)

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
      effortSeconds = finalEffortSeconds,
      status = status,
      reminderRequested = reminderRequested,
      reminderText = reminderText ?: if (reminderRequested) finalSummary.take(200) else null,
    )
  }

  fun toWorkLog(
    parsed: ParsedLogResult,
    date: LocalDate = LocalDate.now(),
    time: LocalTime = LocalTime.now(),
    source: LogSource = LogSource.CHAT,
  ): WorkLog {
    val dateKey = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val monthKey = dateKey.substring(0, 7)
    val createdEpoch = LocalDateTime.of(date, time)
      .atZone(ZoneId.systemDefault())
      .toInstant()
      .toEpochMilli()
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
      effortMinutes = (parsed.effortSeconds / 60L).coerceIn(0L, 1440L),
      effortSeconds = parsed.effortSeconds,
      reminderRequested = parsed.reminderRequested,
      reminderText = parsed.reminderText,
      reminderAddedToCalendar = false,
      source = source.name,
      createdAtEpochMs = createdEpoch,
      updatedAtEpochMs = System.currentTimeMillis(),
    )
  }

  fun suggestionsForInput(
    text: String,
    cursorPosition: Int,
    colleagues: List<Colleague>,
    customDepartments: List<DepartmentItem>,
    customRoles: List<RoleItem>,
    language: AppLanguage = AppLanguage.ENGLISH,
  ): ActiveTagSuggestions? {
    val safeCursor = cursorPosition.coerceIn(0, text.length)
    val beforeCursor = text.substring(0, safeCursor)

    val triggerIndex = findActiveTriggerIndex(beforeCursor) ?: return null
    val triggerChar = beforeCursor[triggerIndex]
    val fragment = beforeCursor.substring(triggerIndex + 1)

    if (fragment.endsWith(" ")) return null
    if (triggerChar == '/' && ' ' in fragment) return null
    if (fragment.count { it == ' ' } > 2) return null

    val isFrench = language == AppLanguage.FRENCH
    val query = fragment.trim().uppercase()

    if (triggerChar == '/') {
      val commands = buildList {
        add(
          TagSuggestion(
            insertText = "",
            title = "/date",
            subtitle = if (isFrench) "Choisir la date (Calendrier)" else "Choose entry date (Calendar)",
            category = TagCategory.DATE,
            action = TagAction.PICK_DATE,
          )
        )
        add(
          TagSuggestion(
            insertText = "",
            title = "/time",
            subtitle = if (isFrench) "Choisir l'heure (Heures & Minutes)" else "Choose entry time (Hours & Min)",
            category = TagCategory.TIME,
            action = TagAction.PICK_TIME,
          )
        )
        add(
          TagSuggestion(
            insertText = "",
            title = "/effort",
            subtitle = if (isFrench) "Définir durée optionnelle (s, mn, h)" else "Set optional effort (s, mn, h)",
            category = TagCategory.EFFORT,
            action = TagAction.PICK_EFFORT,
          )
        )
        add(
          TagSuggestion(
            insertText = "/effort:30s ",
            title = "/effort:30s",
            subtitle = if (isFrench) "Durée rapide : 30 secondes" else "Quick effort: 30 seconds",
            category = TagCategory.EFFORT,
          )
        )
        add(
          TagSuggestion(
            insertText = "/effort:15mn ",
            title = "/effort:15mn",
            subtitle = if (isFrench) "Durée rapide : 15 minutes" else "Quick effort: 15 minutes",
            category = TagCategory.EFFORT,
          )
        )
        add(
          TagSuggestion(
            insertText = "/effort:1h ",
            title = "/effort:1h",
            subtitle = if (isFrench) "Durée rapide : 1 heure" else "Quick effort: 1 hour",
            category = TagCategory.EFFORT,
          )
        )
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
            insertText = "/status:DONE ",
            title = "/status:DONE",
            subtitle = if (isFrench) "Statut : Terminé" else "Status: Done",
            category = TagCategory.STATUS,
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
      }

      val filtered = if (query.isEmpty()) {
        commands
      } else {
        commands.filter {
          it.title.uppercase().contains(query) || it.subtitle.uppercase().contains(query)
        }
      }
      if (filtered.isEmpty()) return null
      return ActiveTagSuggestions('/', triggerIndex, filtered)
    }

    // '@' is STRICTLY for stored People, Departments, and Roles (no placeholder defaults!)
    val atPool = buildList {
      colleagues.forEach { person ->
        add(
          TagSuggestion(
            insertText = "@${person.mentionKey} ",
            title = person.name,
            subtitle = "${person.department} • ${person.rolesSummary}",
            category = TagCategory.PERSON,
          )
        )
      }
      customDepartments.forEach { dept ->
        val upperDept = dept.name.uppercase()
        add(
          TagSuggestion(
            insertText = "@department:$upperDept ",
            title = upperDept,
            subtitle = if (isFrench) "Département" else "Department",
            category = TagCategory.DEPARTMENT,
          )
        )
      }
      customRoles.forEach { role ->
        add(
          TagSuggestion(
            insertText = "@role:${role.name} ",
            title = role.name,
            subtitle = if (isFrench) "Rôle" else "Role",
            category = TagCategory.ROLE,
          )
        )
      }
    }

    if (atPool.isEmpty()) {
      return if (query.isEmpty()) {
        ActiveTagSuggestions(
          triggerChar = '@',
          triggerIndex = triggerIndex,
          items = listOf(
            TagSuggestion(
              insertText = "",
              title = if (isFrench) "Aucun contact, département ou rôle" else "No People, Departments, or Roles yet",
              subtitle = if (isFrench) "Ajoutez ou importez vos listes dans l'onglet Équipe." else "Add or import your real lists in the People tab.",
              category = TagCategory.EMPTY_HINT,
              action = TagAction.NOOP,
            )
          ),
        )
      } else {
        null
      }
    }

    val filtered = if (query.isEmpty()) {
      atPool
    } else {
      val cleanQuery = query
        .removePrefix("DEPARTMENT:")
        .removePrefix("DEPT:")
        .removePrefix("ROLE:")
        .trim()
      atPool
        .filter { item ->
          item.title.uppercase().contains(cleanQuery) ||
            item.subtitle.uppercase().contains(cleanQuery) ||
            item.insertText.uppercase().contains(query)
        }
        .sortedBy { item ->
          when {
            item.title.uppercase().startsWith(cleanQuery) -> 0
            item.title.uppercase().contains(cleanQuery) -> 1
            else -> 2
          }
        }
    }

    if (filtered.isEmpty()) return null
    return ActiveTagSuggestions(
      triggerChar = '@',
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

  fun parseDurationSeconds(raw: String): Long? {
    val clean = raw.trim().lowercase()
    if (clean.isEmpty()) return null
    if (clean == "0" || clean == "none" || clean == "aucun") return 0L
    val match = Regex("(\\d+(?:\\.\\d+)?)").find(clean) ?: return null
    val num = match.groupValues[1].toDoubleOrNull() ?: return null
    return when {
      "h" in clean -> (num * 3600.0).toLong().coerceIn(0L, 86400L)
      "mn" in clean || "min" in clean || clean.endsWith("m") -> (num * 60.0).toLong().coerceIn(0L, 86400L)
      "s" in clean -> num.toLong().coerceIn(0L, 86400L)
      else -> (num * 60.0).toLong().coerceIn(0L, 86400L)
    }
  }

  private fun inferDepartmentFromText(raw: String, knownDepartments: List<DepartmentItem>): String {
    val u = raw.uppercase()
    knownDepartments.firstOrNull { dept ->
      val dName = dept.name.trim().uppercase()
      dName.length >= 2 && u.contains(dName)
    }?.let { return it.name.uppercase() }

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
