package app.glyvia.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.glyvia.domain.EventType
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.HistoryRules
import app.glyvia.export.ReportExport
import app.glyvia.domain.TargetSlot
import app.glyvia.domain.eventType
import app.glyvia.domain.formatTimeRange
import app.glyvia.domain.targetAt
import app.glyvia.domain.toKind
import app.glyvia.ui.theme.LocalGlyviaTokens
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class HistoryPeriod(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month") }

@Composable
fun HistoryScreen(
  state: GlyviaUiState,
  onEditTarget: (id: String, timeFrom: Int, timeTo: Int, low: Int, high: Int) -> Unit,
  onEditManual: (id: String, mgDl: Int, measuredAt: Long) -> Unit,
  onVoidManual: (id: String) -> Unit,
) {
  val tokens = LocalGlyviaTokens.current
  val now = rememberNow()
  var period by rememberSaveable { mutableStateOf(HistoryPeriod.WEEK) }
  var editingTarget by remember { mutableStateOf<TargetSlot?>(null) }
  var editingManual by remember { mutableStateOf<GlucoseEntry?>(null) }
  var voidingManual by remember { mutableStateOf<GlucoseEntry?>(null) }
  var exportMessage by remember { mutableStateOf<String?>(null) }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val zone = ZoneId.systemDefault()
  val fileStamp = java.time.LocalDate.now().toString()
  val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
    if (uri != null) {
      scope.launch {
        val result = withContext(Dispatchers.IO) {
          runCatching {
            val csv = ReportExport.csv(state.entries, state.doses, state.events, state.pens, zone)
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
              ?: error("Could not open file")
          }
        }
        exportMessage = result.fold({ "CSV saved." }, { "Couldn't save the CSV: ${it.message ?: "unknown error"}" })
      }
    }
  }
  val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
    if (uri != null) {
      scope.launch {
        val result = withContext(Dispatchers.IO) {
          runCatching {
            ReportExport.writePdf(
              context = context,
              uri = uri,
              title = "Glyvia report ${period.label} $fileStamp",
              entries = state.entries,
              doses = state.doses,
              events = state.events,
              pens = state.pens,
              zone = zone,
            )
          }
        }
        exportMessage = result.fold({ "PDF saved." }, { "Couldn't save the PDF: ${it.message ?: "unknown error"}" })
      }
    }
  }
  val range = remember(period, now / 60_000) { periodRange(period, now, zone) }
  val entries = remember(state.entries, range, state.targets) { state.entries.filter { !it.isControl } }
  val stats = remember(entries, range) { HistoryRules.stats(entries, range.first, range.second, zone) }
  val chartEntries = remember(entries, range) {
    entries.filter { it.mgDl != null && it.measuredAt in range.first..range.second }
      .sortedBy { it.measuredAt }
  }
  val latestHba1c = remember(state.events) {
    state.events.firstOrNull { it.voidedAt == null && it.eventType() == EventType.HBA1C }
  }
  val activeBasal = state.activeBasalPen
  val targetNote = "Starting targets: 80–130 before meals and under 180 after meals. Check these with your clinician."
  val largeFont = LocalDensity.current.fontScale >= 1.5f

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("History", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
    ChipFlow {
      HistoryPeriod.entries.forEach { option ->
        FilterChip(
          selected = period == option,
          onClick = { period = option },
          label = { Text(option.label) },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }
    }

    SectionCard(title = "${period.label} summary") {
      if (largeFont) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          StatBlock("Average", stats.average?.let { "${it.toInt()} mg/dL" } ?: "--")
          StatBlock("Checks", stats.checkCount.toString())
          StatBlock("Low", stats.lowCount.toString())
          StatBlock("High", stats.highCount.toString())
          StatBlock("Lab HbA1c", latestHba1c?.value?.let { "%.1f%%".format(it) } ?: "Not logged")
        }
      } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StatBlock("Average", stats.average?.let { "${it.toInt()} mg/dL" } ?: "--", Modifier.weight(1f))
          StatBlock("Checks", stats.checkCount.toString(), Modifier.weight(1f))
          StatBlock("Low", stats.lowCount.toString(), Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StatBlock("High", stats.highCount.toString(), Modifier.weight(1f))
          StatBlock("Lab HbA1c", latestHba1c?.value?.let { "%.1f%%".format(it) } ?: "Not logged", Modifier.weight(1f))
        }
      }
      Text(
        text = "A low is under 70 mg/dL. Control solution checks don't count.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    SectionCard(title = "Glucose chart") {
      if (chartEntries.size < 2) {
        Text(
          "Add at least 2 readings in this period to see a chart. Logged so far: ${chartEntries.size}.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        GlucoseLineChart(chartEntries, period, state.targets)
      }
      val basalSince = activeBasal?.activatedAt
      if (activeBasal != null) {
        Text(
          text = "Active basal: ${activeBasal.name}" + (basalSince?.let { " since ${formatDateTime(it)}" } ?: ""),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    SectionCard(title = "Time of day") {
      if (stats.buckets.all { it.count == 0 }) {
        Text("Not logged in this period.", style = MaterialTheme.typography.bodyMedium)
      } else {
        stats.buckets.forEach { bucket ->
          val bucketLabel = "${bucket.label} (${bucket.fromHour}:00\u2013${bucket.toHour}:00)"
          val bucketValue = if (bucket.count == 0) "Nothing logged" else "${bucket.count} checks \u2022 avg ${bucket.average?.toInt() ?: "--"}"
          if (largeFont) {
            Column {
              Text(bucketLabel, style = MaterialTheme.typography.bodyMedium)
              Text(bucketValue, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(bucketLabel, style = MaterialTheme.typography.bodyMedium)
              Text(
                text = bucketValue,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }

    SectionCard(title = "Export") {
      Text(
        "Export your readings, insulin and events for your clinician. Files stay on this phone unless you share them.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedActionButton("Export CSV", onClick = { csvLauncher.launch("glyvia-report-$fileStamp.csv") })
      OutlinedActionButton("Export PDF", onClick = { pdfLauncher.launch("glyvia-report-$fileStamp.pdf") })
      exportMessage?.let { message ->
        Text(
          message,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
      }
    }
    SectionCard(title = "Your targets by time of day") {
      Text(targetNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      state.targets.forEach { target ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(formatTimeRange(target.timeFrom, target.timeTo), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("${target.low}\u2013${target.high} mg/dL", style = MaterialTheme.typography.bodyMedium)
          }
          TextButton(onClick = { editingTarget = target }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
        }
      }
    }

    SectionCard(title = "Manual readings") {
      val manuals = entries.filter { it.isManual }
      if (manuals.isEmpty()) {
        Text("No manual readings logged. Not logged doesn't mean it didn't happen.", style = MaterialTheme.typography.bodyMedium)
      } else {
        manuals.take(30).forEach { entry ->
          Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("${entry.valueText()} mg/dL \u2022 Manual", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(formatDateTime(entry.measuredAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              TextButton(onClick = { editingManual = entry }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
              TextButton(onClick = { voidingManual = entry }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
          }
        }
      }
    }

    SectionCard(title = "Readings") {
      if (entries.isEmpty()) {
        Text("No readings yet. Not logged doesn't mean it didn't happen.", style = MaterialTheme.typography.bodyMedium)
      } else {
        entries.take(40).forEach { entry ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${entry.valueText()} mg/dL \u2022 ${if (entry.isManual) "Manual" else "Meter"}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = formatDateTime(entry.measuredAt),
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
  }

  editingTarget?.let { target ->
    TargetEditDialog(
      target = target,
      onDismiss = { editingTarget = null },
      onSave = { low, high ->
        onEditTarget(target.id, target.timeFrom, target.timeTo, low, high)
        editingTarget = null
      },
    )
  }

  editingManual?.let { entry ->
    var valueText by remember(entry.id) { mutableStateOf(entry.mgDl?.toString() ?: "") }
    var setNow by remember(entry.id) { mutableStateOf(false) }
    AlertDialog(
      onDismissRequest = { editingManual = null },
      title = { Text("Edit manual reading") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = valueText,
            onValueChange = { valueText = it.filter { c -> c.isDigit() } },
            label = { Text("Glucose (mg/dL)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.toggleable(value = setNow, role = Role.Switch, onValueChange = { setNow = it }),
          ) {
            androidx.compose.material3.Switch(checked = setNow, onCheckedChange = null)
            Text(" Move time to now")
          }
          Text(
            "Changes are saved in the history. Meter readings can't be changed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val value = valueText.toIntOrNull()
            if (value != null && value in 10..600) {
              onEditManual(entry.id, value, if (setNow) System.currentTimeMillis() else entry.measuredAt)
              editingManual = null
            }
          },
        ) { Text("Save changes") }
      },
      dismissButton = { TextButton(onClick = { editingManual = null }) { Text("Go back") } },
    )
  }

  voidingManual?.let { entry ->
    AlertDialog(
      onDismissRequest = { voidingManual = null },
      title = { Text("Cancel this reading?") },
      text = { Text("It'll be marked as cancelled and stay in your history. Nothing is deleted.") },
      confirmButton = {
        TextButton(onClick = {
          onVoidManual(entry.id)
          voidingManual = null
        }) { Text("Cancel reading") }
      },
      dismissButton = { TextButton(onClick = { voidingManual = null }) { Text("Keep reading") } },
    )
  }
}

internal fun periodRange(period: HistoryPeriod, nowMillis: Long, zone: ZoneId): Pair<Long, Long> {
  val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
  val startDate = when (period) {
    HistoryPeriod.DAY -> today
    HistoryPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    HistoryPeriod.MONTH -> today.minusDays(29)
  }
  val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
  val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
  return start to end
}

@Composable
private fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
  Column(modifier = modifier) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
  }
}

internal fun normalizeChartPoints(points: List<Pair<Long, Int>>): List<Pair<Float, Float>> {
  if (points.isEmpty()) return emptyList()
  val sorted = points.sortedBy { it.first }
  val minTime = sorted.first().first
  val timeSpan = sorted.last().first - minTime
  return sorted.mapIndexed { index, (time, value) ->
    val x = if (timeSpan > 0) {
      (time - minTime).toFloat() / timeSpan
    } else {
      index.toFloat() / (sorted.size - 1).coerceAtLeast(1)
    }
    x to value.toFloat()
  }
}

@Composable
internal fun GlucoseLineChart(
  entries: List<GlucoseEntry>,
  period: HistoryPeriod,
  targets: List<TargetSlot>,
  compact: Boolean = false,
) {
  val tokens = LocalGlyviaTokens.current
  val points = remember(entries) {
    entries.mapNotNull { entry -> entry.mgDl?.let { Triple(entry, entry.measuredAt, it) } }
      .sortedBy { it.second }
  }
  if (points.isEmpty()) return
  val minTime = points.first().second
  val maxTime = points.last().second.let { if (it == minTime) it + 1 else it }
  val dataMin = points.minOf { it.third }
  val dataMax = points.maxOf { it.third }
  val minTarget = targets.minOfOrNull { it.low } ?: 80
  val maxTarget = targets.maxOfOrNull { it.high } ?: 180
  val minY = (minOf(dataMin, minTarget) - 15).coerceAtLeast(0)
  val maxY = maxOf(dataMax, maxTarget) + 15
  val spanY = (maxY - minY).coerceAtLeast(1)
  val axisColor = MaterialTheme.colorScheme.outlineVariant
  val captionColor = MaterialTheme.colorScheme.onSurfaceVariant
  val bandColor = tokens.inRange.copy(alpha = 0.16f)
  val lineColor = tokens.inRange
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(if (compact) 120.dp else 220.dp)
        .semantics {
          contentDescription = "Glucose chart with ${points.size} readings, range $dataMin to $dataMax mg/dL, target $minTarget to $maxTarget mg/dL"
        },
    ) {
      val left = 8.dp.toPx()
      val right = size.width - 8.dp.toPx()
      val top = 10.dp.toPx()
      val bottom = size.height - 10.dp.toPx()
      val width = (right - left).coerceAtLeast(1f)
      val height = (bottom - top).coerceAtLeast(1f)
      fun yFor(value: Int): Float =
        bottom - ((value - minY).toFloat() / spanY).coerceIn(0f, 1f) * height
      fun xFor(time: Long): Float =
        left + ((time - minTime).toFloat() / (maxTime - minTime)).coerceIn(0f, 1f) * width

      // Target band follows the time-of-day targets for each moment.
      var x = left
      while (x < right) {
        val time = minTime + ((x - left) / width * (maxTime - minTime)).toLong()
        val target = targets.targetAt(time)
        val low = target?.low ?: 80
        val high = target?.high ?: 180
        val yHigh = yFor(high)
        val yLow = yFor(low)
        drawRect(
          color = bandColor,
          topLeft = Offset(x, yHigh),
          size = Size(2.5f, (yLow - yHigh).coerceAtLeast(1f)),
        )
        x += 2.5f
      }

      drawLine(axisColor, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1.dp.toPx())
      val drawPoints = points.map { (_, time, value) -> Offset(xFor(time), yFor(value)) }
      drawPoints.zipWithNext { start, end ->
        drawLine(lineColor, start, end, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
      }
      points.forEachIndexed { index, (entry, time, value) ->
        val target = targets.targetAt(time)
        val pointColor = when (entry.statusLabel(target)) {
          "Low" -> tokens.low
          "In range" -> tokens.inRange
          else -> tokens.high
        }
        drawCircle(pointColor, radius = 4.5.dp.toPx(), center = drawPoints[index])
      }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = if (period == HistoryPeriod.DAY) formatClock(minTime) else formatDateTime(minTime),
        style = MaterialTheme.typography.bodySmall,
        color = captionColor,
      )
      Text(
        text = if (period == HistoryPeriod.DAY) formatClock(maxTime) else formatDateTime(maxTime),
        style = MaterialTheme.typography.bodySmall,
        color = captionColor,
      )
    }
    if (!compact) {
      Text(
        text = "Targets: $minTarget\u2013$maxTarget mg/dL \u2022 range shown: $minY\u2013$maxY mg/dL",
        style = MaterialTheme.typography.bodySmall,
        color = captionColor,
      )
    }
  }
}

@Composable
private fun TargetEditDialog(
  target: TargetSlot,
  onDismiss: () -> Unit,
  onSave: (Int, Int) -> Unit,
) {
  var lowText by remember(target.id) { mutableStateOf(target.low.toString()) }
  var highText by remember(target.id) { mutableStateOf(target.high.toString()) }
  var error by remember { mutableStateOf<String?>(null) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Edit target ${formatTimeRange(target.timeFrom, target.timeTo)}") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = lowText,
          onValueChange = { lowText = it.filter { c -> c.isDigit() } },
          label = { Text("Low target (mg/dL)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
        )
        OutlinedTextField(
          value = highText,
          onValueChange = { highText = it.filter { c -> c.isDigit() } },
          label = { Text("High target (mg/dL)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
        )
        error?.let {
          Text(
            it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = {
        val low = lowText.toIntOrNull()
        val high = highText.toIntOrNull()
        if (low == null || high == null || low !in 20..400 || high !in 20..400 || low >= high) {
          error = "Use numbers from 20 to 400, with the low target below the high target"
        } else {
          onSave(low, high)
        }
      }) { Text("Save target") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}



