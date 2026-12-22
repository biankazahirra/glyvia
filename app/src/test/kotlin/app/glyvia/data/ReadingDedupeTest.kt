package app.glyvia.data

import app.glyvia.ble.MeterReading
import app.glyvia.ble.ReadingStatus
import app.glyvia.ble.SampleType
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingDedupeTest {
  private val batch = listOf(
    reading(sequence = 1, time = LocalDateTime.of(2026, 12, 22, 8, 0), mgDl = 110),
    reading(sequence = 2, time = LocalDateTime.of(2026, 12, 22, 12, 0), mgDl = 145),
  )

  @Test
  fun repeatedSyncsDoNotDuplicate() {
    var stored = emptyList<MeterReading>()
    repeat(3) {
      stored = ReadingDedupe.merge(stored, batch)
    }

    assertEquals(2, stored.size)
  }

  @Test
  fun uniqueKeyIncludesMeterTime() {
    val differentTime = reading(
      sequence = 1,
      time = LocalDateTime.of(2026, 12, 22, 8, 5),
      mgDl = 111,
    )

    val merged = ReadingDedupe.merge(batch, listOf(differentTime))

    assertEquals(3, merged.size)
  }

  @Test
  fun existingReadingWinsBecauseReadingsAreImmutable() {
    val incoming = reading(
      sequence = 1,
      time = LocalDateTime.of(2026, 12, 22, 8, 0),
      mgDl = 999,
    )

    val merged = ReadingDedupe.merge(batch, listOf(incoming))

    assertEquals(2, merged.size)
    assertEquals(110, merged.first().mgDl)
  }

  private fun reading(sequence: Int, time: LocalDateTime, mgDl: Int): MeterReading = MeterReading(
    meterSerial = "SN123",
    sequence = sequence,
    meterTime = time,
    timeOffsetMin = null,
    mgDl = mgDl,
    status = ReadingStatus.OK,
    sampleType = SampleType.CAPILLARY_WHOLE_BLOOD,
    contextFollows = false,
    rawHex = "00",
    syncedAt = Instant.parse("2026-12-22T09:00:00Z"),
    timezone = "UTC",
  )
}
