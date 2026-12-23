package app.glyvia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.glyvia.R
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
    if (latest == null) {
      Column(
        modifier = Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Glyvia",
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.ExtraBold,
        )
        HomeShortcuts(onReminders = onReminders, onConnectMeter = onConnectMeter, onCloud = onCloud)
        if (!state.paired) {
          Text(
            text = "No meter paired yet. You can still add readings by hand. They'll be marked Manual.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      EmptyState(
        title = "No readings yet",
        body = "Nothing logged on this phone yet. Connect your meter or add a reading by hand to get started.",
        modifier = Modifier.padding(horizontal = 16.dp),
        icon = R.drawable.ic_stat_glyvia,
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
          containerColor = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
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
        bleedStatusBar = true,
      )
      Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        HomeShortcuts(onReminders = onReminders, onConnectMeter = onConnectMeter, onCloud = onCloud)

        if (latest.isLow) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = HeaderLow,
            contentColor = Color.White,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Low glucose", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
              Text("Have ${app.glyvia.domain.LowFlowRules.FAST_CARBS_GRAMS} g of fast carbs now, then check again in 15 minutes.", style = MaterialTheme.typography.bodyLarge)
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

        GlyviaButton("Log insulin", onLogInsulin, Modifier.fillMaxWidth())

        val stackCards = LocalDensity.current.fontScale >= 1.5f
        if (stackCards) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DoseSummaryCard(
              title = "Last basal",
              dose = state.lastBasalDose,
              penName = state.lastBasalDose?.let { state.penName(it.penId) } ?: state.activeBasalPen?.name,
              kind = PenKind.BASAL,
              nowMillis = now,
              modifier = Modifier.fillMaxWidth(),
            )
            DoseSummaryCard(
              title = "Last bolus",
              dose = state.lastBolusDose,
              penName = state.lastBolusDose?.let { state.penName(it.penId) },
              kind = PenKind.BOLUS,
              nowMillis = now,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            DoseSummaryCard(
              title = "Last basal",
              dose = state.lastBasalDose,
              penName = state.lastBasalDose?.let { state.penName(it.penId) } ?: state.activeBasalPen?.name,
              kind = PenKind.BASAL,
              nowMillis = now,
              modifier = Modifier.weight(1f),
            )
            DoseSummaryCard(
              title = "Last bolus",
              dose = state.lastBolusDose,
              penName = state.lastBolusDose?.let { state.penName(it.penId) },
              kind = PenKind.BOLUS,
              nowMillis = now,
              modifier = Modifier.weight(1f),
            )
          }
        }

        SectionCard(title = "Quick add") {
          OutlinedActionButton("Add a manual reading", onClick = { showManualDialog = true })
          OutlinedActionButton("Log carbs, ketones or a note", onClick = onAddContext)
        }

        if (state.lowFlow == null && !latest.isLow && latest.isControl) {
          Text("Control solution checks don't count in your stats or alerts.", style = MaterialTheme.typography.bodySmall)
        }

        Text(
          text = "Not logged doesn't mean it didn't happen. A fingerstick check only shows that moment. It can't catch lows between checks or while you sleep.",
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
private fun HomeShortcuts(
  onReminders: () -> Unit,
  onConnectMeter: () -> Unit,
  onCloud: () -> Unit,
) {
  ChipFlow {
    ShortcutChip("Reminders", R.drawable.ic_shortcut_bell, onReminders)
    ShortcutChip("Meter", R.drawable.ic_shortcut_bluetooth, onConnectMeter)
    ShortcutChip("Cloud", R.drawable.ic_nav_cloud, onCloud)
  }
}

@Composable
private fun ShortcutChip(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Surface(
    onClick = onClick,
    modifier = modifier.heightIn(min = 44.dp),
    shape = RoundedCornerShape(50.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painter = painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun GlucoseHeader(
  entry: GlucoseEntry,
  targetLow: Int,
  targetHigh: Int,
  target: app.glyvia.domain.TargetSlot?,
  nowMillis: Long,
  bleedStatusBar: Boolean = false,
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
      modifier = Modifier
        .then(if (bleedStatusBar) Modifier.statusBarsPadding() else Modifier)
        .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Latest glucose",
          style = MaterialTheme.typography.labelLarge,
          color = foreground.copy(alpha = 0.9f),
        )
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.2f), contentColor = foreground) {
          Text(
            text = if (entry.isManual) "Manual" else "Meter",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }
      if (LocalDensity.current.fontScale >= 1.5f) {
        Column {
          Text(
            text = value,
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = "mg/dL",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = foreground.copy(alpha = 0.9f),
          )
        }
      } else {
        Row(verticalAlignment = Alignment.Bottom) {
          Text(
            text = value,
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.alignByBaseline(),
          )
          Text(
            text = "mg/dL",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = foreground.copy(alpha = 0.9f),
            modifier = Modifier.alignByBaseline().padding(start = 8.dp, bottom = 8.dp),
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.2f), contentColor = foreground) {
          Text(
            text = status,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
          )
        }
        Text(
          text = "Target $targetLow\u2013$targetHigh mg/dL",
          style = MaterialTheme.typography.bodyMedium,
          color = foreground.copy(alpha = 0.92f),
          modifier = Modifier.weight(1f),
        )
      }
      RangeBar(
        value = entry.mgDl ?: if (entry.isLow) 55 else 270,
        status = entry.status,
        target = target,
      )
      Text(
        text = "${formatClock(entry.measuredAt)} \u2022 ${formatAge(entry.measuredAt, nowMillis)} \u2022 ${entry.sourceLabel}",
        style = MaterialTheme.typography.bodyMedium,
        color = foreground.copy(alpha = 0.9f),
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
  nowMillis: Long,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
          text = "${formatClock(dose.takenAt)} \u2022 ${formatAge(dose.takenAt, nowMillis)}",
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
    title = { Text("Manual reading") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          "Use this if your meter isn't handy. These readings show a Manual label.",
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
        error?.let {
          Text(
            it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = {
        val value = text.toIntOrNull()
        if (value == null || value !in 10..600) {
          error = "Enter a number between 10 and 600 mg/dL"
        } else {
          onSave(value)
        }
      }) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}



