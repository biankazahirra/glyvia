package app.glyvia.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.glyvia.ble.BLE_PERMISSIONS
import app.glyvia.ble.hasBlePermissions
import app.glyvia.ble.ReadingStatus

@Composable
fun ConnectMeterScreen(
  state: GlyviaUiState,
  onBack: () -> Unit,
  onPair: () -> Unit,
  onSync: () -> Unit,
  onFetchAll: () -> Unit,
  onScanGatt: () -> Unit,
) {
  val context = LocalContext.current
  var pendingPair by remember { mutableStateOf(false) }
  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions(),
  ) {
    if (pendingPair) {
      pendingPair = false
      if (hasBlePermissions(context)) onPair()
    }
  }
  val now = rememberNow()
  val lastSyncAt = state.syncState?.lastSyncAt
  val busy = state.syncing || state.bonding || state.scanning

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
      TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("\u2039 Back") }
    }
    Text("Connect meter", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    Text(
      text = if (state.paired) "Meter paired" else "No meter paired",
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
    )
    val serial = state.syncState?.lastSerial
    if (serial != null) {
      Text("Meter serial: $serial", style = MaterialTheme.typography.bodyMedium)
    }
    Text(
      text = when {
        lastSyncAt == null -> "Never synced. Data age: not synced."
        else -> "Last sync: ${formatDateTime(lastSyncAt)} (${formatAge(lastSyncAt, now)})"
      },
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    state.meterStatus?.let { message ->
      Text(message, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }

    SectionCard(title = "Pair and sync") {
      Text(
        text = "Pairing uses the Accu-Chek Instant PIN on the back of the meter. Enter it in the system dialog; Glyvia never stores the PIN. The meter pairs with one device, so unpair mySugr first. Location Services must be on for the device picker.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      GlyviaButton(
        text = if (state.bonding) "Pairing..." else if (state.paired) "Pair a different meter" else "Pair meter",
        onClick = {
          if (hasBlePermissions(context)) onPair() else {
            pendingPair = true
            permissionLauncher.launch(BLE_PERMISSIONS)
          }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
      )
      GlyviaButton(
        text = if (state.syncing) "Syncing..." else "Sync meter",
        onClick = onSync,
        enabled = state.paired && !busy,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedActionButton(
        text = if (state.scanning) "Listing services..." else "Fetch all records",
        onClick = onFetchAll,
      )
      Text(
        text = "Keep the meter awake and near the phone during sync. Background sync depends on the phone and is not guaranteed; use Sync meter to fetch now. A missing record means not logged, not that it was not taken.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    SectionCard(title = "Meter records") {
      val readings = state.entries.filter { !it.isControl }
      val controls = state.entries.count { it.isControl }
      Text("${readings.size} readings stored on this device.", style = MaterialTheme.typography.bodyMedium)
      if (controls > 0) {
        Text("$controls control solution records excluded from statistics and alerts.", style = MaterialTheme.typography.bodySmall)
      }
      if (state.entries.isEmpty()) {
        Text("No readings yet. Pair the meter and tap Sync meter.", style = MaterialTheme.typography.bodyMedium)
      } else {
        state.entries.take(20).forEach { entry ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "${entry.valueText()} mg/dL \u2022 ${if (entry.isManual) "Manual" else "Meter"}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = formatDateTime(entry.measuredAt) + (if (entry.isControl) " \u2022 control solution" else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = entry.statusLabel(),
              style = MaterialTheme.typography.labelMedium,
              color = entry.color(),
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }

    SectionCard(title = "Diagnostics") {
      OutlinedActionButton(
        text = if (state.scanning) "Listing services..." else "List GATT services",
        onClick = onScanGatt,
      )
      Text(
        "Throwaway check for real hardware verification. Expected service: 0x1808 (Glucose Service).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (state.services.isNotEmpty()) {
        state.services.forEach { line ->
          Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
      }
    }
  }
}

