package app.glyvia.domain

import app.glyvia.ble.ReadingStatus
import app.glyvia.data.EventEntity
import app.glyvia.data.InsulinDoseEntity
import app.glyvia.data.ManualReadingEntity
import app.glyvia.data.MeterReadingEntity
import app.glyvia.data.PenEntity
import app.glyvia.data.TargetEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class GlucoseEntry(
  val id: String,
  val measuredAt: Long,
  val mgDl: Int?,
  val status: ReadingStatus,
  val isManual: Boolean,
  val sourceLabel: String,
  val isControl: Boolean = false,
) {
  val isLow: Boolean get() = LowFlowRules.isLow(mgDl, status)
  val isHigh: Boolean get() = status == ReadingStatus.HIGH
  val displayValue: String
    get() = when (status) {
      ReadingStatus.HIGH -> "HI"
      ReadingStatus.LOW -> "LO"
      ReadingStatus.OK -> mgDl?.toString() ?: "--"
    }
}

fun MeterReadingEntity.toEntry(): GlucoseEntry = GlucoseEntry(
  id = id,
  measuredAt = meterTime,
  mgDl = mgDl,
  status = runCatching { ReadingStatus.valueOf(status) }.getOrDefault(ReadingStatus.OK),
  isManual = false,
  sourceLabel = "Meter",
  isControl = sampleType == 10,
)

fun ManualReadingEntity.toEntry(): GlucoseEntry = GlucoseEntry(
  id = id,
  measuredAt = measuredAt,
  mgDl = mgDl,
  status = ReadingStatus.OK,
  isManual = true,
  sourceLabel = "Manual",
)

data class DoseRecord(
  val id: String,
  val penKind: PenKind,
  val units: Double,
  val purpose: DosePurpose,
  val takenAt: Long,
  val penId: String,
  val readingId: String? = null,
  val voided: Boolean = false,
)

fun InsulinDoseEntity.toRecord(penKind: PenKind): DoseRecord = DoseRecord(
  id = id,
  penKind = penKind,
  units = units,
  purpose = purpose.toPurpose(),
  takenAt = takenAt,
  penId = penId,
  readingId = readingId,
  voided = voidedAt != null,
)

enum class PenKind { BASAL, BOLUS }
enum class DosePurpose { MEAL, CORRECTION, BOTH, BASAL }
enum class EventType { CARBS, KETONE, NOTE, HBA1C }
enum class KetoneUnit { BLOOD, URINE }

fun PenEntity.toKind(): PenKind = if (kind == "BOLUS") PenKind.BOLUS else PenKind.BASAL
fun String.toPurpose(): DosePurpose = runCatching { DosePurpose.valueOf(this) }.getOrDefault(DosePurpose.MEAL)
fun EventEntity.eventType(): EventType = runCatching { EventType.valueOf(type) }.getOrDefault(EventType.NOTE)
fun String?.ketoneUnit(): KetoneUnit = if (this == "URINE") KetoneUnit.URINE else KetoneUnit.BLOOD

data class TargetSlot(
  val id: String,
  val timeFrom: Int,
  val timeTo: Int,
  val low: Int,
  val high: Int,
)

fun TargetEntity.toSlot(): TargetSlot = TargetSlot(id, timeFrom, timeTo, low, high)

fun TargetSlot.containsMinute(minuteOfDay: Int): Boolean =
  if (timeFrom <= timeTo) minuteOfDay in timeFrom until timeTo
  else minuteOfDay >= timeFrom || minuteOfDay < timeTo

fun List<TargetSlot>.targetAt(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): TargetSlot? {
  val time = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime()
  val minute = time.hour * 60 + time.minute
  return firstOrNull { it.containsMinute(minute) } ?: firstOrNull()
}

fun formatTimeRange(from: Int, to: Int): String {
  fun hhmm(m: Int): String = "%02d:%02d".format((m / 60).coerceIn(0, 24), m % 60)
  return "${hhmm(from)}–${hhmm(to)}"
}

fun basalLoggedToday(doses: List<DoseRecord>, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
  val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
  return doses.any { !it.voided && it.penKind == PenKind.BASAL && Instant.ofEpochMilli(it.takenAt).atZone(zone).toLocalDate() == today }
}

fun localDayRange(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
  val date: LocalDate = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
  val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
  val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
  return start to end
}
