package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.OrgImportPreview
import com.example.domain.TagParser
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.RoleItem
import com.example.model.UiState
import com.example.model.WorkLog
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberManufactured
import com.example.ui.theme.CrimsonEmergency

private enum class OrgTab {
  PEOPLE,
  DEPARTMENTS,
  ROLES,
  ;

  fun label(s: AppStrings): String = when (this) {
    PEOPLE -> s.tabPeople
    DEPARTMENTS -> s.tabDepartments
    ROLES -> s.tabRoles
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleScreen(
  colleaguesState: UiState<List<Colleague>>,
  departmentsState: UiState<List<DepartmentItem>>,
  rolesState: UiState<List<RoleItem>>,
  logsState: UiState<List<WorkLog>>,
  orgImportPreview: OrgImportPreview?,
  onSaveColleague: (id: String?, name: String, roles: List<String>, department: String, notes: String?) -> Unit,
  onDeleteColleague: (String) -> Unit,
  onSaveDepartment: (id: String?, name: String, description: String?) -> Unit,
  onDeleteDepartment: (String) -> Unit,
  onSaveRole: (id: String?, name: String, description: String?) -> Unit,
  onDeleteRole: (String) -> Unit,
  onParseOrgImportUri: (Uri, Boolean) -> Unit,
  onConfirmOrgImport: () -> Unit,
  onDismissOrgImport: () -> Unit,
) {
  val s = LocalAppStrings.current
  var activeTab by remember { mutableStateOf(OrgTab.PEOPLE) }
  var showPersonDialog by remember { mutableStateOf(false) }
  var editingPerson by remember { mutableStateOf<Colleague?>(null) }

  var showDeptDialog by remember { mutableStateOf(false) }
  var editingDept by remember { mutableStateOf<DepartmentItem?>(null) }

  var showRoleDialog by remember { mutableStateOf(false) }
  var editingRole by remember { mutableStateOf<RoleItem?>(null) }

  var importRolesOnly by remember { mutableStateOf(false) }

  val logs = (logsState as? UiState.Success)?.data ?: emptyList()
  val people = (colleaguesState as? UiState.Success)?.data ?: emptyList()
  val departments = (departmentsState as? UiState.Success)?.data ?: emptyList()
  val roles = (rolesState as? UiState.Success)?.data ?: emptyList()

  val orgPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      onParseOrgImportUri(uri, importRolesOnly)
    }
  }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 760.dp)
        .fillMaxSize(),
    ) {
      // Sub-tab Segmented Bar
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          OrgTab.entries.forEachIndexed { index, tab ->
            SegmentedButton(
              selected = activeTab == tab,
              onClick = { activeTab = tab },
              shape = SegmentedButtonDefaults.itemShape(index = index, count = OrgTab.entries.size),
            ) {
              Text(tab.label(s))
            }
          }
        }
      }

      when (activeTab) {
        OrgTab.PEOPLE -> {
          when (colleaguesState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
            is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
              Text(colleaguesState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
              val savedKeys = remember(people) {
                people.flatMap { listOf(it.mentionKey.uppercase(), it.name.uppercase()) }.toSet()
              }
              val unlinkedMentions = remember(logs, savedKeys) {
                logs.flatMap { it.peopleTags }
                  .map { it.trim() }
                  .filter { it.isNotEmpty() && it.uppercase() !in savedKeys }
                  .distinctBy { it.uppercase() }
              }

              LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                item {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = s.peopleIntro,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                      onClick = {
                        importRolesOnly = false
                        orgPickerLauncher.launch(
                          arrayOf(
                            "text/plain",
                            "text/csv",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "*/*",
                          )
                        )
                      },
                      modifier = Modifier.testTag("import_org_from_people_btn"),
                    ) {
                      Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(s.importTxtExcelBtn)
                    }
                  }
                }

                if (unlinkedMentions.isNotEmpty()) {
                  item {
                    Card(
                      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Text(
                          text = s.detectedMentionsTitle,
                          style = MaterialTheme.typography.titleSmall,
                          color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        unlinkedMentions.forEach { mention ->
                          Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                          ) {
                            Text(
                              text = "@$mention",
                              style = MaterialTheme.typography.labelLarge,
                              color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            TextButton(
                              onClick = {
                                editingPerson = Colleague(
                                  name = mention,
                                  mentionKey = mention.uppercase(),
                                  role = "Manager",
                                  roles = listOf("Manager"),
                                  department = "GENERAL",
                                )
                                showPersonDialog = true
                              },
                            ) {
                              Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                              Spacer(Modifier.width(4.dp))
                              Text(s.linkDeptRolesBtn)
                            }
                          }
                        }
                      }
                    }
                  }
                }

                if (people.isEmpty()) {
                  item {
                    EmptyOrgCard(
                      icon = Icons.Filled.Badge,
                      title = s.noPeopleTitle,
                      subtitle = s.noPeopleSubtitle,
                    )
                  }
                } else {
                  items(people, key = { it.id }) { person ->
                    val personLogs = remember(logs, person) {
                      logs.filter { log ->
                        log.peopleTags.any {
                          it.equals(person.name, ignoreCase = true) ||
                            it.equals(person.mentionKey, ignoreCase = true)
                        }
                      }
                    }
                    val realCount = personLogs.count { it.issueTypeEnum == IssueType.REAL_EMERGENCY }
                    val mfgCount = personLogs.count { it.issueTypeEnum == IssueType.MANUFACTURED_EMERGENCY }

                    Card(
                      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                      modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                          editingPerson = person
                          showPersonDialog = true
                        }
                        .testTag("person_card_${person.id}"),
                    ) {
                      Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                      ) {
                        Surface(
                          color = MaterialTheme.colorScheme.primaryContainer,
                          shape = CircleShape,
                          modifier = Modifier.size(44.dp),
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Text(
                              text = person.name.take(2).uppercase(),
                              style = MaterialTheme.typography.titleSmall,
                              color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                          }
                        }
                        Column(
                          modifier = Modifier.weight(1f),
                          verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                          Text(person.name, style = MaterialTheme.typography.titleMedium)
                          FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                          ) {
                            Surface(
                              color = MaterialTheme.colorScheme.primaryContainer,
                              shape = RoundedCornerShape(6.dp),
                            ) {
                              Text(
                                text = person.department,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                              )
                            }
                            person.effectiveRoles.forEach { roleName ->
                              Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp),
                              ) {
                                Text(
                                  text = roleName,
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                              }
                            }
                          }
                          Text(
                            text = "@${person.mentionKey}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                          )
                        }
                        Column(
                          horizontalAlignment = Alignment.End,
                          verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                          Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp),
                          ) {
                            Text(
                              text = "${personLogs.size} logs",
                              style = MaterialTheme.typography.labelMedium,
                              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                          }
                          if (realCount > 0 || mfgCount > 0) {
                            Text(
                              text = "${realCount}R / ${mfgCount}M",
                              style = MaterialTheme.typography.labelSmall,
                              color = if (mfgCount > realCount) AmberManufactured else CrimsonEmergency,
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        OrgTab.DEPARTMENTS -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item {
              Text(
                text = s.deptsIntro,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (departments.isEmpty()) {
              item {
                EmptyOrgCard(
                  icon = Icons.Filled.Apartment,
                  title = s.noDeptsTitle,
                  subtitle = s.noDeptsSubtitle,
                )
              }
            } else {
              items(departments, key = { it.id }) { dept ->
                val linkedPeople = people.count { it.department.equals(dept.name, ignoreCase = true) }
                val linkedLogs = logs.count { it.department.equals(dept.name, ignoreCase = true) }
                Card(
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      editingDept = dept
                      showDeptDialog = true
                    },
                ) {
                  Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(dept.name, style = MaterialTheme.typography.titleMedium)
                      if (!dept.description.isNullOrBlank()) {
                        Text(
                          text = dept.description,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    Text(
                      text = "$linkedPeople • $linkedLogs logs",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
        }

        OrgTab.ROLES -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = s.rolesIntro,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                  onClick = {
                    importRolesOnly = true
                    orgPickerLauncher.launch(arrayOf("text/plain", "text/csv", "*/*"))
                  },
                  modifier = Modifier.testTag("import_roles_txt_btn"),
                ) {
                  Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(s.importRolesTxtBtn)
                }
              }
            }
            if (roles.isEmpty()) {
              item {
                EmptyOrgCard(
                  icon = Icons.Filled.WorkOutline,
                  title = s.noRolesTitle,
                  subtitle = s.noRolesSubtitle,
                )
              }
            } else {
              items(roles, key = { it.id }) { roleItem ->
                val linkedPeople = people.count { p ->
                  p.effectiveRoles.any { it.equals(roleItem.name, ignoreCase = true) }
                }
                Card(
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      editingRole = roleItem
                      showRoleDialog = true
                    },
                ) {
                  Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(roleItem.name, style = MaterialTheme.typography.titleMedium)
                      if (!roleItem.description.isNullOrBlank()) {
                        Text(
                          text = roleItem.description,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    Text(
                      text = "$linkedPeople assigned",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    FloatingActionButton(
      onClick = {
        when (activeTab) {
          OrgTab.PEOPLE -> {
            editingPerson = null
            showPersonDialog = true
          }
          OrgTab.DEPARTMENTS -> {
            editingDept = null
            showDeptDialog = true
          }
          OrgTab.ROLES -> {
            editingRole = null
            showRoleDialog = true
          }
        }
      },
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(18.dp)
        .testTag("add_org_fab"),
    ) {
      Icon(Icons.Filled.Add, contentDescription = activeTab.label(s))
    }
  }

  if (showPersonDialog) {
    ColleagueEditorDialog(
      initial = editingPerson,
      customDepartments = departments,
      customRoles = roles,
      onDismiss = { showPersonDialog = false },
      onSave = { name, selectedRoles, dept, notes ->
        val existingId = editingPerson?.id?.takeIf { it.isNotBlank() }
        onSaveColleague(existingId, name, selectedRoles, dept, notes)
        showPersonDialog = false
      },
      onDelete = editingPerson?.id?.takeIf { it.isNotBlank() }?.let { pid ->
        {
          onDeleteColleague(pid)
          showPersonDialog = false
        }
      },
    )
  }

  if (showDeptDialog) {
    SimpleOrgItemDialog(
      title = if (editingDept == null) s.addDeptTitle else s.editDeptTitle,
      label = s.departmentLabel,
      initialName = editingDept?.name ?: "",
      initialDescription = editingDept?.description ?: "",
      uppercaseName = true,
      onDismiss = { showDeptDialog = false },
      onSave = { name, desc ->
        onSaveDepartment(editingDept?.id, name, desc)
        showDeptDialog = false
      },
      onDelete = editingDept?.id?.let { id ->
        {
          onDeleteDepartment(id)
          showDeptDialog = false
        }
      },
    )
  }

  if (showRoleDialog) {
    SimpleOrgItemDialog(
      title = if (editingRole == null) s.addRoleTitle else s.editRoleTitle,
      label = s.tabRoles,
      initialName = editingRole?.name ?: "",
      initialDescription = editingRole?.description ?: "",
      uppercaseName = false,
      onDismiss = { showRoleDialog = false },
      onSave = { name, desc ->
        onSaveRole(editingRole?.id, name, desc)
        showRoleDialog = false
      },
      onDelete = editingRole?.id?.let { id ->
        {
          onDeleteRole(id)
          showRoleDialog = false
        }
      },
    )
  }

  if (orgImportPreview != null) {
    OrgImportReviewDialog(
      preview = orgImportPreview,
      onConfirm = onConfirmOrgImport,
      onDismiss = onDismissOrgImport,
    )
  }
}

@Composable
private fun EmptyOrgCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColleagueEditorDialog(
  initial: Colleague?,
  customDepartments: List<DepartmentItem>,
  customRoles: List<RoleItem>,
  onDismiss: () -> Unit,
  onSave: (name: String, roles: List<String>, department: String, notes: String?) -> Unit,
  onDelete: (() -> Unit)?,
) {
  val s = LocalAppStrings.current
  val allDepartments = remember(customDepartments) {
    (customDepartments.map { it.name.uppercase() } + TagParser.DEFAULT_DEPARTMENTS).distinct()
  }
  val allRoles = remember(customRoles) {
    (customRoles.map { it.name } + TagParser.DEFAULT_ROLES).distinct()
  }

  var name by remember { mutableStateOf(initial?.name ?: "") }
  var selectedRoles by remember {
    mutableStateOf(initial?.effectiveRoles?.toSet()?.takeIf { it.isNotEmpty() } ?: setOf("Manager"))
  }
  var extraRoleInput by remember { mutableStateOf("") }
  var department by remember { mutableStateOf(initial?.department ?: "MANAGEMENT") }
  var notes by remember { mutableStateOf(initial?.notes ?: "") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial?.id.isNullOrBlank()) s.addPersonTitle else s.editPersonTitle) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Name (e.g. Boss Pharah)") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("person_name_input"),
        )
        Text(s.departmentLabel, style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
          value = department,
          onValueChange = { department = it.uppercase() },
          label = { Text(s.departmentLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          allDepartments.take(8).forEach { d ->
            FilterChip(
              selected = department == d,
              onClick = { department = d },
              label = { Text(d, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        Text(s.rolesSelectMultiple, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          allRoles.forEach { r ->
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
          value = extraRoleInput,
          onValueChange = { extraRoleInput = it },
          label = { Text(s.customRoleOptional) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        if (onDelete != null) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          ) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.removePersonBtn)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val extras = extraRoleInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
          val finalRoles = (selectedRoles + extras).toList()
          onSave(name, finalRoles, department, notes)
        },
        enabled = name.isNotBlank(),
        modifier = Modifier.testTag("save_person_button"),
      ) {
        Text(s.save)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(s.cancel) }
    },
  )
}

@Composable
private fun SimpleOrgItemDialog(
  title: String,
  label: String,
  initialName: String,
  initialDescription: String,
  uppercaseName: Boolean,
  onDismiss: () -> Unit,
  onSave: (name: String, description: String?) -> Unit,
  onDelete: (() -> Unit)?,
) {
  val s = LocalAppStrings.current
  var name by remember { mutableStateOf(initialName) }
  var description by remember { mutableStateOf(initialDescription) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = if (uppercaseName) it.uppercase() else it },
          label = { Text(label) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        if (onDelete != null) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          ) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.delete)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name, description.takeIf { it.isNotBlank() }) },
        enabled = name.isNotBlank(),
      ) {
        Text(s.save)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(s.cancel) }
    },
  )
}

@Composable
fun OrgImportReviewDialog(
  preview: OrgImportPreview,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalAppStrings.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${s.tabPeople} / ${s.tabRoles} (${preview.sourceFormat})") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .height(300.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "${preview.people.size} ${s.tabPeople} • ${preview.roles.size} ${s.tabRoles} • ${preview.departments.size} ${s.tabDepartments}",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        if (preview.departments.isNotEmpty()) {
          Text(
            text = "${s.tabDepartments}: ${preview.departments.joinToString(", ") { it.name }}",
            style = MaterialTheme.typography.bodySmall,
          )
        }
        if (preview.roles.isNotEmpty()) {
          Text(
            text = "${s.tabRoles}: ${preview.roles.joinToString(", ") { it.name }}",
            style = MaterialTheme.typography.bodySmall,
          )
        }
        if (preview.people.isNotEmpty()) {
          Text("${s.tabPeople}:", style = MaterialTheme.typography.labelLarge)
          preview.people.take(25).forEach { p ->
            Text(
              text = "• ${p.name} → ${p.department} (${p.rolesSummary})",
              style = MaterialTheme.typography.bodySmall,
            )
          }
          if (preview.people.size > 25) {
            Text(
              text = "+${preview.people.size - 25}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onConfirm, modifier = Modifier.testTag("confirm_org_import_btn")) {
        Text(s.importAllBtn)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(s.cancel) }
    },
  )
}
