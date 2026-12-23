package app.glyvia.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.glyvia.ble.ReadingStatus
import app.glyvia.domain.DosePurpose
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.PenKind
import app.glyvia.domain.TargetSlot
import app.glyvia.domain.formatTimeRange
import app.glyvia.ui.theme.GlyviaInk
import app.glyvia.ui.theme.LocalGlyviaTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val dateTimeFormat = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH)

fun formatClock(epochMillis: Long): String =
  Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFormat)

fun formatDateTime(epochMillis: Long): String =
  Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(dateTimeFormat)

fun formatAge(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
  val seconds = ((nowMillis - epochMillis).coerceAtLeast(0L)) / 1000
  return when {
    seconds < 60 -> "just now"
    seconds < 3600 -> "${seconds / 60} min ago"
    seconds < 86_400 -> "${seconds / 3600} h ago"
    seconds < 172_800 -> "yesterday"
    else -> "${seconds / 86_400} d ago"
  }
}

fun GlucoseEntry.valueText(): String = displayValue

fun GlucoseEntry.statusLabel(target: TargetSlot? = null): String = when {
  isLow -> "Low"
  status == ReadingStatus.HIGH -> "High"
  status == ReadingStatus.LOW -> "Low"
  mgDl != null && target != null && mgDl < target.low -> "Below target"
  mgDl != null && target != null && mgDl > target.high -> "Above target"
  else -> "In range"
}

@Composable
fun GlucoseEntry.color(target: TargetSlot? = null): Color = when {
  isLow || status == ReadingStatus.LOW -> LocalGlyviaTokens.current.low
  status == ReadingStatus.HIGH -> LocalGlyviaTokens.current.high
  target != null && mgDl != null && mgDl > target.high -> LocalGlyviaTokens.current.high
  target != null && mgDl != null && mgDl < target.low -> LocalGlyviaTokens.current.high
  else -> LocalGlyviaTokens.current.inRange
}

@Composable
fun TokenColors() = LocalGlyviaTokens.current

@Composable
fun rememberReducedMotion(): Boolean {
  val context = LocalContext.current
  return remember(context) {
    runCatching {
      Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f) <= 0f
  }
}

@Composable
fun Modifier.pressFeedback(interactionSource: MutableInteractionSource): Modifier {
  val reduceMotion = rememberReducedMotion()
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && !reduceMotion) 0.97f else 1f,
    animationSpec = tween(if (pressed) 80 else 140),
    label = "pressScale",
  )
  return this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}

@Composable
fun GlyviaButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = MaterialTheme.colorScheme.primary,
  contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
  val interactionSource = remember { MutableInteractionSource() }
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(50),
    modifier = modifier.heightIn(min = 52.dp).pressFeedback(interactionSource),
    colors = ButtonDefaults.buttonColors(
      containerColor = containerColor,
      contentColor = contentColor,
    ),
    interactionSource = interactionSource,
  ) {
    Text(text = text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
  }
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
  val contentColor = if (color.luminance() > 0.45f) Color(0xFF101522) else Color.White
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = color,
    contentColor = contentColor,
  ) {
    Text(
      text = text,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      style = MaterialTheme.typography.labelMedium,
      color = contentColor,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
fun SectionCard(
  title: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      content()
    }
  }
}

