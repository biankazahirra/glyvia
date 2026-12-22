package app.glyvia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun CloudScreen(
  state: CloudUiState,
  onBack: () -> Unit,
  onSignIn: (String, String) -> Unit,
  onSignUp: (String, String) -> Unit,
  onSignOut: () -> Unit,
  onSyncNow: () -> Unit,
  onRefresh: () -> Unit,
) {
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }

  LaunchedEffect(Unit) { onRefresh() }
  LaunchedEffect(state.email) {
    if (state.email != null) {
      email = ""
      password = ""
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("\u2039 Back") }
    Text("Cloud", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    Text(
      text = "Back up and restore your Glyvia data with your own Supabase project.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    when {
      !state.configured -> {
        SectionCard(title = "Not configured") {
          Text("Cloud backup is not set up in this build.", style = MaterialTheme.typography.bodyMedium)
          Text(
            "Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY to local.properties, then rebuild. Only the publishable key belongs in the app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      state.email == null -> {
        SectionCard(title = "Sign in to back up") {
          Text(
            "Use your Supabase account email and password. Offline logging keeps working without signing in.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          )
          OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.busy,
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          )
          GlyviaButton(
            text = "Sign in",
            onClick = { onSignIn(email, password) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.busy,
          )
          OutlinedButton(
            onClick = { onSignUp(email, password) },
            enabled = !state.busy,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
          ) {
            Text("Create account", style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      else -> {
        SectionCard(title = "Account") {
          Text(state.email ?: "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          Text(
            "This phone uses this Owner account for backup and restore.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = onSignOut,
            enabled = !state.busy,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
          ) {
            Text("Sign out", style = MaterialTheme.typography.labelLarge)
          }
        }

        SectionCard(title = "Sync") {
          Text(
            text = if (state.pendingCount == 0) {
              "All changes uploaded."
            } else {
              "${state.pendingCount} ${if (state.pendingCount == 1) "change" else "changes"} waiting to upload."
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = state.lastSyncAt?.let { "Last sync: ${formatDateTime(it)}" } ?: "Last sync: not yet",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          state.lastError?.let { error ->
            Text(
              text = "Last sync failed: $error. Changes stay on this phone. Tap Sync now to retry.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
          GlyviaButton(
            text = "Sync now",
            onClick = onSyncNow,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.busy,
          )
        }

        Text(
          text = "Cloud sync needs a network connection. Offline logs stay on this phone and upload later.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (state.busy) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("Working...", style = MaterialTheme.typography.bodyMedium)
      }
    }

    state.error?.let { error ->
      Text(
        text = "Error: $error",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      )
    }

    state.message?.let { message ->
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      )
    }
  }
}
