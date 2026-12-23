package app.glyvia.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertRulesTest {
  @Test
  fun thresholdValidationAndClampUseDefault() {
    assertTrue(AlertRules.isValidVeryHigh(100))
    assertTrue(AlertRules.isValidVeryHigh(600))
    assertFalse(AlertRules.isValidVeryHigh(99))
    assertFalse(AlertRules.isValidVeryHigh(601))
    assertEquals(250, AlertRules.clampVeryHigh(0))
    assertEquals(300, AlertRules.clampVeryHigh(300))
  }

  @Test
  fun readingLevelClassifiesLowNormalVeryHighAndStatuses() {
    assertEquals("low", AlertRules.readingLevel(65, "ok"))
    assertEquals("normal", AlertRules.readingLevel(120, "ok"))
    assertEquals("very_high", AlertRules.readingLevel(251, "ok"))
    assertEquals("normal", AlertRules.readingLevel(250, "ok"))
    assertEquals("low", AlertRules.readingLevel(null, "LO"))
    assertEquals("very_high", AlertRules.readingLevel(null, "HIGH"))
    assertEquals("low", AlertRules.readingLevel(65, null, 300))
    assertEquals("normal", AlertRules.readingLevel(280, "ok", 300))
    assertNull(AlertRules.readingLevel(null, "ok"))
    assertNull(AlertRules.readingLevel(0, "ok"))
    assertNull(AlertRules.readingLevel(120, "unknown"))
  }

  @Test
  fun freshnessAllowsThirtyMinutesAndRejectsOlder() {
    val now = 1_000_000_000_000L
    assertTrue(AlertRules.isFresh(now, now))
    assertTrue(AlertRules.isFresh(now - AlertRules.STALE_AFTER_MS, now))
    assertFalse(AlertRules.isFresh(now - AlertRules.STALE_AFTER_MS - 1, now))
    assertFalse(AlertRules.isFresh(0, now))
  }

  @Test
  fun notificationTextShowsValueAndSource() {
    val low = AlertRules.alertBody("low", 65, "ok", "meter")
    val normal = AlertRules.alertBody("normal", 120, "ok", "manual")
    val lo = AlertRules.alertBody("low", null, "lo", "meter")
    val hi = AlertRules.alertBody("very_high", null, "HI", "meter")
    assertEquals("Low glucose alert", AlertRules.alertTitle("low"))
    assertEquals("New glucose reading", AlertRules.alertTitle("normal"))
    assertEquals("Very high glucose alert", AlertRules.alertTitle("very_high"))
    assertEquals("Meter reading: 65 mg/dL", low)
    assertEquals("Manual reading: 120 mg/dL", normal)
    assertEquals("Meter reading: LO", lo)
    assertEquals("Meter reading: HI", hi)
    assertNull(AlertRules.alertBody("normal", null, "ok", "meter"))
  }

  @Test
  fun alertLevelAcceptsAllThreeLevels() {
    assertEquals("low", AlertRules.alertLevel("low"))
    assertEquals("normal", AlertRules.alertLevel("normal"))
    assertEquals("very_high", AlertRules.alertLevel("very_high"))
    assertNull(AlertRules.alertLevel("urgent"))
    assertNull(AlertRules.alertLevel(null))
  }

  @Test
  fun notificationIdIsStableForReading() {
    assertEquals(
      AlertRules.alertNotificationId("reading-1"),
      AlertRules.alertNotificationId("reading-1"),
    )
    assertEquals(239, AlertRules.alertNotificationId(null))
  }
}
