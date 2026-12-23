package app.glyvia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.glyvia.domain.DoseRecord
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.PenKind
import app.glyvia.domain.targetAt
import app.glyvia.ui.theme.HeaderHigh
import app.glyvia.ui.theme.HeaderInRange
import app.glyvia.ui.theme.HeaderLow
import app.glyvia.ui.theme.LocalGlyviaTokens
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
  state: GlyviaUiState,
  onConnectMeter: () -> Unit,
  onReminders: () -> Unit,
  onCloud: () -> Unit,
  onLogInsulin: () -> Unit,
  onAddContext: () -> Unit,
  onReopenLowFlow: () -> Unit,
  onAddManualReading: (Int) -> Unit,
) {
  val tokens = LocalGlyviaTokens.current
  val now = rememberNow()
  var showManualDialog by rememberSaveable { mutableStateOf(false) }
  val latest = state.latestEntry

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Glyvia",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.ExtraBold,
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = onReminders, modifier = Modifier.heightIn(min = 52.dp)) { Text("Reminders") }
        TextButton(onClick = onConnectMeter, modifier = Modifier.heightIn(min = 52.dp)) { Text("Meter") }
        TextButton(onClick = onCloud, modifier = Modifier.heightIn(min = 52.dp)) { Text("Cloud") }
      }
      if (!state.paired) {
        Text(
          text = "Meter not paired. Readings can still be added manually and marked Manual.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (latest == null) {
      EmptyState(
        title = "No readings yet",
        body = "Not logged. No meter readings or manual readings are stored on this device. Connect the meter or add a manual glucose value.",
        modifier = Modifier.padding(horizontal = 16.dp),
      )
      Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        GlyviaButton("Connect meter", onConnectMeter, Modifier.fillMaxWidth())
        GlyviaButton(
          text = "Add manual reading",
          onClick = { showManualDialog = true },
          modifier = Modifier.fillMaxWidth(),
          containerColor = MaterialTheme.colorScheme.secondary,
          contentColor = MaterialTheme.colorScheme.onSecondary,
        )
      }
    } else {
      val target = remember(latest.id, state.targets, latest.measuredAt) {
        state.targets.targetAt(latest.measuredAt)
      }
      GlucoseHeader(
        entry = latest,
        targetLow = target?.low ?: 80,
        targetHigh = target?.high ?: 180,
        target = target,
        nowMillis = now,
      )
      Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (latest.isLow) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = HeaderLow,
            contentColor = Color.White,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Low glucose", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
              Text("Take ${app.glyvia.domain.LowFlowRules.FAST_CARBS_GRAMS} g fast carbs and recheck in 15 minutes.", style = MaterialTheme.typography.bodyLarge)
              Button(
                onClick = onReopenLowFlow,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = HeaderLow),
              ) {
                Text("Open low glucose steps", fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          DoseSummaryCard(
            title = "Last basal",
            dose = state.lastBasalDose,
            penName = state.lastBasalDose?.let { state.penName(it.penId) } ?: state.activeBasalPen?.name,
            kind = PenKind.BASAL,
            modifier = Modifier.weight(1f),
          )
          DoseSummaryCard(
            title = "Last bolus",
            dose = state.lastBolusDose,
            penName = state.lastBolusDose?.let { state.penName(it.penId) },
            kind = PenKind.BOLUS,
            modifier = Modifier.weight(1f),
          )
        }

        SectionCard(title = "Next actions") {
          GlyviaButton("Log insulin", onLogInsulin, Modifier.fillMaxWidth())
          OutlinedActionButton("Add manual glucose", onClick = { showManualDialog = true })
          OutlinedActionButton("Add carbs, ketone or note", onClick = onAddContext)
          OutlinedActionButton("Connect meter / sync", onClick = onConnectMeter)
        }

        if (state.lowFlow == null && !latest.isLow && latest.isControl) {
          Text("Control solution records are excluded from statistics and alerts.", style = MaterialTheme.typography.bodySmall)
        }

        Text(
          text = "Missing records mean not logged, not that nothing was taken. Fingerstick data cannot detect lows between checks or during sleep.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }

  if (showManualDialog) {
    ManualReadingDialog(
      onDismiss = { showManualDialog = false },
      onSave = { value ->
        onAddManualReading(value)
        showManualDialog = false
      },
    )
  }
}

@Composable
fun GlucoseHeader(
  entry: GlucoseEntry,
  targetLow: Int,
  targetHigh: Int,
  target: app.glyvia.domain.TargetSlot?,
  nowMillis: Long,
) {
  val tokens = LocalGlyviaTokens.current
  val status = entry.statusLabel(target)
  val background = when (status) {
    "Low" -> HeaderLow
    "High", "Above target", "Below target" -> HeaderHigh
    else -> HeaderInRange
  }
  val foreground = Color.White
  val value = entry.valueText()

  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = background,
    contentColor = foreground,
    shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Latest glucose", style = MaterialTheme.typography.titleMedium, color = foreground)
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.22f), contentColor = foreground) {
          Text(
            text = if (entry.isManual) "Manual" else "Meter",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(
          text = value,
          style = MaterialTheme.typography.displayLarge,
          fontWeight = FontWeight.ExtraBold,
        )
        Text(
          text = "mg/dL",
          style = MaterialTheme.typography.titleMedium,
          color = foreground,
        )
      }
      Text(
        text = "$status \u2022 Target $targetLow\u2013$targetHigh mg/dL",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      RangeBar(
        value = entry.mgDl ?: if (entry.isLow) 55 else 270,
        status = entry.status,
        target = target,
      )
      Text(
        text = "${formatClock(entry.measuredAt)} \u2022 ${formatAge(entry.measuredAt, nowMillis)} \u2022 ${entry.sourceLabel}",
        style = MaterialTheme.typography.bodyMedium,
        color = foreground.copy(alpha = 0.95f),
      )
    }
  }
}

@Composable
private fun DoseSummaryCard(
  title: String,
  dose: DoseRecord?,
  penName: String?,
  kind: PenKind,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      PenKindLabel(kind)
      if (dose == null) {
        Text("Not logged", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
      } else {
        Text(
          text = "${formatUnits(dose.units)} U",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.ExtraBold,
        )
        Text(
          text = penName ?: "Pen",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "${formatClock(dose.takenAt)} \u2022 ${formatAge(dose.takenAt)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun OutlinedActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  androidx.compose.material3.OutlinedButton(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
    shape = RoundedCornerShape(50),
  ) {
    Text(text, style = MaterialTheme.typography.labelLarge)
  }
}

fun formatUnits(units: Double): String =
  if (units % 1.0 == 0.0) units.toInt().toString() else "%.1f".format(units)

@Composable
fun ManualReadingDialog(
  onDismiss: () -> Unit,
  onSave: (Int) -> Unit,
  initialValue: String = "",
) {
  var text by rememberSaveable { mutableStateOf(initialValue) }
  var error by rememberSaveable { mutableStateOf<String?>(null) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Manual glucose reading") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Use this when the meter is unavailable. Manual readings are visibly marked Manual.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = text,
          onValueChange = { newValue ->
            text = newValue.filter { it.isDigit() }
            error = null
          },
          label = { Text("Glucose (mg/dL)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          isError = error != null,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      TextButton(onClick = {
        val value = text.toIntOrNull()
        if (value == null || value !in 10..600) {
          error = "Enter a value from 10 to 600 mg/dL"
        } else {
          onSave(value)
        }
      }) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}



