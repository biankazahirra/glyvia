package app.glyvia.ble

import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlucoseMeasurementParserTest {
  private val syncedAt = Instant.parse("2026-12-22T09:00:00Z")

  @Test
  fun parsesKgPerLWithTimeOffsetAndSensorStatus() {
    val packet = packet(
      flags = 0x0B,
      sequence = 0x0102,
      timeOffset = -60,
      sfloat = 0xB078, // 120 * 10^-5 kg/L = 0.0012 kg/L = 120 mg/dL
      typeLocation = 0x11,
      sensorStatus = 0x0000,
    )

    val reading = GlucoseMeasurementParser.parse(packet, "SN123", syncedAt, "Asia/Jakarta")!!

    assertEquals("SN123", reading.meterSerial)
    assertEquals(258, reading.sequence)
    assertEquals(LocalDateTime.of(2026, 12, 22, 7, 30, 15), reading.meterTime)
    assertEquals(-60, reading.timeOffsetMin)
    assertEquals(120, reading.mgDl)
    assertEquals(ReadingStatus.OK, reading.status)
    assertEquals(SampleType.CAPILLARY_WHOLE_BLOOD, reading.sampleType)
    assertFalse(reading.isControlSolution)
    assertFalse(reading.contextFollows)
    assertEquals("0B0201EA07 0C16081E0F C4FF 78B0 11 0000".replace(" ", ""), reading.rawHex)
    assertEquals(syncedAt, reading.syncedAt)
  }

  @Test
  fun appliesPositiveTimeOffsetFromRealMeterPacket() {
    val packet = packet(
      flags = 0x0B,
      sequence = 10,
      year = 2026,
      month = 12,
      day = 23,
      hour = 4,
      minute = 35,
      second = 11,
      timeOffset = 423,
      sfloat = 0xB078,
      typeLocation = 0x11,
      sensorStatus = 0,
    )

    val reading = GlucoseMeasurementParser.parse(packet, "SN123", syncedAt, "Asia/Jakarta")!!

    assertEquals(423, reading.timeOffsetMin)
    assertEquals(LocalDateTime.of(2026, 12, 23, 11, 38, 11), reading.meterTime)
  }

  @Test
  fun parsesMolPerL() {
    val packet = packet(
      flags = 0x06,
      sequence = 1,
      sfloat = 0xC042, // 66 * 10^-4 mol/L = 0.0066 mol/L = 118.9 mg/dL
      typeLocation = 0x11,
    )

    val reading = GlucoseMeasurementParser.parse(packet, "SN123", syncedAt, "UTC")!!

    assertEquals(119, reading.mgDl)
    assertEquals(ReadingStatus.OK, reading.status)
  }

  @Test
  fun marksControlSolution() {
    val packet = packet(flags = 0x02, sequence = 7, sfloat = 0xB064, typeLocation = 0xA1)

    val reading = GlucoseMeasurementParser.parse(packet, "SN123", syncedAt, "UTC")!!

    assertTrue(reading.isControlSolution)
    assertEquals(SampleType.CONTROL_SOLUTION, reading.sampleType)
    assertEquals(100, reading.mgDl)
  }

  @Test
  fun mapsInfinitiesToHighAndLow() {
    val high = GlucoseMeasurementParser.parse(
      packet(flags = 0x02, sequence = 8, sfloat = 0x07FE),
      "SN123",
      syncedAt,
      "UTC",
    )!!
    val low = GlucoseMeasurementParser.parse(
      packet(flags = 0x02, sequence = 9, sfloat = 0x0802),
      "SN123",
      syncedAt,
      "UTC",
    )!!

    assertEquals(ReadingStatus.HIGH, high.status)
    assertNull(high.mgDl)
    assertEquals(ReadingStatus.LOW, low.status)
    assertNull(low.mgDl)
  }

  @Test
  fun rejectsNaNAndNRes() {
    assertNull(
      GlucoseMeasurementParser.parse(
        packet(flags = 0x02, sequence = 1, sfloat = 0x07FF),
        "SN123",
        syncedAt,
        "UTC",
      ),
    )
    assertNull(
      GlucoseMeasurementParser.parse(
        packet(flags = 0x02, sequence = 1, sfloat = 0x0800),
        "SN123",
        syncedAt,
        "UTC",
      ),
    )
  }

  @Test
  fun parsesContextFlagWithoutExtraBytes() {
    val packet = packet(flags = 0x12, sequence = 2, sfloat = 0xB064, typeLocation = 0x11)

    val reading = GlucoseMeasurementParser.parse(packet, "SN123", syncedAt, "UTC")!!

    assertTrue(reading.contextFollows)
    assertEquals(100, reading.mgDl)
  }

  @Test
  fun rejectsMalformedOrMissingConcentration() {
    assertNull(
      GlucoseMeasurementParser.parse(
        byteArrayOf(0x02, 0x01, 0x00, 0xEA.toByte(), 0x07),
        "SN123",
        syncedAt,
        "UTC",
      ),
    )
    assertNull(
      GlucoseMeasurementParser.parse(
        packet(flags = 0x01, sequence = 1, timeOffset = 0),
        "SN123",
        syncedAt,
        "UTC",
      ),
    )
    val invalidDate = packet(flags = 0x02, sequence = 1, sfloat = 0xB064).also {
      it[5] = 13
    }
    assertNull(GlucoseMeasurementParser.parse(invalidDate, "SN123", syncedAt, "UTC"))
  }

  @Test
  fun decodesNegativeMantissa() {
    assertEquals(-1.0f, GlucoseMeasurementParser.decodeSfloat(0x0FFF), 0.0f)
  }

  private fun packet(
    flags: Int,
    sequence: Int,
    year: Int = 2026,
    month: Int = 12,
    day: Int = 22,
    hour: Int = 8,
    minute: Int = 30,
    second: Int = 15,
    timeOffset: Int = 0,
    sfloat: Int = 0,
    typeLocation: Int = 0x11,
    sensorStatus: Int = 0,
  ): ByteArray {
    val bytes = mutableListOf<Byte>()
    bytes += flags.toByte()
    bytes += (sequence and 0xFF).toByte()
    bytes += ((sequence ushr 8) and 0xFF).toByte()
    bytes += (year and 0xFF).toByte()
    bytes += ((year ushr 8) and 0xFF).toByte()
    bytes += month.toByte()
    bytes += day.toByte()
    bytes += hour.toByte()
    bytes += minute.toByte()
    bytes += second.toByte()
    if (flags and 0x01 != 0) {
      bytes += (timeOffset and 0xFF).toByte()
      bytes += ((timeOffset ushr 8) and 0xFF).toByte()
    }
    if (flags and 0x02 != 0) {
      bytes += (sfloat and 0xFF).toByte()
      bytes += ((sfloat ushr 8) and 0xFF).toByte()
      bytes += typeLocation.toByte()
    }
    if (flags and 0x08 != 0) {
      bytes += (sensorStatus and 0xFF).toByte()
      bytes += ((sensorStatus ushr 8) and 0xFF).toByte()
    }
    return bytes.toByteArray()
  }
}
