package app.glyvia.ble

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

object GlucoseMeasurementParser {
  private const val FLAG_TIME_OFFSET = 0x01
  private const val FLAG_CONCENTRATION = 0x02
  private const val FLAG_UNIT_MOL = 0x04
  private const val FLAG_SENSOR_STATUS = 0x08
  private const val FLAG_CONTEXT = 0x10

  private const val SFLOAT_NAN = 0x07FF
  private const val SFLOAT_NRES = 0x0800
  private const val SFLOAT_POS_INF = 0x07FE
  private const val SFLOAT_NEG_INF = 0x0802

  // 0x2A18 (Glucose Measurement) flags, IEEE-11073 SFLOAT, kg/L or mol/L.
  fun parse(
    bytes: ByteArray,
    meterSerial: String,
    syncedAt: Instant = Instant.now(),
    timezone: String = ZoneId.systemDefault().id,
  ): MeterReading? {
    if (bytes.size < 10) return null

    val flags = bytes[0].toInt() and 0xFF
    if (flags and FLAG_CONCENTRATION == 0) return null

    val sequence = u16(bytes, 1)
    val rawTime = try {
      LocalDateTime.of(
        u16(bytes, 3),
        bytes[5].toInt() and 0xFF,
        bytes[6].toInt() and 0xFF,
        bytes[7].toInt() and 0xFF,
        bytes[8].toInt() and 0xFF,
        bytes[9].toInt() and 0xFF,
      )
    } catch (_: DateTimeException) {
      return null
    }

    var index = 10
    var timeOffsetMin: Int? = null
    if (flags and FLAG_TIME_OFFSET != 0) {
      if (bytes.size < index + 2) return null
      timeOffsetMin = s16(bytes, index)
      index += 2
    }
    // Accu-Chek Instant sends Date Time in UTC; Time Offset converts it to local wall time.
    val time = try {
      if (timeOffsetMin != null) rawTime.plusMinutes(timeOffsetMin.toLong()) else rawTime
    } catch (_: DateTimeException) {
      return null
    }

    if (bytes.size < index + 2) return null
    val rawConcentration = u16(bytes, index)
    index += 2
    if (bytes.size < index + 1) return null
    val typeLocation = bytes[index].toInt() and 0xFF
    index += 1
    val sampleTypeCode = (typeLocation ushr 4) and 0x0F

    if (flags and FLAG_SENSOR_STATUS != 0) {
      if (bytes.size < index + 2) return null
      index += 2
    }

    val decoded = decodeSfloat(rawConcentration)
    if (decoded.isNaN()) return null

    val status: ReadingStatus
    val mgDl: Int?
    when (decoded) {
      Float.POSITIVE_INFINITY -> {
        status = ReadingStatus.HIGH
        mgDl = null
      }
      Float.NEGATIVE_INFINITY -> {
        status = ReadingStatus.LOW
        mgDl = null
      }
      else -> {
        val factor = if (flags and FLAG_UNIT_MOL != 0) MOL_PER_L_TO_MG_DL else KG_PER_L_TO_MG_DL
        val converted = decoded * factor
        if (!converted.isFinite() || converted < 0.0) return null
        status = ReadingStatus.OK
        mgDl = kotlin.math.round(converted).toInt()
      }
    }

    return MeterReading(
      meterSerial = meterSerial,
      sequence = sequence,
      meterTime = time,
      timeOffsetMin = timeOffsetMin,
      mgDl = mgDl,
      status = status,
      sampleType = SampleType.fromCode(sampleTypeCode),
      contextFollows = flags and FLAG_CONTEXT != 0,
      rawHex = bytes.toHex(),
      syncedAt = syncedAt,
      timezone = timezone,
    )
  }

  // Exposed for parser tests and future captured-packet checks.
  internal fun decodeSfloat(raw: Int): Float {
    return when (raw and 0xFFFF) {
      SFLOAT_NAN -> Float.NaN
      SFLOAT_NRES -> Float.NaN
      SFLOAT_POS_INF -> Float.POSITIVE_INFINITY
      SFLOAT_NEG_INF -> Float.NEGATIVE_INFINITY
      else -> {
        var mantissa = raw and 0x0FFF
        if (mantissa >= 0x0800) mantissa -= 0x1000
        var exponent = (raw ushr 12) and 0x0F
        if (exponent >= 8) exponent -= 16
        mantissa * pow10(exponent)
      }
    }.toFloat()
  }

  private fun pow10(exponent: Int): Double {
    var result = 1.0
    if (exponent >= 0) {
      repeat(exponent) { result *= 10.0 }
    } else {
      repeat(-exponent) { result /= 10.0 }
    }
    return result
  }

  private fun u16(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

  private fun s16(bytes: ByteArray, offset: Int): Int =
    u16(bytes, offset).let { if (it >= 0x8000) it - 0x10000 else it }

  private fun ByteArray.toHex(): String =
    joinToString("") { "%02X".format(it.toInt() and 0xFF) }

  private const val KG_PER_L_TO_MG_DL = 100_000.0
  private const val MOL_PER_L_TO_MG_DL = 18_016.0
}
