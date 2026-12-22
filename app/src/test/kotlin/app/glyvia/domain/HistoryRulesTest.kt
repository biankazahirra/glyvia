package app.glyvia.domain

import app.glyvia.ble.ReadingStatus
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryRulesTest {
  private val zone = ZoneId.of("UTC")

  private fun at(day: Int, hour: Int): Long =
    ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

  private fun entry(id: String, at: Long, mg: Int?, status: ReadingStatus = ReadingStatus.OK, control: Boolean = false) =
    GlucoseEntry(id, at, mg, status, false, "Meter", control)

  @Test
  fun statsExcludeControlAndCountLowsAndHighs() {
    val from = at(22, 0)
    val to = at(23, 0)
    val entries = listOf(
      entry("a", at(22, 8), 60),
      entry("b", at(22, 9), 120),
      entry("c", at(22, 10), 200),
      entry("d", at(22, 11), 90),
      entry("control", at(22, 12), 65, control = true),
      entry("before", from - 1, 50),
    )
    val stats = HistoryRules.stats(entries, from, to, zone)
    assertEquals(4, stats.checkCount)
    assertEquals(1, stats.lowCount)
    assertEquals(1, stats.highCount)
    assertEquals(117.5, stats.average!!, 0.01)
    assertEquals(4, stats.buckets.first { it.label == "Morning" }.count)
    assertEquals(0, stats.buckets.first { it.label == "Afternoon" }.count)
  }

  @Test
  fun emptyRangeHasNoAverage() {
    val stats = HistoryRules.stats(emptyList(), 0L, 1000L, zone)
    assertEquals(0, stats.checkCount)
    assertNull(stats.average)
    assertEquals(4, stats.buckets.size)
  }
}

