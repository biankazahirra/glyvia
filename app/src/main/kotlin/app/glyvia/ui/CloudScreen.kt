package app.glyvia.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
fun CloudScreen(
  state: CloudUiState,
  onBack: () -> Unit,
  onSignIn: (String, String) -> Unit,
  onSignUp: (String, String) -> Unit,
  onSignOut: () -> Unit,
  onSyncNow: () -> Unit,
  onRefresh: () -> Unit,
  onCreateInvite: () -> Unit,
  onRevokeViewer: () -> Unit,
  onAcceptInvite: (String) -> Unit,
  onSaveVeryHigh: (String) -> Unit,
) {
  val context = LocalContext.current
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var inviteInput by remember { mutableStateOf("") }
  var confirmRevoke by remember { mutableStateOf(false) }
  var thresholdInput by remember(state.veryHighThreshold) {
    mutableStateOf(state.veryHighThreshold.toString())
  }
  var notificationsGranted by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }
  val notificationPermission = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted -> notificationsGranted = granted }

  LaunchedEffect(Unit) { onRefresh() }
  LaunchedEffect(state.email) {
    if (state.email != null) {
      email = ""
      password = ""
      inviteInput = ""
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (!state.viewerMode) {
      TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("\u2039 Back") }
    }
    Text(
      text = if (state.viewerMode) "Viewer account" else "Cloud",
      style = MaterialTheme.typography.headlineMedium,
      fontWeight = FontWeight.ExtraBold,
    )
    Text(
      text = if (state.viewerMode) {
        "This phone shows the data the Owner shares with you. It can't change the Owner's records."
      } else {
        "Back up your Glyvia data so it's safe if you change phones."
      },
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
        SectionCard(title = "Sign in") {
          Text(
            "Use the email and password you signed up with. You can keep logging without signing in — entries stay on this phone until you do.",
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
          Text(
            "Viewer? Create an account, sign in, then enter the invite code from the Owner.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      else -> {
        SectionCard(title = "Account") {
          Text(state.email ?: "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          Text(
            if (state.viewerMode) {
              "This account is set up as a read-only Viewer on this phone."
            } else {
              "This account is the Owner on this phone, for backup and sharing."
            },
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

        if (state.viewerMode) {
          SectionCard(title = "Viewer mode") {
            if (state.accessRevoked) {
              Text(
                "The Owner removed your access. Shared data saved on this phone has been cleared. Enter a new invite code from the Owner to reconnect.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
              )
            } else {
              Text(
                "Shared data is read-only on this phone. Tap Refresh data to get the latest.",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
            Text(
              "A fingerstick check only shows that moment. It can't catch lows between checks or while you sleep.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          SectionCard(title = "Urgent alerts") {
            Text(
              "You'll get an alert when the Owner has a low or very high reading. Your lock screen never shows the glucose value.",
              style = MaterialTheme.typography.bodyMedium,
            )
            if (notificationsGranted) {
              Text(
                "Notifications are on.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              OutlinedButton(
                onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
              ) {
                Text("Allow notifications", style = MaterialTheme.typography.labelLarge)
              }
            }
          }

          if (state.accessRevoked) {
            AcceptInviteCard(
              inviteInput = inviteInput,
              onInviteInputChange = { inviteInput = it },
              busy = state.busy,
              onAcceptInvite = { onAcceptInvite(inviteInput) },
            )
          }

          SectionCard(title = "Viewer data") {
            Text(
              text = "Last synced: ${state.lastSyncAt?.let { formatDateTime(it) } ?: "not yet"}",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            state.lastError?.let { error ->
              Text(
                text = "Couldn't refresh: $error. Showing the last saved data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
            GlyviaButton(
              text = "Refresh data",
              onClick = onSyncNow,
              modifier = Modifier.fillMaxWidth(),
              enabled = !state.busy,
            )
          }
        } else {
          SectionCard(title = "Sharing") {
            Text(
              "Invite one Viewer to see your readings, insulin, carbs, shared notes and the emergency card. A Viewer can't edit your data.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
              state.activeShareId != null -> {
                Text(
                  "Viewer connected.",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  "This Viewer can see your shared data until you remove them.",
                  style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(
                  onClick = { confirmRevoke = true },
                  enabled = !state.busy,
                  shape = RoundedCornerShape(50),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                  Text("Remove Viewer", style = MaterialTheme.typography.labelLarge)
                }
              }
              state.inviteCode != null -> {
                Text(
                  "Invite code",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SelectionContainer {
                  Text(
                    text = state.inviteCode ?: "",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                  )
                }
                Text(
                  "Give this code to your Viewer. It only works once. Making a new code cancels this one.",
                  style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(
                  onClick = onCreateInvite,
                  enabled = !state.busy,
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                  Text("New code", style = MaterialTheme.typography.labelLarge)
                }
              }
              else -> {
                Text(
                  if (state.hasRevokedShare) {
                    "You removed the Viewer. Create a new code to invite them again."
                  } else {
                    "No Viewer connected."
                  },
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                GlyviaButton(
                  text = "Create invite code",
                  onClick = onCreateInvite,
                  modifier = Modifier.fillMaxWidth(),
                  enabled = !state.busy,
                )
              }
            }
            state.sharingError?.let { error ->
              Text(
                text = "Sharing didn't work: $error",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
              )
            }
            TextButton(onClick = onRefresh, enabled = !state.busy, modifier = Modifier.heightIn(min = 48.dp)) {
              Text("Refresh status")
            }
          }

          AcceptInviteCard(
            inviteInput = inviteInput,
            onInviteInputChange = { inviteInput = it },
            busy = state.busy,
            onAcceptInvite = { onAcceptInvite(inviteInput) },
          )

          SectionCard(title = "Alerts") {
            Text(
              "Your Viewer gets an alert for readings below 70 mg/dL or above your very high threshold. Readings older than 30 minutes when syncing show up in the app, but don't send an alert.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
              value = thresholdInput,
              onValueChange = { thresholdInput = it.filter { char -> char.isDigit() }.take(3) },
              label = { Text("Very high threshold (mg/dL)") },
              modifier = Modifier.fillMaxWidth(),
              enabled = !state.busy,
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Text(
              "Default is 250 mg/dL. You can set it from 100 to 600 mg/dL.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = { onSaveVeryHigh(thresholdInput) },
              enabled = !state.busy,
              shape = RoundedCornerShape(50),
              modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
              Text("Save threshold", style = MaterialTheme.typography.labelLarge)
            }
          }

          SectionCard(title = "Sync") {
            Text(
              text = if (state.pendingCount == 0) {
                "Everything is backed up."
              } else {
                "${state.pendingCount} ${if (state.pendingCount == 1) "change" else "changes"} waiting to back up."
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
                text = "Couldn't sync: $error. Your changes are still on this phone. Tap Sync now to try again.",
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
            text = "Syncing needs an internet connection. Anything you log offline stays on this phone and backs up later.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (state.busy) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("One moment...", style = MaterialTheme.typography.bodyMedium)
      }
    }

    state.error?.let { error ->
      Text(
        text = error,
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

  if (confirmRevoke) {
    AlertDialog(
      onDismissRequest = { confirmRevoke = false },
      title = { Text("Remove this Viewer?") },
      text = {
        Text("They'll lose access the next time their app refreshes. They can only come back with a new invite code.")
      },
      confirmButton = {
        TextButton(onClick = {
          confirmRevoke = false
          onRevokeViewer()
        }) {
          Text("Remove Viewer", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmRevoke = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun AcceptInviteCard(
  inviteInput: String,
  onInviteInputChange: (String) -> Unit,
  busy: Boolean,
  onAcceptInvite: () -> Unit,
) {
  SectionCard(title = "Have an invite code?") {
    Text(
      "To use this phone as a read-only Viewer, sign in or create the Viewer's account, then enter the one-time code from the Owner. Entering a code will switch this phone to Viewer mode.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
      value = inviteInput,
      onValueChange = onInviteInputChange,
      label = { Text("Invite code") },
      modifier = Modifier.fillMaxWidth(),
      enabled = !busy,
      singleLine = true,
      keyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Characters,
        keyboardType = KeyboardType.Text,
      ),
    )
    OutlinedButton(
      onClick = onAcceptInvite,
      enabled = !busy,
      shape = RoundedCornerShape(50),
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
      Text("Use code and switch to Viewer", style = MaterialTheme.typography.labelLarge)
    }
  }
}
