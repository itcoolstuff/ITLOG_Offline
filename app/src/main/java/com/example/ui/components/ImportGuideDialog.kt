package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings

private data class GuideSection(
  val indexLabel: String,
  val title: String,
  val purpose: String,
  val formats: String,
  val example: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportGuideDialog(
  initialSection: Int = 0,
  onDismiss: () -> Unit,
) {
  val s = LocalAppStrings.current
  val isFrench = LocalAppLanguage.current == AppLanguage.FRENCH
  var selectedSection by remember { mutableIntStateOf(initialSection.coerceIn(0, 4)) }

  val sections = remember(isFrench) {
    if (isFrench) {
      listOf(
        GuideSection(
          indexLabel = "1. Anciens journaux",
          title = "1. Importer d'anciens journaux de travail",
          purpose = "Sert à importer vos tâches passées déjà saisies dans Word (.docx), Excel (.xlsx) ou un fichier texte (.txt) sans tout retaper à la main. Un écran de prévisualisation avec cases à cocher vous laisse valider avant l'ajout.",
          formats = "Word (.docx) ou Texte (.txt) : placez une date en titre, puis vos tâches ligne par ligne. Excel (.xlsx) : colonnes Date | Summary | Department | Issue | People | Effort.",
          example = """2026-12-01
• Remplacé routeur Showroom @department:SHOWROOM /real /effort:30mn
• Vérifié sauvegardes NAS @DIRECTION GENERALE /routine""",
        ),
        GuideSection(
          indexLabel = "2. Équipe + Rôles",
          title = "2. Importer Personnes + Rôles (.txt / .csv / .xlsx)",
          purpose = "Crée en une fois vos contacts, leurs départements et leurs rôles pour les auto-compléter avec @ dans le chat.",
          formats = "CSV / TXT ou Excel (.xlsx) avec colonnes : Name, Department, Roles (séparés par | ou ;), Notes.",
          example = """Name, Department, Roles, Notes
Boss Pharah, DIRECTION GENERALE, Directeur|Approver, Valide budgets IT
Ahmed Ali, SHOWROOM, Vendeur|Caisse, Comptoir principal""",
        ),
        GuideSection(
          indexLabel = "3. Départements",
          title = "3. Importer Départements (.txt / .csv / .xlsx)",
          purpose = "Ajoute uniquement la liste de vos départements sans créer de contacts, afin de pouvoir taper @direc → @department:DIRECTION GENERALE.",
          formats = "Un département par ligne, séparés par des virgules, ou colonne 1 dans Excel (.xlsx). Optionnel : colonne 2 = description.",
          example = """DIRECTION GENERALE, Direction centrale
FINANCE, Comptabilité & trésorerie
SHOWROOM
WAREHOUSE""",
        ),
        GuideSection(
          indexLabel = "4. Rôles seuls",
          title = "4. Importer Rôles seuls (.txt / .csv / .xlsx)",
          purpose = "Charge votre liste de rôles métier pour les assigner aux contacts ou les mentionner avec @role:...",
          formats = "Un rôle par ligne ou séparés par des virgules (.txt, .csv) ou colonne 1 dans Excel (.xlsx).",
          example = """Directeur Général
Responsable Finance
Technicien IT
Vendeur Showroom""",
        ),
        GuideSection(
          indexLabel = "5. ZIP / JSON",
          title = "5. Sauvegarde & Restauration complète (.zip / .json)",
          purpose = "Exporte toutes vos interventions, modèles, personnes, départements, rôles, paramètres ET photos compressées dans un fichier .zip portable (ou .json léger s'il n'y a aucune photo). Les anciens fichiers .json restent 100% compatibles.",
          formats = "Fusionner (Merge) ajoute uniquement les nouveaux éléments sans effacer l'appareil. Tout remplacer (Replace All) restaure une copie exacte.",
          example = "Paramètres → Sauvegarde ou OPS → Sauvegarde base et paramètres",
        ),
      )
    } else {
      listOf(
        GuideSection(
          indexLabel = "1. Work Logs",
          title = "1. Import Previous Work Logs",
          purpose = "Lets you bring past daily IT work from Word (.docx), Excel (.xlsx), or plain text (.txt) files straight into Phifa Log without retyping. A preview screen with checkboxes lets you review before saving.",
          formats = "Word (.docx) or Text (.txt): write a date heading followed by one task per line. Excel (.xlsx): columns Date | Summary | Department | Issue | People | Effort.",
          example = """2026-12-01
• Replaced showroom switch @department:SHOWROOM /real /effort:30mn
• Checked NAS backup @DIRECTION GENERALE /routine""",
        ),
        GuideSection(
          indexLabel = "2. People + Roles",
          title = "2. Import People + Roles (.txt / .csv / .xlsx)",
          purpose = "Bulk-loads your staff directory, their departments, and multiple roles so @ autocomplete finds them immediately.",
          formats = "CSV / TXT or Excel (.xlsx) columns: Name, Department, Roles (separated by | or ;), Notes.",
          example = """Name, Department, Roles, Notes
Boss Pharah, DIRECTION GENERALE, Director|Approver, Approves IT budgets
Ahmed Ali, SHOWROOM, Showroom Seller|POS, Main showroom counter""",
        ),
        GuideSection(
          indexLabel = "3. Departments",
          title = "3. Import Departments Only (.txt / .csv / .xlsx)",
          purpose = "Imports only your company departments so typing @direc immediately suggests @department:DIRECTION GENERALE.",
          formats = "One department per line, comma-separated, or Column 1 in Excel (.xlsx). Optional Column 2 = Description.",
          example = """DIRECTION GENERALE, Executive management
FINANCE, Accounting & treasury
SHOWROOM
WAREHOUSE""",
        ),
        GuideSection(
          indexLabel = "4. Roles Only",
          title = "4. Import Roles Only (.txt / .csv / .xlsx)",
          purpose = "Loads job titles/roles independently so you can assign multiple roles per person or tag @role:...",
          formats = "One role per line or comma-separated (.txt, .csv), or Column 1 in Excel (.xlsx).",
          example = """Director
Finance Officer
IT Technician
Showroom Seller""",
        ),
        GuideSection(
          indexLabel = "5. ZIP / JSON",
          title = "5. Full Database & Photos Backup (.zip / .json)",
          purpose = "Saves every work log, quick template, person, department, role, compressed photo attachment, and app settings into a compact .zip archive (or plain .json when no photos exist). Existing .json backups stay 100% compatible.",
          formats = "Merge New keeps existing records on this phone and adds missing ones. Replace All restores the exact vault snapshot.",
          example = "Settings → Database & Parameters Backup or OPS tab",
        ),
      )
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.howImportWorksBtn) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = if (isFrench) "Index rapide (touchez une section) :" else "Quick Index (tap a section):",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          sections.forEachIndexed { idx, sec ->
            AssistChip(
              onClick = { selectedSection = idx },
              label = {
                Text(
                  text = sec.indexLabel,
                  fontWeight = if (selectedSection == idx) FontWeight.Bold else FontWeight.Normal,
                )
              },
              modifier = Modifier.testTag("guide_index_$idx"),
            )
          }
        }

        sections.forEachIndexed { idx, sec ->
          val highlighted = selectedSection == idx
          Surface(
            color = if (highlighted) {
              MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
              MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
              width = if (highlighted) 1.5.dp else 1.dp,
              color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { selectedSection = idx },
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(sec.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
              Text(sec.purpose, style = MaterialTheme.typography.bodySmall)
              Text(
                text = sec.formats,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = sec.example,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(8.dp),
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("close_import_guide_button"),
      ) {
        Text(s.close)
      }
    },
  )
}