@Composable
fun RangeBar(
  value: Int,
  status: ReadingStatus,
  target: TargetSlot?,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalGlyviaTokens.current
  val lowTarget = target?.low ?: 80
  val highTarget = target?.high ?: 180
  val minScale = (lowTarget - 40).coerceAtLeast(0)
  val maxScale = (highTarget + 80).coerceAtLeast(highTarget + 40)
  val span = (maxScale - minScale).coerceAtLeast(1)
  val marker = ((value.coerceIn(minScale, maxScale) - minScale).toFloat() / span).coerceIn(0f, 1f)
  val reduceMotion = rememberReducedMotion()
  val animatedMarker by animateFloatAsState(
    targetValue = marker,
    animationSpec = if (reduceMotion) snap<Float>() else tween<Float>(250),
    label = "rangeMarker",
  )
  val lowFraction = ((lowTarget - minScale).toFloat() / span).coerceIn(0f, 1f)
  val highFraction = ((highTarget - minScale).toFloat() / span).coerceIn(0f, 1f)
  val statusText = when (status) {
    ReadingStatus.OK -> "in range"
    ReadingStatus.LOW -> "low"
    ReadingStatus.HIGH -> "high"
  }
  val description = "Reading $value mg/dL, $statusText, target $lowTarget to $highTarget mg/dL"

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(30.dp)
        .semantics { contentDescription = description },
    ) {
      val trackHeight = size.height * 0.30f
      val top = (size.height - trackHeight) / 2f
      val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
      drawRoundRect(color = Color.White.copy(alpha = 0.24f), topLeft = Offset(0f, top), size = Size(size.width, trackHeight), cornerRadius = radius)
      drawRoundRect(
        color = Color.White.copy(alpha = 0.95f),
        topLeft = Offset(size.width * lowFraction, top),
        size = Size(size.width * (highFraction - lowFraction), trackHeight),
        cornerRadius = radius,
      )
      val markerX = (size.width * animatedMarker).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
      drawCircle(color = GlyviaInk, radius = size.height * 0.42f, center = Offset(markerX, size.height / 2f))
      drawCircle(color = Color.White, radius = size.height * 0.24f, center = Offset(markerX, size.height / 2f))
    }
    if (target != null) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(
          text = formatTimeRange(target.timeFrom, target.timeTo),
          style = MaterialTheme.typography.labelMedium,
          color = Color.White.copy(alpha = 0.9f),
        )
      }
    }
  }
}

@Composable
fun PenKindLabel(kind: PenKind, modifier: Modifier = Modifier) {
  val tokens = LocalGlyviaTokens.current
  val color = if (kind == PenKind.BASAL) tokens.basal else tokens.bolus
  val label = if (kind == PenKind.BASAL) "Basal" else "Bolus"
  StatusPill(text = label, color = color, modifier = modifier)
}

@Composable
fun DosePurposeLabel(purpose: DosePurpose): String = if (purpose == DosePurpose.BASAL) {
  "Basal"
} else {
  when (purpose) {
    DosePurpose.MEAL -> "Meal"
    DosePurpose.CORRECTION -> "Correction"
    DosePurpose.BOTH -> "Meal + correction"
    DosePurpose.BASAL -> "Basal"
  }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, icon: Int? = null) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
  ) {
    Column(
      modifier = Modifier.padding(22.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (icon != null) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
          Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
              painter = painterResource(icon),
              contentDescription = null,
              modifier = Modifier.size(24.dp),
            )
          }
        }
      }
      Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
fun rememberNow(intervalMillis: Long = 15_000L): Long {
  val now = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(System.currentTimeMillis()) }
  androidx.compose.runtime.LaunchedEffect(Unit) {
    while (true) {
      kotlinx.coroutines.delay(intervalMillis)
      now.value = System.currentTimeMillis()
    }
  }
  return now.value
}

@Composable
fun SavedConfirmation(message: String?, modifier: Modifier = Modifier) {
  val reduceMotion = rememberReducedMotion()
  val tokens = LocalGlyviaTokens.current
  var lastMessage by remember { mutableStateOf(message ?: "") }
  SideEffect { if (message != null) lastMessage = message }
  AnimatedVisibility(
    visible = message != null,
    enter = if (reduceMotion) {
      fadeIn(tween(180))
    } else {
      fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.94f)
    },
    exit = fadeOut(tween(150)),
    modifier = modifier,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
      Canvas(modifier = Modifier.size(20.dp)) {
        drawCircle(color = tokens.inRange)
        val path = Path().apply {
          moveTo(size.width * 0.27f, size.height * 0.52f)
          lineTo(size.width * 0.44f, size.height * 0.68f)
          lineTo(size.width * 0.74f, size.height * 0.34f)
        }
        drawPath(
          path = path,
          color = Color.White,
          style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      }
      Text(
        text = message ?: lastMessage,
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.inRange,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun SpacerHeight(dp: Int) {
  Spacer(Modifier.height(dp.dp))
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(content: @Composable FlowRowScope.() -> Unit) {
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
  )
}
