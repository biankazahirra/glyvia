package app.glyvia.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderRulesTest {
  private val zone = ZoneId.of("UTC")

  @Test
  fun nextOccurrenceIsTodayIfStillAhead() {
    val now = ZonedDateTime.of(2026, 12, 22, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
    val expected = ZonedDateTime.of(2026, 12, 22, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
    assertEquals(expected, ReminderRules.nextOccurrenceAfter(now, 8 * 60, zone))
  }

  @Test
  fun nextOccurrenceMovesToTomorrowIfPassed() {
    val now = ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
    val expected = ZonedDateTime.of(2026, 12, 23, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
    assertEquals(expected, ReminderRules.nextOccurrenceAfter(now, 8 * 60, zone))
  }

  @Test
  fun basalReminderDueOnlyWhenNotLogged() {
    val now = ZonedDateTime.of(2026, 12, 22, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
    assertTrue(ReminderRules.basalReminderDue(false, now, 8 * 60, zone))
    assertFalse(ReminderRules.basalReminderDue(true, now, 8 * 60, zone))
    assertFalse(ReminderRules.basalReminderDue(false, now - 60 * 60_000L, 8 * 60, zone))
  }
}

