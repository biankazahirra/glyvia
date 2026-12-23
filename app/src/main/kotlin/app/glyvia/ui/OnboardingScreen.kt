package app.glyvia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun OnboardingScreen(
  onSkip: () -> Unit,
  onSignIn: () -> Unit,
  onConnectMeter: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("Welcome to Glyvia", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    Text(
      "Log glucose readings, insulin and carbs on this phone. It works offline, and you can share read-only data with one Viewer.",
      style = MaterialTheme.typography.bodyLarge,
    )

    SectionCard(title = "Two roles") {
      Text("Owner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Text(
        "The person with diabetes. Logs readings, insulin and carbs, and connects the meter.",
        style = MaterialTheme.typography.bodyMedium,
      )
      Text("Viewer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Text(
        "A trusted person with their own phone. They can see shared data, but never change it.",
        style = MaterialTheme.typography.bodyMedium,
      )
    }

    SectionCard(title = "One thing to know") {
      Text(
        "Fingerstick data cannot detect lows between checks or during sleep. Not logged never means safe.",
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
      )
    }

    GlyviaButton(
      text = "Sign in or create account",
      onClick = onSignIn,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedActionButton(text = "Connect meter", onClick = onConnectMeter)
    TextButton(
      onClick = onSkip,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text("Skip for now")
    }
  }
}
