package app.glyvia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.glyvia.data.PenEntity
import app.glyvia.domain.DosePurpose
import app.glyvia.domain.DoseRecord
import app.glyvia.domain.DoseWarnings
import app.glyvia.domain.PenKind
import app.glyvia.domain.toKind
import app.glyvia.ui.theme.LocalGlyviaTokens

@Composable
fun InsulinScreen(
  state: GlyviaUiState,
  onLogDose: (penId: String, units: Double, purpose: DosePurpose, takenAt: Long, readingId: String?) -> Unit,
  onEditDose: (id: String, penId: String, units: Double, purpose: DosePurpose, takenAt: Long, readingId: String?) -> Unit,
  onVoidDose: (String) -> Unit,
  onSetActiveBasal: (String) -> Unit,
  onArchivePen: (String) -> Unit,
  onUpdatePreset: (id: String, name: String, step: Double) -> Unit,
) {
  val tokens = LocalGlyviaTokens.current
  val haptic = LocalHapticFeedback.current
  val now = rememberNow()
  val activePens = state.activePens
  var selectedPenId by rememberSaveable { mutableStateOf<String?>(null) }
  var units by rememberSaveable { mutableStateOf(0.0) }
  var purpose by rememberSaveable { mutableStateOf(DosePurpose.MEAL) }
  var linkReading by rememberSaveable { mutableStateOf(false) }
  var pendingDuplicate by remember { mutableStateOf<Pair<PenEntity, DosePurpose>?>(null) }
  var lastSaved by rememberSaveable { mutableStateOf<String?>(null) }
  var editingDose by remember { mutableStateOf<DoseRecord?>(null) }
  var voidingDose by remember { mutableStateOf<DoseRecord?>(null) }
  var editingPen by remember { mutableStateOf<PenEntity?>(null) }

  LaunchedEffect(lastSaved) {
    if (lastSaved != null) {
      kotlinx.coroutines.delay(3000)
      lastSaved = null
    }
  }

  val selectedPen = activePens.firstOrNull { it.id == selectedPenId }
  val selectedKind = selectedPen?.toKind()

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("Log insulin", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    Text(
      text = "Pick a pen, set the units and save. You can edit or cancel a dose later.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    SectionCard(title = "1. Pick a pen") {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        activePens.forEach { pen ->
          val kind = pen.toKind()
          val selected = pen.id == selectedPenId
          val accent = if (kind == PenKind.BASAL) tokens.basal else tokens.bolus
          Surface(
            selected = selected,
            onClick = {
              selectedPenId = pen.id
              units = 0.0
              purpose = if (kind == PenKind.BASAL) DosePurpose.BASAL else DosePurpose.MEAL
            },
            shape = RoundedCornerShape(16.dp),
            color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
            border = if (selected) androidx.compose.foundation.BorderStroke(1.5.dp, accent) else null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(pen.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  PenKindLabel(kind)
                  if (kind == PenKind.BASAL && pen.active) {
                    Text("Active basal", style = MaterialTheme.typography.labelMedium, color = accent, fontWeight = FontWeight.Bold)
                  }
                }
                if (pen.discontinuedAt != null) {
                  Text("Not used after 2026. Keep it for your history or archive it.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
              RadioButton(selected = selected, onClick = null)
            }
          }
        }
      }
    }

    if (selectedPen != null && selectedKind != null) {
      SectionCard(title = "2. Units") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = { units = (units - selectedPen.step).coerceAtLeast(0.0) },
            modifier = Modifier.heightIn(min = 56.dp),
            shape = RoundedCornerShape(50),
            enabled = units > 0.0,
          ) { Text("\u2212", style = MaterialTheme.typography.titleLarge) }
          Text(
            text = "${formatUnits(units)} U",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(
            onClick = { units += selectedPen.step },
            modifier = Modifier.heightIn(min = 56.dp),
            shape = RoundedCornerShape(50),
            enabled = units < 200.0,
          ) { Text("+", style = MaterialTheme.typography.titleLarge) }
        }
        Text(
          text = "Each tap adds ${formatUnits(selectedPen.step)} U. Priming units aren't logged here.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (selectedKind == PenKind.BOLUS) {
        SectionCard(title = "3. Purpose") {
          ChipFlow {
            listOf(DosePurpose.MEAL to "Meal", DosePurpose.CORRECTION to "Correction", DosePurpose.BOTH to "Both").forEach { (value, label) ->
              FilterChip(
                selected = purpose == value,
                onClick = { purpose = value },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.toggleable(
              value = linkReading,
              enabled = state.latestEntry != null,
              role = Role.Switch,
              onValueChange = { linkReading = it },
            ),
          ) {
            Switch(checked = linkReading, onCheckedChange = null, enabled = state.latestEntry != null)
            Text(
              text = state.latestEntry?.let { "Link to latest reading (${it.valueText()} mg/dL)" } ?: "No reading to link",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
      }

      SectionCard(title = "4. Save") {
        Text(
          text = "Time: now (${formatClock(now)}). You can edit or cancel it later. It stays in your history.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GlyviaButton(
          text = if (units <= 0.0) "Add units first" else "Save ${formatUnits(units)} U \u2022 ${selectedPen.name}",
          onClick = {
            val savedUnits = units
            val savedPenName = selectedPen.name
            val message = DoseWarnings.duplicateWarning(selectedKind, now, state.doses)
            if (message != null) {
              pendingDuplicate = selectedPen to purpose
            } else {
              persistDose(
                pen = selectedPen,
                kind = selectedKind,
                units = savedUnits,
                purpose = purpose,
                takenAt = now,
                readingId = if (linkReading) state.latestEntry?.id else null,
                onLogDose = onLogDose,
                onDone = {
                  units = 0.0
                  linkReading = false
                  lastSaved = "Saved ${formatUnits(savedUnits)} U $savedPenName"
                  haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                },
              )
            }
          },
          enabled = units > 0.0,
          modifier = Modifier.fillMaxWidth(),
        )
        lastSaved?.let { message ->
          Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.inRange,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
          )
        }
        if (selectedKind == PenKind.BASAL) {
          Text(
            text = "Once your basal dose is logged today, today's basal reminder turns off.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      pendingDuplicate?.let { (pen, pendingPurpose) ->
        val kind = pen.toKind()
        val warning = DoseWarnings.duplicateWarning(kind, now, state.doses) ?: ""
        AlertDialog(
          onDismissRequest = { pendingDuplicate = null },
          title = { Text("Possible duplicate dose") },
          text = { Text("$warning Save it only if it's a separate dose.") },
          confirmButton = {
            TextButton(onClick = {
              pendingDuplicate = null
              val savedUnits = units
              persistDose(
                pen = pen,
                kind = kind,
                units = savedUnits,
                purpose = pendingPurpose,
                takenAt = now,
                readingId = if (linkReading) state.latestEntry?.id else null,
                onLogDose = onLogDose,
                onDone = {
                  units = 0.0
                  linkReading = false
                  lastSaved = "Saved ${formatUnits(savedUnits)} U ${pen.name}"
                  haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                },
              )
            }) { Text("Save anyway") }
          },
          dismissButton = { TextButton(onClick = { pendingDuplicate = null }) { Text("Go back") } },
        )
      }
    }

    SectionCard(title = "Your pens") {
      state.pens.filter { it.archivedAt == null }.forEach { pen ->
        val kind = pen.toKind()
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PenKindLabel(kind)
            Text(pen.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (kind == PenKind.BASAL && pen.active) {
              StatusPill("Active", LocalGlyviaTokens.current.basal)
            }
          }
          Text(
            text = "Each tap adds ${formatUnits(pen.step)} U" + (if (pen.discontinuedAt != null) " \u2022 not used after 2026" else ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          ChipFlow {
            TextButton(onClick = { editingPen = pen }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
            if (kind == PenKind.BASAL && !pen.active && pen.archivedAt == null) {
              TextButton(onClick = { onSetActiveBasal(pen.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Use as active basal") }
            }
            if (!pen.active) {
              TextButton(onClick = { onArchivePen(pen.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Archive") }
            }
          }
        }
        if (pen.id != state.pens.filter { it.archivedAt == null }.lastOrNull()?.id) {
          androidx.compose.material3.HorizontalDivider()
        }
      }
      Text(
        text = "The switch date is saved. Archived pens stay in your history and won't appear when logging new doses.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    SectionCard(title = "Recent doses") {
      val active = state.doses.filter { !it.voided }
      if (active.isEmpty()) {
        Text("No insulin logged yet.", style = MaterialTheme.typography.bodyMedium)
      } else {
        active.take(20).forEach { dose ->
          DoseRow(
            dose = dose,
            penName = state.penName(dose.penId),
            onEdit = { editingDose = dose },
            onVoid = { voidingDose = dose },
          )
        }
      }
    }
  }

  editingPen?.let { pen ->
    PenPresetDialog(
      pen = pen,
      onDismiss = { editingPen = null },
      onSave = { name, step ->
        onUpdatePreset(pen.id, name, step)
        editingPen = null
      },
    )
  }

  editingDose?.let { dose ->
    val pen = state.pens.firstOrNull { it.id == dose.penId } ?: state.pens.first()
    val step = pen.step
    var editUnits by remember(dose.id) { mutableStateOf(dose.units) }
    var editPurpose by remember(dose.id) { mutableStateOf(dose.purpose) }
    var editTimeNow by remember(dose.id) { mutableStateOf(false) }
    var editLink by remember(dose.id) { mutableStateOf(dose.readingId != null) }
    AlertDialog(
      onDismissRequest = { editingDose = null },
      title = { Text("Edit dose") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("${pen.name} \u2022 taken ${formatDateTime(dose.takenAt)}", style = MaterialTheme.typography.bodyMedium)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { editUnits = (editUnits - step).coerceAtLeast(0.0) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("\u2212") }
            Text("${formatUnits(editUnits)} U", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { editUnits += step }, modifier = Modifier.heightIn(min = 48.dp)) { Text("+") }
          }
          if (dose.penKind == PenKind.BOLUS) {
            ChipFlow {
              listOf(DosePurpose.MEAL to "Meal", DosePurpose.CORRECTION to "Correction", DosePurpose.BOTH to "Both").forEach { (value, label) ->
                FilterChip(selected = editPurpose == value, onClick = { editPurpose = value }, label = { Text(label) })
              }
            }
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.toggleable(value = editTimeNow, role = Role.Switch, onValueChange = { editTimeNow = it }),
          ) {
            Switch(checked = editTimeNow, onCheckedChange = null)
            Text(" Move time to now")
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.toggleable(
              value = editLink,
              enabled = state.latestEntry != null,
              role = Role.Switch,
              onValueChange = { editLink = it },
            ),
          ) {
            Switch(checked = editLink, onCheckedChange = null, enabled = state.latestEntry != null)
            Text(" Link latest reading")
          }
          Text(
            text = "Changes are saved in the history. Cancelling a dose doesn't delete it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            onEditDose(
              dose.id,
              dose.penId,
              editUnits,
              if (dose.penKind == PenKind.BASAL) DosePurpose.BASAL else editPurpose,
              if (editTimeNow) System.currentTimeMillis() else dose.takenAt,
              if (editLink) state.latestEntry?.id else null,
            )
            editingDose = null
          },
          enabled = editUnits > 0.0,
        ) { Text("Save changes") }
      },
      dismissButton = { TextButton(onClick = { editingDose = null }) { Text("Go back") } },
    )
  }

  voidingDose?.let { dose ->
    AlertDialog(
      onDismissRequest = { voidingDose = null },
      title = { Text("Cancel this dose?") },
      text = { Text("It'll be marked as cancelled and stay in your history. Nothing is deleted.") },
      confirmButton = {
        TextButton(onClick = {
          onVoidDose(dose.id)
          voidingDose = null
        }) { Text("Cancel dose") }
      },
      dismissButton = { TextButton(onClick = { voidingDose = null }) { Text("Keep dose") } },
    )
  }
}

private fun persistDose(
  pen: PenEntity,
  kind: PenKind,
  units: Double,
  purpose: DosePurpose,
  takenAt: Long,
  readingId: String?,
  onLogDose: (String, Double, DosePurpose, Long, String?) -> Unit,
  onDone: () -> Unit,
) {
  onLogDose(pen.id, units, if (kind == PenKind.BASAL) DosePurpose.BASAL else purpose, takenAt, readingId)
  onDone()
}

@Composable
private fun DoseRow(
  dose: DoseRecord,
  penName: String,
  onEdit: () -> Unit,
  onVoid: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      PenKindLabel(dose.penKind)
      Text(penName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
      Text("${formatUnits(dose.units)} U", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
    }
    Text(
      text = "${formatDateTime(dose.takenAt)} \u2022 ${dose.purpose.let { p -> when (p) { DosePurpose.MEAL -> "Meal"; DosePurpose.CORRECTION -> "Correction"; DosePurpose.BOTH -> "Meal + correction"; DosePurpose.BASAL -> "Basal" } }}" +
        (if (dose.readingId != null) " \u2022 linked reading" else ""),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
      TextButton(onClick = onVoid, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel dose") }
    }
    androidx.compose.material3.HorizontalDivider()
  }
}

@Composable
private fun PenPresetDialog(
  pen: PenEntity,
  onDismiss: () -> Unit,
  onSave: (String, Double) -> Unit,
) {
  var name by remember(pen.id) { mutableStateOf(pen.name) }
  var step by remember(pen.id) { mutableStateOf(pen.step) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Edit pen") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Pen name") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        Text("Each tap adds", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = step == 1.0, onClick = { step = 1.0 }, label = { Text("1 U") })
          FilterChip(selected = step == 0.5, onClick = { step = 0.5 }, label = { Text("0.5 U") })
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onSave(name, step) }, enabled = name.isNotBlank()) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}


