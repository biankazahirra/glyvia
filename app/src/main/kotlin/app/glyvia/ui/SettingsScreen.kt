package app.glyvia.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(
  state: GlyviaUiState,
  onBack: () -> Unit,
  onOpenMeter: () -> Unit,
  onOpenReminders: () -> Unit,
  onOpenCloud: () -> Unit,
  onSignOut: () -> Unit,
) {
  val cloud = state.cloud
  val viewerMode = cloud.viewerMode
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("\u2039 Back") }
    Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)

    SectionCard(title = "Profile") {
      if (cloud.email != null) {
        Text(cloud.email, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      } else {
        Text("Not signed in", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      }
      Text(
        text = if (viewerMode) "Viewer \u2022 read-only" else "Owner",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (cloud.email == null) {
        OutlinedButton(
          onClick = onOpenCloud,
          shape = RoundedCornerShape(50),
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
          Text(
            text = if (viewerMode) "Sign in to Viewer account" else "Sign in or create account",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      } else {
        OutlinedButton(
          onClick = onSignOut,
          enabled = !cloud.busy,
          shape = RoundedCornerShape(50),
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
          Text("Sign out", style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    SectionCard(title = if (viewerMode) "Viewer settings" else "Owner settings") {
      if (viewerMode) {
        SettingsRow(
          title = "Viewer account & alerts",
          subtitle = "Account, notifications, shared data and refresh",
          onClick = onOpenCloud,
        )
      } else {
        SettingsRow(
          title = "Meter",
          subtitle = "Pair, sync and check your meter",
          onClick = onOpenMeter,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsRow(
          title = "Reminders",
          subtitle = "Glucose checks and basal dose",
          onClick = onOpenReminders,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsRow(
          title = "Cloud & sharing",
          subtitle = "Account, Viewer access, alerts and sync",
          onClick = onOpenCloud,
        )
      }
    }
  }
}

@Composable
private fun SettingsRow(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
