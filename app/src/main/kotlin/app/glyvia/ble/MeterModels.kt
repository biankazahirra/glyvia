package app.glyvia.ble

import java.time.Instant
import java.time.LocalDateTime

enum class ReadingStatus { OK, HIGH, LOW }

enum class SampleType(val code: Int, val label: String) {
  CAPILLARY_WHOLE_BLOOD(1, "Capillary whole blood"),
  CAPILLARY_PLASMA(2, "Capillary plasma"),
  VENOUS_WHOLE_BLOOD(3, "Venous whole blood"),
  VENOUS_PLASMA(4, "Venous plasma"),
  ARTERIAL_WHOLE_BLOOD(5, "Arterial whole blood"),
  ARTERIAL_PLASMA(6, "Arterial plasma"),
  UNDETERMINED_WHOLE_BLOOD(7, "Undetermined whole blood"),
  UNDETERMINED_PLASMA(8, "Undetermined plasma"),
  INTERSTITIAL_FLUID(9, "Interstitial fluid"),
  CONTROL_SOLUTION(10, "Control solution"),
  UNKNOWN(0, "Unknown sample");

  companion object {
    fun fromCode(code: Int?): SampleType = entries.firstOrNull { it.code == code } ?: UNKNOWN
  }
}

data class MeterReading(
  val meterSerial: String,
  val sequence: Int,
  val meterTime: LocalDateTime,
  val timeOffsetMin: Int?,
  val mgDl: Int?,
  val status: ReadingStatus,
  val sampleType: SampleType,
  val contextFollows: Boolean,
  val rawHex: String,
  val syncedAt: Instant,
  val timezone: String,
) {
  // DATA.md unique key: (meter_serial, sequence_number, meter_time).
  val dedupeKey: String get() = "$meterSerial|$sequence|$meterTime"

  val isControlSolution: Boolean get() = sampleType == SampleType.CONTROL_SOLUTION
}

data class MeterSyncResult(
  val serial: String,
  val readings: List<MeterReading>,
  val noRecords: Boolean,
)

data class SyncSummary(
  val fetched: Int,
  val added: Int,
  val total: Int,
  val noRecords: Boolean,
)

class MeterSyncException(message: String) : Exception(message)

class GattStatusException(val status: Int) : Exception("GATT status $status")
