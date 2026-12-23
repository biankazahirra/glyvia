package app.glyvia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import app.glyvia.data.EventEntity
import app.glyvia.domain.EventType
import app.glyvia.ui.theme.LocalGlyviaTokens
import app.glyvia.domain.eventType
import app.glyvia.domain.ketoneUnit

val EVENT_TAGS = listOf("Before meal", "After meal", "Bedtime", "Exercise", "Sick", "Symptoms")

@Composable
fun ContextScreen(
  state: GlyviaUiState,
  onLogEvent: (EventType, Double?, String?, List<String>, String?, Long, String?, Boolean) -> Unit,
  onEditEvent: (id: String, EventType, Double?, String?, List<String>, String?, Long, String?, Boolean) -> Unit,
  onVoidEvent: (String) -> Unit,
) {
  val now = rememberNow()
  val haptic = LocalHapticFeedback.current
  var type by rememberSaveable { mutableStateOf(EventType.CARBS) }
  var valueText by rememberSaveable { mutableStateOf("") }
  var noteText by rememberSaveable { mutableStateOf("") }
  var ketoneUnit by rememberSaveable { mutableStateOf("BLOOD") }
  var tags by rememberSaveable { mutableStateOf(setOf<String>()) }
  var linkReading by rememberSaveable { mutableStateOf(false) }
  var shared by rememberSaveable { mutableStateOf(false) }
  var error by rememberSaveable { mutableStateOf<String?>(null) }
  var savedMessage by rememberSaveable { mutableStateOf<String?>(null) }
  var editing by remember { mutableStateOf<EventEntity?>(null) }
  var voiding by remember { mutableStateOf<EventEntity?>(null) }

  LaunchedEffect(savedMessage) {
    if (savedMessage != null) {
      kotlinx.coroutines.delay(3000)
      savedMessage = null
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("Carbs & notes", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    Text(
      "Log carbs, ketones, a note or a lab HbA1c. Notes are only shared with your Viewer if you turn sharing on.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    ChipFlow {
      listOf(
        EventType.CARBS to "Carbs",
        EventType.KETONE to "Ketone",
        EventType.NOTE to "Note",
        EventType.HBA1C to "HbA1c",
      ).forEach { (eventType, label) ->
        FilterChip(
          selected = type == eventType,
          onClick = {
            type = eventType
            error = null
            valueText = ""
            tags = emptySet()
          },
          label = { Text(label) },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }
    }

    SectionCard(title = when (type) {
      EventType.CARBS -> "Carbs"
      EventType.KETONE -> "Ketones"
      EventType.NOTE -> "Note"
      EventType.HBA1C -> "Lab HbA1c"
    }) {
      when (type) {
        EventType.CARBS -> {
          OutlinedTextField(
            value = valueText,
            onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Carbs (g)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Text("Tags", style = MaterialTheme.typography.titleMedium)
          TagChips(selected = tags, onToggle = { tag ->
            tags = if (tag in tags) tags - tag else tags + tag
          })
        }
        EventType.KETONE -> {
          OutlinedTextField(
            value = valueText,
            onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Ketone level") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          ChipFlow {
            FilterChip(selected = ketoneUnit == "BLOOD", onClick = { ketoneUnit = "BLOOD" }, label = { Text("Blood") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = ketoneUnit == "URINE", onClick = { ketoneUnit = "URINE" }, label = { Text("Urine") }, modifier = Modifier.heightIn(min = 48.dp))
          }
          Text("Tags", style = MaterialTheme.typography.titleMedium)
          TagChips(selected = tags, onToggle = { tag -> tags = if (tag in tags) tags - tag else tags + tag })
        }
        EventType.NOTE -> {
          OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("Note") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        EventType.HBA1C -> {
          OutlinedTextField(
            value = valueText,
            onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("HbA1c (%)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      if (type != EventType.NOTE && type != EventType.HBA1C) {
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
          Text(state.latestEntry?.let { "Link to latest reading (${it.valueText()} mg/dL)" } ?: "No reading to link", style = MaterialTheme.typography.bodyMedium)
        }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.toggleable(value = shared, role = Role.Switch, onValueChange = { shared = it }),
      ) {
        Switch(checked = shared, onCheckedChange = null)
        Text("Share with Viewer", style = MaterialTheme.typography.bodyMedium)
      }
      Text(
        text = "Time: now (${formatClock(now)})",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      error?.let {
        Text(
          it,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
      }
      savedMessage?.let {
        Text(
          it,
          color = LocalGlyviaTokens.current.inRange,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
      }
      GlyviaButton(
        text = "Save ${type.name.lowercase().replaceFirstChar { it.uppercase() }}",
        onClick = {
          val parsed = valueText.toDoubleOrNull()
          val problem = when (type) {
            EventType.CARBS -> if (parsed == null || parsed <= 0.0 || parsed > 500.0) "Enter carbs between 1 and 500 g" else null
            EventType.KETONE -> if (parsed == null || parsed <= 0.0) "Enter a ketone level above 0" else null
            EventType.NOTE -> if (noteText.isBlank()) "Write a note first" else null
            EventType.HBA1C -> if (parsed == null || parsed < 3.0 || parsed > 20.0) "Enter HbA1c between 3 and 20%" else null
          }
          if (problem != null) {
            error = problem
          } else {
            error = null
            onLogEvent(
              type,
              when (type) {
                EventType.CARBS -> parsed
                EventType.KETONE -> parsed
                EventType.HBA1C -> parsed
                EventType.NOTE -> null
              },
              if (type == EventType.KETONE) ketoneUnit else if (type == EventType.HBA1C) "%" else if (type == EventType.CARBS) "g" else null,
              tags.toList(),
              if (type == EventType.NOTE) noteText.trim() else null,
              now,
              if (linkReading) state.latestEntry?.id else null,
              shared,
            )
            savedMessage = "Saved ${type.name.lowercase()}"
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            valueText = ""
            noteText = ""
            tags = emptySet()
            shared = false
            linkReading = false
          }
        },
        modifier = Modifier.fillMaxWidth(),
      )
    }

    SectionCard(title = "Recent entries") {
      val active = state.events.filter { it.voidedAt == null }
      if (active.isEmpty()) {
        Text("No carbs, ketones, notes or lab HbA1c logged yet.", style = MaterialTheme.typography.bodyMedium)
      } else {
        active.take(25).forEach { event ->
          EventRow(
            event = event,
            onEdit = { editing = event },
            onVoid = { voiding = event },
          )
        }
      }
    }
  }

  editing?.let { event ->
    EventEditDialog(
      event = event,
      onDismiss = { editing = null },
      onSave = { updated ->
        onEditEvent(
          event.id,
          updated.type,
          updated.value,
          updated.unit,
          updated.tags,
          updated.text,
          updated.occurredAt,
          updated.readingId,
          updated.shared,
        )
        editing = null
      },
    )
  }

  voiding?.let { event ->
    AlertDialog(
      onDismissRequest = { voiding = null },
      title = { Text("Cancel this entry?") },
      text = { Text("It'll be marked as cancelled and stay in your history. Nothing is deleted.") },
      confirmButton = {
        TextButton(onClick = {
          onVoidEvent(event.id)
          voiding = null
        }) { Text("Cancel entry") }
      },
      dismissButton = { TextButton(onClick = { voiding = null }) { Text("Keep entry") } },
    )
  }
}

@Composable
private fun TagChips(selected: Set<String>, onToggle: (String) -> Unit) {
  ChipFlow {
    EVENT_TAGS.forEach { tag ->
      FilterChip(
        selected = tag in selected,
        onClick = { onToggle(tag) },
        label = { Text(tag) },
        modifier = Modifier.heightIn(min = 48.dp),
      )
    }
  }
}

@Composable
private fun EventRow(event: EventEntity, onEdit: () -> Unit, onVoid: () -> Unit) {
  val type = event.eventType()
  val title = when (type) {
    EventType.CARBS -> "${formatNumber(event.value)} g carbs"
    EventType.KETONE -> "${formatNumber(event.value)} ${if (event.unit == "URINE") "urine" else "blood"} ketones"
    EventType.NOTE -> event.text ?: "Note"
    EventType.HBA1C -> "${formatNumber(event.value)}% HbA1c"
  }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    val meta = buildList {
      add(formatDateTime(event.occurredAt))
      if (event.tags.isNotBlank()) add(event.tags.split(",").joinToString(", "))
      if (event.shared) add("Shared")
      if (event.readingId != null) add("Linked reading")
    }.joinToString(" \u2022 ")
    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ChipFlow {
      TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
      TextButton(onClick = onVoid, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel entry") }
    }
    androidx.compose.material3.HorizontalDivider()
  }
}

private fun formatNumber(value: Double?): String {
  if (value == null) return "0"
  return if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
}

@Composable
private fun EventEditDialog(
  event: EventEntity,
  onDismiss: () -> Unit,
  onSave: (EventDraft) -> Unit,
) {
  var valueText by remember(event.id) { mutableStateOf(event.value?.let { formatNumber(it) } ?: "") }
  var noteText by remember(event.id) { mutableStateOf(event.text ?: "") }
  var tags by remember(event.id) { mutableStateOf(event.tags.split(",").filter { it.isNotBlank() }.toSet()) }
  var unit by remember(event.id) { mutableStateOf(event.unit ?: "BLOOD") }
  var timeNow by remember(event.id) { mutableStateOf(false) }
  var shared by remember(event.id) { mutableStateOf(event.shared) }
  val type = event.eventType()
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Edit ${type.name.lowercase()}") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        when (type) {
          EventType.CARBS -> {
            OutlinedTextField(value = valueText, onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Carbs (g)") }, singleLine = true)
            TagChips(selected = tags, onToggle = { tag -> tags = if (tag in tags) tags - tag else tags + tag })
          }
          EventType.KETONE -> {
            OutlinedTextField(value = valueText, onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Ketone level") }, singleLine = true)
            ChipFlow {
              FilterChip(selected = unit == "BLOOD", onClick = { unit = "BLOOD" }, label = { Text("Blood") })
              FilterChip(selected = unit == "URINE", onClick = { unit = "URINE" }, label = { Text("Urine") })
            }
            TagChips(selected = tags, onToggle = { tag -> tags = if (tag in tags) tags - tag else tags + tag })
          }
          EventType.NOTE -> OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("Note") }, minLines = 3)
          EventType.HBA1C -> OutlinedTextField(value = valueText, onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("HbA1c (%)") }, singleLine = true)
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.toggleable(value = timeNow, role = Role.Switch, onValueChange = { timeNow = it }),
        ) {
          Switch(checked = timeNow, onCheckedChange = null)
          Text(" Move time to now")
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.toggleable(value = shared, role = Role.Switch, onValueChange = { shared = it }),
        ) {
          Switch(checked = shared, onCheckedChange = null)
          Text(" Share with Viewer")
        }
        Text("Changes are saved in the history.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    },
    confirmButton = {
      TextButton(onClick = {
        val numeric = valueText.toDoubleOrNull()
        onSave(
          EventDraft(
            type = type,
            value = if (type == EventType.NOTE) null else numeric,
            unit = when (type) {
              EventType.KETONE -> unit
              EventType.CARBS -> "g"
              EventType.HBA1C -> "%"
              EventType.NOTE -> null
            },
            tags = tags.toList(),
            text = if (type == EventType.NOTE) noteText.trim() else null,
            occurredAt = if (timeNow) System.currentTimeMillis() else event.occurredAt,
            readingId = event.readingId,
            shared = shared,
          ),
        )
      }) { Text("Save changes") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Go back") } },
  )
}

private data class EventDraft(
  val type: EventType,
  val value: Double?,
  val unit: String?,
  val tags: List<String>,
  val text: String?,
  val occurredAt: Long,
  val readingId: String?,
  val shared: Boolean,
)


