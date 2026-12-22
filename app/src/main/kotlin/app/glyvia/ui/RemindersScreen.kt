package app.glyvia.ui

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.glyvia.domain.ReminderRules

@Composable
fun RemindersScreen(
  state: GlyviaUiState,
  onBack: () -> Unit,
  onUpdateGlucose: (Boolean, Int) -> Unit,
  onUpdateBasal: (Boolean, Int) -> Unit,
) {
  val context = LocalContext.current
  var hasNotificationPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    )
  }
  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted -> hasNotificationPermission = granted }
  val settings = state.reminders

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("\u2039 Back") }
    Text("Reminders", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    Text(
      text = "Notifications work offline on this phone. No values appear on the lock screen.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!hasNotificationPermission) {
      SectionCard(title = "Notification permission") {
        Text(
          "Android needs permission to show reminder notifications.",
          style = MaterialTheme.typography.bodyMedium,
        )
        GlyviaButton(
          text = "Allow notifications",
          onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    SectionCard(title = "Glucose check reminder") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Remind me to check glucose", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
          checked = settings.glucoseEnabled,
          onCheckedChange = { onUpdateGlucose(it, settings.glucoseIntervalHours) },
        )
      }
      Text("Every", style = MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReminderRules.INTERVAL_OPTIONS.forEach { hours ->
          FilterChip(
            selected = settings.glucoseIntervalHours == hours,
            onClick = { onUpdateGlucose(settings.glucoseEnabled, hours) },
            label = { Text("$hours h") },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }
      Text(
        text = "The reminder repeats at this interval and is scheduled from now when changed.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    SectionCard(title = "Basal dose reminder") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Remind me for basal dose", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
          checked = settings.basalEnabled,
          onCheckedChange = { onUpdateBasal(it, settings.basalMinuteOfDay) },
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        OutlinedButton(
          onClick = { onUpdateBasal(settings.basalEnabled, (settings.basalMinuteOfDay - 30 + 1440) % 1440) },
          modifier = Modifier.heightIn(min = 52.dp),
        ) { Text("\u2212 30 min") }
        Text(
          text = settings.basalTimeLabel,
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.ExtraBold,
        )
        OutlinedButton(
          onClick = { onUpdateBasal(settings.basalEnabled, (settings.basalMinuteOfDay + 30) % 1440) },
          modifier = Modifier.heightIn(min = 52.dp),
        ) { Text("+ 30 min") }
      }
      Text(
        text = "The basal reminder clears once a basal dose is logged today. If no basal is logged today, it notifies at this time.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

