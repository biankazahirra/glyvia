package app.glyvia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.glyvia.R
import app.glyvia.data.EventEntity
import app.glyvia.domain.DoseRecord
import app.glyvia.domain.EventType
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.LowFlowRules
import app.glyvia.domain.eventType
import app.glyvia.domain.targetAt
import app.glyvia.ui.theme.HeaderLow

@Composable
fun ViewerScreen(
  state: GlyviaUiState,
  onRefresh: () -> Unit,
  onSettings: () -> Unit,
) {
  val now = rememberNow()
  val latest = rememberLatest(state.entries)
  val target = latest?.let { state.targets.targetAt(it.measuredAt) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    ViewerHeading(onSettings = onSettings)
    if (state.cloud.accessRevoked) {
      RevokedCard(modifier = Modifier.padding(horizontal = 16.dp))
      return@Column
    }
    if (latest == null) {
      EmptyState(
        title = "No shared readings yet",
        body = "Not logged doesn't mean safe. Readings show up after the Owner syncs and this phone refreshes.",
        modifier = Modifier.padding(horizontal = 16.dp),
        icon = R.drawable.ic_nav_viewer,
      )
    } else {
      GlucoseHeader(
        entry = latest,
        targetLow = target?.low ?: 80,
        targetHigh = target?.high ?: 180,
        target = target,
        nowMillis = now,
      )
    }
    ViewerStatusCard(state, now, onRefresh, Modifier.padding(horizontal = 16.dp))
    ViewerReadingsCard(state, Modifier.padding(horizontal = 16.dp))
    ViewerInsulinCard(state, Modifier.padding(horizontal = 16.dp))
    ViewerEventsCard(state, Modifier.padding(horizontal = 16.dp))
    Text(
      text = "A fingerstick check only shows that moment. It can't catch lows between checks or while you sleep. Not logged doesn't mean it didn't happen.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 16.dp),
    )
  }
}

