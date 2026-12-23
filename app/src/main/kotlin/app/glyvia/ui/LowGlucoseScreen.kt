package app.glyvia.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.glyvia.domain.LowFlowRules
import app.glyvia.ui.theme.GlyviaEmergency
import app.glyvia.ui.theme.GlyviaInk
import app.glyvia.ui.theme.HeaderLow
import app.glyvia.ui.theme.LocalGlyviaTokens
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

@Composable
fun LowGlucoseScreen(
  state: GlyviaUiState,
  onLogCarbs: (grams: Double) -> Unit,
  onRecheck: (mgDl: Int) -> Unit,
  onStartTimerAgain: () -> Unit,
  onDismiss: () -> Unit,
) {
  val flow = state.lowFlow ?: return
  val tokens = LocalGlyviaTokens.current
  val context = LocalContext.current
  var now by remember { mutableStateOf(System.currentTimeMillis()) }
  var showRecheckDialog by remember { mutableStateOf(false) }
  var showCarbsDone by remember { mutableStateOf(false) }

  LaunchedEffect(flow.recheckAt) {
    while (true) {
      now = System.currentTimeMillis()
      if (now >= flow.recheckAt) break
      delay(1000)
    }
  }
  val remainingMillis = (flow.recheckAt - now).coerceAtLeast(0L)
  val minutes = remainingMillis / 60_000
  val seconds = (remainingMillis % 60_000) / 1000
  val countdown = if (remainingMillis == 0L) "Time to check again" else "Check again in %02d:%02d".format(minutes, seconds)

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = HeaderLow,
    contentColor = Color.White,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "LOW GLUCOSE",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
      )
      Text(
        text = flow.entry.valueText(),
        style = MaterialTheme.typography.displayLarge,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
      )
      Text(
        text = "Have ${LowFlowRules.FAST_CARBS_GRAMS} g of fast carbs now.",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = Color.White,
      )
      Text(
        text = "Measured ${formatClock(flow.entry.measuredAt)} \u2022 ${flow.entry.sourceLabel}",
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.95f),
      )

      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        contentColor = HeaderLow,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            countdown,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.semantics {
              if (remainingMillis == 0L) liveRegion = LiveRegionMode.Polite
            },
          )
          Text(
            "We'll remind you when 15 minutes are up.",
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }

      if (showCarbsDone) {
        Text(
          "15 g of fast carbs logged. Check again when the timer ends.",
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
      }

      GlyviaButton(
        text = "I've had 15 g of fast carbs",
        onClick = {
          onLogCarbs(LowFlowRules.FAST_CARBS_GRAMS.toDouble())
          showCarbsDone = true
        },
        containerColor = Color.White,
        contentColor = HeaderLow,
        modifier = Modifier.fillMaxWidth(),
      )
      GlyviaButton(
        text = "Check glucose again now",
        onClick = { showRecheckDialog = true },
        containerColor = GlyviaInk,
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedButton(
        onClick = onStartTimerAgain,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
      ) { Text("Restart 15 min timer", fontWeight = FontWeight.Bold) }

      OutlinedButton(
        onClick = {
          val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Low glucose. Please check on me.")
          }
          try {
            context.startActivity(Intent.createChooser(intent, "Message someone"))
          } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No messaging app found on this phone.", Toast.LENGTH_SHORT).show()
          }
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
      ) { Text("Message someone", fontWeight = FontWeight.Bold) }

      Surface(
        shape = RoundedCornerShape(20.dp),
        color = GlyviaEmergency,
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Emergency", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
          Text(
            text = LowFlowRules.EMERGENCY_TEXT,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Text(
        text = "If it's still below 70 mg/dL when you check again, have 15 g of fast carbs and check again.",
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White,
        textAlign = TextAlign.Start,
      )
      OutlinedButton(
        onClick = onDismiss,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
      ) { Text("Back to home", fontWeight = FontWeight.Bold) }
    }
  }

  if (showRecheckDialog) {
    ManualReadingDialog(
      onDismiss = { showRecheckDialog = false },
      onSave = { value ->
        showRecheckDialog = false
        onRecheck(value)
      },
    )
  }
}



