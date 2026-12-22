package app.glyvia.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glyvia.ble.BLE_PERMISSIONS
import app.glyvia.ble.MeterReading
import app.glyvia.ble.ReadingStatus
import app.glyvia.ble.hasBlePermissions
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

@Composable
fun MeterDebugScreen(
  viewModel: MeterDebugViewModel,
  onPair: () -> Unit,
) {
  val state = viewModel.uiState
  val context = LocalContext.current
  var pendingPair by remember { mutableStateOf(false) }
  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions(),
  ) {
    val granted = hasBlePermissions(context)
    if (pendingPair) {
      pendingPair = false
      if (granted) onPair() else viewModel.onPermissionsDenied()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Glyvia meter debug",
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.ExtraBold,
    )
    Text(
      text = if (state.paired) "Meter paired" else "No meter paired",
      style = MaterialTheme.typography.bodyMedium,
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = {
          if (hasBlePermissions(context)) {
            onPair()
          } else {
            pendingPair = true
            permissionLauncher.launch(BLE_PERMISSIONS)
          }
        },
        enabled = !state.syncing && !state.bonding,
      ) {
        Text("Pair meter")
      }
      Button(
        onClick = { viewModel.sync() },
        enabled = state.paired && !state.syncing && !state.bonding,
      ) {
        Text(if (state.syncing) "Syncing..." else "Sync")
      }
      TextButton(
        onClick = { viewModel.sync(forceAll = true) },
        enabled = state.paired && !state.syncing && !state.bonding,
      ) {
        Text("Fetch all")
      }
    }

    TextButton(
      onClick = { viewModel.scanServices() },
      enabled = state.paired && !state.syncing && !state.bonding && !state.scanning,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(if (state.scanning) "Listing services..." else "List GATT services")
    }

    state.status?.let { status ->
      Text(
        text = status,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }

    val lastSync = state.lastSyncAt
    Text(
      text = if (lastSync == null) "Never synced" else "Last sync: ${formatSyncAge(lastSync)}",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (state.services.isNotEmpty()) {
      Text(
        text = "Discovered GATT services",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(state.services) { line ->
          Text(
            text = line,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
          )
        }
      }
    } else if (state.readings.isEmpty()) {
      Spacer(Modifier.height(8.dp))
      Text(
        text = "No readings yet. Pair the meter and tap Sync.",
        style = MaterialTheme.typography.bodyMedium,
      )
    } else {
      Text(
        text = "${state.readings.size} records stored on this device",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(state.readings, key = { it.dedupeKey }) { reading ->
          ReadingRow(reading)
        }
      }
    }
  }
}

@Composable
private fun ReadingRow(reading: MeterReading) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = reading.displayValue(),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = reading.displayColor(),
        )
        Text(
          text = "#${reading.sequence}",
          style = MaterialTheme.typography.bodySmall,
          fontFamily = FontFamily.Monospace,
        )
      }
      Text(
        text = reading.meterTime.format(timeFormatter),
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        text = buildString {
          append(reading.sampleType.label)
          if (reading.isControlSolution) append(" - control solution")
          if (reading.timeOffsetMin != null) append(" - offset ${reading.timeOffsetMin} min")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = reading.rawHex,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun MeterReading.displayColor(): Color = when (status) {
  ReadingStatus.OK -> MaterialTheme.colorScheme.primary
  ReadingStatus.HIGH -> MaterialTheme.colorScheme.tertiary
  ReadingStatus.LOW -> MaterialTheme.colorScheme.error
}

private fun MeterReading.displayValue(): String = when (status) {
  ReadingStatus.HIGH -> "HIGH"
  ReadingStatus.LOW -> "LOW"
  ReadingStatus.OK -> "${mgDl ?: "?"} mg/dL"
}

private fun formatSyncAge(lastSyncAt: Long): String {
  val seconds = ((System.currentTimeMillis() - lastSyncAt).coerceAtLeast(0L)) / 1000
  return when {
    seconds < 60 -> "$seconds s ago"
    seconds < 3600 -> "${seconds / 60} min ago"
    seconds < 86_400 -> "${seconds / 3600} h ago"
    else -> Instant.ofEpochMilli(lastSyncAt).atZone(ZoneId.systemDefault()).toLocalDate().toString()
  }
}