@Composable
fun ViewerEmergencyScreen(
  state: GlyviaUiState,
  onRefresh: () -> Unit,
) {
  val now = rememberNow()
  val latest = rememberLatest(state.entries)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("Emergency card", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    if (state.cloud.accessRevoked) {
      RevokedCard()
      return@Column
    }
    SectionCard(title = "Latest shared reading") {
      if (latest == null) {
        Text("No shared reading yet. Not logged doesn't mean safe.", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom,
        ) {
          Text(
            text = "${latest.valueText()} mg/dL",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = latest.color(state.targets.targetAt(latest.measuredAt)),
            modifier = Modifier.weight(1f),
          )
          Text(
            text = if (latest.isManual) "Manual" else "Meter",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Text(
          text = "${latest.statusLabel(state.targets.targetAt(latest.measuredAt))} \u2022 ${formatDateTime(latest.measuredAt)} \u2022 ${formatAge(latest.measuredAt, now)}",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
    val latestIsLow = latest?.isLow == true
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = if (latestIsLow) HeaderLow else MaterialTheme.colorScheme.surfaceContainerLow,
      contentColor = if (latestIsLow) Color.White else MaterialTheme.colorScheme.onSurface,
      border = if (latestIsLow) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Emergency", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(
          text = LowFlowRules.EMERGENCY_TEXT,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "If glucose is below 70 mg/dL: have ${LowFlowRules.FAST_CARBS_GRAMS} g of fast carbs, check again in 15 minutes, and repeat if still low.",
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
    ViewerStatusCard(state, now, onRefresh)
    Text(
      text = "A fingerstick check only shows that moment. It can't catch lows between checks or while you sleep. Not logged doesn't mean it didn't happen.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private fun rememberLatest(entries: List<GlucoseEntry>): GlucoseEntry? =
  entries.firstOrNull { !it.isControl }

@Composable
private fun ViewerHeading(onSettings: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .padding(top = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
      Text("Viewer", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
      Text(
        "Shared with you",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    StatusPill(text = "Read-only", color = MaterialTheme.colorScheme.primary)
    SettingsIconButton(onSettings)
  }
}

@Composable
private fun RevokedCard(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Your access was removed", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      Text(
        "The Owner stopped sharing data with this account. Shared data saved on this phone has been cleared. Ask the Owner for a new invite code, then enter it in Cloud.",
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

@Composable
private fun ViewerStatusCard(
  state: GlyviaUiState,
  now: Long,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val latest = rememberLatest(state.entries)
  SectionCard(title = "Last update", modifier = modifier) {
    Text(
      text = latest?.let { "Last reading ${formatAge(it.measuredAt, now)}" } ?: "No reading shared yet",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = "Last synced: ${state.cloud.lastSyncAt?.let { formatDateTime(it) } ?: "not yet"}",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    state.cloud.error?.let { error ->
      Text(
        text = "Couldn't refresh: $error. Showing the last saved data.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      )
    }
    GlyviaButton(
      text = "Refresh data",
      onClick = onRefresh,
      modifier = Modifier.fillMaxWidth(),
      enabled = !state.cloud.busy,
    )
    if (state.cloud.busy) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("Refreshing...", style = MaterialTheme.typography.bodyMedium)
      }
    }
  }
}

@Composable
private fun ViewerReadingsCard(state: GlyviaUiState, modifier: Modifier = Modifier) {
  val now = rememberNow()
  val entries = state.entries.filter { !it.isControl }.take(10)
  SectionCard(title = "Recent readings", modifier = modifier) {
    if (entries.isEmpty()) {
      Text("No readings shared yet.", style = MaterialTheme.typography.bodyMedium)
    } else {
      entries.forEach { entry ->
        val target = state.targets.targetAt(entry.measuredAt)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "${entry.valueText()} mg/dL",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = entry.color(target),
            )
            Text(
              text = entry.statusLabel(target),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
          }
          Text(
            text = "${formatDateTime(entry.measuredAt)} \u2022 ${formatAge(entry.measuredAt, now)} \u2022 ${if (entry.isManual) "Manual" else "Meter"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ViewerInsulinCard(state: GlyviaUiState, modifier: Modifier = Modifier) {
  val now = rememberNow()
  val doses = state.doses.filter { !it.voided }.take(10)
  SectionCard(title = "Insulin", modifier = modifier) {
    if (doses.isEmpty()) {
      Text("No insulin logged yet.", style = MaterialTheme.typography.bodyMedium)
    } else {
      doses.forEach { dose ->
        DoseRow(dose, state.penName(dose.penId), now)
      }
    }
  }
}

@Composable
private fun DoseRow(dose: DoseRecord, penName: String, now: Long) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${formatUnits(dose.units)} U \u2022 $penName",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f),
      )
      PenKindLabel(dose.penKind)
    }
    Text(
      text = "${DosePurposeLabel(dose.purpose)} \u2022 ${formatDateTime(dose.takenAt)} \u2022 ${formatAge(dose.takenAt, now)}",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ViewerEventsCard(state: GlyviaUiState, modifier: Modifier = Modifier) {
  val now = rememberNow()
  val events = state.events
    .filter { it.eventType() != EventType.NOTE || it.shared }
    .take(10)
  SectionCard(title = "Carbs, ketones and shared notes", modifier = modifier) {
    if (events.isEmpty()) {
      Text("No carbs or shared notes yet.", style = MaterialTheme.typography.bodyMedium)
    } else {
      events.forEach { event ->
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = eventSummary(event),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "${formatDateTime(event.occurredAt)} \u2022 ${formatAge(event.occurredAt, now)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

private fun eventSummary(event: EventEntity): String = when (event.eventType()) {
  EventType.CARBS -> "${formatUnits(event.value ?: 0.0)} g carbs"
  EventType.KETONE -> "Ketone ${formatUnits(event.value ?: 0.0)} ${event.unit.orEmpty()}".trim()
  EventType.HBA1C -> "Lab HbA1c ${formatUnits(event.value ?: 0.0)}%"
  EventType.NOTE -> event.text?.takeIf { it.isNotBlank() } ?: "Shared note"
}
