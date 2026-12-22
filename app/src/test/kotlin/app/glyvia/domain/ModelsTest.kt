package app.glyvia.domain

import app.glyvia.ble.ReadingStatus
import app.glyvia.data.EventEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
  @Test
  fun targetSlotMatchesWraparoundWindow() {
    val overnight = TargetSlot("t", timeFrom = 22 * 60, timeTo = 6 * 60, low = 80, high = 130)
    assertTrue(overnight.containsMinute(23 * 60))
    assertTrue(overnight.containsMinute(5 * 60))
    assertFalse(overnight.containsMinute(12 * 60))
  }

  @Test
  fun basalLoggedTodayMatchesSameLocalDateOnly() {
    val mondayMorning = java.time.ZonedDateTime.of(2026, 12, 21, 8, 0, 0, 0, java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
    val mondayNight = java.time.ZonedDateTime.of(2026, 12, 21, 22, 0, 0, 0, java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
    val tuesday = java.time.ZonedDateTime.of(2026, 12, 22, 8, 0, 0, 0, java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
    val basal = DoseRecord("d", PenKind.BASAL, 10.0, DosePurpose.BASAL, mondayMorning, "p")
    val bolus = DoseRecord("b", PenKind.BOLUS, 4.0, DosePurpose.MEAL, mondayMorning, "q")
    assertTrue(basalLoggedToday(listOf(basal), mondayNight, java.time.ZoneId.of("UTC")))
    assertFalse(basalLoggedToday(listOf(basal), tuesday, java.time.ZoneId.of("UTC")))
    assertFalse(basalLoggedToday(listOf(bolus), mondayNight, java.time.ZoneId.of("UTC")))
  }

  @Test
  fun eventTypeParsesKnownValues() {
    val event = EventEntity("id", createdAt = 0, updatedAt = 0, type = "KETONE", occurredAt = 0)
    assertTrue(event.eventType() == EventType.KETONE)
    val unknown = event.copy(type = "OTHER")
    assertTrue(unknown.eventType() == EventType.NOTE)
  }
}
